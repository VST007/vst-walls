package com.vst.walls.update

import kotlinx.serialization.Serializable

/** Mirrors app.json, which catalog/build.py writes from the newest published GitHub release. */
@Serializable
data class AppRelease(
    val versionCode: Int,
    val versionName: String,
    val apk: String,
    val sha256: String,
    /** The release page, for phones that refuse to install from inside the app. */
    val page: String = "",
    /** The release notes, in Markdown. */
    val notes: String = "",
)

/** One line of What's new: "**Save picture:** keeps it in your gallery". */
data class Highlight(val title: String, val text: String)

object ReleaseNotes {
    private val BULLET = Regex("""^- \*\*(.+?):?\*\*\s*(.+)$""")

    /** The bullets of release-notes/<version>.md; everything else in the file is only for GitHub. Long bullets continue indented. */
    fun highlights(markdown: String): List<Highlight> {
        val bullets = mutableListOf<String>()
        markdown.lines().forEach { line ->
            when {
                line.startsWith("- ") -> bullets += line.trim()
                line.startsWith("  ") && line.isNotBlank() && bullets.isNotEmpty() -> bullets[bullets.lastIndex] += " " + line.trim()
            }
        }
        return bullets.mapNotNull { BULLET.find(it)?.destructured?.let { (title, text) -> Highlight(title, text) } }
    }
}
