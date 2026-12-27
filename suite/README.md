# Platypus suite

One run over every plug-in of the ecosystem: SQL Ghost Text, Data Profiler, Workspace Tabs, Multi-Caret, JSON Tools.

```bash
export DBEAVER_DIR=<unpacked DBeaver CE, Linux>  JUNIT_DIR=<dir with junit-4.13.2.jar, hamcrest-core-1.3.jar>
export SQLITE_JAR=<sqlite-jdbc.jar>               # optional: Ghost runs its full standard tier, otherwise 3 fast classes
suite/run.sh all        # or: unit | live        (plug-in repos are siblings of this one, or REPOS=<dir>)
```

Two tiers, results in `suite/out/` (`results.tsv`, `coverage.md`, logs):

- **unit**: every plug-in runs its own tests from its own repository. Nothing is copied here, so each plug-in stays independently testable and releasable.
- **live**: the five plug-ins are built, installed together with the p2 director into a throw-away copy of DBeaver and started under Xvfb. A test-only bundle (`it/`, never shipped) drives the real workbench and writes `live.tsv`: bundles active, commands/panels/add-ins registered, Vertical Tabs view, SQL editor opens, Multi-Caret edits real SQL text, no error entries from the suite's bundles in the DBeaver log.

`scenarios.tsv` is the catalogue: `auto` rows are run and checked, `gap` rows are the scenarios not automated yet. `coverage.md` shows both, so the gaps stay visible. Add a scenario by adding a row and, for live ones, a `run("X-...", ...)` line in `it/src/dev/platypus/suite/Scenarios.java` with the same id.

Notes: the run needs a few minutes (builds five repositories, one DBeaver start). As root, Ghost's one write-failure test cannot fail (the OS ignores read-only directories); it is reported as skipped. SQL Focus is not part of the suite.
