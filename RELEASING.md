# Releasing VST Walls

## The first release, 1.0.0

The first 12 weekly pictures come out on **21 Dec 2026**. The app and the release notes promise new ones every week, so in this order:

1. Make the repo public and turn on the nightly catalog (below). Before 21 Dec 2026 the published list holds 2,000 pictures.
2. From 21 Dec 2026: run Nightly catalog and check that the published list has 2,012 pictures, 12 of them with `"released":"2026-12-21"`.
3. Only then: tag, test the draft's APK and publish, as in "Every release".

## Once: the signing key

Every version must be signed with the same key. If the key is lost, nobody can update the app any more: they would
have to uninstall it and lose their favorites. If someone else gets it, they can publish fake updates.
So: keep two backups (for example a password manager and a USB stick), and never put it in the repo or in a chat.

You need `keytool`. It comes with Java and with Android Studio (`C:\Program Files\Android\Android Studio\jbr\bin\keytool.exe`).
In PowerShell, in a folder that is **not** this repo:

```powershell
keytool -genkeypair -v -storetype PKCS12 -keystore vst-walls-release.p12 -alias vst-walls -keyalg RSA -keysize 4096 -validity 10000
```

Choose a long password. The name can be just `VST Walls`: it is visible in every APK. The alias must stay `vst-walls`.

Copy the key as text:

```powershell
[Convert]::ToBase64String([IO.File]::ReadAllBytes("$PWD\vst-walls-release.p12")) | Set-Clipboard
```

On GitHub, open Settings > Secrets and variables > Actions > New repository secret and add:

| Name | Value |
| --- | --- |
| `RELEASE_KEYSTORE_BASE64` | the text you just copied |
| `RELEASE_KEYSTORE_PASSWORD` | the password |

## Once: the nightly catalog (after the repo is public)

1. Settings > Pages > Source: **GitHub Actions**.
2. Settings > Secrets and variables > Actions > Variables: add `WEEKLY_START` = `2026-12-21`, the date of the first 12
   new pictures. New ones then come out every 7 days. **Never change or delete it later.** (If that happens by accident,
   the nightly job stops with an error and phones keep the list they have.)
3. In the same place, add `PUBLISH_PAGES` = `true`.
4. Actions > Nightly catalog > Run workflow. Then https://vst007.github.io/vst-walls/catalog.json should open.

GitHub pauses scheduled workflows in a public repo after 60 days without activity. To restart:
Actions > Nightly catalog > Enable workflow. Until then the app keeps the last catalog it downloaded.

## Adding pictures

The reserve holds a year of weekly pictures. The nightly job shows a warning when fewer than 8 weeks are left.

1. Raise `max_items` or add searches in `catalog/sources.json` and merge.
2. Actions > Nightly catalog > Run workflow, with the number of pictures the pool should hold in total (one more year = 624 more).
3. Put the `pool.json` from that run's artifact in `catalog/` with a pull request. New pictures only go to the end:
   never reorder or remove lines, use `catalog/blocklist.txt` instead.

New pictures get their story in the same run. To look again for stories behind pictures that have none, run the same workflow with
**stories** ticked: it publishes nothing and gives back a `pool.json`. Which museums' texts are allowed, and why: top of `catalog/stories.py`.

New pictures have no mood yet. To give them one, run the workflow with their ids in **moods** to look at them small, add the choices to
`catalog/moods.json`, and run `python catalog/moods.py apply`.

## The nature photos

They are in `catalog/nature.json`, a list of their own, and the files are in the public repo
[vst-walls-photos](https://github.com/VST007/vst-walls-photos) (GitHub Pages from `main`). To take one out, use `catalog/blocklist.txt` as for any picture.
Phones keep pictures by address, so a changed photo needs a new file name.

## Every release

The owner pushes the tag and presses **Publish release** himself. Nobody else does, Claude included.
(Claude's connection can do neither. The tag is pushed from PowerShell, not made on the Releases page: that would publish a release without an APK.)

The README and `PRIVACY.md` must not describe a version before people can get it: keep them on a branch of their own and merge it right after publishing.

1. Raise `versionCode` and `versionName` in `app/build.gradle.kts`, add `release-notes/<version>.md`, and merge to `main`.
2. On GitHub: Actions must be green on `main`. Then create the tag on `main`:
   `git tag v1.0.0 && git push origin v1.0.0`.
3. The **Release** workflow makes a draft release with the signed APK and its SHA-256. Install that APK and test it.
4. Press **Publish release**. The rest is automatic: **Tell phones about a release** starts Nightly catalog, which publishes `app.json`
   from that release. Every app from 1.1.0 on then shows a pop-up the next time it is opened. 1.0.0 has no such notice: it gets a card
   as the first picture in Explore, within about 12 hours.

The bullets in `release-notes/<version>.md` (`- **Title:** text`) are also the app's What's new, so write them for users and keep them to 3 to 6.

**Took out a bad release?** Delete it or make it a draft, then run Nightly catalog by hand: the notice goes back to the version before.
Phones that already updated can't go back, so fix it with a higher version number.

A test build (the `vst-walls-debug-apk` artifact) has a pretend update inside, so the whole way of updating can be tried without a release.
Test builds are a separate app, "VST Walls Test", so both can be on one phone.

## Reported images

Add the id from the issue to `catalog/blocklist.txt` and merge. The next nightly catalog leaves the image out.
To do it right away, run Nightly catalog by hand.

## Google's developer verification

From January 2027 Google rolls this out worldwide, step by step. On most Android phones, apps from unverified developers
then lose the normal install experience, also when the APK comes from GitHub. Choices and current rules:
https://developer.android.com/developer-verification
