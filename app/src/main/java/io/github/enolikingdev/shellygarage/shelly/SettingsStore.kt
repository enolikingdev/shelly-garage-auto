package io.github.enolikingdev.shellygarage.shelly

import android.content.Context
import androidx.core.content.edit

/**
 * Stores the Shelly config in app-private SharedPreferences.
 * Backups are disabled in the manifest so the auth key stays on the device.
 */
class SettingsStore(context: Context) {
    private val prefs = context.applicationContext
        .getSharedPreferences("shelly", Context.MODE_PRIVATE)

    fun load(): ShellyConfig = ShellyConfig(
        server = prefs.getString(KEY_SERVER, null)?.ifBlank { null } ?: DEFAULT_SERVER,
        authKey = prefs.getString(KEY_AUTH, "").orEmpty(),
        deviceId = prefs.getString(KEY_DEVICE, "").orEmpty(),
        channel = prefs.getInt(KEY_CHANNEL, 0),
        lightId = prefs.getString(KEY_LIGHT, "").orEmpty(),
    )

    fun save(config: ShellyConfig) = prefs.edit {
        putString(KEY_SERVER, config.server.trim())
        putString(KEY_AUTH, config.authKey.trim())
        putString(KEY_DEVICE, config.deviceId.trim())
        putInt(KEY_CHANNEL, config.channel)
        putString(KEY_LIGHT, config.lightId.trim())
    }

    private companion object {
        /** Not a secret; can be changed in the settings. */
        const val DEFAULT_SERVER = "https://shelly-187-eu.shelly.cloud"
        const val KEY_SERVER = "server"
        const val KEY_AUTH = "auth_key"
        const val KEY_DEVICE = "device_id"
        const val KEY_CHANNEL = "channel"
        const val KEY_LIGHT = "light_id"
    }
}
