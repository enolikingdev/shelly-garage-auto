package io.github.enolikingdev.shellygarage.shelly

/** Everything needed to call the Shelly Cloud Control API for one relay. */
data class ShellyConfig(
    /** Your account's cloud server, e.g. https://shelly-42-eu.shelly.cloud */
    val server: String,
    val authKey: String,
    val deviceId: String,
    val channel: Int = 0,
    /** The light that is on while the garage is open; blank if there is none. */
    val lightId: String = "",
) {
    val isComplete: Boolean
        get() = server.isNotBlank() && authKey.isNotBlank() && deviceId.isNotBlank()

    /** Adds https:// if missing and strips trailing slashes. */
    fun normalizedServer(): String {
        val s = server.trim().trimEnd('/')
        return if (s.startsWith("http://") || s.startsWith("https://")) s else "https://$s"
    }
}
