package uz.burkozel.pro.ui.online

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import uz.burkozel.engine.Cards
import uz.burkozel.engine.Move
import uz.burkozel.online.OnlineState
import uz.burkozel.online.Room
import uz.burkozel.online.Stage
import uz.burkozel.pro.R
import uz.burkozel.pro.data.APK_TYPE
import uz.burkozel.pro.data.appFile
import uz.burkozel.pro.online.spaced
import uz.burkozel.pro.ui.LocalApp
import uz.burkozel.pro.ui.game.Controls
import uz.burkozel.pro.ui.game.Moves
import uz.burkozel.pro.ui.game.TableScreen
import uz.burkozel.pro.ui.look.CardPicture
import uz.burkozel.pro.ui.look.Corners
import uz.burkozel.pro.ui.look.Velvet
import uz.burkozel.pro.ui.look.Words
import uz.burkozel.pro.ui.look.look
import uz.burkozel.pro.ui.parts.BigButton
import uz.burkozel.pro.ui.parts.BottomSheet
import uz.burkozel.pro.ui.parts.Head
import uz.burkozel.pro.ui.parts.Keypad
import uz.burkozel.pro.ui.parts.Line
import uz.burkozel.pro.ui.parts.Page
import uz.burkozel.pro.ui.parts.Pic
import uz.burkozel.pro.ui.parts.QuickWords
import uz.burkozel.pro.ui.parts.RoundIcon
import uz.burkozel.pro.ui.parts.RoundPage
import uz.burkozel.pro.ui.parts.Scroll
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
import uz.burkozel.pro.ui.table.velvet

/** Asks for the name once; [onDone] is called after it has been stored. */
@Composable
fun NameSheet(open: Boolean, onClose: () -> Unit, onDone: () -> Unit) {
    val app = LocalApp.current
    val l = look
    var name by rememberSaveable(open) { mutableStateOf(app.prefs.now.name) }
    val ok = name.isNotBlank()
    fun save() {
        if (!ok) return
        app.prefs.change { it.copy(name = name.trim()) }
        onDone()
    }
    BottomSheet(open, onClose) {
        val focus = remember { FocusRequester() }
        LaunchedEffect(Unit) { focus.requestFocus() }
        Head(stringResource(R.string.name_title))
        BasicTextField(
            name, { name = it.take(16) }, Modifier.fillMaxWidth().focusRequester(focus), textStyle = Words.head.copy(color = l.ink), singleLine = true, cursorBrush = SolidColor(l.anorText),
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Done), keyboardActions = KeyboardActions(onDone = { save() }),
            decorationBox = { field ->
                Box(Modifier.heightIn(min = 58.dp).clip(Corners.medium).background(l.soft).border(1.5.dp, l.anorText, Corners.medium).padding(horizontal = 16.dp, vertical = 14.dp), contentAlignment = Alignment.CenterStart) {
                    if (name.isEmpty()) Text(stringResource(R.string.name_hint), color = l.inkSoft, style = Words.head)
                    field()
                }
            },
        )
        BigButton(stringResource(R.string.save), { save() }, Modifier.fillMaxWidth(), enabled = ok)
    }
}

/** Sends the application itself as a file: a friend needs no address and no account for it. */
@Composable
fun rememberSendApp(): () -> Unit {
    val app = LocalApp.current
    val context = LocalContext.current
    val title = stringResource(R.string.send_app)
    val failed = stringResource(R.string.send_app_failed)
    return {
        app.scope.launch {
            val uri = appFile(context)
            if (uri == null) Toast.makeText(context, failed, Toast.LENGTH_LONG).show() else {
                app.sharing = true
                val send = Intent(Intent.ACTION_SEND).setType(APK_TYPE).putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                send.clipData = ClipData.newRawUri(null, uri)
                context.startActivity(Intent.createChooser(send, title))
            }
        }
    }
}

