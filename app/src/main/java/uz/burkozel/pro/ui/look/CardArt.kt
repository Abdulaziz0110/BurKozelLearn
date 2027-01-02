package uz.burkozel.pro.ui.look

import android.content.Context
import android.graphics.Paint
import android.graphics.Typeface
import android.util.LruCache
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.core.content.res.ResourcesCompat
import uz.burkozel.engine.Cards
import uz.burkozel.games.Pack
import uz.burkozel.pro.R
import kotlin.math.roundToInt

val CardRed = Color(0xFFC4122F)
val CardInk = Color(0xFF1C1B22)

fun suitColor(suit: Int): Color = if (suit >= 2) CardRed else CardInk

internal fun path(data: String): Path = PathParser().parsePathString(data).toPath()

/** Paints the cards in a box of 100 x 146 units and keeps the finished pictures. */
class CardArt(context: Context) {
    private val face: Typeface = ResourcesCompat.getFont(context, R.font.commissioner_800) ?: Typeface.DEFAULT_BOLD
    private val pictures = object : LruCache<Long, ImageBitmap>(14 * 1024) {
        override fun sizeOf(key: Long, value: ImageBitmap) = value.width * value.height * 4 / 1024 + 1
    }

    /** card = -1 is the back. */
    fun picture(card: Int, width: Int): ImageBitmap {
        val w = width.coerceIn(8, 1200)
        val key = (card + 1).toLong() shl 32 or w.toLong()
        pictures.get(key)?.let { return it }
        val h = (w * RATIO).roundToInt()
        val b = ImageBitmap(w, h)
        CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, Canvas(b), Size(w.toFloat(), h.toFloat())) {
            withTransform({ scale(w / 100f, w / 100f, Offset.Zero) }) { if (card < 0) back() else front(card) }
        }
        pictures.put(key, b)
        return b
    }

    private fun DrawScope.sheet() {
        drawRoundRect(Color.White, Offset(0.6f, 0.6f), Size(98.8f, 144.8f), CornerRadius(9f))
        drawRoundRect(Color(0xFFCDBFC4), Offset(0.6f, 0.6f), Size(98.8f, 144.8f), CornerRadius(9f), style = Stroke(1.2f))
    }

    private fun DrawScope.back() {
        sheet()
        val field = Path().apply { addRoundRect(RoundRect(Rect(6f, 6f, 94f, 140f), CornerRadius(5f))) }
        clipPath(field) {
            drawRect(BLUE, Offset.Zero, Size(100f, 146f))
            for ((x, y) in CENTRES) withTransform({ translate(x, y) }) {
                for (i in LOZENGES.indices) drawPath(LOZENGES[i], LOZENGE_COLORS[i])
            }
        }
    }

    private fun DrawScope.suit(s: Int, x: Float, y: Float, size: Float, down: Boolean = false) = withTransform({
        translate(x, y)
        scale(size / 100f, if (down) -size / 100f else size / 100f, Offset.Zero)
        translate(-50f, -50f)
    }) { drawPath(SUITS[s], suitColor(s)) }

    private fun DrawScope.front(card: Int) {
        sheet()
        val s = Pack.suit(card)
        // 2, 3, 4 and 5 of the full pack follow after the nine ranks of the short one
        val r = if (card < 36) Cards.rank(card) else 9 + (card - 36) % 4
        val color = suitColor(s)
        when (r) {
            in PIPS.indices, Cards.TEN, in 9..12 -> {
                val pips = if (r == Cards.TEN) TEN else if (r > 8) LOW[r - 9] else PIPS[r]
                val size = if (r == Cards.TEN || r == 3) 24f else 27f
                for (i in pips.indices step 2) suit(s, pips[i], pips[i + 1], size, pips[i + 1] > 74f)
            }
            Cards.ACE -> suit(s, 60f, 80f, 58f)
            else -> withTransform({ translate(12.5f, 0f) }) {
                drawRoundRect(Color(0xFFFFF6E3), Offset(19f, 7f), Size(62f, 132f), CornerRadius(5f))
                val figure = COURT[r - Cards.JACK]
                half(figure, color)
                rotate(180f, Offset(50f, 73f)) { half(figure, color) }
                drawRect(GOLD, Offset(19f, 71.6f), Size(62f, 2.8f))
                drawRoundRect(color, Offset(19f, 7f), Size(62f, 132f), CornerRadius(5f), style = Stroke(1.2f))
            }
        }
        val label = RANKS[r]
        val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG)
        p.typeface = face
        p.color = color.toArgb()
        p.textSize = if (label.length > 1) 28f else 32f
        if (label.length > 1) p.letterSpacing = -0.12f
        drawContext.canvas.nativeCanvas.drawText(label, if (label.length > 1) 2.4f else 4.2f, 29f, p)
        suit(s, 14.5f, 44f, 20f)
    }

    private fun DrawScope.half(figure: List<Part>, color: Color) = clipRect(19f, 0f, 81f, 73f) {
        for (p in figure) {
            val c = if (p.role == 'S') color else ROLES[p.role] ?: Color.Black
            if (p.width > 0) drawPath(p.path, c, style = Stroke(p.width, cap = StrokeCap.Round, join = StrokeJoin.Round)) else drawPath(p.path, c)
        }
    }

    private class Part(val role: Char, val width: Float, val path: Path)

    companion object {
        const val RATIO = 1.46f
        val RANKS = arrayOf("6", "7", "8", "9", "V", "D", "K", "10", "T", "2", "3", "4", "5")
        private val BLUE = Color(0xFF233E9E)
        private val GOLD = Color(0xFFF2A81D)
        private val ROLES = mapOf(
            'G' to GOLD, 'K' to Color(0xFFF3C9A0), 'k' to Color(0xFFDDA87C), 'W' to Color.White, 'H' to Color(0xFF2A1A17), 'R' to Color(0xFFD9455F), 'I' to CardInk,
        )
        val SUITS: List<Path> = ArtData.SUITS.map { path(it) }
        private val COURT: List<List<Part>> = listOf(ArtData.JACK, ArtData.QUEEN, ArtData.KING).map { a ->
            List(a.size / 2) { Part(a[it * 2][0], a[it * 2].substringAfter(':', "0").toFloat(), path(a[it * 2 + 1])) }
        }
        private val LOZENGES = ArtData.LOZENGES.map { path(it) }
        private val LOZENGE_COLORS = listOf(Color.White, CardRed, GOLD, BLUE, Color.White)
        private val CENTRES = listOf(50f to 73f, 6f to 6f, 94f to 6f, 6f to 140f, 94f to 140f)
        private const val L = 43f
        private const val R1 = 81f
        private const val M = 62f
        private val SIX = floatArrayOf(L, 30f, R1, 30f, L, 73f, R1, 73f, L, 116f, R1, 116f)
        private val FOUR_ROWS = floatArrayOf(L, 25f, R1, 25f, L, 57f, R1, 57f, L, 89f, R1, 89f, L, 121f, R1, 121f)
        private val PIPS = listOf(SIX, SIX + floatArrayOf(M, 51.5f), SIX + floatArrayOf(M, 51.5f, M, 94.5f), FOUR_ROWS + floatArrayOf(M, 73f))
        private val TWO = floatArrayOf(M, 30f, M, 116f)
        private val CORNERS = floatArrayOf(L, 30f, R1, 30f, L, 116f, R1, 116f)
        private val LOW = listOf(TWO, TWO + floatArrayOf(M, 73f), CORNERS, CORNERS + floatArrayOf(M, 73f))
        private val TEN = FOUR_ROWS + floatArrayOf(M, 41f, M, 105f)
    }
}

