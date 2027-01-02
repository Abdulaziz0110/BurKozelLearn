package uz.burkozel.pro

import android.content.Intent
import android.net.Uri
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import uz.burkozel.online.Relays
import uz.burkozel.online.Stage
import java.io.File

/** What goes out to a friend: a code without any address, and the application as a file. */
@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "w393dp-h851dp-xhdpi")
class ShareTest {
    @get:Rule
    val rule = createAndroidComposeRule<MainActivity>()

    private val p by lazy { Phone(rule) }

    @Before
    fun offline() {
        AppContainer.relays = emptyList()
    }

    @After
    fun back() {
        AppContainer.relays = Relays.PUBLIC
    }

    @Suppress("DEPRECATION")
    private fun sent(): Intent {
        var i: Intent? = null
        p.until(what = "yuborish oynasi") {
            i = shadowOf(rule.activity).nextStartedActivity
            i?.action == Intent.ACTION_CHOOSER
        }
        return i?.getParcelableExtra(Intent.EXTRA_INTENT) ?: throw AssertionError()
    }

    @Suppress("DEPRECATION")
    private fun isTheApp(i: Intent) {
        assertEquals("application/vnd.android.package-archive", i.type)
        val uri = i.getParcelableExtra<Uri>(Intent.EXTRA_STREAM) ?: throw AssertionError()
        assertEquals("Burkozel.apk", uri.lastPathSegment)
        assertTrue(i.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION != 0)
        val got = rule.activity.contentResolver.openInputStream(uri)?.use { it.readBytes() }
        assertArrayEquals(File(rule.activity.applicationInfo.sourceDir).readBytes(), got)
        assertFalse(i.extras.toString().contains("github", ignoreCase = true))
    }

    private fun fromTheCode() {
        p.app.prefs.change { it.copy(name = "Abdulaziz") }
        p.game()
        p.tap("Kod olish")
        p.until(what = "kod") { p.app.hub.state.value?.stage == Stage.WAITING }
        p.pass(600)
        p.save("w-1-waiting")
        p.tap("Yuborish")
        val text = sent().getStringExtra(Intent.EXTRA_TEXT) ?: ""
        assertTrue(text, text.contains(uz.burkozel.pro.online.spaced(p.app.hub.state.value?.code ?: "?")))
        for (bad in listOf("http", "github", "Abdulaziz")) assertFalse(text, text.contains(bad, ignoreCase = true))
        p.tap("Ilovani yuborish")
        isTheApp(sent())
        rule.runOnUiThread { p.app.hub.leave() }
    }

    /** While the file is being read an update may not close the application. */
    private fun fromSettings() {
        p.press("Sozlamalar")
        p.pass(400)
        p.save("w-2-settings")
        assertFalse(p.app.updater.playing())
        p.tap("Ilovani yuborish")
        isTheApp(sent())
        assertTrue(p.app.updater.playing())
        rule.runOnUiThread { p.app.shown() }
        assertFalse(p.app.updater.playing())
        p.back()
    }

    /** One test, because the file provider remembers the folder of the first application it has seen. */
    @Test
    fun codeAndApp() {
        fromSettings()
        fromTheCode()
    }
}
