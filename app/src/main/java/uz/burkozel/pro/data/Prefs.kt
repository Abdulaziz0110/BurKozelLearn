package uz.burkozel.pro.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** What the user has chosen for the whole application. */
data class Options(
    /** Name shown to a friend; empty until it has been asked. */
    val name: String = "",
    val sound: Boolean = true,
    val vibration: Boolean = true,
    /** 0 slow, 1 usual, 2 fast. */
    val speed: Int = 1,
    /** 0 as in the phone, 1 light, 2 dark. */
    val theme: Int = 0,
    /** Last table with friends: for 2, 3, 4, or 4 in pairs. */
    val table: Int = 0,
    /** How each of the common games was played last: table (as above), strength of the bots, variant. */
    val games: Map<String, GameChoice> = emptyMap(),
) {
    fun game(kind: uz.burkozel.games.Kind): GameChoice = games[kind.name] ?: GameChoice(variant = if (kind == uz.burkozel.games.Kind.DURAK) 1 else 0)

    /** Duration of a movement relative to the usual one. */
    val tempo: Float get() = when (speed) { 0 -> 1.6f; 2 -> 0.6f; else -> 1f }
}

/** Last choice in a game: [table] 0..2 = 2..4 players, 3 = two pairs. */
data class GameChoice(val table: Int = 0, val level: Int = 1, val variant: Int = 1)

class Prefs(context: Context) {
    private val store = context.getSharedPreferences("options", Context.MODE_PRIVATE)
    private val flow = MutableStateFlow(
        Options(store.getString("name", "") ?: "", store.getBoolean("sound", true), store.getBoolean("vibration", true), store.getInt("speed", 1).coerceIn(0, 2), store.getInt("theme", 0).coerceIn(0, 2), store.getInt("table", 0).coerceIn(0, 3), read(store.getString("games", "") ?: ""))
    )
    val options: StateFlow<Options> = flow
    val now: Options get() = flow.value

    fun change(f: (Options) -> Options) {
        val o = f(flow.value)
        flow.value = o
        store.edit().putString("name", o.name).putBoolean("sound", o.sound).putBoolean("vibration", o.vibration).putInt("speed", o.speed).putInt("theme", o.theme).putInt("table", o.table)
            .putString("games", o.games.entries.joinToString(";") { (k, g) -> "$k,${g.table},${g.level},${g.variant}" }).apply()
    }

    private fun read(s: String): Map<String, GameChoice> = s.split(';').mapNotNull { g ->
        val p = g.split(',')
        val n = p.drop(1).mapNotNull { it.toIntOrNull() }
        if (n.size != 3) null else p[0] to GameChoice(n[0].coerceIn(0, 3), n[1].coerceIn(0, 2), n[2] and 3)
    }.toMap()

    /** Version that was opened last time, 0 on the first start. */
    var version: Int
        get() = store.getInt("version", 0)
        set(v) = store.edit().putInt("version", v).apply()
}
