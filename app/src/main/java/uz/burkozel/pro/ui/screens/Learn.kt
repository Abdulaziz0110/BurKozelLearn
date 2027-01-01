package uz.burkozel.pro.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch
import uz.burkozel.pro.Curriculum
import uz.burkozel.pro.Level
import uz.burkozel.pro.R
import uz.burkozel.pro.Step
import uz.burkozel.pro.StepKind
import uz.burkozel.pro.data.SavedGame
import uz.burkozel.pro.data.StepProgress
import uz.burkozel.pro.ui.LocalApp
import uz.burkozel.pro.ui.Routes
import uz.burkozel.pro.ui.look.Corners
import uz.burkozel.pro.ui.look.Words
import uz.burkozel.pro.ui.look.look
import uz.burkozel.pro.ui.parts.BigButton
import uz.burkozel.pro.ui.parts.Meter
import uz.burkozel.pro.ui.parts.Page
import uz.burkozel.pro.ui.parts.Pic
import uz.burkozel.pro.ui.parts.RoundIcon
import uz.burkozel.pro.ui.parts.Scroll
import uz.burkozel.pro.ui.parts.Slip
import uz.burkozel.pro.ui.parts.Stars

/** The path of lessons, exercises and games. */
@Composable
fun LearnTab(onOpen: (String) -> Unit, modifier: Modifier = Modifier) {
    val app = LocalApp.current
    val l = look
    val loaded by app.repo.progress.collectAsStateWithLifecycle<List<StepProgress>?>(initialValue = null)
    val list = loaded ?: return
    val progress = list.associateBy { it.stepId }
    val passed = list.filter { it.passed }.map { it.stepId }.toSet()
    val total = Curriculum.allSteps.size
    val done = Curriculum.allSteps.count { it.id in passed }
    val next = Curriculum.allSteps.firstOrNull { it.id !in passed }
    val current = next?.let { Curriculum.levelOf(it.id)?.number } ?: 0
    val left by app.games.all.collectAsStateWithLifecycle()
    var opened by rememberSaveable(current) { mutableIntStateOf(current) }
    LazyColumn(modifier.fillMaxSize(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item("title") { Text(stringResource(R.string.learn_title), Modifier.heightIn(min = 60.dp).padding(top = 14.dp), l.anorText, style = Words.hero) }
        item("next") {
            Slip {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Meter(done.toFloat() / total, Modifier.weight(1f), height = 10.dp)
                        Text(stringResource(R.string.of_count, done, total), color = l.ink, style = Words.strong)
                    }
                    if (next == null) Text(stringResource(R.string.pro_reached), color = l.good, style = Words.name) else {
                        Column {
                            Text(stringResource(R.string.level_n, current), color = l.inkSoft, style = Words.small)
                            Text(stringResource(Curriculum.levels[current - 1].title) + ". " + stringResource(next.title), color = l.ink, style = Words.name)
                        }
                        BigButton(stringResource(if (done == 0) R.string.begin else R.string.go_on), { onOpen(Routes.forStep(next)) }, Modifier.fillMaxWidth(), icon = R.drawable.ic_play)
                    }
                }
            }
        }
        items(Curriculum.levels, key = { it.number }) { level ->
            LevelCard(level, progress, passed, left, opened == level.number, { opened = if (opened == level.number) 0 else level.number }, app.games::drop, onOpen)
        }
    }
}

@Composable
private fun LevelCard(level: Level, progress: Map<String, StepProgress>, passed: Set<String>, left: Map<String, SavedGame>, open: Boolean, onToggle: () -> Unit, onDrop: (String) -> Unit, onOpen: (String) -> Unit) {
    val l = look
    val ready = level.steps.count { it.id in passed }
    val unlocked = Curriculum.isUnlocked(level.steps.first().id, passed)
    val all = ready == level.steps.size
    Slip(padding = 0.dp) {
        Row(Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onToggle).heightIn(min = 64.dp).padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Box(Modifier.size(34.dp, 46.dp).clip(Corners.small).background(if (all) l.goodSoft else if (unlocked) l.anor else l.soft), contentAlignment = Alignment.Center) {
                if (all) Pic(R.drawable.ic_check, 22.dp, l.good) else Text(level.number.toString(), color = if (unlocked) l.onAnor else l.inkSoft, style = Words.head)
            }
            Column(Modifier.weight(1f)) {
                Text(stringResource(level.title), color = l.ink, style = Words.name)
                Text(stringResource(level.subtitle), color = l.inkSoft, style = Words.small)
            }
            val turn by animateFloatAsState(if (open) 180f else 0f, label = "arrow")
            Pic(R.drawable.ic_down, 20.dp, l.inkSoft, Modifier.rotate(turn))
        }
        AnimatedVisibility(open) {
            Column(Modifier.padding(bottom = 6.dp)) { for (s in level.steps) StepRow(s, progress[s.id], left[s.id], Curriculum.isUnlocked(s.id, passed), onDrop, onOpen) }
        }
    }
}

