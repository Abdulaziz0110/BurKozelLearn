package uz.burkozel.pro.ui.look

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform

/** The goat of the penalty sheet: every 2 penalty points add one part, 12 points make a whole goat. */
object Goat {
    const val PARTS = 6

    private class Line(val path: Path, val length: Float)

    private val parts: List<List<Line>> = ArtData.GOAT.map { g ->
        g.flatMap { d ->
            // "M" inside a line lifts the pen
            d.split("M").filter { it.isNotBlank() }.map { val p = path("M$it"); Line(p, PathMeasure().apply { setPath(p, false) }.length) }
        }
    }

    fun parts(penalty: Int): Int = (penalty / 2).coerceIn(0, PARTS)

    /** Lines of the goat when [amount] parts (may be a fraction) are drawn. */
    internal fun visit(amount: Float, draw: (Path) -> Unit) {
        for (i in parts.indices) {
            val share = amount - i
            if (share <= 0f) return
            if (share >= 1f) {
                parts[i].forEach { draw(it.path) }
                continue
            }
            var left = parts[i].sumOf { it.length.toDouble() }.toFloat() * share
            for (l in parts[i]) {
                if (left <= 0f) return
                if (left >= l.length) draw(l.path) else {
                    val cut = Path()
                    PathMeasure().apply { setPath(l.path, false) }.getSegment(0f, left, cut, true)
                    draw(cut)
                }
                left -= l.length
            }
        }
    }
}

/** Draws the goat over a pale [ghost] of the whole one; with [from] the new parts appear as if a pen were drawing them. */
@Composable
fun GoatPicture(penalty: Int, color: Color, modifier: Modifier = Modifier, ghost: Color = Color.Transparent, from: Int = penalty, delay: Int = 0, stroke: Float = 3.8f, onDone: () -> Unit = {}) {
    val target = Goat.parts(penalty).toFloat()
    val amount = remember(from, penalty) { Animatable(Goat.parts(from).toFloat()) }
    LaunchedEffect(from, penalty) {
        val add = target - amount.value
        if (add > 0) amount.animateTo(target, tween((add * 620).toInt(), delay, LinearEasing))
        onDone()
    }
    Canvas(modifier.aspectRatio(240f / 190f)) {
        val k = size.width / 240f
        val pen = Stroke(stroke, cap = StrokeCap.Round, join = StrokeJoin.Round)
        withTransform({ scale(k, k, Offset.Zero) }) {
            if (ghost != Color.Transparent && amount.value < Goat.PARTS) Goat.visit(Goat.PARTS.toFloat()) { drawPath(it, ghost, style = pen) }
            Goat.visit(amount.value) { drawPath(it, color, style = pen) }
        }
    }
}
