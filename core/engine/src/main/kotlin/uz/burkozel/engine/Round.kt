package uz.burkozel.engine

import java.util.Random

/**
 * One deal of Burkozel (36 cards, 2-4 players, solo or 2x2 teams), with the information model:
 * who has seen which card. Face-down cards are hidden from everybody except the player who threw them
 * (and, if [buriedVisibleToTaker] is on, the trick winner).
 */
class Round {
    var n = 2
    var handSize = 5
    var teams = false
    var buriedVisibleToTaker = false

    val hand = LongArray(4)
    val stock = IntArray(36)
    var stockLen = 0
    var stockPos = 0
    var trumpCard = -1          // open card under the stock (until drawn)
    var trump = 0               // current trump suit
    var hDrawn = false          // last hidden card drawn (trump changed to its suit)
    var hCard = -1
    var trumpChanger = -1

    val taken = LongArray(4)
    val takenDown = LongArray(4)
    val knownHeld = LongArray(4)  // cards everybody knows are in that hand
    val ownDown = LongArray(4)    // cards a player threw face down himself
    var seenUp = 0L               // cards played face up
    var publicDown = 0L           // buried cards everybody knew before they were buried
    val cardsDrawn = IntArray(4)

    // trick state
    var leader = 0
    var turn = 0
    var k = 0
    var best = 0
    var bestMask = 0L
    val played = LongArray(4)
    val up = BooleanArray(4)
    var participants = 0
    var trickActive = false
    var lastWinner = -1
    var lastLeader = -1
    var trickNo = 0

    var over = false
    var buraPlayer = -1

    // observations of face-down answers (for inference about hidden hands)
    val obsPlayer = IntArray(MAX_OBS)
    val obsAttack = LongArray(MAX_OBS)
    val obsTrump = IntArray(MAX_OBS)
    val obsPoints = IntArray(MAX_OBS)
    val obsDrawn = IntArray(MAX_OBS)
    var obsCount = 0

    // ------------------------------------------------------------------ setup
    fun deal(rnd: Random, players: Int, teamPlay: Boolean, firstLeader: Int) {
        val deck = IntArray(36) { it }
        for (i in 35 downTo 1) {
            val j = rnd.nextInt(i + 1)
            val t = deck[i]; deck[i] = deck[j]; deck[j] = t
        }
        dealFixed(deck, players, teamPlay, firstLeader)
    }

    /** Deals from a given deck order: hands round-robin, the rest is the stock (last card = hidden). */
    fun dealFixed(deck: IntArray, players: Int, teamPlay: Boolean, firstLeader: Int) {
        n = players
        teams = teamPlay && players == 4
        handSize = if (players == 4) 4 else 5
        for (i in 0 until 4) {
            hand[i] = 0; taken[i] = 0; takenDown[i] = 0; knownHeld[i] = 0; ownDown[i] = 0
            played[i] = 0; up[i] = false; cardsDrawn[i] = 0
        }
        var p = 0
        repeat(handSize) {
            for (i in 0 until n) hand[i] = hand[i] or Cards.bit(deck[p++])
        }
        stockLen = 36 - p
        for (i in 0 until stockLen) stock[i] = deck[p + i]
        stockPos = 0
        trumpCard = stock[stockLen - 2]
        trump = Cards.suit(trumpCard)
        hDrawn = false
        hCard = -1
        trumpChanger = -1
        seenUp = 0
        publicDown = 0
        leader = firstLeader % n
        turn = leader
        trickActive = false
        lastWinner = -1
        lastLeader = -1
        trickNo = 0
        over = false
        buraPlayer = -1
        obsCount = 0
    }

