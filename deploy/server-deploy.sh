#!/usr/bin/env bash
# Runs ON THE SERVER (the GitHub workflow calls it). Swaps in the new jar, restarts, checks, and rolls back if it fails.
set -euo pipefail
APP=/opt/zuzukidsclub
cd "$APP"
[ -f app.jar.new ] || { echo "No app.jar.new found"; exit 1; }

[ -f app.jar ] && cp -f app.jar app.jar.prev
mv -f app.jar.new app.jar
sudo systemctl restart zuzukidsclub

echo "Waiting for the shop to start..."
for i in $(seq 1 40); do
  code=$(curl -s -o /dev/null -w '%{http_code}' http://127.0.0.1:8080/robots.txt || true)
  if [ "$code" = "200" ]; then echo "Shop is up (after about $((i*3)) seconds)."; exit 0; fi
  sleep 3
done

echo "The new version did not start. Rolling back."
if [ -f app.jar.prev ]; then
  mv -f app.jar.prev app.jar
  sudo systemctl restart zuzukidsclub
fi
sudo journalctl -u zuzukidsclub -n 60 --no-pager || true
exit 1
