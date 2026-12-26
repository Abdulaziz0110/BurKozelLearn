package uz.burkozel.pro

import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import uz.burkozel.engine.Cards
import uz.burkozel.engine.Move
import uz.burkozel.online.GuestSession
import uz.burkozel.online.HostSession
import uz.burkozel.online.OnlineClient
import uz.burkozel.online.Relays
import uz.burkozel.online.Room
import uz.burkozel.online.Session
import uz.burkozel.online.Stage
import kotlin.concurrent.thread

/** The whole way of two friends: code, waiting, table, end. One of them uses the screen, the other one is a second real client. */
@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "w393dp-h851dp-xhdpi")
class OnlineTest {
    @get:Rule
    val rule = createAndroidComposeRule<MainActivity>()

    private val p by lazy { Phone(rule) }
    private val relay = LocalRelay()
    private var friend: Friend? = null
    private val names = listOf("pika", "chillak", "g'isht", "chervi")
    private val ranks = listOf("olti", "yetti", "sakkiz", "to'qqiz", "valet", "dama", "qirol", "o'n", "tuz")
    private fun speak(c: Int) = names[Cards.suit(c)] + " " + ranks[Cards.rank(c)]

    /** The other phone. Plays and goes on by itself. */
    private inner class Friend(val session: Session) {
        val client = OnlineClient(session, relay.relays).also { it.start() }

        @Volatile
        var pause = false

        @Volatile
        private var closed = false

        init {
            thread(isDaemon = true) {
                while (!closed) {
                    val s = session.state
                    val v = s.view
                    if (!pause) when {
                        s.stage == Stage.PLAYING && v != null && v.myTurn && !s.sending -> session.play(simpleMove(v))
                        (s.stage == Stage.ROUND_END || s.stage == Stage.GAME_END) && !s.meReady -> session.ready()
                    }
                    Thread.sleep(40)
                }
            }
        }

        fun close() {
            closed = true
            client.close()
        }
    }

    @Before
    fun start() {
        assumeTrue(LocalRelay.available)
        relay.start()
        AppContainer.relays = relay.relays
    }

    @After
    fun stop() {
        friend?.close()
        rule.runOnUiThread { p.app.hub.leave() }
        relay.stop()
        AppContainer.relays = Relays.PUBLIC
    }

    private val state get() = p.app.hub.state.value

    /** Makes one move through the buttons of the table. */
    private fun move() {
        rule.waitForIdle()
        val v = state?.view ?: return
        val m = simpleMove(v)
        when (m.type) {
            Move.BURA -> p.tap("BURA!")
            else -> {
                for (c in Cards.list(m.mask)) p.press(speak(c))
                p.tap(when (m.type) { Move.LEAD -> "Yurish"; Move.UP -> "Bosish"; else -> "Yopiq tashlash" })
            }
        }
    }

    private fun canMove() = state?.view?.myTurn == true && state?.stage == Stage.PLAYING && state?.view?.hand?.let { h -> Cards.list(h).any { p.can(speak(it)) } } == true

    private fun roundOver() = p.can("Keyingi raund") || p.can("Yana o'ynash")

    private fun nextRound() = p.tap(if (p.can("Keyingi raund")) "Keyingi raund" else "Yana o'ynash")

    /** Waits until I may move. A round may also end before that, when the friend has a bura at once. */
    private fun awaitTurn(what: String) {
        while (true) {
            p.until(60_000, what) { canMove() || roundOver() }
            if (canMove()) return
            nextRound()
        }
    }

    private fun shot(k: String, name: String) = p.save("$k-$name")

    @Test
    fun hostsAndPlays() = host("o", 1)

    @Test
    fun hostsInTheDark() = host("od", 2)

    @Test
    @Config(qualifiers = "w320dp-h600dp-xhdpi")
    fun hostsOnSmallScreen() = host("os", 1)

    @Test
    @Config(fontScale = 2f)
    fun hostsWithLargeText() = host("of", 1)

