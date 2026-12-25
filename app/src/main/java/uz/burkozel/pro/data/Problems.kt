package uz.burkozel.pro.data

import android.content.Context
import android.os.Build
import uz.burkozel.pro.BuildConfig
import java.io.File
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Keeps the last failure so that it can be copied and sent. Nothing personal gets into it. */
class Problems(context: Context) {
    private val file = File(context.filesDir, "problem.txt")

    fun watchCrashes() {
        val old = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { t, e ->
            record("Yopilib qolish", e)
            old?.uncaughtException(t, e)
        }
    }

    fun record(where: String, e: Throwable) {
        try {
            val time = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date())
            file.writeText("$time  ${BuildConfig.VERSION_NAME}\n$where\n" + e.stackTraceToString().lineSequence().take(LINES).joinToString("\n"))
        } catch (x: IOException) {
            // nothing more can be done while the application is failing
        }
    }

    /** [extra] = what the other parts of the application say about themselves. */
    fun report(extra: String = ""): String {
        val last = try {
            if (file.isFile) file.readText() else ""
        } catch (e: IOException) {
            ""
        }
        return "Burkozel ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE}), Android ${Build.VERSION.RELEASE}, ${Build.MANUFACTURER} ${Build.MODEL}\n" + last.ifEmpty { "Xato yozilmagan" } + (if (extra.isEmpty()) "" else "\n" + extra)
    }

    private companion object {
        const val LINES = 40
    }
}
