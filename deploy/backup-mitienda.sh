#!/usr/bin/env bash
set -euo pipefail

BACKUP_DIR=/srv/backups/mitienda
KEEP_DAYS=14

mkdir -p "$BACKUP_DIR"
docker exec mitienda-db pg_dump -U mitienda mitienda | gzip > "$BACKUP_DIR/mitienda-$(date +%F).sql.gz"
find "$BACKUP_DIR" -name 'mitienda-*.sql.gz' -mtime +"$KEEP_DAYS" -delete
