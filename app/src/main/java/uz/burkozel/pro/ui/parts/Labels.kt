package uz.burkozel.pro.ui.parts

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import uz.burkozel.engine.Cards
import uz.burkozel.games.Pack
import uz.burkozel.pro.R
import java.util.Locale

/** Names of cards and players, usable from plain (non-composable) code. */
class Labels(
    private val ranks: Array<String>,
    private val rankNames: Array<String>,
    private val suits: Array<String>,
    private val suitNames: Array<String>,
    private val players: List<String>,
    private val partner: String,
    private val us: String,
    private val them: String,
) {
    private fun at(c: Int) = if (c < 36) Cards.rank(c) else 9 + (c - 36) % 4
    fun card(c: Int): String = ranks[at(c)] + suits[Pack.suit(c)]
    fun rank(c: Int): String = ranks[at(c)]

    /** Letter and name of a value, 2..14. */
    fun value(v: Int): String = rank(Pack.card(0, v))
    fun valueName(v: Int): String = rankNames[at(Pack.card(0, v))]
    fun cards(m: Long): String = Cards.list(m).sortedByDescending { it }.joinToString(", ") { card(it) }
    fun suit(s: Int): String = suits[s]
    fun suitName(s: Int): String = suitNames[s]
    fun player(p: Int, teams: Boolean): String = if (teams && p == 2) partner else players[p]

    /** Name of a side of the score: a player or a pair. */
    fun side(p: Int, teams: Boolean): String = if (!teams) players[p] else if (p == 0) us else them

    /** For a screen reader: "pika tuz". */
    fun speak(c: Int): String = suitNames[Pack.suit(c)] + " " + rankNames[at(c)]
}

/** [players] at the table: a single opponent has no number. */
@Composable
fun rememberLabels(players: Int = 2): Labels {
    val ranks = stringArrayResource(R.array.rank_labels)
    val rankNames = stringArrayResource(R.array.rank_names)
    val suits = stringArrayResource(R.array.suit_symbols)
    val names = stringArrayResource(R.array.suit_names)
    val all = stringArrayResource(R.array.player_names)
    val single = stringResource(R.string.single_bot)
    val partner = stringResource(R.string.partner_name)
    val us = stringResource(R.string.team_us)
    val them = stringResource(R.string.team_them)
    return remember(players, single) { Labels(ranks, rankNames, suits, names, if (players == 2) listOf(all[0], single) else all.toList(), partner, us, them) }
}

fun fmt1(v: Double): String = String.format(Locale.US, "%.1f", v).replace('.', ',')