@Composable
private fun StepRow(s: Step, p: StepProgress?, left: SavedGame?, unlocked: Boolean, onDrop: (String) -> Unit, onOpen: (String) -> Unit) {
    val l = look
    val done = p?.passed == true
    Row(
        Modifier.fillMaxWidth().clickable(unlocked, role = Role.Button) { onOpen(Routes.forStep(s)) }.heightIn(min = 58.dp).padding(horizontal = 18.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        val icon = when { !unlocked -> R.drawable.ic_lock; s.kind == StepKind.LESSON -> R.drawable.ic_book; s.kind == StepKind.DRILL -> R.drawable.ic_pencil; else -> R.drawable.ic_cards }
        Pic(icon, 24.dp, if (unlocked) l.anorText else l.inkSoft)
        Column(Modifier.weight(1f)) {
            Text(stringResource(s.title), color = if (unlocked) l.ink else l.inkSoft, style = Words.body)
            if (left != null) Text(stringResource(R.string.saved_step, left.round), color = l.anorText, style = Words.small)
        }
        if (left != null) RoundIcon(R.drawable.ic_undo, stringResource(R.string.retry), { onDrop(s.id) })
        if (done) Stars(p?.stars ?: 0, 18.dp) else if (unlocked) Pic(R.drawable.ic_right, 20.dp, l.inkSoft)
    }
}

@Composable
fun LessonScreen(step: Step, onBack: () -> Unit) {
    val app = LocalApp.current
    val text = stringResource(step.lesson)
    val title = text.substringBefore('\n')
    Page(calm(title), onBack) {
        Scroll { Prose(text.substringAfter('\n').trim()) }
        BigButton(stringResource(R.string.lesson_done), {
            app.scope.launch { app.repo.recordStep(step.id, true, 3, 100) }
            onBack()
        }, Modifier.fillMaxWidth().padding(16.dp))
    }
}

/** Old headings are written in capitals; on the page they look calmer as a sentence. */
fun calm(s: String): String = s.trim().lowercase().replaceFirstChar { it.uppercase() }.replace(Regex("\\bt\\b"), "T").replace("pro ", "Pro ").replace("pro-", "Pro-")

@Composable
fun RulesScreen(onBack: () -> Unit) {
    val l = look
    var part by rememberSaveable { mutableIntStateOf(0) }
    Page(stringResource(R.string.rules_title), onBack) {
        uz.burkozel.pro.ui.parts.Choice(listOf(stringResource(R.string.rules_title), stringResource(R.string.secrets_title)), part, { part = it }, Modifier.padding(horizontal = 16.dp).padding(bottom = 10.dp))
        Scroll { Prose(stringResource(if (part == 0) R.string.rules_text else R.string.secrets_text), l.anorText) }
    }
}

/** Long text: headings, numbered lines and points get their own look. */
@Composable
fun Prose(text: String, mark: androidx.compose.ui.graphics.Color = look.anorText) {
    val l = look
    for (block in text.split("\n\n")) Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        val lines = block.split("\n").filter { it.isNotBlank() }
        lines.forEachIndexed { i, raw ->
            val line = raw.trim()
            val number = Regex("^(\\d+)\\. (.*)").find(line)
            when {
                line.startsWith("• ") -> Point("•", line.drop(2), mark)
                number != null -> Point(number.groupValues[1] + ".", number.groupValues[2], mark)
                i == 0 && lines.size > 1 && line.endsWith(":") && line.length < 48 -> Text(line.dropLast(1), color = l.ink, style = Words.head)
                else -> Text(lead(line, l.ink), color = l.ink, style = Words.body)
            }
        }
    }
}

/** "Yurish: ..." begins with its own subject; it is made bold. */
private fun lead(line: String, ink: androidx.compose.ui.graphics.Color): AnnotatedString {
    val at = line.indexOf(": ")
    if (at !in 1..24 || line.take(at).count { it == ' ' } > 2) return AnnotatedString(line)
    return androidx.compose.ui.text.buildAnnotatedString {
        pushStyle(Words.strong.toSpanStyle().copy(color = ink))
        append(line.take(at + 1))
        pop()
        append(line.drop(at + 1))
    }
}

@Composable
private fun Point(sign: String, text: String, mark: androidx.compose.ui.graphics.Color) = Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
    Text(sign, color = mark, style = Words.strong)
    Text(lead(text, look.ink), Modifier.weight(1f), look.ink, style = Words.body)
}
