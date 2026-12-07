#!/usr/bin/env bash
# 黔能碳溯 · MySQL 备份（Linux / WSL / macOS）
# 用法： deploy/backup.sh [输出目录]
# 依赖变量（可来自 deploy/.env 或环境）：MYSQL_BACKUP_HOST/PORT/USER/PASSWORD、MYSQL_DB
# 密码写入 600 权限临时 option file，不出现在进程参数中。
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
ENV_FILE="${ENV_FILE:-$SCRIPT_DIR/.env}"
if [ -f "$ENV_FILE" ]; then
  set -a
  # shellcheck disable=SC1090
  . "$ENV_FILE"
  set +a
fi

DB_HOST="${MYSQL_BACKUP_HOST:-${MYSQL_HOST:-127.0.0.1}}"
DB_PORT="${MYSQL_BACKUP_PORT:-${MYSQL_PORT:-3306}}"
DB_USER="${MYSQL_BACKUP_USER:-root}"
DB_PASS="${MYSQL_BACKUP_PASSWORD:-${MYSQL_APP_PASSWORD:-${MYSQL_PASSWORD:-}}}"
DB_NAME="${MYSQL_DB:-qnct}"
OUT_DIR="${1:-$SCRIPT_DIR/backups}"

for bin in mysqldump sha256sum; do
  command -v "$bin" >/dev/null 2>&1 || { echo "[backup] 缺少命令：$bin" >&2; exit 1; }
done

mkdir -p "$OUT_DIR"
STAMP="$(date +%Y%m%d_%H%M%S)"
OUT_FILE="$OUT_DIR/${DB_NAME}_${STAMP}.sql"

CNF_FILE="$(mktemp)"
cleanup() { rm -f "$CNF_FILE"; }
trap cleanup EXIT
chmod 600 "$CNF_FILE"
printf '[client]\npassword="%s"\n' "$(printf '%s' "$DB_PASS" | sed 's/\\/\\\\/g; s/"/\\"/g')" > "$CNF_FILE"

echo "[backup] dumping ${DB_NAME} from ${DB_HOST}:${DB_PORT} -> ${OUT_FILE}"
mysqldump \
  --defaults-extra-file="$CNF_FILE" \
  --host="$DB_HOST" --port="$DB_PORT" --user="$DB_USER" \
  --single-transaction --routines --triggers --events \
  --set-gtid-purged=OFF --no-tablespaces --hex-blob \
  --default-character-set=utf8mb4 \
  --result-file="$OUT_FILE" "$DB_NAME"

( cd "$OUT_DIR" && sha256sum "$(basename "$OUT_FILE")" > "$(basename "$OUT_FILE").sha256" )
echo "[backup] done: $OUT_FILE"
echo "[backup] sha256: $(cat "$OUT_FILE.sha256")"
