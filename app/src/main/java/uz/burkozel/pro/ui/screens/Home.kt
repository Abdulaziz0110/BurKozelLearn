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
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch
import uz.burkozel.engine.Cards
import uz.burkozel.online.OnlineState
import uz.burkozel.online.Stage
import uz.burkozel.pro.R
import uz.burkozel.pro.data.SavedGame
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
import uz.burkozel.pro.ui.parts.Divider
import uz.burkozel.pro.ui.parts.Head
import uz.burkozel.pro.ui.parts.LinkRow
import uz.burkozel.pro.ui.parts.Pic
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
    val app = LocalApp.current
    val scope = rememberCoroutineScope()
    val stored by app.repo.settings.collectAsStateWithLifecycle<SettingsEntity?>(initialValue = null)
    stored?.let { s -> HelpSheet(h.help, s, { n -> scope.launch { app.repo.saveSettings(n) } }) { h.help = false } }
    NameSheet(h.wanted != null, { h.wanted = null }) {
        val f = h.wanted
        h.wanted = null
        f?.invoke()
    }
}

/** The game: with a friend, with bots, and the daily practice. */
@Composable
fun HomeTab(sheets: HomeSheets, onOpen: (String) -> Unit, modifier: Modifier = Modifier) {
    val app = LocalApp.current
    val l = look
    val online by app.hub.state.collectAsStateWithLifecycle()
    val stored by app.repo.settings.collectAsStateWithLifecycle<SettingsEntity?>(initialValue = null)
    val scope = rememberCoroutineScope()
    val options by app.prefs.options.collectAsStateWithLifecycle()
    val host = {
        val t = app.prefs.now.table
        app.hub.host(if (t == 3) 4 else t + 2, t == 3)
        onOpen(Routes.ONLINE)
    }
    fun named(f: () -> Unit) {
        if (app.prefs.now.name.isEmpty()) sheets.wanted = f else f()
    }
    Box(modifier) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(Modifier.fillMaxWidth().heightIn(min = 60.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.brand), Modifier.weight(1f), l.anorText, style = Words.hero)
                RoundIcon(R.drawable.ic_question, stringResource(R.string.rules_title), { onOpen(Routes.RULES) })
                RoundIcon(R.drawable.ic_gear, stringResource(R.string.settings_title), { onOpen(Routes.SETTINGS) }, Modifier.offset(x = 8.dp))
            }
            UpdateBanner()
            FriendPanel(online?.takeIf { it.stage != Stage.LEFT }, options.table, { t -> app.prefs.change { it.copy(table = t) } }, { onOpen(Routes.ONLINE) }, { named(host) }) { named { onOpen(Routes.JOIN) } }
            val s = stored
            val left by app.games.all.collectAsStateWithLifecycle()
            if (s != null) BotPanel(s, left[SavedGames.FREE], { n -> scope.launch { app.repo.saveSettings(n) } }, { sheets.help = true }, { onOpen(Routes.FREE) }) {
                app.games.drop(SavedGames.FREE)
                onOpen(Routes.FREE)
            }
            Slip(onClick = { onOpen(Routes.DAILY) }) {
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
    }
}

/** Piece of the table with cards on it: the way to a friend. */
@Composable
private fun FriendPanel(game: OnlineState?, table: Int, onTable: (Int) -> Unit, onOpen: () -> Unit, onHost: () -> Unit, onJoin: () -> Unit) {
    Column(Modifier.fillMaxWidth().clip(Corners.medium).velvet()) {
        // a low screen shows the buttons instead of the cards
        val low = LocalConfiguration.current.screenHeightDp < 680
        Box(Modifier.fillMaxWidth().height(if (low) 52.dp else 104.dp).clipToBounds(), contentAlignment = Alignment.TopCenter) { Fan(if (low) 58.dp else 84.dp) }
        Column(Modifier.fillMaxWidth().background(Velvet.deep).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (game == null) {
                Text(stringResource(R.string.friend_title), color = Velvet.text, style = Words.title)
                Choice(modes(), table, onTable, velvet = true)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    BigButton(stringResource(R.string.friend_host), onHost, Modifier.weight(1f), Tone.SAFFRON)
                    BigButton(stringResource(R.string.friend_join), onJoin, Modifier.weight(1f), Tone.VELVET)
                }
            } else {
                val waiting = game.stage == Stage.WAITING || game.stage == Stage.JOINING || game.stage == Stage.LOBBY
                val free = game.players.count { it.empty }
                Text(if (waiting) stringResource(R.string.card_code, spaced(game.code)) else stringResource(R.string.card_game, game.friends.joinToString(", ") { it.name }), color = Velvet.text, style = Words.title)
                Text(
                    when {
                        waiting && game.players.size > 2 -> stringResource(R.string.seat_free, free)
                        waiting -> stringResource(R.string.wait_friend)
                        game.view?.myTurn == true && game.stage == Stage.PLAYING -> stringResource(R.string.note_turn)
                        game.totals.size == 2 -> stringResource(R.string.card_score, game.totals[0], game.totals[1])
                        else -> stringResource(R.string.card_mine, game.totals[0])
                    },
                    color = Velvet.textSoft, style = Words.body,
                )
                BigButton(stringResource(R.string.go_on), onOpen, Modifier.fillMaxWidth(), Tone.SAFFRON)
            }
        }
    }
}

