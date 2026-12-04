#!/usr/bin/env bash
# 为本次运行创建独立容器目录，Ctrl+C 停止 Tomcat。
set -euo pipefail
cd "$(dirname "$0")/.."
: "${CATALINA_HOME:?请设置为 Tomcat 10.1.62 安装目录}"
if [[ -f .env ]]; then
  set -a
  source ./.env
  set +a
fi
: "${COURSE_DB_URL:?请先按 db/README.md 配置数据库环境变量}"
./scripts/build.sh
export CATALINA_BASE
CATALINA_BASE="$(mktemp -d "${TMPDIR:-/tmp}/course-system.XXXXXXXX")"
trap 'rm -rf "$CATALINA_BASE"' EXIT
mkdir -p "$CATALINA_BASE"/{logs,temp,webapps,work}
cp -R "$CATALINA_HOME/conf" "$CATALINA_BASE/"
cp target/course-system.war "$CATALINA_BASE/webapps/"
"$CATALINA_HOME/bin/catalina.sh" run
