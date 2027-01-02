package uz.burkozel.pro.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch
import uz.burkozel.engine.Cards
import uz.burkozel.online.OnlineState
import uz.burkozel.online.Stage
import uz.burkozel.pro.R
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.ui.semantics.Role
import uz.burkozel.games.Kind
import uz.burkozel.games.Pack
import uz.burkozel.games.Pirra
import uz.burkozel.games.Rules
import uz.burkozel.pro.data.GameChoice
import uz.burkozel.pro.ui.parts.Line
import uz.burkozel.pro.ui.parts.Page
import uz.burkozel.pro.ui.parts.Scroll
import uz.burkozel.pro.ui.parts.press
import uz.burkozel.pro.data.SavedGames
import uz.burkozel.pro.data.SettingsEntity
import uz.burkozel.pro.online.spaced
import uz.burkozel.pro.ui.LocalApp
import uz.burkozel.pro.ui.Routes
import uz.burkozel.pro.ui.look.CardPicture
import uz.burkozel.pro.ui.look.Corners
import uz.burkozel.pro.ui.look.Velvet
import uz.burkozel.pro.ui.look.Words
import uz.burkozel.pro.ui.look.look
import uz.burkozel.pro.ui.online.NameSheet
import uz.burkozel.pro.ui.parts.BigButton
import uz.burkozel.pro.ui.parts.BottomSheet
import uz.burkozel.pro.ui.parts.Choice
import uz.burkozel.pro.ui.parts.Head
import uz.burkozel.pro.ui.parts.LinkRow
import uz.burkozel.pro.ui.parts.RoundIcon
import uz.burkozel.pro.ui.parts.Slip
import uz.burkozel.pro.ui.parts.Toggle
import uz.burkozel.pro.ui.parts.Tone
import uz.burkozel.pro.ui.table.velvet

/** Sheets of the first page. They are drawn above the tabs. */
class HomeSheets {
    var help by mutableStateOf(false)

    /** What to do after the name has been written. */
    var wanted by mutableStateOf<(() -> Unit)?>(null)
}

@Composable
fun HomeSheetViews(h: HomeSheets) {
    NameSheet(h.wanted != null, { h.wanted = null }) {
        val f = h.wanted
        h.wanted = null
        f?.invoke()
    }
}

/** All games, the one that is waiting, and the way to a friend who already has a code. */
@Composable
fun HomeTab(sheets: HomeSheets, onOpen: (String) -> Unit, modifier: Modifier = Modifier) {
    val app = LocalApp.current
    val l = look
    val online by app.hub.state.collectAsStateWithLifecycle()
    val burkozel by app.games.all.collectAsStateWithLifecycle()
    val plays by app.plays.all.collectAsStateWithLifecycle()
    Column(modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Row(Modifier.fillMaxWidth().heightIn(min = 60.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.brand), Modifier.weight(1f), l.anorText, style = Words.hero)
            RoundIcon(R.drawable.ic_gear, stringResource(R.string.settings_title), { onOpen(Routes.SETTINGS) }, Modifier.offset(x = 8.dp))
        }
        UpdateBanner()
        online?.takeIf { it.stage != Stage.LEFT }?.let { OnlineNow(it) { onOpen(Routes.ONLINE) } }
        for (row in Kind.entries.chunked(2)) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            for (k in row) GameTile(k, if (k == Kind.BURKOZEL) SavedGames.FREE in burkozel else k.name in plays, Modifier.weight(1f)) { onOpen(Routes.game(k)) }
        }
        BigButton(stringResource(R.string.friend_join), { if (app.prefs.now.name.isEmpty()) sheets.wanted = { onOpen(Routes.JOIN) } else onOpen(Routes.JOIN) }, Modifier.fillMaxWidth(), Tone.SOFT, icon = R.drawable.ic_users)
    }
}

