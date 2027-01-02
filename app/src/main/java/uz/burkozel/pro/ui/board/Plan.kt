package uz.burkozel.pro.ui.board

import uz.burkozel.games.Kind
import uz.burkozel.pro.ui.table.Pose
import kotlin.math.ceil

/** Where everything lies in the common games, on a table of w x h dp. */
data class Plan(val w: Float, val h: Float, val n: Int, val kind: Kind) {
    val width: Float = minOf((w - 24) / 4.9f, h * 0.15f).coerceIn(44f, 86f)
    val height: Float = width * RATIO

    /** Backs of the cards of the others. */
    val small = 0.42f
    private val seatY = 12f + height * small / 2

    /** Below the names of the others. */
    val top = seatY + height * small / 2 + 25f

    /** Cards of a big hand lie in two or three rows. */
    fun rows(count: Int): Int = when { count <= 10 -> 1; count <= 22 -> 2; else -> 3 }
    private fun rowGap(count: Int) = height * (if (rows(count) == 3) 0.36f else 0.46f)
    fun handTop(count: Int): Float = h - 10f - height - (rows(count) - 1) * rowGap(count)

    fun hand(k: Int, count: Int): Pose {
        val r = rows(count)
        val per = ceil(count / r.toFloat()).toInt().coerceAtLeast(1)
        val row = (k / per).coerceAtMost(r - 1)
        val inRow = if (row == r - 1) count - per * (r - 1) else per
        val i = k - row * per
        val step = if (inRow <= 1) 0f else minOf(width * 0.94f, (w - 24 - width) / (inRow - 1))
        val off = i - (inRow - 1) / 2f
        // the ends of a long fan hang down only a little
        val edge = (inRow - 1) / 2f
        val bend = if (r == 1) minOf(1f, 7f / (edge * edge * 1.2f).coerceAtLeast(0.1f)) else 0f
        return Pose(w / 2 + off * step, handTop(count) + height / 2 + row * rowGap(count) + off * off * 1.2f * bend, off * 2f * (if (r == 1) minOf(1f, 5f / (edge * 2f).coerceAtLeast(0.1f)) else 0f), 1f)
    }

    fun seat(p: Int): Pair<Float, Float> = when (n) {
        2 -> w / 2 to seatY
        3 -> (if (p == 1) w * 0.24f else w * 0.76f) to seatY
        else -> (when (p) { 1 -> w * 0.17f; 2 -> w * 0.5f; else -> w * 0.83f }) to seatY
    }

    fun from(p: Int): Pose = if (p == 0) Pose(w / 2, h - height / 2, 0f, 1f) else seat(p).let { Pose(it.first, it.second, 0f, small) }

    /** The part of the table between the names and my hand; [count] = cards in my hand. */
    private fun bottom(count: Int) = handTop(count) - 22f
    private fun middle(count: Int) = (top + bottom(count)) / 2
    private val side = 0.62f

    fun stock(count: Int): Pose = when (kind) {
        Kind.O108 -> Pose(w / 2 - width * 0.95f, middle(count), 0f, 1.06f)
        Kind.PIRRA -> Pose(12f + width * 0.25f, bottom(count) - height * 0.26f, 0f, 0.5f)
        else -> Pose(14f + width * side * 0.5f, middle(count), 0f, side)
    }

    fun open(count: Int): Pose = stock(count).let { Pose(it.x + width * side * 0.42f, it.y, 90f, side) }

    fun heap(count: Int): Pose = when (kind) {
        Kind.ISHON -> Pose(w - 12f - width * 0.25f, top + height * 0.25f, 8f, 0.5f)
        else -> Pose(w + width * 0.12f, middle(count), 14f, side)
    }

    fun pile(p: Int, count: Int): Pose = if (p == 0) Pose(w - 12f - width * 0.25f, bottom(count) - height * 0.26f, 0f, 0.5f) else from(p).copy(size = small * 0.8f)

    /** [slots] = number of places that are needed now. */
    fun table(slot: Int, layer: Int, slots: Int, count: Int): Pose {
        val b = bottom(count)
        val room = b - top
        return when (kind) {
            Kind.DURAK -> {
                val left = 14f + width * side * 1.5f + 10f
                val wide = w - left - 8f
                val cols = if (slots <= 2) 2 else 3
                val rows = if (slots <= 3) 1 else 2
                val k = minOf(0.92f, wide / cols / (width * 1.3f), room / rows / (height * 1.24f))
                val cw = wide / cols
                val ch = minOf(room / rows, height * k * 1.35f)
                val x = left + cw * (slot % cols + 0.5f) - width * k * 0.13f
                val y = (top + b) / 2 + (slot / cols - (rows - 1) / 2f) * ch - height * k * 0.1f
                if (layer == 0) Pose(x, y, -2f, k) else Pose(x + width * k * 0.27f, y + height * k * 0.2f, 7f, k)
            }
            Kind.O108 -> Pose(w / 2 + width * 0.62f + (layer % 3 - 1) * 2f, middle(count) + (layer % 2) * 2f, ((layer * 37) % 11 - 5).toFloat(), 1.16f)
            Kind.PIRRA -> {
                val cols = when { slots <= 4 -> minOf(slots, 4).coerceAtLeast(2); slots <= 8 -> 4; else -> 5 }
                val rows = ceil(slots / cols.toFloat()).toInt().coerceAtLeast(1)
                val high = room - height * 0.3f
                val k = minOf(1f, (w - 20f) / cols / (width * 1.1f), high / rows / (height * 1.06f))
                val x = w / 2 + (slot % cols - (cols - 1) / 2f) * width * k * 1.1f
                val y = top + high / 2 + (slot / cols - (rows - 1) / 2f) * height * k * 1.06f
                if (layer == 0) Pose(x, y, 0f, k) else Pose(x + width * k * 0.16f, y + height * k * 0.2f, 6f, k)
            }
            Kind.NINE -> {
                val k = minOf(1f, (w - 24f) / 4 / (width * 1.1f), room / (height * 2.3f))
                val step = (room - height * k) / 8
                val cw = (w - 16f) / 4
                // the tuz lies above, the six below
                Pose(8f + cw * (slot / 9 + 0.5f), top + height * k / 2 + (8 - slot % 9) * step, 0f, k)
            }
            else -> if (slot == 1) Pose(w / 2 + (layer % 4 - 1.5f) * width * 0.72f, middle(count) + height * 0.1f, 0f, 1f)
            else Pose(w / 2 + ((layer * 53) % 41 - 20) * 0.9f, middle(count) + ((layer * 31) % 23 - 11) * 0.8f, ((layer * 47) % 50 - 25).toFloat(), 0.86f)
        }
    }

    companion object {
        const val RATIO = 1.46f
    }
}
