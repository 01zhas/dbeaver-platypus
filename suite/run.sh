#!/usr/bin/env bash
# Platypus suite: one run over every plug-in of the ecosystem.
#   suite/run.sh [unit|live|all]        default all; results in suite/out/ (results.tsv, coverage.md)
#   unit  every plug-in's own tests (from its repository, so each plug-in stays independently releasable)
#   live  all plug-ins installed TOGETHER in a disposable copy of DBeaver under Xvfb; cross-plug-in scenarios
# Needs: DBEAVER_DIR (unpacked DBeaver CE, Linux), JDK 21, xvfb-run; JUNIT_DIR (junit-4.13.2 + hamcrest) for MC/JT;
# SQLITE_JAR for SGT standard. Plug-in repositories are siblings of this one (override: REPOS=<dir>).
# Plug-in sources are only read; DBeaver and workspaces are throw-away copies (never an installed DBeaver).
set -uo pipefail
HERE=$(cd "$(dirname "$0")" && pwd); REPOS=${REPOS:-$(cd "$HERE/../.." && pwd)}
: "${DBEAVER_DIR:?set DBEAVER_DIR to an unpacked DBeaver CE (Linux)}"
OUT=${OUT:-$HERE/out}; mkdir -p "$OUT"; MODE=${1:-all}
[ -n "${JAVA_HOME:-}" ] && export PATH="$JAVA_HOME/bin:$PATH"  # DBeaver 26.3 plug-ins are Java 25 class files: build with a JDK 25
export DBEAVER_PLUGIN_DIR=$DBEAVER_DIR/plugins JUNIT_DIR=${JUNIT_DIR:-/opt/gradle-8.14.3/lib}
REPLAY_ONLY=${REPLAY_ONLY:-wt}
# Windows (Git Bash on a runner): native launcher names and paths; there is no Xvfb and no xdotool, the runner has a desktop.
IS_WIN=0; case "$(uname -s)" in MINGW*|MSYS*|CYGWIN*) IS_WIN=1 ;; esac
p() { if [ $IS_WIN = 1 ]; then cygpath -m "$1"; else printf '%s' "$1"; fi; }
Q=${QUALIFIER:-$(date -u +%Y%m%d%H%M)}; export QUALIFIER=$Q
R_SGT=$REPOS/dbeaver-sql-autocomplete R_DP=$REPOS/dbeaver-data-profiler R_WT=$REPOS/dbeaver-workspace-tabs
R_MC=$REPOS/dbeaver-multi-caret R_JT=$REPOS/dbeaver-json-tools
log() { printf '==> %s\n' "$*"; }

# The plug-ins' own unit tiers put DBeaver's plug-in jars on a plain class path; with 26.3.1's jars that fails with "signer
# information does not match" (Workspace Tabs 35 tests, Ghost standard). UNIT_DBEAVER_DIR (default DBEAVER_DIR) lets the unit tier use 26.2.4.
unit() {
  : >"$OUT/unit.tsv"
  local _dd=$DBEAVER_DIR _dp=${DBEAVER_PLUGIN_DIR:-}   # the override must not leak into the live and replay tiers
  trap 'DBEAVER_DIR=$_dd; if [ -n "$_dp" ]; then DBEAVER_PLUGIN_DIR=$_dp; else unset DBEAVER_PLUGIN_DIR; fi; trap - RETURN' RETURN
  export DBEAVER_DIR=${UNIT_DBEAVER_DIR:-$DBEAVER_DIR} DBEAVER_PLUGIN_DIR=${UNIT_DBEAVER_DIR:-$DBEAVER_DIR}/plugins
  one() { # id dir command...
    local id=$1 dir=$2; shift 2
    local skip=""; log "unit $id"; ( cd "$dir" && "$@" ) >"$OUT/unit-$id.log" 2>&1; local rc=$?
    # Running as root, the OS ignores read-only directories: SGT's one write-failure test cannot fail. Not a defect, counted as skipped.
    if [ $rc != 0 ] && [ "$(id -u)" = 0 ] && grep -q '\[ *1 tests failed' "$OUT/unit-$id.log" \
       && grep -q 'clearingLearnedValuesReportsAFailedWrite.*✘' "$OUT/unit-$id.log"; then rc=0; skip=" (1 uid-0 artefact skipped)"; else skip=""; fi
    local n; n=$(grep -hoE '\[ *[0-9]+ tests successful|OK \([0-9]+ tests\)|[0-9]+ passed|PASS(ED)?: *[0-9]+' "$OUT/unit-$id.log" | tail -1)
    printf '%s\t%s\t%s\n' "U-$id" "$([ $rc = 0 ] && echo PASS || echo FAIL)" "${n:-exit $rc}$skip" >>"$OUT/unit.tsv"
  }
  one MC "$R_MC" bash build.sh test
  one JT "$R_JT" bash build.sh test
  one DP "$R_DP" bash build.sh test
  one WT "$R_WT" bash build.sh test
  [ -n "${SQLITE_JAR:-}" ] && one SGT "$R_SGT" bash -c './build.sh && xvfb-run -a -s "-screen 0 1600x1000x24" ./test.sh standard' \
    || one SGT "$R_SGT" bash -c './build.sh && QA_JAR=build/sql-ghost-text-experimental.jar ./test.sh fast ContextTest RankingTest CompletionCacheTest'
}

