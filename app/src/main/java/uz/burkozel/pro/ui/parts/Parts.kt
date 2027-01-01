package uz.burkozel.pro.ui.parts

import androidx.activity.compose.BackHandler
import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import uz.burkozel.pro.R
import uz.burkozel.pro.ui.activity
import uz.burkozel.pro.ui.look.Corners
import uz.burkozel.pro.ui.look.Velvet
import uz.burkozel.pro.ui.look.Words
import uz.burkozel.pro.ui.look.look
import uz.burkozel.pro.ui.look.paper
import kotlin.math.roundToInt

/** A line that never wraps and never is cut: it becomes smaller when there is no room. */
fun Modifier.fitWidth(): Modifier = layout { m, c ->
    val p = m.measure(Constraints())
    val k = if (c.hasBoundedWidth && p.width > c.maxWidth) c.maxWidth.toFloat() / p.width else 1f
    val w = maxOf((p.width * k).roundToInt(), c.minWidth)
    val h = maxOf((p.height * k).roundToInt(), c.minHeight)
    layout(w, h) {
        p.placeWithLayer(((w - p.width * k) / 2).roundToInt(), ((h - p.height * k) / 2).roundToInt()) {
            scaleX = k
            scaleY = k
            transformOrigin = TransformOrigin(0f, 0f)
        }
    }
}

@Composable
fun Line(text: String, style: TextStyle, color: Color, modifier: Modifier = Modifier) = Text(text, modifier.fitWidth(), color, style = style, maxLines = 1, softWrap = false)

@Composable
fun Pic(@DrawableRes id: Int, size: Dp, tint: Color, modifier: Modifier = Modifier, label: String? = null) = Icon(painterResource(id), label, modifier.size(size), tint)

/** Becomes a little smaller under the finger. */
@Composable
fun Modifier.press(source: MutableInteractionSource): Modifier {
    val down by source.collectIsPressedAsState()
    val s by animateFloatAsState(if (down) 0.96f else 1f, spring(0.6f, 900f), label = "press")
    return graphicsLayer { scaleX = s; scaleY = s }
}

enum class Tone { ANOR, SAFFRON, SOFT, VELVET }

@Composable
fun BigButton(
    text: String, onClick: () -> Unit, modifier: Modifier = Modifier, tone: Tone = Tone.ANOR, enabled: Boolean = true,
    @DrawableRes icon: Int = 0, height: Dp = 56.dp,
) {
    val l = look
    val source = remember { MutableInteractionSource() }
    val (back, front) = when {
        !enabled && tone.let { it == Tone.SAFFRON || it == Tone.VELVET } -> Velvet.deep to Velvet.textSoft.copy(alpha = 0.75f)
        !enabled -> l.soft to l.inkSoft
        tone == Tone.ANOR -> l.anor to l.onAnor
        tone == Tone.SAFFRON -> l.saffron to l.onSaffron
        tone == Tone.SOFT -> l.soft to l.ink
        else -> Velvet.deep to Velvet.text
    }
    val b by animateColorAsState(back, tween(180), label = "button")
    Row(
        modifier.press(source).heightIn(min = height).clip(Corners.medium).background(b)
            .then(if (tone == Tone.VELVET && enabled) Modifier.border(1.5.dp, Velvet.textSoft.copy(alpha = 0.55f), Corners.medium) else Modifier)
            .clickable(source, null, enabled, role = Role.Button, onClick = onClick).padding(horizontal = 14.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != 0) {
            Pic(icon, 22.dp, front)
            Spacer(Modifier.size(9.dp))
        }
        Line(text, Words.button, front, Modifier.weight(1f, fill = false))
    }
}

@Composable
fun RoundIcon(@DrawableRes icon: Int, label: String, onClick: () -> Unit, modifier: Modifier = Modifier, tint: Color = look.ink, back: Color = Color.Transparent, enabled: Boolean = true) {
    val source = remember { MutableInteractionSource() }
    Box(
        modifier.press(source).size(48.dp).clip(CircleShape).background(back).clickable(source, null, enabled, role = Role.Button, onClick = onClick).semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) { Pic(icon, 25.dp, if (enabled) tint else tint.copy(alpha = 0.45f)) }
}