/** Digits of the code, each on a card of its own. */
@Composable
fun CodeCards(code: String, modifier: Modifier = Modifier) {
    val l = look
    val say = stringResource(R.string.code_say, code.toList().joinToString(" "))
    Row(modifier.fillMaxWidth().semantics(mergeDescendants = true) { contentDescription = say }, horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally)) {
        for (i in 0 until Room.DIGITS) {
            val d = code.getOrNull(i)
            val shape = RoundedCornerShape(8.dp)
            Box(
                Modifier.weight(1f, fill = false).padding(start = if (i == 3) 8.dp else 0.dp).widthIn(max = 54.dp).fillMaxWidth().height(70.dp).clip(shape)
                    .background(if (d == null) l.soft else Color.White).border(if (d == null) 1.5.dp else 1.dp, if (d == null) l.line else Color(0xFFCDBFC4), shape),
                contentAlignment = Alignment.Center,
            ) { if (d != null) Line(d.toString(), Words.hero, if (i % 2 == 0) uz.burkozel.pro.ui.look.CardRed else uz.burkozel.pro.ui.look.CardInk) }
        }
    }
}

/** The guest writes the code he has received. */
@Composable
fun JoinScreen(onBack: () -> Unit, onCode: (String) -> Unit) {
    val context = LocalContext.current
    val l = look
    var code by rememberSaveable { mutableStateOf("") }
    var nothing by rememberSaveable { mutableStateOf(false) }
    Page(stringResource(R.string.join_title), onBack) {
        Column(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 16.dp), Arrangement.spacedBy(16.dp, Alignment.CenterVertically), Alignment.CenterHorizontally) {
            Text(stringResource(R.string.join_text), color = l.inkSoft, textAlign = TextAlign.Center)
            CodeCards(code)
            BigButton(stringResource(R.string.paste), {
                val text = context.getSystemService(ClipboardManager::class.java)?.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(context)?.toString() ?: ""
                val found = Room.findCode(text)
                if (found == null) nothing = true else {
                    nothing = false
                    code = found
                }
            }, tone = Tone.SOFT, icon = R.drawable.ic_paste, height = 48.dp)
            if (nothing) Text(stringResource(R.string.paste_nothing), color = l.bad, style = Words.small, textAlign = TextAlign.Center)
        }
        Column(Modifier.padding(horizontal = 16.dp).padding(bottom = 14.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
            Keypad(code, Room.DIGITS, { code = it }, stringResource(R.string.join_go), showValue = false) { onCode(code) }
        }
    }
}

/** Everything after a code exists: waiting, the table, the end. */
@Composable
fun OnlineScreen(onHome: () -> Unit, onOtherCode: () -> Unit) {
    val app = LocalApp.current
    val hub = app.hub
    val state by hub.state.collectAsStateWithLifecycle()
    val opening by hub.opening.collectAsStateWithLifecycle()
    val links by hub.links.collectAsStateWithLifecycle()
    // the last picture stays while the screen is closing
    var shown by remember { mutableStateOf(state) }
    if (state != null) shown = state
    val s = shown
    var closing by remember { mutableStateOf(false) }
    LaunchedEffect(state == null, opening) { if (state == null && !opening && !closing) onHome() }
    fun leave(then: () -> Unit) {
        closing = true
        hub.leave()
        then()
    }
    when {
        s == null -> Message(R.string.wait_title, "", onHome, null)
        s.stage == Stage.WAITING -> HostWaiting(s, links, onHome) { leave(onHome) }
        s.stage == Stage.JOINING -> Joining(s, links, { leave(onHome) }) { leave(onOtherCode) }
        s.stage == Stage.BUSY -> Message(R.string.busy_title, stringResource(R.string.busy_text), { leave(onHome) }, R.string.other_code) { leave(onOtherCode) }
        s.stage == Stage.VERSION -> Message(R.string.version_title, stringResource(R.string.version_text), { leave(onHome) }, null)
        else -> OnlineTable(s, links) { leave(onHome) }
    }
}

@Composable
private fun Message(title: Int, text: String, onBack: () -> Unit, button: Int?, onButton: () -> Unit = {}) {
    Page("", onBack) {
        Column(Modifier.weight(1f).fillMaxWidth().padding(24.dp), Arrangement.spacedBy(14.dp, Alignment.CenterVertically), Alignment.CenterHorizontally) {
            Text(stringResource(title), color = look.ink, style = Words.title, textAlign = TextAlign.Center)
            if (text.isEmpty()) Waiting(look.anorText, size = 12.dp) else Text(text, color = look.inkSoft, textAlign = TextAlign.Center)
        }
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (button != null) BigButton(stringResource(button), onButton, Modifier.fillMaxWidth())
            BigButton(stringResource(R.string.end_home), onBack, Modifier.fillMaxWidth(), Tone.SOFT)
        }
    }
}

