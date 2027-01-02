package uz.burkozel.pro.ui.play

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.delay
import uz.burkozel.engine.Move
import uz.burkozel.games.Board
import uz.burkozel.games.Durak
import uz.burkozel.games.Ishon
import uz.burkozel.games.Kind
import uz.burkozel.games.O108
import uz.burkozel.games.Pack
import uz.burkozel.games.Rules
import uz.burkozel.pro.R
import uz.burkozel.pro.ui.LocalApp
import uz.burkozel.pro.ui.board.BoardController
import uz.burkozel.pro.ui.board.BoardFeed
import uz.burkozel.pro.ui.board.BoardScene
import uz.burkozel.pro.ui.board.rememberBoard
import uz.burkozel.pro.ui.game.NoteBox
import uz.burkozel.pro.ui.game.Notice
import uz.burkozel.pro.ui.game.TableScreen
import uz.burkozel.pro.ui.look.Corners
import uz.burkozel.pro.ui.look.SuitSign
import uz.burkozel.pro.ui.look.Velvet
import uz.burkozel.pro.ui.look.Words
import uz.burkozel.pro.ui.look.look
import uz.burkozel.pro.ui.parts.BigButton
import uz.burkozel.pro.ui.parts.BottomSheet
import uz.burkozel.pro.ui.parts.Head
import uz.burkozel.pro.ui.parts.Labels
import uz.burkozel.pro.ui.parts.Line
import uz.burkozel.pro.ui.parts.Pic
import uz.burkozel.pro.ui.parts.RoundIcon
import uz.burkozel.pro.ui.parts.Side
import uz.burkozel.pro.ui.parts.Stars
import uz.burkozel.pro.ui.parts.Tone
import uz.burkozel.pro.ui.parts.Waiting
import uz.burkozel.pro.ui.parts.fitWidth
import uz.burkozel.pro.ui.parts.fmt1
import uz.burkozel.pro.ui.parts.rememberLabels
import uz.burkozel.pro.ui.table.Seat
import uz.burkozel.pro.ui.table.Snd

/** What the player has chosen with his finger, and what he is being asked. */
class Hand {
    var chosen by mutableLongStateOf(0L)
    /** The same move with different suits, values or targets: one of them has to be chosen. */
    var asking by mutableStateOf<List<Move>>(emptyList())
}

@Composable
fun PlayScreen(vm: PlayViewModel, onBack: () -> Unit) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    val app = LocalApp.current
    val b = ui.board ?: return
    val labels = rememberLabels(b.n)
    val names = List(b.n) { labels.player(it, b.teams) }
    val table = rememberBoard()
    val hand = remember { Hand() }
    DisposableEffect(Unit) {
        app.inGame = true
        onDispose { app.inGame = false }
    }
    val end = ui.end
    val showEnd = end != null && table.idle
    val rules = Rules(b.kind, b.n, b.teams, b.variant)
    fun go(m: Move) {
        if (!table.idle) return
        hand.chosen = 0L
        hand.asking = emptyList()
        vm.play(m)
    }
    TableScreen(
        sides = List(rules.sides) { i -> Side(labels.side(i, b.teams), ui.totals.getOrElse(i) { 0 } - if (end != null && !showEnd) end.gains[i] else 0) },
        limit = rules.limit, goat = false, onExit = onBack,
        actions = { if (ui.hints) RoundIcon(R.drawable.ic_bulb, stringResource(R.string.action_hint), vm::hint, tint = look.saffron, enabled = b.myTurn && table.idle && !ui.hintLoading) },
        controls = { BoardControls(b, names, hand, table.idle, if (ui.hintLoading) stringResource(R.string.hint_loading) else null, ui.thinking || ui.hintLoading, ::go) },
        over = {
            val r = ui.remark
            val before = ui.before
            Notice(r != null && end == null && ui.hint == null, Modifier.align(Alignment.TopCenter)) { if (r != null && before != null) Remark(r, before, labels, { if (table.idle) vm.undo() }, vm::closeRemark) }
            LaunchedEffect(r) {
                if (r != null) {
                    delay(if (r.loss <= 0.5) 1500 else if (r.canUndo) 7000 else 4000)
                    vm.closeRemark()
                }
            }
            val h = ui.hint
            Notice(h != null && b.myTurn, Modifier.align(Alignment.TopCenter)) {
                if (h != null) NoteBox(look.card, vm::closeHint) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                        Pic(R.drawable.ic_bulb, 24.dp, look.anorText)
                        Text(playText(b, h.move, labels), Modifier.weight(1f), look.ink, style = Words.name)
                    }
                    Text(why(b, h.move), color = look.ink, style = Words.small)
                }
            }
            Ask(b, hand, labels, ::go)
            BottomSheet(showEnd, null, paper = true, scrim = 0.25f) { if (end != null) End(end, b, rules, labels, vm::nextRound, vm::again, onBack) }
        },
    ) { m -> BoardTable(BoardFeed(ui.table, b, ui.events), table, labels, names.mapIndexed { i, x -> Seat(x, b.turn == i && !b.over, bot = true) }, hand, m, ui.hint?.move?.mask ?: 0L, ::go) }
    LaunchedEffect(showEnd) { if (showEnd) app.sounds.play(if (end.loser == 0) Snd.GOAT else if (end.winner == 0 || end.gains[0] == 0) Snd.WIN else Snd.PLACE) }
}

