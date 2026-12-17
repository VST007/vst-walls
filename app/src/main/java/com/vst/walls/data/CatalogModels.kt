package com.vst.walls.data

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** Mirrors catalog.json written by catalog/build.py. */
@Serializable
data class Catalog(
    val version: Int = 1,
    val generated: String = "",
    val licenses: Map<String, LicenseInfo> = emptyMap(),
    val count: Int = 0,
    val items: List<CatalogItem> = emptyList(),
)

@Serializable
data class LicenseInfo(
    val label: String,
    val url: String,
    @SerialName("credit_required") val creditRequired: Boolean = false,
)

@Serializable
data class CatalogItem(
    val id: String,
    val title: String,
    val creator: String = "",
    val year: String = "",
    val source: String,
    val sourceUrl: String,
    val license: String,
    val credit: String,
    val image: String,
    val thumb: String,
    val width: Int = 0,
    val height: Int = 0,
    val focus: List<Float> = listOf(0.5f, 0.5f),
    /** "crop", or "blur" = too small to fill a screen sharply. The daily pick and matching pairs leave it out. */
    val fit: String = "crop",
    val collections: List<String> = emptyList(),
    /** Color buckets for Explore, strongest first. See catalog/colors.py. */
    val colors: List<String> = emptyList(),
    /** Thumbnail width / height; 0 = unknown. */
    val aspect: Float = 0f,
    /** The source's own keywords, used only for search. */
    val tags: List<String> = emptyList(),
    /** The date a weekly picture came out, "2027-01-04"; empty for the launch set. */
    val released: String = "",
    /** A few whole sentences from the museum's own text, never rewritten; empty for most pictures. See catalog/stories.py. */
    val story: String = "",
    /** The license of the story, which can differ from the picture's. */
    val storyLicense: String = "",
    /** The museum's text goes on after the story. */
    val storyShortened: Boolean = false,
    /** Moods for Explore, chosen by eye; empty for most pictures. See catalog/moods.py. */
    val moods: List<String> = emptyList(),
) {
    val focusX: Float get() = focus.getOrElse(0) { 0.5f }.coerceIn(0f, 1f)
    val focusY: Float get() = focus.getOrElse(1) { 0.5f }.coerceIn(0f, 1f)
}

/** Mirrors daily.json: one catalog id per date for the next 30 days. */
@Serializable
data class Daily(
    val version: Int = 1,
    val generated: String = "",
    val days: List<DailyDay> = emptyList(),
)

@Serializable
data class DailyDay(val date: String, val id: String)
