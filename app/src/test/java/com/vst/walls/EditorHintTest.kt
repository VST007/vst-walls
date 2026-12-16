package com.vst.walls

import com.vst.walls.ui.HeartResult
import com.vst.walls.ui.editorHint
import com.vst.walls.ui.heartResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class EditorHintTest {
    private val usual = "Pinch to zoom, twist to rotate, drag to move"

    @Test
    fun `usual text when there is nothing to save`() {
        assertEquals(usual, editorHint(isFavorite = false, isSaved = false, justDone = null))
        assertEquals(usual, editorHint(isFavorite = true, isSaved = true, justDone = null))
    }

    @Test
    fun `a favorite with unsaved changes points to the heart`() {
        assertEquals("Tap the heart to save this look", editorHint(isFavorite = true, isSaved = false, justDone = null))
    }

    @Test
    fun `the focus switch changes what fingers do`() {
        assertEquals(
            "Drag to move the focus, pinch to resize it",
            editorHint(isFavorite = false, isSaved = false, justDone = null, movesFocus = true),
        )
    }

    @Test
    fun `what the heart just did comes first`() {
        assertEquals("Look saved to Favorites", editorHint(isFavorite = true, isSaved = true, justDone = HeartResult.SAVED))
        assertEquals("Look saved to Favorites", editorHint(isFavorite = true, isSaved = false, justDone = HeartResult.SAVED))
        assertEquals("Removed from Favorites", editorHint(isFavorite = false, isSaved = false, justDone = HeartResult.REMOVED))
    }

    @Test
    fun `only a tap on the heart is confirmed`() {
        assertNull(heartResult(heartTapped = false, isFavorite = true))
        assertNull(heartResult(heartTapped = false, isFavorite = false))
        assertEquals(HeartResult.SAVED, heartResult(heartTapped = true, isFavorite = true))
        assertEquals(HeartResult.REMOVED, heartResult(heartTapped = true, isFavorite = false))
    }
}
