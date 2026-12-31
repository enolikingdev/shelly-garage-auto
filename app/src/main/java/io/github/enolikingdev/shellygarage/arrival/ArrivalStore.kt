package io.github.enolikingdev.shellygarage.arrival

import android.content.Context
import android.location.Location
import androidx.core.content.edit
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Arrival settings and a short event log, in app-private storage. Coordinates never go to the log. */
class ArrivalStore(context: Context) {
    private val prefs = context.applicationContext
        .getSharedPreferences("arrival", Context.MODE_PRIVATE)

    var enabled: Boolean
        get() = prefs.getBoolean("enabled", false)
        set(v) = prefs.edit { putBoolean("enabled", v) }

    /** On by default: nothing is sent to the Shelly until this is switched off. */
    var testMode: Boolean
        get() = prefs.getBoolean("test_mode", true)
        set(v) = prefs.edit { putBoolean("test_mode", v) }

    var radiusMeters: Int
        get() = prefs.getInt("radius", 250)
        set(v) = prefs.edit { putInt("radius", v.coerceIn(50, 2000)) }

    /** Bluetooth addresses of the cars. */
    var cars: Set<String>
        get() = prefs.getStringSet("cars", emptySet()).orEmpty().toSet()
        set(v) = prefs.edit { putStringSet("cars", v) }

    var gate: Location?
        get() {
            val lat = prefs.getString("lat", null)?.toDoubleOrNull() ?: return null
            val lon = prefs.getString("lon", null)?.toDoubleOrNull() ?: return null
            return Location("gate").apply { latitude = lat; longitude = lon }
        }
        set(v) = prefs.edit {
            putString("lat", v?.latitude?.toString())
            putString("lon", v?.longitude?.toString())
        }

    /** Claims the right to send one command. False if one was sent less than [windowMillis] ago. */
    fun claimOpen(now: Long, windowMillis: Long): Boolean = synchronized(lock) {
        val last = prefs.getLong("last_open", 0)
        if (now >= last && now - last < windowMillis) return false
        prefs.edit(commit = true) { putLong("last_open", now) }
        true
    }

    val log: String get() = prefs.getString("log", "").orEmpty()

    fun log(message: String) = synchronized(lock) {
        val time = SimpleDateFormat("MM.dd HH:mm:ss", Locale.ROOT).format(Date())
        val lines = listOf("$time  $message") + log.lines().filter { it.isNotBlank() }
        prefs.edit { putString("log", lines.take(60).joinToString("\n")) }
    }

    private companion object {
        val lock = Any()
    }
}
