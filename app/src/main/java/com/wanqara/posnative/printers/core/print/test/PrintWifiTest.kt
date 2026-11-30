package com.wanqara.posnative.printers.core.print.test

import android.util.Log
import com.github.anastaciocintra.escpos.Style
import com.wanqara.posnative.printers.core.print.EscposCoffee
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException
import java.net.ConnectException
import java.net.InetSocketAddress
import java.net.Socket
import java.net.SocketTimeoutException

class PrintWifiTest(private var host: String, private var port: Int, private var fontType: String) {
    companion object {
        private const val TAG = "PrintWifiTest"
        private const val CONNECT_TIMEOUT_MS = 5000
        private const val WIFI_CONNECT_RETRIES = 2
    }

    suspend operator fun invoke(): Boolean = withContext(Dispatchers.IO) {
        val trimmedHost = host.trim()
        if (trimmedHost.isBlank()) {
            Log.e(TAG, "WiFi test aborted: empty host")
            return@withContext false
        }
        if (port !in 1..65535) {
            Log.e(TAG, "WiFi test aborted: invalid port $port")
            return@withContext false
        }

        val buffer = java.io.ByteArrayOutputStream(2048)
        val style = Style()
        if (fontType == "A") {
            style.setFontName(Style.FontName.Font_A_Default)
        } else {
            style.setFontName(Style.FontName.Font_B)
        }
        val escposCoffee = EscposCoffee(style, buffer)
        escposCoffee.printWifiTest(trimmedHost, port, fontType)

        val payload = buffer.toByteArray()
        var lastError: Exception? = null

        for (attempt in 1..WIFI_CONNECT_RETRIES) {
            try {
                Socket().use { socket ->
                    socket.connect(InetSocketAddress(trimmedHost, port), CONNECT_TIMEOUT_MS)
                    socket.tcpNoDelay = true
                    socket.getOutputStream().write(payload)
                    socket.getOutputStream().flush()
                }
                Log.d(TAG, "Test sent: ${payload.size} bytes to $trimmedHost:$port")
                return@withContext true
            } catch (e: ConnectException) {
                lastError = e
                Log.w(TAG, "WiFi connect refused (attempt $attempt): ${e.message}")
            } catch (e: SocketTimeoutException) {
                lastError = e
                Log.w(TAG, "WiFi connect timeout (attempt $attempt): ${e.message}")
            } catch (e: IOException) {
                lastError = e
                Log.w(TAG, "WiFi I/O error (attempt $attempt): ${e.message}")
            } catch (e: Exception) {
                lastError = e
                Log.w(TAG, "WiFi unexpected error (attempt $attempt): ${e.message}", e)
            }

            if (attempt < WIFI_CONNECT_RETRIES) {
                Thread.sleep(300)
            }
        }

        Log.e(
            TAG,
            "WiFi test failed after $WIFI_CONNECT_RETRIES attempts to $trimmedHost:$port: ${lastError?.message}",
            lastError
        )
        false
    }
}
