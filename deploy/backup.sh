#!/usr/bin/env bash
# Copia de seguridad de la base de producción y de las imágenes, comprimidas, con rotación por
# antigüedad. Cada corrida deja dos archivos con la misma marca de tiempo:
#   goblinmaster-AAAAMMDDTHHMMSSZ.sql.gz  (la base)
#   images-AAAAMMDDTHHMMSSZ.tar.gz        (el volumen del servicio de imágenes)
# Uso (desde deploy/):  ./backup.sh
# Programarlo en el servidor, por ejemplo todos los días a las 4:
#   0 4 * * * cd /ruta/a/GoblinMaster/deploy && ./backup.sh >> backups/backup.log 2>&1
# Las copias quedan en deploy/backups/. Copialas además FUERA del servidor (ver docs/despliegue.md).
set -euo pipefail
cd "$(dirname "$0")"

ENV_FILE="${ENV_FILE:-.env.production}"
COMPOSE=(docker compose -f docker-compose.prod.yml --env-file "$ENV_FILE")
RETENTION_DAYS="${BACKUP_RETENTION_DAYS:-$(grep -E '^BACKUP_RETENTION_DAYS=' "$ENV_FILE" | cut -d= -f2 || true)}"
RETENTION_DAYS="${RETENTION_DAYS:-14}"
DIR="backups"
mkdir -p "$DIR"
chmod 700 "$DIR"

STAMP="$(date -u +%Y%m%dT%H%M%SZ)"
FILE="$DIR/goblinmaster-$STAMP.sql.gz"
TMP="$FILE.partial"

# La contraseña se toma del entorno del contenedor: no aparece en la línea de comandos del host.
# --single-transaction: copia consistente sin bloquear la app (tablas InnoDB).
"${COMPOSE[@]}" exec -T db sh -c 'MYSQL_PWD="$MYSQL_ROOT_PASSWORD" exec mysqldump -uroot \
    --single-transaction --routines --triggers --events --set-gtid-purged=OFF \
    --databases "$MYSQL_DATABASE"' | gzip -9 > "$TMP"

# Una copia vacía o cortada no reemplaza a nada: se controla antes de darla por buena.
if ! gzip -t "$TMP" || ! zcat "$TMP" | tail -n 1 | grep -q "Dump completed"; then
    echo "ERROR: la copia $FILE está incompleta; se descarta." >&2
    rm -f "$TMP"
    exit 1
fi
mv "$TMP" "$FILE"
chmod 600 "$FILE"
echo "Copia creada: $FILE ($(du -h "$FILE" | cut -f1))"

# Imágenes, DESPUÉS de la base: una imagen subida mientras tanto queda en la copia sin que la
# base la nombre (huérfana; el barrido la borra) en vez de al revés (la base nombrando un
# archivo que no está). Se excluyen las escrituras y borrados en curso (.tmp, .trash).
IMAGES="$DIR/images-$STAMP.tar.gz"
if ! "${COMPOSE[@]}" exec -T images tar -C /data -czf - --exclude=images/.tmp --exclude=images/.trash images > "$IMAGES.partial"     || ! tar -tzf "$IMAGES.partial" > /dev/null; then
    echo "ERROR: la copia de imágenes $IMAGES está incompleta; se descarta." >&2
    rm -f "$IMAGES.partial"
    exit 1
fi
mv "$IMAGES.partial" "$IMAGES"
chmod 600 "$IMAGES"
echo "Copia creada: $IMAGES ($(du -h "$IMAGES" | cut -f1))"

# Rotación: borra solo copias de este script más viejas que RETENTION_DAYS.
find "$DIR" -maxdepth 1 \( -name 'goblinmaster-*.sql.gz' -o -name 'images-*.tar.gz' \) -type f -mtime +"$RETENTION_DAYS" -print -delete