publish() { # sourcedir repodir : p2 repository from build/p2src with the DBeaver publisher
  rm -rf "$2"; mkdir -p "$2"
  "$DBEAVER_DIR/dbeaver" -nosplash -consoleLog -data "$OUT/pub-ws" -application org.eclipse.equinox.p2.publisher.FeaturesAndBundlesPublisher \
    -metadataRepository "file:$2" -artifactRepository "file:$2" -source "$1" -compress -publishArtifacts >>"$OUT/build.log" 2>&1
}

build_all() {
  log "build plug-ins (qualifier $Q)"; : >"$OUT/build.log"
  ( cd "$R_MC" && bash build.sh package ) >>"$OUT/build.log" 2>&1 || return 1
  ( cd "$R_JT" && bash build.sh package ) >>"$OUT/build.log" 2>&1 || return 1
  ( cd "$R_DP" && DBEAVER_DIR=$DBEAVER_DIR bash tools/package.sh ) >>"$OUT/build.log" 2>&1 || return 1
  # WT's own package.sh needs Docker for the publisher step only: reuse its steps, publish natively.
  ( cd "$R_WT" && ( bash tools/package.sh || true ) >/dev/null 2>&1; [ -d build/p2src ] ) >>"$OUT/build.log" 2>&1 || return 1
  publish "$R_WT/build/p2src" "$R_WT/build/p2"
  ( cd "$R_SGT" && ./build.sh && python3 packaging/package.py ) >>"$OUT/build.log" 2>&1 || return 1
}

