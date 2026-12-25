package uz.burkozel.pro.data

import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.io.File
import java.io.IOException

/** Progress, statistics and settings as one text. */
class Backup(val steps: List<StepProgress>, val skills: List<SkillStat>, val games: List<GameRecord>, val online: List<OnlineGame>, val settings: SettingsEntity?) {
    val empty: Boolean get() = steps.isEmpty() && skills.isEmpty() && games.isEmpty() && online.isEmpty()

    fun text(): String = JSONObject().put("app", APP).put("format", 1)
        .put("steps", JSONArray(steps.map { JSONObject().put("id", it.stepId).put("passed", it.passed).put("stars", it.stars).put("attempts", it.attempts).put("best", it.bestPercent) }))
        .put("skills", JSONArray(skills.map { JSONObject().put("skill", it.skill).put("correct", it.correct).put("total", it.total).put("streak", it.streak) }))
        .put("games", JSONArray(games.map {
            JSONObject().put("time", it.time).put("step", it.stepId).put("players", it.players).put("rounds", it.rounds).put("my", it.myPenalty).put("opp", it.oppPenalty)
                .put("decisions", it.decisions).put("mistakes", it.mistakes).put("loss", it.lossTenths).put("right", it.quizCorrect).put("asked", it.quizTotal).put("passed", it.passed)
        }))
        .put("online", JSONArray(online.map {
            JSONObject().put("id", it.id).put("time", it.time).put("friend", it.friend).put("won", it.won).put("my", it.myPenalty).put("his", it.friendPenalty).put("rounds", it.rounds)
        }))
        .put("settings", settings?.let {
            JSONObject().put("players", it.players).put("teams", it.teams).put("bot", it.botLevel).put("buried", it.buriedVisible).put("score", it.showScore)
                .put("tracker", it.showTracker).put("hints", it.hints).put("feedback", it.feedback).put("quiz", it.quizRate)
        } ?: JSONObject.NULL)
        .toString()

    companion object {
        private const val APP = "Burkozel"

        private fun <T> JSONObject.all(name: String, f: (JSONObject) -> T): List<T> = getJSONArray(name).let { a -> List(a.length()) { f(a.getJSONObject(it)) } }

        /** Null when the text is not a backup of this application. */
        fun read(s: String): Backup? = try {
            val j = JSONObject(s)
            if (j.optString("app") != APP) null else Backup(
                j.all("steps") { StepProgress(it.getString("id"), it.getBoolean("passed"), it.getInt("stars"), it.getInt("attempts"), it.getInt("best")) },
                j.all("skills") { SkillStat(it.getString("skill"), it.getInt("correct"), it.getInt("total"), it.getInt("streak")) },
                j.all("games") {
                    GameRecord(
                        time = it.getLong("time"), stepId = it.getString("step"), players = it.getInt("players"), rounds = it.getInt("rounds"), myPenalty = it.getInt("my"),
                        oppPenalty = it.getInt("opp"), decisions = it.getInt("decisions"), mistakes = it.getInt("mistakes"), lossTenths = it.getInt("loss"),
                        quizCorrect = it.getInt("right"), quizTotal = it.getInt("asked"), passed = it.getBoolean("passed"),
                    )
                },
                j.all("online") { OnlineGame(it.getString("id"), it.getLong("time"), it.getString("friend"), it.getBoolean("won"), it.getInt("my"), it.getInt("his"), it.getInt("rounds")) },
                j.optJSONObject("settings")?.let {
                    SettingsEntity(
                        players = it.getInt("players"), teams = it.getBoolean("teams"), botLevel = it.getInt("bot"), buriedVisible = it.getBoolean("buried"), showScore = it.getBoolean("score"),
                        showTracker = it.getBoolean("tracker"), hints = it.getBoolean("hints"), feedback = it.getBoolean("feedback"), quizRate = it.getInt("quiz"),
                    )
                },
            )
        } catch (e: JSONException) {
            null
        }
    }
}

/** The copy in the memory of the phone: written before every update and once a day, read when the database has been lost. */
class BackupFile(dir: File) {
    private val file = File(dir, "backup.json")

    fun save(b: Backup) {
        if (b.empty) return
        try {
            val t = File(file.path + ".new")
            t.writeText(b.text())
            t.renameTo(file)
        } catch (e: IOException) {
            // no room: the old copy stays
        }
    }

    fun load(): Backup? = try {
        if (file.isFile) Backup.read(file.readText()) else null
    } catch (e: IOException) {
        null
    }

    fun age(now: Long): Long = if (file.isFile) now - file.lastModified() else Long.MAX_VALUE
}