/** Page of the notebook with a title and a way back. */
@Composable
fun Page(title: String, onBack: () -> Unit, modifier: Modifier = Modifier, action: @Composable RowScope.() -> Unit = {}, content: @Composable ColumnScope.() -> Unit) {
    val l = look
    Column(modifier.fillMaxSize().paper(l).windowInsetsPadding(WindowInsets.safeDrawing)) {
        Row(Modifier.fillMaxWidth().heightIn(min = 60.dp).padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            RoundIcon(R.drawable.ic_back, stringResource(R.string.back), onBack)
            Text(title, Modifier.weight(1f).padding(horizontal = 6.dp), l.ink, style = Words.title, maxLines = 2, overflow = TextOverflow.Ellipsis)
            action()
        }
        content()
    }
}

/** Column that scrolls, for a [Page]. */
@Composable
fun ColumnScope.Scroll(gap: Dp = 14.dp, content: @Composable ColumnScope.() -> Unit) = Column(
    Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(top = 4.dp, bottom = 24.dp),
    verticalArrangement = Arrangement.spacedBy(gap), content = content,
)

/** White sheet lying on the notebook. */
@Composable
fun Slip(modifier: Modifier = Modifier, padding: Dp = 16.dp, onClick: (() -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) {
    val l = look
    val source = remember { MutableInteractionSource() }
    val m = if (onClick != null) modifier.press(source) else modifier
    Column(
        m.fillMaxWidth().clip(Corners.medium).background(l.card).border(1.dp, l.line, Corners.medium)
            .then(if (onClick != null) Modifier.clickable(source, null, role = Role.Button, onClick = onClick) else Modifier).padding(padding),
        content = content,
    )
}

/** One choice of a few; [velvet] is the same on the table. */
@Composable
fun Choice(options: List<String>, chosen: Int, onPick: (Int) -> Unit, modifier: Modifier = Modifier, velvet: Boolean = false) {
    val l = look
    val (ground, front, onFront) = if (velvet) Triple(Velvet.base, Velvet.text, Velvet.deep) else Triple(l.soft, l.ink, l.onAnor)
    Row(modifier.fillMaxWidth().clip(Corners.medium).background(ground).padding(4.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        options.forEachIndexed { i, o ->
            val on = i == chosen
            val back by animateColorAsState(if (!on) Color.Transparent else if (velvet) Velvet.text else l.anor, tween(180), label = "choice")
            Box(
                Modifier.weight(1f).heightIn(min = 46.dp).clip(Corners.small).background(back).selectable(on, role = Role.RadioButton) { onPick(i) }.padding(horizontal = 6.dp),
                contentAlignment = Alignment.Center,
            ) { Line(o, Words.strong, if (on) onFront else front) }
        }
    }
}

@Composable
fun Toggle(label: String, value: Boolean, onChange: (Boolean) -> Unit, modifier: Modifier = Modifier, note: String = "", @DrawableRes icon: Int = 0) {
    val l = look
    Row(
        modifier.fillMaxWidth().heightIn(min = 58.dp).toggleable(value, role = Role.Switch, onValueChange = onChange).padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (icon != 0) Pic(icon, 24.dp, l.anorText)
        Column(Modifier.weight(1f)) {
            Text(label, color = l.ink, style = Words.body)
            if (note.isNotEmpty()) Text(note, color = l.inkSoft, style = Words.small)
        }
        val x by animateDpAsState(if (value) 22.dp else 0.dp, spring(0.7f, 700f), label = "switch")
        val back by animateColorAsState(if (value) l.good else l.inkSoft.copy(alpha = 0.45f), label = "switch")
        Box(Modifier.size(52.dp, 30.dp).clip(CircleShape).background(back).padding(3.dp)) { Box(Modifier.offset { IntOffset(x.roundToPx(), 0) }.size(24.dp).background(if (l.dark && value) l.page else Color.White, CircleShape)) }
    }
}

/** Row that leads somewhere. */
@Composable
fun LinkRow(label: String, onClick: () -> Unit, modifier: Modifier = Modifier, @DrawableRes icon: Int = 0, value: String = "", next: Boolean = true) {
    val l = look
    Row(
        modifier.fillMaxWidth().heightIn(min = 58.dp).clickable(role = Role.Button, onClick = onClick).padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (icon != 0) Pic(icon, 24.dp, l.anorText)
        Text(label, Modifier.weight(1f), l.ink, style = Words.body)
        if (value.isNotEmpty()) Text(value, Modifier.widthIn(max = 150.dp), l.inkSoft, style = Words.small, textAlign = TextAlign.End)
        if (next) Pic(R.drawable.ic_right, 20.dp, l.inkSoft)
    }
}

@Composable
fun Divider(modifier: Modifier = Modifier) = Box(modifier.fillMaxWidth().height(1.dp).background(look.line))

/** Bar of a value from 0 to 1; an empty one shows nothing. */
@Composable
fun Meter(value: Float, modifier: Modifier = Modifier, color: Color = look.anor, back: Color = look.soft, height: Dp = 8.dp) {
    val v by animateFloatAsState(value.coerceIn(0f, 1f), tween(500), label = "meter")
    Box(modifier.fillMaxWidth().height(height).clip(CircleShape).background(back)) { if (v > 0f) Box(Modifier.fillMaxHeight().fillMaxWidth(v).clip(CircleShape).background(color)) }
}

@Composable
fun Stars(count: Int, size: Dp, modifier: Modifier = Modifier) {
    val l = look
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        for (i in 0 until 3) {
            val grow by animateFloatAsState(if (i < count) 1f else 0.82f, spring(0.4f, 300f), label = "star")
            Pic(R.drawable.ic_star, size, if (i < count) l.saffron else l.line, Modifier.graphicsLayer { scaleX = grow; scaleY = grow })
        }
    }
}

@Composable
fun Head(text: String, modifier: Modifier = Modifier) = Text(text, modifier, look.ink, style = Words.head)

/** Sheet from the bottom. It is part of the same window, the table stays visible above it. */
@Composable
fun BottomSheet(open: Boolean, onClose: (() -> Unit)?, modifier: Modifier = Modifier, paper: Boolean = false, scrim: Float = 0.45f, content: @Composable ColumnScope.() -> Unit) {
    val l = look
    if (open && onClose != null) BackHandler(onBack = onClose)
    NavKeys(open)
    Box(modifier.fillMaxSize()) {
        AnimatedVisibility(open, enter = fadeIn(tween(200)), exit = fadeOut(tween(200))) {
            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = scrim)).clickable(remember { MutableInteractionSource() }, null) { onClose?.invoke() })
        }
        AnimatedVisibility(open, Modifier.align(Alignment.BottomCenter), enter = slideInVertically(spring(0.86f, 420f)) { it }, exit = slideOutVertically(tween(200)) { it }) {
            Column(
                Modifier.padding(top = 40.dp).statusBarsPadding().widthIn(max = 640.dp).fillMaxWidth().clip(Corners.large)
                    .then(if (paper) Modifier.paper(l) else Modifier.background(l.card))
                    .clickable(remember { MutableInteractionSource() }, null) {}
                    .verticalScroll(rememberScrollState()).windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.ime)).padding(horizontal = 18.dp).padding(top = 18.dp, bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp), content = content,
            )
        }
    }
}

