"""Collect the features and bundles of several p2 repositories into one directory for the p2 publisher.
python3 tools/portable.py DEST SOURCE...   SOURCE is an unpacked p2 repository directory or an https:// repository URL
(artifacts.jar plus features/ and plugins/). Only artifacts listed in the source's artifacts index are taken.
"""
import io, pathlib, re, sys, urllib.request, zipfile

dest = pathlib.Path(sys.argv[1])
(dest / "features").mkdir(parents=True, exist_ok=True)
(dest / "plugins").mkdir(exist_ok=True)

def read(src, name):
    if src.startswith("https://"):
        with urllib.request.urlopen(src.rstrip("/") + "/" + name) as r:
            return r.read()
    return (pathlib.Path(src) / name).read_bytes()

for src in sys.argv[2:]:
    xml = zipfile.ZipFile(io.BytesIO(read(src, "artifacts.jar"))).read("artifacts.xml").decode()
    for cls, id_, ver in re.findall(r"<artifact classifier='([^']*)' id='([^']*)' version='([^']*)'", xml):
        sub = {"osgi.bundle": "plugins", "org.eclipse.update.feature": "features"}.get(cls)
        if sub:
            name = f"{id_}_{ver}.jar"
            (dest / sub / name).write_bytes(read(src, f"{sub}/{name}"))
            print(sub, name)
