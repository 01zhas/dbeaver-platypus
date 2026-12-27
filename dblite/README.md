# DBeaver Lite

Keeps DBeaver responsive. v0.1: idle heap watchdog. When heap occupancy (including uncollected garbage) passes the level where DBeaver 26.3.1 starts showing "file is too large" (`SQLScriptMemoryEstimate`), a GC runs while the UI is idle (3 s no input, at most once per 30 s).
Does not free live data (open result sets, caches).

Back-off: after a GC that did not bring heap under the level (live data) it does not repeat until 256 MB of new data arrived, because a full GC with ~20M small live objects on a 4 GB heap costs ~1.2 s (measured on 4 cores, G1).

## Performance profile (Window > Preferences > DBeaver Lite)
Off until the user presses Apply. Apply sets the first batch of rows to 2000 (not a limit), turns off automatic fetch of the next rows and raises the syntax-parsing threshold for scripts above 500 KB; it remembers the old values, Restore puts them back exactly (unset keys are removed again). A separate box writes UI freezes to a file (off by default, applies after a restart).

Part of the Platypus suite (Apache-2.0); it changes nothing in DBeaver until Apply is pressed.

## Measurements (DBeaver CE 26.3.1, Linux/Xvfb, 4 cores, 1 GB heap, SQLite table 100k rows x 20 columns, `select *`)
UI-thread stall = timer late by >150 ms, probe `-Ddblite.probe=<file>`.
| scenario | longest UI freeze |
|---|---|
| clean, 100,000 rows | 25.8-26.7 s (3 runs) |
| clean, 100,000 rows, calc width by values on | 26.8 s |
| Platypus 1.0.8 installed, 100,000 rows | 26.7 s |
| clean, 10,000 rows | 2.9 s |
| Platypus 1.0.8, 10,000 rows | 2.8 s |
Thread dump during the freeze: `GridColumn.pack` -> `computeCellWidth` -> `GC.textExtent` for every loaded row (called from `LightGrid.refreshData`). Not caused by our plugins.
