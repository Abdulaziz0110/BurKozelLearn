package uz.burkozel.pro.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch
import uz.burkozel.engine.Grader
import uz.burkozel.engine.QType
import uz.burkozel.pro.Curriculum
import uz.burkozel.pro.Level
import uz.burkozel.pro.R
import uz.burkozel.pro.Step
import uz.burkozel.pro.data.Repository
import uz.burkozel.pro.data.SettingsEntity
import uz.burkozel.pro.data.StepProgress

// ====================================================================== home
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(repo: Repository, onOpen: (String) -> Unit) {
    val progressList by repo.progress.collectAsStateWithLifecycle(initialValue = emptyList())
    val progress = progressList.associateBy { it.stepId }
    val passed = progressList.filter { it.passed }.map { it.stepId }.toSet()
    val total = Curriculum.allSteps.size
    val done = Curriculum.allSteps.count { it.id in passed }
    val pro = Curriculum.isPro(passed)
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.app_name)) },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = TableDark),
            )
        }
    ) { padding ->
        LazyColumn(
            Modifier
                .padding(padding)
                .fillMaxSize(),
            contentPadding = PaddingValues(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item(key = "header") {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    Column(Modifier.padding(12.dp)) {
                        Text(
                            if (pro) stringResource(R.string.pro_reached) else stringResource(R.string.pro_path, done, total),
                            fontWeight = FontWeight.Bold,
                            color = Gold,
                        )
                        Spacer(Modifier.height(6.dp))
                        LinearProgressIndicator(progress = { done.toFloat() / total }, modifier = Modifier.fillMaxWidth())
                        Spacer(Modifier.height(6.dp))
                        Text(stringResource(R.string.home_intro), fontSize = 13.sp)
                    }
                }
            }
            item(key = "actions") {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Button(onClick = { onOpen(Routes.DAILY) }, modifier = Modifier.weight(1f)) { Text(stringResource(R.string.daily_title)) }
                        Button(onClick = { onOpen(Routes.FREE) }, modifier = Modifier.weight(1f)) { Text(stringResource(R.string.free_title)) }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedButton(onClick = { onOpen(Routes.STATS) }, modifier = Modifier.weight(1f)) { Text(stringResource(R.string.stats_title)) }
                        OutlinedButton(onClick = { onOpen(Routes.RULES) }, modifier = Modifier.weight(1f)) { Text(stringResource(R.string.rules_title)) }
                        OutlinedButton(onClick = { onOpen(Routes.SETTINGS) }, modifier = Modifier.weight(1f)) { Text(stringResource(R.string.settings_title)) }
                    }
                }
            }
            items(Curriculum.levels, key = { "level" + it.number }) { level ->
                LevelCard(level, progress, passed, onOpen)
            }
        }
    }
}

@Composable
private fun LevelCard(level: Level, progress: Map<String, StepProgress>, passed: Set<String>, onOpen: (String) -> Unit) {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Column(Modifier.padding(12.dp)) {
            Text(stringResource(R.string.level_title_fmt, level.number, stringResource(level.title)), fontWeight = FontWeight.Bold, fontSize = 17.sp)
            Text(stringResource(level.subtitle), fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(6.dp))
            for (s in level.steps) StepRow(s, progress[s.id], Curriculum.isUnlocked(s.id, passed), onOpen)
        }
    }
}

@Composable
private fun StepRow(s: Step, p: StepProgress?, unlocked: Boolean, onOpen: (String) -> Unit) {
    val done = p?.passed == true
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(enabled = unlocked) { onOpen(Routes.forStep(s)) }
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            when {
                done -> Icons.Filled.CheckCircle
                unlocked -> Icons.Filled.PlayArrow
                else -> Icons.Filled.Lock
            },
            contentDescription = null,
            tint = when {
                done -> GoodGreen
                unlocked -> Gold
                else -> MaterialTheme.colorScheme.onSurfaceVariant
            },
        )
        Spacer(Modifier.width(8.dp))
        Text(
            stepTitle(s),
            modifier = Modifier.weight(1f),
            color = if (unlocked) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (done) {
            repeat(3) { i ->
                Icon(
                    Icons.Filled.Star, contentDescription = null, modifier = Modifier.size(16.dp),
                    tint = if (i < (p?.stars ?: 0)) Gold else MaterialTheme.colorScheme.surfaceVariant,
                )
            }
        }
    }
}

