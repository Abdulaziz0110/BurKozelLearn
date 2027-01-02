package uz.burkozel.pro

import android.content.Context
import uz.burkozel.games.Pack

/** One page of a lesson: a thought, cards to look at, sometimes a question. */
class Slide(val title: String, val text: String, /** Groups of cards, -1 = back. */ val cards: List<List<Int>>, val check: Check?)

class Check(val question: String, val answers: List<String>, val right: Int, val why: String)

/** Lessons from assets/lessons.txt; the form of the file is explained in docs/STATUS.md. */
object Lessons {
    private var all: Map<String, List<Slide>>? = null

    fun of(context: Context, id: String): List<Slide> = (all ?: parse(context.assets.open("lessons.txt").bufferedReader().use { it.readText() }).also { all = it })[id].orEmpty()

    fun card(s: String): Int {
        if (s == "?") return -1
        val suit = "PCGH".indexOf(s.last())
        val value = when (val v = s.dropLast(1)) { "V" -> Pack.JACK; "D" -> Pack.QUEEN; "K" -> Pack.KING; "T" -> Pack.ACE; else -> v.toInt() }
        require(suit >= 0 && value in 2..14) { s }
        return Pack.card(suit, value)
    }

    /** Phones draw a lone heart as a coloured picture; this sign asks for an ordinary letter. */
    private val SUITS = Regex("[♠♣♦♥]")

    fun parse(source: String): Map<String, List<Slide>> {
        val text = source.replace(SUITS) { it.value + "\uFE0E" }
        val out = LinkedHashMap<String, List<Slide>>()
        for (lesson in text.split("\n=== ", "=== ").filter { it.isNotBlank() }) {
            val id = lesson.substringBefore('\n').trim()
            out[id] = lesson.substringAfter('\n').split(Regex("(?m)^# ")).filter { it.isNotBlank() }.map { slide(it) }
        }
        return out
    }

    private fun slide(s: String): Slide {
        val lines = s.trim().lines()
        val text = ArrayList<String>()
        var cards = emptyList<List<Int>>()
        var question = ""
        val answers = ArrayList<String>()
        var right = -1
        var why = ""
        for (l in lines.drop(1)) when {
            l.startsWith("[") -> cards = l.trim('[', ']').split('|').map { g -> g.trim().split(' ').map { card(it) } }
            l.startsWith("? ") -> question = l.drop(2)
            l.startsWith("+ ") -> {
                right = answers.size
                answers.add(l.drop(2))
            }
            l.startsWith("- ") -> answers.add(l.drop(2))
            l.startsWith("! ") -> why = l.drop(2)
            l.isNotBlank() -> text.add(l)
        }
        return Slide(lines[0], text.joinToString("\n"), cards, if (question.isEmpty()) null else Check(question, answers, right, why))
    }
}