    fun copyFrom(o: Round, withObs: Boolean = false) {
        n = o.n; handSize = o.handSize; teams = o.teams; buriedVisibleToTaker = o.buriedVisibleToTaker
        System.arraycopy(o.hand, 0, hand, 0, 4)
        System.arraycopy(o.stock, 0, stock, 0, 36)
        stockLen = o.stockLen; stockPos = o.stockPos
        trumpCard = o.trumpCard; trump = o.trump; hDrawn = o.hDrawn; hCard = o.hCard; trumpChanger = o.trumpChanger
        System.arraycopy(o.taken, 0, taken, 0, 4)
        System.arraycopy(o.takenDown, 0, takenDown, 0, 4)
        System.arraycopy(o.knownHeld, 0, knownHeld, 0, 4)
        System.arraycopy(o.ownDown, 0, ownDown, 0, 4)
        System.arraycopy(o.cardsDrawn, 0, cardsDrawn, 0, 4)
        seenUp = o.seenUp; publicDown = o.publicDown
        leader = o.leader; turn = o.turn; k = o.k; best = o.best; bestMask = o.bestMask
        System.arraycopy(o.played, 0, played, 0, 4)
        System.arraycopy(o.up, 0, up, 0, 4)
        participants = o.participants; trickActive = o.trickActive
        lastWinner = o.lastWinner; lastLeader = o.lastLeader; trickNo = o.trickNo
        over = o.over; buraPlayer = o.buraPlayer
        if (withObs) {
            obsCount = o.obsCount
            System.arraycopy(o.obsPlayer, 0, obsPlayer, 0, obsCount)
            System.arraycopy(o.obsAttack, 0, obsAttack, 0, obsCount)
            System.arraycopy(o.obsTrump, 0, obsTrump, 0, obsCount)
            System.arraycopy(o.obsPoints, 0, obsPoints, 0, obsCount)
            System.arraycopy(o.obsDrawn, 0, obsDrawn, 0, obsCount)
        } else {
            obsCount = 0
        }
    }

    fun copy(): Round {
        val r = Round()
        r.copyFrom(this, true)
        return r
    }

    // ------------------------------------------------------------------ queries
    fun team(p: Int): Int = if (teams) p % 2 else p

    fun trumpInStock(): Boolean = stockPos <= stockLen - 2

    fun stockLeft(): Int = stockLen - stockPos

    /** Points lying on the table in the current (or just finished) trick. */
    fun tablePoints(): Int {
        var s = 0
        for (i in 0 until n) s += Cards.pointsOf(played[i])
        return s
    }

    /** Largest number of cards that may be led now. */
    fun maxLead(): Int {
        var m = 99
        for (i in 0 until n) {
            val c = Cards.count(hand[i])
            if (c in 1 until m) m = c
        }
        return if (m == 99) 0 else minOf(m, 4)
    }

    fun canSwap(p: Int): Boolean {
        if (over || trickActive || turn != p || !trumpInStock() || Cards.rank(trumpCard) != Cards.ACE) return false
        return hand[p] and Cards.bit(Cards.card(Cards.suit(trumpCard), Cards.SIX)) != 0L
    }

    fun hasBura(p: Int): Boolean = Cards.count(hand[p] and Cards.suitMask(trump)) >= 4

    fun canDeclareBura(p: Int): Boolean = !over && !trickActive && turn == p && hasBura(p)

    fun isLegalLead(p: Int, m: Long): Boolean {
        if (over || trickActive || turn != p || m == 0L || m and hand[p].inv() != 0L) return false
        if (Cards.count(m) > maxLead()) return false
        val s = Cards.suit(Cards.lowest(m))
        return m and Cards.suitMask(s).inv() == 0L
    }

    fun isLegalResponse(p: Int, m: Long, faceUp: Boolean): Boolean {
        if (over || !trickActive || turn != p || m and hand[p].inv() != 0L || Cards.count(m) != k) return false
        return if (faceUp) Cards.beats(m, bestMask, trump) else mayThrow(p)
    }

    /** Whoever can beat has to beat. Cards go face down only without an answer, or onto a trick the partner is winning. */
    fun mayThrow(p: Int): Boolean = teams && team(best) == team(p) || Ai.cheapestBeat(hand[p], bestMask, trump) == 0L

