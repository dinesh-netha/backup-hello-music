package com.music.hellomusic.ui.carmode

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothA2dp
import android.bluetooth.BluetoothClass
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** A Bluetooth audio device, as Car Mode shows it. */
data class BluetoothAudioDevice(
    val name: String,
    val address: String,
    /** A car stereo by its Bluetooth class, or one the driver marked as their car. */
    val isVehicle: Boolean,
)

/**
 * Watches Bluetooth audio connections for a car.
 *
 * A car is recognised from the class its head unit advertises (car audio or
 * hands-free) or from an address the driver marked as theirs in Car Mode, for
 * the head units that advertise as plain speakers. Nothing else is guessed:
 * without the Nearby devices permission on Android 12+, nothing is reported.
 */
object VehicleConnection {
    private val _device = MutableStateFlow<BluetoothAudioDevice?>(null)

    /** The connected Bluetooth audio device, car or not, or null. */
    val device: StateFlow<BluetoothAudioDevice?> = _device.asStateFlow()

    private val _permitted = MutableStateFlow(true)

    /** False on Android 12+ until the Nearby devices permission is granted. */
    val permitted: StateFlow<Boolean> = _permitted.asStateFlow()

    private var app: Context? = null

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            val device = intent.bluetoothDevice() ?: return
            when (intent.action) {
                BluetoothDevice.ACTION_ACL_DISCONNECTED -> forget(device)
                BluetoothA2dp.ACTION_CONNECTION_STATE_CHANGED -> {
                    when (intent.getIntExtra(BluetoothProfile.EXTRA_STATE, -1)) {
                        BluetoothProfile.STATE_CONNECTED -> report(device)
                        BluetoothProfile.STATE_DISCONNECTED -> forget(device)
                    }
                }
            }
        }
    }

    fun start(context: Context) {
        if (app != null) {
            refresh()
            return
        }
        val appContext = context.applicationContext
        app = appContext
        val filter = IntentFilter().apply {
            addAction(BluetoothDevice.ACTION_ACL_DISCONNECTED)
            addAction(BluetoothA2dp.ACTION_CONNECTION_STATE_CHANGED)
        }
        // System broadcasts reach a not-exported receiver.
        ContextCompat.registerReceiver(appContext, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        refresh()
    }

    /** Re-reads the permission and the connected A2DP device, after a grant for one. */
    fun refresh() {
        val context = app ?: return
        _permitted.value = hasPermission(context)
        if (!_permitted.value) {
            _device.value = null
            return
        }
        val adapter = context.getSystemService(BluetoothManager::class.java)?.adapter ?: return
        runCatching {
            adapter.getProfileProxy(
                context,
                object : BluetoothProfile.ServiceListener {
                    override fun onServiceConnected(profile: Int, proxy: BluetoothProfile) {
                        val connected = runCatching { proxy.connectedDevices }.getOrDefault(emptyList())
                        _device.value = connected.map { it.describe() }.let { all ->
                            all.firstOrNull { it.isVehicle } ?: all.firstOrNull()
                        }
                        runCatching { adapter.closeProfileProxy(BluetoothProfile.A2DP, proxy) }
                    }

                    override fun onServiceDisconnected(profile: Int) = Unit
                },
                BluetoothProfile.A2DP,
            )
        }
    }

    /** Marks the connected device as the driver's car, for head units that don't say they are one. */
    fun markCurrentAsVehicle() {
        val current = _device.value ?: return
        CarModeSettings.rememberVehicle(current.address)
        _device.value = current.copy(isVehicle = true)
    }

    private fun report(device: BluetoothDevice) {
        val context = app ?: return
        if (!hasPermission(context)) return
        _device.value = device.describe()
    }

    private fun forget(device: BluetoothDevice) {
        if (_device.value?.address == device.address) _device.value = null
    }

    @SuppressLint("MissingPermission") // Checked by every caller via hasPermission.
    private fun BluetoothDevice.describe(): BluetoothAudioDevice {
        val name = runCatching { name }.getOrNull()?.takeIf { it.isNotBlank() } ?: address
        val deviceClass = runCatching { bluetoothClass?.deviceClass }.getOrNull()
        val carClass = deviceClass == BluetoothClass.Device.AUDIO_VIDEO_CAR_AUDIO ||
            deviceClass == BluetoothClass.Device.AUDIO_VIDEO_HANDSFREE
        return BluetoothAudioDevice(
            name = name,
            address = address,
            isVehicle = carClass || address in CarModeSettings.knownVehicles.value,
        )
    }

    private fun hasPermission(context: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) ==
            PackageManager.PERMISSION_GRANTED

    private fun Intent.bluetoothDevice(): BluetoothDevice? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
        } else {
            @Suppress("DEPRECATION")
            getParcelableExtra(BluetoothDevice.EXTRA_DEVICE)
        }
}
