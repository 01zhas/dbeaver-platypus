#!/usr/bin/env bash
# Compile DBeaver Lite (dblite/) against DBEAVER_DIR and write its feature and bundle jars to $1/features and $1/plugins; $2 = qualifier.
set -euo pipefail
cd "$(dirname "$0")/.."
OUT=$1; Q=$2; VER=$(sed -n 's/^Bundle-Version: \(.*\)\.qualifier/\1/p' dblite/META-INF/MANIFEST.MF)
rm -rf build/dblite && mkdir -p build/dblite/classes build/dblite/feat "$OUT/plugins" "$OUT/features"
javac --release 21 -nowarn -proc:none -cp "$DBEAVER_DIR/plugins/*" -d build/dblite/classes $(find dblite/src -name '*.java')
cp dblite/plugin.xml build/dblite/classes/; cp LICENSE build/dblite/classes/LICENSE.txt
sed "s/\.qualifier/.$Q/" dblite/META-INF/MANIFEST.MF > build/dblite/manifest.mf
jar --create --file "$OUT/plugins/dev.olzhas.dblite_$VER.$Q.jar" --manifest build/dblite/manifest.mf -C build/dblite/classes .
sed "s/\.qualifier/.$Q/g" dblite/feature.xml > build/dblite/feat/feature.xml
jar --create --file "$OUT/features/dev.olzhas.dblite.feature_$VER.$Q.jar" -C build/dblite/feat feature.xml
