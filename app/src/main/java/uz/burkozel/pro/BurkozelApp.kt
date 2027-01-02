package uz.burkozel.pro

import android.app.Application
import android.content.Context
import androidx.room.Room
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import uz.burkozel.online.Relay
import uz.burkozel.online.Relays
import uz.burkozel.pro.data.AppDatabase
import uz.burkozel.pro.data.BackupFile
import uz.burkozel.pro.data.Prefs
import uz.burkozel.pro.data.Problems
import uz.burkozel.pro.data.Repository
import uz.burkozel.pro.data.SavedGames
import uz.burkozel.pro.data.SavedPlays
import uz.burkozel.pro.data.Updater
import uz.burkozel.pro.online.Bell
import uz.burkozel.pro.online.OnlineHub
import uz.burkozel.pro.online.OnlineService
import uz.burkozel.pro.ui.look.CardArt
import java.io.IOException

/** Manual dependency container (no DI framework). */
class AppContainer(private val context: Context, val problems: Problems) {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val db: AppDatabase = Room.databaseBuilder(context, AppDatabase::class.java, "burkozel.db").addMigrations(AppDatabase.GAMES_WITH_FRIENDS).build()
    val repo: Repository = Repository(db.dao())
    val prefs = Prefs(context)
    val games = SavedGames(context.filesDir, scope)
    val plays = SavedPlays(context.filesDir, scope)
    val sounds by lazy { Sounds(context, prefs) }
    val art by lazy { CardArt(context) }
    val bell = Bell(context)
    val hub = OnlineHub(context, scope, repo, { prefs.now.name }, { relays })
    private val backup = BackupFile(context.filesDir)
    val updater = Updater(context, scope, beforeInstall = { withContext(Dispatchers.IO) { backup.save(repo.backup()) } })

    /** A game with bots is on the screen. */
    var inGame = false

    /** Another application is reading the file of this one: an update has to wait until the user is back. */
    var sharing = false

    private val newsFlow = MutableStateFlow<List<String>>(emptyList())

    /** What is new in this version; not empty only right after an update. */
    val news: StateFlow<List<String>> = newsFlow

    init {
        bell.prepare()
        hub.tell = bell::tell
        hub.keepAlive = { OnlineService.start(context) }
        hub.asleep = { OnlineService.stop(context) }
        updater.playing = { inGame || sharing || hub.active }
        if (prefs.version != BuildConfig.VERSION_CODE) {
            val p = context.packageManager.getPackageInfo(context.packageName, 0)
            if (p.lastUpdateTime != p.firstInstallTime) newsFlow.value = readNews()
            prefs.version = BuildConfig.VERSION_CODE
        }
        scope.launch { withContext(Dispatchers.IO) { backup.load() }?.let { repo.restore(it) } }
    }

    fun readNews(): List<String> = try {
        context.assets.open("whats-new.txt").bufferedReader().use { r -> r.readLines().map { it.trim() }.filter { it.isNotEmpty() } }
    } catch (e: IOException) {
        emptyList()
    }

    fun newsSeen() {
        newsFlow.value = emptyList()
    }

    fun report(): String = problems.report(hub.describe())

    private var resumed = false

    /** The application has come to the screen. */
    fun shown() {
        sharing = false
        hub.show(true)
        if (!resumed) {
            resumed = true
            scope.launch { hub.resume() }
        }
        bell.clear()
        updater.hidden = false
        updater.opened()
    }

    fun hidden() {
        hub.show(false)
        updater.hidden = true
        updater.closed()
        val now = System.currentTimeMillis()
        scope.launch(Dispatchers.IO) { if (backup.age(now) > DAY) backup.save(repo.backup()) }
    }

    companion object {
        private const val DAY = 24 * 60 * 60 * 1000L

        /** Tests put a server of their own here. */
        var relays: List<Relay> = Relays.PUBLIC
    }
}

class BurkozelApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        val problems = Problems(this)
        problems.watchCrashes()
        container = AppContainer(this, problems)
    }
}
