package io.github.enolikingdev.shellygarage.arrival

import android.Manifest
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.Settings
import android.speech.RecognitionService
import android.speech.tts.TextToSpeech

/** Finds the phone's speech services, which some Android builds leave missing or half set up. */
object SpeechSetup {

    const val GOOGLE_SPEECH = "com.google.android.tts"

    /**
     * Package of the text-to-speech engine to use, or null if none is installed. Android never
     * picks a user-installed engine by itself, so without a default we have to name one.
     */
    fun ttsEngine(context: Context): String? {
        val installed = servicePackages(context, TextToSpeech.Engine.INTENT_ACTION_TTS_SERVICE)
        val default = setting(context, Settings.Secure.TTS_DEFAULT_SYNTH)
        return default?.takeIf { it in installed }
            ?: GOOGLE_SPEECH.takeIf { it in installed }
            ?: installed.firstOrNull()
    }

    /** Package of the speech recognizer, or null if none is installed. */
    fun recognizer(context: Context): String? {
        val installed = servicePackages(context, RecognitionService.SERVICE_INTERFACE)
        val default = setting(context, "voice_recognition_service")
            ?.let { ComponentName.unflattenFromString(it)?.packageName }
        return default?.takeIf { it in installed }
            ?: GOOGLE_SPEECH.takeIf { it in installed }
            ?: installed.firstOrNull()
    }

    /** The recognizer records in its own process, so it needs the microphone permission too. */
    fun recognizerCanListen(context: Context): Boolean {
        val name = recognizer(context) ?: return false
        return context.packageManager.checkPermission(Manifest.permission.RECORD_AUDIO, name) ==
            PackageManager.PERMISSION_GRANTED
    }

    private fun servicePackages(context: Context, action: String): List<String> =
        context.packageManager.queryIntentServices(Intent(action), 0)
            .map { it.serviceInfo.packageName }

    // Some Android versions refuse to let apps read certain settings.
    private fun setting(context: Context, name: String): String? =
        runCatching { Settings.Secure.getString(context.contentResolver, name) }.getOrNull()
}
