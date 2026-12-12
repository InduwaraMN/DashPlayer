package com.example.receiver

import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.example.MainActivity
import com.example.data.PreferencesManager

class BluetoothReceiver : BroadcastReceiver() {

    companion object {
        const val ACTION_BT_STATUS_CHANGED = "com.example.dashplayer.BT_STATUS_CHANGED"
        const val EXTRA_DEVICE_NAME = "extra_device_name"
        const val EXTRA_DEVICE_ADDRESS = "extra_device_address"
        const val EXTRA_IS_CONNECTED = "extra_is_connected"
    }

    @SuppressLint("MissingPermission")
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        val device: BluetoothDevice? = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE)
        }

        val deviceName = try {
            device?.name ?: "Bluetooth Device"
        } catch (_: Exception) {
            "Bluetooth Device"
        }
        val deviceAddress = device?.address ?: ""

        val prefs = PreferencesManager(context)

        when (action) {
            BluetoothDevice.ACTION_ACL_CONNECTED -> {
                Log.d("BluetoothReceiver", "Connected to $deviceName ($deviceAddress)")

                // Notify running app
                val updateIntent = Intent(ACTION_BT_STATUS_CHANGED).apply {
                    putExtra(EXTRA_DEVICE_NAME, deviceName)
                    putExtra(EXTRA_DEVICE_ADDRESS, deviceAddress)
                    putExtra(EXTRA_IS_CONNECTED, true)
                    setPackage(context.packageName)
                }
                context.sendBroadcast(updateIntent)

                // Check auto-launch preference
                if (prefs.isBtAutoLaunchEnabled) {
                    val preferred = prefs.preferredBtDevice
                    val shouldLaunch = preferred == "ANY" ||
                            preferred.equals(deviceAddress, ignoreCase = true) ||
                            preferred.equals(deviceName, ignoreCase = true)

                    if (shouldLaunch) {
                        val launchIntent = Intent(context, MainActivity::class.java).apply {
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)
                            putExtra("FROM_BLUETOOTH_CONNECT", true)
                            putExtra(EXTRA_DEVICE_NAME, deviceName)
                        }
                        context.startActivity(launchIntent)
                    }
                }
            }

            BluetoothDevice.ACTION_ACL_DISCONNECTED -> {
                Log.d("BluetoothReceiver", "Disconnected from $deviceName ($deviceAddress)")
                val updateIntent = Intent(ACTION_BT_STATUS_CHANGED).apply {
                    putExtra(EXTRA_DEVICE_NAME, deviceName)
                    putExtra(EXTRA_DEVICE_ADDRESS, deviceAddress)
                    putExtra(EXTRA_IS_CONNECTED, false)
                    setPackage(context.packageName)
                }
                context.sendBroadcast(updateIntent)
            }
        }
    }
}
