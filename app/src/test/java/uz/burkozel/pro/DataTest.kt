package uz.burkozel.pro

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.os.Looper
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import uz.burkozel.online.HostSession
import uz.burkozel.online.OnlineClient
import uz.burkozel.online.Stage
import uz.burkozel.pro.data.AppDatabase
import uz.burkozel.pro.data.Backup
import uz.burkozel.pro.data.BackupFile
import uz.burkozel.pro.data.GameRecord
import uz.burkozel.pro.data.OnlineGame
import uz.burkozel.pro.data.Repository
import uz.burkozel.pro.data.SettingsEntity
import uz.burkozel.pro.data.SkillStat
import uz.burkozel.pro.data.StepProgress
import uz.burkozel.pro.online.News
import uz.burkozel.pro.online.OnlineHub
import uz.burkozel.pro.ui.look.DayLook
import uz.burkozel.pro.ui.look.Look
import uz.burkozel.pro.ui.look.NightLook
import uz.burkozel.pro.ui.look.Velvet
import java.io.File
import java.nio.file.Files

/** Nothing the user has may be lost: old database, backup, a game after the application has been closed. */
@RunWith(AndroidJUnit4::class)
class DataTest {
    private val context: Context = ApplicationProvider.getApplicationContext()

    private fun open(name: String) = Room.databaseBuilder(context, AppDatabase::class.java, name).addMigrations(AppDatabase.GAMES_WITH_FRIENDS).build()

    /** The database exactly as version 1 of the application has made it. */
    @Test
    fun oldDatabaseKeepsEverything() {
        val file = context.getDatabasePath("old.db")
        file.parentFile?.mkdirs()
        SQLiteDatabase.openOrCreateDatabase(file, null).use { d ->
            d.execSQL("CREATE TABLE IF NOT EXISTS `step_progress` (`stepId` TEXT NOT NULL, `passed` INTEGER NOT NULL, `stars` INTEGER NOT NULL, `attempts` INTEGER NOT NULL, `bestPercent` INTEGER NOT NULL, PRIMARY KEY(`stepId`))")
            d.execSQL("CREATE TABLE IF NOT EXISTS `skill_stat` (`skill` TEXT NOT NULL, `correct` INTEGER NOT NULL, `total` INTEGER NOT NULL, `streak` INTEGER NOT NULL, PRIMARY KEY(`skill`))")
            d.execSQL("CREATE TABLE IF NOT EXISTS `game_record` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `time` INTEGER NOT NULL, `stepId` TEXT NOT NULL, `players` INTEGER NOT NULL, `rounds` INTEGER NOT NULL, `myPenalty` INTEGER NOT NULL, `oppPenalty` INTEGER NOT NULL, `decisions` INTEGER NOT NULL, `mistakes` INTEGER NOT NULL, `lossTenths` INTEGER NOT NULL, `quizCorrect` INTEGER NOT NULL, `quizTotal` INTEGER NOT NULL, `passed` INTEGER NOT NULL)")
            d.execSQL("CREATE TABLE IF NOT EXISTS `settings` (`id` INTEGER NOT NULL, `players` INTEGER NOT NULL, `teams` INTEGER NOT NULL, `botLevel` INTEGER NOT NULL, `buriedVisible` INTEGER NOT NULL, `showScore` INTEGER NOT NULL, `showTracker` INTEGER NOT NULL, `hints` INTEGER NOT NULL, `feedback` INTEGER NOT NULL, `quizRate` INTEGER NOT NULL, PRIMARY KEY(`id`))")
            d.execSQL("CREATE TABLE IF NOT EXISTS room_master_table (id INTEGER PRIMARY KEY,identity_hash TEXT)")
            d.execSQL("INSERT OR REPLACE INTO room_master_table (id,identity_hash) VALUES(42, 'version one')")
            d.execSQL("INSERT INTO step_progress VALUES ('1.1', 1, 3, 1, 100), ('1.2', 1, 2, 4, 95)")
            d.execSQL("INSERT INTO skill_stat VALUES ('BEATS', 9, 10, 4)")
            d.execSQL("INSERT INTO game_record VALUES (1, 1766600000000, 'free', 3, 5, 12, 6, 40, 6, 210, 3, 4, 1)")
            d.execSQL("INSERT INTO settings VALUES (0, 4, 1, 1, 1, 0, 0, 1, 0, 40)")
            d.version = 1
        }
        val db = open("old.db")
        val repo = Repository(db.dao())
        runBlocking {
            val b = repo.backup()
            assertEquals(listOf(StepProgress("1.1", true, 3, 1, 100), StepProgress("1.2", true, 2, 4, 95)), b.steps)
            assertEquals(listOf(SkillStat("BEATS", 9, 10, 4)), b.skills)
            assertEquals(12, b.games.single().myPenalty)
            assertEquals(SettingsEntity(0, 4, true, 1, true, false, false, true, false, 40), repo.settingsNow())
            repo.recordOnline(OnlineGame("a", 5, "Bobur", true, 4, 12, 3))
            assertEquals("Bobur", repo.online.first().single().friend)
        }
        db.close()
    }

