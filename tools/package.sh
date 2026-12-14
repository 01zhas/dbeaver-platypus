#!/usr/bin/env bash
# Build the Platypus p2 repository (one feature, no bundles) with the p2 publisher of DBEAVER_DIR (an unpacked DBeaver CE).
set -euo pipefail
cd "$(dirname "$0")/.."
: "${DBEAVER_DIR:?set DBEAVER_DIR to an unpacked DBeaver}"
Q=${QUALIFIER:-$(date -u +%Y%m%d%H%M)}
VER=$(sed -n 's/.*version="\([0-9.]*\)\.qualifier".*/\1/p' feature/feature.xml | head -1)
rm -rf build; mkdir -p build/p2src/features build/p2src/plugins build/feat build/p2
bash tools/bundle.sh build/p2src "$Q"
sed "s/\.qualifier/.$Q/" feature/feature.xml > build/feat/feature.xml
# Pre-release check of Multi-Caret and JSON Tools before they have update sites: WITH_NEW=1 adds them to the feature.
if [ "${WITH_NEW:-}" = 1 ]; then
  sed -i 's|</requires>|   <import feature="dev.multicaret.feature"/>\n      <import feature="dev.jsontools.feature"/>\n   </requires>|' build/feat/feature.xml
fi
jar --create --file "build/p2src/features/dev.platypus.feature_$VER.$Q.jar" -C build/feat feature.xml
L=$(ls "$DBEAVER_DIR"/plugins/org.eclipse.equinox.launcher_*.jar | head -1)
java -jar "$L" -nosplash -consoleLog -data "$PWD/build/ws" -application org.eclipse.equinox.p2.publisher.FeaturesAndBundlesPublisher \
  -metadataRepository "file:$PWD/build/p2" -artifactRepository "file:$PWD/build/p2" -source "$PWD/build/p2src" \
  -compress -publishArtifacts >build/publisher.log 2>&1 || { tail -30 build/publisher.log; exit 1; }
cat > build/category.xml <<XML
<?xml version="1.0" encoding="UTF-8"?>
<site>
  <feature id="dev.platypus.feature" version="$VER.$Q"><category name="platypus"/></feature>
  <category-def name="platypus" label="Platypus: the 01zhas plug-in suite"/>
</site>
XML
java -jar "$L" -nosplash -consoleLog -data "$PWD/build/ws" -application org.eclipse.equinox.p2.publisher.CategoryPublisher \
  -metadataRepository "file:$PWD/build/p2" -categoryDefinition "file:$PWD/build/category.xml" -categoryQualifier >>build/publisher.log 2>&1 || { tail -30 build/publisher.log; exit 1; }
echo "$VER.$Q" > build/version.txt
(cd build/p2 && zip -qr "../platypus-$VER.$Q.zip" .)
ls build/p2 build/*.zip
