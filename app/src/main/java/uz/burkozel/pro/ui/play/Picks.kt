package uz.burkozel.pro.ui.play

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import uz.burkozel.engine.Move
import uz.burkozel.games.Board
import uz.burkozel.games.Durak
import uz.burkozel.games.Ishon
import uz.burkozel.games.Kind
import uz.burkozel.games.Nine
import uz.burkozel.games.O108
import uz.burkozel.games.Pack
import uz.burkozel.games.Pirra
import uz.burkozel.pro.R
import uz.burkozel.pro.ui.parts.Labels

/** What a touch means in each game, the same with bots and with friends. */
object Picks {
    /** Cards of my hand that can be played now. */
    fun usable(b: Board): Long? = when {
        !b.myTurn -> null
        b.kind == Kind.ISHON -> if (b.moves.any { it.type == Ishon.BELIEVE }) 0L else null
        else -> b.moves.fold(0L) { a, m -> a or m.mask } and b.hand
    }

    /** New choice after touching a card. */
    fun tap(b: Board, chosen: Long, card: Int): Long {
        val bit = Pack.bit(card)
        val mine = Pack.has(b.hand, card)
        when (b.kind) {
            Kind.PIRRA -> {
                if (mine) return if (chosen and bit != 0L) 0L else b.moves.filter { it.mask and bit != 0L }.maxByOrNull { price(it.mask) }?.mask ?: bit
                val own = chosen and b.hand
                // a card of the table alone: the first card of the hand that can take it
                if (own == 0L) return b.moves.filter { it.type == Pirra.TAKE && it.mask and bit != 0L }.maxByOrNull { price(it.mask) }?.mask ?: 0L
                val next = chosen xor bit
                // touching another card of the same value changes the choice at once
                return if (b.moves.any { it.mask == next }) next else b.moves.filter { it.mask and own != 0L && it.mask and bit != 0L && chosen and bit == 0L }.minByOrNull { java.lang.Long.bitCount(it.mask xor chosen) }?.mask ?: next
            }
            Kind.ISHON -> if (mine) return if (chosen and bit != 0L || Pack.count(chosen) < 4) chosen xor bit else chosen
            Kind.DURAK -> {
                if (!mine) return chosen
                if (chosen and bit != 0L) return chosen xor bit
                val both = chosen or bit
                return if (b.moves.any { it.type == Durak.PUT && it.mask and both == both }) both else bit
            }
            else -> if (mine) return if (chosen and bit != 0L) 0L else bit
        }
        return chosen
    }

    private fun price(m: Long): Int {
        var v = 0
        Pack.each(m) { v += 10 + (if (Pack.suit(it) == Pack.CHILLAK) 9 else 0) + if (it == Pirra.TWO || it == Pirra.TEN) 60 else 0 }
        return v
    }

    /** Moves that fit the choice exactly, by their type. */
    fun ready(b: Board, chosen: Long): Map<Int, List<Move>> = if (!b.myTurn) emptyMap() else {
        val m = b.moves.filter { it.mask == chosen && it.mask != 0L }.groupBy { it.type }
        if (b.kind == Kind.ISHON && chosen != 0L) (6..14).map { Move(Ishon.PUT, chosen, it) }.filter { b.allows(it) }.let { if (it.isEmpty()) m else m + (Ishon.PUT to it) } else m
    }

    /** Moves without a card: to pass, to take, to draw. */
    fun bare(b: Board): List<Move> = if (b.myTurn) b.moves.filter { it.mask == 0L } else emptyList()

    /** The main button while nothing has been chosen. */
    fun usual(b: Board): Int? = when (b.kind) {
        Kind.DURAK -> if (b.turn == b.info[1]) Durak.BEAT else Durak.PUT
        Kind.PIRRA -> Pirra.LAY
        Kind.ISHON -> if (b.moves.any { it.type == Ishon.BELIEVE }) null else Ishon.PUT
        else -> if (b.moves.any { it.mask != 0L }) 0 else null
    }
}

