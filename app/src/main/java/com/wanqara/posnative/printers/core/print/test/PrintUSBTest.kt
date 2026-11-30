package com.wanqara.posnative.printers.core.print.test

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.usb.UsbManager
import android.os.Build
import android.util.Log
import androidx.appcompat.app.AppCompatActivity
import com.dantsu.escposprinter.connection.usb.UsbOutputStream
import com.dantsu.escposprinter.connection.usb.UsbPrintersConnections
import com.wanqara.posnative.printers.core.print.EscposCoffee
import com.github.anastaciocintra.escpos.Style
import java.io.OutputStream

class PrintUSBTest(private val context: Context) {

    companion object {
        private const val TAG = "PrintUSBTest"
        private const val ACTION_USB_PERMISSION = "com.android.example.USB_PERMISSION"
    }

    operator fun invoke(testFont: String): Boolean {
        var usbOutputStream: OutputStream? = null
        val usbReceiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                if (ACTION_USB_PERMISSION == intent.action) {
                    synchronized(this) {
                        if (intent.getBooleanExtra(UsbManager.EXTRA_PERMISSION_GRANTED, false)) {
                            try {
                                val usbConnection = UsbPrintersConnections.selectFirstConnected(context)
                                val usbManager = context.getSystemService(AppCompatActivity.USB_SERVICE) as UsbManager
                                if (usbConnection != null) {
                                    usbOutputStream = UsbOutputStream(usbManager, usbConnection.device)
                                    sendPrint(usbOutputStream, testFont)
                                }
                            } catch (e: Exception) {
                                Log.e(TAG, "USB permission callback error: ${e.message}", e)
                            }
                        }
                    }
                }
            }
        }
        val filter = IntentFilter(ACTION_USB_PERMISSION)
        context.registerReceiver(usbReceiver, filter, Context.RECEIVER_EXPORTED)
        try {
            val usbConnection = UsbPrintersConnections.selectFirstConnected(context)
            val usbManager = context.getSystemService(AppCompatActivity.USB_SERVICE) as UsbManager

            if (usbConnection != null) {
                val permissionIntent = PendingIntent.getBroadcast(
                    context, 0, Intent(ACTION_USB_PERMISSION), PendingIntent.FLAG_IMMUTABLE
                )
                if (!usbManager.hasPermission(usbConnection.device)) {
                    usbManager.requestPermission(usbConnection.device, permissionIntent)
                } else {
                    usbOutputStream = UsbOutputStream(usbManager, usbConnection.device)
                    sendPrint(usbOutputStream, testFont)
                }
                return true
            }
            return false
        } catch (e: Exception) {
            Log.e(TAG, "USB test error: ${e.message}", e)
            return false
        }
    }

    private fun sendPrint(usbOutputStream: OutputStream?, testFont: String) {
        if (usbOutputStream == null) return
        try {
            // Buffer all ESC/POS output in memory, then send in one write
            val buffer = java.io.ByteArrayOutputStream(2048)
            val style = Style()
            val escposCoffee = EscposCoffee(style, buffer)
            escposCoffee.printUSBTest(testFont)

            val payload = buffer.toByteArray()
            usbOutputStream.write(payload)
            usbOutputStream.flush()
        } catch (e: Exception) {
            Log.e(TAG, "USB send error: ${e.message}", e)
        }
    }

    @SuppressLint("UnspecifiedRegisterReceiverFlag")
    fun runTest(testFont: String): Boolean {
        var usbOutputStream: OutputStream? = null
        val usbReceiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                if (ACTION_USB_PERMISSION == intent.action) {
                    synchronized(this) {
                        if (intent.getBooleanExtra(UsbManager.EXTRA_PERMISSION_GRANTED, false)) {
                            try {
                                val usbConnection = UsbPrintersConnections.selectFirstConnected(context)
                                val usbManager = context.getSystemService(AppCompatActivity.USB_SERVICE) as UsbManager
                                if (usbConnection != null) {
                                    usbOutputStream = UsbOutputStream(usbManager, usbConnection.device)
                                    sendPrint(usbOutputStream, testFont)
                                }
                            } catch (e: Exception) {
                                Log.e(TAG, "USB runTest permission callback error: ${e.message}", e)
                            }
                        }
                    }
                }
            }
        }
        val filter = IntentFilter(ACTION_USB_PERMISSION)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            context.registerReceiver(usbReceiver, filter, Context.RECEIVER_EXPORTED)
        } else {
            context.registerReceiver(usbReceiver, filter)
        }

        try {
            val usbConnection = UsbPrintersConnections.selectFirstConnected(context)
            val usbManager = context.getSystemService(AppCompatActivity.USB_SERVICE) as UsbManager

            if (usbConnection != null) {
                val permissionIntent = PendingIntent.getBroadcast(
                    context, 0, Intent(ACTION_USB_PERMISSION), PendingIntent.FLAG_IMMUTABLE
                )
                if (!usbManager.hasPermission(usbConnection.device)) {
                    usbManager.requestPermission(usbConnection.device, permissionIntent)
                } else {
                    usbOutputStream = UsbOutputStream(usbManager, usbConnection.device)
                    sendPrint(usbOutputStream, testFont)
                }
                return true
            }
            return false
        } catch (e: Exception) {
            Log.e(TAG, "USB runTest error: ${e.message}", e)
            return false
        }
    }
}
