package com.wanqara.posnative.printers.core.print.test

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.content.Context
import android.util.Log
import com.github.anastaciocintra.escpos.Style
import com.wanqara.posnative.printers.core.print.EscposCoffee
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException
import java.io.OutputStream
import java.util.Locale
import java.util.UUID

class PrintBluetoothTest(private val context: Context) {

    private var streamBluetooth: OutputStream? = null
    private var socketBluetooth: android.bluetooth.BluetoothSocket? = null
    private var connectionErrorMessage: String? = null

    suspend operator fun invoke(mac: String, testFont: String): Boolean = withContext(Dispatchers.IO) {
        val normalizedMac = mac.trim().uppercase(Locale.ROOT)
        try {
            getOutputStream(normalizedMac)
            val outputStream = streamBluetooth ?: throw IOException(
                connectionErrorMessage ?: "No se pudo conectar al Bluetooth ($normalizedMac)"
            )

            val style = Style()
            val escposCoffee = EscposCoffee(style, outputStream)
            escposCoffee.printBluetoothTest(testFont)
            Thread.sleep(4000)
            outputStream.flush()
            Log.d(TAG, "Test sent to $normalizedMac")
            true
        } finally {
            try {
                streamBluetooth?.close()
            } catch (_: Exception) {
            }
            try {
                socketBluetooth?.close()
            } catch (_: Exception) {
            }
            streamBluetooth = null
            socketBluetooth = null
        }
    }

    @SuppressLint("MissingPermission")
    private fun getOutputStream(mac: String) {
        connectionErrorMessage = null
        try {
            if (mac.isBlank()) {
                connectionErrorMessage = "La direccion MAC de Bluetooth esta vacia"
                return
            }
            if (!BluetoothAdapter.checkBluetoothAddress(mac)) {
                connectionErrorMessage = "Direccion MAC Bluetooth invalida ($mac)"
                return
            }

            val bluetoothAdapter = BluetoothAdapter.getDefaultAdapter()
            if (bluetoothAdapter == null || !bluetoothAdapter.isEnabled) {
                connectionErrorMessage = "Bluetooth no esta disponible o esta desactivado"
                return
            }

            bluetoothAdapter.cancelDiscovery()
            val device = bluetoothAdapter.getRemoteDevice(mac)
            val uuid = UUID.fromString(SPP_UUID)
            socketBluetooth = device.createRfcommSocketToServiceRecord(uuid)
            socketBluetooth?.connect()
            streamBluetooth = socketBluetooth?.outputStream

            if (streamBluetooth == null) {
                connectionErrorMessage = "No se pudo abrir el canal de salida Bluetooth ($mac)"
            }
        } catch (e: Exception) {
            Log.e(TAG, "BT connect failed: ${e.message}", e)
            connectionErrorMessage = e.message ?: "Error desconocido al conectar por Bluetooth"
            streamBluetooth = null
            socketBluetooth = null
        }
    }

    companion object {
        private const val TAG = "PrintBluetoothTest"
        private const val SPP_UUID = "00001101-0000-1000-8000-00805F9B34FB"
    }
}
