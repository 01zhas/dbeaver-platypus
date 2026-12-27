# Turns a plug-in's own it-<phase>.txt (lines starting PASS/FAIL) into suite result rows: R-<plugin>-<test>\tPASS|FAIL\tdetail
import glob, re, sys
pl, d = sys.argv[1], sys.argv[2]
n = 0
for f in sorted(glob.glob(f"{d}/it-*.txt")):
    for line in open(f, errors="replace"):
        m = re.match(r"(PASS|FAIL)\s+(.*)", line.rstrip("\n"))
        if m:
            n += 1
            name = re.sub(r"[^A-Za-z0-9]+", "-", m.group(2).split(":")[0])[:60].strip("-")
            print(f"R-{pl}-{name}\t{m.group(1)}\t{m.group(2)[:120]}")
if n == 0:
    print(f"R-{pl}-RUN\tFAIL\tno PASS/FAIL lines; see {d}")