/** The table with the fingers on it. */
@Composable
fun BoardTable(feed: BoardFeed, c: BoardController, labels: Labels, seats: List<Seat>, hand: Hand, modifier: Modifier, highlight: Long, onMove: (Move) -> Unit, active: Boolean = true) {
    val app = LocalApp.current
    val b = feed.board
    val mine = b.myTurn && c.idle && active
    val chosen = if (mine) hand.chosen and (b.hand or b.table.filter { it.card >= 0 }.fold(0L) { a, s -> a or Pack.bit(s.card) }) else 0L
    BoardScene(
        feed, c, labels, seats, modifier, chosen, highlight, if (mine) Picks.usable(b) else null,
        onCard = if (!mine) null else ({ card ->
            val target = b.table.firstOrNull { it.card == card && it.layer == 0 }
            val beat = if (b.kind == Kind.DURAK && target != null) b.moves.firstOrNull { it.type == Durak.BEAT && it.mask == chosen && it.arg == target.slot } else null
            val single = Picks.ready(b, chosen).values.singleOrNull()?.singleOrNull()
            when {
                // the card I want to beat has been touched
                beat != null -> onMove(beat)
                // the second touch plays the card where nothing else can be meant
                Pack.has(chosen, card) && single != null && (b.kind == Kind.NINE || b.kind == Kind.O108) -> onMove(single)
                else -> {
                    app.sounds.play(Snd.PICK)
                    hand.chosen = Picks.tap(b, chosen, card)
                }
            }
        }),
    )
}

@Composable
fun BoardControls(b: Board, names: List<String>, hand: Hand, idle: Boolean, instead: String?, waiting: Boolean, onMove: (Move) -> Unit) {
    val turn = b.myTurn && idle
    val ready = Picks.ready(b, hand.chosen)
    val bare = Picks.bare(b)
    val usual = Picks.usual(b)
    Column(Modifier.fillMaxWidth().background(Velvet.base).padding(horizontal = 12.dp).padding(bottom = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(Modifier.fillMaxWidth().heightIn(min = 40.dp), contentAlignment = Alignment.Center) {
            AnimatedContent(instead ?: boardStatus(b, names), transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(90)) }, label = "status") { s ->
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(s, Modifier.weight(1f, fill = false), if (turn) Velvet.text else Velvet.textSoft, style = Words.strong, maxLines = 2, textAlign = TextAlign.Center)
                    if (waiting && s.isNotEmpty()) Waiting(Velvet.textSoft, size = 7.dp)
                }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val types = (if (ready.isEmpty()) listOfNotNull(usual) else ready.keys.sorted())
            for (t in types) BigButton(actionName(b, t), {
                val list = ready[t].orEmpty()
                // which of two attacking cards is beaten hardly matters: the stronger one first
                if (list.size == 1 || b.kind == Kind.DURAK && list.isNotEmpty()) onMove(list.maxByOrNull { m -> if (b.kind == Kind.DURAK) b.table.firstOrNull { it.slot == m.arg && it.layer == 0 }?.let { Pack.value(it.card) } ?: 0 else 0 } ?: list[0]) else hand.asking = list
            }, Modifier.weight(1f), Tone.SAFFRON, turn && ready[t] != null)
            if (b.myTurn) for (m in bare) BigButton(actionName(b, m.type), { onMove(m) }, Modifier.weight(1f), if (types.isEmpty()) Tone.SAFFRON else Tone.VELVET, turn)
            if (!b.myTurn && types.isEmpty()) BigButton(actionName(b, 0), {}, Modifier.weight(1f), Tone.SAFFRON, false)
        }
    }
}