// ====================================================================== lesson
@Composable
fun LessonScreen(step: Step, repo: Repository, onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    Scaffold(topBar = { BackTopBar(stepTitle(step), onBack) }) { padding ->
        Column(
            Modifier
                .padding(padding)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
        ) {
            Text(stringResource(step.lesson), fontSize = 16.sp, lineHeight = 23.sp)
            Spacer(Modifier.height(16.dp))
            Button(
                onClick = {
                    scope.launch {
                        repo.recordStep(step.id, true, 3, 100)
                        onBack()
                    }
                },
                modifier = Modifier.fillMaxWidth(),
            ) { Text(stringResource(R.string.lesson_done)) }
        }
    }
}

// ====================================================================== rules
@Composable
fun RulesScreen(onBack: () -> Unit) {
    Scaffold(topBar = { BackTopBar(stringResource(R.string.rules_title), onBack) }) { padding ->
        Column(
            Modifier
                .padding(padding)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
        ) {
            Text(stringResource(R.string.rules_text), fontSize = 15.sp, lineHeight = 22.sp)
            Spacer(Modifier.height(16.dp))
            Text(stringResource(R.string.secrets_title), fontWeight = FontWeight.Bold, color = Gold, fontSize = 18.sp)
            Spacer(Modifier.height(6.dp))
            Text(stringResource(R.string.secrets_text), fontSize = 15.sp, lineHeight = 22.sp)
        }
    }
}

// ====================================================================== stats
@Composable
fun skillName(t: QType): String = stringResource(
    when (t) {
        QType.POINTS_OF_SET -> R.string.skill_points_of_set
        QType.BEATS -> R.string.skill_beats
        QType.MY_POINTS -> R.string.skill_my_points
        QType.OPP_POINTS -> R.string.skill_opp_points
        QType.UNSEEN_HIGH -> R.string.skill_unseen_high
        QType.TRUMPS_UNSEEN -> R.string.skill_trumps_unseen
        QType.HIDDEN_POINTS -> R.string.skill_hidden_points
        QType.MAX_BURIED -> R.string.skill_max_buried
        QType.NEED_POINTS -> R.string.skill_need_points
        QType.TRUMP_STAY -> R.string.skill_trump_stay
        QType.OPP_TRUMP_PROB -> R.string.skill_opp_trump_prob
        QType.LEAD_BEAT_PROB -> R.string.skill_lead_beat_prob
        QType.BEST_MOVE -> R.string.skill_best_move
        QType.HIDDEN_RECEIVER -> R.string.skill_hidden_receiver
    }
)