# Disposable DBeaver with all five plug-ins installed together. Sets W (temp dir), A (app), WS (workspace), S (settings dir).
setup_app() {
  [ -n "${SKIP_BUILD:-}${ZIP_REPO:-}${PREBUILT:-}" ] || build_all || { echo "build failed, see $OUT/build.log"; printf 'L-BUILD\tFAIL\tsee build.log\n' >"$OUT/live.tsv"; return 1; }
  W=$(mktemp -d); cp -r "$DBEAVER_DIR" "$W/app"; A=$W/app; WS=$W/data/workspace6
  GUI=$A/dbeaver; CON=$A/dbeaver; [ $IS_WIN = 1 ] && { GUI=$A/dbeaver.exe; CON=$A/dbeaverc.exe; }
  dir() { "$CON" -nosplash -consoleLog -application org.eclipse.equinox.p2.director "$@" -data "$(p "$W/dws")" -vmargs -Declipse.p2.mirrors=false >>"$OUT/director.log" 2>&1; }
  : >"$OUT/director.log"
  if [ -n "${ZIP_REPO:-}" ]; then # ZIP mode: test a finished Platypus (unpacked Portable ZIP or its p2 repository) instead of the repositories
    dir -repository "file:$ZIP_REPO" -installIU dev.platypus.feature.feature.group \
      || { tail -20 "$OUT/director.log"; printf 'L-INSTALL\tFAIL\tplatypus feature from ZIP_REPO\n' >"$OUT/live.tsv"; return 1; }
    printf 'L-INSTALL\tPASS\tPlatypus feature installed from %s\n' "$ZIP_REPO" >"$OUT/live-install.tsv"
  else
  local repos
  if [ -n "${PREBUILT:-}" ]; then # p2 repositories built elsewhere (Linux job): $PREBUILT/{mc,jt,dp,wt,sgt}
    repos="file:$(p "$PREBUILT")/mc,file:$(p "$PREBUILT")/jt,file:$(p "$PREBUILT")/dp,file:$(p "$PREBUILT")/wt,file:$(p "$PREBUILT")/sgt"
  else
  repos="file:$R_MC/build/p2,file:$R_JT/build/p2,file:$R_DP/build/p2,file:$R_WT/build/p2,jar:file:$(ls -t "$R_SGT"/build/sql-ghost-text-*-p2.zip | head -1)!/"
  fi
  local ius="" f; for f in "SGT dev.sqlghost.dbeaver.feature.feature.group" "DP dev.dataprofiler.feature.feature.group" "WT com.abapblog.verticaltabs.feature.feature.group" "MC dev.multicaret.feature.feature.group" "JT dev.jsontools.feature.feature.group"; do
    case " ${WITHOUT:-} " in *" ${f%% *} "*) ;; *) ius="$ius,${f#* }" ;; esac; done
  dir -repository "$repos" -installIU "${ius#,}" \
    || { tail -20 "$OUT/director.log"; printf 'L-INSTALL\tFAIL\tp2 director\n' >"$OUT/live.tsv"; return 1; }
  printf 'L-INSTALL\tPASS\tfive features installed together\n' >"$OUT/live-install.tsv"
  fi
  printf '\n%s\n' -Duser.home="$(p "$W")" -Duser.language=en -Duser.country=US -Dosgi.nl=en_US -Dproduct.config.disable=true -Djava.awt.headless=true -Xmx2g >>"$A/dbeaver.ini"
  S=$WS/.metadata/.plugins/org.eclipse.core.runtime/.settings; mkdir -p "$S" "$WS/General/Scripts" "$WS/General/.dbeaver" "$WS/.metadata/.config"
  printf '%s\n' eclipse.preferences.version=1 sample.database.canceled=true ui.show.tip.of.the.day.on.startup=false \
    tipOfTheDayInitializer.notFirstRun=true ui.auto.update.check=false database.editor.connect.on.activate=false >"$S/org.jkiss.dbeaver.core.prefs"
  cp "$S/org.jkiss.dbeaver.core.prefs" "$S/org.jkiss.dbeaver.ui.app.standalone.prefs"
  # Ghost's first-run dialog is application-modal: seed the answers the dialog would give.
  printf '%s\n' eclipse.preferences.version=1 welcomeSeen=true providerPrompted=true completionProvider=ghost >"$S/dev.sqlghost.dbeaver.prefs"
}

# add_bundle <name> <version> <manifest> <plugin.xml> <classes-dir>: a test-only bundle, added to the throw-away copy only.
add_bundle() {
  cp "$4" "$5/plugin.xml"
  jar --create --file "$A/plugins/$1_$2.jar" --manifest "$3" -C "$5" .
  printf '%s\n' "$1,$2,plugins/$1_$2.jar,4,true" >>"$A/configuration/org.eclipse.equinox.simpleconfigurator/bundles.info"
}

