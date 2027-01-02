package uz.burkozel.pro.ui.online

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import uz.burkozel.engine.Cards
import uz.burkozel.engine.Move
import uz.burkozel.games.Kind
import uz.burkozel.pro.ui.board.BoardFeed
import uz.burkozel.pro.ui.board.rememberBoard
import uz.burkozel.pro.ui.play.Ask
import uz.burkozel.pro.ui.play.BoardControls
import uz.burkozel.pro.ui.play.BoardTable
import uz.burkozel.pro.ui.play.EndPage
import uz.burkozel.pro.ui.play.Hand
import uz.burkozel.pro.ui.table.velvet
import uz.burkozel.online.OnlineState
import uz.burkozel.online.Player
import uz.burkozel.online.Stage
import uz.burkozel.pro.R
import uz.burkozel.pro.ui.LocalApp
import uz.burkozel.pro.ui.game.Controls
import uz.burkozel.pro.ui.game.Moves
import uz.burkozel.pro.ui.game.TableScreen
import uz.burkozel.pro.ui.look.CardInk
import uz.burkozel.pro.ui.look.Corners
import uz.burkozel.pro.ui.look.Velvet
import uz.burkozel.pro.ui.look.Words
import uz.burkozel.pro.ui.look.look
import uz.burkozel.pro.ui.parts.BigButton
import uz.burkozel.pro.ui.parts.BottomSheet
import uz.burkozel.pro.ui.parts.Head
import uz.burkozel.pro.ui.parts.Pic
import uz.burkozel.pro.ui.parts.QuickWords
import uz.burkozel.pro.ui.parts.RoundIcon
import uz.burkozel.pro.ui.parts.RoundPage
import uz.burkozel.pro.ui.parts.Side
import uz.burkozel.pro.ui.parts.Tag
import uz.burkozel.pro.ui.parts.Tone
import uz.burkozel.pro.ui.parts.Waiting
import uz.burkozel.pro.ui.parts.rememberLabels
import uz.burkozel.pro.ui.table.Seat
import uz.burkozel.pro.ui.table.Snd
import uz.burkozel.pro.ui.table.TableFeed
import uz.burkozel.pro.ui.table.TableScene
import uz.burkozel.pro.ui.table.rememberTable

