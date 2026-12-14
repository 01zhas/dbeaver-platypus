<p align="center"><img src="docs/media/platypus-mark.svg" width="88" height="88" alt=""></p>

<h1 align="center">Platypus</h1>

<p align="center"><strong>One install for the whole DBeaver plug-in suite: Ghost Text, Data Profiler, Workspace Tabs, Multi-Caret and JSON Tools.</strong></p>

<p align="center">
  <img alt="Status: pre-release" src="https://img.shields.io/badge/status-pre--release-orange?style=flat-square"> 
  <a href="#install"><img alt="DBeaver CE 26.2" src="https://img.shields.io/badge/DBeaver%20CE-26.2-2E8B74?style=flat-square"></a> 
  <a href="#install"><img alt="Java 21+" src="https://img.shields.io/badge/Java-21%2B-0969da?style=flat-square"></a> 
  <a href="LICENSE"><img alt="Apache-2.0" src="https://img.shields.io/badge/license-Apache--2.0-blue?style=flat-square"></a> 
  <a href="https://github.com/01zhas/dbeaver-platypus/stargazers"><img alt="GitHub stars" src="https://img.shields.io/github/stars/01zhas/dbeaver-platypus?style=flat-square"></a>
</p>

<p align="center">
  <a href="#install">Install</a> ·
  <a href="#portable-offline">Portable</a> ·
  <a href="#how-it-works">How it works</a> ·
  <a href="#build-and-test">Build</a>
</p>

One install, always the latest of every plug-in in the suite:

- [SQL Ghost Text](https://github.com/01zhas/dbeaver-sql-autocomplete)
- [Data Profiler](https://github.com/01zhas/dbeaver-data-profiler)
- [Workspace Tabs](https://github.com/01zhas/dbeaver-workspace-tabs)
- [Multi-Caret](https://github.com/01zhas/dbeaver-multi-caret)
- [JSON Tools](https://github.com/01zhas/dbeaver-json-tools)
- DBeaver Office Support (Excel/XLSX export and import), DBeaver's own Apache-2.0 extension, taken from `https://dbeaver.io/update/office/latest/`; not copied or modified. It needs the Java 25 that DBeaver 26.2 bundles.

Platypus is a **meta-package, not a copy**: a p2 feature with no code of its own that requires the feature of each
plug-in, plus a composite update site that points at each plug-in's own update site. The plug-ins stay independently
installable and releasable; a new plug-in release reaches Platypus users without any Platypus release.

<p align="center"><img src="docs/media/welcome.gif" alt="The Platypus welcome window in DBeaver: a list of the suite plug-ins on the left, a short scripted editor demo on the right" width="720"></p>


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

## The DBeaver plug-in suite

Six plug-ins by the same author. Each installs and updates on its own; [Platypus](https://github.com/01zhas/dbeaver-platypus) installs them together.

<p align="center"><img src="docs/media/suite.png" alt="Marks of the six plug-ins: SQL Ghost Text, Data Profiler, Workspace Tabs, Multi-Caret, JSON Tools, Platypus" width="900"></p>

| Plug-in | What it adds |
|---|---|
| **[SQL Ghost Text](https://github.com/01zhas/dbeaver-sql-autocomplete)** | Finishes the SQL statement you were about to write |
| **[Data Profiler](https://github.com/01zhas/dbeaver-data-profiler)** | Profile columns and chart results |
| **[Workspace Tabs](https://github.com/01zhas/dbeaver-workspace-tabs)** | Folders, search and preview for open editors |
| **[Multi-Caret](https://github.com/01zhas/dbeaver-multi-caret)** | Many carets and one-step SQL wrapping |
| **[JSON Tools](https://github.com/01zhas/dbeaver-json-tools)** | JSON tree, search and copy path as SQL |
| **Platypus** (this plug-in) | One install for the whole suite |

## Build and test

```bash
export DBEAVER_DIR=/path/to/unpacked/dbeaver-ce   # also supplies the p2 publisher
bash tools/package.sh                              # build/p2, build/platypus-<version>.zip
bash tools/smoke.sh beta                           # install + uninstall in a disposable DBeaver copy (needs network)
python3 tools/site.py SITE_DIR build/p2 <version>  # compose the gh-pages update/ directory
```

See [docs/DESIGN.md](docs/DESIGN.md) for the decision and its risks.

License: Apache-2.0.
