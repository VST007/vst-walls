# VST Walls: plan

Read this file first; it is short on purpose. Finished work and the reasons behind it are in `HANDOVER_HISTORY.md`: search it, don't read it through.
Then read only the code your feature needs. Plans for later versions are not kept in this public repo: ask the user.

## Status

| Version | What | State |
| --- | --- | --- |
| 1.3.0 | Nature photos, Today widget, Check for updates, fresh list after an update | phone-tested by the user on 23 Dec 2026, branch `update-1.3.0` / PR #6. Next: ask before merging, then RELEASING.md |
| 1.2.0 | Not for me, share, matching pair, stories, moods | released on 18 Dec 2026 |
| 1.1.0 | Updates itself, What's new, save to gallery | released on 17 Dec 2026 |
| 1.0.0 | First public release | released on 16 Dec 2026 |

## What we are building

A calm gallery app: open it, see one artwork, adjust it if you like, set it. Everything else stays out of sight until needed.
GitHub releases come first; Google Play stays possible with the same code.

### The concept (don't drift from this)

**Real art by real people, plus real photos of space and nature, free for everyone.** If a feature works against a line here, stop and ask the user.

1. Real artworks from museums and real NASA images are the heart of the app: Today, the widget, auto-rotation's daily pick and Explore's main list show only these.
   The nature photos (since 1.3.0) have their own chip in Explore, and a search finds them. The user's own photos appear only under their Favorites.
2. Every image is legally cleared, and its maker, source and license travel with it.
3. Generate is an optional extra, drawn by math on the phone. It never appears in Today, Explore or the daily pick, and is never presented as art by a person.
4. No generative AI in the app, and no AI-made images in the museum catalog. Confirmed by the user on 15 Dec 2026:
   no AI of any kind in 1.0. Ideas for later releases are listed under "Future ideas" below. The original plan also allowed labeled AI-made images from the
   community: not in 1.0, and ask the user before opening that door later.
5. Effects are the user's choice. The original picture is always shown first, unchanged except for cropping to the screen.
6. No ads, no tracking, no accounts, no server. Open source, with open-source libraries only.
7. "Midnight gallery" look: the artwork is the main color on screen.

Clutter rules, approved by the user. They win over any feature:
1. The artwork is the main color on screen. Amber marks only the current choice or the main button.
2. Never more than one group of controls visible at a time.
3. New features go into an existing place. No new bottom tabs.

**Left out on purpose, don't add:** Retro Dither, Warm Film, Tilt-shift, Matte fit, System Palette swatches, ML Kit, translations (the app is English only).
**Optional, after Chat 5:** the Generate screen. Ask the user whether and how to build it. It would get its own bottom tab, the one exception to clutter rule 3.
**Future ideas, after 1.0 (user's decision, 15 Dec 2026: skip now, keep for later). Don't build either without asking the user first.**
Both run only on the phone, are always labeled as AI, and never appear in Today, Explore or the daily pick.
- Style transfer: the user's own photo repainted in the style of a catalog painting. Tried on 15 Dec 2026 with the 12 MB Apache-2.0 model from
  `reiinakano/arbitrary-image-stylization-tfjs`: not good enough (woven pattern in skies, pale edges, low resolution). Needs a better model first.
- AI image generation and remixing: models are about 1 to 4 GB, fast only on recent flagship phones, and the model licenses and Qualcomm's
  closed libraries may clash with F-Droid.

## Working rules

- Repo `VST007/vst-walls`, package `com.vst.walls`, minSdk 26, targetSdk and compileSdk 36, JVM 17.
  AGP 8.13.2, Gradle 8.13, Kotlin 2.1.0, Compose BOM 2024.12.01, Coil 2.7.0, kotlinx-serialization 1.7.3 (plugin already applied).
- **There is no local Android build.** Push a branch and open a PR; GitHub Actions compiles, tests and produces the
  `vst-walls-debug-apk` artifact. Use `gh run watch` and `gh run view --log`. PRs need the REST API
  (`gh api repos/VST007/vst-walls/pulls -f ...`). Artifacts can't be downloaded from the sandbox.
- The user tests the APK on their phone and merges. Never push to `main`.
- Put math and state in plain Kotlin with unit tests (`app/src/test/java/com/vst/walls/`), Android drawing in `Renderer`.
- Explain results in plain words; the user tests by feature, not by code.

### Do not break

1. **One drawing path.** The preview and the final wallpaper both go through `Renderer`. A new effect that isn't in both is a bug.
2. **Gestures.** Pinch, twist and drag in `EditorScreen` (the `detectTransformGestures` block in `Preview`) keep their exact behavior.
3. **Offsets are fractions of the output size**, and every other size (blur radius, grain, fade length)
   scales with output width, so a small preview and a full-size export look the same.
4. **Look:** use only `ui/theme/Theme.kt`: Ink `#0E1014`, Surface `#12141A`, SurfaceHigh `#1D2027`, Line `#3A404A`,
   Paper `#EEEBE4`, Muted `#A7ABB3`, Amber `#F2B84B`, OnAmber `#1A1406`. Amber = selected or main action.
5. **Today tab** stays as it is (the user asked for this).
6. **Never start the "Nightly catalog" workflow on a branch without an input:** it would publish that branch's lists to everyone.
7. **`app-update` is the id of 1.0.0's update card.** Never use it for anything else.
8. **Pictures keep their places:** never reorder or remove lines in `pool.json`; `blocklist.txt` takes pictures out.

## 1.3.0: how it works

**Nature photos.** `catalog/nature.json` (50 photos) becomes `nature.json` next to `catalog.json`; apps before 1.3.0 never ask for it. In the app they are
`CatalogData.nature`, never part of `CatalogData.catalog`. That alone keeps them out of Today, the widget, auto-rotation and matching pairs: don't merge the two lists.
- `ExploreFilter` shows them for the chip (`ExploreQuery.NATURE`) and for a search without a category or mood. Not in the main list or under a color alone.
- Only the US National Park Service, every record checked by hand. The files are copies in the repo `vst-walls-photos`; the app never contacts the parks' server.
- Any doubt about the rights of a photo: it goes out. No park logo, and nothing that suggests the parks support the app.
- The 12 weekly pictures are something else and stay as they are. The user wants new photos to come with a version, not in the Monday pictures.

**Today widget.** `widget/`: `TodayWidget` (when and what), `WidgetWorker`, `WidgetPainter` (drawing), `WidgetStore` (the last picture, for days without internet).
- It asks `DailyPick.today` exactly as Today does. `HiddenViewModel` and `TodayViewModel.checkDay` redraw it when Today changes.
- The words are drawn into a picture, because Android ignores an app's own fonts in widgets.
- A job every 3 hours looks for a new day. It must exist as long as a widget does: without any job, WorkManager switches itself off and on, which updates the widgets in circles.
- A tap goes to Today through `MainActivity.onNewIntent`, whatever is open.

**Fresh list.** `isFresh(savedAt, now, updatedAt)`: a list saved before the app's last update counts as old. If the download fails, the old list stays.

**Check for updates.** In `CreditsSheet`. `Updater.check(again = true)` says `FOUND`, `NEWEST` or `FAILED`, and the button shows it. The check at the start stays quiet.
