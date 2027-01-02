package uz.burkozel.pro.online

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import uz.burkozel.engine.Move
import uz.burkozel.games.Kind
import uz.burkozel.games.Rules
import uz.burkozel.online.GuestSession
import uz.burkozel.online.HostSession
import uz.burkozel.online.OnlineClient
import uz.burkozel.online.OnlineState
import uz.burkozel.online.Relay
import uz.burkozel.online.Relays
import uz.burkozel.online.Room
import uz.burkozel.online.Session
import uz.burkozel.online.Stage
import uz.burkozel.pro.data.OnlineGame
import uz.burkozel.pro.data.Repository
import java.io.File
import java.io.IOException

/** News for a player who is not looking at the table. */
sealed interface News {
    data class Came(val friend: String) : News
    data object Started : News
    data object MyTurn : News
    data object RoundOver : News
    data class Gone(val friend: String) : News
}

/**
 * The one online game of the application. It lives as long as the process, is stored after every change
 * and goes on after the application has been closed.
 */
class OnlineHub(
    private val context: Context,
    private val scope: CoroutineScope,
    private val repo: Repository,
    private val name: () -> String,
    private val relays: () -> List<Relay> = { Relays.PUBLIC },
) {
    private val file = File(context.filesDir, "online.bin")
    private val flow = MutableStateFlow<OnlineState?>(null)
    private val linkFlow = MutableStateFlow(0)

    /** Null when there is no game. */
    val state: StateFlow<OnlineState?> = flow

    /** Number of servers that are connected now. */
    val links: StateFlow<Int> = linkFlow

    val near = Near(context)

    /** Changes with every new game, so that the table knows that the cards are different ones. */
    var key: Int = 0
        private set

    /** Shows a notification; set by the application. */
    var tell: (News) -> Unit = {}

    /** Starts the service that keeps the connection while another application is on the screen. */
    var keepAlive: () -> Unit = {}

    private val openingFlow = MutableStateFlow(false)

    /** A new game is being prepared. */
    val opening: StateFlow<Boolean> = openingFlow

    private var maker: Job? = null

    @Volatile
    private var session: Session? = null
    private var client: OnlineClient? = null
    private var started = 0L
    private var visible = false
    private var sleeper: Job? = null
    private var before: OnlineState? = null

    val active: Boolean get() = flow.value != null

    init {
        scope.launch(Dispatchers.IO) { flow.collect { store(it) } }
        try {
            context.getSystemService(ConnectivityManager::class.java)?.registerDefaultNetworkCallback(object : ConnectivityManager.NetworkCallback() {
                private var current: Network? = null

                override fun onAvailable(network: Network) {
                    if (current != null && current != network) client?.reconnect() else client?.nudge()
                    current = network
                }
            })
        } catch (e: RuntimeException) {
            // some phones limit the number of callbacks: the links try again by themselves
        }
    }

    fun host(size: Int = 2, teams: Boolean = false, code: String = Room.newCode()) = host(Rules(Kind.BURKOZEL, size, teams), code)
    fun host(rules: Rules, code: String = Room.newCode()) = begin { HostSession(Room(code), name(), rules, ::changed) }

    fun join(code: String) = begin { GuestSession(Room(code), name(), ::changed) }

    /** The key of a room is computed for a moment, so it is done away from the screen. */
    private fun begin(make: () -> Session) {
        drop()
        started = System.currentTimeMillis()
        openingFlow.value = true
        maker = scope.launch {
            val s = withContext(Dispatchers.Default) { make() }
            openingFlow.value = false
            open(s)
        }
    }

    private fun open(s: Session) {
        key++
        before = null
        session = s
        s.setAway(!visible)
        flow.value = s.state
        connect(s)
        keepAlive()
    }

    private fun connect(s: Session) {
        near.listen(true)
        client = OnlineClient(s, relays(), near::ways) { linkFlow.value = it }.also { it.start() }
    }

    /** Goes on with the stored game after the application has been closed. */
    suspend fun resume(now: Long = System.currentTimeMillis()) {
        if (session != null) return
        val s = withContext(Dispatchers.IO) {
            try {
                if (!file.isFile) return@withContext null
                val b = file.readBytes()
                started = b.take(8).fold(0L) { a, x -> (a shl 8) or (x.toLong() and 255) }
                if (now - file.lastModified() > KEEP) null else Session.restore(b.copyOfRange(8, b.size), name(), ::changed)
            } catch (e: IOException) {
                null
            } catch (e: IllegalArgumentException) {
                null
            }
        }
        if (s != null && session == null) open(s)
    }

    private fun store(st: OnlineState?) = synchronized<Unit>(file) {
        // no game yet, or the last one has just been ended: the file is not touched here
        val s = session ?: return@synchronized
        val data = s.save()
        try {
            if (data == null) {
                if (st?.stage == Stage.LEFT) file.delete()
                return@synchronized
            }
            val t = File(file.path + ".new")
            t.writeBytes(ByteArray(8) { (started shr (56 - 8 * it)).toByte() } + data)
            t.renameTo(file)
        } catch (e: IOException) {
            // no room: only continuing after a restart is lost
        }
    }

    /** Called by the session from any thread, one change at a time. */
    private fun changed(s: OnlineState) {
        if (session?.room?.code != s.code) return
        val old = before
        before = s
        flow.value = s
        if (s.stage == Stage.GAME_END && old?.stage != Stage.GAME_END) record(s)
        if (!visible) tell(s, old)
    }

    /** What a player in another application has to know. */
    private fun tell(s: OnlineState, old: OnlineState?) {
        val came = s.friends.firstOrNull { f -> old != null && old.friends.none { it.name == f.name } }
        when {
            s.stage == Stage.LEFT -> if (old?.stage != Stage.LEFT) tell(News.Gone(s.gone))
            s.host && came != null && (old?.stage == Stage.WAITING || s.stage == Stage.WAITING) -> tell(News.Came(came.name))
            !s.host && old?.stage == Stage.LOBBY && s.stage != Stage.LOBBY -> tell(News.Started)
            s.stage == Stage.PLAYING && s.look?.myTurn == true && old?.look?.myTurn != true -> tell(News.MyTurn)
            (s.stage == Stage.ROUND_END || s.stage == Stage.GAME_END) && old?.stage == Stage.PLAYING -> tell(News.RoundOver)
            else -> Unit
        }
    }

    private fun record(s: OnlineState) {
        val r = s.result ?: return
        // the number makes a repeated record of the same game harmless
        val who = s.friends.joinToString(", ") { it.name }
        val g = OnlineGame("$started-${s.code}-${s.game}", System.currentTimeMillis(), who, r.kozel != 0, s.totals[0], s.totals.drop(1).let { if (s.rules.good) it.max() else it.min() }, s.round)
        scope.launch { repo.recordOnline(g) }
    }

    // the session never touches the network itself, so the answer is on the screen at once
    fun play(m: Move) = session?.play(m) ?: Unit
    fun ready() = session?.ready() ?: Unit
    fun react(i: Int) = session?.react(i) ?: Unit

    /** The host does not wait any longer: bots take the empty seats. */
    fun start() = (session as? HostSession)?.begin() ?: Unit

    /** The host takes another friend as his partner. */
    fun partner(seat: Int) = (session as? HostSession)?.swap(seat, 2) ?: Unit

    /** Ends the game for both. */
    fun leave() = drop()

    /** Stops as if the process had been killed: nothing is said and the stored game stays. */
    internal fun cut() {
        client?.close()
        client = null
        session = null
        flow.value = null
    }

    private fun drop() {
        near.listen(false)
        val c = client
        client = null
        session = null
        before = null
        flow.value = null
        linkFlow.value = 0
        sleeper?.cancel()
        maker?.cancel()
        openingFlow.value = false
        c?.leave()
        scope.launch(Dispatchers.IO) { synchronized(file) { if (session == null) file.delete() } }
    }

    /** The application has appeared on the screen or has left it. */
    fun show(on: Boolean) {
        visible = on
        sleeper?.cancel()
        val s = session ?: return
        s.setAway(!on)
        if (on) {
            if (client == null) connect(s) else client?.nudge()
            keepAlive()
        } else sleeper = scope.launch {
            // nobody has come back for a long time: save the battery, the game itself stays
            delay(SLEEP)
            client?.close()
            client = null
            linkFlow.value = 0
            near.listen(false)
            asleep()
        }
    }

    /** Called when the connection has been closed because the application is not used. */
    var asleep: () -> Unit = {}

    /** For the problem report. */
    fun describe(): String {
        val s = flow.value ?: return ""
        val who = s.players.drop(1).joinToString { "${it.kind}${if (it.online) "" else "-uzilgan"}" }
        return "Onlayn: ${s.stage} ${if (s.host) "mezbon" else "mehmon"}, stol: $who, Wi-Fi: ${near.here()}\n" + (client?.describe() ?: "uzilgan")
    }

    companion object {
        /** The connection is kept this long after the application has left the screen. */
        const val SLEEP = 15 * 60 * 1000L

        /** A game that nobody has touched for a day is forgotten. */
        const val KEEP = 24 * 60 * 60 * 1000L
    }
}
