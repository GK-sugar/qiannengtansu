#!/usr/bin/env bash
# 黔能碳溯 · 后端构建（Linux / WSL / macOS）
# 用法：scripts/build-backend.sh [--clean]
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
CLEAN=0
[ "${1:-}" = "--clean" ] && CLEAN=1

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

JAVA17="$(find_java17)" || { echo "[build] 未找到 JDK 17，请设置 JAVA_HOME" >&2; exit 1; }
export JAVA_HOME="$JAVA17"
export PATH="$JAVA_HOME/bin:$PATH"
echo "[build] JAVA_HOME=$JAVA_HOME"
java -version

cd "$ROOT/backend"
if [ "$CLEAN" = "1" ]; then
  mvn -DskipTests clean package
else
  mvn -DskipTests package
fi
