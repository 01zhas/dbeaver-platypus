#!/usr/bin/env bash
# Portable (offline) Platypus: ONE p2 repository ZIP holding Platypus and every plug-in it requires, installed with
# Help > Install New Software > Add > Archive, no update site and no network. Versions are pinned at build time.
#   DBEAVER_DIR=<unpacked dbeaver> tools/portable.sh SOURCE...
# SOURCE = unpacked p2 repository directory or repository URL of each suite plug-in (see README, "Portable").
set -euo pipefail
cd "$(dirname "$0")/.."
: "${DBEAVER_DIR:?set DBEAVER_DIR to an unpacked DBeaver}"; [ $# -gt 0 ] || { echo "usage: $0 SOURCE..."; exit 2; }
Q=${QUALIFIER:-$(date -u +%Y%m%d%H%M)}
VER=$(sed -n 's/.*version="\([0-9.]*\)\.qualifier".*/\1/p' feature/feature.xml | head -1)
rm -rf build/portable; mkdir -p build/portable/src build/portable/feat build/portable/p2
python3 tools/portable.py build/portable/src "$@" >build/portable/collected.txt
bash tools/bundle.sh build/portable/src "$Q"
sed "s/\.qualifier/.$Q/" feature/feature.xml > build/portable/feat/feature.xml
# Same feature as the online one, plus every plug-in of the suite whose update site does not exist yet.
for f in dev.multicaret.feature dev.jsontools.feature dev.searcheverywhere.feature; do
  grep -q "$f" build/portable/feat/feature.xml || sed -i "s|</requires>|   <import feature=\"$f\"/>\n   </requires>|" build/portable/feat/feature.xml
done
jar --create --file "build/portable/src/features/dev.platypus.feature_$VER.$Q.jar" -C build/portable/feat feature.xml
L=$(ls "$DBEAVER_DIR"/plugins/org.eclipse.equinox.launcher_*.jar | head -1)
java -jar "$L" -nosplash -consoleLog -data "$PWD/build/portable/ws" -application org.eclipse.equinox.p2.publisher.FeaturesAndBundlesPublisher \
  -metadataRepository "file:$PWD/build/portable/p2" -artifactRepository "file:$PWD/build/portable/p2" -source "$PWD/build/portable/src" \
  -compress -publishArtifacts >build/portable/publisher.log 2>&1 || { tail -30 build/portable/publisher.log; exit 1; }
cp LICENSE build/portable/p2/LICENSE.txt; cp docs/PORTABLE.txt build/portable/p2/README-PORTABLE.txt
Z="$PWD/build/platypus-$VER.$Q-portable.zip"; rm -f "$Z"
(cd build/portable/p2 && zip -qr "$Z" .); echo "$VER.$Q" > build/portable/version.txt
sha256sum "$Z"; ls -la "$Z"
