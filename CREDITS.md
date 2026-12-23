# Credits and image licenses

VST Walls shows a museum image only if the image's own record is marked CC0 or public domain.
The app shows each image's source, license and credit line.

| Source | License used | How it is checked | Terms |
| --- | --- | --- | --- |
| The Metropolitan Museum of Art | CC0 1.0 | `isPublicDomain` is true on the object record | https://www.metmuseum.org/hubs/open-access |
| Art Institute of Chicago | CC0 1.0 | `is_public_domain` is true | https://www.artic.edu/image-licensing |
| Cleveland Museum of Art | CC0 1.0 | `share_license_status` is `CC0` | https://www.clevelandart.org/open-access |
| National Gallery of Art, Washington | CC0 1.0 | `openaccess` is 1 on the image record | https://www.nga.gov/artworks/free-images-and-open-access |
| Rijksmuseum, Amsterdam | Public domain or CC0 1.0 | `edm:rights` is exactly one Public Domain Mark or CC0 link | https://www.rijksmuseum.nl/en/data/policy |
| NASA | Public domain (US government work) | NASA has no license field, so the credit must name NASA and nobody else: no other agency, university, company or outside photographer. Not from JPL | https://www.nasa.gov/nasa-brand-center/images-and-media/ |
| US National Park Service (nature photos) | Public domain (US government work) | Chosen one by one: the photo's record says "Public domain:Full Granting Rights" and names a park photographer. Read again when the photo was copied | https://www.nps.gov/aboutus/disclaimer.htm |

## Stories

The story behind a picture is the first few sentences of the museum's own text. The app names the museum under it and says when the text was shortened.

| Source | License of the text | Terms |
| --- | --- | --- |
| Art Institute of Chicago (`description`) | [CC BY 4.0](https://creativecommons.org/licenses/by/4.0/) | https://api.artic.edu/docs/ |
| Cleveland Museum of Art | CC0 1.0 | https://www.clevelandart.org/open-access |
| Rijksmuseum, Amsterdam | CC0 1.0 | https://www.rijksmuseum.nl/en/data/policy |
| NASA | Public domain (US government work), with the same credit check as the picture | https://www.nasa.gov/nasa-brand-center/images-and-media/ |

No museum, NASA or National Park Service logo is used in the app, and nothing here suggests that any of these
institutions endorses the app.

## Fonts

Both fonts are bundled in the app under the SIL Open Font License 1.1. The license texts ship inside the app.

| Font | Used for | Copyright | License |
| --- | --- | --- | --- |
| Space Grotesk | Titles and headings | The Space Grotesk Project Authors, https://github.com/floriankarsten/space-grotesk | [OFL 1.1](app/src/main/assets/licenses/SpaceGrotesk-OFL.txt) |
| Inter | All other text | The Inter Project Authors, https://github.com/rsms/inter | [OFL 1.1](app/src/main/assets/licenses/Inter-OFL.txt) |

## Software

The app's own code is under the [GPL-3.0](LICENSE). It uses Android Jetpack (with Compose and WorkManager), Kotlin and its
libraries, Coil, OkHttp, Okio and Accompanist, all under the [Apache License 2.0](app/src/main/assets/licenses/Apache-2.0.txt).
All license texts can also be read inside the app: Explore, then the info icon.

## Report a problem with an image

In the app, open the image's details and tap "Report this image", or
[open an image report](https://github.com/VST007/vst-walls/issues/new?template=image-report.yml). Reported images are
removed from the catalog while the report is checked.
