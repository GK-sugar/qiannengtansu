#!/usr/bin/env bash
# 黔能碳溯 · 后端启动（Linux / WSL / macOS）
# 用法：scripts/start-backend.sh
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
ENV_FILE="$ROOT/backend/.env"
if [ -f "$ENV_FILE" ]; then
  set -a
  # shellcheck disable=SC1090
  . "$ENV_FILE"
  set +a
  echo "[start] loaded $ENV_FILE"
else
  echo "[start] backend/.env not found; ensure required environment variables are set"
fi

find_java17() {
  local candidate
  for candidate in "${JAVA_HOME:-}" /usr/lib/jvm/*17* /opt/java/*17*; do
    [ -n "$candidate" ] && [ -x "$candidate/bin/java" ] || continue
    if "$candidate/bin/java" -version 2>&1 | head -1 | grep -qE '"(17|1\.17)'; then
      echo "$candidate"; return 0
    fi
  done
  if command -v java >/dev/null 2>&1 && java -version 2>&1 | head -1 | grep -qE '"(17|1\.17)'; then
    dirname "$(dirname "$(readlink -f "$(command -v java)")")"
    return 0
  fi
  return 1
}

JAVA17="$(find_java17)" || { echo "[start] 未找到 JDK 17，请设置 JAVA_HOME" >&2; exit 1; }
JAR="$ROOT/backend/target/qnct-backend.jar"
[ -f "$JAR" ] || { echo "[start] jar 不存在，请先运行 scripts/build-backend.sh" >&2; exit 1; }

echo "[start] JAVA_HOME=$JAVA17"
exec "$JAVA17/bin/java" -jar "$JAR"
