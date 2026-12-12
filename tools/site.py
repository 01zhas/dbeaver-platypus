"""Compose the Platypus update site.  python3 tools/site.py SITE_DIR [P2_DIR VERSION]

With P2_DIR and VERSION, first copies the built repository to SITE_DIR/releases/VERSION (immutable). Then writes
SITE_DIR/stable and SITE_DIR/beta: composite repositories listing every Platypus release plus the channel's plug-in
update sites from channels.json. Plug-ins are not copied: their own sites stay the single source of the latest version.
"""
import json, pathlib, shutil, sys, time

root = pathlib.Path(__file__).resolve().parent.parent
site = pathlib.Path(sys.argv[1])
if len(sys.argv) == 4:
    target = site / "releases" / sys.argv[3]
    if target.exists():
        sys.exit("site: release already published: " + sys.argv[3])
    shutil.copytree(sys.argv[2], target)
channels = json.loads((root / "channels.json").read_text())
releases = sorted(p.name for p in (site / "releases").iterdir()) if (site / "releases").exists() else []
stamp = int(time.time() * 1000)
for name, externals in channels.items():
    children = [f"../releases/{r}" for r in releases] + externals
    d = site / name
    d.mkdir(parents=True, exist_ok=True)
    for kind, tag in (("Metadata", "compositeContent"), ("Artifact", "compositeArtifacts")):
        body = "".join(f"    <child location='{c}'/>\n" for c in children)
        (d / f"{tag}.xml").write_text(
            f"<?xml version='1.0' encoding='UTF-8'?>\n<?composite{kind}Repository version='1.0.0'?>\n"
            f"<repository name='Platypus ({name})' type='org.eclipse.equinox.internal.p2.{'metadata' if kind == 'Metadata' else 'artifact'}.repository.Composite{kind}Repository' version='1.0.0'>\n"
            f"  <properties size='2'>\n    <property name='p2.timestamp' value='{stamp}'/>\n"
            f"    <property name='p2.atomic.composite.loading' value='false'/>\n  </properties>\n"
            f"  <children size='{len(children)}'>\n{body}  </children>\n</repository>\n")
print("site:", ", ".join(channels), "->", len(releases), "release(s)")
