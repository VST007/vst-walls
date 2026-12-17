package com.vst.walls.data

import java.net.URLEncoder

/** The app's own pages on GitHub. */
object AppLinks {
    const val REPO = "https://github.com/VST007/vst-walls"
    const val PRIVACY = "$REPO/blob/main/PRIVACY.md"
    const val RELEASES = "$REPO/releases/latest"
    const val YOUTUBE = "https://www.youtube.com/@velianspeakstech"

    /** A new issue with the image already filled in. The names match .github/ISSUE_TEMPLATE/image-report.yml. */
    fun reportImage(item: CatalogItem): String = newIssue(
        "template" to "image-report.yml",
        "title" to "Image report: ${item.title.take(120)}",
        "image-id" to item.id,
        "image-title" to item.title.take(200),
        "image-link" to item.sourceUrl,
    )

    /** A new idea with the app's version already filled in. The names match .github/ISSUE_TEMPLATE/feature-idea.yml. */
    fun suggestFeature(version: String): String = newIssue("template" to "feature-idea.yml", "app-version" to version)

    private fun newIssue(vararg fields: Pair<String, String>) =
        "$REPO/issues/new?" + fields.joinToString("&") { (name, value) -> "$name=${encode(value)}" }

    private fun encode(text: String) = URLEncoder.encode(text, "UTF-8").replace("+", "%20")
}
