# Design: why a meta-feature plus composite site

Goal: one install, always the latest version of each plug-in, without merging code or releases.

## Options

| Option | Verdict |
|---|---|
| Merge all plug-ins into one bundle | Rejected: breaks independent install and release. |
| **p2 feature requiring the plug-in features + composite update site** | **Chosen.** No code, no copies, no new runtime. Standard Eclipse mechanism that DBeaver's Install New Software and Update already support (SQL Ghost Text uses composite channels today). |
| Own bundle with a UI that checks and updates plug-ins | Deferred: needs the p2 API from a bundle, a UI and tests. Only worth it if users need a status view. |
| Feature that `include`s the plug-in features | Rejected: pins exact versions, so every plug-in release would need a Platypus release. |

## Verified (DBeaver CE 26.2.4, Linux)

- `p2 director` installs Platypus from a composite repo and pulls SQL Ghost Text 4.0.0, Data Profiler 0.1.0-beta.1 and Workspace Tabs 1.0.0.202612101633 from their live GitHub Pages sites; uninstall removes all of them (`tools/smoke.sh`, stable and beta).
- DBeaver starts under Xvfb with all four installed, with a clean workspace log.

## Risks and open points

- **Office Support is third party (DBeaver Corp, Apache-2.0).** Referenced from its official site rather than redistributing the offline archive (`dbeaver-office-1.1.229-offline.zip`), so it stays current and no licence notice duty arises. If dbeaver.io changes the path, only `channels.json` changes. Verified by `tools/smoke.sh` (installs from dbeaver.io).

- **Channels differ.** Only SQL Ghost Text has beta/stable composites. Data Profiler and Workspace Tabs publish one flat update site holding every build (including prereleases), so both Platypus channels get their latest build. If they adopt channels, change `channels.json`.
- **A plug-in site down** means that plug-in is unavailable; the others still install (non-atomic composite).
- **Version order.** Each plug-in's qualifier must keep rising (SQL Ghost Text and Workspace Tabs use timestamps; Data Profiler is `.v<timestamp>-beta1`, which sorts correctly). A downgrade in a plug-in site is invisible to Update.
- **Absolute URLs** to github.io make the composite non-portable; no offline/portable variant yet. A later option is to mirror the three sites into one repository at release time.
- **Not yet tested:** Windows/macOS (p2 is the same, but the SQL Ghost Text p2-smoke matrix is the model to copy); the interactive Install New Software dialog; update from an older Platypus.
- Plug-in features need the same DBeaver platform range; an incompatible newest plug-in blocks the install. Compatibility tables stay in each plug-in.

## Next

1. Publish repo and `gh-pages` (`tools/site.py`), add a CI smoke on ubuntu/macos/windows.
2. Add JSON Tools and Multi-Caret once they ship a feature and an update site.
3. Category in the update site so the dialog shows "Platypus" cleanly.
