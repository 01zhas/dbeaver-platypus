# Welcome window: design record (2026-12-13)

**Audit of v1.** Six identical cards in a grid, per-plug-in rainbow accents, cards sliding in one after another: the stock "feature cards" onboarding. Nothing in it was specific to Platypus or to what the plug-ins do.

**Directions considered.** (A) Waterline: the editor is a pond, the mascot rests on its edge and follows the action (the mascot and water were removed again on 2026-12-14 at the owner's request; the demo stayed). (B) Specimen plate: naturalist anatomy callouts. (C) Sonar: dark water, ripples. B explains nothing about the plug-ins, C is atmosphere without information; A shows the product. Two independent art-director reviews (concept, then the running build) drove the changes below.

**Decisions.**
- One tour (about 15 s), six beats in list order: ghost text accepted with Tab, four carets rename an alias (Alt+J), the profiler histogram fills, a JSON path is copied, the tab rail filters and pins, a result is exported to XLSX. The list marker follows the tour.
- Clicking a plug-in name plays only its demo and holds the last frame; its settings are one more click ("Settings" on the selected row). Up/Down arrows move the selection.
- One accent (fur umber, lighter in dark themes); everything else is the platform theme. The demo uses the user's own editor font. No per-plug-in colours.
- Shown once per Platypus version, never on every start; Help > Platypus Welcome reopens it. Skip (button, Esc, click) jumps to the final frame.
- Reduced motion: Preferences > Platypus (Animate), `-Dplatypus.noanim`, and the GNOME `enable-animations` / macOS `reduceMotion` settings (read once, off the UI thread). Windows has no probe yet: only the preference applies.
- Plain SWT `GC` drawing (vector paths, one `Canvas`); no web view, no new dependency. The left column, panel chrome, editor text per state and the grid are drawn once into `ImageGcDrawer` images (crisp on HiDPI), text widths are cached, so a frame costs about 7 to 18 text operations instead of about 100. 30 fps only while a demo runs (18 fps on a slow machine, final frame if very slow), stage region only, stops at the end and while the window is hidden or minimised.

**Measured (DBeaver 26.2.4, Xvfb, software rendering).** Paint 3.2 ms average; the DBeaver process used about 13% of one core during the 10 s take (screen recording running at the same time); idle 0.1%.

**Preview without DBeaver.** `-Dplatypus.freeze=<seconds>` renders one frame of the take; `-Dplatypus.preview` ignores bundle presence; `-Dplatypus.debug=true` prints paint timing.
