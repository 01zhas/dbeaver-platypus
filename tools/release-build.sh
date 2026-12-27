#!/usr/bin/env bash
# Build the Portable release ZIP from the CURRENT default branches of the suite plug-ins (no update sites needed).
#   DBEAVER_DIR=<unpacked DBeaver CE> tools/release-build.sh <workdir>
# <workdir> must hold plain checkouts: dbeaver-multi-caret, dbeaver-json-tools, dbeaver-data-profiler, dbeaver-workspace-tabs, dbeaver-sql-autocomplete (develop).
# SQL Ghost Text is built from the develop checkout dbeaver-sql-autocomplete.
# One qualifier (QUALIFIER, default now) is stamped on everything built here, so the ZIP is reproducible from the commits.
set -euo pipefail
cd "$(dirname "$0")/.."
: "${DBEAVER_DIR:?set DBEAVER_DIR to an unpacked DBeaver}"; W=$(cd "$1" && pwd); ROOT=$PWD
export QUALIFIER=${QUALIFIER:-$(date -u +%Y%m%d%H%M)}
# PLATYPUS_VERSION (x.y.z, the release tag without "v") is stamped on the feature and the bundle so the ZIP name and the
# version DBeaver shows match the release.
if [ -n "${PLATYPUS_VERSION:-}" ]; then
  sed -i -E '/<feature id="dev.platypus.feature"/ s/version="[0-9.]+\.qualifier"/version="'"$PLATYPUS_VERSION"'.qualifier"/' feature/feature.xml
  sed -i -E 's/^Bundle-Version: .*\.qualifier/Bundle-Version: '"$PLATYPUS_VERSION"'.qualifier/' plugin/META-INF/MANIFEST.MF
fi
export DBEAVER_PLUGIN_DIR="$DBEAVER_DIR/plugins"
EXTRA=""
for r in dbeaver-multi-caret dbeaver-json-tools; do
  (cd "$W/$r" && bash build.sh package >/dev/null); EXTRA="$EXTRA $W/$r/build/p2src"
done
(cd "$W/dbeaver-data-profiler" && bash build.sh compile && bash tools/package.sh >/dev/null); EXTRA="$EXTRA $W/dbeaver-data-profiler/build/p2src"
# Workspace Tabs: its tools/package.sh publishes inside Docker; the bundle and feature jars it hands to the publisher are all we need.
(cd "$W/dbeaver-workspace-tabs"
 # build.sh compile needs a JUnit cache in ~/.m2 only to define a variable; compile directly
 rm -rf build/classes; mkdir -p build/classes
 javac --release 21 -nowarn -proc:none -cp "$DBEAVER_PLUGIN_DIR/*" -d build/classes $(find VerticalTabs/src -name '*.java')
 VER=$(sed -n 's/^Bundle-Version: \(.*\)\.qualifier/\1/p' VerticalTabs/META-INF/MANIFEST.MF)
 rm -rf build/p2src build/bundle build/feat; mkdir -p build/p2src/plugins build/p2src/features build/bundle/META-INF build/feat
 cp -R build/classes/. build/bundle/; cp -R VerticalTabs/icons VerticalTabs/schema VerticalTabs/plugin.xml build/bundle/
 cp LICENSE build/bundle/LICENSE.txt; cp NOTICE.md build/bundle/NOTICE.md
 sed "s/\.qualifier/.$QUALIFIER/" VerticalTabs/META-INF/MANIFEST.MF > build/manifest.mf
 jar --create --file "build/p2src/plugins/com.abapblog.verticaltabs_$VER.$QUALIFIER.jar" --manifest build/manifest.mf -C build/bundle .
 sed "s/\.qualifier/.$QUALIFIER/" "VerticalTabs Feature/feature.xml" > build/feat/feature.xml
 jar --create --file "build/p2src/features/com.abapblog.verticaltabs.feature_$VER.$QUALIFIER.jar" -C build/feat feature.xml)
EXTRA="$EXTRA $W/dbeaver-workspace-tabs/build/p2src"
# SQL Ghost Text: built from its develop checkout (Search Everywhere is not in the last release); its p2 ZIP is a p2 repository.
SGT="$W/sgt"; rm -rf "$SGT"; mkdir -p "$SGT"
# Maven Central answers 429 to CI runners at times: try the Google mirror, then repo1, then the main host, per file.
# Checksums stay enforced here and again by SGT's own script.
(cd "$W/dbeaver-sql-autocomplete" && mkdir -p build/dependencies && while read -r sum art; do art=${art%$'\r'}; f=build/dependencies/${art##*/}
  [ -f "$f" ] && continue
  ok=""; for attempt in 1 2 3; do for host in https://maven-central.storage-download.googleapis.com/maven2 https://repo1.maven.org/maven2 https://repo.maven.apache.org/maven2; do
    if curl -fsSL --connect-timeout 10 --max-time 90 "$host/$art" -o "$f.part" && echo "$sum  $f.part" | sha256sum -c --quiet -; then mv "$f.part" "$f"; ok=1; break 2; fi
  done; sleep 15; done
  [ -n "$ok" ] || { echo "could not fetch $art" >&2; exit 1; }
done < packaging/dependencies.lock)
# SQL Ghost Text keeps one version across many develop commits, and p2 does not replace an installed plug-in of the same version,
# so an update would silently keep the old jar. Stamp the build qualifier like every other plug-in of the suite.
(cd "$W/dbeaver-sql-autocomplete" && sed -i -E "s/^(Bundle-Version: [0-9]+\.[0-9]+\.[0-9]+)\.v[0-9]+/\1.v$QUALIFIER/" META-INF/MANIFEST.MF)
(cd "$W/dbeaver-sql-autocomplete" && rm -f build/sql-ghost-text-*-p2.zip && bash build.sh >/dev/null && python3 packaging/package.py >/dev/null)
unzip -q "$W"/dbeaver-sql-autocomplete/build/sql-ghost-text-*-p2.zip -d "$SGT"
(cd "$W/dbeaver-sql-autocomplete" && git checkout -q -- META-INF/MANIFEST.MF)
# Optional, private build: DBLITE_DIR = directory with features/ and plugins/ of DBeaver Lite (not published, never set in CI).
[ -n "${DBLITE_DIR:-}" ] && EXTRA="$EXTRA $DBLITE_DIR"
EXTRA_SRC="$EXTRA" bash tools/portable.sh "$SGT"