    @Test
    fun backupReturnsEverything() {
        val dir = Files.createTempDirectory("backup").toFile()
        val full = Backup(
            listOf(StepProgress("2.1", true, 3, 1, 100)), listOf(SkillStat("BEATS", 3, 5, 1)),
            listOf(GameRecord(0, 77, "free", 2, 3, 6, 12, 20, 2, 55, 1, 2, true)), listOf(OnlineGame("x", 9, "Bobur \"aka\"", false, 12, 2, 4)), SettingsEntity(players = 3, quizRate = 0),
        )
        BackupFile(dir).save(full)
        val db = open("empty.db")
        val repo = Repository(db.dao())
        runBlocking {
            repo.restore(BackupFile(dir).load() ?: throw AssertionError())
            assertEquals(full.text(), repo.backup().let { Backup(it.steps, it.skills, it.games, it.online, it.settings) }.text())
            // a database with something in it is never touched
            repo.recordStep("3.1", true, 1, 50)
            repo.restore(full)
            assertEquals(2, repo.backup().steps.size)
        }
        db.close()
        assertNull(Backup.read("salom"))
        assertNull(Backup.read("{\"app\":\"X\"}"))
        BackupFile(dir).save(Backup(emptyList(), emptyList(), emptyList(), emptyList(), null))
        assertNotNull("bo'sh zaxira eskisini o'chirmaydi", BackupFile(dir).load()?.steps?.firstOrNull())
    }

    /** The application is closed in the middle of a game and opened again; meanwhile the friend plays. */
    @Test
    fun onlineGameGoesOnAfterRestart() {
        assumeTrue(LocalRelay.available)
        val relay = LocalRelay().also { it.start() }
        val db = open("hub.db")
        val repo = Repository(db.dao())
        val saved = File(context.filesDir, "online.bin")
        fun wait(what: String, f: () -> Boolean) {
            val end = System.currentTimeMillis() + 40_000
            while (!f()) {
                assertTrue(what, System.currentTimeMillis() < end)
                shadowOf(Looper.getMainLooper()).idle()
                Thread.sleep(10)
            }
        }
        fun hub() = OnlineHub(context, CoroutineScope(SupervisorJob() + Dispatchers.Main), repo, { "Men" }, { relay.relays })
        try {
            val a = hub()
            a.show(true)
            val room = uz.burkozel.online.Room(uz.burkozel.online.Room.newCode())
            val friend = HostSession(room, "Bobur") {}
            val client = OnlineClient(friend, relay.relays).also { it.start() }
            a.join(room.code)
            wait("o'yin boshlandi") { a.state.value?.stage == Stage.PLAYING }
            wait("saqlandi") { saved.isFile && saved.length() > 20 }
            a.show(false)
            wait("do'st biladi") { friend.state.friend?.away == true }
            a.cut()

            // a new process: only the file is left
            val b = hub()
            val news = ArrayList<News>()
            b.tell = { news.add(it) }
            b.show(true)
            CoroutineScope(Dispatchers.Main).launch { b.resume() }
            wait("davom etdi") { b.state.value?.stage == Stage.PLAYING }
            assertEquals("Bobur", b.state.value?.friend?.name)
            b.show(false)
            // the friend moves until it is my turn: a notification comes
            wait("navbat xabari") {
                val v = friend.state.view
                if (v != null && v.myTurn) friend.play(simpleMove(v))
                if (b.state.value?.view?.myTurn == true && news.isEmpty()) b.play(simpleMove(b.state.value?.view ?: throw AssertionError()))
                news.any { it is News.MyTurn }
            }
            b.show(true)
            b.leave()
            wait("do'st xabar oldi") { friend.state.stage == Stage.LEFT }
            wait("fayl o'chdi") { !saved.exists() }
            client.close()
        } finally {
            relay.stop()
            db.close()
        }
    }

    private fun contrast(a: Color, b: Color): Float {
        val x = a.luminance() + 0.05f
        val y = b.luminance() + 0.05f
        return maxOf(x, y) / minOf(x, y)
    }

    /** Every pair of colours used for words is readable in both themes. */
    @Test
    fun wordsAreReadable() {
        fun check(n: String, l: Look) {
            val pairs = listOf(
                "ink/page" to (l.ink to l.page), "ink/card" to (l.ink to l.card), "ink/soft" to (l.ink to l.soft), "soft ink/page" to (l.inkSoft to l.page), "soft ink/card" to (l.inkSoft to l.card),
                "soft ink/soft" to (l.inkSoft to l.soft), "anor" to (l.onAnor to l.anor), "anor text/page" to (l.anorText to l.page), "anor text/card" to (l.anorText to l.card), "pen/page" to (l.pen to l.page),
                "pen/card" to (l.pen to l.card), "saffron" to (l.onSaffron to l.saffron), "ink/saffron soft" to (l.ink to l.saffronSoft), "good" to (l.good to l.goodSoft), "good/card" to (l.good to l.card),
                "ink/good" to (l.ink to l.goodSoft), "bad" to (l.bad to l.badSoft), "bad/card" to (l.bad to l.card), "bad/page" to (l.bad to l.page), "ink/bad" to (l.ink to l.badSoft),
                "velvet" to (Velvet.text to Velvet.base), "velvet soft" to (Velvet.textSoft to Velvet.base), "velvet deep" to (Velvet.textSoft to Velvet.deep), "saffron/velvet" to (l.saffron to Velvet.base),
            )
            for ((name, p) in pairs) assertTrue("$n $name ${contrast(p.first, p.second)}", contrast(p.first, p.second) >= 4.5f)
        }
        check("kun", DayLook)
        check("tun", NightLook)
    }
}