/** Over the table the keys of the phone are white; on a light sheet they would disappear. */
@Composable
private fun NavKeys(open: Boolean) {
    val window = activity()?.window ?: return
    val view = LocalView.current
    val dark = look.dark
    DisposableEffect(open, dark) {
        val c = WindowCompat.getInsetsController(window, view)
        val before = c.isAppearanceLightNavigationBars
        if (open) c.isAppearanceLightNavigationBars = !dark
        onDispose { if (open) c.isAppearanceLightNavigationBars = before }
    }
}

/** Three dots that wait. */
@Composable
fun Waiting(color: Color, modifier: Modifier = Modifier, size: Dp = 9.dp) {
    val t = rememberInfiniteTransition(label = "dots")
    val v by t.animateFloat(0f, 1f, infiniteRepeatable(tween(1100, easing = LinearEasing)), label = "dots")
    Box(modifier.size(size * 5, size).drawBehind {
        val r = this.size.height / 2
        for (i in 0 until 3) {
            val p = (v * 3 - i).let { if (it < 0) it + 3 else it }
            drawCircle(color.copy(alpha = if (p < 1) 1f else 0.35f), r * (if (p < 1) 1f else 0.75f), Offset(r + i * r * 4, r))
        }
    })
}

@Composable
fun Tag(text: String, back: Color, front: Color, modifier: Modifier = Modifier, shape: Shape = RoundedCornerShape(8.dp), @DrawableRes icon: Int = 0) =
    Row(modifier.background(back, shape).padding(horizontal = 10.dp, vertical = 5.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        if (icon != 0) Pic(icon, 16.dp, front)
        Text(text, color = front, style = Words.tiny)
    }
