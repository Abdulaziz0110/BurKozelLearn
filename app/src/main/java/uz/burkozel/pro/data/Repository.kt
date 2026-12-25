package uz.burkozel.pro.data

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import uz.burkozel.engine.QType
import uz.burkozel.engine.SessionStats

class Repository(private val dao: BurkozelDao) {
    val progress: Flow<List<StepProgress>> = dao.progress()
    val skills: Flow<List<SkillStat>> = dao.skills()
    val recentGames: Flow<List<GameRecord>> = dao.recentGames()
    val online: Flow<List<OnlineGame>> = dao.online()
    val settings: Flow<SettingsEntity> = dao.settings().map { it ?: SettingsEntity() }

    suspend fun settingsNow(): SettingsEntity = dao.settingsNow() ?: SettingsEntity()

    suspend fun saveSettings(s: SettingsEntity) = dao.upsertSettings(s.copy(id = 0))

    suspend fun recordOnline(g: OnlineGame) = dao.upsertOnline(g)

    suspend fun backup(): Backup = Backup(dao.allSteps(), dao.skillList(), dao.allGames(), dao.allOnline(), dao.settingsNow())

    /** Puts a backup into an empty database; does nothing when there is already something in it. */
    suspend fun restore(b: Backup) {
        if (!backup().empty) return
        b.steps.forEach { dao.upsertStep(it) }
        b.skills.forEach { dao.upsertSkill(it) }
        b.games.forEach { dao.insertGame(it.copy(id = 0)) }
        b.online.forEach { dao.upsertOnline(it) }
        b.settings?.let { dao.upsertSettings(it) }
    }

    suspend fun skillList(): List<SkillStat> = dao.skillList()

    suspend fun recordAnswer(type: QType, correct: Boolean) {
        val old = dao.skill(type.name) ?: SkillStat(type.name, 0, 0, 0)
        dao.upsertSkill(
            SkillStat(
                skill = type.name,
                correct = old.correct + if (correct) 1 else 0,
                total = old.total + 1,
                streak = if (correct) old.streak + 1 else 0,
            )
        )
    }

    /** Stores a step attempt; a passed step stays passed and keeps its best stars. */
    suspend fun recordStep(stepId: String, passed: Boolean, stars: Int, percent: Int) {
        val old = dao.step(stepId)
        dao.upsertStep(
            StepProgress(
                stepId = stepId,
                passed = passed || (old?.passed ?: false),
                stars = maxOf(stars, old?.stars ?: 0),
                attempts = (old?.attempts ?: 0) + 1,
                bestPercent = maxOf(percent, old?.bestPercent ?: 0),
            )
        )
    }

    suspend fun recordGame(stepId: String, players: Int, stats: SessionStats, passed: Boolean, time: Long) {
        dao.insertGame(
            GameRecord(
                time = time,
                stepId = stepId,
                players = players,
                rounds = stats.rounds,
                myPenalty = stats.myPenalty,
                oppPenalty = stats.oppPenalty,
                decisions = stats.decisions,
                mistakes = stats.mistakes,
                lossTenths = (stats.lossSum * 10).toInt(),
                quizCorrect = stats.quizCorrect,
                quizTotal = stats.quizTotal,
                passed = passed,
            )
        )
    }
}
