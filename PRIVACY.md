# Privacy

VST Walls has no accounts, no ads, no analytics and no server of its own. Nobody collects data about you through the app.

## What the app connects to

The app needs the internet for its pictures. Like any website you open, these servers see your phone's IP address
and which file was asked for:

| What | Server |
| --- | --- |
| The list of pictures, and whether there is a newer version | GitHub Pages (`vst007.github.io`) |
| An update, only after you tap Update | GitHub (`github.com` and its download server) |
| The pictures | The Met (`images.metmuseum.org`), Art Institute of Chicago (`www.artic.edu`), Cleveland Museum of Art (`openaccess-cdn.clevelandart.org`), National Gallery of Art (`api.nga.gov`), Rijksmuseum (`iiif.micr.io`), NASA (`images-assets.nasa.gov`). The nature photos come from GitHub Pages (`vst007.github.io`), not from the parks |

With the Today widget on your home screen, the app also looks for a new picture a few times a day while it is closed.

Their own privacy policies apply to those requests. Links such as "View on source site", "Report this image"
and "Suggest a feature" open in your browser. Image reports and ideas are public GitHub issues and need a GitHub account.
An idea starts with the app's version filled in, which you can remove.

When you share a picture, Android hands it to the app you choose. VST Walls doesn't see who gets it.

## What stays on your phone

- Favorites, with the look you saved, the auto-rotation settings, that you have seen the welcome screen, and which version you were told about.
- The pictures you marked "Not for me".
- Copies of your own photos that you add to favorites. The app sees only the photos you pick, and never uploads them.
- The Today widget's last picture, so it can be shown without internet. It is never backed up, and goes when you remove the widget.
- Pictures you save to your gallery. They are yours, and stay there after the app is gone.
- Downloaded pictures, kept for a while so they load faster, and copies of pictures you shared, cleared when you share another one a day or more later.

If backup is on in your phone's settings, Android may include the favorites list, the "Not for me" list and the welcome screen note in your backup.
Your own photos and the rotation settings are left out. Uninstalling the app deletes everything else it stored on the phone.

## Permissions

| Permission | Why |
| --- | --- |
| Internet | Load the pictures and the list |
| Set wallpaper | Set the picture you choose |
| Install and update packages | Install a new version of VST Walls itself, only after you tap Update |
| Network state, run at startup, keep awake, foreground service | Added by Android's WorkManager library, which runs auto-rotation and the Today widget in the background and after a restart |

The first update needs your OK in Android's settings ("Allow from this source"). None of the others shows a question, and the app has no access to your photos, location or contacts.

## Questions

Open an issue: https://github.com/VST007/vst-walls/issues. Issues are public, so please leave out personal details.