    private fun host(k: String, theme: Int) {
        p.app.prefs.change { it.copy(theme = theme, speed = 2) }
        p.tap("Kod olish")
        p.pass(500)
        assertFalse(p.can("Saqlash"))
        rule.onNode(hasSetTextAction()).performTextInput("Abdulaziz")
        shot(k, "01-name")
        p.tap("Saqlash")
        p.until(what = "kod") { state?.stage == Stage.WAITING }
        p.until(what = "ulanish") { p.app.hub.links.value > 0 }
        p.pass(700)
        shot(k, "02-waiting")
        val code = state?.code ?: ""
        assertTrue(Room.isCode(code))
        // the code stays when the player looks at another page
        p.back()
        assertTrue(p.can("Davom etish"))
        shot(k, "03-home-card")
        p.tap("Davom etish")
        friend = Friend(GuestSession(Room(code), "Bobur") {})
        p.until(what = "o'yin") { state?.stage == Stage.PLAYING }
        p.pass(350)
        shot(k, "04-dealing")
        awaitTurn("birinchi navbat")
        shot(k, "05-turn")
        assertFalse("yordam bo'lmasligi kerak", p.shows("Maslahat") || p.shows("Hisob"))
        // a word to the friend and back
        p.press("Do'stga so'z")
        p.pass(500)
        shot(k, "06-words")
        p.tap("Salom!")
        p.until(what = "so'z yetdi") { friend?.session?.state?.reactId == 1 }
        friend?.session?.react(1)
        p.until(what = "do'st so'zi") { p.seen("Zo'r!") }
        p.pass(300)
        shot(k, "07-bubble")
        var n = 0
        while (state?.stage == Stage.PLAYING && n < 60) {
            p.until(60_000, "navbat yoki yakun") { canMove() || state?.stage != Stage.PLAYING }
            if (state?.stage != Stage.PLAYING) break
            n++
            if (n == 3) {
                val v = state?.view
                if (v != null && !v.trickActive) shot(k, "08-lead")
                // the friend disappears for a moment and returns
                friend?.pause = true
            }
            move()
            if (n == 3) {
                p.pass(500)
                shot(k, "09-friend-thinks")
                friend?.pause = false
            }
            p.pass(350)
            if (n == 5) shot(k, "10-moving")
        }
        friend?.pause = true
        p.until(60_000, "raund oxiri") { roundOver() }
        p.pass(2600)
        shot(k, "11-end")
        val played = state?.round
        nextRound()
        p.pass(200)
        if (state?.friendReady == false && state?.stage == Stage.ROUND_END) {
            assertTrue(p.seen("Bobur kutilmoqda"))
            shot(k, "12-ready")
        }
        friend?.pause = false
        p.until(what = "keyingi raund") { state?.round != played }
        awaitTurn("keyingi raund navbati")
        // relay goes away: the game says so and continues afterwards
        relay.stop()
        p.until(60_000, "uzilish xabari") { p.seen("Internet yo'q") }
        shot(k, "13-offline")
        relay.start()
        p.until(60_000, "qayta ulanish") { p.app.hub.links.value > 0 && !p.seen("Internet yo'q") }
        move()
        p.pass(400)
        p.back()
        p.pass(500)
        shot(k, "14-leave")
        p.tap("Chiqish")
        p.until(what = "bosh sahifa") { p.can("Kod olish") }
        p.until(what = "do'st xabar oldi") { friend?.session?.state?.stage == Stage.LEFT }
    }

    @Test
    fun joinsUntilKozel() {
        val k = "j"
        p.app.prefs.change { it.copy(name = "Abdulaziz", speed = 2) }
        val code = Room.newCode()
        val f = Friend(HostSession(Room(code), "Muhammadali aka") {})
        friend = f
        p.tap("Kod yozish")
        p.pass(400)
        shot(k, "01-code")
        for (d in code) p.tap(d.toString())
        shot(k, "02-code-full")
        p.tap("Kirish")
        p.until(what = "o'yin") { state?.stage == Stage.PLAYING }
        var rounds = 0
        while (rounds < 12) {
            p.until(60_000, "navbat") { canMove() || p.can("Keyingi raund") || p.can("Yana o'ynash") }
            if (canMove()) {
                move()
                p.pass(300)
                continue
            }
            rounds++
            assertEquals(true, state?.result?.fair)
            if (p.can("Yana o'ynash")) break
            p.tap("Keyingi raund")
        }
        p.pass(3000)
        shot(k, "03-kozel")
        val s = state
        assertEquals(Stage.GAME_END, s?.stage)
        p.until(what = "natija saqlandi") { runBlocking { p.app.repo.online.first() }.size == 1 }
        val g = runBlocking { p.app.repo.online.first() }.first()
        assertEquals("Muhammadali aka", g.friend)
        assertEquals(s?.result?.kozel == 1, g.won)
        assertEquals(s?.totals, listOf(g.myPenalty, g.friendPenalty))
        // the friend leaves
        f.client.leave()
        p.until(what = "do'st chiqdi") { p.seen("o'yindan chiqdi") }
        p.pass(500)
        shot(k, "04-left")
        p.tap("Bosh sahifa")
        p.until(what = "bosh sahifa") { p.can("Kod olish") }
    }

    @Test
    fun nobodyAnswersAndBusy() {
        p.app.prefs.change { it.copy(name = "Abdulaziz") }
        val code = Room.newCode()
        p.tap("Kod yozish")
        for (d in code) p.tap(d.toString())
        p.tap("Kirish")
        p.until(what = "qidirish") { state?.stage == Stage.JOINING && p.app.hub.links.value > 0 }
        p.until(60_000, "maslahat") { p.seen("Kod to'g'rimi?") }
        shot("j", "05-late")
        // the host appears with somebody else at his table
        val h = Friend(HostSession(Room(code), "Bobur") {})
        val other = Friend(GuestSession(Room(code), "Sardor") {})
        try {
            p.until(60_000, "band yoki o'yin") { p.seen("Bu stol band") || state?.stage == Stage.PLAYING }
            if (p.seen("Bu stol band")) {
                shot("j", "06-busy")
                p.tap("Boshqa kod")
                p.until(what = "kod sahifasi") { p.can("Kirish") || p.shows("Do'stingiz yuborgan") }
            }
        } finally {
            other.close()
            h.close()
        }
    }
}
