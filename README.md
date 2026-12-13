# Platypus for DBeaver

One install, always the latest of every plug-in in the suite:

- [SQL Ghost Text](https://github.com/01zhas/dbeaver-sql-autocomplete)
- [Data Profiler](https://github.com/01zhas/dbeaver-data-profiler)
- [Workspace Tabs](https://github.com/01zhas/dbeaver-workspace-tabs)
- [Multi-Caret](https://github.com/01zhas/dbeaver-multi-caret) and [JSON Tools](https://github.com/01zhas/dbeaver-json-tools): in the portable ZIP now; they join the online channels once their update sites are published.
- DBeaver Office Support (Excel/XLSX export and import), DBeaver's own Apache-2.0 extension, taken from `https://dbeaver.io/update/office/latest/`; not copied or modified. It needs the Java 25 that DBeaver 26.2 bundles.

Platypus is a **meta-package, not a copy**: a p2 feature with no code of its own that requires the feature of each
plug-in, plus a composite update site that points at each plug-in's own update site. The plug-ins stay independently
installable and releasable; a new plug-in release reaches Platypus users without any Platypus release.

## Install

DBeaver: **Help → Install New Software… → Add…**, then enter the channel URL and select *Platypus*:

| Channel | URL (after first publication) |
|---|---|
| Stable (stable SQL Ghost Text, latest Data Profiler and Workspace Tabs) | `https://01zhas.github.io/dbeaver-platypus/update/stable/` |
| Beta (also SQL Ghost Text betas) | `https://01zhas.github.io/dbeaver-platypus/update/beta/` |

Later: **Help → Installed Software → Update…** takes the newest version of each plug-in. Uninstalling Platypus removes
the plug-ins it brought in, unless you installed one of them separately.

## Portable (offline)

One ZIP with Platypus and every plug-in at pinned versions (SQL Ghost Text, Data Profiler, Workspace Tabs, Multi-Caret, JSON Tools,
Office Support), no update site and no network: **Help → Install New Software… → Add… → Archive…**, clear *Contact all update
sites during install*, select *Platypus*. Build: `DBEAVER_DIR=… tools/portable.sh <source>...` (see the header of that script;
sources are unpacked p2 repositories or URLs). See [docs/PORTABLE.txt](docs/PORTABLE.txt).

## How it works

`feature/feature.xml` imports the three plug-in features without a version, so p2 resolves the newest one in the
channel. `channels.json` lists the update sites per channel; `tools/site.py` writes them into composite repositories
(`p2.atomic.composite.loading=false`, so one unreachable site does not block the others). To add a plug-in: add its
feature to `feature.xml`, its update site to `channels.json`, its bundle id to `tools/smoke.sh`.

## Build and test

```bash
export DBEAVER_DIR=/path/to/unpacked/dbeaver-ce   # also supplies the p2 publisher
bash tools/package.sh                              # build/p2, build/platypus-<version>.zip
bash tools/smoke.sh beta                           # install + uninstall in a disposable DBeaver copy (needs network)
python3 tools/site.py SITE_DIR build/p2 <version>  # compose the gh-pages update/ directory
```

See [docs/DESIGN.md](docs/DESIGN.md) for the decision and its risks.

License: Apache-2.0.

[Changelog](CHANGELOG.md) · [Contributing](CONTRIBUTING.md) · [Security](SECURITY.md) · License: Apache-2.0.
