package io.github.enolikingdev.shellygarage.car

import androidx.car.app.CarContext
import androidx.car.app.CarToast
import androidx.car.app.Screen
import androidx.car.app.model.Action
import androidx.car.app.model.CarIcon
import androidx.car.app.model.GridItem
import androidx.car.app.model.GridTemplate
import androidx.car.app.model.ItemList
import androidx.car.app.model.MessageTemplate
import androidx.car.app.model.Template
import androidx.core.graphics.drawable.IconCompat
import androidx.lifecycle.lifecycleScope
import io.github.enolikingdev.shellygarage.R
import io.github.enolikingdev.shellygarage.shelly.SettingsStore
import io.github.enolikingdev.shellygarage.shelly.ShellyCloudClient
import io.github.enolikingdev.shellygarage.shelly.ShellyConfig
import kotlinx.coroutines.launch

/** The car screen: a single big "Open garage" tile. */
class GarageScreen(carContext: CarContext) : Screen(carContext) {

    private val store = SettingsStore(carContext)
    private var sending = false
    private var status: String? = null

    @Suppress("DEPRECATION") // setTitle/setHeaderAction keep the app working on older hosts.
    override fun onGetTemplate(): Template {
        val config = store.load()
        val title = carContext.getString(R.string.app_name)

        if (!config.isComplete) {
            return MessageTemplate.Builder(carContext.getString(R.string.car_not_configured))
                .setTitle(title)
                .setHeaderAction(Action.APP_ICON)
                .build()
        }

        val item = GridItem.Builder().setTitle(carContext.getString(R.string.open_garage))
        if (sending) {
            item.setLoading(true)
        } else {
            val icon = CarIcon.Builder(
                IconCompat.createWithResource(carContext, R.drawable.ic_garage)
            ).build()
            item.setImage(icon, GridItem.IMAGE_TYPE_LARGE)
                .setOnClickListener { trigger(config) }
            status?.let { item.setText(it) }
        }

        return GridTemplate.Builder()
            .setTitle(title)
            .setHeaderAction(Action.APP_ICON)
            .setSingleList(ItemList.Builder().addItem(item.build()).build())
            .build()
    }

    private fun trigger(config: ShellyConfig) {
        if (sending) return
        sending = true
        status = null
        invalidate()

        lifecycleScope.launch {
            val message = when (val result = ShellyCloudClient.turnOn(config)) {
                ShellyCloudClient.Result.Success ->
                    carContext.getString(R.string.status_sent)
                is ShellyCloudClient.Result.Failure ->
                    carContext.getString(R.string.status_error, result.detail)
            }
            sending = false
            status = message
            CarToast.makeText(carContext, message, CarToast.LENGTH_SHORT).show()
            invalidate()
        }
    }
}
