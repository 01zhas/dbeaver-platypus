#!/usr/bin/env bash
# Install smoke test in a disposable copy of DBeaver: Platypus pulls the latest of every suite plug-in from the
# channel's update sites (network needed), then uninstalls cleanly. Usage: DBEAVER_DIR=<unpacked dbeaver> tools/smoke.sh [stable|beta]
set -euo pipefail
cd "$(dirname "$0")/.."
CH=${1:-stable}; : "${DBEAVER_DIR:?}"
W=$(mktemp -d); trap 'rm -rf "$W"' EXIT
cp -r "$DBEAVER_DIR" "$W/app"; V=$(cat build/version.txt)
python3 tools/site.py "$W/site" build/p2 "$V" >/dev/null
# EXTRA_REPOS="/path/a.zip /path/b.zip": local p2 ZIPs added to the channel (plug-ins without a published site yet).
for z in ${EXTRA_REPOS:-}; do
  sed -i "s|  </children>|    <child location='jar:file:$z!/'/>\n  </children>|; s|<children size='\([0-9]*\)'>|<children size='__N__'>|" "$W/site/$CH/compositeContent.xml" "$W/site/$CH/compositeArtifacts.xml"
done
for f in "$W/site/$CH/compositeContent.xml" "$W/site/$CH/compositeArtifacts.xml"; do
  sed -i "s/__N__/$(grep -c '<child ' "$f")/" "$f"; done
L=$(ls "$W"/app/plugins/org.eclipse.equinox.launcher_*.jar | head -1)
P=$(sed -n 's/^eclipse.p2.profile=//p' "$W/app/configuration/config.ini")
JAVA=java; [ -x "$DBEAVER_DIR/jre/bin/java" ] && JAVA="$W/app/jre/bin/java"  # the Office feature needs the Java 25 that DBeaver bundles
dir() { $JAVA -jar "$L" -nosplash -data "$W/ws" -application org.eclipse.equinox.p2.director -destination "$W/app" -profile "$P" "$@"; }
B="$W/app/configuration/org.eclipse.equinox.simpleconfigurator/bundles.info"
dir -repository "file:$W/site/$CH" -installIU dev.platypus.feature.feature.group >"$W/i.log" 2>&1 || { tail -30 "$W/i.log"; exit 1; }
for b in dev.sqlghost.dbeaver dev.dataprofiler.dbeaver com.abapblog.verticaltabs org.jkiss.dbeaver.data.office ${EXPECT_EXTRA:-}; do
  grep -q "^$b," "$B" || { echo "FAIL: $b not installed"; exit 1; }; grep "^$b," "$B" | cut -d, -f1,2; done
dir -uninstallIU dev.platypus.feature.feature.group >"$W/u.log" 2>&1
! grep -q "^dev.sqlghost.dbeaver," "$B" || { echo "FAIL: dependency left after uninstall"; exit 1; }
echo "OK: install + uninstall ($CH)"
