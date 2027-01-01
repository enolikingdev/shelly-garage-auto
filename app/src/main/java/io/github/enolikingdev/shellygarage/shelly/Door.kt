package io.github.enolikingdev.shellygarage.shelly

import org.json.JSONException
import org.json.JSONObject

/** What the garage light tells about the door: a door sensor keeps it on unless fully closed. */
enum class Door {
    CLOSED, OPEN, UNKNOWN;

    companion object {
        /** Reads a `device/status` reply. Anything missing or offline is UNKNOWN. */
        fun fromStatus(reply: String): Door = try {
            val data = JSONObject(reply).takeIf { it.optBoolean("isok") }?.optJSONObject("data")
            val online = data?.opt("online").let { it == true || it == 1 }
            val status = data?.optJSONObject("device_status")
            val light = status?.optJSONObject("switch:0")?.opt("output") // Gen2 and newer
                ?: status?.optJSONArray("relays")?.optJSONObject(0)?.opt("ison") // Gen1
            when {
                !online -> UNKNOWN
                light == true -> OPEN
                light == false -> CLOSED
                else -> UNKNOWN
            }
        } catch (e: JSONException) {
            UNKNOWN
        }
    }
}
