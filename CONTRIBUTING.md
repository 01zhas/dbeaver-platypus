# Contributing

## Build and test

Needs JDK 21 and an unpacked DBeaver CE (supplies the p2 publisher and compile input; the pinned version is in `.github/actions/dbeaver-runtime/install.sh`).

```bash
export DBEAVER_DIR=/path/to/unpacked/dbeaver
bash tools/package.sh                 # build/p2 and build/platypus-<version>.zip
bash tools/smoke.sh stable            # install + uninstall in a DISPOSABLE copy of DBeaver (needs network)
```

Never point `DBEAVER_DIR` of the smoke test at your everyday DBeaver.

## Rules for changes

- Platypus stays a meta-package: no copied plug-in code, no shared framework. See [docs/DESIGN.md](docs/DESIGN.md).
- To add a plug-in: its feature in `feature/feature.xml`, its update site in `channels.json`, its bundle id in `tools/smoke.sh`, and its update site must exist first.
- A third-party extension (Office Support) is referenced from its own site, never redistributed, except in the portable ZIP with its notice.
- Check UI changes (Preferences > Platypus, welcome window) in a real DBeaver.
- `.github/workflows/ci.yml` builds the package on every push and pull request; `publish-site.yml` (manual) composes the update site on `gh-pages`. Neither creates a release.
