#!/usr/bin/env bash
# Restaura una copia hecha con backup.sh. REEMPLAZA los datos actuales de la base y, si se pasa
# la copia de imágenes de la misma corrida, también las imágenes.
# Uso (desde deploy/):
#   ./restore.sh backups/goblinmaster-AAAAMMDDTHHMMSSZ.sql.gz [backups/images-AAAAMMDDTHHMMSSZ.tar.gz] --yes
# Antes de restaurar hace una copia del estado actual (por si hay que deshacerlo) y frena el
# backend y el servicio de imágenes para que nadie escriba durante la restauración.
set -euo pipefail
cd "$(dirname "$0")"

FILE="${1:-}"
IMAGES=""
CONFIRM="${2:-}"
if [[ "${2:-}" == *.tar.gz ]]; then
    IMAGES="$2"
    CONFIRM="${3:-}"
fi
if [[ -z "$FILE" || ! -f "$FILE" || ( -n "$IMAGES" && ! -f "$IMAGES" ) ]]; then
    echo "Uso: ./restore.sh <base .sql.gz> [imágenes .tar.gz] --yes" >&2
    exit 2
fi
if [[ "$CONFIRM" != "--yes" ]]; then
    echo "Esto REEMPLAZA la base de datos con $FILE${IMAGES:+ y las imágenes con $IMAGES}. Repetí el comando agregando --yes para confirmar." >&2
    exit 2
fi
gzip -t "$FILE"
if [[ -n "$IMAGES" ]]; then
    tar -tzf "$IMAGES" | grep -qv '^images/' && { echo "ERROR: $IMAGES tiene archivos fuera de images/." >&2; exit 2; }
fi

ENV_FILE="${ENV_FILE:-.env.production}"
COMPOSE=(docker compose -f docker-compose.prod.yml --env-file "$ENV_FILE")

echo "1/5 Copia del estado actual antes de restaurar..."
./backup.sh

echo "2/5 Frenando el backend..."
"${COMPOSE[@]}" stop api

echo "3/5 Restaurando $FILE..."
# La copia incluye DROP/CREATE de cada tabla (mysqldump --databases), así que deja la base igual
# que en el momento de la copia.
zcat "$FILE" | "${COMPOSE[@]}" exec -T db sh -c 'MYSQL_PWD="$MYSQL_ROOT_PASSWORD" exec mysql -uroot'

if [[ -n "$IMAGES" ]]; then
    echo "4/5 Restaurando las imágenes de $IMAGES..."
    "${COMPOSE[@]}" stop images
    # Contenedor de un solo uso sobre el mismo volumen: vacía la carpeta y extrae la copia.
    "${COMPOSE[@]}" run --rm --no-deps -T --entrypoint sh images         -c 'find /data/images -mindepth 1 -delete && tar -xzf - -C /data' < "$IMAGES"
    "${COMPOSE[@]}" up -d images
else
    echo "4/5 Sin copia de imágenes: se dejan las actuales."
fi

echo "5/5 Levantando el backend (Flyway aplica las migraciones que falten)..."
"${COMPOSE[@]}" up -d api
echo "Listo. Revisá los logs: docker compose -f docker-compose.prod.yml logs -f api"
echo "Para controlar que no falte ninguna imagen: docker compose -f docker-compose.prod.yml run --rm api --check-images --exit-after-check"
