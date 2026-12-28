#!/usr/bin/env bash
# Daily backup of the shop database. Add to cron, for example:  0 2 * * * /path/to/scripts/backup-mysql.sh
set -euo pipefail
DB_HOST=${DB_HOST:-localhost}; DB_PORT=${DB_PORT:-3306}; DB_NAME=${DB_NAME:-toysdb}
DB_USER=${DB_USER:-root}; BACKUP_DIR=${BACKUP_DIR:-./backups}; KEEP_DAYS=${KEEP_DAYS:-14}
mkdir -p "$BACKUP_DIR"
FILE="$BACKUP_DIR/${DB_NAME}-$(date +%F-%H%M).sql.gz"
MYSQL_PWD="${DB_PASSWORD:-}" mysqldump -h "$DB_HOST" -P "$DB_PORT" -u "$DB_USER" --single-transaction --routines "$DB_NAME" | gzip > "$FILE"
find "$BACKUP_DIR" -name "${DB_NAME}-*.sql.gz" -mtime +"$KEEP_DAYS" -delete
echo "Backup written: $FILE"
