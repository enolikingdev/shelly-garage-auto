package io.github.enolikingdev.shellygarage

import android.content.Intent
import android.os.Bundle
import android.widget.Button
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.google.android.material.textfield.TextInputEditText
import io.github.enolikingdev.shellygarage.arrival.ArrivalActivity
import io.github.enolikingdev.shellygarage.shelly.SettingsStore
import io.github.enolikingdev.shellygarage.shelly.ShellyCloudClient
import io.github.enolikingdev.shellygarage.shelly.ShellyConfig
import kotlinx.coroutines.launch

/** Phone-side screen where the Shelly Cloud details are entered once. */
class MainActivity : AppCompatActivity() {

    private lateinit var server: TextInputEditText
    private lateinit var authKey: TextInputEditText
    private lateinit var deviceId: TextInputEditText
    private lateinit var channel: TextInputEditText
    private lateinit var status: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        server = findViewById(R.id.server)
        authKey = findViewById(R.id.auth_key)
        deviceId = findViewById(R.id.device_id)
        channel = findViewById(R.id.channel)
        status = findViewById(R.id.status)

        val store = SettingsStore(this)
        store.load().let {
            server.setText(it.server)
            authKey.setText(it.authKey)
            deviceId.setText(it.deviceId)
            channel.setText(it.channel.toString())
        }

        findViewById<Button>(R.id.save).setOnClickListener {
            store.save(readForm())
            Toast.makeText(this, R.string.saved, Toast.LENGTH_SHORT).show()
        }

        findViewById<Button>(R.id.arrival).setOnClickListener {
            startActivity(Intent(this, ArrivalActivity::class.java))
        }

        val test = findViewById<Button>(R.id.test)
        test.setOnClickListener {
            val config = readForm()
            if (!config.isComplete) {
                status.setText(R.string.fill_all_fields)
                return@setOnClickListener
            }
            test.isEnabled = false
            status.setText(R.string.status_sending)
            lifecycleScope.launch {
                status.text = when (val result = ShellyCloudClient.turnOn(config)) {
                    ShellyCloudClient.Result.Success -> getString(R.string.status_sent)
                    is ShellyCloudClient.Result.Failure ->
                        getString(R.string.status_error, result.detail)
                }
                test.isEnabled = true
            }
        }
    }

    private fun readForm() = ShellyConfig(
        server = server.text?.toString().orEmpty(),
        authKey = authKey.text?.toString().orEmpty(),
        deviceId = deviceId.text?.toString().orEmpty(),
        channel = channel.text?.toString()?.trim()?.toIntOrNull() ?: 0,
    )
}
