package uz.burkozel.pro

import uz.burkozel.engine.Criteria
import uz.burkozel.engine.QType
import uz.burkozel.games.Kind
import uz.burkozel.games.Rules
import uz.burkozel.pro.data.SettingsEntity
import uz.burkozel.pro.ui.play.PlaySpec

enum class StepKind { LESSON, DRILL, GAME, GYM, PLAY }

/** What the player may see during a game. */
data class Aids(
    val showScore: Boolean,
    val showTracker: Boolean,
    val hints: Boolean,
    val feedback: Boolean,
    val buriedVisible: Boolean = false,
)

/**
 * A drill: [count] questions, [need] correct to pass.
 * memory = history is flashed trick by trick and then hidden (no tracker); otherwise the board and the tracker are shown.
 */
data class DrillSpec(
    val types: List<QType>,
    val count: Int,
    val need: Int,
    val players: Int = 2,
    val minTricks: Int = 2,
    val maxTricks: Int = 6,
    val flashMs: Long = 2200,
    val memory: Boolean = false,
    val endgame: Boolean = false,
)

/** rounds = 0 means play until somebody collects 12 penalty points (kozel). */
data class GameSpec(
    val players: Int,
    val teams: Boolean,
    val botLevel: Int,
    val rounds: Int,
    val aids: Aids,
    val quizTypes: List<QType>,
    val quizRate: Int,
    val minQuestions: Int,
    val criteria: Criteria,
)

class Step(
    val id: String,
    val kind: StepKind,
    val title: Int,
    val lesson: Boolean = false,
    val drill: DrillSpec? = null,
    val game: GameSpec? = null,
    /** Exercise and game of the other games. */
    val gym: GymSpec? = null,
    val play: PlaySpec? = null,
)

/** An exercise made of positions of a game: [count] questions, [need] right answers. */
data class GymSpec(val rules: Rules, val type: GymType, val count: Int = 8, val need: Int = 6)

enum class GymType {
    /** Mark every card that can be played. */
    LEGAL,
    /** The best of a few moves. */
    BEST,
    /** The same near the end of a round. */
    LATE,
    /** Penalty for a hand of 108. */
    PENALTY,
    /** What does this card of Pirra take? */
    CAPTURE,
    /** Can that be true? */
    POSSIBLE,
}

class Level(val number: Int, val title: Int, val subtitle: Int, val steps: List<Step>)

object Curriculum {
    private val FULL = Aids(showScore = true, showTracker = true, hints = true, feedback = true)
    private val COUNT_SELF = Aids(showScore = false, showTracker = true, hints = true, feedback = true)
    private val BLIND = Aids(showScore = false, showTracker = false, hints = true, feedback = true)
    private val EXAM = Aids(showScore = false, showTracker = false, hints = false, feedback = false)

    private val MEMORY_TYPES = listOf(
        QType.MY_POINTS, QType.OPP_POINTS, QType.UNSEEN_HIGH, QType.TRUMPS_UNSEEN, QType.HIDDEN_POINTS,
        QType.MAX_BURIED, QType.NEED_POINTS,
    )
    private val PROB_TYPES = listOf(QType.OPP_TRUMP_PROB, QType.LEAD_BEAT_PROB, QType.TRUMP_STAY)

