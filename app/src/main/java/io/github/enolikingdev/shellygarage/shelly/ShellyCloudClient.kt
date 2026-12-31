package io.github.enolikingdev.shellygarage.shelly

import kotlinx.coroutines.Dispatchers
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
 * Uses `POST {server}/device/relay/control` with form fields id, auth_key, channel, turn.
 * The auth key travels in the POST body, never in the URL.
 * The cloud allows about 1 request per second.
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

    /** Turns the relay on. Configure an auto-off timer on the Shelly to get a short pulse. */
    suspend fun turnOn(config: ShellyConfig): Result = withContext(Dispatchers.IO) {
        val url = config.normalizedServer().toHttpUrlOrNull()
            ?.newBuilder()
            ?.addPathSegments("device/relay/control")
            ?.build()
            ?: return@withContext Result.Failure("invalid server URL")

        val body = FormBody.Builder()
            .add("id", config.deviceId.trim())
            .add("auth_key", config.authKey.trim())
            .add("channel", config.channel.toString())
            .add("turn", "on")
            .build()

        val request = Request.Builder().url(url).post(body).build()

        try {
            http.newCall(request).execute().use { response ->
                val text = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    return@use Result.Failure("HTTP ${response.code}")
                }
                val json = JSONObject(text)
                if (json.optBoolean("isok", false)) {
                    Result.Success
                } else {
                    Result.Failure(json.optJSONObject("errors")?.keys()?.asSequence()
                        ?.joinToString() ?: "unknown error")
                }
            }
        } catch (e: IOException) {
            Result.Failure(e.message ?: "network error")
        } catch (e: JSONException) {
            Result.Failure("unexpected response")
        }
    }
}
