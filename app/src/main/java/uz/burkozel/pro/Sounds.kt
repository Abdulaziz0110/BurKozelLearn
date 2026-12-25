package uz.burkozel.pro

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.SoundPool
import android.os.VibrationEffect
import android.os.Vibrator
import uz.burkozel.pro.data.Prefs
import uz.burkozel.pro.ui.table.Snd

/** Quiet sounds of cards. They follow the silent mode of the phone. */
class Sounds(private val context: Context, private val prefs: Prefs) {
    private val pool = SoundPool.Builder().setMaxStreams(6).setAudioAttributes(
        AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()
    ).build()
    private val ids = mapOf(
        Snd.DEAL to R.raw.s_deal, Snd.PLACE to R.raw.s_place, Snd.TAKE to R.raw.s_take, Snd.PICK to R.raw.s_pick, Snd.TRUMP to R.raw.s_trump,
        Snd.WIN to R.raw.s_win, Snd.TURN to R.raw.s_turn, Snd.REACT to R.raw.s_react, Snd.GOAT to R.raw.s_goat,
    ).mapValues { pool.load(context, it.value, 1) }
    private val audio = context.getSystemService(AudioManager::class.java)
    private val vibrator = context.getSystemService(Vibrator::class.java)

    fun play(s: Snd) {
        val o = prefs.now
        if (o.sound && audio?.ringerMode == AudioManager.RINGER_MODE_NORMAL) ids[s]?.let { pool.play(it, 0.8f, 0.8f, 1, 0, 1f) }
        if (o.vibration && audio?.ringerMode != AudioManager.RINGER_MODE_SILENT) when (s) {
            Snd.TURN -> buzz(35)
            Snd.TRUMP, Snd.GOAT -> buzz(60)
            else -> Unit
        }
    }

    private fun buzz(ms: Long) {
        if (vibrator?.hasVibrator() == true) vibrator.vibrate(VibrationEffect.createOneShot(ms, VibrationEffect.DEFAULT_AMPLITUDE))
    }
}
