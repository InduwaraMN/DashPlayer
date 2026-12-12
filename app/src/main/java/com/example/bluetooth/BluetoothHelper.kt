package com.example.bluetooth

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.content.Context
import android.os.Build

data class PairedBluetoothDevice(
    val name: String,
    val address: String
)

class BluetoothHelper(private val context: Context) {

    private val bluetoothManager = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
    private val bluetoothAdapter: BluetoothAdapter? = bluetoothManager?.adapter

    val isBluetoothEnabled: Boolean
        get() = bluetoothAdapter?.isEnabled == true

    @SuppressLint("MissingPermission")
    fun getPairedDevices(): List<PairedBluetoothDevice> {
        val list = mutableListOf<PairedBluetoothDevice>()
        list.add(PairedBluetoothDevice(name = "Any Bluetooth Device", address = "ANY"))
        try {
            bluetoothAdapter?.bondedDevices?.forEach { device: BluetoothDevice ->
                val name = device.name ?: "Unknown Device"
                list.add(PairedBluetoothDevice(name = name, address = device.address))
            }
        } catch (_: SecurityException) {
            // Permission not yet granted
        }
        return list
    }
}
