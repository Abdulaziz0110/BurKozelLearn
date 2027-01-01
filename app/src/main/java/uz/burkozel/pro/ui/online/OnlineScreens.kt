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
        s.stage == Stage.LOBBY -> GuestWaiting(s) { leave(onHome) }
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
