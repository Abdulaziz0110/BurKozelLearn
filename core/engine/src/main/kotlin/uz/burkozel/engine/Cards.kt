package uz.burkozel.engine

/**
 * Card id = suit * 9 + rank. Rank 0..8 = 6 7 8 9 V D K 10 T (T = ace).
 * Suits: 0 pika, 1 chillak, 2 g'isht, 3 chervi. Sets of cards are bit masks (bit c of a Long).
 */
object Cards {
    const val DECK = 36
    const val SIX = 0
    const val JACK = 4
    const val TEN = 7
    const val ACE = 8
    const val ALL: Long = (1L shl 36) - 1
    const val TOTAL_POINTS = 120
    private val POINTS = intArrayOf(0, 0, 0, 0, 2, 3, 4, 10, 11)

    fun suit(c: Int): Int = c / 9
    fun rank(c: Int): Int = c % 9
    fun points(c: Int): Int = POINTS[c % 9]
    fun pointsOfRank(r: Int): Int = POINTS[r]
    fun card(suit: Int, rank: Int): Int = suit * 9 + rank
    fun bit(c: Int): Long = 1L shl c
    fun suitMask(s: Int): Long = 0x1FFL shl (s * 9)
    fun count(m: Long): Int = java.lang.Long.bitCount(m)
    fun has(m: Long, c: Int): Boolean = (m and bit(c)) != 0L
    fun lowest(m: Long): Int = if (m == 0L) -1 else java.lang.Long.numberOfTrailingZeros(m)

    fun pointsOf(m: Long): Int {
        var p = 0
        var x = m
        while (x != 0L) {
            val c = java.lang.Long.numberOfTrailingZeros(x)
            p += POINTS[c % 9]
            x = x and (x - 1)
        }
        return p
    }

    fun list(m: Long): IntArray {
        val r = IntArray(count(m))
        var k = 0
        var x = m
        while (x != 0L) {
            r[k++] = java.lang.Long.numberOfTrailingZeros(x)
            x = x and (x - 1)
        }
        return r
    }

    fun maskOf(vararg cards: Int): Long {
        var m = 0L
        for (c in cards) m = m or bit(c)
        return m
    }

    /** All aces and tens. */
    val HIGH: Long = run {
        var m = 0L
        for (s in 0 until 4) m = m or bit(card(s, ACE)) or bit(card(s, TEN))
        m
    }

    /** true if card d beats card a under trump t */
    fun beatsCard(d: Int, a: Int, t: Int): Boolean {
        val sd = d / 9
        val sa = a / 9
        if (sd == sa) return d % 9 > a % 9
        return sd == t
    }

    /** true if every card of att is beaten by a distinct card of def (same size, 1..4 cards) */
    fun beats(def: Long, att: Long, t: Int): Boolean {
        val a = list(att)
        val d = list(def)
        if (a.size != d.size || a.isEmpty() || a.size > 4) return false
        return match(a, d, 0, 0, t)
    }

    private fun match(a: IntArray, d: IntArray, i: Int, used: Int, t: Int): Boolean {
        if (i == a.size) return true
        for (j in d.indices) {
            if (used and (1 shl j) == 0 && beatsCard(d[j], a[i], t) && match(a, d, i + 1, used or (1 shl j), t)) return true
        }
        return false
    }

    /** Sum of the n largest point values among the cards of m. */
    fun maxPointsOfAny(m: Long, n: Int): Int {
        val v = list(m).map { points(it) }.sortedDescending()
        var s = 0
        for (i in 0 until minOf(n, v.size)) s += v[i]
        return s
    }
}
