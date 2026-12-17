package com.vst.walls.update

import android.content.Context
import com.vst.walls.BuildConfig

/** Remembers which versions the user has been told about: the one that is installed, and the one that is offered. */
class WhatsNew(private val context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("versions", Context.MODE_PRIVATE)

    /** 0 = never stored: a new user, or one who comes from 1.0.0. */
    var seen: Int
        get() = prefs.getInt("seen", 0)
        set(value) = prefs.edit().putInt("seen", value).apply()

    /** The newest version that had its pop-up. It shows once for each version; after that there is a quiet line in Explore. */
    var offered: Int
        get() = prefs.getInt("offered", 0)
        set(value) = prefs.edit().putInt("offered", value).apply()

    /** What this version brought. The text is release-notes/<version>.md, the same as on GitHub. */
    fun highlights(): List<Highlight> = runCatching {
        val version = BuildConfig.VERSION_NAME.substringBefore('-')
        context.assets.open("$version.md").bufferedReader().use { ReleaseNotes.highlights(it.readText()) }
    }.getOrDefault(emptyList())
}
