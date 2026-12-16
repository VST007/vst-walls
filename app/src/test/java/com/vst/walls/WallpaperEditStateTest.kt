package com.vst.walls

import com.vst.walls.wallpaper.DuotoneColors
import com.vst.walls.wallpaper.FitMode
import com.vst.walls.wallpaper.PreviewOverlayMode
import com.vst.walls.wallpaper.WallpaperEditState
import com.vst.walls.wallpaper.WallpaperFilter
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class WallpaperEditStateTest {
    private val edited = WallpaperEditState(
        fitMode = FitMode.BLURRED, zoom = 2f, rotation = 33f, offsetX = 0.1f, offsetY = -0.2f,
        blur = 0.4f, dim = 0.3f, contrast = 1.2f, saturation = 0.5f,
        selectedFilter = WallpaperFilter.DUOTONE, focusEnabled = true, focusX = 0.2f, focusY = 0.7f, focusSize = 0.6f,
        duotoneColors = DuotoneColors.EMBER, vignette = true, progressiveBlur = true,
        previewOverlayMode = PreviewOverlayMode.LOCK,
    )

    @Test
    fun resetKeepsOnlyTheFitAndThePreviewOverlay() {
        assertEquals(
            WallpaperEditState(fitMode = FitMode.BLURRED, previewOverlayMode = PreviewOverlayMode.LOCK),
            edited.reset(),
        )
    }

    @Test
    fun choosingAFitResetsOnlyZoomAndOffset() {
        assertEquals(
            edited.copy(fitMode = FitMode.GRADIENT, zoom = 1f, offsetX = 0f, offsetY = 0f),
            edited.withFit(FitMode.GRADIENT),
        )
    }

    @Test
    fun thePreviewOverlayIsNotPartOfTheLook() {
        assertEquals(edited.look, edited.copy(previewOverlayMode = PreviewOverlayMode.HOME).look)
        assertEquals(edited.copy(previewOverlayMode = PreviewOverlayMode.OFF), edited.look)
    }

    @Test
    fun theDuotoneColorsCountOnlyWhileDuotoneIsOn() {
        assertEquals(DuotoneColors.EMBER, edited.look.duotoneColors)
        assertEquals(WallpaperEditState(), WallpaperEditState(duotoneColors = DuotoneColors.EMBER).look)
    }

    @Test
    fun savingKeepsEverythingExceptThePreviewOverlay() {
        val json = Json.encodeToString(edited)
        assertFalse(json.contains("previewOverlayMode"))
        assertEquals(
            edited.copy(previewOverlayMode = PreviewOverlayMode.OFF),
            Json.decodeFromString<WallpaperEditState>(json),
        )
    }
}