    /** Six chapters; each one explains, trains and ends with a game. The names of the steps stay as they were: progress is stored under them. */
    val levels: List<Level> = listOf(
        Level(
            1, R.string.ch_rules, R.string.ch_rules_sub, listOf(
                Step("1.1", StepKind.LESSON, R.string.ls_1, lesson = true),
                Step("1.2", StepKind.DRILL, R.string.step_points_drill, drill = DrillSpec(listOf(QType.POINTS_OF_SET), 10, 9)),
                Step("1.3", StepKind.DRILL, R.string.step_beats_drill, drill = DrillSpec(listOf(QType.BEATS), 10, 9)),
                Step("2.1", StepKind.LESSON, R.string.ls_2, lesson = true),
                Step("2.2", StepKind.GAME, R.string.step_game_helped, game = GameSpec(2, false, 0, 1, FULL, emptyList(), 0, 0, Criteria())),
            )
        ),
        Level(
            2, R.string.ch_count, R.string.ch_count_sub, listOf(
                Step("3.1", StepKind.LESSON, R.string.ls_3, lesson = true),
                Step("3.2", StepKind.DRILL, R.string.step_memory_drill, drill = DrillSpec(listOf(QType.MY_POINTS, QType.OPP_POINTS), 8, 7, minTricks = 3, maxTricks = 6, flashMs = 2600)),
                Step("4.1", StepKind.LESSON, R.string.ls_4, lesson = true),
                Step("4.2", StepKind.DRILL, R.string.step_memory_drill, drill = DrillSpec(listOf(QType.UNSEEN_HIGH), 8, 7, minTricks = 4, maxTricks = 8, flashMs = 2200)),
                Step("3.3", StepKind.GAME, R.string.step_game_counting, game = GameSpec(2, false, 1, 2, COUNT_SELF, listOf(QType.MY_POINTS, QType.OPP_POINTS, QType.NEED_POINTS), 35, 5, Criteria(minQuizPercent = 75))),
                Step("4.3", StepKind.GAME, R.string.step_game_blind, game = GameSpec(2, false, 1, 2, BLIND, listOf(QType.UNSEEN_HIGH, QType.MY_POINTS, QType.OPP_POINTS), 35, 5, Criteria(minQuizPercent = 75))),
            )
        ),
        Level(
            3, R.string.ch_trump, R.string.ch_trump_sub, listOf(
                Step("5.1", StepKind.LESSON, R.string.ls_5, lesson = true),
                Step("5.2", StepKind.DRILL, R.string.step_memory_drill, drill = DrillSpec(listOf(QType.TRUMPS_UNSEEN, QType.TRUMP_STAY), 8, 7, minTricks = 3, maxTricks = 8, flashMs = 2200, memory = true)),
                Step("5.3", StepKind.DRILL, R.string.step_hidden_drill, drill = DrillSpec(listOf(QType.HIDDEN_RECEIVER), 6, 6, players = 3, minTricks = 5, maxTricks = 9)),
                Step("5.4", StepKind.GAME, R.string.step_game_blind, game = GameSpec(2, false, 1, 2, BLIND, listOf(QType.TRUMPS_UNSEEN, QType.TRUMP_STAY, QType.HIDDEN_RECEIVER), 35, 5, Criteria(minQuizPercent = 75))),
            )
        ),
        Level(
            4, R.string.ch_prob, R.string.ch_prob_sub, listOf(
                Step("6.1", StepKind.LESSON, R.string.ls_6, lesson = true),
                Step("6.2", StepKind.DRILL, R.string.step_prob_drill, drill = DrillSpec(PROB_TYPES, 10, 8, minTricks = 2, maxTricks = 7)),
                Step("6.3", StepKind.DRILL, R.string.step_prob_memory, drill = DrillSpec(PROB_TYPES, 8, 6, minTricks = 3, maxTricks = 7, flashMs = 2200, memory = true)),
                Step("8.1", StepKind.LESSON, R.string.ls_8, lesson = true),
                Step("8.2", StepKind.DRILL, R.string.step_memory_drill, drill = DrillSpec(listOf(QType.HIDDEN_POINTS, QType.MAX_BURIED, QType.MY_POINTS), 8, 7, minTricks = 5, maxTricks = 9, flashMs = 2000)),
                Step("8.3", StepKind.GAME, R.string.step_game_blind, game = GameSpec(2, false, 2, 2, BLIND, listOf(QType.HIDDEN_POINTS, QType.MAX_BURIED, QType.OPP_POINTS), 35, 5, Criteria(minQuizPercent = 75, maxAvgLoss = 2.5))),
            )
        ),
        Level(
            5, R.string.ch_decide, R.string.ch_decide_sub, listOf(
                Step("7.1", StepKind.LESSON, R.string.ls_7, lesson = true),
                Step("7.2", StepKind.DRILL, R.string.step_decision_drill, drill = DrillSpec(listOf(QType.BEST_MOVE), 8, 6, minTricks = 1, maxTricks = 8)),
                Step("7.3", StepKind.GAME, R.string.step_game_strong, game = GameSpec(2, false, 2, 2, BLIND, listOf(QType.NEED_POINTS, QType.OPP_TRUMP_PROB, QType.HIDDEN_POINTS), 30, 4, Criteria(minQuizPercent = 70, maxAvgLoss = 2.5))),
                Step("9.1", StepKind.LESSON, R.string.ls_9, lesson = true),
                Step("9.2", StepKind.DRILL, R.string.step_endgame_drill, drill = DrillSpec(listOf(QType.BEST_MOVE), 8, 6, endgame = true)),
                Step("9.3", StepKind.GAME, R.string.step_game_three, game = GameSpec(3, false, 2, 2, BLIND, listOf(QType.OPP_TRUMP_PROB, QType.UNSEEN_HIGH, QType.HIDDEN_POINTS, QType.TRUMPS_UNSEEN), 30, 4, Criteria(minQuizPercent = 75, maxAvgLoss = 2.0))),
            )
        ),
        Level(
            6, R.string.ch_master, R.string.ch_master_sub, listOf(
                Step("10.1", StepKind.LESSON, R.string.ls_10, lesson = true),
                Step("10.2", StepKind.GAME, R.string.step_game_teams, game = GameSpec(4, true, 2, 2, BLIND, listOf(QType.MY_POINTS, QType.OPP_POINTS, QType.UNSEEN_HIGH, QType.TRUMPS_UNSEEN), 30, 4, Criteria(minQuizPercent = 75, maxAvgLoss = 2.0))),
                Step("11.1", StepKind.LESSON, R.string.ls_11, lesson = true),
                Step("11.2", StepKind.DRILL, R.string.step_exam_memory, drill = DrillSpec(MEMORY_TYPES + PROB_TYPES, 10, 9, minTricks = 6, maxTricks = 10, flashMs = 1500, memory = true)),
                Step("11.3", StepKind.DRILL, R.string.step_exam_decision, drill = DrillSpec(listOf(QType.BEST_MOVE), 10, 8, minTricks = 2, maxTricks = 9, flashMs = 1500, memory = true)),
                Step("11.4", StepKind.GAME, R.string.step_exam_game, game = GameSpec(2, false, 2, 3, EXAM, MEMORY_TYPES + PROB_TYPES, 30, 8, Criteria(minQuizPercent = 85, maxAvgLoss = 1.2, notWorseThanOpponents = true))),
            )
        ),
    )

