package uz.burkozel.pro.data

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "step_progress")
data class StepProgress(
    @PrimaryKey val stepId: String,
    val passed: Boolean,
    val stars: Int,
    val attempts: Int,
    val bestPercent: Int,
)

@Entity(tableName = "skill_stat")
data class SkillStat(
    @PrimaryKey val skill: String,
    val correct: Int,
    val total: Int,
    val streak: Int,
)

@Entity(tableName = "game_record")
data class GameRecord(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val time: Long,
    val stepId: String,
    val players: Int,
    val rounds: Int,
    val myPenalty: Int,
    val oppPenalty: Int,
    val decisions: Int,
    val mistakes: Int,
    val lossTenths: Int,
    val quizCorrect: Int,
    val quizTotal: Int,
    val passed: Boolean,
)

@Entity(tableName = "settings")
data class SettingsEntity(
    @PrimaryKey val id: Int = 0,
    val players: Int = 2,
    val teams: Boolean = false,
    val botLevel: Int = 2,
    val buriedVisible: Boolean = false,
    val showScore: Boolean = true,
    val showTracker: Boolean = true,
    val hints: Boolean = true,
    val feedback: Boolean = true,
    val quizRate: Int = 20,
)

@Dao
interface BurkozelDao {
    @Query("SELECT * FROM step_progress")
    fun progress(): Flow<List<StepProgress>>

    @Query("SELECT * FROM step_progress WHERE stepId = :id")
    suspend fun step(id: String): StepProgress?

    @Upsert
    suspend fun upsertStep(p: StepProgress)

    @Query("SELECT * FROM skill_stat")
    fun skills(): Flow<List<SkillStat>>

    @Query("SELECT * FROM skill_stat")
    suspend fun skillList(): List<SkillStat>

    @Query("SELECT * FROM skill_stat WHERE skill = :skill")
    suspend fun skill(skill: String): SkillStat?

    @Upsert
    suspend fun upsertSkill(s: SkillStat)

    @Insert
    suspend fun insertGame(g: GameRecord)

    @Query("SELECT * FROM game_record ORDER BY time DESC LIMIT 30")
    fun recentGames(): Flow<List<GameRecord>>

    @Query("SELECT * FROM settings WHERE id = 0")
    fun settings(): Flow<SettingsEntity?>

    @Query("SELECT * FROM settings WHERE id = 0")
    suspend fun settingsNow(): SettingsEntity?

    @Upsert
    suspend fun upsertSettings(s: SettingsEntity)
}

@Database(
    entities = [StepProgress::class, SkillStat::class, GameRecord::class, SettingsEntity::class],
    version = 1,
    exportSchema = false,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun dao(): BurkozelDao
}
