#!/usr/bin/env bash
# Run once on the server:  sudo bash install-backup.sh   (daily database + uploads backup at 2 AM, kept 14 days)
set -euo pipefail
cat > /usr/local/bin/zuzu-backup <<'SH'
#!/usr/bin/env bash
set -euo pipefail
val() { grep -E "^$1=" /etc/zuzukidsclub.env | head -n1 | cut -d= -f2- | sed -e 's/^"//' -e 's/"$//'; }
DIR=/var/backups/zuzukidsclub; mkdir -p "$DIR"; chmod 700 "$DIR"; DAY=$(date +%F)
DB=$(val DB_NAME || true); DB=${DB:-toysdb}
MYSQL_PWD="$(val DB_PASSWORD || true)" mysqldump -u "$(val DB_USER || echo root)" --single-transaction --no-tablespaces "$DB" | gzip > "$DIR/db-$DAY.sql.gz"
if [ -d /opt/zuzukidsclub/uploads ]; then tar -czf "$DIR/uploads-$DAY.tar.gz" -C /opt/zuzukidsclub uploads; fi
find "$DIR" -type f -mtime +14 -delete
SH
chmod 700 /usr/local/bin/zuzu-backup
echo "0 2 * * * root /usr/local/bin/zuzu-backup" > /etc/cron.d/zuzu-backup
/usr/local/bin/zuzu-backup && ls -lh /var/backups/zuzukidsclub
