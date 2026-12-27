#!/usr/bin/env bash
# Live check: the saved Ghost table lists survive a plug-in update, a restart and a CREATE TABLE.
#   suite/upgrade-lists.sh <old-ghost.jar> <new-ghost.jar>
# Phases, one real DBeaver (Xvfb) each, state folder kept between them:
#   1 old jar: type a table prefix, the table list is read from the server and saved (lookups/*.tsv)
#   2 new jar: restart, the saved list is read back; a script runs CREATE TABLE; the saved list must stay
#   3 new jar: restart again, the list is still read back
# Needs: DBEAVER_DIR (unpacked DBeaver CE), MYSQL_JAR (mysql-connector-j), a MySQL/MariaDB at 127.0.0.1:3306 with user sg/sg
# (all privileges) and database acc with at least 1000 tables, Xvfb on DISPLAY (default :99) with openbox, xdotool,
# python3, the Ghost repository next to this one (its qa/stand/setup.sh builds the workspace). Delay: DELAY_MS (default 150 each way).
set -uo pipefail
OLD=$(realpath "$1"); NEW=$(realpath "$2")
: "${DBEAVER_DIR:?}" "${MYSQL_JAR:?}"
HERE=$(cd "$(dirname "$0")" && pwd); REPOS=${REPOS:-$(cd "$HERE/../.." && pwd)}
RIG=${RIG:-/tmp/platypus-upgrade-lists}; export RIG DISPLAY=${DISPLAY:-:99} KIND=mysql PORT=3309
export CUSTOM='{"database.editor.separate.connection":"true","database.meta.separate.connection":"false"}'
export JAVA_TOOL_OPTIONS="${JAVA_TOOL_OPTIONS:-} -Dsqlghost.slowMs=0"
WS=$RIG/home/.local/share/DBeaverData/workspace6; LOG=$WS/.metadata/.log
LOOKUPS=$WS/.metadata/.plugins/dev.sqlghost.dbeaver/lookups
fail=0; check() { if eval "$2"; then printf 'PASS %s\n' "$1"; else printf 'FAIL %s\n' "$1"; fail=1; fi; }
rm -rf "$RIG"; mkdir -p "$RIG/drv/drivers/maven/maven-central/com.mysql"
cp -r "$DBEAVER_DIR" "$RIG/dbeaver"; cp "$MYSQL_JAR" "$RIG/drv/drivers/maven/maven-central/com.mysql/mysql-connector-j-8.4.0.jar"
# The stand's workspace set-up, with a plain MySQL driver in place of the StarRocks one.
sed -e 's#provider id="starrocks"#provider id="mysql"#' -e 's#id="sr_local"#id="my_local"#' -e 's#com.starrocks.cj.jdbc.Driver#com.mysql.cj.jdbc.Driver#' \
    -e 's#com.starrocks/starrocks-connector-j-1.1.2.jar#com.mysql/mysql-connector-j-8.4.0.jar#' -e 's#"driver":"mysql8"#"driver":"my_local"#' \
    "$REPOS/dbeaver-sql-autocomplete/qa/stand/setup.sh" >"$RIG/setup.sh"
sed 's/9030/3306/' "$REPOS/dbeaver-sql-autocomplete/qa/stand/delayproxy.py" >"$RIG/proxy.py"
python3 "$RIG/proxy.py" "${DELAY_MS:-150}" & PROXY=$!; trap 'kill $PROXY 2>/dev/null; pkill -f "$RIG/app" 2>/dev/null' EXIT
bash "$RIG/setup.sh" "$OLD" >/dev/null 2>&1 || { echo "FAIL set-up"; exit 1; }
VER=$(unzip -p "$OLD" META-INF/MANIFEST.MF | tr -d "\r" | sed -n "s/^Bundle-Version: //p")
swap() { cp "$1" "$RIG/app/plugins/dev.sqlghost.dbeaver_$VER.jar"; }   # the update: same bundle id, other code, same state folder
start() { : >"$LOG"; (cd "$RIG/app" && HOME=$RIG/home NO_AT_BRIDGE=1 setsid ./dbeaver -nosplash -consoleLog >"$RIG/dbeaver.log" 2>&1 &); sleep 55
  xdotool mousemove 656 397 click 1; sleep 2; }       # "Choose file action" dialog of a fresh workspace, harmless later
stop() { pkill -TERM -f "$RIG/app"; for i in $(seq 20); do pgrep -f "$RIG/app" >/dev/null || break; sleep 1; done; pkill -9 -f "$RIG/app"; sleep 2; }
script() { xdotool mousemove 48 189 click 1; sleep 1; xdotool key ctrl+bracketright; sleep 20; xdotool mousemove 600 300 click 1; sleep 1; }
type_text() { xdotool type --delay 80 "$1"; sleep "${2:-15}"; xdotool key Escape; sleep 1; xdotool key Escape; }
names() { cat "$LOOKUPS"/*.tsv 2>/dev/null | awk -F'\t' 'NF>5 && $5=="" {print NF-5}' | sort -n | tail -1; }
seeded() { grep -c "SQL Ghost cache seeded .*entries=[1-9]" "$LOG"; }

echo "== 1 old version fills the cache"; start; script; type_text "select * from tbl_12"; sleep 6; stop
N1=$(names); check "old version saved a table list ($N1 names)" '[ "${N1:-0}" -ge 1000 ]'
echo "== 2 update, restart, CREATE TABLE"; swap "$NEW"; start; script; type_text "select * from tbl_12" 12
check "updated version read the saved list back" '[ "$(seeded)" -ge 1 ]'
xdotool key ctrl+a BackSpace; type_text "create table acc.zz_upgrade_probe (a int)" 3; xdotool key ctrl+Return; sleep 10
check "the CREATE TABLE ran" '[ "$(mysql -uroot -N -e "select count(*) from information_schema.tables where table_name=\"zz_upgrade_probe\"")" = 1 ]'
S1=$(seeded); xdotool key ctrl+a BackSpace; type_text "select * from tbl_12" 12; sleep 5; N2=$(names); S2=$(seeded); stop
# Before the fix a CREATE deleted the saved lists: the next lookup had nothing to seed from and listed every table again.
check "after CREATE TABLE the saved list seeds the next lookup again ($S1 -> $S2)" '[ "$S2" -gt "$S1" ]'
check "the saved list is still on disk ($N2 names)" '[ "${N2:-0}" -ge "${N1:-1}" ]'
echo "== 3 restart again"; start; script; type_text "select * from tbl_12" 12
check "the list is read back after the CREATE" '[ "$(seeded)" -ge 1 ]'
stop; mysql -uroot -e 'drop table if exists acc.zz_upgrade_probe'
[ $fail = 0 ] && echo "upgrade-lists: all passed" || { echo "upgrade-lists: FAILED"; exit 1; }
