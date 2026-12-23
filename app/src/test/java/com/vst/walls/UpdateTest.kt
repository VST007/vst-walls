package com.vst.walls

import android.content.Context
import android.content.pm.PackageInstaller
import com.vst.walls.update.Download
import com.vst.walls.update.ReleaseNotes
import com.vst.walls.update.UpdateCheck
import com.vst.walls.update.UpdateState
import com.vst.walls.update.Updater
import com.vst.walls.wallpaper.GallerySaver
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File
import java.io.IOException
import java.security.MessageDigest

/** Finding, downloading and installing a new version, and saving to the gallery. Tests run in the app/ folder. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class UpdateTest {
    private val context: Context = RuntimeEnvironment.getApplication()
    private val file = ByteArray(300_000) { (it * 7).toByte() }
    private val sha = MessageDigest.getInstance("SHA-256").digest(file).joinToString("") { "%02x".format(it) }
    private val link = "https://github.com/VST007/vst-walls/releases/download/v1.2.0/vst-walls-1.2.0.apk"
    private var downloads = 0

    @Before fun clean() { File(context.cacheDir, "update").deleteRecursively() }

    private fun updater(code: Int = 10200, apk: String = link, sha256: String = sha, online: Boolean = true) =
        Updater(context, installed = 10100) { url ->
            if (!online) throw IOException("offline")
            if (url == BuildConfig.UPDATE_URL) {
                val text = """{"versionCode":$code,"versionName":"1.2.0","apk":"$apk","sha256":"$sha256","notes":"","later":1}"""
                Download(-1, text.byteInputStream())
            } else {
                downloads++
                Download(file.size.toLong(), file.inputStream())
            }
        }

    private fun found(u: Updater): UpdateState = runBlocking { u.check() }.let { u.state.value }

    @Test fun `only a newer version from the app's own releases is offered`() {
        assertTrue(found(updater()) is UpdateState.Available)
        assertEquals(UpdateState.None, found(updater(code = 10100)))
        assertEquals(UpdateState.None, found(updater(code = 10000)))
        assertEquals(UpdateState.None, found(updater(apk = "https://example.org/vst-walls.apk")))
        assertEquals(UpdateState.None, found(updater(online = false)))
    }

    @Test fun `the button tells how the check went`() = runBlocking {
        assertEquals(UpdateCheck.FOUND, updater().check(again = true))
        assertEquals(UpdateCheck.NEWEST, updater(code = 10100).check(again = true))
        assertEquals(UpdateCheck.FAILED, updater(online = false).check(again = true))

        // A known version gives way to a newer one, stays without internet, and goes when it was taken back.
        var code = 10200
        val u = Updater(context, installed = 10100) {
            if (code == 0) throw IOException("offline")
            Download(-1, """{"versionCode":$code,"versionName":"","apk":"$link","sha256":"$sha"}""".byteInputStream())
        }
        u.check()
        code = 10300
        assertEquals(UpdateCheck.FOUND, u.check())
        assertEquals("the quiet check asks only once", 10200, (u.state.value as UpdateState.Found).release.versionCode)
        u.check(again = true)
        assertEquals(10300, (u.state.value as UpdateState.Found).release.versionCode)
        code = 0
        assertEquals(UpdateCheck.FOUND, u.check(again = true))
        code = 10100
        assertEquals(UpdateCheck.NEWEST, u.check(again = true))
        assertEquals(UpdateState.None, u.state.value)
    }

    @Test fun `a checked download goes to Android's installer`() = runBlocking {
        val u = updater().apply { check(); update() }
        assertTrue("${u.state.value}", u.state.value is UpdateState.Installing)
        val session = context.packageManager.packageInstaller.mySessions.single()
        assertEquals(context.packageName, session.appPackageName)
        assertArrayEquals(file, File(context.cacheDir, "update/10200.apk").readBytes())

        // The user said no: the offer stays, and the next try needs no second download.
        u.onResult(PackageInstaller.STATUS_FAILURE_ABORTED)
        assertTrue(u.state.value is UpdateState.Available)
        u.update()
        assertTrue(u.state.value is UpdateState.Installing)
        assertEquals(1, downloads)
        u.onResult(PackageInstaller.STATUS_FAILURE_BLOCKED)
        assertTrue((u.state.value as UpdateState.Failed).message.contains("Auto Blocker"))
    }

    @Test fun `a damaged download is never installed`() = runBlocking {
        val u = updater(sha256 = "0".repeat(64)).apply { check(); update() }
        assertTrue((u.state.value as UpdateState.Failed).message.contains("damaged"))
        assertTrue(context.packageManager.packageInstaller.mySessions.isEmpty())
        assertTrue(File(context.cacheDir, "update").listFiles().orEmpty().isEmpty())
    }

    @Test fun `this version has release notes, and they become What's new`() {
        val notes = ReleaseNotes.highlights(File("../release-notes/${BuildConfig.VERSION_NAME}.md").readText())
        assertTrue("$notes", notes.size in 1..6)
        assertEquals(notes, com.vst.walls.update.WhatsNew(context).highlights())
        val two = ReleaseNotes.highlights("Intro\n\n- **One:** first\n  and more\n- **Two:** second\n\n**Install:** no\n- plain")
        assertEquals(listOf("One" to "first and more", "Two" to "second"), two.map { it.title to it.text })
    }

    @Test fun `the version code follows the version name`() {
        val (major, minor, patch) = BuildConfig.VERSION_NAME.split(".").map { it.toInt() }
        assertEquals(major * 10000 + minor * 100 + patch, BuildConfig.VERSION_CODE)
    }

    @Test fun `gallery file names are safe`() {
        assertEquals("Café Night 2.jpg", GallerySaver.fileName("Café & Night: #2"))
        assertEquals("VST Walls.jpg", GallerySaver.fileName("///"))
        assertFalse(GallerySaver.fileName("a".repeat(300)).length > 64)
    }
}
