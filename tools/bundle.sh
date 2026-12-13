#!/usr/bin/env bash
# Compile the Platypus preferences bundle against DBEAVER_DIR and write it to $1/plugins (p2 publisher input); $2 = qualifier.
set -euo pipefail
cd "$(dirname "$0")/.."
OUT=$1; Q=$2; VER=$(sed -n 's/^Bundle-Version: \(.*\)\.qualifier/\1/p' plugin/META-INF/MANIFEST.MF)
rm -rf build/bundle && mkdir -p build/bundle/classes "$OUT/plugins"
javac --release 21 -nowarn -proc:none -cp "$DBEAVER_DIR/plugins/*" -d build/bundle/classes $(find plugin/src -name '*.java')
cp plugin/plugin.xml build/bundle/classes/; cp LICENSE build/bundle/classes/LICENSE.txt
sed "s/\.qualifier/.$Q/" plugin/META-INF/MANIFEST.MF > build/bundle/manifest.mf
jar --create --file "$OUT/plugins/dev.platypus.dbeaver_$VER.$Q.jar" --manifest build/bundle/manifest.mf -C build/bundle/classes .
