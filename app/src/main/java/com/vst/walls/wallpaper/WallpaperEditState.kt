package com.vst.walls.wallpaper

import kotlinx.serialization.Serializable
import kotlinx.serialization.Transient

/**
 * CROP starts with the image covering the screen; the others start with the whole image visible.
 * BLURRED is no longer offered, because it is CROP pinched out. Keep it: saved favorites can still have it.
 */
@Serializable
enum class FitMode { CROP, BLURRED, GRADIENT }

@Serializable
enum class WallpaperFilter { ORIGINAL, OLED_NOIR, DUOTONE, FILM_GRAIN, RIBBED_GLASS, GLOW }

/** The color pairs of Duotone: shadows and highlights, as red, green, blue from 0 to 1. Saved by name: never rename one. */
@Serializable
enum class DuotoneColors(val dark: List<Float>, val light: List<Float>) {
    MIDNIGHT(listOf(0.06f, 0.08f, 0.22f), listOf(1f, 0.91f, 0.74f)),
    FOREST(listOf(0.04f, 0.15f, 0.11f), listOf(0.94f, 0.95f, 0.76f)),
    PLUM(listOf(0.19f, 0.05f, 0.20f), listOf(1f, 0.82f, 0.74f)),
    EMBER(listOf(0.21f, 0.05f, 0.04f), listOf(1f, 0.85f, 0.55f)),
    OCEAN(listOf(0.02f, 0.15f, 0.21f), listOf(0.80f, 0.96f, 0.91f)),
}

enum class PreviewOverlayMode { LOCK, HOME, OFF }

/**
 * What the user chose in the editor. Offsets are fractions of the output size, so the same
 * state gives the same picture on the small preview and on the full-size wallpaper.
 */
@Serializable
data class WallpaperEditState(
    val fitMode: FitMode = FitMode.CROP,
    val zoom: Float = 1f,               // MIN_ZOOM..MAX_ZOOM
    val rotation: Float = 0f,           // degrees, clockwise
    val offsetX: Float = 0f,            // fraction of output width
    val offsetY: Float = 0f,            // fraction of output height
    val blur: Float = 0f,               // 0..1
    val dim: Float = 0f,                // 0..MAX_DIM, opacity of the black scrim
    val contrast: Float = 1f,           // 0.5..1.5, 1 = unchanged
    val saturation: Float = 1f,         // 0..2, 1 = unchanged
    val selectedFilter: WallpaperFilter = WallpaperFilter.ORIGINAL,
    // Radial focus (see FocusZone). In image space, so it stays on the same part of the picture.
    val focusEnabled: Boolean = false,
    val focusX: Float = 0.5f,           // fraction of image width
    val focusY: Float = 0.5f,           // fraction of image height
    val focusSize: Float = 0.3f,        // radius, as a fraction of the image's short side
    // Everything from here on was added later. Favorites saved before that don't have it, so the defaults must change nothing.
    val duotoneColors: DuotoneColors = DuotoneColors.MIDNIGHT,
    val vignette: Boolean = false,
    val progressiveBlur: Boolean = false,
    @Transient val previewOverlayMode: PreviewOverlayMode = PreviewOverlayMode.OFF, // never exported or saved
) {
    /** Everything back to default, except the fit and the preview overlay. */
    fun reset() = WallpaperEditState(fitMode = fitMode, previewOverlayMode = previewOverlayMode)

    /**
     * Only what ends up in the wallpaper. Compare and save this, so the Lock / Home preview never counts as a change,
     * and neither do the Duotone colors while another filter is on.
     */
    val look: WallpaperEditState
        get() = copy(
            previewOverlayMode = PreviewOverlayMode.OFF,
            duotoneColors = if (selectedFilter == WallpaperFilter.DUOTONE) duotoneColors else DuotoneColors.MIDNIGHT,
        )

    /** Switches the fit and puts the image back at that fit's starting size and place. */
    fun withFit(mode: FitMode) = copy(fitMode = mode, zoom = 1f, offsetX = 0f, offsetY = 0f)

    companion object {
        const val MIN_ZOOM = 0.2f
        const val MAX_ZOOM = 8f
        const val MAX_DIM = 0.8f
    }
}