/** Which suit after a dama, which name for the cards laid face down. */
@Composable
fun Ask(b: Board, hand: Hand, labels: Labels, onMove: (Move) -> Unit) {
    val list = hand.asking
    val l = look
    BottomSheet(list.isNotEmpty() && b.myTurn, { hand.asking = emptyList() }, scrim = 0.3f) {
        if (b.kind == Kind.O108) {
            Head(stringResource(R.string.ask_suit))
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp)) {
                for (m in list) {
                    val name = labels.suitName(m.arg - 1)
                    Column(
                        Modifier.weight(1f).clip(Corners.medium).background(Color.White).clickable(role = Role.Button) { onMove(m) }.semantics { contentDescription = name }.padding(vertical = 14.dp),
                        Arrangement.spacedBy(6.dp), Alignment.CenterHorizontally,
                    ) {
                        SuitSign(m.arg - 1, Modifier.size(40.dp))
                        Line(name, Words.tiny, Color(0xFF1C1B22))
                    }
                }
            }
        } else {
            Head(stringResource(R.string.ask_name, Pack.count(hand.chosen)))
            for (row in list.chunked(3)) Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp)) {
                for (m in row) {
                    val own = Pack.count(Pack.of(hand.chosen, m.arg)) == Pack.count(hand.chosen)
                    Box(
                        Modifier.weight(1f).heightIn(min = 56.dp).clip(Corners.medium).background(if (own) l.goodSoft else l.soft).clickable(role = Role.Button) { onMove(m) }, contentAlignment = Alignment.Center,
                    ) { Text(labels.value(m.arg), color = if (own) l.good else l.ink, style = Words.title) }
                }
                repeat(3 - row.size) { Box(Modifier.weight(1f)) }
            }
            Text(stringResource(R.string.ask_name_hint), color = l.inkSoft, style = Words.small)
        }
    }
}

@Composable
private fun Remark(r: PlayRemark, before: Board, labels: Labels, onUndo: () -> Unit, onClose: () -> Unit) {
    val l = look
    val level = if (r.loss <= 0.5) 0 else if (r.loss <= 1.5) 1 else 2
    NoteBox(if (level == 0) l.goodSoft else if (level == 1) l.saffronSoft else l.badSoft, onClose) {
        val c = if (level == 0) l.good else if (level == 1) l.ink else l.bad
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
            Pic(if (level == 2) R.drawable.ic_wrong else R.drawable.ic_check, 22.dp, c)
            Text(stringResource(when (level) { 0 -> R.string.fb_best; 1 -> R.string.rm_ok; else -> R.string.rm_bad }), color = c, style = Words.strong)
        }
        if (level > 0) {
            Text(stringResource(R.string.fb_better, playText(before, r.best, labels)), color = l.ink, style = Words.body)
            Text(why(before, r.best), color = l.ink, style = Words.small)
        }
        if (r.canUndo) BigButton(stringResource(R.string.undo), onUndo, Modifier.fillMaxWidth().padding(top = 6.dp), icon = R.drawable.ic_undo, height = 48.dp)
    }
}

/** The idea behind a move: one sentence that can be remembered for the next time. */
@Composable
fun why(b: Board, m: Move): String {
    val own = Pack.list(m.mask and b.hand)
    val c = own.firstOrNull() ?: -1
    return stringResource(
        when (b.kind) {
            Kind.DURAK -> when {
                m.type == Durak.TAKE -> R.string.why_durak_take
                m.type == Durak.SEND -> R.string.why_durak_push
                m.type == Durak.PASS -> R.string.why_durak_enough
                m.type == Durak.BEAT -> if (Pack.suit(c) == b.sign) R.string.why_durak_trump else R.string.why_durak_beat
                own.size > 1 -> R.string.why_durak_pair
                b.table.isEmpty() -> if (Pack.value(c) > 10 || Pack.suit(c) == b.sign) R.string.why_durak_strong else R.string.why_durak_low
                else -> R.string.why_durak_throw
            }
            Kind.O108 -> when {
                m.type != O108.PUT -> R.string.why_108_draw
                m.arg > 0 -> R.string.why_108_dama
                Pack.value(c) in 6..7 || c == O108.KING || Pack.value(c) == Pack.ACE -> R.string.why_108_attack
                Pack.value(c) == 8 -> R.string.why_108_eight
                else -> R.string.why_108_heavy
            }
            Kind.PIRRA -> when {
                m.type == uz.burkozel.games.Pirra.LAY -> R.string.why_pirra_lay
                m.mask and (Pack.bit(uz.burkozel.games.Pirra.TWO) or Pack.bit(uz.burkozel.games.Pirra.TEN)) != 0L -> R.string.why_pirra_gold
                Pack.ofSuit(m.mask, Pack.CHILLAK) != 0L -> R.string.why_pirra_chillak
                else -> R.string.why_pirra_many
            }
            Kind.ISHON -> when {
                m.type == Ishon.CALL -> R.string.why_ishon_call
                m.type == Ishon.BELIEVE -> R.string.why_ishon_believe
                own.all { Pack.value(it) == m.arg } -> R.string.why_ishon_true
                else -> R.string.why_ishon_lie
            }
            else -> if (m.mask == 0L) R.string.st_none else if (Pack.value(c) == 9) R.string.why_nine_nine else R.string.why_nine_open
        },
    )
}