/** What the connection is doing, for the pages without a table. */
@Composable
private fun LinkState(links: Int, text: String) = Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
    if (links == 0) Pic(R.drawable.ic_offline, 22.dp, look.bad)
    Text(if (links == 0) stringResource(R.string.connecting) else text, color = if (links == 0) look.bad else look.ink, style = Words.strong)
    Waiting(if (links == 0) look.bad else look.anorText)
}

@Composable
private fun HostWaiting(s: OnlineState, links: Int, onBack: () -> Unit, onCancel: () -> Unit) {
    val context = LocalContext.current
    val l = look
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    var asked by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        // the notification tells that the friend has come while the player is in the messenger
        if (!asked && Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            asked = true
            ask.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
    BackHandler(onBack = onBack)
    val message = stringResource(R.string.share_text, spaced(s.code))
    val chooser = stringResource(R.string.share)
    var copied by remember { mutableStateOf(false) }
    Page(stringResource(R.string.wait_title), onBack) {
        Scroll(18.dp) {
            Text(stringResource(R.string.wait_text), color = l.inkSoft)
            CodeCards(s.code)
            BigButton(stringResource(R.string.share), {
                context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, message), chooser))
            }, Modifier.fillMaxWidth(), icon = R.drawable.ic_share)
            BigButton(stringResource(if (copied) R.string.copied else R.string.copy_code), {
                context.getSystemService(ClipboardManager::class.java)?.setPrimaryClip(ClipData.newPlainText("Burkozel", spaced(s.code)))
                copied = true
            }, Modifier.fillMaxWidth(), Tone.SOFT, icon = if (copied) R.drawable.ic_check else R.drawable.ic_copy)
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { LinkState(links, stringResource(R.string.wait_friend)) }
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.no_app), color = l.inkSoft)
                BigButton(stringResource(R.string.send_app), rememberSendApp(), Modifier.fillMaxWidth(), Tone.SOFT, icon = R.drawable.ic_share)
            }
            Box(Modifier.fillMaxWidth().height(200.dp).clip(Corners.medium).velvet(), contentAlignment = Alignment.Center) { Shuffle() }
        }
        BigButton(stringResource(R.string.cancel), onCancel, Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 14.dp), Tone.SOFT)
    }
}

@Composable
private fun Joining(s: OnlineState, links: Int, onBack: () -> Unit, onOther: () -> Unit) {
    var late by remember { mutableStateOf(false) }
    LaunchedEffect(links > 0) {
        late = false
        if (links > 0) {
            delay(12_000)
            late = true
        }
    }
    BackHandler(onBack = onBack)
    Page(stringResource(R.string.joining_title), onBack) {
        Scroll(18.dp) {
            CodeCards(s.code)
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { LinkState(links, stringResource(R.string.joining)) }
            if (late) Text(stringResource(R.string.joining_late), Modifier.fillMaxWidth(), look.ink, textAlign = TextAlign.Center)
            Box(Modifier.fillMaxWidth().height(200.dp).clip(Corners.medium).velvet(), contentAlignment = Alignment.Center) { Shuffle() }
        }
        BigButton(stringResource(R.string.other_code), onOther, Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 14.dp), Tone.SOFT)
    }
}

/** Two halves of a pack run into each other. */
@Composable
fun Shuffle(modifier: Modifier = Modifier) {
    val t = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        while (true) {
            t.animateTo(1f, tween(620, easing = FastOutSlowInEasing))
            t.animateTo(0f, tween(620, easing = FastOutSlowInEasing))
            delay(160)
        }
    }
    Box(modifier, contentAlignment = Alignment.Center) {
        for (i in 0 until 8) {
            val side = if (i % 2 == 0) -1 else 1
            CardPicture(-1, 58.dp, Modifier.graphicsLayer {
                // every card starts a little later than the one before
                val p = ((t.value * 1.5f) - i * 0.06f).coerceIn(0f, 1f)
                translationX = side * p * 46.dp.toPx()
                translationY = (i - 4) * -1.6.dp.toPx()
                rotationZ = side * p * 11f
            })
        }
    }
}

