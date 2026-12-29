#!/bin/sh
set -eu
umask 077
mkdir -p backups
out="backups/campus_connect-$(date +%Y%m%d-%H%M%S).sql"
MYSQL_PWD="${DB_PASSWORD:-}" mysqldump -u "${DB_USER:-root}" --single-transaction --no-tablespaces --hex-blob campus_connect > "$out"
gzip "$out"
echo "Saved $out.gz"