/** The page of the notebook after a round. */
@Composable
private fun ColumnScope.End(e: PlayEnd, b: Board, rules: Rules, labels: Labels, onNext: () -> Unit, onAgain: () -> Unit, onBack: () -> Unit) {
    val l = look
    EndPage(b, rules, List(rules.sides) { labels.side(it, b.teams) }, e.round, e.gains, e.points, e.totals, e.loser, e.winner)
    if (e.stars >= 0) StepEnd(e.passed, e.stars)
    if (e.decisions > 0) Text(stringResource(R.string.play_stats, e.decisions, e.mistakes), Modifier.fillMaxWidth(), l.inkSoft, style = Words.small, textAlign = TextAlign.Center)
    if (e.done) {
        BigButton(stringResource(R.string.play_again), onAgain, Modifier.fillMaxWidth())
        BigButton(stringResource(R.string.end_home), onBack, Modifier.fillMaxWidth(), Tone.SOFT)
    } else BigButton(stringResource(R.string.next_round), onNext, Modifier.fillMaxWidth())
}

/** Result of a round, the same with bots and with friends. */
@Composable
fun ColumnScope.EndPage(b: Board, rules: Rules, sides: List<String>, round: Int, gains: List<Int>, points: List<Int>, totals: List<Int>, loser: Int, winner: Int) {
    val l = look
    val worst = gains.max()
    val title = when {
        loser >= 0 && rules.sides == 2 || winner == 0 -> if (winner == 0) stringResource(if (b.teams) R.string.pl_win_team else R.string.pl_win) else stringResource(R.string.pl_lose, sides[winner])
        loser == 0 && !rules.good -> stringResource(R.string.pl_last)
        winner > 0 -> stringResource(R.string.pl_lose, sides[winner])
        b.kind == Kind.DURAK -> if (worst == 0) stringResource(R.string.end_even) else if (gains[0] == 1) stringResource(R.string.pl_durak_me) else stringResource(R.string.pl_durak, sides[gains.indexOf(1)])
        rules.good -> if (gains[0] == worst) stringResource(R.string.end_mine) else stringResource(R.string.end_his, sides[gains.indexOf(worst)])
        gains[0] == gains.min() -> stringResource(R.string.end_mine)
        else -> stringResource(R.string.end_his, sides[gains.indexOf(gains.min())])
    }
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(stringResource(R.string.round_n, round), color = l.inkSoft, style = Words.small)
        Text(title, color = l.ink, style = Words.title, textAlign = TextAlign.Center)
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        sides.forEachIndexed { i, s ->
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                Line(s, Words.strong, l.ink)
                Text(if (gains[i] > 0) "+${gains[i]}" else gains[i].toString().replace('-', '−'), color = l.pen, style = Words.pen.copy(fontSize = Words.hero.fontSize * 1.25f, lineHeight = Words.hero.lineHeight * 1.2f))
                Row(Modifier.fitWidth()) { Text(stringResource(R.string.of_limit, totals[i], rules.limit), color = l.ink, style = Words.name) }
                if (b.kind != Kind.O108 && b.kind != Kind.NINE) Line(stringResource(R.string.cards_n, points[i]), Words.tiny, l.inkSoft)
            }
        }
    }
    // where the points of Pirra come from
    val parts = b.info.drop(b.n + 1)
    if (b.kind == Kind.PIRRA && parts.size == rules.sides * 5) {
        val what = listOf(R.string.part_cards, R.string.part_chillak, R.string.part_two, R.string.part_ten, R.string.part_clean)
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            for (k in what.indices) {
                if ((0 until rules.sides).all { parts[it * 5 + k] == 0 }) continue
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(what[k]), Modifier.weight(1f), l.ink, style = Words.small)
                    for (i in 0 until rules.sides) Text(parts[i * 5 + k].let { if (it == 0) "·" else "+$it" }, Modifier.padding(start = 6.dp).size(44.dp, 20.dp), if (i == 0) l.pen else l.inkSoft, style = Words.strong, textAlign = TextAlign.Center)
                }
            }
        }
    }
}

@Composable
fun StepEnd(passed: Boolean, stars: Int) = Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(4.dp), Alignment.CenterHorizontally) {
    if (passed) Stars(stars, 36.dp)
    Text(stringResource(if (passed) R.string.step_passed else R.string.step_failed), color = if (passed) look.good else look.bad, style = Words.name, textAlign = TextAlign.Center)
}