/** Cards that stand for a game. */
fun faces(k: Kind): List<Int> = when (k) {
    Kind.BURKOZEL -> listOf(Cards.card(0, Cards.ACE), Cards.card(3, Cards.TEN), Cards.card(2, 6))
    Kind.DURAK -> listOf(Pack.card(1, 7), Pack.card(2, 7), Pack.card(3, Pack.JACK))
    Kind.O108 -> listOf(Pack.card(1, 8), Pack.card(0, Pack.QUEEN), Pack.card(3, 6))
    Kind.PIRRA -> listOf(Pack.card(1, 2), Pack.card(3, 5), Pack.card(2, 10))
    Kind.ISHON -> listOf(-1, Pack.card(3, Pack.QUEEN), -1)
    Kind.NINE -> listOf(Pack.card(2, 8), Pack.card(2, 9), Pack.card(2, 10))
}

fun gameName(k: Kind): Int = when (k) {
    Kind.BURKOZEL -> R.string.brand
    Kind.DURAK -> R.string.g_durak
    Kind.O108 -> R.string.g_108
    Kind.PIRRA -> R.string.g_pirra
    Kind.ISHON -> R.string.g_ishon
    Kind.NINE -> R.string.g_nine
}

fun gameLine(k: Kind): Int = when (k) {
    Kind.BURKOZEL -> R.string.gl_burkozel
    Kind.DURAK -> R.string.gl_durak
    Kind.O108 -> R.string.gl_108
    Kind.PIRRA -> R.string.gl_pirra
    Kind.ISHON -> R.string.gl_ishon
    Kind.NINE -> R.string.gl_nine
}

@Composable
private fun GameTile(k: Kind, left: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    Column(modifier.press(source).clip(Corners.medium).velvet().clickable(source, null, role = Role.Button, onClick = onClick)) {
        Box(Modifier.fillMaxWidth().height(98.dp).clipToBounds(), contentAlignment = Alignment.TopCenter) { Three(faces(k), 58.dp, Modifier.offset(y = 15.dp)) }
        Column(Modifier.fillMaxWidth().background(Velvet.deep).padding(horizontal = 12.dp, vertical = 10.dp)) {
            Line(stringResource(gameName(k)), Words.head, Velvet.text)
            Line(stringResource(if (left) R.string.tile_left else gameLine(k)), Words.tiny, if (left) look.saffron else Velvet.textSoft)
        }
    }
}

/** Three cards in a hand. */
@Composable
fun Three(cards: List<Int>, size: Dp, modifier: Modifier = Modifier) = Box(modifier, contentAlignment = Alignment.TopCenter) {
    for (i in cards.indices) CardPicture(cards[i], size, Modifier.graphicsLayer {
        val k = i - (cards.size - 1) / 2f
        translationX = k * size.toPx() * 0.62f
        translationY = k * k * size.toPx() * 0.07f
        rotationZ = k * 10f
    })
}

/** The game with friends that is going on. */
@Composable
private fun OnlineNow(game: OnlineState, onOpen: () -> Unit) {
    Column(Modifier.fillMaxWidth().clip(Corners.medium).background(Velvet.deep).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        val waiting = game.stage == Stage.WAITING || game.stage == Stage.JOINING || game.stage == Stage.LOBBY
        Text(if (waiting) stringResource(R.string.card_code, spaced(game.code)) else stringResource(R.string.card_game, game.friends.joinToString(", ") { it.name }), color = Velvet.text, style = Words.title)
        Text(
            when {
                waiting && game.players.size > 2 -> stringResource(R.string.seat_free, game.players.count { it.empty })
                waiting -> stringResource(R.string.wait_friend)
                game.look?.myTurn == true && game.stage == Stage.PLAYING -> stringResource(R.string.note_turn)
                else -> stringResource(gameName(game.rules.kind))
            },
            color = Velvet.textSoft, style = Words.body,
        )
        BigButton(stringResource(R.string.go_on), onOpen, Modifier.fillMaxWidth(), Tone.SAFFRON)
    }
}

