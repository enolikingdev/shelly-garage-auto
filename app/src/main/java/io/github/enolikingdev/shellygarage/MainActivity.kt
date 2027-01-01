package io.github.enolikingdev.shellygarage

import android.content.Intent
import android.os.Bundle
import android.widget.Button
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import io.github.enolikingdev.shellygarage.arrival.ArrivalActivity
import io.github.enolikingdev.shellygarage.shelly.SettingsStore
import io.github.enolikingdev.shellygarage.shelly.ShellyCloudClient
import kotlinx.coroutines.launch

/** Phone home screen: one button that opens the garage, and the way to the settings. */
class MainActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        val status = findViewById<TextView>(R.id.status)

        findViewById<Button>(R.id.arrival).setOnClickListener {
            startActivity(Intent(this, ArrivalActivity::class.java))
        }
        findViewById<Button>(R.id.settings).setOnClickListener {
            startActivity(Intent(this, SettingsActivity::class.java))
        }

        val open = findViewById<Button>(R.id.open)
        open.setOnClickListener {
            val config = SettingsStore(this).load()
            if (!config.isComplete) {
                status.setText(R.string.fill_all_fields)
                return@setOnClickListener
            }
            open.isEnabled = false
            status.setText(R.string.status_sending)
            lifecycleScope.launch {
                status.text = when (val result = ShellyCloudClient.turnOn(config)) {
                    ShellyCloudClient.Result.Success -> getString(R.string.status_sent)
                    is ShellyCloudClient.Result.Failure ->
                        getString(R.string.status_error, result.detail)
                }
                open.isEnabled = true
            }
        }
    }
}
