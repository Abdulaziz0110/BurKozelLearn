package uz.burkozel.pro.ui.game

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import uz.burkozel.pro.R
import uz.burkozel.pro.ui.look.Velvet
import uz.burkozel.pro.ui.look.Words
import uz.burkozel.pro.ui.look.look
import uz.burkozel.pro.ui.parts.BigButton
import uz.burkozel.pro.ui.parts.RoundIcon
import uz.burkozel.pro.ui.parts.ScoreStrip
import uz.burkozel.pro.ui.parts.Side
import uz.burkozel.pro.ui.parts.Tone
import uz.burkozel.pro.ui.parts.Waiting
import uz.burkozel.pro.ui.activity

/** The whole screen of a table: score above, cards in the middle, buttons under the thumb. */
@Composable
fun TableScreen(
    sides: List<Side>,
    onExit: () -> Unit,
    actions: @Composable RowScope.() -> Unit,
    controls: @Composable () -> Unit,
    over: @Composable BoxScope.() -> Unit = {},
    limit: Int = 12,
    goat: Boolean = true,
    table: @Composable (Modifier) -> Unit,
) {
    LightIcons()
    Box(Modifier.fillMaxSize().background(Velvet.base)) {
        Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
            Row(Modifier.fillMaxWidth().padding(start = 4.dp, end = 4.dp, top = 4.dp, bottom = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                RoundIcon(R.drawable.ic_close, stringResource(R.string.exit_game), onExit, tint = Velvet.text)
                ScoreStrip(sides, Modifier.weight(1f).padding(horizontal = 4.dp), limit, goat)
                actions()
            }
            table(Modifier.weight(1f).fillMaxWidth())
            controls()
        }
        over()
    }
}

/** The table is dark in both themes: clock and battery have to be white over it, and the screen must not go out. */
@Composable
private fun LightIcons() {
    val view = LocalView.current
    val dark = look.dark
    val window = activity()?.window
    if (window != null) {
        val c = WindowCompat.getInsetsController(window, view)
        SideEffect {
            c.isAppearanceLightStatusBars = false
            c.isAppearanceLightNavigationBars = false
        }
        DisposableEffect(dark) {
            view.keepScreenOn = true
            onDispose {
                view.keepScreenOn = false
                c.isAppearanceLightStatusBars = !dark
                c.isAppearanceLightNavigationBars = !dark
            }
        }
    }
}

/** What the player can do now. */
data class Moves(val turn: Boolean, val answer: Boolean, val lead: Boolean, val beat: Boolean, val down: Boolean, val swap: Boolean, val bura: Boolean, val must: Boolean = false, /** The partner is winning: both answers are allowed. */ val free: Boolean = false)

/** One line of words and one line of buttons; the height never changes, so the cards do not jump. */
@Composable
fun Controls(m: Moves, status: String, waiting: Boolean, onLead: () -> Unit, onBeat: () -> Unit, onDown: () -> Unit, onSwap: () -> Unit, onBura: () -> Unit) {
    Column(Modifier.fillMaxWidth().background(Velvet.base).padding(horizontal = 12.dp).padding(bottom = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(Modifier.fillMaxWidth().heightIn(min = 48.dp), contentAlignment = Alignment.Center) {
            if (m.turn && (m.swap || m.bura)) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (m.swap) BigButton(stringResource(R.string.action_swap), onSwap, Modifier.weight(1f), Tone.VELVET, height = 48.dp)
                if (m.bura) BigButton(stringResource(R.string.action_bura), onBura, Modifier.weight(1f), Tone.SAFFRON, height = 48.dp)
            } else AnimatedContent(status, transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(90)) }, label = "status") { s ->
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(s, color = if (m.turn) Velvet.text else Velvet.textSoft, style = Words.strong, maxLines = 2)
                    if (waiting && s.isNotEmpty()) Waiting(Velvet.textSoft, size = 7.dp)
                }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (m.answer) {
                // who can beat has to: the other button is not even shown
                if (m.must || m.free) BigButton(stringResource(R.string.action_beat), onBeat, Modifier.weight(1f), Tone.SAFFRON, m.turn && m.beat)
                if (!m.must) BigButton(stringResource(R.string.action_down), onDown, Modifier.weight(1f), if (m.free) Tone.VELVET else Tone.SAFFRON, m.turn && m.down)
            } else BigButton(stringResource(R.string.action_lead), onLead, Modifier.weight(1f), Tone.SAFFRON, m.turn && m.lead)
        }
    }
}
