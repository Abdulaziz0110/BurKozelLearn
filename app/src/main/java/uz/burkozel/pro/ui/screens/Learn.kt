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
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.sp
import uz.burkozel.games.Kind
import uz.burkozel.pro.Check
import uz.burkozel.pro.Courses
import uz.burkozel.pro.Lessons
import uz.burkozel.pro.ui.look.CardPicture
import uz.burkozel.pro.ui.play.Option
import uz.burkozel.pro.ui.table.Snd
import uz.burkozel.pro.ui.table.velvet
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

/** A course for every game, with the same stages everywhere. */
@Composable
fun LearnTab(kind: Kind, onKind: (Kind) -> Unit, onOpen: (String) -> Unit, modifier: Modifier = Modifier) {
    val app = LocalApp.current
    val l = look
    val loaded by app.repo.progress.collectAsStateWithLifecycle<List<StepProgress>?>(initialValue = null)
    val list = loaded ?: return
    val progress = list.associateBy { it.stepId }
    val passed = list.filter { it.passed }.map { it.stepId }.toSet()
    val levels = Courses.of(kind)
    val steps = levels.flatMap { it.steps }
    val done = steps.count { it.id in passed }
    val next = steps.firstOrNull { it.id !in passed }
    val current = levels.firstOrNull { l2 -> l2.steps.any { it === next } }?.number ?: 0
    val left by app.games.all.collectAsStateWithLifecycle()
    var opened by rememberSaveable(kind, current) { mutableIntStateOf(current) }
    LazyColumn(modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item("title") { Text(stringResource(R.string.learn_title), Modifier.heightIn(min = 60.dp).padding(start = 16.dp, top = 14.dp), l.anorText, style = Words.hero) }
        item("games") {
            LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(Kind.entries, key = { it.name }) { k ->
                    val on = k == kind
                    Box(
                        Modifier.heightIn(min = 46.dp).clip(Corners.small).background(if (on) l.anor else l.card).border(1.dp, if (on) l.anor else l.line, Corners.small).selectable(on, role = Role.Tab) { onKind(k) }.padding(horizontal = 14.dp),
                        contentAlignment = Alignment.Center,
                    ) { Text(stringResource(gameName(k)), color = if (on) l.onAnor else l.ink, style = Words.strong) }
                }
            }
        }
        item("next") {
            Slip(Modifier.padding(horizontal = 16.dp)) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Meter(done.toFloat() / steps.size, Modifier.weight(1f), height = 10.dp)
                        Text(stringResource(R.string.of_count, done, steps.size), color = l.ink, style = Words.strong)
                    }
                    if (next == null) Text(stringResource(R.string.course_done), color = l.good, style = Words.name) else {
                        Column {
                            Text(stringResource(R.string.level_n, current) + " · " + stringResource(levels[current - 1].title), color = l.inkSoft, style = Words.small)
                            Text(stringResource(next.title), color = l.ink, style = Words.name)
                        }
                        BigButton(stringResource(if (done == 0) R.string.begin else R.string.go_on), { onOpen(Routes.forStep(next)) }, Modifier.fillMaxWidth(), icon = R.drawable.ic_play)
                    }
                }
            }
        }
        if (kind == Kind.BURKOZEL) item("daily") {
            Slip(Modifier.padding(horizontal = 16.dp), onClick = { onOpen(Routes.DAILY) }) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    Pic(R.drawable.ic_timer, 28.dp, l.anorText)
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(R.string.daily_title), color = l.ink, style = Words.name)
                        Text(stringResource(R.string.daily_text), color = l.inkSoft, style = Words.small)
                    }
                    Pic(R.drawable.ic_right, 20.dp, l.inkSoft)
                }
            }
        }
        items(levels, key = { "${kind.name}${it.number}" }) { level ->
            LevelCard(level, progress, passed, left, opened == level.number, next?.id, { opened = if (opened == level.number) 0 else level.number }, app.games::drop, onOpen)
        }
    }
}