    /** Cards whose position the viewer knows (own hand, face-up cards, own buried cards, public facts). */
    fun knownTo(viewer: Int): Long {
        var known = hand[viewer] or seenUp or ownDown[viewer] or publicDown
        if (buriedVisibleToTaker) known = known or takenDown[viewer]
        for (i in 0 until n) if (i != viewer) known = known or (knownHeld[i] and hand[i])
        if (trumpInStock()) known = known or Cards.bit(stock[stockLen - 2])
        return known
    }

    /** Cards the viewer has not seen and whose place he does not know. */
    fun unknownTo(viewer: Int): Long = Cards.ALL and knownTo(viewer).inv()

    /** Buried cards in pile w whose identity the viewer knows. */
    fun pinnedDown(viewer: Int, w: Int): Long {
        var keep = takenDown[w] and (ownDown[viewer] or publicDown)
        if (buriedVisibleToTaker && w == viewer) keep = takenDown[w]
        return keep
    }

    // ------------------------------------------------------------------ actions
    fun swap(p: Int) {
        val six = Cards.card(Cards.suit(trumpCard), Cards.SIX)
        val ace = trumpCard
        hand[p] = (hand[p] and Cards.bit(six).inv()) or Cards.bit(ace)
        knownHeld[p] = (knownHeld[p] or Cards.bit(ace)) and Cards.bit(six).inv()
        stock[stockLen - 2] = six
        trumpCard = six
    }

    fun declareBura(p: Int) {
        var rest = 0L
        for (i in 0 until n) { rest = rest or hand[i]; hand[i] = 0 }
        for (i in stockPos until stockLen) rest = rest or Cards.bit(stock[i])
        stockPos = stockLen
        taken[p] = taken[p] or rest
        seenUp = seenUp or rest
        buraPlayer = p
        over = true
    }

    fun lead(p: Int, m: Long) {
        k = Cards.count(m)
        participants = 0
        for (i in 0 until n) {
            played[i] = 0
            up[i] = false
            if (hand[i] != 0L) participants = participants or (1 shl i)
        }
        play(p, m, true)
        best = p
        bestMask = m
        leader = p
        trickActive = true
        advance(p)
    }

    fun respond(p: Int, m: Long, faceUp: Boolean) {
        if (!faceUp) recordObservation(p)
        val wasPublic = m and knownHeld[p]
        play(p, m, faceUp)
        if (faceUp) {
            best = p
            bestMask = m
        } else {
            ownDown[p] = ownDown[p] or m
            publicDown = publicDown or wasPublic
        }
        advance(p)
    }

    private fun recordObservation(p: Int) {
        if (obsCount >= MAX_OBS) return
        if (teams && team(best) == team(p)) return // throwing onto the partner's trick says nothing
        obsPlayer[obsCount] = p
        obsAttack[obsCount] = bestMask
        obsTrump[obsCount] = trump
        obsPoints[obsCount] = tablePoints()
        obsDrawn[obsCount] = cardsDrawn[p]
        obsCount++
    }

    private fun play(p: Int, m: Long, faceUp: Boolean) {
        hand[p] = hand[p] and m.inv()
        knownHeld[p] = knownHeld[p] and m.inv()
        played[p] = m
        up[p] = faceUp
        if (faceUp) seenUp = seenUp or m
    }

    private fun advance(p: Int) {
        var q = p
        for (i in 0 until n) {
            q = (q + 1) % n
            if (q == leader) { finishTrick(); return }
            if (participants and (1 shl q) != 0) { turn = q; return }
        }
        finishTrick()
    }

