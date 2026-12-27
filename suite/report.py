#!/usr/bin/env python3
"""Join the scenario catalogue with run results and print the coverage matrix (markdown). usage: report.py scenarios.tsv results.tsv"""
import csv, sys
res = {}
for line in open(sys.argv[2]):
    p = line.rstrip("\n").split("\t")
    if len(p) >= 2:
        res[p[0]] = (p[1], p[2] if len(p) > 2 else "")
rows = list(csv.DictReader(open(sys.argv[1]), delimiter="\t"))
auto = [r for r in rows if r["status"] == "auto"]
gap = [r for r in rows if r["status"] == "gap"]
ok = sum(1 for r in auto if res.get(r["id"], ("",))[0] == "PASS")
bad = [r for r in auto if res.get(r["id"], ("NOT RUN",))[0] == "FAIL"]
print(f"# Platypus suite coverage\n\n{ok}/{len(auto)} automated scenarios pass, {len(bad)} fail, {len(gap)} planned (not automated yet).\n")
print("| Scenario | Plugin | Tier | Result | Detail |\n|---|---|---|---|---|")
for r in auto:
    s, d = res.get(r["id"], ("NOT RUN", ""))
    print(f"| {r['id']}: {r['scenario']} | {r['plugin']} | {r['tier']} | {s} | {d} |")
# Results that are not catalogue rows: the plug-ins' own live suites replayed in the shared DBeaver (R-<plugin>-<test>).
known = {r["id"] for r in rows}
groups = {}
for k, (st, d) in res.items():
    if k not in known and k.startswith("R-"):
        groups.setdefault(k.split("-")[1], []).append((k, st, d))
if groups:
    print("\n## Replayed suites (each plug-in's own scenarios, run inside the shared DBeaver)\n")
    print("| Plugin | Scenarios | Pass | Fail |\n|---|---|---|---|")
    for pl, items in sorted(groups.items()):
        print(f"| {pl} | {len(items)} | {sum(1 for i in items if i[1]=='PASS')} | {sum(1 for i in items if i[1]=='FAIL')} |")
    for pl, items in sorted(groups.items()):
        for k, st, d in items:
            if st == "FAIL":
                print(f"\n- FAIL {k}: {d}")
print("\n## Not covered yet\n\n| Scenario | Plugin | Tier |\n|---|---|---|")
for r in gap:
    print(f"| {r['id']}: {r['scenario']} | {r['plugin']} | {r['tier']} |")
