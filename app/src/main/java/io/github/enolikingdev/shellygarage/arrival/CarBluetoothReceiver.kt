package io.github.enolikingdev.shellygarage.arrival

import android.bluetooth.BluetoothDevice
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat
import androidx.core.content.IntentCompat

/** Starts watching the location when a chosen car connects, and stops when it disconnects. */
class CarBluetoothReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val connected = when (intent.action) {
            BluetoothDevice.ACTION_ACL_CONNECTED -> true
            BluetoothDevice.ACTION_ACL_DISCONNECTED -> false
            else -> return
        }
        val device = IntentCompat.getParcelableExtra(
            intent, BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java
        ) ?: return
        val store = ArrivalStore(context)
        if (device.address !in store.cars) return

        if (!connected) {
            store.log("Autó lecsatlakozott")
            context.stopService(Intent(context, ArrivalService::class.java))
        } else if (store.enabled) {
            store.log("Autó csatlakozott")
            try {
                ContextCompat.startForegroundService(
                    context, Intent(context, ArrivalService::class.java)
                )
            } catch (e: RuntimeException) { // background start refused
                store.log("A figyelés nem indult el: ${e.javaClass.simpleName}")
            }
        }
    }
}
