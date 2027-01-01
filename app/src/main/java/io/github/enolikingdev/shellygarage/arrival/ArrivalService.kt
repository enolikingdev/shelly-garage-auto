package io.github.enolikingdev.shellygarage.arrival

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.provider.Settings
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import io.github.enolikingdev.shellygarage.R

/** Runs only while a chosen car is connected (or for a trial) and asks once on arrival. */
class ArrivalService : Service(), LocationListener {

    private lateinit var store: ArrivalStore
    private lateinit var locations: LocationManager
    private val handler = Handler(Looper.getMainLooper())
    private var detector: ArrivalDetector? = null
    private var gate: Location? = null
    private var interval = 0L
    private var trialLock: PowerManager.WakeLock? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        store = ArrivalStore(this)
        locations = getSystemService(LocationManager::class.java)
        createChannels()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        try {
            ServiceCompat.startForeground(
                this, ID_WATCH, watchNotification(), ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION
            )
        } catch (e: RuntimeException) { // e.g. the location permission is missing
            store.log("A figyelés nem indult el: ${e.javaClass.simpleName}")
            stopSelf()
            return START_NOT_STICKY
        }
        if (intent?.action == ACTION_TRIAL) scheduleTrial() else watch()
        return START_NOT_STICKY
    }

    private fun watch() {
        if (detector != null) return
        val target = store.gate
        if (target == null) {
            store.log("Nincs megadva a garázs helye")
            stopSelf()
            return
        }
        gate = target
        detector = ArrivalDetector(store.radiusMeters.toFloat())
        requestUpdates(2_000)
    }

    @SuppressLint("MissingPermission") // SecurityException is handled
    private fun requestUpdates(millis: Long) {
        if (millis == interval) return
        interval = millis
        try {
            locations.removeUpdates(this)
            locations.requestLocationUpdates(
                LocationManager.GPS_PROVIDER, millis, 0f, this, Looper.getMainLooper()
            )
        } catch (e: RuntimeException) {
            store.log("Nincs helymeghatározás: ${e.javaClass.simpleName}")
            stopSelf()
        }
    }

    override fun onLocationChanged(location: Location) {
        val target = gate ?: return
        val distance = location.distanceTo(target)
        val accuracy = if (location.hasAccuracy()) location.accuracy else Float.MAX_VALUE
        if (detector?.onLocation(distance, accuracy) == true) {
            store.log("Megérkezés, ${distance.toInt()} m-re a garázstól")
            ask(trial = false)
        }
        requestUpdates(ArrivalDetector.intervalMillis(distance, store.radiusMeters.toFloat()))
    }

    // Needed on API levels where these have no default implementation.
    override fun onProviderEnabled(provider: String) = Unit
    override fun onProviderDisabled(provider: String) = store.log("A GPS ki van kapcsolva")
    @Deprecated("Deprecated in Java")
    override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) = Unit

    /** Lets the user lock the phone first, so the trial matches real use. */
    private fun scheduleTrial() {
        store.log("Próba $TRIAL_SECONDS mp múlva")
        trialLock?.takeIf { it.isHeld }?.release()
        trialLock = getSystemService(PowerManager::class.java)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "shellygarage:trial")
            .apply { acquire((TRIAL_SECONDS + 10) * 1000L) }
        handler.removeCallbacksAndMessages(null)
        handler.postDelayed({
            ask(trial = true)
            if (detector == null) handler.postDelayed({ if (detector == null) stopSelf() }, 5_000)
        }, TRIAL_SECONDS * 1000L)
    }

    private fun ask(trial: Boolean) {
        val open = AskActivity.intent(this, trial)
        val tap = PendingIntent.getActivity(
            this, 1, open, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        getSystemService(NotificationManager::class.java).notify(
            ID_ASK,
            NotificationCompat.Builder(this, CHANNEL_ASK)
                .setSmallIcon(R.drawable.ic_garage)
                .setContentTitle(getString(R.string.ask_question))
                .setContentText(getString(R.string.ask_tap))
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setContentIntent(tap)
                .setAutoCancel(true)
                .setTimeoutAfter(AskActivity.VALID_MILLIS)
                .build()
        )
        // The microphone only works from a visible screen; "display over other apps" allows opening it.
        if (Settings.canDrawOverlays(this)) startActivity(open)
        else store.log("Nem ugorhat fel a kérdés: hiányzik a megjelenítési engedély")
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        locations.removeUpdates(this)
        trialLock?.takeIf { it.isHeld }?.release()
        super.onDestroy()
    }

    private fun watchNotification(): Notification =
        NotificationCompat.Builder(this, CHANNEL_WATCH)
            .setSmallIcon(R.drawable.ic_garage)
            .setContentTitle(getString(R.string.watching))
            .setOngoing(true)
            .setContentIntent(
                PendingIntent.getActivity(
                    this, 0, Intent(this, ArrivalActivity::class.java), PendingIntent.FLAG_IMMUTABLE
                )
            )
            .build()

    private fun createChannels() {
        getSystemService(NotificationManager::class.java).createNotificationChannels(
            listOf(
                NotificationChannel(
                    CHANNEL_WATCH, getString(R.string.channel_watch), NotificationManager.IMPORTANCE_LOW
                ),
                NotificationChannel(
                    CHANNEL_ASK, getString(R.string.channel_ask), NotificationManager.IMPORTANCE_HIGH
                ),
            )
        )
    }

    companion object {
        const val TRIAL_SECONDS = 20
        const val ID_ASK = 2
        private const val ID_WATCH = 1
        private const val CHANNEL_WATCH = "watch"
        private const val CHANNEL_ASK = "ask"
        private const val ACTION_TRIAL = "trial"

        fun trialIntent(context: Context): Intent =
            Intent(context, ArrivalService::class.java).setAction(ACTION_TRIAL)
    }
}