@Composable
private fun LevelCard(level: Level, progress: Map<String, StepProgress>, passed: Set<String>, left: Map<String, SavedGame>, open: Boolean, next: String?, onToggle: () -> Unit, onDrop: (String) -> Unit, onOpen: (String) -> Unit) {
    val l = look
    val ready = level.steps.count { it.id in passed }
    val all = ready == level.steps.size
    Slip(Modifier.padding(horizontal = 16.dp), padding = 0.dp) {
        Row(Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onToggle).heightIn(min = 64.dp).padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Box(Modifier.size(34.dp, 46.dp).clip(Corners.small).background(if (all) l.goodSoft else l.anor), contentAlignment = Alignment.Center) {
                if (all) Pic(R.drawable.ic_check, 22.dp, l.good) else Text(level.number.toString(), color = l.onAnor, style = Words.head)
            }
            Column(Modifier.weight(1f)) {
                Text(stringResource(level.title), color = l.ink, style = Words.name)
                Text(stringResource(level.subtitle), color = l.inkSoft, style = Words.small)
            }
            val turn by animateFloatAsState(if (open) 180f else 0f, label = "arrow")
            Pic(R.drawable.ic_down, 20.dp, l.inkSoft, Modifier.rotate(turn))
        }
        AnimatedVisibility(open) {
            Column(Modifier.padding(bottom = 6.dp)) { for (s in level.steps) StepRow(s, progress[s.id], left[s.id], s.id == next, onDrop, onOpen) }
        }
    }
}

@Composable
private fun StepRow(s: Step, p: StepProgress?, left: SavedGame?, now: Boolean, onDrop: (String) -> Unit, onOpen: (String) -> Unit) {
    val l = look
    val done = p?.passed == true
    Row(
        Modifier.fillMaxWidth().background(if (now) l.saffronSoft else Color.Transparent).clickable(role = Role.Button) { onOpen(Routes.forStep(s)) }.heightIn(min = 58.dp).padding(horizontal = 18.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        val icon = when (s.kind) { StepKind.LESSON -> R.drawable.ic_book; StepKind.DRILL, StepKind.GYM -> R.drawable.ic_pencil; else -> R.drawable.ic_cards }
        Pic(icon, 24.dp, l.anorText)
        Column(Modifier.weight(1f)) {
            Text(stringResource(s.title), color = l.ink, style = Words.body)
            if (left != null) Text(stringResource(R.string.saved_step, left.round), color = l.anorText, style = Words.small)
        }
        if (left != null) RoundIcon(R.drawable.ic_undo, stringResource(R.string.retry), { onDrop(s.id) })
        if (done) Stars(p?.stars ?: 0, 18.dp) else Pic(R.drawable.ic_right, 20.dp, l.inkSoft)
    }
}

/** A lesson in short pages. A question has to be answered before the next page; a wrong answer only costs a star. */
@Composable
fun LessonScreen(step: Step, onBack: () -> Unit) {
    val app = LocalApp.current
    val context = LocalContext.current
    val l = look
    val slides = remember(step.id) { Lessons.of(context, step.id) }
    var at by rememberSaveable { mutableIntStateOf(0) }
    var answer by rememberSaveable(at) { mutableIntStateOf(-1) }
    var wrong by rememberSaveable { mutableIntStateOf(0) }
    val slide = slides.getOrNull(at) ?: return
    fun back() = if (at > 0) at-- else onBack()
    BackHandler(onBack = ::back)
    Page(stringResource(step.title), ::back) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 6.dp), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            for (i in slides.indices) Box(Modifier.weight(1f).height(7.dp).clip(CircleShape).background(if (i <= at) l.anor else l.line))
        }
        AnimatedContent(at, Modifier.weight(1f), transitionSpec = {
            val k = if (targetState > initialState) 1 else -1
            slideInHorizontally(tween(260)) { it * k / 3 } + fadeIn(tween(200)) togetherWith slideOutHorizontally(tween(200)) { -it * k / 3 } + fadeOut(tween(140))
        }, label = "slide") { i ->
            val s = slides[i]
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Text(s.title, color = l.ink, style = Words.hero)
                if (s.cards.isNotEmpty()) Shown(s.cards)
                if (s.text.isNotEmpty()) Text(s.text, color = l.ink, style = Words.body.copy(fontSize = 18.sp, lineHeight = 27.sp))
                s.check?.let { c -> if (i == at) Ask(c, answer) { a ->
                    answer = a
                    if (a != c.right) wrong++
                    app.sounds.play(if (a == c.right) Snd.WIN else Snd.PLACE)
                } }
            }
        }
        val last = at == slides.size - 1
        BigButton(stringResource(if (last) R.string.lesson_done else R.string.next), {
            if (!last) at++ else {
                app.scope.launch { app.repo.recordStep(step.id, true, if (wrong == 0) 3 else if (wrong < 3) 2 else 1, 100) }
                onBack()
            }
        }, Modifier.fillMaxWidth().padding(16.dp), enabled = slide.check == null || answer >= 0)
    }
}

