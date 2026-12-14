#!/usr/bin/env bash
# Build the Portable release ZIP from the CURRENT default branches of the suite plug-ins (no update sites needed).
#   DBEAVER_DIR=<unpacked DBeaver CE> tools/release-build.sh <workdir>
# <workdir> must hold plain checkouts: dbeaver-multi-caret, dbeaver-json-tools, dbeaver-data-profiler, dbeaver-workspace-tabs.
# SQL Ghost Text comes from its latest GitHub release (its own portable ZIP); Office Support from dbeaver.io.
# One qualifier (QUALIFIER, default now) is stamped on everything built here, so the ZIP is reproducible from the commits.
set -euo pipefail
cd "$(dirname "$0")/.."
: "${DBEAVER_DIR:?set DBEAVER_DIR to an unpacked DBeaver}"; W=$(cd "$1" && pwd); ROOT=$PWD
export QUALIFIER=${QUALIFIER:-$(date -u +%Y%m%d%H%M)}
export DBEAVER_PLUGIN_DIR="$DBEAVER_DIR/plugins"
EXTRA=""
for r in dbeaver-multi-caret dbeaver-json-tools; do
  (cd "$W/$r" && bash build.sh package >/dev/null); EXTRA="$EXTRA $W/$r/build/p2src"
done
(cd "$W/dbeaver-data-profiler" && bash build.sh compile && bash tools/package.sh >/dev/null); EXTRA="$EXTRA $W/dbeaver-data-profiler/build/p2src"
# Workspace Tabs: its tools/package.sh publishes inside Docker; the bundle and feature jars it hands to the publisher are all we need.
(cd "$W/dbeaver-workspace-tabs" && bash build.sh compile >/dev/null
 VER=$(sed -n 's/^Bundle-Version: \(.*\)\.qualifier/\1/p' VerticalTabs/META-INF/MANIFEST.MF)
 rm -rf build/p2src build/bundle build/feat; mkdir -p build/p2src/plugins build/p2src/features build/bundle/META-INF build/feat
 cp -R build/classes/. build/bundle/; cp -R VerticalTabs/icons VerticalTabs/schema VerticalTabs/plugin.xml build/bundle/
 cp LICENSE build/bundle/LICENSE.txt; cp NOTICE.md build/bundle/NOTICE.md
 sed "s/\.qualifier/.$QUALIFIER/" VerticalTabs/META-INF/MANIFEST.MF > build/manifest.mf
 jar --create --file "build/p2src/plugins/com.abapblog.verticaltabs_$VER.$QUALIFIER.jar" --manifest build/manifest.mf -C build/bundle .
 sed "s/\.qualifier/.$QUALIFIER/" "VerticalTabs Feature/feature.xml" > build/feat/feature.xml
 jar --create --file "build/p2src/features/com.abapblog.verticaltabs.feature_$VER.$QUALIFIER.jar" -C build/feat feature.xml)
EXTRA="$EXTRA $W/dbeaver-workspace-tabs/build/p2src"
# SQL Ghost Text: the portable ZIP of its latest release is itself a p2 repository.
SGT="$W/sgt"; rm -rf "$SGT"; mkdir -p "$SGT"
url=$(gh api repos/01zhas/dbeaver-sql-autocomplete/releases/latest --jq '.assets[]|select(.name|endswith("-portable.zip"))|.browser_download_url')
curl -fsSL -o "$W/sgt.zip" "$url"; unzip -q "$W/sgt.zip" -d "$SGT"
EXTRA_SRC="$EXTRA" bash tools/portable.sh "$SGT" https://dbeaver.io/update/office/latest/
