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
import uz.burkozel.engine.Game
import uz.burkozel.engine.Move
import uz.burkozel.online.GuestSession
import uz.burkozel.online.HostSession
import uz.burkozel.online.Lan
import uz.burkozel.online.OnlineClient
import uz.burkozel.online.Relays
import uz.burkozel.online.Room
import uz.burkozel.online.Session
import uz.burkozel.online.Stage
import uz.burkozel.pro.online.Near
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
    private inner class Friend(val session: Session, near: Boolean = false) {
        val client = OnlineClient(session, if (near) emptyList() else relay.relays, if (near) Lan::ways else null, { uz.burkozel.games.Brain.choose(it, 0, 1) }).also { it.start() }

        @Volatile
        var pause = false

        @Volatile
        private var closed = false

        init {
            thread(isDaemon = true) {
                while (!closed) {
                    val s = session.state
                    val v = s.view
                    val b = s.board
                    if (!pause) when {
                        s.stage == Stage.PLAYING && b != null && b.myTurn && !s.sending -> session.play(b.moves[0])
                        s.stage == Stage.PLAYING && v != null && v.myTurn && !s.sending -> session.play(simpleMove(v))
                        (s.stage == Stage.ROUND_END || s.stage == Stage.GAME_END) && !s.meReady -> session.ready()
                    }
                    Thread.sleep(40)
                }
            }
        }

        init {
            friends.add(this)
        }

        fun close() {
            closed = true
            client.close()
        }
    }

    private val friends = ArrayList<Friend>()

    @Before
    fun start() {
        assumeTrue(LocalRelay.available)
        relay.start()
        AppContainer.relays = relay.relays
    }

    @After
    fun stop() {
        friends.forEach { it.close() }
        Near.pretend = null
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
                p.tap(when (m.type) { Move.LEAD -> "Yurish"; Move.UP -> "Urish"; else -> "Berk tashlash" })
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

    /** Dark keys of the phone, for a light page. */
    private fun lightKeys() = rule.activity.window.let { androidx.core.view.WindowCompat.getInsetsController(it, it.decorView).isAppearanceLightNavigationBars }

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
        p.game()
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
        p.press("So'z aytish")
        p.pass(500)
        shot(k, "06-words")
        if (theme == 1) assertTrue("tizim klavishlari oq varaqda ko'rinmaydi", lightKeys())
        p.tap("Salom!")
        p.until(what = "so'z yetdi") { friend?.session?.state?.friend?.reactId == 1 }
        friend?.session?.react(1)
        p.until(what = "do'st so'zi") { p.seen("Zo'r!") }
        p.pass(300)
        shot(k, "07-bubble")
        assertFalse("tizim klavishlari stolda ko'rinmaydi", lightKeys())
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
        if (state?.friend?.ready == false && state?.stage == Stage.ROUND_END) {
            assertTrue(p.seen("Bobur kutilmoqda"))
            shot(k, "12-ready")
        }
        friend?.pause = false
        p.until(what = "keyingi raund") { state?.round != played }
        awaitTurn("keyingi raund navbati")
        // relay goes away: the game says so and continues afterwards
        relay.stop()
        p.until(60_000, "uzilish xabari") { p.seen("Aloqa uzildi") }
        shot(k, "13-offline")
        relay.start()
        p.until(60_000, "qayta ulanish") { p.app.hub.links.value > 0 && !p.seen("Aloqa uzildi") }
        move()
        p.pass(400)
        p.back()
        p.pass(500)
        shot(k, "14-leave")
        p.tap("Chiqish")
        p.until(what = "bosh sahifa") { p.can("Kod yozish") }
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
        assertEquals(s?.result?.kozel != 0, g.won)
        assertEquals(s?.totals, listOf(g.myPenalty, g.friendPenalty))
        // the friend leaves
        f.client.leave()
        p.until(what = "do'st chiqdi") { p.seen("o'yindan chiqdi") }
        p.pass(500)
        shot(k, "04-left")
        p.tap("Bosh sahifa")
        p.until(what = "bosh sahifa") { p.can("Kod yozish") }
    }

    /** Plays through the screen until the end of this round. */
    private fun playRound(k: String) {
        var n = 0
        while (true) {
            p.until(90_000, "navbat yoki yakun") { canMove() || roundOver() }
            if (roundOver()) break
            n++
            if (n == 1) shot(k, "05-turn")
            move()
            p.pass(350)
            if (n == 3) shot(k, "06-moving")
            assertTrue(n < 60)
        }
        p.pass(2600)
        shot(k, "07-end")
    }

    /** Two friends come one after another; the game begins by itself when the last chair is taken. */
    @Test
    fun threeFriends() = three("t", 1)

    @Test
    @Config(qualifiers = "w320dp-h600dp-xhdpi")
    fun threeFriendsOnSmallScreen() = three("ts", 2)

    private fun three(k: String, theme: Int) {
        p.app.prefs.change { it.copy(name = "Abdulaziz", speed = 2, theme = theme) }
        p.game()
        p.tap("3 kishi")
        p.until(what = "tanlov") { runBlocking { p.app.repo.settingsNow() }.players == 3 }
        p.pass(300)
        p.tap("Kod olish")
        p.until(what = "kod") { state?.stage == Stage.WAITING && p.app.hub.links.value > 0 }
        p.pass(600)
        shot(k, "01-empty")
        assertTrue(p.seen("2 joy bo'sh"))
        val code = state?.code ?: ""
        val a = Friend(GuestSession(Room(code), "Bobur") {})
        p.until(what = "birinchi do'st") { p.seen("Bobur") }
        p.until(what = "botlar bilan boshlash") { p.can("Botlar bilan boshlash") }
        p.pass(600)
        shot(k, "02-one-came")
        val b = Friend(GuestSession(Room(code), "Muhammadali aka") {})
        p.until(what = "o'yin") { state?.stage == Stage.PLAYING }
        p.pass(1500)
        shot(k, "04-dealing")
        playRound(k)
        assertEquals(3, state?.totals?.size)
        // one of them leaves: a bot plays for him, the game goes on
        b.client.leave()
        p.until(what = "bot o'tirdi") { state?.players?.any { it.bot } == true }
        nextRound()
        p.until(60_000, "keyingi raund") { state?.stage == Stage.PLAYING }
        a.session.react(5)
        p.until(what = "so'z") { p.seen("Ha-ha!") }
        awaitTurn("bot bilan navbat")
        p.pass(300)
        shot(k, "08-with-bot")
        p.back()
        p.pass(500)
        assertTrue(p.seen("Bobur bilan o'yin"))
        p.tap("Chiqish")
        p.until(what = "do'st xabar oldi") { a.session.state.stage == Stage.LEFT }
    }

    /** Two against two with one friend: he becomes the partner by a touch, bots take the other chairs. */
    @Test
    fun pairsWithBots() {
        val k = "p"
        p.app.prefs.change { it.copy(name = "Abdulaziz", speed = 2) }
        p.game()
        p.tap("2 ga 2")
        p.until(what = "tanlov") { runBlocking { p.app.repo.settingsNow() }.teams }
        p.pass(300)
        p.tap("Kod olish")
        p.until(what = "kod") { state?.stage == Stage.WAITING && p.app.hub.links.value > 0 }
        val a = Friend(GuestSession(Room(state?.code ?: ""), "Bobur") {})
        p.until(what = "do'st") { p.can("Bobur") }
        p.pass(500)
        shot(k, "01-opponent")
        p.tap("Bobur")
        p.until(what = "sherik") { state?.players?.get(2)?.name == "Bobur" }
        p.pass(600)
        shot(k, "02-partner")
        p.tap("Botlar bilan boshlash")
        p.until(60_000, "o'yin") { state?.stage == Stage.PLAYING }
        playRound(k)
        assertEquals(2, state?.totals?.size)
        assertEquals(2, state?.result?.points?.size)
        assertEquals(true, a.session.state.result?.fair)
    }

    /** The screen belongs to a guest at a table for four. */
    @Test
    fun guestAtBigTable() {
        val k = "q"
        p.app.prefs.change { it.copy(name = "Abdulaziz", speed = 2) }
        val code = Room.newCode()
        val h = Friend(HostSession(Room(code), "Bobur", 4, true) {})
        p.tap("Kod yozish")
        for (d in code) p.tap(d.toString())
        p.tap("Kirish")
        p.until(what = "kutish xonasi") { state?.stage == Stage.LOBBY }
        p.pass(700)
        assertTrue(p.seen("O'yinni Bobur boshlaydi"))
        shot(k, "01-lobby")
        val c = Friend(GuestSession(Room(code), "Sardor") {})
        p.until(what = "uchinchi") { p.seen("Sardor") }
        rule.runOnUiThread { (h.session as HostSession).begin() }
        p.until(60_000, "o'yin") { state?.stage == Stage.PLAYING }
        playRound(k)
        assertEquals(true, state?.result?.fair)
        p.back()
        p.pass(400)
        shot(k, "08-leave")
        assertTrue(p.seen("O'rningizda bot o'ynaydi"))
        p.tap("Chiqish")
        p.until(what = "o'rniga bot") { h.session.state.players.count { it.bot } == 2 }
        assertEquals(1, c.session.state.players.count { it.name == "Sardor" })
    }

    /** No server answers; the friend is in the same Wi-Fi. */
    @Test
    fun withoutInternet() {
        val k = "w"
        relay.stop()
        Near.pretend = true
        p.app.prefs.change { it.copy(name = "Abdulaziz", speed = 2) }
        p.game()
        p.tap("Kod olish")
        p.until(what = "kod") { state?.stage == Stage.WAITING }
        p.pass(6000)
        p.until(what = "Wi-Fi haqida so'z") { p.seen("Shu Wi-Fi") }
        shot(k, "01-wifi")
        Near.pretend = false
        p.pass(3000)
        p.until(what = "maslahat") { p.seen("Wi-Fi tarqating") }
        shot(k, "02-nothing")
        Near.pretend = null
        Friend(GuestSession(Room(state?.code ?: ""), "Bobur") {}, near = true)
        p.until(60_000, "internetsiz o'yin") { state?.stage == Stage.PLAYING }
        assertEquals(1, p.app.hub.links.value)
        awaitTurn("navbat")
        move()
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

    /** One of the other games with a friend: the code, the cards, a whole round and the check of the deck. */
    @Test
    fun anotherGameWithAFriend() {
        p.app.prefs.change { it.copy(name = "Abdulaziz", speed = 2) }
        p.game("To'qqizlik")
        p.tap("Kod olish")
        p.until(what = "kod") { state?.stage == Stage.WAITING && p.app.hub.links.value > 0 }
        p.pass(500)
        shot("x", "01-waiting")
        val f = Friend(GuestSession(Room(state?.code ?: ""), "Bobur") {})
        friend = f
        p.until(60_000, "o'yin") { state?.stage == Stage.PLAYING }
        assertEquals(uz.burkozel.games.Kind.NINE, f.session.state.rules.kind)
        var n = 0
        while (true) {
            p.until(60_000, "navbat") { p.can("Keyingi raund") || state?.board?.myTurn == true && state?.sending == false && (p.can("O'tkazib yuborish") || p.cards().isNotEmpty()) }
            if (p.can("Keyingi raund")) break
            val b = state?.board ?: continue
            if (!b.myTurn) continue
            p.pass(250)
            val m = b.moves[0]
            if (m.mask == 0L) { if (p.can("O'tkazib yuborish")) p.tap("O'tkazib yuborish") } else {
                p.press(speak(Cards.lowest(m.mask)))
                if (p.can("Yurish")) p.tap("Yurish")
            }
            if (n++ == 3) shot("x", "02-table")
            p.pass(200)
            assertTrue(n < 120)
        }
        p.pass(900)
        shot("x", "03-end")
        p.until(what = "tekshiruv") { f.session.state.result?.fair == true }
        assertFalse("yordam bo'lmasligi kerak", p.shows("Maslahat"))
    }
}