/** The game with friends. Nothing on this page helps to play. */
@Composable
internal fun OnlineTable(s: OnlineState, links: Int, onLeave: () -> Unit) {
    val app = LocalApp.current
    val hub = app.hub
    val n = s.players.size.coerceAtLeast(2)
    val labels = rememberLabels(n)
    val table = rememberTable()
    val board = rememberBoard()
    val hand = remember { Hand() }
    val v = s.view
    val b = s.board
    val idle = if (b != null) board.idle else table.idle
    val me = labels.player(0, false)
    val someone = stringResource(R.string.friend)
    val names = List(n) { if (it == 0) me else s.players.getOrNull(it)?.name?.ifEmpty { null } ?: someone }
    val sides = if (s.teams) listOf(labels.side(0, true), labels.side(1, true)) else names
    var picked by rememberSaveable { mutableLongStateOf(0L) }
    var leaving by rememberSaveable { mutableStateOf(false) }
    var talking by rememberSaveable { mutableStateOf(false) }
    val selected = if (v == null) 0L else picked and v.hand
    val end = s.result
    val over = (s.stage == Stage.ROUND_END || s.stage == Stage.GAME_END) && end != null
    val showEnd = over && idle
    val myTurn = s.stage == Stage.PLAYING && s.look?.myTurn == true && idle && !s.sending
    BackHandler { leaving = true }
    LaunchedEffect(myTurn, v?.trickNo ?: s.events.lastOrNull()?.id) { if (myTurn) app.sounds.play(Snd.TURN) }
    LaunchedEffect(showEnd) { if (showEnd) app.sounds.play(if (end.kozel >= 0) Snd.GOAT else if (end.penalties[0] == 0) Snd.WIN else Snd.PLACE) }

    fun move(type: Int, mask: Long = 0L) {
        if (!myTurn) return
        hub.play(Move(type, mask))
        picked = 0L
    }

    fun go(m: Move) {
        if (!myTurn) return
        hub.play(m)
        hand.chosen = 0L
        hand.asking = emptyList()
    }

    TableScreen(
        limit = s.rules.limit, goat = s.rules.kind == Kind.BURKOZEL,
        sides = sides.mapIndexed { i, name -> Side(name, s.totals.getOrElse(i) { 0 } - if (over && !showEnd) end.penalties[i] else 0) },
        onExit = { leaving = true },
        actions = { RoundIcon(R.drawable.ic_smile, stringResource(R.string.talk), { talking = true }, tint = Velvet.text) },
        controls = {
            if (s.rules.kind != Kind.BURKOZEL) {
                if (b != null) BoardControls(b, names, hand, myTurn, if (s.stage != Stage.PLAYING) "" else if (s.sending) stringResource(R.string.status_sending) else null, s.sending || !b.myTurn, ::go)
                return@TableScreen
            }
            val status = when {
                v == null || v.over || s.stage != Stage.PLAYING -> ""
                s.sending -> stringResource(R.string.status_sending)
                !v.myTurn -> stringResource(R.string.status_thinking, names[v.turn])
                v.trickActive && !v.mayThrow() -> stringResource(R.string.status_must, v.k)
                v.trickActive && !v.canBeat() -> stringResource(R.string.status_cannot, v.k)
                v.trickActive -> if (v.k == 1) stringResource(R.string.status_answer_one) else stringResource(R.string.status_answer, v.k)
                else -> stringResource(R.string.status_lead)
            }
            Controls(
                Moves(
                    myTurn, v != null && v.trickActive && v.myTurn, v?.canLead(selected) == true, v?.canAnswer(selected, true) == true, v?.canAnswer(selected, false) == true,
                    v?.canSwap() == true, v?.canBura() == true, v != null && v.trickActive && v.myTurn && !v.mayThrow(), v != null && v.trickActive && v.teams && v.best % 2 == 0 && v.canBeat(),
                ),
                status, s.sending || v != null && !v.myTurn,
                { move(Move.LEAD, selected) }, { move(Move.UP, selected) }, { move(Move.DOWN, selected) }, { move(Move.SWAP) }, { move(Move.BURA) },
            )
        },
        over = {
            Trouble(s, links)
            for (p in 1 until s.players.size) key(p, s.players[p].name) {
                Bubble(s.players[p], if (n == 2 || p == 1) Alignment.TopStart else if (p == n - 1) Alignment.TopEnd else Alignment.TopCenter, if (n == 2) 122.dp else 168.dp)
            }
            BottomSheet(showEnd, null, paper = true, scrim = 0.25f) { if (end != null) OnlineEnd(s, names, sides) { hub.ready() } }
            if (b != null) Ask(b, hand, labels, ::go)
            BottomSheet(talking, { talking = false }) {
                Head(stringResource(R.string.talk))
                QuickWords(stringArrayResource(R.array.quick_words).toList()) {
                    hub.react(it)
                    talking = false
                }
            }
            BottomSheet(leaving && s.stage != Stage.LEFT, { leaving = false }) {
                Head(stringResource(R.string.leave_title))
                Text(
                    when {
                        n == 2 || s.friends.size < 2 && s.host -> stringResource(R.string.leave_online, s.friends.firstOrNull()?.name ?: names[1])
                        s.host -> stringResource(R.string.leave_host)
                        else -> stringResource(R.string.leave_guest)
                    }, color = look.inkSoft,
                )
                BigButton(stringResource(R.string.leave_stay), { leaving = false }, Modifier.fillMaxWidth())
                BigButton(stringResource(R.string.leave_go), onLeave, Modifier.fillMaxWidth(), Tone.SOFT)
            }
            BottomSheet(s.stage == Stage.LEFT, null) {
                Head(stringResource(R.string.left_title, s.gone.ifEmpty { someone }))
                Text(stringResource(R.string.left_text), color = look.inkSoft)
                BigButton(stringResource(R.string.end_home), onLeave, Modifier.fillMaxWidth())
            }
        },
    ) { m ->
        Box(m) {
            if (s.rules.kind != Kind.BURKOZEL) {
                if (b != null) BoardTable(
                    BoardFeed(hub.key, b, s.events), board, labels,
                    List(n) { i -> s.players.getOrNull(i).let { Seat(names[i], b.turn == i && !b.over, it?.online == false, it?.bot == true) } },
                    hand, Modifier.fillMaxSize(), 0L, ::go, active = myTurn,
                ) else Box(Modifier.fillMaxSize().velvet())
            } else TableScene(
                if (v == null) null else TableFeed(hub.key, v, s.events), table, labels,
                List(n) { i -> s.players.getOrNull(i).let { Seat(names[i], v != null && v.turn == i && !v.over, it?.online == false, n > 2 && it?.bot == true) } },
                Modifier.fillMaxSize(), selected,
                onCard = if (myTurn) ({ c -> app.sounds.play(Snd.PICK); picked = selected xor Cards.bit(c) }) else null,
            )
            if (s.stage == Stage.SHUFFLING) Column(Modifier.align(Alignment.Center), Arrangement.spacedBy(26.dp), Alignment.CenterHorizontally) {
                Shuffle()
                Text(stringResource(R.string.shuffling), color = Velvet.text, style = Words.strong)
            }
        }
    }
}

