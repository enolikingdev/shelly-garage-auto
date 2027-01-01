package io.github.enolikingdev.shellygarage

import android.os.Bundle
import android.widget.Button
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.textfield.TextInputEditText
import io.github.enolikingdev.shellygarage.shelly.SettingsStore
import io.github.enolikingdev.shellygarage.shelly.ShellyConfig

/** Phone-side screen where the Shelly Cloud details are entered once. */
class SettingsActivity : AppCompatActivity() {

    private lateinit var server: TextInputEditText
    private lateinit var authKey: TextInputEditText
    private lateinit var deviceId: TextInputEditText
    private lateinit var channel: TextInputEditText
    private lateinit var lightId: TextInputEditText

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_settings)

        server = findViewById(R.id.server)
        authKey = findViewById(R.id.auth_key)
        deviceId = findViewById(R.id.device_id)
        channel = findViewById(R.id.channel)
        lightId = findViewById(R.id.light_id)

        val store = SettingsStore(this)
        store.load().let {
            server.setText(it.server)
            authKey.setText(it.authKey)
            deviceId.setText(it.deviceId)
            channel.setText(it.channel.toString())
            lightId.setText(it.lightId)
        }

        findViewById<Button>(R.id.save).setOnClickListener {
            store.save(readForm())
            Toast.makeText(this, R.string.saved, Toast.LENGTH_SHORT).show()
            finish()
        }
    }

    private fun readForm() = ShellyConfig(
        server = server.text?.toString().orEmpty(),
        authKey = authKey.text?.toString().orEmpty(),
        deviceId = deviceId.text?.toString().orEmpty(),
        channel = channel.text?.toString()?.trim()?.toIntOrNull() ?: 0,
        lightId = lightId.text?.toString().orEmpty(),
    )
}
