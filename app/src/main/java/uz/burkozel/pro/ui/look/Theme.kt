package uz.burkozel.pro.ui.look

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import uz.burkozel.pro.R

/**
 * The look of the application: a velvet table of pomegranate colour, real cards and a squared notebook page
 * on which the penalties are written with a blue pen.
 */
@Immutable
data class Look(
    val dark: Boolean,
    /** Notebook page and its squares. */
    val page: Color,
    val square: Color,
    val card: Color,
    val soft: Color,
    val line: Color,
    val ink: Color,
    val inkSoft: Color,
    /** Fill of the main buttons and headers. */
    val anor: Color,
    val onAnor: Color,
    /** The same colour for words and icons on the page. */
    val anorText: Color,
    val pen: Color,
    val saffron: Color,
    val onSaffron: Color,
    val saffronSoft: Color,
    val good: Color,
    val goodSoft: Color,
    val bad: Color,
    val badSoft: Color,
)

val DayLook = Look(
    dark = false,
    page = Color(0xFFF6F8FD), square = Color(0xFFE3EAF8), card = Color(0xFFFFFFFF), soft = Color(0xFFEDF1FA), line = Color(0xFFD3DCEE),
    ink = Color(0xFF1C1B2E), inkSoft = Color(0xFF565A73),
    anor = Color(0xFF8A1A3A), onAnor = Color(0xFFFFFFFF), anorText = Color(0xFF8A1A3A), pen = Color(0xFF2B4BC7),
    saffron = Color(0xFFF7B733), onSaffron = Color(0xFF2B1A00), saffronSoft = Color(0xFFFFF0CC),
    good = Color(0xFF14703F), goodSoft = Color(0xFFDDF3E4), bad = Color(0xFFA13A00), badSoft = Color(0xFFFFE7D6),
)

val NightLook = Look(
    dark = true,
    page = Color(0xFF14101A), square = Color(0xFF1F1927), card = Color(0xFF241D2E), soft = Color(0xFF30273C), line = Color(0xFF43374F),
    ink = Color(0xFFF4EFF7), inkSoft = Color(0xFFB9AEC4),
    anor = Color(0xFFA32149), onAnor = Color(0xFFFFFFFF), anorText = Color(0xFFFF9DB4), pen = Color(0xFFA5B8FF),
    saffron = Color(0xFFF7B733), onSaffron = Color(0xFF2B1A00), saffronSoft = Color(0xFF4A3912),
    good = Color(0xFF7FDCA4), goodSoft = Color(0xFF173A28), bad = Color(0xFFFFB68A), badSoft = Color(0xFF4A2512),
)

/** The table is the same by day and by night. */
object Velvet {
    val base = Color(0xFF7B1733)
    val deep = Color(0xFF5C0F26)
    val thread = Color(0xFF8E2645)
    val text = Color(0xFFFFFFFF)
    val textSoft = Color(0xFFF3CBD6)
}

val LocalLook = staticCompositionLocalOf { DayLook }

val look: Look
    @Composable @ReadOnlyComposable get() = LocalLook.current

val Commissioner = FontFamily(
    Font(R.font.commissioner_400, FontWeight.Normal),
    Font(R.font.commissioner_600, FontWeight.SemiBold),
    Font(R.font.commissioner_800, FontWeight.ExtraBold),
)

/** Handwriting, only for what is written on the notebook page. */
val PenFont = FontFamily(Font(R.font.caveat_700, FontWeight.Bold))

object Words {
    private fun style(size: Int, weight: FontWeight, height: Int) =
        TextStyle(fontFamily = Commissioner, fontSize = size.sp, fontWeight = weight, lineHeight = height.sp, fontFeatureSettings = "tnum")

    val hero = style(32, FontWeight.ExtraBold, 36)
    val title = style(24, FontWeight.ExtraBold, 29)
    val head = style(19, FontWeight.ExtraBold, 24)
    val name = style(18, FontWeight.SemiBold, 23)
    val body = style(17, FontWeight.Normal, 25)
    val strong = style(17, FontWeight.SemiBold, 23)
    val small = style(15, FontWeight.Normal, 20)
    val tiny = style(13, FontWeight.SemiBold, 17)
    val button = style(18, FontWeight.ExtraBold, 22)
    val pen = TextStyle(fontFamily = PenFont, fontWeight = FontWeight.Bold, fontSize = 26.sp, lineHeight = 28.sp)
}

object Corners {
    val small = RoundedCornerShape(10.dp)
    val medium = RoundedCornerShape(14.dp)
    val large = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp)
}

@Composable
fun BurkozelTheme(dark: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    val l = if (dark) NightLook else DayLook
    val scheme = (if (dark) darkColorScheme() else lightColorScheme()).copy(
        primary = l.anor, onPrimary = l.onAnor, primaryContainer = l.soft, onPrimaryContainer = l.ink,
        secondary = l.pen, onSecondary = l.card, background = l.page, onBackground = l.ink, surface = l.card, onSurface = l.ink,
        surfaceVariant = l.soft, onSurfaceVariant = l.inkSoft, outline = l.line, outlineVariant = l.line, error = l.bad,
    )
    CompositionLocalProvider(LocalLook provides l) {
        MaterialTheme(colorScheme = scheme, shapes = Shapes(small = Corners.small, medium = Corners.medium, large = Corners.medium)) {
            androidx.compose.material3.ProvideTextStyle(Words.body.copy(color = l.ink), content)
        }
    }
}

/** Squared notebook paper. */
fun Modifier.paper(l: Look): Modifier = drawBehind {
    drawRect(l.page)
    val step = 22.dp.toPx()
    val w = 1.dp.toPx()
    var x = step
    while (x < size.width) {
        drawLine(l.square, Offset(x, 0f), Offset(x, size.height), w)
        x += step
    }
    var y = step
    while (y < size.height) {
        drawLine(l.square, Offset(0f, y), Offset(size.width, y), w)
        y += step
    }
}
