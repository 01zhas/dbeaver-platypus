# Seeds the Data Profiler integration suite's connection (PostgreSQL at dpdb:5432) and scripts into a workspace project.
import json, sys
p = sys.argv[1]
conn = {"dp-it": {"provider": "postgresql", "driver": "postgres-jdbc", "name": "Isolated PostgreSQL", "save-password": True,
        "configuration": {"host": "dpdb", "port": "5432", "database": "dp", "url": "jdbc:postgresql://dpdb:5432/dp",
                          "configurationType": "MANUAL", "type": "dev", "auth-model": "native", "user": "dp"}}}
json.dump({"folders": {}, "connections": conn}, open(f"{p}/.dbeaver/data-sources.json", "w"), indent=1)
scripts = {"sales.sql": "select id, city, amount, day_ from dp_sales order by id",
           "slow.sql": "select * from dp_slow",
           "duplicates.sql": "select 1 as a, g as a from generate_series(1, 3) g",
           "big.sql": "select i as id, i % 1000 as k, md5(i::text) as s from generate_series(1, 100000) i",
           "second.sql": "select city, count(*) as n from dp_sales group by city order by city"}
for n, sql in scripts.items():
    open(f"{p}/Scripts/{n}", "w").write(sql)
json.dump({"resources": {f"Scripts/{n}": {"default-datasource": "dp-it"} for n in scripts}},
          open(f"{p}/.dbeaver/project-metadata.json", "w"), indent=1)
extra = {"json.sql": "select '{\"customer\": {\"name\": \"Aida\", \"orders\": [1, 2, 3]}, \"ok\": true}'::json as doc",
         "blank.sql": ""}
for n, sql in extra.items():
    open(f"{p}/Scripts/{n}", "w").write(sql)
meta = json.load(open(f"{p}/.dbeaver/project-metadata.json"))
for n in extra:
    meta["resources"][f"Scripts/{n}"] = {"default-datasource": "dp-it"}
json.dump(meta, open(f"{p}/.dbeaver/project-metadata.json", "w"), indent=1)

# Optional StarRocks (SR_HOST:SR_PORT, database dp; suite/sr-setup.sh): connection sr-it with "Open separate connection" on, like Olzhas's.
import os
if os.environ.get("SR_PORT"):
    d = json.load(open(f"{p}/.dbeaver/data-sources.json"))
    d["connections"]["sr-it"] = {"provider": "starrocks", "driver": "starrocks", "name": "Isolated StarRocks", "save-password": True,
        "custom-properties": {"database.editor.separate.connection": "true"},
        "configuration": {"host": os.environ.get("SR_HOST", "127.0.0.1"), "port": os.environ["SR_PORT"], "database": "dp",
                          "configurationType": "MANUAL", "type": "dev", "auth-model": "native", "user": "root"}}
    json.dump(d, open(f"{p}/.dbeaver/data-sources.json", "w"), indent=1)
    jar = os.environ.get("SR_JAR")  # the connector jar from Maven Central; DBeaver's own download needs gnu.org for the licence text, which CI-like sandboxes may block
    if jar:
        cfg = os.path.join(p, "..", ".metadata", ".config"); os.makedirs(cfg, exist_ok=True)
        open(os.path.join(cfg, "drivers.xml"), "w").write('<?xml version="1.0" encoding="UTF-8"?><drivers><provider id="starrocks"><driver id="starrocks" custom="false">'
            f'<library path="{jar}" custom="true"/></driver></provider></drivers>')
    open(f"{p}/Scripts/sr.sql", "w").write("select 1")
    open(f"{p}/Scripts/sr-blank.sql", "w").write("")
    meta = json.load(open(f"{p}/.dbeaver/project-metadata.json"))
    for n in ("sr.sql", "sr-blank.sql"):
        meta["resources"][f"Scripts/{n}"] = {"default-datasource": "sr-it"}
    json.dump(meta, open(f"{p}/.dbeaver/project-metadata.json", "w"), indent=1)