/** Everything about one game: who plays, how, and the rules. */
@Composable
fun GamePage(kind: Kind, onOpen: (String) -> Unit, onBack: () -> Unit) {
    val app = LocalApp.current
    val l = look
    val scope = rememberCoroutineScope()
    val sheets = remember { HomeSheets() }
    val options by app.prefs.options.collectAsStateWithLifecycle()
    val stored by app.repo.settings.collectAsStateWithLifecycle<SettingsEntity?>(initialValue = null)
    val s = stored ?: return
    val own = kind == Kind.BURKOZEL
    val choice = options.game(kind)
    // Burkozel keeps its choice where it has always been
    val table = if (own) (if (s.players == 4 && s.teams) 3 else s.players.coerceIn(2, 4) - 2) else choice.table
    val level = if (own) s.botLevel.coerceIn(0, 2) else choice.level
    fun keep(c: GameChoice) = app.prefs.change { it.copy(games = it.games + (kind.name to c)) }
    val pairs = own || kind == Kind.PIRRA
    val names = modes().take(if (pairs) 4 else 3)
    val at = table.coerceAtMost(names.size - 1)
    val players = if (at == 3) 4 else at + 2
    val rules = Rules(kind, players, at == 3, if (own) 0 else choice.variant and (if (kind == Kind.DURAK) 1 else if (kind == Kind.PIRRA) 3 else 0))
    val burkozel by app.games.all.collectAsStateWithLifecycle()
    val plays by app.plays.all.collectAsStateWithLifecycle()
    val old = burkozel[SavedGames.FREE].takeIf { own }
    val oldPlay = plays[kind.name].takeIf { !own }
    val route = if (own) Routes.FREE else Routes.play(kind)
    fun named(f: () -> Unit) {
        if (app.prefs.now.name.isEmpty()) sheets.wanted = f else f()
    }
    Box(Modifier.fillMaxSize()) {
        Page(stringResource(gameName(kind)), onBack, action = { RoundIcon(R.drawable.ic_question, stringResource(R.string.rules_title), { onOpen(Routes.rules(kind)) }) }) {
            Scroll {
                Box(Modifier.fillMaxWidth().height(118.dp).clip(Corners.medium).velvet().clipToBounds(), contentAlignment = Alignment.TopCenter) { Three(faces(kind), 78.dp, Modifier.offset(y = 16.dp)) }
                if (old != null || oldPlay != null) Slip {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        val n = old?.let { if (it.players == 4 && it.teams) 3 else it.players - 2 } ?: oldPlay?.rules?.let { if (it.teams) 3 else it.n - 2 } ?: 0
                        Text(stringResource(R.string.saved_game, modes()[n], old?.round ?: oldPlay?.round ?: 1), color = l.inkSoft)
                        BigButton(stringResource(R.string.continue_game), { onOpen(route) }, Modifier.fillMaxWidth(), icon = R.drawable.ic_play)
                    }
                }
                Choice(names, at, { i -> if (own) scope.launch { app.repo.saveSettings(s.copy(players = if (i == 3) 4 else i + 2, teams = i == 3)) } else keep(choice.copy(table = i)) })
                if (kind == Kind.DURAK) Choice(listOf(stringResource(R.string.v_plain), stringResource(R.string.v_push)), choice.variant and 1, { keep(choice.copy(variant = it)) })
                if (kind == Kind.PIRRA) {
                    Choice(listOf(stringResource(R.string.v_21), stringResource(R.string.v_11)), if (choice.variant and Pirra.SHORT != 0) 1 else 0, { keep(choice.copy(variant = choice.variant and Pirra.SHORT.inv() or it * Pirra.SHORT)) })
                    Toggle(stringResource(R.string.v_clean), choice.variant and Pirra.CLEAN != 0, { keep(choice.copy(variant = choice.variant xor Pirra.CLEAN)) })
                }
                Slip {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Head(stringResource(R.string.bots_title))
                        Choice(listOf(R.string.bot_easy, R.string.bot_medium, R.string.bot_strong).map { stringResource(it) }, level, { i -> if (own) scope.launch { app.repo.saveSettings(s.copy(botLevel = i)) } else keep(choice.copy(level = i)) })
                        val on = (if (own) listOf(s.showScore, s.showTracker, s.hints, s.feedback, s.quizRate > 0) else listOf(s.hints, s.feedback)).count { it }
                        LinkRow(stringResource(R.string.help_title), { sheets.help = true }, icon = R.drawable.ic_sliders, value = if (on == 0) stringResource(R.string.help_none) else stringResource(R.string.help_some, on))
                        BigButton(stringResource(if (old != null || oldPlay != null) R.string.new_game else R.string.play), {
                            if (own) app.games.drop(SavedGames.FREE) else app.plays.drop(kind.name)
                            onOpen(route)
                        }, Modifier.fillMaxWidth(), if (old != null || oldPlay != null) Tone.SOFT else Tone.ANOR, icon = R.drawable.ic_play)
                    }
                }
                Column(Modifier.fillMaxWidth().clip(Corners.medium).background(Velvet.deep).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(stringResource(R.string.friend_title), color = Velvet.text, style = Words.head)
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        BigButton(stringResource(R.string.friend_host), { named { app.hub.host(rules); onOpen(Routes.ONLINE) } }, Modifier.weight(1f), Tone.SAFFRON)
                        BigButton(stringResource(R.string.friend_join), { named { onOpen(Routes.JOIN) } }, Modifier.weight(1f), Tone.VELVET)
                    }
                }
                Slip { LinkRow(stringResource(R.string.learn_this), { onOpen(Routes.learn(kind)) }, icon = R.drawable.ic_learn) }
            }
        }
        HelpSheet(sheets.help, s, own, { n -> scope.launch { app.repo.saveSettings(n) } }) { sheets.help = false }
        NameSheet(sheets.wanted != null, { sheets.wanted = null }) {
            val f = sheets.wanted
            sheets.wanted = null
            f?.invoke()
        }
    }
}

