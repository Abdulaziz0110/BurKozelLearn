package uz.burkozel.games

import uz.burkozel.engine.Cards

/**
 * Cards of all games. 0..35 are the cards of Burkozel (see [Cards]), 36..51 add 2, 3, 4 and 5 of every suit for the full pack.
 * [value] is the natural order: 2..10, 11 = valet, 12 = dama, 13 = qirol, 14 = tuz.
 */
object Pack {
    const val JACK = 11
    const val QUEEN = 12
    const val KING = 13
    const val ACE = 14
    const val PIKA = 0
    const val CHILLAK = 1
    const val GISHT = 2
    const val CHERVI = 3
    private val VALUES = intArrayOf(6, 7, 8, 9, JACK, QUEEN, KING, 10, ACE)
    private val RANKS = intArrayOf(0, 1, 2, 3, 7, 4, 5, 6, 8)

    fun suit(c: Int): Int = if (c < 36) c / 9 else (c - 36) / 4
    fun value(c: Int): Int = if (c < 36) VALUES[c % 9] else 2 + (c - 36) % 4
    fun card(suit: Int, value: Int): Int = if (value >= 6) suit * 9 + RANKS[value - 6] else 36 + suit * 4 + value - 2

    fun all(size: Int): Long = (1L shl size) - 1
    fun bit(c: Int): Long = 1L shl c
    fun has(m: Long, c: Int): Boolean = m ushr c and 1L != 0L
    fun count(m: Long): Int = java.lang.Long.bitCount(m)

    inline fun each(m: Long, f: (Int) -> Unit) {
        var x = m
        while (x != 0L) {
            f(java.lang.Long.numberOfTrailingZeros(x))
            x = x and (x - 1)
        }
    }

    fun list(m: Long): List<Int> = ArrayList<Int>(count(m)).also { l -> each(m) { l.add(it) } }
    fun of(m: Long, value: Int): Long = masks[value] and m
    fun ofSuit(m: Long, suit: Int): Long = suits[suit] and m

    private val masks = LongArray(15) { v -> (0 until 52).filter { value(it) == v }.fold(0L) { a, c -> a or bit(c) } }
    private val suits = LongArray(4) { s -> (0 until 52).filter { suit(it) == s }.fold(0L) { a, c -> a or bit(c) } }
}