@Composable
private fun OnlineTable(s: OnlineState, links: Int, onLeave: () -> Unit) {
    val app = LocalApp.current
    val hub = app.hub
    val labels = rememberLabels(2)
    val table = rememberTable()
    val v = s.view
    val friend = s.friend
    val his = friend?.name?.ifEmpty { null } ?: stringResource(R.string.friend)
    val me = labels.player(0, false)
    var picked by rememberSaveable { mutableLongStateOf(0L) }
    var leaving by rememberSaveable { mutableStateOf(false) }
    var talking by rememberSaveable { mutableStateOf(false) }
    val selected = if (v == null) 0L else picked and v.hand
    val end = s.result
    val over = (s.stage == Stage.ROUND_END || s.stage == Stage.GAME_END) && end != null
    val showEnd = over && table.idle
    val myTurn = s.stage == Stage.PLAYING && v != null && v.myTurn && table.idle && !s.sending
    BackHandler { leaving = true }
    LaunchedEffect(myTurn, v?.trickNo) { if (myTurn) app.sounds.play(Snd.TURN) }
    LaunchedEffect(showEnd) { if (showEnd) app.sounds.play(if (end.kozel >= 0) Snd.GOAT else if (end.penalties[0] == 0) Snd.WIN else Snd.PLACE) }

    fun move(type: Int, mask: Long = 0L) {
        if (!myTurn) return
        hub.play(Move(type, mask))
        picked = 0L
    }

    TableScreen(
        sides = List(2) { Side(if (it == 0) me else his, s.totals[it] - if (over && !showEnd) end.penalties[it] else 0) },
        onExit = { leaving = true },
        actions = { RoundIcon(R.drawable.ic_smile, stringResource(R.string.talk), { talking = true }, tint = Velvet.text) },
        controls = {
            val status = when {
                v == null || v.over || s.stage != Stage.PLAYING -> ""
                s.sending -> stringResource(R.string.status_sending)
                !v.myTurn -> stringResource(R.string.status_thinking, his)
                v.trickActive -> if (v.k == 1) stringResource(R.string.status_answer_one) else stringResource(R.string.status_answer, v.k)
                else -> stringResource(R.string.status_lead)
            }
            Controls(
                Moves(
                    myTurn, v != null && v.trickActive && v.myTurn, v?.canLead(selected) == true, v?.canAnswer(selected, true) == true, v?.canAnswer(selected, false) == true,
                    v?.canSwap() == true, v?.canBura() == true,
                ),
                status, s.sending || v != null && !v.myTurn,
                { move(Move.LEAD, selected) }, { move(Move.UP, selected) }, { move(Move.DOWN, selected) }, { move(Move.SWAP) }, { move(Move.BURA) },
            )
        },
        over = {
            Trouble(links, friend?.online != false, friend?.away == true, his, s.stage)
            Bubbles(s)
            BottomSheet(showEnd, null, paper = true, scrim = 0.25f) { if (end != null) OnlineEnd(s, me, his) { hub.ready() } }
            BottomSheet(talking, { talking = false }) {
                Head(stringResource(R.string.talk))
                QuickWords(stringArrayResource(R.array.quick_words).toList()) {
                    hub.react(it)
                    talking = false
                }
            }
            BottomSheet(leaving && s.stage != Stage.LEFT, { leaving = false }) {
                Head(stringResource(R.string.leave_title))
                Text(stringResource(R.string.leave_online, his), color = look.inkSoft)
                BigButton(stringResource(R.string.leave_stay), { leaving = false }, Modifier.fillMaxWidth())
                BigButton(stringResource(R.string.leave_go), onLeave, Modifier.fillMaxWidth(), Tone.SOFT)
            }
            BottomSheet(s.stage == Stage.LEFT, null) {
                Head(stringResource(R.string.left_title, his))
                Text(stringResource(R.string.left_text), color = look.inkSoft)
                BigButton(stringResource(R.string.end_home), onLeave, Modifier.fillMaxWidth())
            }
        },
    ) { m ->
        Box(m) {
            TableScene(
                if (v == null) null else TableFeed(hub.key, v, s.events), table, labels,
                listOf(Seat(me), Seat(his, turn = v != null && v.turn == 1 && !v.over, away = friend?.online == false)), Modifier.fillMaxSize(), selected,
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
private fun BoxScope.Trouble(links: Int, online: Boolean, away: Boolean, his: String, stage: Stage) {
    val text = when {
        stage == Stage.LEFT -> ""
        links == 0 -> stringResource(R.string.trouble_net)
        !online -> stringResource(R.string.trouble_friend, his)
        away -> stringResource(R.string.trouble_away, his)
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
        Row(Modifier.padding(horizontal = 16.dp).clip(Corners.medium).background(look.card).padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Pic(R.drawable.ic_offline, 22.dp, look.bad)
            Text(last, Modifier.weight(1f, fill = false), look.ink, style = Words.strong)
            Waiting(look.inkSoft, size = 7.dp)
        }
    }
}

/** Quick words of the friend and my own. */
@Composable
private fun BoxScope.Bubbles(s: OnlineState) {
    val app = LocalApp.current
    val words = stringArrayResource(R.array.quick_words)
    var seen by rememberSaveable { mutableIntStateOf(s.reactId) }
    var open by remember { mutableStateOf(false) }
    LaunchedEffect(s.reactId) {
        if (s.reactId == seen) return@LaunchedEffect
        seen = s.reactId
        open = true
        app.sounds.play(Snd.REACT)
        delay(3200)
        open = false
    }
    AnimatedVisibility(open, Modifier.align(Alignment.TopStart).windowInsetsPadding(WindowInsets.statusBars).padding(top = 122.dp, start = 14.dp), enter = scaleIn(spring(0.5f, 500f), 0.3f) + fadeIn(), exit = scaleOut(tween(150), 0.7f) + fadeOut(tween(150))) {
        Text(
            words.getOrElse(s.react) { "" }, Modifier.background(Color.White, RoundedCornerShape(4.dp, 18.dp, 18.dp, 18.dp)).padding(horizontal = 16.dp, vertical = 10.dp),
            uz.burkozel.pro.ui.look.CardInk, style = Words.head,
        )
    }
}

@Composable
private fun androidx.compose.foundation.layout.ColumnScope.OnlineEnd(s: OnlineState, me: String, his: String, onReady: () -> Unit) {
    val r = s.result ?: return
    val l = look
    val done = s.stage == Stage.GAME_END
    RoundPage(
        stringResource(R.string.round_n, s.round),
        when {
            r.kozel == 0 -> stringResource(R.string.end_me_kozel)
            r.kozel == 1 -> stringResource(R.string.end_kozel, his)
            r.penalties.all { it == 0 } -> stringResource(R.string.end_even)
            r.penalties[0] == 0 -> stringResource(R.string.end_mine)
            r.penalties[1] == 0 -> stringResource(R.string.end_his, his)
            else -> stringResource(R.string.end_round)
        },
        List(2) { Side(if (it == 0) me else his, s.totals[it], r.points[it], r.penalties[it]) },
        if (r.bura >= 0) stringResource(R.string.end_bura, if (r.bura == 0) me else his) else "",
    )
    if (done) Text(stringResource(R.string.games_score, s.wins[0], s.wins[1]), Modifier.fillMaxWidth(), l.ink, style = Words.head, textAlign = TextAlign.Center)
    if (r.fair != null) Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        if (r.fair == true) Tag(stringResource(R.string.fair_yes), l.goodSoft, l.good, icon = R.drawable.ic_shield) else Tag(stringResource(R.string.fair_no), l.badSoft, l.bad, icon = R.drawable.ic_warning)
    }
    if (s.friendReady && !s.meReady) Text(stringResource(R.string.friend_ready, his), Modifier.fillMaxWidth(), l.inkSoft, style = Words.small, textAlign = TextAlign.Center)
    if (s.meReady) Row(Modifier.fillMaxWidth().heightIn(min = 56.dp), Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally), Alignment.CenterVertically) {
        Text(stringResource(R.string.wait_ready, his), color = l.ink, style = Words.strong)
        Waiting(l.anorText)
    } else BigButton(stringResource(if (done) R.string.play_again else R.string.next_round), onReady, Modifier.fillMaxWidth())
}
