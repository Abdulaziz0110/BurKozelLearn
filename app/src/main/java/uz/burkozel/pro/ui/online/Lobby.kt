package uz.burkozel.pro.ui.online

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import uz.burkozel.online.OnlineState
import uz.burkozel.online.Player
import uz.burkozel.pro.R
import uz.burkozel.pro.ui.screens.gameName
import uz.burkozel.pro.online.spaced
import uz.burkozel.pro.ui.LocalApp
import uz.burkozel.pro.ui.look.CardPicture
import uz.burkozel.pro.ui.look.Corners
import uz.burkozel.pro.ui.look.Velvet
import uz.burkozel.pro.ui.look.Words
import uz.burkozel.pro.ui.look.look
import uz.burkozel.pro.ui.parts.BigButton
import uz.burkozel.pro.ui.parts.Line
import uz.burkozel.pro.ui.parts.LinkRow
import uz.burkozel.pro.ui.parts.Page
import uz.burkozel.pro.ui.parts.Pic
import uz.burkozel.pro.ui.parts.Scroll
import uz.burkozel.pro.ui.parts.Tone
import uz.burkozel.pro.ui.parts.Waiting
import uz.burkozel.pro.ui.table.velvet

/** Is there a Wi-Fi around, looked at again and again: it may be switched on while the page is open. */
@Composable
private fun near(): Boolean {
    val hub = LocalApp.current.hub
    val here by produceState(true) {
        while (true) {
            value = withContext(Dispatchers.IO) { hub.near.here() }
            delay(2500)
        }
    }
    return here
}

/** What the connection is doing, for the pages without a table. Without internet friends in the same Wi-Fi still find each other. */
@Composable
private fun LinkState(links: Int, text: String, nearText: String) {
    val l = look
    val here = near()
    // the first connection takes a moment: no alarm before that
    var patient by remember { mutableStateOf(true) }
    LaunchedEffect(links > 0) {
        patient = true
        if (links == 0) {
            delay(5000)
            patient = false
        }
    }
    val (icon, words, color) = when {
        links > 0 -> Triple(0, text, l.ink)
        patient -> Triple(0, stringResource(R.string.connecting), l.ink)
        here -> Triple(R.drawable.ic_wifi, nearText, l.ink)
        else -> Triple(R.drawable.ic_offline, stringResource(R.string.near_none), l.bad)
    }
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally), Alignment.CenterVertically) {
        if (icon != 0) Pic(icon, 24.dp, color)
        Text(words, Modifier.weight(1f, fill = false), color, style = Words.strong)
        if (links > 0 || patient || here) Waiting(if (links > 0) l.anorText else l.inkSoft)
    }
}

/** The host has the code and waits; a table for more than two shows who has come. */
@Composable
internal fun HostWaiting(s: OnlineState, links: Int, onBack: () -> Unit, onCancel: () -> Unit) {
    val context = LocalContext.current
    val hub = LocalApp.current.hub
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
    val message = stringResource(R.string.share_text, spaced(s.code), stringResource(gameName(s.rules.kind)))
    val chooser = stringResource(R.string.share)
    var copied by remember { mutableStateOf(false) }
    val many = s.players.size > 2
    val come = s.friends.size
    val free = s.players.count { it.empty }
    Page(stringResource(gameName(s.rules.kind)), onBack) {
        Scroll(16.dp) {
            Text(stringResource(R.string.wait_text), color = look.inkSoft)
            CodeCards(s.code)
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp)) {
                BigButton(stringResource(R.string.share), {
                    context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, message), chooser))
                }, Modifier.weight(1f), icon = R.drawable.ic_share)
                BigButton(stringResource(if (copied) R.string.copied else R.string.copy_code), {
                    context.getSystemService(ClipboardManager::class.java)?.setPrimaryClip(ClipData.newPlainText("Burkozel", spaced(s.code)))
                    copied = true
                }, Modifier.weight(1f), Tone.SOFT, icon = if (copied) R.drawable.ic_check else R.drawable.ic_copy)
            }
            LinkState(links, if (many) stringResource(R.string.seat_free, free) else stringResource(R.string.wait_friend), stringResource(R.string.near_wait))
            SeatsTable(s, if (s.teams && come > 0) hub::partner else null)
            if (s.teams && come > 0) Text(stringResource(R.string.partner_hint), Modifier.fillMaxWidth(), look.inkSoft, style = Words.small, textAlign = TextAlign.Center)
            LinkRow(stringResource(R.string.no_app), rememberSendApp(), icon = R.drawable.ic_cards, value = stringResource(R.string.send_app))
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 14.dp), Arrangement.spacedBy(10.dp)) {
            BigButton(stringResource(R.string.cancel), onCancel, Modifier.weight(1f), Tone.SOFT)
            if (many && come > 0) BigButton(stringResource(if (free > 0) R.string.start_bots else R.string.begin), hub::start, Modifier.weight(1.7f))
        }
    }
}

