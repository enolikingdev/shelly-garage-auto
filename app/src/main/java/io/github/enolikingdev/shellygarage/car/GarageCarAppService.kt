package io.github.enolikingdev.shellygarage.car

import android.content.Intent
import androidx.car.app.CarAppService
import androidx.car.app.Screen
import androidx.car.app.Session
import androidx.car.app.validation.HostValidator
import io.github.enolikingdev.shellygarage.BuildConfig

/** Entry point Android Auto binds to. */
class GarageCarAppService : CarAppService() {

    override fun createHostValidator(): HostValidator =
        if (BuildConfig.DEBUG) {
            // Lets the Desktop Head Unit and any host connect while developing.
            HostValidator.ALLOW_ALL_HOSTS_VALIDATOR
        } else {
            // Only genuine Android Auto / Automotive hosts may bind in release builds,
            // so no other app on the phone can trigger the garage through this service.
            HostValidator.Builder(applicationContext)
                .addAllowedHosts(androidx.car.app.R.array.hosts_allowlist_sample)
                .build()
        }

    override fun onCreateSession(): Session = object : Session() {
        override fun onCreateScreen(intent: Intent): Screen = GarageScreen(carContext)
    }
}
