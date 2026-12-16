package com.vst.walls.ui

/** What a tap on the editor's heart did. */
enum class HeartResult { SAVED, REMOVED }

/** Call when the saved look has changed. Null if the heart wasn't tapped, such as when favorites finish loading. */
fun heartResult(heartTapped: Boolean, isFavorite: Boolean): HeartResult? = when {
    !heartTapped -> null
    isFavorite -> HeartResult.SAVED
    else -> HeartResult.REMOVED
}

/** The one line of help under the editor's preview. [justDone] is set only for a moment after the heart worked. */
fun editorHint(isFavorite: Boolean, isSaved: Boolean, justDone: HeartResult?, movesFocus: Boolean = false): String = when {
    justDone == HeartResult.SAVED -> "Look saved to Favorites"
    justDone == HeartResult.REMOVED -> "Removed from Favorites"
    isFavorite && !isSaved -> "Tap the heart to save this look"
    movesFocus -> "Drag to move the focus, pinch to resize it"
    else -> "Pinch to zoom, twist to rotate, drag to move"
}