# itest_bundle <repo-itest-dir> <symbolic-name>: compile a plug-in's own integration-test bundle (its itest/ folder).
itest_bundle() {
  local d=$1 sn=$2 c cp; c=$(mktemp -d -p "$W")
  # p2 puts the installed plug-ins (the ones under test) into a bundle pool below configuration/, not into plugins/
  cp="$A/plugins/*:$(find "$A/configuration" -type d -name plugins | sed 's|$|/*|' | paste -sd:)"
  javac --release 21 -nowarn -proc:none -cp "$cp" -d "$c" $(find "$d/src" -name '*.java') 2>&1 | grep -v '^Picked\|^Note' | head -5
  sed "s/\.qualifier/.0/" "$d/META-INF/MANIFEST.MF" >"$W/$sn.mf"
  add_bundle "$sn" 1.0.0.0 "$W/$sn.mf" "$d/plugin.xml" "$c"
}

start_x() { [ $IS_WIN = 1 ] && return 0; export DISPLAY=:98 NO_AT_BRIDGE=1; Xvfb :98 -screen 0 1600x1000x24 -nolisten tcp >"$OUT/xvfb.log" 2>&1 & XV=$!
  sleep 2; openbox >"$OUT/openbox.log" 2>&1 & OB=$!; }
stop_x() { [ $IS_WIN = 1 ] || kill $OB $XV 2>/dev/null; true; }

# ZIP_REPO=<dir>: test a finished Platypus (p2 repository of the Portable ZIP); COMPILE_CP=<plugins dir> compiles the test bundle
# against other DBeaver plug-ins than the ones run (a JDK older than the run DBeaver's Java cannot read its classes).
# WITHOUT="DP JT": leave these plug-ins out (negative run: the scenarios of a missing plug-in must FAIL).
live() {
  setup_app || return 1; trap 'rm -rf "$W"' RETURN
  mkdir -p "$W/itc"; javac --release 21 -nowarn -proc:none -cp "$(p "${COMPILE_CP:-$A/plugins}")/*" -d "$(p "$W/itc")" $(find "$HERE/it/src" -name '*.java') 2>&1 | grep -v '^Picked'
  add_bundle dev.platypus.suite.it 1.0.0 "$HERE/it/META-INF-MANIFEST.MF" "$HERE/it/plugin.xml" "$W/itc"
  rm -f "$OUT/live.tsv"; log "live DBeaver under Xvfb"; start_x
  local dbenv=()
  local pg=0; pg_isready -q -h dpdb 2>/dev/null && pg=1
  if [ $pg = 1 ] || [ -n "${SR_PORT:-}" ]; then
    python3 -I "$HERE/dp-seed.py" "$WS/General"; dbenv=(PLATYPUS_SUITE_DB=1)
    [ -n "${SR_PORT:-}" ] && dbenv+=(PLATYPUS_SUITE_SR=1)
    [ $pg = 1 ] || dbenv+=(PLATYPUS_SUITE_NOPG=1)
    [ -n "${DRIVER_CACHE:-}" ] && { mkdir -p "$W/.local/share/DBeaverData/drivers/maven"; cp -R "$DRIVER_CACHE/." "$W/.local/share/DBeaverData/drivers/maven/"; }
  else echo "no PostgreSQL at dpdb:5432 (suite/pg-setup.sh) and no SR_PORT: the user-action scenarios are skipped"; fi
  ( while :; do w=$(xdotool search --name "Driver settings" 2>/dev/null | head -1); [ -n "$w" ] && xdotool windowactivate "$w" key Return; sleep 2; done ) & local dw=$!
  ( sleep $(( ${LIVE_TIMEOUT:-420} - 8 )); scrot -o "$OUT/live-timeout.png" 2>/dev/null ) & local sw=$!
  env PLATYPUS_SUITE_OUT="$(p "$OUT")" PLATYPUS_SUITE_ONLY="${ONLY:-}" "${dbenv[@]}" timeout "${LIVE_TIMEOUT:-420}" "$GUI" -nosplash -data "$(p "$WS")" -consoleLog >"$OUT/live-dbeaver.log" 2>&1
  kill $dw $sw 2>/dev/null; stop_x
  # DRIVER_CACHE_OUT=<dir>: keep the JDBC drivers DBeaver downloaded, to pass as DRIVER_CACHE to the next run (driver classes load only after a restart)
  [ -n "${DRIVER_CACHE_OUT:-}" ] && mkdir -p "$DRIVER_CACHE_OUT" && cp -R "$W/.local/share/DBeaverData/drivers/maven/." "$DRIVER_CACHE_OUT/" 2>/dev/null
  [ -f "$OUT/live.tsv" ] || printf 'L-RUN\tFAIL\tno result file; see live-dbeaver.log\n' >"$OUT/live.tsv"
}

