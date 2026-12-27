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
