package uz.burkozel.pro

import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isEnabled
import androidx.compose.ui.test.junit4.AndroidComposeTestRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.click
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.rules.ActivityScenarioRule
import org.robolectric.Shadows.shadowOf
import uz.burkozel.engine.Cards
import uz.burkozel.engine.Move
import uz.burkozel.engine.TableView
import uz.burkozel.online.Endpoint
import uz.burkozel.online.Relay
import java.io.File
import java.net.ServerSocket
import java.time.Duration
import java.util.concurrent.TimeUnit

typealias Rule = AndroidComposeTestRule<ActivityScenarioRule<MainActivity>, MainActivity>

/** Small helpers that act like a finger. */
class Phone(val rule: Rule) {
    val app: AppContainer get() = (rule.activity.application as BurkozelApp).container

    private fun one(m: SemanticsMatcher): SemanticsNodeInteraction = rule.onAllNodes(m).onFirst()
    private fun count(m: SemanticsMatcher) = rule.onAllNodes(m).fetchSemanticsNodes().size

    /** Presses the button or row with this text, scrolling to it when needed. */
    fun tap(s: String) {
        val m = hasText(s) and hasClickAction()
        until { count(m) > 0 }
        if (count(m and SemanticsMatcher("inside a list") { n -> generateSequence(n.parent) { it.parent }.any { hasScrollAction().matches(it) } }) > 0) one(m).performScrollTo()
        one(m).performClick()
        rule.waitForIdle()
    }

    /** Presses the first button whose text is accepted. */
    fun first(f: (String) -> Boolean) {
        one(hasClickAction() and SemanticsMatcher("text") { n -> n.config.getOrNull(androidx.compose.ui.semantics.SemanticsProperties.Text)?.any { f(it.text) } == true }).performClick()
        rule.waitForIdle()
    }

    /** Names of the cards in my hand that can be touched now. */
    fun cards(): List<String> = rule.onAllNodes(hasClickAction() and isEnabled() and SemanticsMatcher.keyIsDefined(androidx.compose.ui.semantics.SemanticsProperties.Selected) and SemanticsMatcher.keyIsDefined(androidx.compose.ui.semantics.SemanticsProperties.ContentDescription))
        .fetchSemanticsNodes().map { it.config[androidx.compose.ui.semantics.SemanticsProperties.ContentDescription].first() }

    /** Presses an icon. */
    fun press(name: String) {
        val n = one(hasContentDescription(name) and hasClickAction())
        // cards of a big hand lie on each other: a finger finds the corner that can be seen
        if (n.fetchSemanticsNode().config.contains(androidx.compose.ui.semantics.SemanticsProperties.Selected)) n.performTouchInput { click(androidx.compose.ui.geometry.Offset(width * 0.12f, height * 0.14f)) } else n.performClick()
        rule.waitForIdle()
    }

    fun can(s: String) = count((hasText(s) or hasContentDescription(s)) and hasClickAction() and isEnabled()) > 0
    fun seen(s: String) = count(hasText(s, substring = true)) > 0
    fun shows(s: String) = seen(s) || count(hasContentDescription(s, substring = true)) > 0

    /** Opens the page of a game from the first page. */
    fun game(name: String = "Burkozel") {
        tap(name)
        pass(400)
    }

    /** One move of Burkozel, whatever the rules want: to lead, to beat or to throw face down. */
    fun burkozelMove() {
        if (can("BURA!")) {
            tap("BURA!")
            return
        }
        val h = cards()
        val button = if (rule.onAllNodes(hasText("Yurish")).fetchSemanticsNodes().isNotEmpty()) "Yurish" else if (rule.onAllNodes(hasText("Urish")).fetchSemanticsNodes().isNotEmpty()) "Urish" else "Berk tashlash"
        var now = 0
        for (sub in (1 until (1 shl h.size)).sortedBy { Integer.bitCount(it) }) {
            for (i in h.indices) if ((sub xor now) shr i and 1 == 1) press(h[i])
            now = sub
            if (can(button)) {
                tap(button)
                return
            }
        }
        save("yurish-topilmadi")
        throw AssertionError("yurish topilmadi: $button $h")
    }

    fun back() {
        rule.runOnUiThread { rule.activity.onBackPressedDispatcher.onBackPressed() }
        rule.waitForIdle()
    }

    /** Waits for [f]; delayed work of the application gets its time too. */
    fun until(ms: Long = 30_000, what: String = "", f: () -> Boolean) = try {
        rule.waitUntil(ms) {
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(30))
            f()
        }
    } catch (e: androidx.compose.ui.test.ComposeTimeoutException) {
        save("timeout")
        throw AssertionError("kutilgan narsa bo'lmadi: $what", e)
    }

    /** Lets the movement go on for some time. */
    fun pass(ms: Long) {
        rule.mainClock.advanceTimeBy(ms)
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(ms))
        rule.waitForIdle()
    }

    /** Picture of the whole window. */
    fun shot(): Bitmap {
        val v = rule.activity.window.decorView
        val b = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888)
        rule.runOnUiThread { v.draw(Canvas(b)) }
        return b
    }

    fun save(name: String) {
        val dir = File("build/screens")
        dir.mkdirs()
        File(dir, "$name.png").outputStream().use { shot().compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}

/** A simple but legal way to play. */
fun simpleMove(v: TableView): Move {
    if (v.canBura()) return Move(Move.BURA, 0)
    val h = Cards.list(v.hand)
    if (!v.trickActive) return Move(Move.LEAD, Cards.bit(h.minByOrNull { Cards.points(it) } ?: h[0]))
    for (sub in 1 until (1 shl h.size)) {
        var m = 0L
        for (i in h.indices) if (sub and (1 shl i) != 0) m = m or Cards.bit(h[i])
        if (v.canAnswer(m, true)) return Move(Move.UP, m)
    }
    return Move(Move.DOWN, h.sortedBy { Cards.points(it) }.take(v.k).fold(0L) { a, c -> a or Cards.bit(c) })
}

/** A relay server on this computer. */
class LocalRelay {
    private val port = ServerSocket(0).use { it.localPort }
    private val conf = File.createTempFile("mosquitto", ".conf").apply {
        writeText("allow_anonymous true\nlistener $port 127.0.0.1\n")
        deleteOnExit()
    }
    private var p: Process? = null
    val relays = listOf(Relay("local", listOf(Endpoint("127.0.0.1", port, tls = false))))

    fun start() {
        p = ProcessBuilder("mosquitto", "-c", conf.path).redirectErrorStream(true).redirectOutput(File("/dev/null")).start()
    }

    fun stop() {
        p?.destroyForcibly()?.waitFor(5, TimeUnit.SECONDS)
    }

    companion object {
        val available: Boolean get() = (System.getenv("PATH") ?: "").split(':').plus("/usr/sbin").any { File(it, "mosquitto").canExecute() }
    }
}
