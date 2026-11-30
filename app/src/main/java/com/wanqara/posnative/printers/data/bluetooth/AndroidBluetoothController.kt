package com.wanqara.posnative.printers.data.bluetooth

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothSocket
import android.content.Context
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.Build
import com.wanqara.posnative.printers.domain.models.BluetoothController
import com.wanqara.posnative.printers.domain.models.BluetoothDomain
import com.wanqara.posnative.printers.domain.models.ConnectionResult
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.onCompletion
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID

@SuppressLint("MissingPermission")
class AndroidBluetoothController(
    private val context: Context
) : BluetoothController {

    private val bluetoothManager by lazy {
        context.getSystemService(BluetoothManager::class.java)
    }
    private val bluetoothAdapter by lazy {
        bluetoothManager?.adapter
    }

    private val _isConnected = MutableStateFlow(false)
    override val isConnected: StateFlow<Boolean>
        get() = _isConnected.asStateFlow()
    private val _errors = MutableSharedFlow<String>()
    override val errors: SharedFlow<String>
        get() = _errors.asSharedFlow()

    private val _scannedDevices = MutableStateFlow<List<BluetoothDomain>>(emptyList())
    override val scannedDevices: StateFlow<List<BluetoothDomain>>
        get() = _scannedDevices.asStateFlow()

    private val _pairedDevices = MutableStateFlow<List<BluetoothDomain>>(emptyList())
    override val pairedDevices: StateFlow<List<BluetoothDomain>>
        get() = _pairedDevices.asStateFlow()

    private val foundDeviceReceiver = FoundDeviceReceiver { device ->
        _scannedDevices.update { devices ->
            val newDevice = device.toBluetoothDomain()
            val updatedDevices = mutableListOf<BluetoothDomain>().apply {
                addAll(devices)
                if (newDevice !in this) add(newDevice)
            }
            updatedDevices
        }
    }
    private val bluetoothConnectionReceiver =
        BluetoothConnectionReceiver { isConnected, bluetoothDevice ->
            if (bluetoothAdapter?.bondedDevices?.contains(bluetoothDevice) == true) {
                _isConnected.update { isConnected }
            } else {
                CoroutineScope(Dispatchers.IO).launch {
                    _errors.emit("Can't connect to a non-paired device.")
                }
            }
        }

    private var currentClientSocket: BluetoothSocket? = null
    private var isConnectionReceiverRegistered: Boolean = false
    private var isFoundDeviceReceiverRegistered: Boolean = false

    init {
        updatePairedDevices()
        registerConnectionReceiver()
    }

    override fun startDiscovery() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            if (!hasPermission(Manifest.permission.BLUETOOTH_CONNECT)) {
                return
            }
        }

        registerFoundDeviceReceiver()

        updatePairedDevices()

        bluetoothAdapter?.startDiscovery()
    }

    override fun stopDiscovery() {
        if (hasPermission(Manifest.permission.BLUETOOTH_SCAN)) {
            bluetoothAdapter?.cancelDiscovery()
        }
        unregisterFoundDeviceReceiver()
    }

    override fun connectToDevice(device: BluetoothDomain): Flow<ConnectionResult> {
        return flow {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                if (!hasPermission(Manifest.permission.BLUETOOTH_CONNECT)) {
                    throw SecurityException("No BLUETOOTH_CONNECT permission")
                }
            }
            currentClientSocket = bluetoothAdapter
                ?.getRemoteDevice(device.address)
                ?.createRfcommSocketToServiceRecord(
                    UUID.fromString(SERVICE_UUID)
                )
            stopDiscovery()
            currentClientSocket?.let { socket ->
                try {
                    socket.connect()
                    emit(ConnectionResult.ConnectionEstablished)
                } catch (e: Exception) {
                    socket.close()
                    currentClientSocket = null
                    emit(ConnectionResult.Error("Connection was interrupted"))
                }
            }
        }.onCompletion {
            closeConnection()
        }.flowOn(Dispatchers.IO)
    }

    override fun closeConnection() {
        currentClientSocket?.close()
        currentClientSocket = null
    }

    override fun updatePairedDevices() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            if (!hasPermission(Manifest.permission.BLUETOOTH_CONNECT)) {
                return
            }
        }
        val pairedDevicesList = bluetoothAdapter
            ?.bondedDevices
            ?.map { it.toBluetoothDomain() } ?: emptyList<BluetoothDomain>()

        _pairedDevices.update { pairedDevicesList }

    }

    override fun release() {
        stopDiscovery()
        closeConnection()
        unregisterConnectionReceiver()
    }

    private fun registerConnectionReceiver() {
        if (isConnectionReceiverRegistered) return
        context.registerReceiver(
            bluetoothConnectionReceiver,
            IntentFilter().apply {
                addAction(BluetoothAdapter.ACTION_CONNECTION_STATE_CHANGED)
                addAction(BluetoothDevice.ACTION_ACL_CONNECTED)
                addAction(BluetoothDevice.ACTION_ACL_DISCONNECTED)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.BAKLAVA) {
                    // Android 16: fired when the bond key for a paired device is lost
                    // (e.g. printer was factory-reset). Treated as a disconnect.
                    addAction(BluetoothDevice.ACTION_KEY_MISSING)
                }
            }
        )
        isConnectionReceiverRegistered = true
    }

    private fun registerFoundDeviceReceiver() {
        if (isFoundDeviceReceiverRegistered) return
        context.registerReceiver(
            foundDeviceReceiver,
            IntentFilter(BluetoothDevice.ACTION_FOUND)
        )
        isFoundDeviceReceiverRegistered = true
    }

    private fun unregisterConnectionReceiver() {
        if (!isConnectionReceiverRegistered) return
        try {
            context.unregisterReceiver(bluetoothConnectionReceiver)
        } catch (_: IllegalArgumentException) {
        }
        isConnectionReceiverRegistered = false
    }

    private fun unregisterFoundDeviceReceiver() {
        if (!isFoundDeviceReceiverRegistered) return
        try {
            context.unregisterReceiver(foundDeviceReceiver)
        } catch (_: IllegalArgumentException) {
        }
        isFoundDeviceReceiverRegistered = false
    }

    private fun hasPermission(permission: String): Boolean {
        return context.checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED
    }

    override fun pairDevice(device: BluetoothDomain, onResult: (Boolean) -> Unit) {
        val remoteDevice = bluetoothAdapter?.getRemoteDevice(device.address)
        if (remoteDevice != null) {
            try {
                val method = remoteDevice.javaClass.getMethod("createBond")
                val result = method.invoke(remoteDevice) as? Boolean ?: false
                onResult(result)
            } catch (e: Exception) {
                onResult(false)
            }
        } else {
            onResult(false)
        }
    }

    companion object {
        const val SERVICE_UUID = "27b7d1da-08c7-4505-a6d1-2459987e5e2d"
    }
}