val LocalCardArt = staticCompositionLocalOf<CardArt> { error("no card pictures") }

/** A card lying still. card = -1 shows the back. */
@Composable
fun CardPicture(card: Int, width: Dp, modifier: Modifier = Modifier, faded: Boolean = false, label: String = "") {
    val art = LocalCardArt.current
    Canvas(modifier.size(width, width * CardArt.RATIO).semantics { if (label.isNotEmpty()) contentDescription = label }) {
        val p = art.picture(card, size.width.roundToInt())
        drawImage(p, dstSize = IntSize(size.width.roundToInt(), size.height.roundToInt()), alpha = if (faded) 0.45f else 1f, filterQuality = FilterQuality.Medium)
    }
}

/** Sign of a suit. */
@Composable
fun SuitSign(suit: Int, modifier: Modifier = Modifier, color: Color = suitColor(suit)) {
    val p = remember(suit) { CardArt.SUITS[suit] }
    Canvas(modifier.aspectRatio(1f)) {
        val k = size.minDimension / 100f
        withTransform({ scale(k, k, Offset.Zero) }) { drawPath(p, color) }
    }
}

val CARD_CORNER = 0.09f

/** Outline of a card of the given width, for frames around it. */
fun cardCorner(width: Dp): Dp = (width * CARD_CORNER).coerceAtLeast(3.dp)