/** Five cards that open like a fan when the page appears. */
@Composable
private fun Fan(size: Dp) {
    val open = remember { androidx.compose.animation.core.Animatable(0f) }
    LaunchedEffect(Unit) { open.animateTo(1f, androidx.compose.animation.core.spring(0.62f, 90f)) }
    val cards = remember { intArrayOf(Cards.card(1, 5), Cards.card(0, Cards.ACE), Cards.card(3, 6), Cards.card(2, Cards.TEN), Cards.card(3, Cards.JACK)) }
    Box(Modifier.offset(y = size * 0.24f)) {
        for (i in cards.indices) CardPicture(cards[i], size, Modifier.graphicsLayer {
            val k = (i - 2) * open.value
            translationX = k * size.toPx() * 0.6f
            translationY = k * k * size.toPx() * 0.06f
            rotationZ = k * 9f
        })
    }
}

@Composable
private fun modes() = listOf(R.string.mode_2, R.string.mode_3, R.string.mode_4, R.string.mode_team).map { stringResource(it) }

@Composable
private fun BotPanel(s: SettingsEntity, left: SavedGame?, onChange: (SettingsEntity) -> Unit, onHelp: () -> Unit, onContinue: () -> Unit, onPlay: () -> Unit) {
    fun mode(players: Int, teams: Boolean) = if (players == 4 && teams) 3 else players.coerceIn(2, 4) - 2
    val mode = mode(s.players, s.teams)
    val l = look
    Slip {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Head(stringResource(R.string.bots_title))
            if (left != null) {
                Text(stringResource(R.string.saved_game, modes()[mode(left.players, left.teams)], left.round), color = l.inkSoft)
                BigButton(stringResource(R.string.continue_game), onContinue, Modifier.fillMaxWidth(), icon = R.drawable.ic_play)
                Divider(Modifier.padding(vertical = 4.dp))
            }
            Choice(modes(), mode, { onChange(s.copy(players = if (it == 3) 4 else it + 2, teams = it == 3)) })
            Choice(listOf(R.string.bot_easy, R.string.bot_medium, R.string.bot_strong).map { stringResource(it) }, s.botLevel.coerceIn(0, 2), { onChange(s.copy(botLevel = it)) })
            val on = listOf(s.showScore, s.showTracker, s.hints, s.feedback, s.quizRate > 0).count { it }
            LinkRow(stringResource(R.string.help_title), onHelp, icon = R.drawable.ic_sliders, value = if (on == 0) stringResource(R.string.help_none) else stringResource(R.string.help_some, on))
            if (left != null) BigButton(stringResource(R.string.new_game), onPlay, Modifier.fillMaxWidth(), Tone.SOFT)
            else BigButton(stringResource(R.string.play), onPlay, Modifier.fillMaxWidth(), icon = R.drawable.ic_play)
        }
    }
}

@Composable
private fun HelpSheet(open: Boolean, s: SettingsEntity, onChange: (SettingsEntity) -> Unit, onClose: () -> Unit) = BottomSheet(open, onClose) {
    Head(stringResource(R.string.help_title))
    Column {
        Toggle(stringResource(R.string.set_hints), s.hints, { onChange(s.copy(hints = it)) }, icon = R.drawable.ic_bulb)
        Toggle(stringResource(R.string.set_feedback), s.feedback, { onChange(s.copy(feedback = it)) }, icon = R.drawable.ic_check)
        Toggle(stringResource(R.string.set_score), s.showScore, { onChange(s.copy(showScore = it)) }, icon = R.drawable.ic_notebook)
        Toggle(stringResource(R.string.set_tracker), s.showTracker, { onChange(s.copy(showTracker = it)) }, icon = R.drawable.ic_eye)
        Toggle(stringResource(R.string.set_buried), s.buriedVisible, { onChange(s.copy(buriedVisible = it)) }, icon = R.drawable.ic_cards)
    }
    Text(stringResource(R.string.set_quiz), color = look.ink, style = Words.body)
    val rates = listOf(0, 20, 40)
    Choice(listOf(R.string.quiz_never, R.string.quiz_some, R.string.quiz_often).map { stringResource(it) }, rates.indexOf(s.quizRate).let { if (it < 0) 1 else it }, { onChange(s.copy(quizRate = rates[it])) })
    BigButton(stringResource(R.string.close), onClose, Modifier.fillMaxWidth())
}
