# VST Walls

<p>
<a href="https://github.com/VST007/vst-walls/releases/latest"><img align="middle" src="https://img.shields.io/github/v/release/VST007/vst-walls?style=for-the-badge&label=Download&color=F2B84B" alt="Download the latest version"></a>
<a href="https://youtu.be/6KAqcOtwwew"><img align="middle" src="https://img.shields.io/badge/Watch_on-YouTube-FF3B3B?style=for-the-badge&logo=youtube&logoColor=white" alt="Watch the video on YouTube"></a>
<a href="https://github.com/VST007/vst-walls/releases"><img align="middle" src="https://img.shields.io/github/downloads/VST007/vst-walls/total?label=downloads&color=F2B84B" alt="Downloads"></a>
<a href="https://github.com/VST007/vst-walls/issues/new?template=feature-idea.yml"><img align="middle" src="https://img.shields.io/badge/suggest_a-feature-6B717C" alt="Suggest a feature"></a>
</p>

A free, open-source Android wallpaper app from the VelianSpeaksTech channel. Every image is
public domain or CC0 from museums, NASA and the US National Park Service, and its license and credit travel with it.

<p>
  <img src="docs/screenshots/explore.jpg" width="24%" alt="Explore: search, collections, colors and the first pictures">
  <img src="docs/screenshots/picture.jpg" width="24%" alt="An open painting with its title, artist and license">
  <img src="docs/screenshots/nature.jpg" width="24%" alt="Nature photos from US national parks in Explore">
  <img src="docs/screenshots/editor.jpg" width="24%" alt="The editor's Style tab with the lock screen preview">
</p>
<p>
  <img src="docs/screenshots/widget.jpg" width="48%" alt="The Today widget on a home screen, with the picture of the day and its title">
</p>

## Install

1. On your phone (Android 8 or newer), open the [latest release](https://github.com/VST007/vst-walls/releases/latest)
   and download the `.apk` file.
2. Open it. Android may ask you to allow installs from your browser.
3. From 1.1.0 on, the app tells you about new versions and installs them when you tap Update. Your favorites stay.

Each release lists the APK's SHA-256, so you can check that your download is the original file.

## What it does

- **Welcome:** the first time the app opens, one short screen over the picture of the day says what VST Walls is.
- **Today:** one picture a day from The Met, the Cleveland Museum of Art, the National Gallery of Art, the Rijksmuseum or NASA.
- **Explore:** about 2,000 pictures from the same places and the Art Institute of Chicago, and 12 new ones every week, with search,
  collections, a color filter and four moods (Calm, Dark, Stormy, Cozy: small sets, chosen by eye). Pictures grow and fade in as you scroll, unless animations are off in the phone's settings.
  Open one and swipe to the next, or tap it to see it alone and zoom in.
- **Nature photos:** 50 photos from US national parks, chosen by eye, behind their own chip in Explore.
- **Today widget:** the picture of the day on your home screen. A tap opens it in the app.
- **Stories:** many pictures come with a few sentences from their own museum.
- **Matching pair:** two works by the same artist, one for the lock screen and one for the home screen.
- **Share a picture:** sends it to a friend with its title, artist and museum.
- **Not for me:** a picture you hide never comes up by itself again, until you bring it back.
- **Editor:** pinch, twist and drag; crop or gradient fade; blur, dim, contrast and saturation.
  Filters (OLED Noir, Duotone in five color pairs, Film grain, Ribbed glass, Glow), a focus circle that stays sharp, a vignette,
  a blur that grows toward the bottom, and a Lock / Home screen preview.
- **Favorites:** the heart keeps a picture together with your look.
- **Auto-rotation:** the daily pick or your favorites, changed by itself.
- **Save to gallery:** keeps a finished picture, with your crop and effects (Android 10 or newer).
- **Your own photos:** the same editor for them. They never leave your phone.
- **Credits:** every picture shows its source, license and credit line, and its creator if the museum names one.

No ads, no accounts, no tracking: see [PRIVACY.md](PRIVACY.md). No AI-made images in the catalog.

## Ideas

Missing something? [Suggest a feature](https://github.com/VST007/vst-walls/issues/new?template=feature-idea.yml) (needs a free GitHub account),
or give a thumbs-up to [an idea that is already there](https://github.com/VST007/vst-walls/issues?q=is%3Aissue+label%3Aenhancement).

## How it is built

**Who makes this?** I'm VelianSpeaksTech, a tech reviewer on YouTube. I co-build this app with Claude, an AI assistant: we trade ideas, Claude writes the code, and I test it on my own phones, call out what needs fixing, and decide what ships. The art and photos are made by real people, never by AI.

```text
catalog/                 Python catalog builder + tests
  collect.py             asks the museums, checks every license, adds to pool.json (by hand, rarely)
  pool.json              the pictures in their order of release: the launch set, then the weekly reserve
  build.py               publishes the pool up to a date: catalog.json + daily.json
  stories.py             asks the museums for their texts about the pictures
  moods.json, moods.py   which pictures are Calm, Dark, Stormy or Cozy
  nature.json            the nature photos: a list of their own, never the picture of the day
  colors.py              reads each thumbnail's main colors (needs Pillow)
  sources.json           which sources and searches collect.py uses
  blocklist.txt          reported images that stay out
  tests/                 offline tests with sample API responses
app/                     Android app (Kotlin, Jetpack Compose, minSdk 26)
community/               future community presets and images
.github/workflows/
  android.yml            tests, puts the catalog into the app, builds the debug APK
  catalog.yml            nightly catalog with the weekly pictures (publishes to GitHub Pages when enabled)
  release.yml            a version tag builds the signed APK for a GitHub Release
  published.yml          a published release reaches the phones within minutes
```

No server: GitHub Actions builds the catalog; phones load images straight from each source's
own image server. Only the nature photos are copies, in [vst-walls-photos](https://github.com/VST007/vst-walls-photos),
because the parks' server is too slow for an app.

### License rules in code

- The Met: `isPublicDomain` on each object record (search can't filter it).
- Art Institute of Chicago: `is_public_domain` search filter, checked again per item.
- Cleveland: `cc0` filter, and `share_license_status == "CC0"` per item.
- National Gallery of Art: `openaccess == 1` on the image record in the museum's open data.
- Rijksmuseum: `edm:rights` must be exactly one Public Domain Mark or CC0 link.
- NASA: no license field exists, so the credit must name NASA and nobody else. Skips JPL.
- US National Park Service: chosen and checked by hand. Each photo's record says "Public domain:Full Granting Rights" and names a park photographer.

## Build it

Push to `main`: the **Android build** workflow produces `vst-walls-debug-apk` under the run's
Artifacts. Download it, unzip and install the APK on your phone. It installs as "VST Walls Test", next to the
released app. Making a release: [RELEASING.md](RELEASING.md).

Run the catalog builder locally:

```bash
pip install pytest pillow
python -m pytest catalog/tests -q
python catalog/build.py --out site --weekly-start 2026-12-21 --today 2027-03-01   # the catalog on that date
```

## License

The code is under the [GNU General Public License v3.0](LICENSE): you may use, change and share it, and changed versions
that you share must stay open under the same license. Image, font and library licenses are listed in [CREDITS.md](CREDITS.md).