# Replay: each plug-in's own real-DBeaver integration suite (its itest/ folder), run in the SAME DBeaver that has all
# five plug-ins installed. Needs PostgreSQL at dpdb:5432 (user dp, db dp, tools/it/fixture.sql of Data Profiler, statement
# log at /dblog/pg.log); see suite/pg-setup.sh.
replay() {
  setup_app || return 1; trap 'rm -rf "$W"' RETURN
  : >"$OUT/replay.tsv"
  start_x
  [ "$REPLAY_ONLY" != "${REPLAY_ONLY#*dp}" ] && pg_isready -q -h dpdb && replay_dp
  [ "$REPLAY_ONLY" != "${REPLAY_ONLY#*wt}" ] && replay_wt
  stop_x
}

# Answers the dialogs DBeaver shows to every fresh profile ("Download driver files", 26.3's "Choose file action" for -f).
dialog_watch() { while :; do for t in "Driver settings" "Choose file action"; do
  w=$(xdotool search --name "$t" 2>/dev/null | head -1); [ -n "$w" ] && xdotool windowactivate "$w" key Return; done; sleep 2; done; }

# Workspace Tabs' own live suite (its itest/ folder, phases of tools/it/live.sh) in the all-plug-ins DBeaver, on a fresh
# workspace with its own seed. Closing a phase's DBeaver uses the window's close shortcut, as live.sh does.
replay_wt() {
  local o=$OUT/wt WS2=$W/ws-wt; rm -rf "$o"; mkdir -p "$o" "$WS2/General/.dbeaver" "$WS2/General/Scripts" "$WS2/.metadata/.config"
  itest_bundle "$R_WT/itest" com.abapblog.verticaltabs.it
  local S2=$WS2/.metadata/.plugins/org.eclipse.core.runtime/.settings; mkdir -p "$S2"; cp "$S"/*.prefs "$S2/"
  printf '%s\n' eclipse.preferences.version=1 REUSE_OPEN_EDITORS_BOOLEAN=false >"$S2/org.eclipse.ui.workbench.prefs"
  python3 -I "$R_WT/tools/it/seed.py" "$WS2/General"
  export WORKSPACETABS_ITEST=1 WORKSPACETABS_OUT=$o
  dialog_watch & local dw=$!
  for ph in ${WT_PHASES:-main restart closefolder closerestart disk console}; do
    echo "$ph" >"$o/phase"; rm -f "$o/it-$ph.done"
    if [ "$ph" = disk ] || [ "$ph" = console ]; then unset WORKSPACETABS_NODISKSYNC; else export WORKSPACETABS_NODISKSYNC=1; fi
    ( setsid "$A/dbeaver" -nosplash -data "$WS2" -f "$WS2/General/Scripts/acceptance.sql" >>"$o/dbeaver.log" 2>&1 & )
    # a phase is over when its .done file appears or its report ends with "# DONE" (some phases only write the report)
    for _ in $(seq "${PHASE_TIMEOUT:-300}"); do [ -f "$o/it-$ph.done" ] && break; grep -q '^# DONE' "$o/it-$ph.txt" 2>/dev/null && break; sleep 1; done
    [ -f "$o/it-$ph.done" ] || grep -q '^# DONE' "$o/it-$ph.txt" 2>/dev/null || { echo "phase $ph TIMED OUT" >>"$o/timeouts.txt"; scrot -o "$o/timeout-$ph.png" 2>/dev/null; }
    w=$(xdotool search --name "^DBeaver " 2>/dev/null | head -1); [ -n "$w" ] && xdotool windowactivate --sync "$w" key alt+F4 2>/dev/null
    for _ in $(seq 40); do pgrep -f -- "-Dosgi.requiredJavaVersion" >/dev/null || break; sleep 1
      c=$(xdotool search --name "^Exit DBeaver" 2>/dev/null | head -1); [ -n "$c" ] && xdotool windowactivate --sync "$c" key shift+Tab space 2>/dev/null; done
    pkill -f -- "-Dosgi.requiredJavaVersion" || true
  done
  kill $dw 2>/dev/null; unset WORKSPACETABS_ITEST WORKSPACETABS_OUT WORKSPACETABS_NODISKSYNC
  python3 -I "$HERE/itest-results.py" WT "$o" >>"$OUT/replay.tsv"
}

run_phases() { # id-prefix envvar outdir-var phases...   (phase file + done file protocol of the plug-ins' own suites)
  local env=$1 outdir=$2; shift 2
  # DBeaver asks once "Download driver files" before the first connect of a fresh profile: answer it like a user would.
  dialog_watch &
  local dw=$!
  for ph in "$@"; do
    echo "$ph" >"$outdir/phase"; rm -f "$outdir/it-$ph.done"
    ( env "$env=1" "${env%_ITEST}_OUT=$outdir" setsid "$A/dbeaver" -nosplash -data "$WS" >>"$outdir/dbeaver.log" 2>&1 & )
    for _ in $(seq "${PHASE_TIMEOUT:-420}"); do [ -f "$outdir/it-$ph.done" ] && break; sleep 1; done
    [ -f "$outdir/it-$ph.done" ] || { echo "phase $ph TIMED OUT" >>"$outdir/timeouts.txt"; scrot -o "$outdir/timeout-$ph.png" 2>/dev/null; cp "$WS/.metadata/.log" "$outdir/eclipse-$ph.log" 2>/dev/null; }
    pkill -f -- "-Dosgi.requiredJavaVersion" || true
    for _ in $(seq 30); do pgrep -f -- "-Dosgi.requiredJavaVersion" >/dev/null || break; sleep 1; done
  done
  kill $dw 2>/dev/null
}

replay_dp() {
  local o=$OUT/dp; rm -rf "$o"; mkdir -p "$o"
  itest_bundle "$R_DP/itest" dev.dataprofiler.it
  # user.home is $W: DBeaver keeps downloaded driver jars in $W/.local/share/DBeaverData/drivers/maven; pre-filled from DRIVER_CACHE
  mkdir -p "$W/.local/share/DBeaverData/drivers/maven"; [ -n "${DRIVER_CACHE:-}" ] && cp -R "$DRIVER_CACHE/." "$W/.local/share/DBeaverData/drivers/maven/"
  python3 -I "$HERE/dp-seed.py" "$WS/General"
  run_phases DATAPROFILER_ITEST "$o" main
  cp /dblog/pg.log "$o/pg.log" 2>/dev/null
  python3 -I "$HERE/itest-results.py" DP "$o" >>"$OUT/replay.tsv"
}

RC=0
case $MODE in
  unit) rm -f "$OUT/unit.tsv"; unit ;;
  live) rm -f "$OUT"/live*.tsv; live || RC=1 ;;
  replay) rm -f "$OUT"/live*.tsv "$OUT/replay.tsv"; replay || RC=1 ;;
  all) rm -f "$OUT"/unit.tsv "$OUT"/live*.tsv "$OUT/replay.tsv"; unit; live || RC=1; replay || RC=1 ;;
  *) echo "usage: run.sh [unit|live|replay|all]"; exit 2 ;;
esac
# live-install.tsv + live.tsv are written by live() on success and failure alike (a build or install failure is a FAIL row).
cat "$OUT"/unit.tsv "$OUT"/live-install.tsv "$OUT"/live.tsv "$OUT"/replay.tsv 2>/dev/null >"$OUT/results.tsv"
python3 "$HERE/report.py" "$HERE/scenarios.tsv" "$OUT/results.tsv" >"$OUT/coverage.md"
cat "$OUT/coverage.md"
[ $RC = 0 ] && ! grep -q "	FAIL	" "$OUT/results.tsv"
