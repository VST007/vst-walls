package com.vst.walls.data

import android.content.Context
import com.vst.walls.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/** @param nature the nature photos: a separate list, only for their own chip and for search in Explore. Never for Today, the widget or auto-rotation. */
data class CatalogData(val catalog: Catalog, val daily: Daily?, val origin: String, val nature: Catalog = Catalog())

private const val FRESH_MS = 12 * 60 * 60 * 1000L

/**
 * True if a copy saved at [savedAt] (0 = none) is recent enough to skip the download. A time in the future isn't, and
 * neither is a copy from before the app's last update: the new version may show things that the old list doesn't have.
 */
fun isFresh(savedAt: Long, now: Long, updatedAt: Long = 0): Boolean =
    savedAt > 0 && savedAt >= updatedAt && now - savedAt in 0 until FRESH_MS

/**
 * Loads the catalog in this order:
 * 1. downloads catalog.json, daily.json and nature.json from BuildConfig.CATALOG_URL (if set) and caches them;
 *    skipped while the cached copy is fresh, because the catalog changes only once a night. An update of the app ends that,
 * 2. the cached copy from an earlier download,
 * 3. the copy bundled into the APK at build time (assets/catalog/).
 *
 * Test builds have no CATALOG_URL: they show the bundled copy, and not what an earlier test build once downloaded.
 */
class CatalogRepository internal constructor(
    private val context: Context,
    private val remote: String = BuildConfig.CATALOG_URL.trim(),
    private val download: (String) -> String = ::downloadText,
) {
    companion object {
        @Volatile private var instance: CatalogRepository? = null

        /** The same id as in catalog/build.py. */
        private const val UPDATE_CARD = "app-update"

        /** One shared repository, so Today and Explore load the catalog once between them. */
        fun get(context: Context): CatalogRepository = instance ?: synchronized(this) {
            instance ?: CatalogRepository(context.applicationContext).also { instance = it }
        }
    }

    private val lock = Mutex()
    private var loaded: CatalogData? = null

    private val json = Json { ignoreUnknownKeys = true }
    private val cacheDir get() = File(context.filesDir, "catalog").apply { mkdirs() }

    /** The catalog, kept in memory after the first successful load. */
    suspend fun load(): CatalogData = lock.withLock {
        loaded ?: withoutNotice(read()).also { if (it.catalog.items.isNotEmpty()) loaded = it }
    }

    /** The published list starts with a card that tells 1.0.0 about new versions. From 1.1.0 on, the app has its own notice. */
    private fun withoutNotice(data: CatalogData) =
        data.copy(catalog = data.catalog.copy(items = data.catalog.items.filter { it.id != UPDATE_CARD }))

    private suspend fun read(): CatalogData = withContext(Dispatchers.IO) {
        val updatedAt = context.packageManager.getPackageInfo(context.packageName, 0).lastUpdateTime
        if (remote.isNotEmpty() && !isFresh(File(cacheDir, "catalog.json").lastModified(), System.currentTimeMillis(), updatedAt)) {
            runCatching {
                val base = if (remote.endsWith("/")) remote else "$remote/"
                val catalogText = download(base + "catalog.json")
                // Check before caching: a broken or empty catalog must not replace a good one.
                check(json.decodeFromString(Catalog.serializer(), catalogText).items.isNotEmpty())
                runCatching { save("daily.json", download(base + "daily.json")) }
                runCatching {
                    val natureText = download(base + "nature.json")
                    json.decodeFromString(Catalog.serializer(), natureText)
                    save("nature.json", natureText)
                }
                save("catalog.json", catalogText)
            }
        }
        val cached = File(cacheDir, "catalog.json")
        val fromAnOlderBuild = remote.isEmpty() && cached.lastModified() < updatedAt
        if (cached.exists() && !fromAnOlderBuild) {
            val dailyFile = File(cacheDir, "daily.json")
            return@withContext CatalogData(
                catalog = json.decodeFromString(Catalog.serializer(), cached.readText()),
                daily = if (dailyFile.exists()) runCatching {
                    json.decodeFromString(Daily.serializer(), dailyFile.readText())
                }.getOrNull() else null,
                origin = "downloaded",
                nature = nature(downloaded = true),
            )
        }
        val bundled = runCatching { readAsset("catalog/catalog.json") }.getOrNull()
            ?: return@withContext CatalogData(Catalog(), null, "none")
        CatalogData(
            catalog = json.decodeFromString(Catalog.serializer(), bundled),
            daily = runCatching { json.decodeFromString(Daily.serializer(), readAsset("catalog/daily.json")) }.getOrNull(),
            origin = "bundled",
            nature = nature(downloaded = false),
        )
    }

    /** The nature photos. Without a downloaded list, the one inside the app; without that too, Explore just has no such chip. */
    private fun nature(downloaded: Boolean): Catalog {
        fun decode(text: String) = json.decodeFromString(Catalog.serializer(), text)
        val cached = File(cacheDir, "nature.json")
        return (if (downloaded && cached.exists()) runCatching { decode(cached.readText()) }.getOrNull() else null)
            ?: runCatching { decode(readAsset("catalog/nature.json")) }.getOrDefault(Catalog())
    }

    /** Writes a whole new file first, so a phone that shuts down halfway never leaves half a catalog. */
    private fun save(name: String, text: String) {
        val temp = File(cacheDir, "$name.tmp")
        temp.writeText(text)
        check(temp.renameTo(File(cacheDir, name)))
    }

    private fun readAsset(path: String): String =
        context.assets.open(path).bufferedReader().use { it.readText() }
}

private fun downloadText(url: String): String {
    val conn = URL(url).openConnection() as HttpURLConnection
    conn.connectTimeout = 5_000
    conn.readTimeout = 10_000
    conn.setRequestProperty("User-Agent", "VST Walls Android")
    try {
        check(conn.responseCode == 200) { "HTTP ${conn.responseCode} for $url" }
        return conn.inputStream.bufferedReader().use { it.readText() }
    } finally {
        conn.disconnect()
    }
}
