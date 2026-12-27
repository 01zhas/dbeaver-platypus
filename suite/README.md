# Platypus suite

One run over every plug-in of the ecosystem: SQL Ghost Text, Data Profiler, Workspace Tabs, Multi-Caret, JSON Tools.

```bash
export DBEAVER_DIR=<unpacked DBeaver CE, Linux>  JUNIT_DIR=<dir with junit-4.13.2.jar, hamcrest-core-1.3.jar>
export SQLITE_JAR=<sqlite-jdbc.jar>               # optional: Ghost runs its full standard tier, otherwise 3 fast classes
suite/run.sh all        # or: unit | live        (plug-in repos are siblings of this one, or REPOS=<dir>)
```

Three tiers, results in `suite/out/` (`results.tsv`, `coverage.md`, logs):

- **unit**: every plug-in runs its own tests from its own repository. Nothing is copied here, so each plug-in stays independently testable and releasable.
- **live**: the five plug-ins are built, installed together with the p2 director into a throw-away copy of DBeaver and started under Xvfb. A test-only bundle (`it/`, never shipped) drives the real workbench and writes `live.tsv`: bundles active, commands/panels/add-ins registered, Vertical Tabs view, SQL editor opens, Multi-Caret edits real SQL text, no error entries from the suite's bundles in the DBeaver log.

- **user actions** (inside the live tier, needs PostgreSQL: `suite/pg-setup.sh`, no Docker): runs a query, opens the Data Profiler panel (Summary, Metrics, Chart), adds a query to a new dashboard through its dialogs, browses a JSON cell as a tree, finds a table with Everything (double Shift), types with real key presses until Ghost suggests, and drives Multi-Caret with its real key bindings (xdotool).
- **replay**: `suite/run.sh replay` runs Workspace Tabs' own live suite (its `itest/`, 6 phases: folders, restart, close, disk sync, Ctrl+S in a console) in the same DBeaver that has all five plug-ins. Data Profiler's own suite is out of date (issue DP #20): `REPLAY_ONLY=dp`.

Negative check: `WITHOUT="DP JT SGT MC" suite/run.sh live` leaves plug-ins out; every scenario of a missing plug-in must FAIL (it does).

Other variables: `UNIT_DBEAVER_DIR` (unit tier on 26.2.4: with 26.3.1 jars two unit tiers fail with "signer information does not match"), `JAVA_HOME` (JDK 25 to build against 26.3.1), `ZIP_REPO` (test a finished Platypus p2 repository instead of the repositories), `COMPILE_CP`, `ONLY` (regex of scenario ids), `SKIP_BUILD`.

`scenarios.tsv` is the catalogue: `auto` rows are run and checked, `gap` rows are the scenarios not automated yet. `coverage.md` shows both, so the gaps stay visible. Add a scenario by adding a row and, for live ones, a `run("X-...", ...)` line in `it/src/dev/platypus/suite/Scenarios.java` with the same id.

Notes: the run needs a few minutes (builds five repositories, one DBeaver start). As root, Ghost's one write-failure test cannot fail (the OS ignores read-only directories); it is reported as skipped. SQL Focus is not part of the suite.

## Update keeps the saved lists (optional)
`suite/upgrade-lists.sh <old-ghost.jar> <new-ghost.jar>`: a MySQL or MariaDB with `acc` (1000+ tables) behind a delay proxy, four DBeaver starts (old jar fills Ghost's saved table lists, new jar restarts, runs `CREATE TABLE`, restarts again). Fails when a CREATE deletes the saved lists (Ghost 1.2.0) and passes with PR 262.

## StarRocks (optional)
`bash suite/sr-setup.sh` starts a real StarRocks 3.3 (no Docker). Then `SR_PORT=9030 SR_JAR=<starrocks-connector-j-1.1.2.jar> bash suite/run.sh live` adds a StarRocks connection with "Open separate connection" and the scenario `X-SGT-STARROCKS`. The delayed-network variant is not covered yet.
