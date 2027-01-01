package io.github.enolikingdev.shellygarage.arrival

import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.view.WindowManager
import android.widget.Button
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import io.github.enolikingdev.shellygarage.R
import io.github.enolikingdev.shellygarage.shelly.Door
import io.github.enolikingdev.shellygarage.shelly.SettingsStore
import io.github.enolikingdev.shellygarage.shelly.ShellyCloudClient
import io.github.enolikingdev.shellygarage.shelly.ShellyConfig
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale

/** Asks out loud whether to open, listens for the answer, and sends at most one command. */
class AskActivity : AppCompatActivity() {

    private lateinit var store: ArrivalStore
    private lateinit var status: TextView
    private lateinit var yes: Button
    private lateinit var no: Button
    private lateinit var audio: AudioManager
    private val handler = Handler(Looper.getMainLooper())
    private var tts: TextToSpeech? = null
    private var recognizer: SpeechRecognizer? = null
    private lateinit var firstCheck: Deferred<Door>
    private var attempts = 0
    private var decided = false
    private var trial = false

    private val speechAttributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_ASSISTANCE_NAVIGATION_GUIDANCE)
        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
        .build()
    private val focus = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
        .setAudioAttributes(speechAttributes)
        .build()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        store = ArrivalStore(this)
        val age = SystemClock.elapsedRealtime() - intent.getLongExtra(EXTRA_CREATED, 0)
        if (savedInstanceState != null || age !in 0..VALID_MILLIS) {
            finish()
            return
        }
        trial = intent.getBooleanExtra(EXTRA_TRIAL, true)
        if (Build.VERSION.SDK_INT >= 27) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        setContentView(R.layout.activity_ask)
        status = findViewById(R.id.ask_status)
        yes = findViewById(R.id.ask_yes)
        no = findViewById(R.id.ask_no)
        yes.setOnClickListener { store.log("Válasz: Nyitás gomb"); open(spoken = false) }
        no.setOnClickListener { store.log("Válasz: Nem gomb"); decline() }

        firstCheck = lifecycleScope.async {
            ShellyCloudClient.door(SettingsStore(this@AskActivity).load())
        }
        audio = getSystemService(AudioManager::class.java)
        audio.requestAudioFocus(focus)
        handler.postDelayed({ if (!decided) { store.log("Nem jött válasz"); finish() } }, VALID_MILLIS)
        tts = TextToSpeech(
            this,
            { result -> runOnUiThread { onTtsReady(result) } },
            SpeechSetup.ttsEngine(this),
        )
    }

    private fun onTtsReady(result: Int) {
        val engine = tts ?: return
        if (isDestroyed) return
        val language = if (result == TextToSpeech.SUCCESS) engine.setLanguage(HUNGARIAN)
        else TextToSpeech.ERROR
        if (language < TextToSpeech.LANG_AVAILABLE) {
            store.log("Nincs magyar felolvasás a telefonon")
            listen()
            return
        }
        engine.setAudioAttributes(speechAttributes)
        engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(id: String?) = Unit
            override fun onDone(id: String?) = finished(id)
            @Deprecated("Deprecated in Java")
            override fun onError(id: String?) = finished(id)
            private fun finished(id: String?) {
                // Short pause so the microphone doesn't catch the question's echo.
                if (id == QUESTION) handler.postDelayed({ listen() }, 300)
                if (id == LAST_WORDS) handler.post { finish() }
            }
        })
        lifecycleScope.launch {
            val door = withTimeoutOrNull(FIRST_CHECK_MILLIS) { firstCheck.await() }
            when {
                decided -> Unit
                door == Door.OPEN -> if (decide()) {
                    store.log("Már nyitva volt, nem kérdeztem")
                    alreadyOpen()
                }
                else -> say("Nyissam a garázst?", QUESTION)
            }
        }
    }

    private fun say(text: String, id: String) {
        val queued = tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, id)
        if (queued != TextToSpeech.SUCCESS) {
            if (id == QUESTION) listen() else handler.postDelayed({ finish() }, 4_000)
        }
    }

    private fun listen() {
        if (decided || isDestroyed) return
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            store.log("Nincs beszédfelismerő a telefonon")
            status.setText(R.string.ask_use_buttons)
            return
        }
        attempts++
        status.setText(R.string.ask_listening)
        recognizer?.destroy()
        recognizer = SpeechRecognizer.createSpeechRecognizer(this).apply {
            setRecognitionListener(listener)
            startListening(
                Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                    .putExtra(
                        RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                        RecognizerIntent.LANGUAGE_MODEL_FREE_FORM
                    )
                    .putExtra(RecognizerIntent.EXTRA_LANGUAGE, "hu-HU")
                    .putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
            )
        }
    }

    private val listener = object : RecognitionListener {
        override fun onResults(results: Bundle?) {
            if (decided) return
            val heard = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION).orEmpty()
            store.log("Ezt értettem: ${heard.joinToString(" / ")}")
            when (AnswerParser.parse(heard)) {
                Answer.YES -> open(spoken = true)
                Answer.NO -> decline()
                Answer.UNKNOWN -> retry()
            }
        }

        override fun onError(error: Int) {
            if (decided) return
            store.log("Beszédfelismerés hibakód: $error")
            when (error) {
                SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> retry()
                else -> cannotListen(error)
            }
        }

        override fun onReadyForSpeech(params: Bundle?) = Unit
        override fun onBeginningOfSpeech() = Unit
        override fun onRmsChanged(rmsdB: Float) = Unit
        override fun onBufferReceived(buffer: ByteArray?) = Unit
        override fun onEndOfSpeech() = Unit
        override fun onPartialResults(partialResults: Bundle?) = Unit
        override fun onEvent(eventType: Int, params: Bundle?) = Unit
    }

    private fun retry() {
        if (attempts < 2) say("Nem értettem. Nyissam a garázst?", QUESTION)
        else status.setText(R.string.ask_use_buttons)
    }

    /** The recognizer itself failed, so asking again would not help. */
    private fun cannotListen(error: Int) {
        if (!SpeechSetup.recognizerCanListen(this)) {
            store.log("A beszédfelismerőnek nincs mikrofonengedélye")
        }
        status.text = getString(R.string.ask_cannot_listen, error)
        notice("Most nem hallak. Használd a gombokat.")
    }

    private fun decline() {
        if (!decide()) return
        status.setText(R.string.ask_declined)
        say("Rendben, nem nyitom.", LAST_WORDS)
    }

    /**
     * The relay is a push button: it would close an open door and stop a moving one. So the door
     * is checked first, and a spoken yes only counts when it is surely closed.
     */
    private fun open(spoken: Boolean) {
        if (!decide()) return
        val config = SettingsStore(this).load()
        val testing = trial || store.testMode
        status.setText(R.string.ask_checking)
        lifecycleScope.launch {
            val door = ShellyCloudClient.door(config)
            store.log("Garázs állapota: ${describe(door)}")
            when {
                door == Door.OPEN -> alreadyOpen()
                testing -> {
                    store.log("Teszt: most nyitnám, de nem küldtem semmit")
                    status.setText(R.string.ask_test_result)
                    say(
                        if (door == Door.CLOSED) "Teszt mód. Most nyitnám a garázst."
                        else "Teszt mód. Nem tudom, hogy nyitva van-e a garázs.",
                        LAST_WORDS,
                    )
                }
                door == Door.UNKNOWN && spoken -> askForButton()
                else -> press(config)
            }
        }
    }

    private suspend fun press(config: ShellyConfig) {
        if (!config.isComplete) {
            fail("nincsenek kitöltve a Shelly adatok")
            return
        }
        // A second pulse could stop or close the door, so one command per window and no retry.
        if (!store.claimOpen(System.currentTimeMillis(), OPEN_WINDOW_MILLIS)) {
            fail("egy percen belül már ment parancs")
            return
        }
        status.setText(R.string.status_sending)
        when (val result = ShellyCloudClient.turnOn(config)) {
            ShellyCloudClient.Result.Success -> {
                store.log("Nyitás elküldve")
                status.setText(R.string.status_sent)
                confirm(config)
            }
            is ShellyCloudClient.Result.Failure -> fail(result.detail)
        }
    }

    /** The light follows the door 1-2 seconds after it starts to move. */
    private suspend fun confirm(config: ShellyConfig) {
        var door = Door.UNKNOWN
        repeat(2) {
            if (door == Door.OPEN) return@repeat
            delay(DOOR_REACTS_MILLIS)
            door = ShellyCloudClient.door(config)
        }
        store.log("Nyitás után: ${describe(door)}")
        when (door) {
            Door.OPEN -> {
                status.setText(R.string.door_open)
                say("Nyílik a garázs.", LAST_WORDS)
            }
            Door.CLOSED -> fail("nem indult el az ajtó")
            Door.UNKNOWN -> say("Elküldtem a nyitást.", LAST_WORDS)
        }
    }

    private fun alreadyOpen() {
        status.setText(R.string.door_open)
        say("A garázs már nyitva van.", LAST_WORDS)
    }

    /** Takes back the decision, so the driver can look at the door and use the button. */
    private fun askForButton() {
        decided = false
        yes.isEnabled = true
        no.isEnabled = true
        status.setText(R.string.ask_door_unknown)
        notice("Nem tudom, hogy nyitva van-e a garázs. Ha csukva van, nyomd meg a Nyitás gombot.")
    }

    private fun notice(text: String) {
        tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, NOTICE)
    }

    private fun describe(door: Door) = when (door) {
        Door.OPEN -> "nyitva"
        Door.CLOSED -> "csukva"
        Door.UNKNOWN -> "ismeretlen"
    }

    private fun fail(detail: String) {
        store.log("Nem sikerült: $detail")
        status.text = getString(R.string.status_error, detail)
        say("Nem biztos, hogy sikerült. Nézd meg a garázst.", LAST_WORDS)
    }

    /** True only for the first decision, whether it came by voice or button. */
    private fun decide(): Boolean {
        if (decided) return false
        decided = true
        yes.isEnabled = false
        no.isEnabled = false
        recognizer?.cancel()
        getSystemService(NotificationManager::class.java).cancel(ArrivalService.ID_ASK)
        return true
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        recognizer?.destroy()
        tts?.shutdown()
        tts = null
        if (::audio.isInitialized) audio.abandonAudioFocusRequest(focus)
        super.onDestroy()
    }

    companion object {
        const val VALID_MILLIS = 120_000L
        private const val OPEN_WINDOW_MILLIS = 60_000L
        private const val FIRST_CHECK_MILLIS = 4_000L
        private const val DOOR_REACTS_MILLIS = 2_500L
        private const val EXTRA_CREATED = "created"
        private const val EXTRA_TRIAL = "trial"
        private const val QUESTION = "question"
        private const val LAST_WORDS = "last"
        private const val NOTICE = "notice"
        private val HUNGARIAN = Locale.forLanguageTag("hu-HU")

        fun intent(context: Context, trial: Boolean): Intent =
            Intent(context, AskActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
                .putExtra(EXTRA_CREATED, SystemClock.elapsedRealtime())
                .putExtra(EXTRA_TRIAL, trial)
    }
}