/** Says why nothing is happening; appears only when something is wrong for longer than a moment. */
@Composable
private fun BoxScope.Trouble(s: OnlineState, links: Int) {
    val v = s.look
    // at a bigger table only the one everybody is waiting for matters
    val who = when {
        s.players.size == 2 -> s.friend
        s.stage == Stage.PLAYING && v != null -> s.players.getOrNull(v.turn)?.takeIf { v.turn != 0 && !it.bot }
        else -> s.friends.firstOrNull { !it.online && !it.ready }
    }
    val text = when {
        s.stage == Stage.LEFT -> ""
        links == 0 -> stringResource(R.string.trouble_net)
        who == null -> ""
        !who.online -> stringResource(R.string.trouble_friend, who.name)
        who.away -> stringResource(R.string.trouble_away, who.name)
        else -> ""
    }
    var shown by remember { mutableStateOf("") }
    LaunchedEffect(text) {
        if (text.isNotEmpty()) delay(1500)
        shown = text
    }
    var last by remember { mutableStateOf("") }
    if (shown.isNotEmpty()) last = shown
    AnimatedVisibility(shown.isNotEmpty(), Modifier.align(Alignment.TopCenter).windowInsetsPadding(WindowInsets.statusBars).padding(top = 70.dp), enter = fadeIn() + scaleIn(initialScale = 0.9f), exit = fadeOut()) {
        Row(Modifier.padding(horizontal = 16.dp).clip(Corners.medium).background(look.card).padding(horizontal = 14.dp, vertical = 10.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
            Pic(R.drawable.ic_offline, 22.dp, look.bad)
            Text(last, Modifier.weight(1f, fill = false), look.ink, style = Words.strong)
            Waiting(look.inkSoft, size = 7.dp)
        }
    }
}

/** A quick word of a friend, next to his cards. */
@Composable
private fun BoxScope.Bubble(p: Player, at: Alignment, top: Dp) {
    val app = LocalApp.current
    val words = stringArrayResource(R.array.quick_words)
    var seen by rememberSaveable { mutableIntStateOf(p.reactId) }
    var open by remember { mutableStateOf(false) }
    LaunchedEffect(p.reactId) {
        if (p.reactId == seen) return@LaunchedEffect
        seen = p.reactId
        open = true
        app.sounds.play(Snd.REACT)
        delay(3200)
        open = false
    }
    AnimatedVisibility(
        open, Modifier.align(at).windowInsetsPadding(WindowInsets.statusBars).padding(top = top, start = 14.dp, end = 14.dp),
        enter = scaleIn(spring(0.5f, 500f), 0.3f) + fadeIn(), exit = scaleOut(tween(150), 0.7f) + fadeOut(tween(150)),
    ) {
        val shape = if (at == Alignment.TopEnd) RoundedCornerShape(18.dp, 4.dp, 18.dp, 18.dp) else RoundedCornerShape(4.dp, 18.dp, 18.dp, 18.dp)
        Text(words.getOrElse(p.react) { "" }, Modifier.background(Color.White, shape).padding(horizontal = 16.dp, vertical = 10.dp), CardInk, style = Words.head)
    }
}

@Composable
private fun ColumnScope.OnlineEnd(s: OnlineState, names: List<String>, sides: List<String>, onReady: () -> Unit) {
    val r = s.result ?: return
    val l = look
    val done = s.stage == Stage.GAME_END
    val best = r.penalties.indices.filter { r.penalties[it] == 0 }
    val b = s.board
    if (b != null) EndPage(b, s.rules, sides, s.round, r.penalties, r.points, s.totals, r.kozel, if (done) s.rules.winner(s.totals.toIntArray()) else -1)
    else RoundPage(
        stringResource(R.string.round_n, s.round),
        when {
            r.kozel == 0 && !s.teams -> stringResource(R.string.end_me_kozel)
            r.kozel >= 0 -> stringResource(R.string.end_kozel, sides[r.kozel])
            best.size == sides.size -> stringResource(R.string.end_even)
            best.size == 1 && best[0] == 0 -> stringResource(R.string.end_mine)
            best.size == 1 -> stringResource(R.string.end_his, sides[best[0]])
            else -> stringResource(R.string.end_round)
        },
        sides.mapIndexed { i, name -> Side(name, s.totals[i], r.points[i], r.penalties[i]) },
        if (r.bura >= 0) stringResource(R.string.end_bura, names[r.bura]) else "",
    )
    if (done) Text(
        if (sides.size == 2) stringResource(R.string.games_score, s.goats[1], s.goats[0])
        else {
            val count = sides.indices.filter { s.goats[it] > 0 }.map { stringResource(R.string.name_count, sides[it], s.goats[it]) }
            stringResource(if (b == null) R.string.goats_were else R.string.losers_were, count.joinToString(", "))
        },
        Modifier.fillMaxWidth(), l.ink, style = Words.head, textAlign = TextAlign.Center,
    )
    if (r.fair != null) Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        if (r.fair == true) Tag(stringResource(R.string.fair_yes), l.goodSoft, l.good, icon = R.drawable.ic_shield) else Tag(stringResource(R.string.fair_no), l.badSoft, l.bad, icon = R.drawable.ic_warning)
    }
    val ready = s.friends.filter { it.ready }.joinToString(", ") { it.name }
    if (ready.isNotEmpty() && !s.meReady) Text(stringResource(R.string.friend_ready, ready), Modifier.fillMaxWidth(), l.inkSoft, style = Words.small, textAlign = TextAlign.Center)
    if (s.meReady) Row(Modifier.fillMaxWidth().heightIn(min = 56.dp), Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally), Alignment.CenterVertically) {
        val late = s.friends.filter { !it.ready }.joinToString(", ") { it.name }
        Text(stringResource(R.string.wait_ready, late.ifEmpty { names[1] }), Modifier.weight(1f, fill = false), l.ink, style = Words.strong)
        Waiting(l.anorText)
    } else BigButton(stringResource(if (done) R.string.play_again else R.string.next_round), onReady, Modifier.fillMaxWidth())
}
