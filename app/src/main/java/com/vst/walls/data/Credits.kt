package com.vst.walls.data

/** The credits sheet's text. Keep it in step with CREDITS.md. */
object Credits {
    data class Source(val name: String, val license: String, val terms: String)

    val sources = listOf(
        Source("The Metropolitan Museum of Art", "CC0 1.0", "https://www.metmuseum.org/hubs/open-access"),
        Source("Art Institute of Chicago", "CC0 1.0", "https://www.artic.edu/image-licensing"),
        Source("Cleveland Museum of Art", "CC0 1.0", "https://www.clevelandart.org/open-access"),
        Source("National Gallery of Art, Washington", "CC0 1.0", "https://www.nga.gov/artworks/free-images-and-open-access"),
        Source("Rijksmuseum, Amsterdam", "Public domain", "https://www.rijksmuseum.nl/en/data/policy"),
        Source("NASA", "Public domain", "https://www.nasa.gov/nasa-brand-center/images-and-media/"),
        Source("US National Park Service", "Public domain", "https://www.nps.gov/aboutus/disclaimer.htm"),
    )

    /** A license text that ships inside the app, in assets/licenses. */
    data class Notice(val what: String, val license: String, val file: String)

    val notices = listOf(
        Notice("VST Walls", "GPL-3.0", "GPL-3.0.txt"),
        Notice("Android Jetpack, Kotlin, Coil, OkHttp, Okio, Accompanist", "Apache 2.0", "Apache-2.0.txt"),
        Notice("Space Grotesk font", "OFL 1.1", "SpaceGrotesk-OFL.txt"),
        Notice("Inter font", "OFL 1.1", "Inter-OFL.txt"),
    )
}