/** Cards of a page on a piece of the table. */
@Composable
private fun Shown(groups: List<List<Int>>) {
    val labels = uz.burkozel.pro.ui.parts.rememberLabels(2)
    BoxWithConstraints(Modifier.fillMaxWidth().clip(Corners.medium).velvet().padding(vertical = 16.dp, horizontal = 12.dp), contentAlignment = Alignment.Center) {
        val n = groups.sumOf { it.size }
        // many cards lie on each other
        val size = if (n <= 4) 66.dp else 58.dp
        val gap = (groups.size - 1) * 26
        val step = if (n <= 1) 0f else minOf(size.value + 7, (maxWidth.value - size.value - gap) / (n - 1))
        Box(Modifier.size((size.value + step * (n - 1) + gap).dp, size * uz.burkozel.pro.ui.look.CardArt.RATIO)) {
            var k = 0
            groups.forEachIndexed { g, cards -> for (c in cards) {
                CardPicture(c, size, Modifier.offset(x = (step * k + g * 26).dp), label = if (c >= 0) labels.speak(c) else "")
                k++
            } }
        }
    }
}

@Composable
private fun Ask(c: Check, answer: Int, onAnswer: (Int) -> Unit) {
    val l = look
    Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
        Text(c.question, color = l.ink, style = Words.head)
        // the right answer is written first in the file
        val order = remember(c) { c.answers.indices.shuffled(java.util.Random(c.question.hashCode().toLong())) }
        for (i in order) Option(c.answers[i], if (answer < 0) 0 else if (i == c.right) 1 else if (i == answer) 2 else 0, if (answer < 0) ({ onAnswer(i) }) else null)
        if (answer >= 0) Row(Modifier.fillMaxWidth().clip(Corners.medium).background(if (answer == c.right) l.goodSoft else l.badSoft).padding(12.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
            Pic(if (answer == c.right) R.drawable.ic_check else R.drawable.ic_wrong, 24.dp, if (answer == c.right) l.good else l.bad)
            Text(c.why, Modifier.weight(1f), l.ink, style = Words.strong)
        }
    }
}

@Composable
fun RulesScreen(kind: Kind, onBack: () -> Unit) = Page(stringResource(gameName(kind)) + ": " + stringResource(R.string.rules_title).lowercase(), onBack) {
    Scroll {
        Prose(stringResource(when (kind) { Kind.BURKOZEL -> R.string.rules_text; Kind.DURAK -> R.string.rules_durak; Kind.O108 -> R.string.rules_108; Kind.PIRRA -> R.string.rules_pirra; Kind.ISHON -> R.string.rules_ishon; Kind.NINE -> R.string.rules_nine }), look.anorText)
        if (kind == Kind.BURKOZEL) {
            uz.burkozel.pro.ui.parts.Head(stringResource(R.string.secrets_title))
            Prose(stringResource(R.string.secrets_text), look.anorText)
        }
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