@Composable
internal fun Joining(s: OnlineState, links: Int, onBack: () -> Unit, onOther: () -> Unit) {
    var late by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        delay(15_000)
        late = true
    }
    BackHandler(onBack = onBack)
    Page(stringResource(R.string.joining_title), onBack) {
        Scroll(18.dp) {
            CodeCards(s.code)
            LinkState(links, stringResource(R.string.joining), stringResource(R.string.near_join))
            if (late) Text(stringResource(R.string.joining_late), Modifier.fillMaxWidth(), look.ink, textAlign = TextAlign.Center)
            Box(Modifier.fillMaxWidth().height(200.dp).clip(Corners.medium).velvet(), contentAlignment = Alignment.Center) { Shuffle() }
        }
        BigButton(stringResource(R.string.other_code), onOther, Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 14.dp), Tone.SOFT)
    }
}

/** The guest has a seat and waits for the others. */
@Composable
internal fun GuestWaiting(s: OnlineState, onLeave: () -> Unit) {
    BackHandler(onBack = onLeave)
    val host = s.players.getOrNull(s.hostSeat)
    val name = host?.name.orEmpty()
    val gone = host?.online == false
    Page(stringResource(gameName(s.rules.kind)), onLeave) {
        Scroll(18.dp) {
            SeatsTable(s, null)
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally), Alignment.CenterVertically) {
                if (gone) Pic(R.drawable.ic_offline, 24.dp, look.bad)
                Text(
                    if (gone) stringResource(R.string.trouble_friend, name) else if (s.teams) stringResource(R.string.lobby_team, name) else stringResource(R.string.lobby_text),
                    Modifier.weight(1f, fill = false), if (gone) look.bad else look.ink, style = Words.strong, textAlign = TextAlign.Center,
                )
                Waiting(if (gone) look.bad else look.anorText)
            }
        }
        BigButton(stringResource(R.string.leave_go), onLeave, Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 14.dp), Tone.SOFT)
    }
}

/** The table before the game with everybody in his place. [onPartner] makes the touched friend the partner of the host. */
@Composable
private fun SeatsTable(s: OnlineState, onPartner: ((Int) -> Unit)?) {
    val n = s.players.size
    Box(Modifier.fillMaxWidth().height(252.dp).clip(Corners.medium).velvet()) {
        Shuffle(Modifier.align(Alignment.Center).scale(if (n == 4) 0.58f else 0.68f))
        s.players.forEachIndexed { p, who ->
            val at = when {
                p == 0 -> Alignment.BottomCenter
                n == 2 || n == 4 && p == 2 -> Alignment.TopCenter
                n == 3 -> if (p == 1) Alignment.TopStart else Alignment.TopEnd
                else -> if (p == 1) Alignment.CenterStart else Alignment.CenterEnd
            }
            val pick = onPartner != null && p > 0 && p != 2 && !who.empty
            Chair(who, p == 0, s.teams && p % 2 == 0, Modifier.align(at).padding(8.dp).then(if (pick) Modifier.clip(Corners.small).clickable(role = Role.Button) { onPartner?.invoke(p) } else Modifier))
        }
    }
}

@Composable
private fun Chair(who: Player, me: Boolean, mine: Boolean, modifier: Modifier) {
    AnimatedContent(who.kind to who.name, modifier, transitionSpec = { scaleIn(spring(0.5f, 380f), 0.5f) + fadeIn() togetherWith fadeOut(tween(120)) }, label = "chair") { (kind, name) ->
        val empty = kind == Player.Kind.EMPTY
        val ring = if (mine) look.saffron else if (empty) Velvet.textSoft.copy(alpha = 0.5f) else Velvet.text
        // somebody who has lost the connection is a shadow on his chair
        val seen = if (me || empty || who.online) 1f else 0.45f
        Column(Modifier.width(92.dp).padding(vertical = 3.dp).graphicsLayer { alpha = seen }, Arrangement.spacedBy(3.dp), Alignment.CenterHorizontally) {
            Box(Modifier.size(46.dp).background(if (empty) Color.Transparent else Velvet.deep, CircleShape).border(2.dp, ring, CircleShape), contentAlignment = Alignment.Center) {
                Pic(when (kind) { Player.Kind.EMPTY -> R.drawable.ic_chair; Player.Kind.BOT -> R.drawable.ic_robot; else -> R.drawable.ic_user }, 24.dp, if (empty) Velvet.textSoft else Velvet.text)
            }
            Line(
                when { empty -> stringResource(R.string.seat_empty); me -> name.ifEmpty { stringResource(R.string.name_hint) }; else -> name },
                Words.strong, if (empty) Velvet.textSoft else Velvet.text, Modifier.fillMaxWidth(),
            )
        }
    }
}

/** Two halves of a pack run into each other. */
@Composable
fun Shuffle(modifier: Modifier = Modifier) {
    val t = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        // a phone that saves the battery switches movement off: then the cards lie still instead of flickering
        if (coroutineContext[MotionDurationScale]?.scaleFactor == 0f) {
            t.snapTo(1f)
            return@LaunchedEffect
        }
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
