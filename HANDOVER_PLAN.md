# VST Walls: plan

**Working on 1.2.0? Read only these sections and skip the rest, to save tokens:** "1.2.0 (in progress)" just below, "The concept",
"Working rules" and "Do not break". The rest is history; search it when you need it. Then read only the code files your feature names.

## 1.2.0 (in progress)

One release, five features, built one at a time on branch `update-1.2.0` (draft PR #5). The user approved working in this public repo.
After each feature: push, wait for GitHub, give the user a direct link to the `vst-walls-debug-apk` artifact and a short phone checklist, and
**go on only when the user says it's good**. Plain words, short answers. Ask before merging, publishing, tagging or releasing.
If feature 4 or 5 gets stuck, tell the user: the release goes out without it.

| # | Feature | Status |
| --- | --- | --- |
| 1 | Not for me | [x] built, phone-tested by the user on 17 Dec 2026 |
| 2 | Share a picture | [x] built, phone-tested by the user on 17 Dec 2026 |
| 3 | Matching pair | [x] built, phone-tested by the user on 17 Dec 2026 |
| 4 | Story behind each picture | [x] built, phone-tested by the user on 17 Dec 2026 |
| 5 | Moods | [ ] **next: start here** |
| - | Suggest a feature (link in the app and README), see below | [ ] after Moods |
| - | What's new, README, `PRIVACY.md`, credits, this file | [ ] at the end |
| - | Shorten this file: move the history to `HANDOVER_HISTORY.md`, keep only what new work needs (asked by the user on 17 Dec 2026) | [ ] only after 1.2.0 is released; remind the user then |

The version is already 1.2.0 (10200). Add one `- **Title:** text` line to `release-notes/1.2.0.md` with each feature (6 at most; it is the app's What's new).
WordPress photos are dropped. New picture sources are researched separately.

**Approved mockup** (Design artifact "VST Walls 1.2.0 mockup", slug `6e24d428-d617-4539-b246-835dc0f86594`; everything you need from it is written here).
Lean and minimal is the user's first wish: no new tabs, no new buttons on the card, no new icons in Explore's header.

Card on a picture, from top to bottom: category and license, title, byline (names the museum), **two lines of story**, a thin `Line` divider,
the row **Matching pair  >**, then Set as wallpaper and the three dots. A picture without a story or a pair keeps the card exactly as in 1.1.0.
Today gets only the three dots, never the story lines or the pair row.

**1. Not for me** (done): `data/HiddenStore.kt` (`filesDir/hidden.json`), `ui/HiddenViewModel.kt`, `ui/HiddenSheet.kt`, `MoreMenu` in `ArtworkScreen.kt`,
`hideOrBringBack` and the Undo message in `AppRoot.kt`.
- A hidden picture never comes up in Today or auto-rotation, also when it is a favorite, but stays in Explore, where its menu says "Bring back".
- `DailyPick.today(..., hidden)` gives Today and the rotation the same replacement.
- The list opens from the clock icon's sheet; its line shows only when something is hidden.
- The messages at the bottom use the theme's `inverse*` colors and cover exactly the card's row of buttons.

**2. Share a picture** (done): `wallpaper/PictureSharer.kt` (file in `cacheDir/shared`, at most 3000 px, plus the text), `share` in `ApplyViewModel`,
the `FileProvider` in the manifest (`res/xml/shared_files.xml`).

**3. Matching pair** (done): `data/MatchingPairs.kt` (who is the same artist, which picture fits best), `ui/PairViewModel.kt`, `ui/PairSheet.kt`,
`onPair` in `ArtworkScreen.kt`, `applyPair` in `ApplyViewModel`, `WallpaperTransform.drag` (never shows an empty edge).
- The row sits between the byline and the buttons, under a thin divider. Feature 4's two story lines go right above that divider.
- 1,080 of the 2,623 pictures in `pool.json` get a partner, by 241 artists. Never Art Institute of Chicago, NASA or unknown artists.
- Almost the same title = another print of the same work, so never a pair. Also skips a few real pairs (Waterloo Bridge at dusk / at sunset); that is on purpose.
- Asked by the user on 17 Dec 2026: pinch to crop in the pair sheet (`WallpaperTransform.pinch`, 1x to 4x), not only drag. Phone-tested the same day.
- Both wallpapers are drawn before the first is set. If the home screen fails after the lock screen worked, the message says so.

**Bug fix, asked by the user on 17 Dec 2026** (done, phone-tested the same day): every picture starts in Crop, also in auto-rotation and pairs. Before, small ones started
in Gradient fade. `isOldStartingFade` corrects hearts that had saved that fade (favorites file version 1 -> 2); a fade the user chose stays.
The release notes now have 5 of at most 6 lines: exactly room for Moods.

**For tests:** `AppScreensTest` starts every test with its own app and catalog (`freshApp()`). A test with other pictures writes `catalog.json` and calls it again.

**4. Story** (done): `catalog/stories.py` (asks the museums, picks the sentences, says why each museum's text is allowed), fields `story`, `storyLicense`,
`storyShortened` in `pool.json` and `CatalogItem`, two lines on the card and the full text in `InfoSheet`, both in `ArtworkScreen.kt`.
- 2 or 3 whole sentences of the museum's own text, never rewritten. A tap opens About with the story on top and "Source: <museum>, shortened" under it.
- 736 of the 2,000 launch pictures have one (Cleveland 277, Chicago 173, Rijksmuseum 161, NASA 125), 903 of the whole pool. Never promise "every picture".
- The Met and the National Gallery of Art allow only basic facts: no stories from them. Chicago's text is CC BY 4.0, so its license is linked under the story.
- Test builds show the catalog inside them and never download the published one, which lacks unfinished features (found on the user's phone).
- Today's card never shows it, its About sheet does. A phone turned sideways has no room for the two lines.
- Favorites saved earlier get the catalog's newer entry in Explore (`refreshFavorites` in `ExploreViewModel`), so they get their story too.
- Museum servers are blocked in Claude's sandbox, and so are artifact downloads. The "Nightly catalog" workflow with `stories` ticked asks them, publishes
  nothing, and prints the texts packed in its log (lines starting with RAW: base64 of gzipped JSON), which `gh run view --log` can read.
  **Never start that workflow on this branch without an input: it would publish the branch's catalog to everyone.**

**5. Moods** (Calm, Dark, Stormy, Cozy): one "Mood" chip with a small arrow, first in Explore's row, before Favorites. It opens a small menu; the chosen mood replaces the
label, in amber with an x that clears it. All other chips stay exactly as they are. A mood or a category, never both: choosing one clears the other. Search and color still combine.
About 200 pictures. **Claude suggests the sorting by looking at the pictures, the user approves it.** Store it in the catalog, not in the app's code.

Suggested way to build it (a plan, nothing of it exists yet):
1. **Shortlist without looking:** from the 2,623 pictures in `catalog/pool.json`, pick about 400 by `title`, `story`, `tags`, `collections` and `colors`
   (storm, moonlight, snow, interior, fireside...). Print counts, not lists.
2. **Look at them cheaply:** museum servers and artifact downloads are blocked in the sandbox, but the run's log can be read. Add a `moods` input to
   `.github/workflows/catalog.yml`, like `stories`: it downloads the shortlist's `thumb`s, makes numbered contact sheets (Pillow, about 30 small pictures each)
   and prints them as base64 in the log. The `stories` job shows how, with `RAW` lines. Start it with
   `gh workflow run catalog.yml --ref update-1.2.0 -f moods=true -f collect=0`. The `build` job must skip it too, or it publishes.
3. **Sort by eye,** about 50 each. A picture may have two moods; leave out the doubtful ones. Dark is for low light, not for sad or violent scenes.
4. **The user approves** the sorting before the app part is finished: show it as a private page with the four groups, the pictures loaded from their `thumb` addresses.
   If that page can't load them, put the small pictures into it.
5. **Catalog:** a new optional field `moods` (list, left out when empty) in `pool.json`, without moving lines. Keep the choices in a small file such as `catalog/moods.json` (id to moods),
   so later additions are easy, plus a test: known moods only, known ids only, at least 30 launch pictures each.
6. **App:** `CatalogItem.moods` with a default, `mood` in `ExploreQuery` and `ExploreFilter.apply` (`data/ExploreFilter.kt`), the chip and menu at the start of the row
   in `Filters` (`ui/ExploreScreen.kt`; chips come from `ui/Chips.kt`, the menu's look from `MoreMenu` in `ArtworkScreen.kt`). No Mood chip if no picture has one.
   Tests: `ExploreFilterTest`, and one in `AppScreensTest`.
7. Release note line, push, test build, phone checklist. Then the end tasks below.

Read for this: the files named in steps 5 and 6, `catalog/build.py`, `.github/workflows/catalog.yml`. Not needed: `collect.py`, `EditorScreen.kt`, everything in `wallpaper/`.
A script that edits several files should stop everything when one edit fails (`python3 ... && git commit ...`): a half-done edit once got built.

**Suggest a feature** (asked by the user on 17 Dec 2026: in the README, and in the app's info sheet). The user leans to GitHub only: the leanest way, and whoever really wants a feature won't mind an account:
- One text link "Suggest a feature" in `CreditsSheet.kt`, in the row with What's new and Share the app. It opens a short GitHub form with the app's version filled in
  (new `.github/ISSUE_TEMPLATE/feature-idea.yml` and `AppLinks.suggestFeature()`, like `reportImage`). No new icon, no server, no data collected by the app.
- The form: "What would you like?" (required) and "Why would it help?" (optional). People can vote with a thumbs-up on ideas that are already there.
- Nothing else: no Google Form, no pop-up, no reminder, no extra text about YouTube comments (the sheet already has a YouTube link).
- The form works only once it is on `main`, so before the merge it can't be tried from a test build.
- README: a short "Ideas" section with the link to the form.

**The user's idea behind it (17 Dec 2026):** the cultural side matters: people learn about real art by real people. Keep that calm: no quizzes, lessons or "learn" tab.
AI helped write the code; it never makes the art or the stories.

Planned 15 Dec 2026 against commit `a73b348` (branch `explore-screen`, PR #1). Line numbers refer to that commit.
Each chat reads **this file and the files listed for its milestone**, nothing else.

## Status

| Chat | Milestone | Done | Branch / PR |
| --- | --- | --- | --- |
| 1 | Full-screen viewer, tabbed editor, Fit and Adjust | [x] | `chat1-viewer-editor` / PR #3 |
| 2 | Favorites, auto-rotation, own photos | [x] built and phone-tested; timed wallpaper rotation tested by the user on 17 Dec 2026, works | `chat2-favorites-rotation` / PR #4 |
| 3 | Public GitHub release v1.0 | [x] built and phone-tested; going public waits for Chats 4 and 5 | `chat3-release-v1` / PR #5 |
| 4 | Style tab, before the first release: filters, radial focus, Lock / Home preview | [x] built and phone-tested | `chat4-style-tab` / PR #7 |
| 5 | More pictures and museums, before the first release | [x] built and phone-tested | `chat5-more-museums` / PR #8 |
| 1.2.0 | Five features, see above | [ ] in progress | `update-1.2.0` / PR #5 |
| 1.1.0 | Updates itself, What's new, save to gallery, themed icon, share | [x] released on 17 Dec 2026 | `update-1.1.0` |

**Which branch to start from:** `main` if it contains the previous milestone (for Chat 1: if it contains this file).
Otherwise the previous milestone's branch from the table (for Chat 1: `explore-screen`).
Every chat fills in its row, ticks its checklist and adds to "Notes between chats" at the end.

## What we are building

A calm gallery app: open it, see one artwork, adjust it if you like, set it. Everything else stays out of sight until needed.
GitHub releases come first; Google Play stays possible with the same code.

### The concept (don't drift from this)

**Real art by real people, plus real space photography, free for everyone.** If a feature works against a line here, stop and ask the user.

1. Real artworks from museums and real NASA images are the heart of the app: Today, Explore and the daily pick show only these
   (the user's own photos appear only under their Favorites).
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
**For 1.2 (planned first as the update after 1.0; moved on 17 Dec 2026, because it waits for WordPress): a "Photography" collection.** About 200 to 300 nature, landscape and night photos from the
WordPress Photo Directory (wordpress.org/photos: CC0 only, reviewed by volunteers, no faces or brands, at least 2000 x 2000).
- Use its own public API, not Openverse, whose terms forbid scraping. Not StockSnap: its terms forbid robots.
- One chip in Explore. Never in Today or the daily pick, so museum art stays the heart of the app.
- Before building: ask photos@wordpress.org whether the app may load images from their servers. Check the CC0 mark on each photo's own record.
- Prefer older photos, and look at every one: the moderators refuse AI images, but people do submit them.
**Later, if people ask:** shareable looks (`community/presets`), Google Play, Quick Settings tile.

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

## Current code

(As it was before Chat 1. What Chat 1 changed is under "Notes between chats".)

All under `app/src/main/java/com/vst/walls/`.

| File | What it does |
| --- | --- |
| `ui/EditorScreen.kt` (216) | The "Adjust wallpaper" screen. `EditorScreen(item, onClose, onApply: (Target, EditState) -> Unit)` |
| `ui/ArtworkScreen.kt` (236) | Full-screen artwork + details card + info sheet. Today calls it without `onBack`, Explore with `onBack` |
| `ui/AppRoot.kt` (134) | Bottom bar, snackbar, and which layer shows: `tab`, `opened: OpenArtwork?`, `editing: CatalogItem?` |
| `ui/ApplyViewModel.kt` (44) | `apply(item, target, edit)`; `applying` and `message` StateFlows |
| `wallpaper/Transform.kt` (63) | `Target`, `Fit`, `EditState`, `Placement`, `WallpaperTransform` (pure math) |
| `wallpaper/Renderer.kt` (77) | `matrix`, `background`, `drawScene`, `render`, private `blurWhole`; also `ScreenSize.get(context)` |
| `wallpaper/Blur.kt` (61) | Box blur x3 on pixels, any Android version |
| `wallpaper/CropMath.kt` (44) | `cropToScreen`, `cropTooSoft` (picks the starting fit) |
| `wallpaper/WallpaperSetter.kt` (47) | Loads the full image, renders, calls `WallpaperManager.setBitmap`; `loadBitmap(context, url, maxSide)` |
| `data/CatalogRepository.kt` (89) | `CatalogRepository.get(context).load()` gives `CatalogData(catalog, daily, origin)` |

Tests that use the state class: `app/src/test/java/com/vst/walls/TransformTest.kt`.

### State variables in EditorScreen

- `screenW`, `screenH`: real screen pixels, from `ScreenSize`.
- `startFit`: BLUR when `item.fit == "blur"` or `CropMath.cropTooSoft(...)`, otherwise CROP.
- `edit: EditState` (`fit`, `zoom`, `rotation`, `offsetX`, `offsetY`, `blur`), `target: Target` (default BOTH).
- `bitmap: Bitmap?` (software, at most 1600 px), `failed`, `box: IntSize` (preview size in pixels).

### Transform logic

- Gesture: `offset += pan / boxSize`; `zoom *= pinch`, clamped to 0.2..8; `rotation += twist` (degrees, clockwise).
- `placement()`: base scale = `max(sx, sy)` for CROP, `min(sx, sy)` for every other fit; times `zoom`; image center =
  output center + offset * output size.
- `matrix()`: move image center to origin, scale, rotate, move to the placement center. `WallpaperTransform.map()` is the
  tested pure version of the same order; keep the two in step.
- Rotate 90 = `nextQuarterTurn` (snaps first). Choosing a fit resets zoom and offset but keeps rotation and blur.
  Reset returns everything except the fit to default.

### Preview and export today

- Preview: `Canvas` -> `Renderer.drawScene(nativeCanvas, bmp, background, w, h, edit)`, with `Modifier.blur` on top
  (a RenderEffect, so live blur shows only on API 31+).
- Export: button -> `onApply` -> `AppRoot` closes the editor -> `ApplyViewModel.apply` -> `WallpaperSetter.apply` ->
  `loadBitmap(long side * 2)` -> `Renderer.render(src, screenW, screenH, edit)` on `Dispatchers.Default` (software canvas,
  then `blurWhole`) -> `setBitmap(result, null, true, flags)`.

## Target state model

Chat 1 creates `wallpaper/WallpaperEditState.kt` with **all** fields, so later chats only connect them.

```kotlin
@Serializable enum class FitMode { CROP, BLURRED, GRADIENT }
@Serializable enum class WallpaperFilter { ORIGINAL, OLED_NOIR, DUOTONE, FILM_GRAIN, RIBBED_GLASS, GLOW }
@Serializable enum class DuotoneColors { MIDNIGHT, FOREST, PLUM, EMBER, OCEAN }   // each with a dark and a light color
enum class PreviewOverlayMode { LOCK, HOME, OFF }

@Serializable
data class WallpaperEditState(
    val fitMode: FitMode = FitMode.CROP,
    val zoom: Float = 1f,               // 0.2..8
    val rotation: Float = 0f,           // degrees, clockwise
    val offsetX: Float = 0f,            // fraction of output width
    val offsetY: Float = 0f,            // fraction of output height
    val blur: Float = 0f,               // 0..1
    val dim: Float = 0f,                // 0..0.8, opacity of the black scrim
    val contrast: Float = 1f,           // 0.5..1.5, 1 = unchanged
    val saturation: Float = 1f,         // 0..2, 1 = unchanged
    val selectedFilter: WallpaperFilter = WallpaperFilter.ORIGINAL, // used from Chat 4
    // Radial focus, used from Chat 4. In image space, so it stays on the same part of the picture when that moves.
    val focusEnabled: Boolean = false,
    val focusX: Float = 0.5f,           // fraction of image width
    val focusY: Float = 0.5f,           // fraction of image height
    val focusSize: Float = 0.3f,        // radius, as a fraction of the image's short side
    // Added on 16 Dec 2026. Older favorites don't have these, so the defaults must change nothing.
    val duotoneColors: DuotoneColors = DuotoneColors.MIDNIGHT,
    val vignette: Boolean = false,
    val progressiveBlur: Boolean = false,
    @Transient val previewOverlayMode: PreviewOverlayMode = PreviewOverlayMode.OFF, // used from Chat 4; never exported or saved
)
```

- `@Transient` is `kotlinx.serialization.Transient`. Serializable because Chat 2 saves the state with each favorite.
- Renames: `EditState` -> `WallpaperEditState`, `fit` -> `fitMode`, `Fit` -> `FitMode`, `Fit.BLUR` -> `FitMode.BLURRED`.
  Touches `Transform`, `Renderer`, `WallpaperSetter`, `ApplyViewModel`, `ArtworkScreen`/`AppRoot` if needed, `EditorScreen`, `TransformTest`.
- Add `reset()` (all defaults, but keeps `fitMode` and `previewOverlayMode`) and `withFit(mode)` (zoom and offset reset, rest kept). Test both.
- Derived data (soft background) is **not** state. Keep it in `SceneAssets`, next to the bitmap.

## Render order (fixed for all milestones)

Same order in preview and export. Later chats fill in their step and must not reorder.

1. **Scene**: fit background, then the image with its transform.
2. **Tone**: saturation, then contrast around mid-grey, as one `ColorMatrix`, applied by a `saveLayer` paint inside `drawScene`
   (works on every Android version).
3. **Blur**: RenderEffect in the preview (API 31+), `blurWhole` in the export. Then **progressive blur**, on top of it.
4. **Filter** (Chat 4).
5. **Focus zone** (Chat 4): a second copy of steps 1-2 only (sharp, unfiltered), masked to the zone with a soft edge, drawn over the result.
6. **Vignette**: over the focus too, so a circle near an edge doesn't leave a bright hole.
7. **Dim**: black at `dim` opacity over everything. Last, so it darkens predictably and stays readable behind icons.

Overlays (Chat 4) are separate composables above the preview canvas and never enter `Renderer`.

In the preview, read the state inside `Canvas {}` and `graphicsLayer {}` lambdas, not in composition, so sliders only redraw.

## Editor layout

- Top bar, then the preview (as large as fits), then small tabs (two until Chat 4 adds Style) with **one group showing at a time**, then Set wallpaper pinned at the bottom.
- **Fit:** fit chips (scrollable row, styled like `ExploreScreen`'s `FilterChip`s), Rotate 90.
- **Adjust:** Blur, Dim, Contrast, Saturation.
- **Style** (Chat 4; don't show an empty tab before then): filter chips; the Duotone color dots, only while Duotone is on;
  Radial focus, Vignette and Progressive blur; the Move switch, only while Radial focus is on. Never higher than Adjust, or the preview jumps.
- Reset is a text button in the top bar. Home / Lock / Both moves to a small bottom sheet that opens from Set wallpaper.
- The preview keeps the same size when switching tabs, so it never jumps.

---

## Chat 1: viewer, tabbed editor, Fit and Adjust

**Read:** `ui/EditorScreen.kt`, `ui/ArtworkScreen.kt`, `ui/AppRoot.kt`, `ui/ApplyViewModel.kt`, `ui/theme/Theme.kt`,
everything in `wallpaper/`, `TransformTest.kt`, `app/build.gradle.kts`.
**Create:** `wallpaper/WallpaperEditState.kt`, `wallpaper/Tone.kt`, tests for both.
**Dependency:** none new.

Fonts (part of the original design, never added; the app uses the phone's own font today):
- [x] Bundle **Space Grotesk** (titles and headings) and **Inter** (all other text) in `app/src/main/res/font/`, never downloaded at runtime.
      Files: `ofl/spacegrotesk` and `ofl/inter` in the `google/fonts` GitHub repo. Both are variable fonts, which work from API 26 (our minimum).
- [x] Set them once in `ui/theme/Theme.kt` (`Typography` + `LocalTextStyle`), so every screen, Today included, gets them. Only the typeface changes, no sizes or layout.
- [x] Letters a font lacks (some artwork titles) fall back to the phone's own font. Nothing to build for this.
- [x] Both use the SIL Open Font License: add the license texts and list them in `CREDITS.md`.

Full-screen viewer (user request, Explore images only):
- [x] In `ArtworkScreen`, when `onBack != null`: tapping the picture hides the details card and back button.
- [x] While hidden: pinch to zoom (1x to 5x), drag to move, kept inside the picture's edges. Double tap is not needed.
- [x] System Back, or another tap, brings the card back and resets the zoom. The next Back returns to the grid.
- [x] Today (`onBack == null`) is unchanged.
- [x] Soft dark gradient behind the status bar, so its white icons stay readable on pale pictures (seen on the user's phone).

Fit modes:
- [x] `Gradient fade`: `#000000` background; the image fades to it over 18% of its own length, on the two edges that face the bars
      (top and bottom, or left and right for an image narrower than the screen). Do it in image space (`saveLayer` + `DST_IN`)
      so the fade follows zoom and rotation.
- [x] `Crop` and `Blurred fit` look exactly as before. `startFit` logic unchanged.
- [x] `SceneAssets` built off the main thread (today `Renderer.background` runs inside `remember` on the main thread).

Adjust:
- [x] Dim 0-80%, Contrast 50-150%, Saturation 0-200%, with value labels. Contrast and Saturation read "0" in the middle.
- [x] Fix the slider track: at "Off" the Blur slider looks completely full, because the theme makes the unused track amber.
      Use an amber active track and a `Line` colored inactive track.
- [x] Tone matrix in `Tone.kt` as a plain `FloatArray(20)`, unit tested (neutral = identity, saturation 0 = grey).

Editor and export:
- [x] Tabs and the Home / Lock / Both sheet, as in "Editor layout".
- [x] `Renderer.render` follows the render order: scene, tone, blur, dim.
- [x] Phone check: each fit, with blur + dim + contrast + saturation, matches the preview.

## Chat 2: favorites, auto-rotation, own photos

**Read:** `wallpaper/WallpaperEditState.kt`, `wallpaper/Renderer.kt`, `wallpaper/WallpaperSetter.kt`, `ui/EditorScreen.kt`,
`ui/ArtworkScreen.kt`, `ui/AppRoot.kt`, `ui/ExploreScreen.kt`, `ui/ExploreViewModel.kt`, `data/ExploreFilter.kt`,
`data/CatalogModels.kt`, `AndroidManifest.xml`, `app/build.gradle.kts`.
**Create:** `data/FavoritesStore.kt`, `data/OwnPhotos.kt`, `work/RotationWorker.kt`, `work/RotationScheduler.kt`,
`ui/RotationSheet.kt`, tests for the store and the "next wallpaper" rule.
**Dependency:** `implementation("androidx.work:work-runtime-ktx:2.10.0")` (compiled with SDK 35; newer ones may need a newer toolchain)

Favorites (**missing today and needed by rotation**, so build them first):
- [x] `FavoritesStore`: JSON file in `filesDir` using the existing serialization plugin, so no database is needed. Entry = the full `CatalogItem`
      + `WallpaperEditState` + date, so a favorite survives its image leaving the catalog. Safe writes (temp file, then rename).
- [x] Heart on `ArtworkScreen` (saves with default settings) and in the editor top bar (saves the current look, or updates it).
- [x] A way to see and remove favorites: a "Favorites" chip first in Explore's chip row.

Auto-rotation:
- [x] Schedule icon in Explore's header (not in the editor, to keep its top bar calm). It opens a Material 3 bottom sheet: on/off, Every 6 hours / Daily / Every 3 days, Home / Lock / Both.
- [x] Source: `Daily pick` (default, works without favorites; uses `DailyPick.today` and the starting fit) or `Favorites`. With no favorites, that choice is
      disabled and says to add some. The daily pick changes once a day, so it offers no interval.
- [x] `PeriodicWorkRequest`, unique work, `ExistingPeriodicWorkPolicy.UPDATE`, network required. Android may run it late; say "about every".
- [x] For favorites, the worker takes the next one in order (never the same twice in a row when there are two or more) and renders it with its saved
      settings through `WallpaperSetter`. If an image fails, try the next one; retry later if all fail.
- [ ] SKIPPED by the user (15 Dec 2026), not tested: turn on rotation, restart the phone, confirm the wallpaper still changes.

Own photos:
- [x] One quiet entry point in Explore's header. Uses Android's photo picker (`PickVisualMedia`): no storage permission.
- [x] Opens straight in the editor, with all its tools. `WallpaperSetter.loadBitmap` already goes through Coil, which reads `content://` and `file://`.
- [x] No museum, license or credit is shown for an own photo.
- [x] Picker access is temporary: copy the photo into `filesDir/photos` when it becomes a favorite, and delete the copy with the favorite.
- [x] Photos never leave the phone. Exclude `filesDir/photos` from Android's cloud backup.

## Chat 3: public GitHub release v1.0

**Read:** `app/build.gradle.kts`, `build.gradle.kts`, `gradle/wrapper/gradle-wrapper.properties`, `.github/workflows/*`, `README.md`, `CREDITS.md`,
`AndroidManifest.xml`, `MainActivity.kt`, `data/CatalogRepository.kt`.

Asked on 15 Dec 2026: GPL-3.0, no contact email. Original note: code license (GPL-3.0 keeps forks open; Apache-2.0 allows closed forks), and when to make the repo public.
- [x] **Release signing key.** (Secrets added on 16 Dec 2026.) The user creates it and keeps a backup; it goes into GitHub Actions secrets, never into the repo or the chat. All
      future updates need this same key. `app/debug.keystore` is only for test builds.
- [x] Debug builds get `applicationIdSuffix ".debug"`, so test and release versions install side by side.
- [x] Workflow: pushing a tag like `v1.0.0` builds a signed release APK and attaches it to a GitHub Release with notes and a SHA-256.
- [x] compileSdk and targetSdk 36 (Google Play requires it for new apps). Needs a newer AGP and Gradle: check the current versions.
      Test Back gestures and large screens, where Android 16 ignores fixed orientation.
- [ ] Catalog hosting on GitHub Pages (free for public repos): repo variable `PUBLISH_PAGES=true`, then set `CATALOG_URL`. The bundled copy stays as the offline fallback.
      GitHub pauses scheduled workflows in inactive public repos, so note how to restart them.
- [x] Check the whole git history for secrets before going public.
- [x] `LICENSE`, README with screenshots and install steps, `PRIVACY.md` (no accounts, ads or tracking; images load from the museums' servers, which see the
      phone's IP address), open-source notices.
- [x] Credits inside the app: a sheet listing every source, its license and terms link, the app's version, its code license and open-source notices.
      One quiet entry point in Explore's header. Text from `CREDITS.md`.
- [x] "Report this image" link at the bottom of the info sheet (catalog images only). Opens a pre-filled GitHub issue with the image's id and title.
      Add the issue form and a contact email (ask the user which one). The builder skips ids listed in a small blocklist file.
- [x] Remind the user about Google's developer verification, which rolls out worldwide from January 2027 and also affects APKs from GitHub.

## Chat 4: Style tab

Comes **before** the first public release (user's decision, 15 Dec 2026), and so does Chat 5. Afterwards update `release-notes/1.0.0.md`,
the README's feature list and its editor screenshot. Don't release yet: Chat 5 comes first.

**Read:** `wallpaper/WallpaperEditState.kt`, `wallpaper/Renderer.kt`, `wallpaper/Transform.kt`, `wallpaper/Tone.kt`, `wallpaper/WallpaperSetter.kt`,
`wallpaper/SceneAssets.kt`,
`ui/EditorScreen.kt`, `ui/EditorHint.kt`, `ui/Chips.kt`, `ui/theme/Theme.kt`, tests `RendererTest.kt` and `AppScreensTest.kt`, and "Notes between chats" below.
**Create:** `wallpaper/Filters.kt`, `wallpaper/GpuExport.kt`, `wallpaper/FocusZone.kt`, `wallpaper/SceneAnalysis.kt`, `ui/PreviewOverlays.kt`, tests for the math.
**Dependency:** none new.

Filters (Original, OLED Noir, Duotone, Film Grain):
- [x] Preview, API 33+: one `RuntimeShader` per filter, `RenderEffect.createRuntimeShaderEffect`, chained after the blur effect, set in a
      `graphicsLayer {}` lambda. Create shaders once, update uniforms.
- [x] **Export can't use the software canvas: `RuntimeShader` needs hardware rendering.** Use `HardwareRenderer` + `RenderNode` + `ImageReader`
      (with a `HardwareBuffer`), as in Android's "Migrate from RenderScript" guide, then copy to a software `ARGB_8888` bitmap. Close every buffer, image and renderer.
- [x] Fallback for API < 33 and for a failed GPU export: `ColorMatrix` for OLED Noir and Duotone, a faint tiled noise bitmap for Film Grain.
- [x] Grain sized relative to output width, with a fixed seed. OLED Noir sends near-black to exactly `#000000`.

Radial focus:
- [x] One chip. Inside the circle the picture is sharp, in full color and unfiltered; outside it, blur and the filter apply. Dim covers everything.
- [x] Starts in the middle of the visible picture (inverse of `WallpaperTransform.map`), radius about 30% of the preview width. If blur is 0 and
      the filter is Original, set blur to 40%, or the chip would seem to do nothing.
- [x] While on, a small `Move: [ Focus | Picture ]` switch. Focus: drag and pinch change the circle. Picture: the existing gestures, unchanged.
- [x] Center stays inside the picture; radius 8% to 100% of the image's short side.
- [x] Thin outline while touching and for about a second after, preview only.
- [x] Mask: `RadialGradient` with `DST_IN` in a `saveLayer`, using the image's matrix, with eased stops and a soft edge of 50% of the radius. Plain canvas, no AGSL,
      so it works in the export and on every Android version. Never covers the fit background.
- [x] Below API 31 the preview can't show live blur (existing limit); the export is complete.

Lock / Home preview (simplified on 15 Dec 2026, this replaces the user's mockup):
- [x] One small icon button in a corner of the preview card. Each tap switches Off -> Lock -> Home -> Off. Always starts at Off, so the artwork is seen clean first.
      No "Preview:" bar, no color swatches.
- [x] Lock: clock (`10:09`), date and two corner buttons. Home: a faint icon grid and dock, invented shapes only. No status bar, no notification icons.
- [x] One neutral design for every phone. Android doesn't tell apps how the real lock screen looks, and people change their clocks, so don't copy One UI, HyperOS or Pixel.
      It answers one question: is the clock readable, and does it cover the important part of the picture?
- [x] The overlay fades out while the picture is pinched, twisted or dragged, and comes back after. It never blocks those gestures.
- [x] Text light or dark from the average luminance of the top 35% of a small render (64 px wide), off the main thread, about 150 ms after the last change.
- [x] Sizes relative to the card, decorative for screen readers (the button itself has a label), never in the exported wallpaper.
- [x] Phone check (15 Dec 2026, all good): ask the user whether it still feels calm. If not, remove Home first, then the whole preview.

## Chat 5: more pictures and museums

Also comes **before** the first public release (user's decision, 15 Dec 2026). Afterwards update the sources and picture counts in
`release-notes/1.0.0.md` and the README, then follow `RELEASING.md`. Ask the user before making anything public.

**Read:** `catalog/build.py`, `catalog/colors.py`, `catalog/sources.json`, `catalog/tests/*`, `.github/workflows/catalog.yml`, `CREDITS.md`,
`data/CatalogRepository.kt`, `data/ExploreFilter.kt`.

**Hard rule from the user:** only pictures that are legally OK to use. No clear CC0 or public-domain mark on the picture's own record = not in the app.

**Decided by the user (15 Dec 2026):**
1. Size: about 2,000 pictures at launch. More can be added later.
2. 12 new pictures every week, released by the nightly catalog job from a reserve that already passed the license checks (enough for a
   year, 624). Museums and themes are mixed. Released pictures are never removed or reshuffled. One "New this week" chip in Explore: no new
   tab, no notifications. Goes live when GitHub Pages is on; until then tested with simulated dates.
3. New sources: National Gallery of Art, Rijksmuseum and Library of Congress. Smithsonian not chosen.
4. Themes: all of them (landscapes and sea, flowers and nature, night and space, Japanese prints, animals, abstract and patterns, architecture).
5. NASA stays, with a stricter check: only photos credited to NASA itself, because its records have no license mark.

- [x] First raise `max_items` for The Met, Art Institute of Chicago, Cleveland and NASA. Watch build time (The Met needs 0.25 s between requests) and
      check that search and scrolling stay fast.
- [x] New sources: National Gallery of Art and Rijksmuseum. **Library of Congress was tried and left out:** 389 records of its "Free to Use" sets
      were read, 2 name the public domain, neither is usable. The rest say "No known restrictions", which the hard rule doesn't accept.
- [x] Weekly pictures and the "New this week" chip.
- [x] For each: re-read its current terms, filter on its own license field, add offline tests, and add it to `CREDITS.md` and the in-app credits.
- [x] Only CC0 and public domain here. ESO, ESA, Wikimedia Commons and Openverse wait until the app can show "modified" notes and per-image credit rules. Skip Pixabay.

---

## Decisions made

- 15 Dec 2026: no ML Kit or other Google Play services code; open-source dependencies only, so the app can also go to F-Droid.
- 15 Dec 2026: order and scope above approved by the user: clean design first, GitHub release first, Google Play later.

- 15 Dec 2026: the user wants the app to stay about real art by real people. Generate is only an option.
- 15 Dec 2026: Matte fit was built in Chat 1 and removed after the phone test: the user didn't like it. Gradient fade stays.
- 15 Dec 2026: the Lock / Home preview stays only in its simple form (one icon, Off at the start). A clean screen matters more than this feature.
- 15 Dec 2026: no AI in 1.0; style transfer and AI generation stay as ideas for later releases. "Real art by real people" is what makes the app different.
- 15 Dec 2026: Chats 4 and 5 both come before the first public release.
- 15 Dec 2026: the app is in English only. Headings use Space Grotesk, other text uses Inter, both bundled in the app.
- 15 Dec 2026: 2,000 pictures at launch and 12 new ones a week; what was chosen for Chat 5 is listed there.

## Notes between chats

(Each chat adds: what changed from the plan, new file or function names, anything the next chat must know.)

### Chat 1 (15 Dec 2026)

New files:
- `wallpaper/WallpaperEditState.kt`: the state model as planned, with `reset()`, `withFit()`, `MIN_ZOOM`, `MAX_ZOOM`, `MAX_DIM`. `EditState` and `Fit` are gone.
- `wallpaper/Tone.kt`: `Tone.matrix(contrast, saturation)`.
- `wallpaper/SceneAssets.kt`: the image, and its soft background. Get one with `WallpaperSetter.loadScene(context, url, maxSide, screenW, screenH)`,
  which does the work off the main thread. The editor and `WallpaperSetter.apply` both use it.
- `ui/ViewerMath.kt`: `CoverFit` and `ViewerState`, the pure math of the full-screen viewer in `ArtworkScreen`.
- `app/src/main/assets/licenses/`: the font licenses, shipped inside the APK. Chat 3's credits sheet can show them.

Changed from the plan:
- **Soft background:** always built for the real screen size, also in the preview, so both get the same one.
- **Blur strength:** the preview blur was softer than the saved one, because Android's RenderEffect counts its radius differently from our box blur.
  `WallpaperTransform.blurPlan` now describes the export blur and `previewBlurRadius` converts it for the preview. The saved wallpapers look as before.
  Anything in Chat 4 that blurs must use these two.
- **Viewer:** dragging at 1x also reaches the parts of the picture that the screen crops off. Explore loads its pictures at up to 3000 px, for detail when zooming.
- **Status bar gradient:** Explore's artwork screen only, because Today stays as it is.
- **Contrast and Saturation** snap to 0 near the middle.

For the next chats:
- `Renderer.drawScene(canvas, scene, w, h, edit)` does scene and tone, `Renderer.drawDim(...)` is the last step. The preview draws them as two canvases, with the
  RenderEffect blur on the first one only. Filter and focus (Chat 4) go between the two.
- `EditorScreen` passes the edit as a `MutableState`, so sliders don't recompose the screen. A new tab = a new `EditorTab` entry plus one more group in
  `OneGroupAtATime`, in the same order. That layout is always as tall as its tallest group, which keeps the preview from jumping.
- Titles and headings need `fontFamily = SpaceGrotesk`; every other `Text` gets Inter by itself.
- `RendererTest` uses Robolectric (test-only, not in the APK) to compare the preview drawing with the finished wallpaper for every fit.
  It doesn't cover the RenderEffect blur. Add every new effect to it.
- The unit tests and the rendered screens were checked on the build server, and the user tested the APK on their phone on 15 Dec 2026.

### Chat 2 (15 Dec 2026)

New files:
- `data/FavoritesStore.kt`: `FavoritesStore.get(context)`, one store for the screens and the worker. Newest first, in `filesDir/favorites.json`.
  An unreadable file is renamed to `favorites.json.damaged`, never overwritten.
- `data/OwnPhotos.kt`: own photos are normal `CatalogItem`s with an id starting with `own-`; check with `item.isOwnPhoto`.
  They have no source, license or credit, so **anything new about credits or reporting (Chat 3) must skip them**.
- `wallpaper/StartingLook.kt`: `startingLook(item, screenW, screenH)`, the old `startFit` logic, shared by the editor, the hearts and the daily rotation.
- `work/RotationRules.kt` (settings and the "next wallpaper" rule), `work/RotationScheduler.kt`, `work/RotationWorker.kt`, `ui/RotationSheet.kt`.
- `ui/FavoritesViewModel.kt` (hearts, opening own photos, cleaning up copies), `ui/Chips.kt` (`ChoiceChip`, the one chip style; use it for new chips).
- `res/xml/backup_rules.xml` and `data_extraction_rules.xml`: `photos/` and the rotation settings stay out of cloud backup and phone-to-phone transfer.

Changed from the plan, or decided here:
- **Today has no heart**, because its layout stays as it is. Today's picture is saved with the heart in the editor.
- **The editor opens a favorite with its saved look**, from any screen. Reset brings back the original.
- **Editor heart:** white outline = not a favorite, amber outline = favorite with unsaved changes (tap updates it), full = this look is saved (tap removes it).
- **Editor hint line** (`ui/EditorHint.kt`): the grey text under the preview also explains the heart and confirms a save or removal for 3 seconds.
- **Favorites chip** is the pseudo-collection `ExploreQuery.FAVORITES`, so it excludes the other collections, while search and color still work on it.
- **Daily pick** wakes up every 3 hours and does nothing if today's picture is already set, so it changes within hours of midnight.
- **Rotation sheet** changes nothing until Save. Turning it on, or changing the pictures or the screen, changes the wallpaper right away. The clock icon is amber while it is on.
- **Copies of own photos** are deleted a few seconds after their favorite is removed, once no picture is open.

For the next chats:
- WorkManager adds its own permissions to the APK (run after restart, network state, wake lock, foreground service). Mention them in `PRIVACY.md`.
- `WallpaperEditState` is now saved on phones. New fields need a default value; never rename or remove a field or an enum name.
- `RotationWorkTest` runs the real worker on simulated Android. Coil needs the main thread there, so never block it with `runBlocking` around image loading.
- The new screens were checked as screenshots on the build server. The user tested hearts, own photos, the
  immediate rotation change and the editor hint line on their phone on 15 Dec 2026; all work.
- **Phone check:** skipped here, but the user tested wallpaper rotation over time on 17 Dec 2026: it works. After a restart is still untested. It doesn't block later chats
  or the release. Turning the phone (screen rotation) was tested and works.

### Chat 3 (15 Dec 2026)

Decided by the user: code license GPL-3.0; no public email, contact only through GitHub issues.

New files:
- `RELEASING.md`: the signing key, the secrets, Pages, every release step, reported images. **Start there for a release.**
- `.github/workflows/release.yml`: a tag `v<versionName>` makes a **draft** release; the user tests its APK and publishes it.
  Notes come from `release-notes/<version>.md`. Secrets: `RELEASE_KEYSTORE_BASE64`, `RELEASE_KEYSTORE_PASSWORD`; key alias `vst-walls`.
- `data/AppLinks.kt` (GitHub links, pre-filled image report), `data/Credits.kt` (the credits sheet's text), `ui/CreditsSheet.kt`.
- `catalog/blocklist.txt`, `.github/ISSUE_TEMPLATE/image-report.yml`, `LICENSE`, `PRIVACY.md`.
- `AppScreensTest` starts the real app on a simulated phone, sideways phone and tablet, and checks Back, the editor and the credits.

Changed from the plan, or decided here:
- AGP 8.13.2 with Gradle 8.13: the newest 8.x. AGP 9 changes how Kotlin is set up, and SDK 36 doesn't need it.
- Test builds are a separate app, "VST Walls Test" (`com.vst.walls.debug`).
- `CATALOG_URL` is already set. Until Pages is on, the download fails quietly and the bundled catalog is used.
  The app downloads the catalog at most every 12 hours, and an empty or broken one never replaces a good one.
- Turning the phone no longer restarts the screen (`configChanges` in the manifest), so an open editor keeps its edits.
  In wide windows the editor shows the picture and the controls side by side. Portrait looks as before.
- The whole git history was checked: no keys, tokens or passwords except the public test key.

- **Blurred fit is no longer a choice** (the user found it pointless, and it is the same as Crop pinched out). Pictures that would turn soft
  now start in Gradient fade. `FitMode.BLURRED` stays in the code for favorites that were saved with it.
- The user tested the test app on their phone on 15 Dec 2026 and everything worked, before the Blurred fit change.
- README screenshots: `docs/screenshots/`, from the user's phone with the status bar cropped off.

Ask before making anything public.

For the next chats:
- A new source or library also goes into `data/Credits.kt` and `CREDITS.md`; `AboutTest` compares the sources. New servers go into `PRIVACY.md`.
- Every release raises `versionCode` and `versionName`.

### Chat 4 (15 Dec 2026)

New files:
- `wallpaper/Filters.kt`: the shaders, their simple versions (`Filters.colorMatrix`), `Grain`, `FilterShaders` (Android 13+) and `PreviewEffects` (the live
  preview's blur and filter, Android 12+).
- `wallpaper/GpuExport.kt`: runs a shader over the finished bitmap. If anything fails it returns null and `Renderer` uses the simple filter.
- `wallpaper/FocusZone.kt` (math of the circle), `wallpaper/SceneAnalysis.kt` (dark or light clock), `ui/PreviewOverlays.kt`.

Changed from the plan, or decided here:
- **Grain** is one fixed noise tile with the "overlay" blend, the same in the shader and the simple version. Pure black stays pure black.
- **Focus edge:** the circle's line lies in the middle of the soft edge (75% to 125% of the radius).
- **Fingers move the focus only while the Style tab is open** and its Move switch says Focus. On Fit and Adjust they always move the picture.
- Turning the focus off also removes the 40% blur it added, unless the user changed that blur.
- **`WallpaperEditState.look`** is the state without the Lock / Home preview. Compare, save and export that one.

For the next chats:
- Shader tests need `@Config(sdk = [35])`: the simulated Android 14 can't compile today's shaders. The last step of `GpuExport` (copying out of GPU
  memory) can't run on simulated Android at all, so **only a phone shows whether the export uses the shader**. The two versions look almost the same.
- Failed tests now print their full reason in the build log.
- `docs/screenshots/editor.jpg` still shows the editor without the Style tab. It needs a new screenshot from the user's phone.

### Chat 5 (16 Dec 2026)

How the catalog works now:
- `catalog/pool.json` is **one fixed list in order of release**: the first 2,000 are the launch set, the rest is the reserve. Never reorder it or remove
  lines; reported pictures go into `blocklist.txt`.
- `catalog/collect.py` asks the museums, checks licenses and adds to the end of the pool. It runs by hand only (Nightly catalog > Run workflow > collect).
- `catalog/build.py` publishes the pool up to a date. What is out follows from the date alone: launch + 12 for every 7 days since `WEEKLY_START`.
  The nightly job no longer asks the museums, so a museum outage can't shrink the catalog.
- Before publishing, the nightly job compares with the live catalog and stops if a picture would disappear or move.
- Going live needs two repo variables, `WEEKLY_START` and `PUBLISH_PAGES`: see `RELEASING.md`.

What each source gave, after license, size and quality checks:

| Source | Launch | Reserve |
| --- | --- | --- |
| National Gallery of Art | 470 | 147 |
| Rijksmuseum | 469 | 146 |
| Art Institute of Chicago | 353 | 110 |
| Cleveland Museum of Art | 352 | 110 |
| The Met | 198 | 62 |
| NASA | 158 | 49 |
| **Total** | **2,000** | **624** |

Changed from the plan, or decided here:
- The app bundles the whole launch set (before: 60 per source). Test builds pretend the weekly pictures started 8 days before the build, so
  "New this week" shows up for about a week after each build.
- The catalog's own order is the order in Explore. `mixSources` is gone; the collector mixes museums and themes.
- "New this week" (`ExploreQuery.NEW`) is the newest `released` date, shown until it is 8 days old. Without new pictures there is no chip.
- New collections: animals, japanese prints, architecture, patterns. They appear as chips in the existing row.
- Left out on purpose: portraits, religious and violent scenes, nudes, pale line engravings, very long formats, files over 30 MB, repeats of one work.
- **NASA's strict check removes nearly all Hubble and Webb pictures**, because they are shared with ESA, STScI or universities. What stays is mostly
  Sun, Moon, eclipses, auroras and Earth from space.
- Some Rijksmuseum titles exist only in Dutch.

For the next chats:
- The README screenshots still show the old catalog. New ones must come from the user's phone.
- The pictures were checked by license, size and title, and by the colors of their thumbnails, but nobody has looked at all 2,624.
- The user tested everything on their phone on 16 Dec 2026, all good. Next: the first public release, see `RELEASING.md`.

### After Chat 5 (16 Dec 2026)

- **Tiles in Explore grow and fade in** the first time each one comes onto the screen (`ui/Appear.kt`), as in a video the user sent. Not when scrolling
  back or returning from a picture. Android's "Remove animations" setting turns it off.
- **Welcome screen** (`ui/WelcomeScreen.kt`) the first time the app opens: what VST Walls is, over today's picture. One button, never shown again.
  Its "new ones every week" is true once the nightly catalog is live, so turn that on before publishing 1.0.0.

### Release 1.0.0 (16 Dec 2026)

Decided by the user: the public repo starts with **one fresh commit** in a new repo named `vst-walls`, and `WEEKLY_START` is **2026-12-21**.
The signing secrets must be added to that repo too. The order of the release is at the top of `RELEASING.md`.

- New screenshots: Today, Explore, an open picture and the Style tab.
- The daily pick uses only pictures that fill the screen (`fit` is `crop`). Every Art Institute of Chicago picture is `blur`, so that museum is
  in Explore but never in Today. The README and the release notes now say so.
- 150 pictures in the pool have no creator in the museum's record.
- All files and the whole git history were checked again: no keys, tokens or passwords except the public test key.
- Blocked `rijks-20020971` (Suzanne Perlman, 1959): marked CC0, but too recent to be sure. The last reserve picture (`nga-35088`)
  took its place in `pool.json`, so the launch list has exactly 2,000 pictures and the last reserve week has 11. This was possible
  only because no catalog had been published yet. From now on: never reorder or remove lines.
- The search hint says "aurora" instead of "nebula", which found nothing. `HANDOFF.md`, the old project history, is gone.

### Five more effects before 1.0.0 (16 Dec 2026)

Asked for by the user: Vignette, Progressive blur, Duotone colors, Ribbed glass and Glow. Nothing else was added, and no slider or tab.

- `wallpaper/Effects.kt` holds the numbers of each look. `Renderer` and `PreviewEffects` (in `Filters.kt`) draw them.
- **None of the new effects needs a shader**, so all of them reach the finished wallpaper the same way on every phone. Only Duotone still uses its old one.
- **Ribbed glass** is plain canvas drawing, in the preview too: the editor draws the finished layer once for each of the 16 ribs.
- **Progressive blur** is three softer and softer copies, each fading in further down, not one copy that fades in: that would look like a double image.
- **Glow** is made from a copy 360 px wide, about the size of the preview, so small stars glow as much in the preview as in the wallpaper.
- Before Android 12 the preview makes these two from a small copy (`Renderer.drawSimplePreview`). The Blur slider still doesn't show live there.
- **The Duotone colors count as a change only while Duotone is on** (`WallpaperEditState.look`), or the heart would ask to save a look that is the same.
- `OldFavoritesTest` holds a favorites file and colors recorded from the app before this change. Never change them to make the test pass.
- Phone-tested by the user on 16 Dec 2026, all good. `docs/screenshots/editor.jpg` is new and shows the new chips.
- The README has downloads and release badges (shields.io). They show an error until the repo is public and 1.0.0 is published.

### Swiping between pictures (16 Dec 2026)

Asked for by the user before 1.0.0. `ui/PicturePager.kt`: a picture opened from Explore sits in a pager with the list it came from.

- **The list is fixed while you swipe** (`OpenPictures`), so removing a favorite doesn't make the others jump.
- **No swiping while a picture is shown alone**: a drag moves the picture there. With the card showing, a picture must not listen for drags,
  or the pager never gets them.
- Back scrolls Explore to the last picture you saw. Today has one picture a day and no swiping. No arrows or hint, on purpose.

### 1.1.0 (17 Dec 2026)

Asked for by the user: the app must tell people about new versions and update itself from inside. 1.0.0 couldn't.

- `update/Updater.kt` reads `app.json`, downloads the APK after a tap on Update, checks its SHA-256 and gives it to Android's `PackageInstaller`.
  Android itself checks that the key is the same. Only links to this repo's releases are accepted.
- `app.json` is never written by hand: `catalog.yml` makes it from the newest published release, and `published.yml` starts that on publishing.
- The pop-up shows once per version (`WhatsNew.offered`); after that there is a line on top of Explore.
- **What's new is `release-notes/<version>.md`**, bundled as an asset. Only bullets like `- **Title:** text` count.
- **1.0.0 gets a card** (`app-update`) as the first item of the published list. Never use that id for anything else, and never give the card
  `"fit": "crop"` or a place in `daily.json`: auto-rotation would set it as a wallpaper.
- The card has two pictures: `update-card.jpg` for the tile, and `update-card-open.jpg`, as tall as a phone, because an opened picture fills the
  screen and loses its sides. Phones keep pictures by address, so a changed picture needs a new file name.
- The test APK carries a copy of itself, one version higher, to try updating (`-PtestUpdate` in `android.yml`).
- Self-updating is not allowed on Google Play, and F-Droid does updates itself: a version for a store must drop `update/Updater.kt`'s notice
  and the two install permissions in the manifest.
- Left out: a "Wi-Fi only" switch for auto-rotation (user's decision).
- Save to gallery needs Android 10 (no permission there); older phones don't see the button.