    private fun finishTrick() {
        val w = best
        var all = 0L
        for (i in 0 until n) {
            all = all or played[i]
            if (!up[i]) takenDown[w] = takenDown[w] or played[i]
        }
        taken[w] = taken[w] or all
        lastWinner = w
        lastLeader = leader
        trickActive = false
        trickNo++
        leader = w
        turn = w
        draw(w)
        var withCards = 0
        var holder = -1
        for (i in 0 until n) if (hand[i] != 0L) { withCards++; holder = i }
        if (stockLeft() == 0 && withCards <= 1) {
            if (holder >= 0) {
                taken[holder] = taken[holder] or hand[holder]
                seenUp = seenUp or hand[holder]
                hand[holder] = 0
            }
            over = true
            return
        }
        if (hand[w] == 0L) {
            for (i in 1..n) {
                val q = (w + i) % n
                if (hand[q] != 0L) { leader = q; turn = q; break }
            }
        }
    }

    /** Players fill their hands one card at a time, starting with the trick winner. */
    private fun draw(w: Int) {
        var any = true
        while (any && stockPos < stockLen) {
            any = false
            for (i in 0 until n) {
                if (stockPos >= stockLen) break
                val q = (w + i) % n
                if (Cards.count(hand[q]) >= handSize) continue
                val pos = stockPos++
                val c = stock[pos]
                hand[q] = hand[q] or Cards.bit(c)
                cardsDrawn[q]++
                any = true
                if (pos == stockLen - 2) knownHeld[q] = knownHeld[q] or Cards.bit(c)
                if (pos == stockLen - 1) {
                    knownHeld[q] = knownHeld[q] or Cards.bit(c)
                    hDrawn = true
                    hCard = c
                    trumpChanger = q
                    trump = Cards.suit(c)
                }
            }
        }
    }

    /**
     * Who would receive the hidden last card if player w won the current trick and everybody played k cards.
     * Returns -1 if the stock would not run out after that trick.
     */
    fun hiddenReceiverIf(w: Int, kk: Int): Int {
        val counts = IntArray(n)
        for (i in 0 until n) {
            val c = Cards.count(hand[i])
            counts[i] = if (c > 0) c - minOf(kk, c) else 0
        }
        var pos = stockPos
        var any = true
        while (any && pos < stockLen) {
            any = false
            for (i in 0 until n) {
                if (pos >= stockLen) break
                val q = (w + i) % n
                if (counts[q] >= handSize) continue
                counts[q]++
                if (pos == stockLen - 1) return q
                pos++
                any = true
            }
        }
        return -1
    }

    // ------------------------------------------------------------------ scoring
    fun sidePoints(p: Int): Int {
        if (!teams) return Cards.pointsOf(taken[p])
        val t = p % 2
        return Cards.pointsOf(taken[t]) + Cards.pointsOf(taken[t + 2])
    }

    fun penalty(p: Int): Int = penaltyFor(sidePoints(p))

    /** Points of side p that the viewer can see (taken face up or known buried cards). */
    fun visibleSidePoints(viewer: Int, p: Int): Int {
        val known = knownTo(viewer)
        if (!teams) return Cards.pointsOf(taken[p] and known)
        val t = p % 2
        return Cards.pointsOf((taken[t] or taken[t + 2]) and known)
    }

    /** Number of buried cards in side p's piles whose identity the viewer does not know. */
    fun unknownBuriedCount(viewer: Int, p: Int): Int {
        val owners = if (teams) intArrayOf(p % 2, p % 2 + 2) else intArrayOf(p)
        var s = 0
        for (w in owners) s += Cards.count(takenDown[w] and pinnedDown(viewer, w).inv())
        return s
    }

    companion object {
        const val MAX_OBS = 48

        fun penaltyFor(pts: Int): Int = when {
            pts == 0 -> 6
            pts < 30 -> 4
            pts < 60 -> 2
            else -> 0
        }

        /** Next point threshold that lowers the penalty, or -1 if already safe. */
        fun nextThreshold(pts: Int): Int = when {
            pts == 0 -> 1
            pts < 30 -> 30
            pts < 60 -> 60
            else -> -1
        }
    }
}