@Composable
fun StatsScreen(repo: Repository, onBack: () -> Unit) {
    val skills by repo.skills.collectAsStateWithLifecycle(initialValue = emptyList())
    val games by repo.recentGames.collectAsStateWithLifecycle(initialValue = emptyList())
    val byName = skills.associateBy { it.skill }
    Scaffold(topBar = { BackTopBar(stringResource(R.string.stats_title), onBack) }) { padding ->
        LazyColumn(
            Modifier
                .padding(padding)
                .fillMaxSize(),
            contentPadding = PaddingValues(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            item(key = "skills_title") {
                Text(stringResource(R.string.skills_title), fontWeight = FontWeight.Bold, color = Gold)
                Text(stringResource(R.string.skills_hint), fontSize = 12.sp)
            }
            items(QType.values().toList(), key = { "skill" + it.name }) { t ->
                val s = byName[t.name]
                val score = if (s == null) 0 else Grader.skillScore(s.correct, s.total)
                Column {
                    Row {
                        Text(skillName(t), modifier = Modifier.weight(1f), fontSize = 14.sp)
                        Text(
                            if (s == null) stringResource(R.string.dash)
                            else stringResource(R.string.skill_value, s.correct, s.total, score),
                            fontSize = 13.sp,
                        )
                    }
                    LinearProgressIndicator(progress = { score / 100f }, modifier = Modifier.fillMaxWidth())
                }
            }
            item(key = "games_title") {
                Spacer(Modifier.height(10.dp))
                Text(stringResource(R.string.games_title), fontWeight = FontWeight.Bold, color = Gold)
                if (games.isEmpty()) Text(stringResource(R.string.no_games), fontSize = 13.sp)
            }
            items(games, key = { "game" + it.id }) { g ->
                val label = if (g.stepId == "free") stringResource(R.string.free_title) else g.stepId
                val avg = if (g.decisions == 0) 0.0 else g.lossTenths / 10.0 / g.decisions
                Text(
                    stringResource(
                        R.string.game_line, label, g.players, g.myPenalty, g.oppPenalty, g.mistakes, g.decisions, fmt1(avg),
                        g.quizCorrect, g.quizTotal,
                    ),
                    fontSize = 13.sp,
                    color = if (g.passed) MaterialTheme.colorScheme.onSurface else BadRed,
                )
            }
        }
    }
}

// ====================================================================== settings
@Composable
fun SettingsScreen(repo: Repository, onBack: () -> Unit) {
    val current by repo.settings.collectAsStateWithLifecycle<SettingsEntity?>(initialValue = null)
    val scope = rememberCoroutineScope()
    Scaffold(topBar = { BackTopBar(stringResource(R.string.settings_title), onBack) }) { padding ->
        val s = current
        Column(
            Modifier
                .padding(padding)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (s != null) {
                fun save(n: SettingsEntity) {
                    scope.launch { repo.saveSettings(n) }
                }
                Text(stringResource(R.string.settings_free_note), fontSize = 13.sp)
                Text(stringResource(R.string.set_players), fontWeight = FontWeight.Bold)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    for (n in 2..4) {
                        val chosen = s.players == n
                        if (chosen) {
                            Button(onClick = {}, modifier = Modifier.weight(1f)) { Text(n.toString()) }
                        } else {
                            OutlinedButton(onClick = { save(s.copy(players = n)) }, modifier = Modifier.weight(1f)) { Text(n.toString()) }
                        }
                    }
                }
                if (s.players == 4) ToggleRow(stringResource(R.string.set_teams), s.teams) { save(s.copy(teams = it)) }
                Text(stringResource(R.string.set_bot), fontWeight = FontWeight.Bold)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    val names = listOf(R.string.bot_easy, R.string.bot_medium, R.string.bot_strong)
                    names.forEachIndexed { i, res ->
                        if (s.botLevel == i) {
                            Button(onClick = {}, modifier = Modifier.weight(1f)) { Text(stringResource(res)) }
                        } else {
                            OutlinedButton(onClick = { save(s.copy(botLevel = i)) }, modifier = Modifier.weight(1f)) { Text(stringResource(res)) }
                        }
                    }
                }
                ToggleRow(stringResource(R.string.set_score), s.showScore) { save(s.copy(showScore = it)) }
                ToggleRow(stringResource(R.string.set_tracker), s.showTracker) { save(s.copy(showTracker = it)) }
                ToggleRow(stringResource(R.string.set_hints), s.hints) { save(s.copy(hints = it)) }
                ToggleRow(stringResource(R.string.set_feedback), s.feedback) { save(s.copy(feedback = it)) }
                ToggleRow(stringResource(R.string.set_buried), s.buriedVisible) { save(s.copy(buriedVisible = it)) }
                Text(stringResource(R.string.set_quiz, s.quizRate), fontWeight = FontWeight.Bold)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    for (rate in listOf(0, 20, 40)) {
                        if (s.quizRate == rate) {
                            Button(onClick = {}, modifier = Modifier.weight(1f)) { Text(stringResource(R.string.percent_value, rate)) }
                        } else {
                            OutlinedButton(onClick = { save(s.copy(quizRate = rate)) }, modifier = Modifier.weight(1f)) {
                                Text(stringResource(R.string.percent_value, rate))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ToggleRow(label: String, value: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, modifier = Modifier.weight(1f))
        Switch(checked = value, onCheckedChange = onChange)
    }
}
