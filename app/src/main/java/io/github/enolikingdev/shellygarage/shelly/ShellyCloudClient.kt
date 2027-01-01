package io.github.enolikingdev.shellygarage.shelly

import android.os.SystemClock
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.FormBody
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONException
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * Minimal client for the Shelly Cloud Control API.
 *
 * Uses `POST {server}/device/relay/control` to press the button and `device/status` to read the light.
 * The auth key travels in the POST body, never in the URL.
 * The cloud allows about 1 request per second, so calls are spaced out.
 */
object ShellyCloudClient {

    sealed interface Result {
        data object Success : Result
        data class Failure(val detail: String) : Result
    }

    private val http = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .callTimeout(15, TimeUnit.SECONDS)
        // Never resend by itself: a second pulse could stop or close the gate.
        .retryOnConnectionFailure(false)
        .build()

    private val pace = Mutex()
    private var nextCallAt = 0L

    /** Turns the relay on. Configure an auto-off timer on the Shelly to get a short pulse. */
    suspend fun turnOn(config: ShellyConfig): Result = try {
        val text = post(
            config, "device/relay/control",
            "id" to config.deviceId, "channel" to config.channel.toString(), "turn" to "on",
        )
        val json = JSONObject(text)
        if (json.optBoolean("isok", false)) {
            Result.Success
        } else {
            Result.Failure(
                json.optJSONObject("errors")?.keys()?.asSequence()?.joinToString()
                    ?: "unknown error"
            )
        }
    } catch (e: IOException) {
        Result.Failure(e.message ?: "network error")
    } catch (e: JSONException) {
        Result.Failure("unexpected response")
    }

    /** Asks the cloud whether the garage light is on, which means the door is not closed. */
    suspend fun door(config: ShellyConfig): Door {
        if (!config.isComplete || config.lightId.isBlank()) return Door.UNKNOWN
        return try {
            Door.fromStatus(post(config, "device/status", "id" to config.lightId))
        } catch (e: IOException) {
            Door.UNKNOWN
        }
    }

    private suspend fun post(
        config: ShellyConfig,
        path: String,
        vararg fields: Pair<String, String>,
    ): String {
        val url = config.normalizedServer().toHttpUrlOrNull()
            ?.newBuilder()
            ?.addPathSegments(path)
            ?.build()
            ?: throw IOException("invalid server URL")
        val body = FormBody.Builder().add("auth_key", config.authKey.trim())
        fields.forEach { (name, value) -> body.add(name, value.trim()) }
        val request = Request.Builder().url(url).post(body.build()).build()

        pace.withLock {
            delay(nextCallAt - SystemClock.elapsedRealtime())
            nextCallAt = SystemClock.elapsedRealtime() + CALL_SPACING_MILLIS
        }
        return withContext(Dispatchers.IO) {
            http.newCall(request).execute().use { response ->
                if (!response.isSuccessful) throw IOException("HTTP ${response.code}")
                response.body?.string().orEmpty()
            }
        }
    }

    private const val CALL_SPACING_MILLIS = 1_200L
}
