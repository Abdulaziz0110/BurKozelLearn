package uz.burkozel.games

import uz.burkozel.engine.Ai
import uz.burkozel.engine.Events
import uz.burkozel.engine.Move
import uz.burkozel.engine.Round
import uz.burkozel.engine.TableView
import java.util.Random

/** Burkozel in the clothes of the common games; its rules stay in [Round]. */
class Goat(rules: Rules, val round: Round = Round()) : Deal(rules) {
    override val turn get() = round.turn
    override val over get() = round.over
    override val bura get() = round.buraPlayer

    fun start(deck: IntArray, first: Int) = round.dealFixed(deck, n, rules.teams, first)
    override fun moves() = Ai.candidates(round, round.turn)
    override fun legal(m: Move) = Ai.isLegal(round, round.turn, m)
    override fun play(m: Move) = Events.apply(round, m)
    override fun apply(m: Move) = Ai.apply(round, round.turn, m)
    override fun opening() = List(n) { listOf(Events.deal(round, it)) }
    override fun look(viewer: Int) = TableView.of(round, viewer)
    override fun copy() = Goat(rules, round.copy())
    override fun guess(viewer: Int, rnd: Random): Deal = Goat(rules, Round().also { Ai(rnd).determinize(round, viewer, it) })
    override fun quick(rnd: Random) = Ai(rnd).heuristic(round, round.turn)
    override fun gain(side: Int) = round.penalty(side)
    override fun points(side: Int) = round.sidePoints(side)
    override fun worth(seat: Int) = Ai.utility(round, seat)
}
