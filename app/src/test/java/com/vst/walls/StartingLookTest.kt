package com.vst.walls

import com.vst.walls.data.CatalogItem
import com.vst.walls.wallpaper.FitMode
import com.vst.walls.wallpaper.startingLook
import org.junit.Assert.assertEquals
import org.junit.Test

class StartingLookTest {
    private fun fit(width: Int, height: Int, suggested: String = "crop") = startingLook(
        CatalogItem(
            id = "a", title = "", source = "", sourceUrl = "", license = "", credit = "", image = "", thumb = "",
            width = width, height = height, fit = suggested,
        ),
        1080, 2400,
    ).fitMode

    @Test fun `large or unknown sizes fill the screen`() {
        assertEquals(FitMode.CROP, fit(6000, 5000))
        assertEquals(FitMode.CROP, fit(0, 0))
    }

    @Test fun `pictures that would turn soft start whole, with faded edges`() {
        assertEquals(FitMode.GRADIENT, fit(900, 600))
        assertEquals(FitMode.GRADIENT, fit(1686, 1264, suggested = "blur"))
    }
}