@Composable
fun actionName(b: Board, type: Int): String = stringResource(
    when (b.kind) {
        Kind.DURAK -> when (type) { Durak.PUT -> if (b.table.isEmpty()) R.string.action_lead else R.string.act_throw; Durak.PASS -> R.string.act_enough; Durak.BEAT -> R.string.action_beat; Durak.TAKE -> R.string.act_take; else -> R.string.act_push }
        Kind.O108 -> when (type) { O108.PUT -> R.string.action_lead; O108.DRAW -> R.string.act_draw; else -> R.string.act_pass }
        Kind.PIRRA -> if (type == Pirra.TAKE) R.string.act_collect else R.string.act_lay
        Kind.ISHON -> when (type) { Ishon.PUT -> R.string.act_lay; Ishon.CALL -> R.string.act_doubt; else -> R.string.act_believe }
        Kind.NINE -> if (type == Nine.PUT) R.string.action_lead else R.string.act_pass
        Kind.BURKOZEL -> R.string.action_lead
    },
)

/** One line under the table that says what is expected from the player. */
@Composable
fun boardStatus(b: Board, names: List<String>): String = when {
    b.over -> ""
    !b.myTurn -> stringResource(R.string.status_thinking, names.getOrElse(b.turn) { "" })
    else -> stringResource(
        when (b.kind) {
            Kind.DURAK -> when {
                b.info[1] == 0 -> R.string.st_durak_beat
                b.table.isEmpty() -> R.string.st_durak_lead
                b.info[2] == 1 -> R.string.st_durak_more
                else -> R.string.st_durak_throw
            }
            Kind.O108 -> if (b.moves.any { it.mask != 0L }) (if (b.info[2] == 1) R.string.st_108_again else R.string.st_108) else if (b.moves.any { it.type == O108.DRAW }) R.string.st_108_draw else R.string.st_none
            Kind.PIRRA -> if (b.moves.any { it.type == Pirra.TAKE }) R.string.st_pirra_take else R.string.st_pirra_lay
            Kind.ISHON -> if (b.moves.any { it.type == Ishon.BELIEVE }) R.string.st_ishon_last else if (b.info[0] > 0) R.string.st_ishon else R.string.st_ishon_lead
            Kind.NINE -> if (b.moves.any { it.mask != 0L }) R.string.st_nine else R.string.st_none
            Kind.BURKOZEL -> R.string.status_lead
        },
    )
}

/** A move in words, for hints and questions. */
@Composable
fun playText(b: Board, m: Move, l: Labels): String {
    val own = Pack.list(m.mask and b.hand).joinToString(", ") { l.card(it) }
    return when (b.kind) {
        Kind.DURAK -> when (m.type) {
            Durak.PUT -> stringResource(if (b.table.isEmpty()) R.string.move_lead else R.string.mv_throw, own)
            Durak.PASS -> stringResource(R.string.mv_enough)
            Durak.BEAT -> stringResource(R.string.mv_beat, b.table.firstOrNull { it.slot == m.arg && it.layer == 0 }?.let { l.card(it.card) } ?: "", own)
            Durak.TAKE -> stringResource(R.string.mv_take)
            else -> stringResource(R.string.mv_push, own)
        }
        Kind.O108 -> when (m.type) {
            O108.PUT -> if (m.arg > 0) stringResource(R.string.mv_order, own, l.suitName(m.arg - 1)) else stringResource(R.string.move_lead, own)
            O108.DRAW -> stringResource(R.string.mv_draw)
            else -> stringResource(R.string.mv_pass)
        }
        Kind.PIRRA -> if (m.type == Pirra.LAY) stringResource(R.string.mv_lay, own) else stringResource(R.string.mv_collect, own, Pack.list(m.mask and b.hand.inv()).joinToString(", ") { l.card(it) })
        Kind.ISHON -> when (m.type) {
            Ishon.PUT -> stringResource(R.string.mv_claim, own, Pack.count(m.mask), l.value(m.arg))
            Ishon.CALL -> stringResource(R.string.act_doubt)
            else -> stringResource(R.string.act_believe)
        }
        else -> if (m.mask == 0L) stringResource(R.string.mv_pass) else stringResource(R.string.move_lead, own)
    }
}
