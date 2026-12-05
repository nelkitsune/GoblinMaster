#!/usr/bin/env bash
# Restaura una copia hecha con backup.sh. REEMPLAZA los datos actuales de la base.
# Uso (desde deploy/):  ./restore.sh backups/goblinmaster-AAAAMMDDTHHMMSSZ.sql.gz --yes
# Antes de restaurar hace una copia del estado actual (por si hay que deshacerlo) y frena el
# backend para que nadie escriba durante la restauración.
set -euo pipefail
cd "$(dirname "$0")"

FILE="${1:-}"
if [[ -z "$FILE" || ! -f "$FILE" ]]; then
    echo "Uso: ./restore.sh <archivo .sql.gz> --yes" >&2
    exit 2
fi
if [[ "${2:-}" != "--yes" ]]; then
    echo "Esto REEMPLAZA la base de datos con $FILE. Repetí el comando agregando --yes para confirmar." >&2
    exit 2
fi
gzip -t "$FILE"

ENV_FILE="${ENV_FILE:-.env.production}"
COMPOSE=(docker compose -f docker-compose.prod.yml --env-file "$ENV_FILE")

echo "1/4 Copia del estado actual antes de restaurar..."
./backup.sh

echo "2/4 Frenando el backend..."
"${COMPOSE[@]}" stop api

echo "3/4 Restaurando $FILE..."
# La copia incluye DROP/CREATE de cada tabla (mysqldump --databases), así que deja la base igual
# que en el momento de la copia.
zcat "$FILE" | "${COMPOSE[@]}" exec -T db sh -c 'MYSQL_PWD="$MYSQL_ROOT_PASSWORD" exec mysql -uroot'

echo "4/4 Levantando el backend (Flyway aplica las migraciones que falten)..."
"${COMPOSE[@]}" up -d api
echo "Listo. Revisá los logs: docker compose -f docker-compose.prod.yml logs -f api"