@Composable
private fun modes() = listOf(R.string.mode_2, R.string.mode_3, R.string.mode_4, R.string.mode_team).map { stringResource(it) }

@Composable
private fun HelpSheet(open: Boolean, s: SettingsEntity, own: Boolean, onChange: (SettingsEntity) -> Unit, onClose: () -> Unit) = BottomSheet(open, onClose) {
    Head(stringResource(R.string.help_title))
    Column {
        Toggle(stringResource(R.string.set_hints), s.hints, { onChange(s.copy(hints = it)) }, icon = R.drawable.ic_bulb)
        Toggle(stringResource(R.string.set_feedback), s.feedback, { onChange(s.copy(feedback = it)) }, icon = R.drawable.ic_check)
        if (own) {
            Toggle(stringResource(R.string.set_score), s.showScore, { onChange(s.copy(showScore = it)) }, icon = R.drawable.ic_notebook)
            Toggle(stringResource(R.string.set_tracker), s.showTracker, { onChange(s.copy(showTracker = it)) }, icon = R.drawable.ic_eye)
            Toggle(stringResource(R.string.set_buried), s.buriedVisible, { onChange(s.copy(buriedVisible = it)) }, icon = R.drawable.ic_cards)
        }
    }
    if (own) {
        Text(stringResource(R.string.set_quiz), color = look.ink, style = Words.body)
        val rates = listOf(0, 20, 40)
        Choice(listOf(R.string.quiz_never, R.string.quiz_some, R.string.quiz_often).map { stringResource(it) }, rates.indexOf(s.quizRate).let { if (it < 0) 1 else it }, { onChange(s.copy(quizRate = rates[it])) })
    }
    BigButton(stringResource(R.string.close), onClose, Modifier.fillMaxWidth())
}
