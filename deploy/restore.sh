#!/usr/bin/env bash
# 黔能碳溯 · MySQL 恢复（Linux / WSL / macOS）
# 用法： deploy/restore.sh <backup.sql> [--no-pre-backup]
# 安全：先校验同名 .sha256；默认恢复前自动做一次当前库备份；密码走临时 option file。
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
ENV_FILE="${ENV_FILE:-$SCRIPT_DIR/.env}"
if [ -f "$ENV_FILE" ]; then
  set -a
  # shellcheck disable=SC1090
  . "$ENV_FILE"
  set +a
fi

if [ $# -lt 1 ]; then
  echo "用法：$0 <backup.sql> [--no-pre-backup]" >&2
  exit 2
fi
BACKUP_FILE="$1"
PRE_BACKUP=1
if [ "${2:-}" = "--no-pre-backup" ]; then PRE_BACKUP=0; fi
[ -f "$BACKUP_FILE" ] || { echo "[restore] 备份文件不存在：$BACKUP_FILE" >&2; exit 1; }

BACKUP_DIR="$(cd "$(dirname "$BACKUP_FILE")" && pwd)"
BACKUP_BASE="$(basename "$BACKUP_FILE")"
SHA_FILE="$BACKUP_DIR/${BACKUP_BASE}.sha256"
[ -f "$SHA_FILE" ] || { echo "[restore] 缺少校验文件：$SHA_FILE" >&2; exit 1; }
( cd "$BACKUP_DIR" && sha256sum -c "$(basename "$SHA_FILE")" )

DB_HOST="${MYSQL_BACKUP_HOST:-${MYSQL_HOST:-127.0.0.1}}"
DB_PORT="${MYSQL_BACKUP_PORT:-${MYSQL_PORT:-3306}}"
DB_USER="${MYSQL_BACKUP_USER:-root}"
DB_PASS="${MYSQL_BACKUP_PASSWORD:-${MYSQL_APP_PASSWORD:-${MYSQL_PASSWORD:-}}}"
DB_NAME="${MYSQL_DB:-qnct}"

if [ "$PRE_BACKUP" = "1" ]; then
  echo "[restore] 恢复前自动备份当前库"
  "$SCRIPT_DIR/backup.sh" "$BACKUP_DIR"
fi

command -v mysql >/dev/null 2>&1 || { echo "[restore] 缺少 mysql 客户端" >&2; exit 1; }
CNF_FILE="$(mktemp)"
cleanup() { rm -f "$CNF_FILE"; }
trap cleanup EXIT
chmod 600 "$CNF_FILE"
printf '[client]\npassword="%s"\n' "$(printf '%s' "$DB_PASS" | sed 's/\\/\\\\/g; s/"/\\"/g')" > "$CNF_FILE"

echo "[restore] importing $BACKUP_FILE into $DB_NAME"
mysql --defaults-extra-file="$CNF_FILE" \
  --host="$DB_HOST" --port="$DB_PORT" --user="$DB_USER" \
  --default-character-set=utf8mb4 "$DB_NAME" < "$BACKUP_FILE"

COUNT=$(mysql --defaults-extra-file="$CNF_FILE" --host="$DB_HOST" --port="$DB_PORT" \
  --user="$DB_USER" -N -B "$DB_NAME" \
  -e "SELECT COUNT(*) FROM information_schema.tables WHERE table_schema=DATABASE() AND table_type='BASE TABLE'")
echo "[restore] done, table count=${COUNT}"
