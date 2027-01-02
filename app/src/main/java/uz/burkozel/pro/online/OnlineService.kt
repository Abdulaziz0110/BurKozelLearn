package uz.burkozel.pro.online

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import uz.burkozel.online.OnlineState
import uz.burkozel.online.Stage
import uz.burkozel.pro.BurkozelApp
import uz.burkozel.pro.MainActivity
import uz.burkozel.pro.R

/** Code as it is read aloud: 482 913. */
fun spaced(code: String): String = code.chunked(3).joinToString(" ")

/** Notifications of the online game. */
class Bell(private val context: Context) {
    private val manager = NotificationManagerCompat.from(context)

    fun prepare() {
        val quiet = NotificationChannel(QUIET, context.getString(R.string.ch_quiet), NotificationManager.IMPORTANCE_LOW)
        quiet.setShowBadge(false)
        manager.createNotificationChannels(listOf(quiet, NotificationChannel(LOUD, context.getString(R.string.ch_loud), NotificationManager.IMPORTANCE_HIGH)))
    }

    private fun open(): PendingIntent {
        val i = Intent(context, MainActivity::class.java).setAction(MainActivity.OPEN_TABLE).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        return PendingIntent.getActivity(context, 1, i, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    }

    private fun base(channel: String) = NotificationCompat.Builder(context, channel).setSmallIcon(R.drawable.ic_note_goat).setColor(0xFF7B1733.toInt()).setContentIntent(open())

    fun quiet(s: OnlineState?): Notification {
        val who = s?.friends?.joinToString(", ") { it.name }.orEmpty()
        val title = when {
            s == null || s.stage == Stage.JOINING -> context.getString(R.string.note_looking)
            s.stage == Stage.WAITING -> context.getString(R.string.note_waiting, spaced(s.code))
            s.stage == Stage.LOBBY -> context.getString(R.string.lobby_title)
            s.stage == Stage.PLAYING && s.look?.myTurn == true -> context.getString(R.string.note_turn)
            else -> context.getString(R.string.note_playing, who)
        }
        return base(QUIET).setContentTitle(title).setOngoing(true).setSilent(true).setShowWhen(false).build()
    }

    fun tell(n: News) {
        if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        val text = when (n) {
            is News.Came -> context.getString(R.string.news_came, n.friend)
            News.Started -> context.getString(R.string.news_started)
            News.MyTurn -> context.getString(R.string.note_turn)
            News.RoundOver -> context.getString(R.string.news_round)
            is News.Gone -> context.getString(R.string.news_gone, n.friend)
        }
        manager.notify(NEWS, base(LOUD).setContentTitle(text).setAutoCancel(true).setDefaults(NotificationCompat.DEFAULT_ALL).setPriority(NotificationCompat.PRIORITY_HIGH).build())
    }

    fun clear() = manager.cancel(NEWS)

    companion object {
        const val QUIET = "online"
        const val LOUD = "turn"
        const val ONGOING = 1
        const val NEWS = 2
    }
}

/** Keeps the connection while the player sends the code to his friend or looks at another application. */
class OnlineService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var lock: PowerManager.WakeLock? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val app = (application as BurkozelApp).container
        try {
            ServiceCompat.startForeground(this, Bell.ONGOING, app.bell.quiet(app.hub.state.value), if (Build.VERSION.SDK_INT >= 29) ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC else 0)
        } catch (e: IllegalStateException) {
            // the system does not allow it now: the game goes on while the application is on the screen
            stopSelf()
            return START_NOT_STICKY
        }
        if (lock == null) {
            lock = getSystemService(PowerManager::class.java)?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "burkozel:online")?.apply {
                setReferenceCounted(false)
                acquire(OnlineHub.SLEEP)
            }
            scope.launch {
                app.hub.state.map { Triple(it?.stage, it?.friends?.map { f -> f.name }, it?.look?.myTurn) }.distinctUntilChanged().collect {
                    val s = app.hub.state.value
                    if (s == null || s.stage == Stage.LEFT) stopSelf() else getSystemService(NotificationManager::class.java)?.notify(Bell.ONGOING, app.bell.quiet(s))
                }
            }
        } else lock?.acquire(OnlineHub.SLEEP)
        return START_NOT_STICKY
    }

    /** Android 15 limits the time of such services. */
    override fun onTimeout(startId: Int, fgsType: Int) = stopSelf()

    override fun onDestroy() {
        lock?.let { if (it.isHeld) it.release() }
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        fun start(context: Context) {
            try {
                ContextCompat.startForegroundService(context, Intent(context, OnlineService::class.java))
            } catch (e: IllegalStateException) {
                // only possible from the background
            }
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, OnlineService::class.java))
        }
    }
}
