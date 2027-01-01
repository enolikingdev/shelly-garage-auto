package io.github.enolikingdev.shellygarage.arrival

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothManager
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import android.widget.Button
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat
import androidx.core.os.CancellationSignal
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.materialswitch.MaterialSwitch
import com.google.android.material.textfield.TextInputEditText
import io.github.enolikingdev.shellygarage.R

/** Phone screen for the arrival question: permissions, cars, zone, test mode and the log. */
class ArrivalActivity : AppCompatActivity() {

    private lateinit var store: ArrivalStore
    private lateinit var radius: TextInputEditText
    private lateinit var status: TextView

    private class Need(val label: Int, val granted: () -> Boolean, val request: () -> Unit)

    private val askPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { refresh() }

    private fun runtime(label: Int, permission: String) = Need(
        label,
        { ContextCompat.checkSelfPermission(this, permission) == PackageManager.PERMISSION_GRANTED },
        { askPermission.launch(permission) },
    )

    @SuppressLint("BatteryLife") // Personal app; it must react while the phone is idle in the car.
    private fun needs(): List<Need> = buildList {
        val packageUri = Uri.fromParts("package", packageName, null)
        add(runtime(R.string.need_location, Manifest.permission.ACCESS_FINE_LOCATION))
        if (Build.VERSION.SDK_INT >= 29) add(
            runtime(R.string.need_background, Manifest.permission.ACCESS_BACKGROUND_LOCATION)
        )
        if (Build.VERSION.SDK_INT >= 31) add(
            runtime(R.string.need_bluetooth, Manifest.permission.BLUETOOTH_CONNECT)
        )
        add(runtime(R.string.need_microphone, Manifest.permission.RECORD_AUDIO))
        if (Build.VERSION.SDK_INT >= 33) add(
            runtime(R.string.need_notifications, Manifest.permission.POST_NOTIFICATIONS)
        )
        add(Need(R.string.need_overlay, { Settings.canDrawOverlays(this@ArrivalActivity) }) {
            startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, packageUri))
        })
        add(Need(R.string.need_battery, {
            getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(packageName)
        }) {
            startActivity(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, packageUri))
        })
        add(Need(R.string.need_voice, { SpeechSetup.ttsEngine(this@ArrivalActivity) != null }) {
            installSpeech()
        })
        add(Need(R.string.need_recognizer, {
            SpeechSetup.recognizerCanListen(this@ArrivalActivity)
        }) {
            val recognizer = SpeechSetup.recognizer(this@ArrivalActivity)
            if (recognizer == null) installSpeech()
            else {
                status.setText(R.string.recognizer_help)
                startActivity(
                    Intent(
                        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        Uri.fromParts("package", recognizer, null),
                    )
                )
            }
        })
    }

    private fun installSpeech() {
        val page = Uri.parse("market://details?id=${SpeechSetup.GOOGLE_SPEECH}")
        try {
            startActivity(Intent(Intent.ACTION_VIEW, page))
        } catch (e: ActivityNotFoundException) {
            status.setText(R.string.no_store)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_arrival)
        store = ArrivalStore(this)
        radius = findViewById(R.id.radius)
        status = findViewById(R.id.arrival_status)
        radius.setText(store.radiusMeters.toString())

        findViewById<MaterialSwitch>(R.id.enabled).apply {
            isChecked = store.enabled
            setOnCheckedChangeListener { _, on -> store.enabled = on }
        }
        findViewById<MaterialSwitch>(R.id.test_mode).apply {
            isChecked = store.testMode
            setOnCheckedChangeListener { _, on -> store.testMode = on }
        }
        findViewById<Button>(R.id.permissions).setOnClickListener {
            needs().firstOrNull { !it.granted() }?.request?.invoke()
        }
        findViewById<Button>(R.id.cars).setOnClickListener { chooseCars() }
        findViewById<Button>(R.id.here).setOnClickListener { saveCurrentPlace() }
        findViewById<Button>(R.id.trial).setOnClickListener {
            if (needs().first().granted()) {
                ContextCompat.startForegroundService(this, ArrivalService.trialIntent(this))
                status.text = getString(R.string.trial_started, ArrivalService.TRIAL_SECONDS)
            } else status.setText(R.string.grant_first)
        }
    }

    override fun onResume() {
        super.onResume()
        refresh()
    }

    override fun onPause() {
        radius.text?.toString()?.trim()?.toIntOrNull()?.let { store.radiusMeters = it }
        super.onPause()
    }

    private fun refresh() {
        val needs = needs()
        findViewById<TextView>(R.id.permission_list).text = needs.joinToString("\n") {
            (if (it.granted()) "✓ " else "✗ ") + getString(it.label)
        }
        findViewById<Button>(R.id.permissions).isEnabled = needs.any { !it.granted() }
        findViewById<TextView>(R.id.setup_state).text = getString(
            R.string.setup_state,
            store.cars.size,
            getString(if (store.gate != null) R.string.place_set else R.string.place_missing),
        )
        findViewById<TextView>(R.id.log).text = store.log
    }

    @SuppressLint("MissingPermission") // SecurityException is handled
    private fun chooseCars() {
        val devices = try {
            getSystemService(BluetoothManager::class.java)?.adapter?.bondedDevices.orEmpty()
                .map { it.address to (it.name ?: it.address) }
                .sortedBy { it.second }
        } catch (e: SecurityException) {
            status.setText(R.string.grant_first)
            return
        }
        if (devices.isEmpty()) {
            status.setText(R.string.no_bluetooth)
            return
        }
        val chosen = store.cars.toMutableSet()
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.choose_cars)
            .setMultiChoiceItems(
                devices.map { it.second }.toTypedArray(),
                devices.map { it.first in chosen }.toBooleanArray(),
            ) { _, i, on ->
                if (on) chosen += devices[i].first else chosen -= devices[i].first
            }
            .setPositiveButton(R.string.save) { _, _ -> store.cars = chosen; refresh() }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    @SuppressLint("MissingPermission") // SecurityException is handled
    private fun saveCurrentPlace() {
        status.setText(R.string.locating)
        try {
            LocationManagerCompat.getCurrentLocation(
                getSystemService(LocationManager::class.java),
                LocationManager.GPS_PROVIDER,
                null as CancellationSignal?,
                ContextCompat.getMainExecutor(this),
            ) { place: Location? ->
                if (place == null || place.accuracy > 50) {
                    status.setText(R.string.locate_failed)
                } else {
                    store.gate = place
                    status.text = getString(R.string.place_saved, place.accuracy.toInt())
                    refresh()
                }
            }
        } catch (e: SecurityException) {
            status.setText(R.string.grant_first)
        }
    }
}