    val allSteps: List<Step> = levels.flatMap { it.steps }

    fun step(id: String): Step? = allSteps.firstOrNull { it.id == id } ?: Courses.others.values.firstNotNullOfOrNull { c -> c.flatMap { it.steps }.firstOrNull { it.id == id } }

    fun levelOf(id: String): Level? = levels.firstOrNull { l -> l.steps.any { it.id == id } }

    fun isPro(passed: Set<String>): Boolean = allSteps.all { it.id in passed }

    /** Daily practice: the weakest skills (by score) in memory mode. */
    fun daily(weakest: List<QType>): DrillSpec {
        val types = if (weakest.isEmpty()) MEMORY_TYPES + PROB_TYPES else weakest
        return DrillSpec(types, 10, 0, minTricks = 3, maxTricks = 9, flashMs = 1800, memory = true)
    }

    /** Skills that daily practice can train. */
    val trainable: List<QType> = MEMORY_TYPES + PROB_TYPES + QType.BEST_MOVE

    fun freeGame(s: SettingsEntity): GameSpec {
        val players = s.players.coerceIn(2, 4)
        return GameSpec(
            players = players,
            teams = s.teams && players == 4,
            botLevel = s.botLevel.coerceIn(0, 2),
            rounds = 0,
            aids = Aids(s.showScore, s.showTracker, s.hints, s.feedback, s.buriedVisible),
            quizTypes = if (s.quizRate > 0) MEMORY_TYPES + PROB_TYPES else emptyList(),
            quizRate = s.quizRate.coerceIn(0, 100),
            minQuestions = 0,
            criteria = Criteria(),
        )
    }
}

/** The path through every game has the same three stages: rules, ways to win, mastery. */
object Courses {
    private fun course(k: String, rules: Rules, first: GymSpec, last: GymSpec): List<Level> {
        fun gym(id: String, g: GymSpec) = Step(
            id, StepKind.GYM, when (g.type) { GymType.LEGAL -> R.string.gym_legal; GymType.BEST -> R.string.step_decision_drill; GymType.LATE -> R.string.step_endgame_drill; GymType.PENALTY -> R.string.gym_penalty; GymType.CAPTURE -> R.string.gym_capture; GymType.POSSIBLE -> R.string.gym_possible }, gym = g,
        )
        return listOf(
            Level(1, R.string.ch_rules, R.string.oc_rules_sub, listOf(
                Step("$k.1", StepKind.LESSON, R.string.ol_1, lesson = true), gym("$k.2", first),
                Step("$k.3", StepKind.PLAY, R.string.step_game_helped, play = PlaySpec(rules, 0, hints = true, feedback = true, rounds = 1)),
            )),
            Level(2, R.string.oc_tactic, R.string.oc_tactic_sub, listOf(
                Step("$k.4", StepKind.LESSON, R.string.ol_2, lesson = true), gym("$k.5", GymSpec(rules, GymType.BEST)),
                Step("$k.6", StepKind.PLAY, R.string.op_medium, play = PlaySpec(rules, 1, hints = true, feedback = true, rounds = 2)),
            )),
            Level(3, R.string.oc_master, R.string.oc_master_sub, listOf(
                Step("$k.7", StepKind.LESSON, R.string.ol_3, lesson = true), gym("$k.8", last),
                Step("$k.9", StepKind.PLAY, R.string.op_exam, play = PlaySpec(rules, 2, hints = false, feedback = false, win = true)),
            )),
        )
    }

    private val durak = Rules(Kind.DURAK, 2, variant = 1)
    private val o108 = Rules(Kind.O108, 2)
    private val pirra = Rules(Kind.PIRRA, 2)
    private val ishon = Rules(Kind.ISHON, 3)
    private val nine = Rules(Kind.NINE, 3)

    val others: Map<Kind, List<Level>> = mapOf(
        Kind.DURAK to course("d", durak, GymSpec(durak, GymType.LEGAL), GymSpec(durak, GymType.LATE)),
        Kind.O108 to course("o", o108, GymSpec(o108, GymType.LEGAL), GymSpec(o108, GymType.PENALTY)),
        Kind.PIRRA to course("p", pirra, GymSpec(pirra, GymType.CAPTURE), GymSpec(pirra, GymType.LATE)),
        Kind.ISHON to course("i", ishon, GymSpec(ishon, GymType.POSSIBLE), GymSpec(ishon, GymType.LATE)),
        Kind.NINE to course("n", nine, GymSpec(nine, GymType.LEGAL), GymSpec(nine, GymType.LATE)),
    )

    fun of(kind: Kind): List<Level> = others[kind] ?: Curriculum.levels
}
