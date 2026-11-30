package com.wanqara.posnative.printers.core.print.utils.printer1

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.bluetooth.BluetoothSocket
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.usb.UsbManager
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat

import com.dantsu.escposprinter.connection.usb.UsbOutputStream
import com.dantsu.escposprinter.connection.usb.UsbPrintersConnections
import com.wanqara.posnative.printers.core.print.EscposCoffee
import com.wanqara.posnative.printers.core.print.messageBuilder.MediaBuilder
import com.wanqara.posnative.printers.core.printType.PrinterType
import com.github.anastaciocintra.escpos.Style
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.io.IOException
import java.io.OutputStream
import java.net.Socket
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.UUID
import androidx.core.content.edit
import com.wanqara.posnative.printers.data.AppStorage


class PrinterBuilder(private val tipo: String?,    private val context: Context,) {
    companion object {
        @Volatile
        var diagnosticsListener: ((event: PrinterDiagnosticsEvent) -> Unit)? = null
        const val BT_SPP_UUID = "00001101-0000-1000-8000-00805F9B34FB"
        const val BT_CONNECT_RETRIES = 2
        const val BT_WRITE_RETRIES = 2
    }

    data class PrinterDiagnosticsEvent(
        val transportType: String,
        val address: String?,
        val port: Int?,
        val bytesLength: Int,
        val startTimestamp: Long,
        val endTimestamp: Long,
        val success: Boolean,
        val errorMessage: String? = null
    )

    private var socketBluetooth: BluetoothSocket? = null
    private var streamBluetooth: OutputStream? = null
    var usbOutputStream: OutputStream? = null
    private var socketRed: Socket? = null
    private var streamRed: OutputStream? = null
    private val ACTION_USB_PERMISSION = "com.android.example.USB_PERMISSION"
    private var port: Int? = null
    private var address: String? = null
    private var bluetoothMac: String? = null

    private fun shouldOpenDrawer(js: JSONObject, fallback: Boolean): Boolean {
        val printOptions = js.optJSONObject("print_options")
        if (printOptions != null && printOptions.has("open_drawer")) {
            return printOptions.optBoolean("open_drawer", fallback)
        }
        if (js.has("openDrawer")) {
            return js.optBoolean("openDrawer", fallback)
        }
        if (js.has("open_drawer")) {
            return js.optBoolean("open_drawer", fallback)
        }
        return fallback
    }

    /**
     * Stores the BT MAC address for later lazy-connect.
     * Does NOT open the socket yet — connection happens in ensureBluetoothConnection()
     * right before the actual write, avoiding stale sockets from API fetch delays.
     */
    @SuppressLint("MissingPermission")
    fun InicializarImpresoraBluetooth(address: String): Boolean {
        this.bluetoothMac = address
        // Validate adapter is available
        val bluetoothAdapter = android.bluetooth.BluetoothAdapter.getDefaultAdapter()
        if (bluetoothAdapter == null || !bluetoothAdapter.isEnabled) {
            android.util.Log.e("PrinterBuilder", "BT adapter null or disabled")
            return false
        }
        // Validate MAC is reachable (bonded)
        return try {
            bluetoothAdapter.getRemoteDevice(address)
            true
        } catch (e: Exception) {
            android.util.Log.e("PrinterBuilder", "Invalid BT MAC: $address", e)
            false
        }
    }

    /**
     * Ensures the BT socket is connected and the output stream is ready.
     * If the connection is stale or closed, it reconnects automatically.
     * Called JUST BEFORE writing — not during setup() — to avoid timeouts
     * during API data fetch delays.
     */
    @SuppressLint("MissingPermission")
    private fun ensureBluetoothConnection(): OutputStream {
        val mac = bluetoothMac
            ?: throw com.wanqara.posnative.printers.core.print.queue.PrintException(
                com.wanqara.posnative.printers.core.print.queue.PrintError.BluetoothConnectionFailed(
                    "desconocida", "No se configuró dirección MAC Bluetooth"
                )
            )

        // Check if existing connection is still alive
        if (socketBluetooth?.isConnected == true && streamBluetooth != null) {
            return streamBluetooth!!
        }

        // Close stale connection if any
        closeBluetooth()

        val bluetoothAdapter = android.bluetooth.BluetoothAdapter.getDefaultAdapter()
        if (bluetoothAdapter == null || !bluetoothAdapter.isEnabled) {
            throw com.wanqara.posnative.printers.core.print.queue.PrintException(
                com.wanqara.posnative.printers.core.print.queue.PrintError.BluetoothNotEnabled()
            )
        }

        // Try connecting with retries
        var lastError: Exception? = null
        for (attempt in 1..BT_CONNECT_RETRIES) {
            try {
                android.util.Log.d("PrinterBuilder", "BT connect attempt $attempt/$BT_CONNECT_RETRIES to $mac")
                val device = bluetoothAdapter.getRemoteDevice(mac)
                val uuid = UUID.fromString(BT_SPP_UUID)
                val socket = device.createRfcommSocketToServiceRecord(uuid)
                socket.connect()
                socketBluetooth = socket
                streamBluetooth = socket.outputStream
                android.util.Log.d("PrinterBuilder", "BT connected to $mac on attempt $attempt")
                return streamBluetooth!!
            } catch (e: Exception) {
                lastError = e
                android.util.Log.w("PrinterBuilder", "BT connect attempt $attempt failed: ${e.message}")
                closeBluetooth()
                if (attempt < BT_CONNECT_RETRIES) {
                    Thread.sleep(500) // Brief pause before retry
                }
            }
        }

        throw com.wanqara.posnative.printers.core.print.queue.PrintException(
            com.wanqara.posnative.printers.core.print.queue.PrintError.BluetoothConnectionFailed(
                mac, lastError?.message ?: "No se pudo conectar después de $BT_CONNECT_RETRIES intentos"
            )
        )
    }

    fun closeBluetooth() {
        try { streamBluetooth?.close() } catch (_: Exception) {}
        try { socketBluetooth?.close() } catch (_: Exception) {}
        streamBluetooth = null
        socketBluetooth = null
    }
    fun InicializarImpresoraRed(direccion: String?, puerto: Int): Boolean {
        this.port = puerto
        this.address = direccion
        return true
    }

    fun closeRed() {
        try { streamRed?.close() } catch (_: Exception) {}
        try { socketRed?.close() } catch (_: Exception) {}
        streamRed = null
        socketRed = null
    }
    fun InintUsbPrinter(
        context: Context,
    ): Boolean {
        try {
            val usbReceiver = object : BroadcastReceiver() {
                override fun onReceive(context: Context, intent: Intent) {
                    if (ACTION_USB_PERMISSION == intent.action) {
                        synchronized(this) {
                            if (intent.getBooleanExtra(
                                    UsbManager.EXTRA_PERMISSION_GRANTED,
                                    false
                                )
                            ) {
                                try {
                                    val usbConnection =
                                        UsbPrintersConnections.selectFirstConnected(context)
                                    val usbManager =
                                        context.getSystemService(AppCompatActivity.USB_SERVICE) as UsbManager
                                    if (usbConnection != null) {
                                        usbOutputStream =
                                            UsbOutputStream(usbManager, usbConnection.device)
                                    }
                                } catch (e: Exception) {
                                    android.util.Log.w("PrinterBuilder", "Cleanup: ${e.message}")
                                }
                                return
                            }
                        }
                    }
                }
            }
            val filter = IntentFilter(ACTION_USB_PERMISSION)

            ContextCompat.registerReceiver(
                context,
                usbReceiver,
                filter,
                ContextCompat.RECEIVER_NOT_EXPORTED
            )
            val usbConnection = UsbPrintersConnections.selectFirstConnected(context)
            val usbManager =
                context.getSystemService(AppCompatActivity.USB_SERVICE) as UsbManager

            if (usbConnection != null) {
                val permissionIntent: PendingIntent = PendingIntent.getBroadcast(
                    context, 0, Intent(ACTION_USB_PERMISSION),
                    PendingIntent.FLAG_IMMUTABLE
                )
                if (!usbManager.hasPermission(usbConnection.device)) {
                    usbManager.requestPermission(usbConnection.device, permissionIntent)
                    context.getSharedPreferences("usb", 0).edit {
                        putBoolean("permissions", true)
                    }
                } else {
                    usbOutputStream = UsbOutputStream(usbManager, usbConnection.device)
                    context.getSharedPreferences("usb", 0).edit {
                        putBoolean("permissions", false)
                    }
                }
                return true
            }
        } catch (e: Exception) {
            android.util.Log.w("PrinterBuilder", "Cleanup: ${e.message}")
            return false
        }
        return false
    }

    fun closeUsbPrinter() {
        try {
            if (usbOutputStream != null) {
                usbOutputStream!!.close()
            }
        } catch (e: IOException) {
            android.util.Log.w("PrinterBuilder", "Error: ${e.message}", e)
        }
    }


    fun closeAll() {
        closeBluetooth()
        closeRed()
        closeUsbPrinter()
    }

    suspend fun imprimirFacturaElectronica(
        js: JSONObject?,
        sj: JSONObject?,
        caracteres: Int,
        openDrawer: Boolean = false
    ) {
        try {
            if (js == null) return
            val printerConfig = sj?.getJSONObject("printers")?.optJSONObject("invoice")
            val configCopies = TicketSections.getCopies(printerConfig)
            val lineSpacing = printerConfig?.optBoolean("line_spacing")

            val prn = PrinterHelpers(caracteres, configCopies)
            prn.iniciar()
            prn.dobleAltoOn()
            TicketSections.initPrinter(prn, printerConfig, js, this)

            // Company header (phone/email in the header stay commented out for invoices)
            TicketSections.printCompanyHeader(prn, js, sj, includePhoneAndEmail = false)
            prn.agregarSalto()

            // Document type + number
            prn.escribirTextoSinSalto("Factura Electrónica Nº:")
            prn.escribirTextoSinSalto(js.optString("number"))
            prn.agregarSalto()
            if (sj != null) {
                val env = if (sj.optString("environment") == "1") "Pruebas" else "Produccion"
                prn.escribirTextoSinSalto("Ambiente: $env")
                prn.escribirTextoSinSalto(" Emision: Normal")
            }
            prn.agregarSalto()
            prn.escribirTextoSinSalto("Clave de Acceso/Nº de Autorización:")
            prn.escribirTextoSinSalto(js.optString("access_key"))
            prn.agregarSalto()

            // Customer + seller + order
            TicketSections.printCustomerInfo(prn, js, printerConfig)
            TicketSections.printOrderInfo(prn, js)

            // Details table + totals + payment
            TicketSections.printDetailsTable(prn, js, caracteres)
            TicketSections.printTotals(prn, js, showTaxBreakdown = true)
            TicketSections.printPaymentMethods(prn, js, caracteres)

            // Additional information (includes combined observation) + delivery + footer
            TicketSections.printAdditionalInformation(
                prn,
                js,
                printerConfig,
                js.optJSONObject("subsidiary")
            )
            TicketSections.printDeliveryRecord(prn, js)
            TicketSections.printFooter(prn, printerConfig, tipo, lineSpacing)
            if (shouldOpenDrawer(js, openDrawer)) {
                prn.abrirGaveta1()
            }

            enviarImprimirConCopias(prn.getTrabajo(), configCopies)
        } catch (e: JSONException) {
            throw com.wanqara.posnative.printers.core.print.queue.PrintException(
                com.wanqara.posnative.printers.core.print.queue.PrintError.JsonParseError(
                    "factura", e.message?.substringBefore("(") ?: "campo desconocido", e.message ?: "Error de formato JSON"
                )
            )
        }
    }

        suspend fun imprimirRecibo(js: JSONObject?, sj : JSONObject?, caracteres: Int, openDrawer: Boolean = false) {
        try {
            if (js == null) return
            val printerConfig = sj?.getJSONObject("printers")?.optJSONObject("receipt")
            val configCopies = TicketSections.getCopies(printerConfig)
            val lineSpacing = printerConfig?.optBoolean("line_spacing")
            val showTaxes = printerConfig?.optBoolean("taxes") ?: false

            val prn = PrinterHelpers(caracteres, configCopies)
            prn.iniciar()
            TicketSections.initPrinter(prn, printerConfig, js, this)

            TicketSections.printCompanyHeader(prn, js, sj, includePhoneAndEmail = false)
            prn.agregarSalto()
            prn.escribirTextoSinSalto("Recibo ")
            prn.escribirTextoSinSalto(js.optString("number"))
            prn.agregarSalto()

            TicketSections.printCustomerInfo(prn, js, printerConfig)
            // Customer phone in the header — commented out; restore when needed.
            // val phones = js.optJSONObject("customer")?.optJSONArray("phones")
            // prn.escribirTextoSinSalto("Teléfono: ")
            // prn.escribirTextoSinSalto(if (phones != null && phones.length() > 0) phones.optString(0, "") else "Sin Teléfono")
            // prn.agregarSalto()
            TicketSections.printOrderInfo(prn, js)

            TicketSections.printDetailsTable(prn, js, caracteres)
            TicketSections.printTotals(prn, js, showTaxBreakdown = showTaxes)
            TicketSections.printPaymentMethods(prn, js, caracteres)
            TicketSections.printAdditionalInformation(
                prn,
                js,
                printerConfig,
                js.optJSONObject("subsidiary")
            )
            TicketSections.printDeliveryRecord(prn, js)
            TicketSections.printFooter(prn, printerConfig, tipo, lineSpacing)
            if (shouldOpenDrawer(js, openDrawer)) {
                prn.abrirGaveta1()
            }
            enviarImprimirConCopias(prn.getTrabajo(), configCopies)
        } catch (e: JSONException) {
            throw com.wanqara.posnative.printers.core.print.queue.PrintException(
                com.wanqara.posnative.printers.core.print.queue.PrintError.JsonParseError(
                    "recibo", e.message?.substringBefore("(") ?: "campo desconocido", e.message ?: "Error de formato JSON"
                )
            )
        }
    }

        suspend fun imprimirCotizacion(js: JSONObject?, sj : JSONObject?, caracteres: Int) {
        try {
            if (js == null) return
            val printerConfig = sj?.getJSONObject("printers")?.optJSONObject("receipt")
            val configCopies = TicketSections.getCopies(printerConfig)
            val lineSpacing = printerConfig?.optBoolean("line_spacing")
            val showTaxes = printerConfig?.optBoolean("taxes") ?: false

            val prn = PrinterHelpers(caracteres, configCopies)
            prn.iniciar()
            TicketSections.initPrinter(prn, printerConfig, js, this)

            TicketSections.printCompanyHeader(prn, js, sj)
            prn.agregarSalto()
            prn.escribirTextoSinSalto("Cotización ")
            prn.escribirTextoSinSalto(js.optString("number"))
            prn.agregarSalto()

            // Cotización uses "person" instead of "customer"
            prn.alineadoIzquierda()
            prn.escribirTextoSinSalto("Fecha: ")
            prn.escribirTextoSinSalto(js.optString("date"))
            prn.agregarSalto()
            val person = js.optJSONObject("person")
            if (person != null) {
                prn.escribirTextoSinSalto("Cliente: ")
                prn.escribirTextoSinSalto(person.optString("name", "N/A"))
                prn.agregarSalto()
                prn.escribirTextoSinSalto("Identificación: ")
                prn.escribirTextoSinSalto(person.optString("identity", "N/A"))
                prn.agregarSalto()
                prn.escribirTextoSinSalto("Teléfono: ")
                prn.escribirTextoSinSalto(person.optJSONArray("phones")?.optString(0, "N/A") ?: "N/A")
            }
            if (printerConfig?.optBoolean("user") == true) {
                val userData = js.optJSONObject("user")
                if (userData != null) {
                    prn.agregarSalto()
                    prn.escribirTextoSinSalto("Vendedor: ")
                    prn.escribirTextoSinSalto(userData.optString("name"))
                }
            }
            prn.agregarSalto()
            TicketSections.printOrderInfo(prn, js)

            TicketSections.printDetailsTable(prn, js, caracteres)
            TicketSections.printTotals(prn, js, showTaxBreakdown = showTaxes)
            prn.alineadoIzquierda()
            TicketSections.printObservation(prn, js, printerConfig, js.optJSONObject("subsidiary"))
            TicketSections.printDeliveryRecord(prn, js)
            TicketSections.printFooter(prn, printerConfig, tipo, lineSpacing)

            enviarImprimirConCopias(prn.getTrabajo(), configCopies)
        } catch (e: JSONException) {
            throw com.wanqara.posnative.printers.core.print.queue.PrintException(
                com.wanqara.posnative.printers.core.print.queue.PrintError.JsonParseError(
                    "cotización", e.message?.substringBefore("(") ?: "campo desconocido", e.message ?: "Error de formato JSON"
                )
            )
        }
    }

        suspend fun imprimirPreticket(js: JSONObject?,sj : JSONObject?, caracteres: Int) {
        try {
            if (js == null) return
            val printerConfig = sj?.getJSONObject("printers")?.optJSONObject("preticket")
            val configCopies = TicketSections.getCopies(printerConfig)
            val lineSpacing = printerConfig?.optBoolean("line_spacing")

            val prn = PrinterHelpers(caracteres, configCopies)
            prn.iniciar()
            TicketSections.initPrinter(prn, printerConfig, js, this)

            prn.escribirTextoSinSalto("PRETICKET")
            prn.agregarSalto()

            val subsidiary = if (js.has("subsidiary")) js.optJSONObject("subsidiary") else null
            if (sj != null && subsidiary != null) {
                TicketSections.printCompanyHeader(prn, js, sj)
            }
            prn.agregarSalto()
            prn.LineasIgualTexto("Orden " + js.optString("sequential", "N/A"))
            prn.agregarSalto()
            prn.alineadoIzquierda()

            if (js.has("table")) {
                val table = js.optJSONObject("table")
                val area = table?.optJSONObject("area")
                prn.escribirTextoSinSalto("Zona: ")
                prn.escribirTextoSinSalto(area?.optString("name", "N/A") ?: "N/A")
                prn.agregarSalto()
                prn.escribirTextoSinSalto("Mesa: ")
                prn.escribirTextoSinSalto(table?.optString("name", "N/A") ?: "N/A")
            }
            prn.agregarSalto()
            prn.escribirTextoSinSalto("Fecha : ")
            prn.escribirTextoSinSalto(js.optString("date", "N/A"))

            if (printerConfig?.optBoolean("user") == true) {
                prn.agregarSalto()
                prn.escribirTextoSinSalto("Atendido por: ")
                prn.escribirTextoSinSalto(js.optString("waiter", "N/A"))
                prn.agregarSalto()
            }
            prn.agregarSalto()

            // Billing data fields
            prn.LineasIgualTexto("Datos para Facturación")
            prn.agregarSalto()
            prn.LineaGuionTexto("Nombre: ")
            prn.agregarSalto()
            prn.LineaGuionTexto(" ")
            prn.agregarSalto()
            prn.LineaGuionTexto("Identificación: ")
            prn.agregarSalto()
            prn.LineaGuionTexto("Correo: ")
            prn.agregarSalto()
            prn.LineaGuionTexto("Teléfono: ")
            prn.agregarSalto()
            prn.LineaGuionTexto("Dirección: ")

            val tip = js.optDouble("tip", 0.0)
            val tipField = printerConfig?.optBoolean("tip")
            if (tipField == true && tip == 0.0) {
                prn.agregarSalto()
                prn.LineaGuionTexto("Propina: ")
            }
            prn.agregarSalto()

            // Details (only pending items)
            TicketSections.printDetailsTable(prn, js, caracteres, filterPending = true)

            prn.alineadoDerecha()
            if (tip > 0) {
                prn.agregarSalto()
                prn.escribirTextoSinSalto("Propina:")
                prn.agregarCaracteresDerecha(12, TicketSections.df.format(tip))
                prn.agregarSalto()
            }
            prn.escribirTextoSinSalto("Total A Pagar:")
            prn.agregarCaracteresDerecha(12, TicketSections.df.format(js.getDouble("total")))
            prn.agregarSalto()
            prn.agregarSalto()
            prn.alineadoIzquierda()
            prn.alineadoIzquierdaForce("ESTE DOCUMENTO ES UN PRETICKET")
            prn.alineadoIzquierdaForce("PARA REVISION DEL CLIENTE")
            prn.alineadoIzquierdaForce("NO CONSTITUYE FACTURA")
            prn.alineadoIzquierdaForce("NO TIENE VALIDEZ TRIBUTARIA")

            TicketSections.printFooter(prn, printerConfig, tipo, lineSpacing)
            enviarImprimirConCopias(prn.getTrabajo(), configCopies)
        } catch (e: JSONException) {
            throw com.wanqara.posnative.printers.core.print.queue.PrintException(
                com.wanqara.posnative.printers.core.print.queue.PrintError.JsonParseError(
                    "preticket", e.message?.substringBefore("(") ?: "campo desconocido", e.message ?: "Error de formato JSON"
                )
            )
        }
    }


     fun imprimirComandas(js: JSONObject?, sj : JSONObject?, caracteres: Int, printCode: String) {
        try {
            if (js == null) return

            // reutilizables
            //val detalles: JSONArray
            //var items: Int
            //var jo: JSONObject
            val printerConfig = sj?.getJSONObject("printers")?.optJSONObject("order")
            
            val configCopies: Int = printerConfig?.let { cfg ->
                when (val v = cfg.opt("copies")) {
                    is Number -> v.toInt()
                    is String -> v.toIntOrNull() ?: 1
                    else -> 1
                }
            } ?: 1
            
            // imprimir
                val prn = PrinterHelpers(caracteres, configCopies)

                prn.iniciar()
                val lineSpacing = printerConfig?.optBoolean("line_spacing")


            if (lineSpacing == true ) {
                prn.lineHeight2()
            }else {
                prn.lineHeight()
            }
            prn.alineadoCentro()
            val orderData = js


            //Font selection based on printerConfig
            val fontType = printerConfig?.optString("font") ?: "A"
            when (fontType.uppercase()) {
                "A" -> prn.setFontA() //Normal
                "B" -> prn.setFontB() //Pequeña
                "AA" -> prn.setFontAA() //Extra Grande
                "BB" -> prn.setFontBB() //Grande

            }

            val order_prints = orderData.getJSONArray("order_print_details")
            val commandSequential = orderData.optString("sequential") ?: "N/A"

            prn.agregarTexto("Orden " + (orderData.optJSONObject("order")?.optString("sequential") ?: "N/A"))
            prn.agregarTexto("$printCode - $commandSequential")
            prn.alineadoIzquierda()

            prn.agregarSalto()
            prn.agregarTexto("Mesero: " + (orderData.optString("responsible_name") ?: "N/A"))

            val isoDate = orderData.optString("date")
            val formattedDate = try {
                val parser = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSSSSS'Z'", Locale.getDefault())
                parser.timeZone = TimeZone.getTimeZone("UTC")
                val date = parser.parse(isoDate)
                val formatter = SimpleDateFormat("dd/MM/yyyy HH:mm:ss", Locale.getDefault())
                if (date != null) formatter.format(date) else "N/A"
            } catch (_: Exception) {
                "N/A"
            }
            val order = orderData.optJSONObject("order")
            if(order?.optJSONObject("table") != null){
                val table = order.optJSONObject("table")
                prn.agregarTexto("Comensales: " + (table?.optString("pax") ?: "N/A"))
                prn.agregarTexto("Area: " + (table?.optJSONObject("area")?.optString("name", "N/A") ?: "N/A"))
                prn.agregarTexto("Mesa: " + (table?.optString("name", "N/A") ?: "N/A") + " - " + order.optString("alias", "N/A"))
            }
            prn.agregarTexto("Fecha: $formattedDate")

            prn.LineasIgual()

                for (j in 0 until order_prints.length()) {
                    val jo = order_prints.getJSONObject(j)
                    val printersArray = jo.optJSONArray("printers")
                    var shouldPrint = false

                    if (printersArray != null) {
                        for (k in 0 until printersArray.length()) {
                            val printerObj = printersArray.getJSONObject(k)
                            if (printerObj.optString("code") == printCode) {
                                shouldPrint = true
                                break
                            }
                        }
                    }

                    if (shouldPrint) {
                        prn.escribirTextoSinSalto(
                            jo.optString("type") + jo.optInt("amount") + " " + jo.optString("product_name")
                        )
                        prn.agregarSalto()



                        val additionalInformationArr = try { jo.optJSONArray("additional_information") } catch (e: Exception) { null }
                        if (additionalInformationArr != null) {
                            for (i in 0 until additionalInformationArr.length()) {
                                val infoObj = additionalInformationArr.optJSONObject(i)
                                val observationsArr = infoObj?.optJSONArray("observations")
                                if (observationsArr != null) {
                                    for (idx in 0 until observationsArr.length()) {
                                        val obs = observationsArr.optJSONObject(idx)?.optString("item") ?: continue
                                        prn.escribirTextoSinSalto("Observación: "+obs)
                                        prn.agregarSalto()
                                    }
                                }
                                val extrasArr = infoObj?.optJSONArray("extras")
                                if (extrasArr != null) {
                                    for (idx in 0 until extrasArr.length()) {
                                        val extra = extrasArr.optJSONObject(idx)?.optString("item") ?: continue
                                        prn.escribirTextoSinSalto("Extra: "+extra)
                                        prn.agregarSalto()
                                    }
                                }
                            }
                        }
                    }
                }

            prn.LineasIgual()

            prn.negritaOn()

            prn.agregarTexto(orderData.optString("order_type") ?: "N/A" )


            prn.negritaOff()

            val line_breaks = printerConfig?.optInt("line_breaks") ?: 0
            for (i in 0 until line_breaks) {
                prn.agregarSalto()
            }
            prn.beep1()
            prn.beep2()
            if(tipo == PrinterType.BLUETOOTH.type) {
                prn.feed(6)
            }else {
                if (lineSpacing == true ) {
                    prn.feed(7)
                }else {

                    prn.feed(14)
                }
            }

            prn.cortar()
            enviarImprimirConCopias(prn.getTrabajo(), configCopies)
        } catch (e: JSONException) {
            throw com.wanqara.posnative.printers.core.print.queue.PrintException(
                com.wanqara.posnative.printers.core.print.queue.PrintError.JsonParseError(
                    "documento", e.message?.substringBefore("(") ?: "campo desconocido", e.message ?: "Error de formato JSON"
                )
            )
        }

    }



    fun imprimirCierreCaja(js: JSONObject?, sj: JSONObject?, caracteres: Int) {
        try {
            if (js == null) return

            val summary = js.getJSONObject("summary")
            val totals = summary.getJSONObject("totals")
            val paymentMethods = summary.optJSONArray("payment_methods")
            val salesByProduct = summary.optJSONArray("sales_by_product")
            val salesByHour = summary.optJSONObject("sales_by_hour")
            val movements = summary.optJSONArray("movements")
            val cashRegisterSettings = sj?.getJSONObject("printers")?.getJSONObject("cash_register")
            val lineSpacing = cashRegisterSettings?.optBoolean("line_spacing",false)


            val configCopies: Int = cashRegisterSettings?.let { cfg ->
                when (val v = cfg.opt("copies")) {
                    is Number -> v.toInt()
                    is String -> v.toIntOrNull() ?: 1
                    else -> 1
                }
            } ?: 1


                val prn = PrinterHelpers(caracteres, configCopies)
                prn.iniciar()

                prn.setFontA()
                if (lineSpacing == true ) {
                    prn.lineHeight2()
                }else {
                    prn.lineHeight()
                }

                prn.alineadoCentro()
                prn.negritaOn()
                prn.escribirTexto("Cierre de Caja")
                prn.negritaOff()
                prn.agregarSalto()


                prn.escribirTexto("Caja #" + js.optString("sequential"))
                prn.escribirTexto("Usuario: " + js.getJSONObject("user").optString("name"))

                val sub = js.getJSONObject("subsidiary")
                prn.escribirTexto(
                    "Sucursal: " + sub.optString("name")

                )
            prn.escribirTexto("PV: " + js.optJSONObject("checkout")?.optString("name","-"))

                prn.escribirTexto("Apertura: " + js.optString("opened_at"))
                prn.escribirTexto("Cierre: " + js.optString("closed_at", "-"))

                val currentDateTime = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()).format(Date())
                prn.escribirTexto("Impreso: $currentDateTime")
                prn.agregarSalto()
                prn.alineadoIzquierda()
                // ===========================
                // RESUMEN EFECTIVO — PARTE 1
                // ===========================
                prn.LineasGuion()

                prn.negritaOn()
                prn.alineadoCentro()
                prn.escribirTextoSinSalto("Efectivo esperado")
                prn.agregarCaracteresDerecha(caracteres - 17, "$" + TicketSections.df.format(totals.getDouble("expected_cash")))
                prn.agregarSalto()
                prn.negritaOff()

                prn.escribirTextoSinSalto("Efectivo contado")
                prn.agregarCaracteresDerecha(caracteres - 16, "$" + TicketSections.df.format(totals.getDouble("received_cash")))
                prn.agregarSalto()

                val difference = totals.getDouble("difference")
                val diffAbs = kotlin.math.abs(difference)
                val diffSuf = when {
                    difference < 0 -> "S"
                    difference > 0 -> "F"
                    else -> "C"
                }

                prn.escribirTextoSinSalto("Diferencia")
                prn.agregarCaracteresDerecha(caracteres - 10, TicketSections.df.format(diffAbs) + " " + diffSuf)
                prn.agregarSalto()

                // ===========================
                // RESUMEN EFECTIVO — PARTE 2
                // ===========================
                prn.LineasGuion()
                prn.negritaOn()
                prn.alineadoCentro()
                prn.escribirTexto("-- Resumen de Efectivo --")
                prn.alineadoIzquierda()
                prn.negritaOff()


                prn.escribirTextoSinSalto("Apertura")
                prn.agregarCaracteresDerecha(caracteres - 8, "$" + TicketSections.df.format(totals.getDouble("opening")))
                prn.agregarSalto()

                prn.escribirTextoSinSalto("Ventas en efectivo")
                prn.agregarCaracteresDerecha(caracteres - 18, "$" + TicketSections.df.format(totals.getDouble("sales_cash")))
                prn.agregarSalto()

                prn.escribirTextoSinSalto("+ Ingresos")
                prn.agregarCaracteresDerecha(caracteres - 10, "+" + TicketSections.df.format(totals.getDouble("revenue")))
                prn.agregarSalto()

                prn.escribirTextoSinSalto("- Egresos")
                prn.agregarCaracteresDerecha(caracteres - 9, "-" + TicketSections.df.format(totals.getDouble("expenses")))
                prn.agregarSalto()

                prn.negritaOn()
                prn.escribirTextoSinSalto("Total esperado")
                prn.agregarCaracteresDerecha(caracteres - 14, "$" + TicketSections.df.format(totals.getDouble("expected_cash")))
                prn.negritaOff()
                prn.agregarSalto()

                // ===========================
                // VENTAS
                // ===========================
                prn.LineasGuion()
                prn.negritaOn()
                prn.alineadoCentro()
                prn.escribirTexto("-- Ventas --")
                prn.alineadoIzquierda()
                prn.negritaOff()

                val totalsHour = salesByHour.optJSONObject("totals")

                prn.escribirTextoSinSalto("# Válidas")
                prn.agregarCaracteresDerecha(caracteres - 9, "" + TicketSections.df.format(totalsHour.optJSONObject("valid")?.optInt("count", 0)))

                prn.escribirTextoSinSalto("# Anuladas")
                prn.agregarCaracteresDerecha(caracteres - 10, "" + TicketSections.df.format(totalsHour.optJSONObject("canceled")?.optInt("count", 0)))

                prn.escribirTextoSinSalto("Total válidas")
                prn.agregarCaracteresDerecha(caracteres - 13, "$" + TicketSections.df.format(totals.getDouble("sales_total_valid")))


                prn.agregarSalto()

                // ===========================
                // INGRESOS POR FORMA DE PAGO
                // ===========================
                if (cashRegisterSettings?.optBoolean("payment_methods", false) == true) {
                    prn.LineasGuion()
                    prn.negritaOn()
                    prn.alineadoCentro()
                    prn.escribirTexto("-- Ingresos por forma de pago --")
                    prn.alineadoIzquierda()
                    prn.negritaOff()

                    if (paymentMethods != null && paymentMethods.length() > 0) {
                        for (i in 0 until paymentMethods.length()) {
                            val pm = paymentMethods.getJSONObject(i)
                            
                            val name = listOf("name", "label", "payment_method", "payment_method_name")
                                .mapNotNull { pm.optString(it).takeIf { s -> s.isNotEmpty() && s != "null" } }
                                .firstOrNull() ?: "Pago"
                            
                            val limitedName = if (name.length > caracteres - 12) name.substring(0, caracteres - 12) else name
                            
                            val amt = pm.optJSONObject("valid")?.optDouble("amount") ?: pm.optDouble("amount", 0.0)
                            val canceled = pm.optJSONObject("canceled")?.optDouble("amount") ?: 0.0

                            prn.escribirTextoSinSalto(limitedName)
                            prn.agregarCaracteresDerecha(caracteres - limitedName.length, "$" + TicketSections.df.format(amt))
                            prn.agregarSalto()
                            
                            if (canceled > 0.0) {
                                val canceledTxt = "-" + TicketSections.df.format(canceled)
                                prn.escribirTextoSinSalto("  - Anuladas")
                                prn.agregarCaracteresDerecha(caracteres - 12, canceledTxt)
                                prn.agregarSalto()
                            }
                        }
                    } else {
                        prn.escribirTexto("Sin pagos.")
                    }

                    val methodTotals = summary.optJSONObject("payment_methods_totals")
                        ?: summary.optJSONObject("payment_methods")?.optJSONObject("totals")

                    methodTotals?.optJSONObject("net")?.let { net ->
                        val netAmt = net.optDouble("amount", 0.0)
                        prn.negritaOn()
                        prn.escribirTextoSinSalto("Total neto")
                        prn.agregarCaracteresDerecha(caracteres - 10, "$" + TicketSections.df.format(netAmt))
                        prn.negritaOff()
                        prn.agregarSalto()
                    }
                }

                // ===========================
                // PROPINAS
                // ===========================
                if (cashRegisterSettings?.optBoolean("tip", false) == true) {
                    prn.LineasGuion()
                    prn.negritaOn()
                    prn.alineadoCentro()
                    prn.escribirTexto("-- Propinas --")
                    prn.alineadoIzquierda()
                    prn.negritaOff()

                    val tip = totals.optDouble("additional_tip_total", 0.0)

                    prn.escribirTextoSinSalto("Propinas adicionales")
                    prn.agregarCaracteresDerecha(caracteres - 20, "" + TicketSections.df.format(tip))
                }


                // ===========================
                // TOP PRODUCTOS
                // ===========================
                if (cashRegisterSettings?.optBoolean("sales_by_product", false) == true) {
                    prn.LineasGuion()
                    prn.negritaOn()
                    prn.alineadoCentro()
                    prn.escribirTexto("-- Top productos --")
                    prn.alineadoIzquierda()
                    prn.negritaOff()

                    val productList = mutableListOf<JSONObject>()
                    if (salesByProduct != null) {
                        for (i in 0 until salesByProduct.length()) {
                            salesByProduct.optJSONObject(i)?.let { productList.add(it) }
                        }
                    }

                    val orderedProducts = productList
                        .sortedByDescending { p -> p.optDouble("total_sold_with_taxes", p.optDouble("amount", 0.0)) }
                        .take(12)

                    if (orderedProducts.isNotEmpty()) {
                        for (p in orderedProducts) {
                            prn.escribirTextoSinSalto(p.optString("product_name"))
                            val productLength = p.optString("product_name").length
                            prn.agregarCaracteresDerecha(caracteres - productLength, "" + p.optInt("total_quantity"))

                            prn.escribirTextoSinSalto("   Importe:")
                            prn.agregarCaracteresDerecha(caracteres - 11, "$" + TicketSections.df.format(p.optDouble("total_sold_with_taxes")))
                            prn.agregarSalto()
                        }
                    } else {
                        prn.agregarSalto()
                        prn.escribirTextoSinSalto("No hay productos vendidos")
                        prn.agregarSalto()
                    }
                }

                // ===========================
                // HORA PICO
                // ===========================
                if (cashRegisterSettings?.optBoolean("sales_resume", false) == true) {
                    prn.LineasGuion()
                    prn.negritaOn()
                    prn.alineadoCentro()
                    prn.escribirTexto("-- Hora pico --")
                    prn.alineadoIzquierda()
                    prn.negritaOff()

                    val buckets = salesByHour.optJSONArray("buckets")
                    if (buckets != null && buckets.length() > 0) {
                        for(j in 0 until buckets.length()){
                            val bucket = buckets.getJSONObject(j)
                            val hour = bucket.optString("hour", "N/A")+":00:"
                            val money = "$" + TicketSections.df.format(bucket.optDouble("valid_amount", 0.0))

                            prn.escribirTextoSinSalto(hour)
                            val space = (caracteres - hour.length - money.length).coerceAtLeast(0)
                            prn.agregarCaracteres(space, "")
                            prn.escribirTextoSinSalto(money)
                            prn.agregarSalto()
                        }
                    } else {
                        prn.agregarSalto()
                        prn.escribirTexto("No hay datos disponibles")
                        prn.agregarSalto()
                    }
                }

                // ===========================
                // MOVIMIENTOS DE CAJA
                // ===========================
                if (cashRegisterSettings?.optBoolean("movements", false) == true) {
                    prn.LineasGuion()
                    prn.negritaOn()
                    prn.alineadoCentro()
                    prn.escribirTexto("-- Movimientos de caja --")
                    prn.alineadoIzquierda()
                    prn.negritaOff()

                    if (movements != null && movements.length() > 0) {
                        val limit = minOf(movements.length(), 8)
                        for (j in 0 until limit) {
                            val mov = movements.getJSONObject(j)
                            val typeStr = mov.optString("type")
                            val isIn = typeStr.equals("in", ignoreCase = true)

                            val concept = listOf("concept", "description", "observation")
                                .mapNotNull { mov.optString(it).takeIf { s -> s.isNotEmpty() && s != "null" } }
                                .firstOrNull() ?: (if (isIn) "Ingreso" else "Egreso")

                            val limitedConcept = if (concept.length > 18) concept.substring(0, 18) else concept

                            val rawAmount = if (mov.has("total")) mov.optDouble("total")
                                            else if (mov.has("amount")) mov.optDouble("amount")
                                            else mov.optDouble("value", 0.0)

                            val absAmount = kotlin.math.abs(rawAmount)
                            val formattedAmount = (if (isIn) "" else "-") + "$" + TicketSections.df.format(absAmount)

                            prn.escribirTextoSinSalto(limitedConcept)
                            val space = (caracteres - limitedConcept.length - formattedAmount.length).coerceAtLeast(0)
                            prn.agregarCaracteres(space, "")
                            prn.escribirTextoSinSalto(formattedAmount)
                            prn.agregarSalto()
                        }
                    } else {
                        prn.agregarSalto()
                        prn.escribirTexto("No hay movimientos de caja")
                        prn.agregarSalto()
                    }
                }

                // ===========================
                // OBSERVACIÓN (si existe)
                // ===========================
                prn.alineadoCentro()
                if (js.has("observation")) {
                    prn.LineasGuion()

                    prn.escribirTexto("Obs: " + js.optString("observation"))

                }

                // ===========================
                // CIERRE FINAL
                // ===========================


                prn.LineasGuion()
                prn.agregarSalto()
                val cierreTxt = when {
                    difference < 0 -> "Cierre con sobrante de $" + TicketSections.df.format(diffAbs)
                    difference > 0 -> "Cierre con faltante de $" + TicketSections.df.format(diffAbs)
                    else -> "Cierre cuadrado"
                }

                prn.escribirTexto(cierreTxt)
                prn.agregarSalto()
                prn.agregarSalto()
                prn.escribirTexto("------------------------")
                prn.escribirTexto("Firma")
                prn.agregarSalto()
                prn.escribirTexto("Gracias!")

                val line_breaks = cashRegisterSettings?.optInt("line_breaks") ?: 0
                for (i in 0 until line_breaks) {
                    prn.agregarSalto()
                }

                if(tipo == PrinterType.BLUETOOTH.type) {
                    prn.feed(6)
                }else {
                    if (lineSpacing == true ) {
                        prn.feed(7)
                    }else {

                        prn.feed(14)
                    }
                }
                prn.cortar()
                enviarImprimirConCopias(prn.getTrabajo(), configCopies)
            // end print job

        } catch (e: JSONException) {
            throw com.wanqara.posnative.printers.core.print.queue.PrintException(
                com.wanqara.posnative.printers.core.print.queue.PrintError.JsonParseError(
                    "documento", e.message?.substringBefore("(") ?: "campo desconocido", e.message ?: "Error de formato JSON"
                )
            )
        }
    }


    /**
     * Imprime comprobante de cobro/abono de cuenta por cobrar
     * @param js JSONObject con los datos del PaymentAccount
     * @param sj JSONObject con la configuración del sistema (settings)
     * @param caracteres Ancho de impresión en caracteres
     */
    suspend fun imprimirAbonoCuenta(js: JSONObject?, sj: JSONObject?, caracteres: Int) {
        try {
            if (js == null) return

            val printerConfig = sj?.getJSONObject("printers")?.optJSONObject("paymentAccounts")

            val configCopies: Int = printerConfig?.let { cfg ->
                when (val v = cfg.opt("copies")) {
                    is Number -> v.toInt()
                    is String -> v.toIntOrNull() ?: 1
                    else -> 1
                }
            } ?: 1


                val prn = PrinterHelpers(caracteres, configCopies)
                prn.iniciar()
                prn.dobleAltoOn()

                val lineSpacing = printerConfig?.optBoolean("line_spacing",true)
                val logo = printerConfig?.optBoolean("logo")

                if (lineSpacing == true) {
                    prn.lineHeight2()
                } else {
                    prn.lineHeight()
                }

                prn.alineadoCentro()

                // Font selection based on printerConfig
                val fontType = printerConfig?.optString("font") ?: "B"

                // Validate if the "image" key exists for logo
                val subsidiary = sj?.optJSONObject("subsidiary")
                val image = subsidiary?.optJSONObject("image")
                val url = image?.optString("full_path", "")

                if (!url.isNullOrEmpty() && logo == true) {
                    prn.logo(url, this, fontType)
                } else {
                }

                when (fontType.uppercase()) {
                    "A" -> prn.setFontA()
                    "B" -> prn.setFontB()
                    "AA" -> prn.setFontAA()
                    "BB" -> prn.setFontBB()
                }

                // ===========================
                // ENCABEZADO EMPRESA
                // ===========================
                if (sj != null) {
                    if (sj.optString("business_name") != "null") {
                        prn.escribirTextoSinSalto(sj.optString("business_name"))
                        prn.agregarSalto()
                    }
                    prn.escribirTextoSinSalto("RUC: " + sj.optString("ruc"))
                    prn.agregarSalto()
                    prn.escribirTextoSinSalto(sj.optString("address"))
                    prn.agregarSalto()
                    if (sj.optString("phone") != "null") {
                        prn.escribirTextoSinSalto("Tel: " + sj.optString("phone"))
                        prn.agregarSalto()
                    }
                }

                prn.agregarSalto()

                // ===========================
                // TÍTULO DEL COMPROBANTE
                // ===========================
                prn.negritaOn()
                prn.escribirTexto("COMPROBANTE DE COBRO / ABONO")
                prn.negritaOff()
                prn.LineasIgual()

                // ===========================
                // DATOS DEL COMPROBANTE
                // ===========================
                prn.alineadoIzquierda()

                // Número secuencial del abono
                val sequential = js.optString("sequential", "")
                val number = js.optString("number", "")
                //Numero
                prn.escribirTextoSinSalto("Nº: ")
                prn.escribirTextoSinSalto(number)
                prn.agregarSalto()

                // Secuencial
                prn.escribirTextoSinSalto("Sec: ")
                prn.escribirTextoSinSalto(sequential)
                prn.agregarSalto()

                // Referencia
                val reference = js.optString("reference", "")
                prn.escribirTextoSinSalto("Ref: ")
                prn.escribirTextoSinSalto(reference)
                prn.agregarSalto()

                // Fecha del último pago o fecha actual
                val payments = js.optJSONArray("payment_account_details")
//                val lastPaymentDate = if (payments != null && payments.length() > 0) {
//                    payments.getJSONObject(payments.length() - 1).optString("date", "")
//                } else {
//                    SimpleDateFormat("dd/MM/yyyy", Locale.getDefault()).format(Date())
//                }
//                prn.escribirTextoSinSalto("Fecha: ")
//                prn.escribirTextoSinSalto(lastPaymentDate)
//                prn.agregarSalto()

            //Fecha de expiracion

            val start_date = js.optString("start_date", "")
            val expiration_date = js.optString("expiration_date", "")

            // Only show expiration if different from start date
            if (start_date != expiration_date && expiration_date.isNotEmpty()) {
                val formattedExpiration = expiration_date.substring(0, 10) // Extract YYYY-MM-DD
                prn.escribirTextoSinSalto("Expira: ")
                prn.escribirTextoSinSalto(formattedExpiration)
                prn.agregarSalto()
            }


            prn.LineasGuion()

                // ===========================
                // DATOS DEL CLIENTE
                // ===========================
                prn.alineadoCentro()
                prn.negritaOn()
                prn.escribirTexto("CLIENTE")
                prn.negritaOff()
                prn.alineadoIzquierda()

                val person = js.optJSONObject("person")
                val customerName = person?.optString("name", "N/A") ?: "N/A"
                val customerIdentity = person?.optString("identity", "N/A") ?: "N/A"

                prn.escribirTextoSinSalto("Nombre: ")
                prn.escribirTextoSinSalto(customerName)
                prn.agregarSalto()

                prn.escribirTextoSinSalto("Ced/RUC: ")
                prn.escribirTextoSinSalto(customerIdentity)
                prn.agregarSalto()

                prn.LineasGuion()

                // ===========================
                // DOCUMENTO RELACIONADO
                // ===========================
                prn.alineadoCentro()
                prn.negritaOn()
                prn.escribirTexto("DOCUMENTO RELACIONADO")
                prn.negritaOff()
                prn.alineadoIzquierda()

                val paymentAccountable = js.optJSONObject("payment_accountable")
                if (paymentAccountable != null) {
                    val docNumber = paymentAccountable.optString("number", "N/A")
                    val docDate = paymentAccountable.optString("date", "N/A")
                    val docTotal = paymentAccountable.optDouble("total", 0.0)

                    prn.escribirTextoSinSalto("Numero: ")
                    prn.escribirTextoSinSalto(docNumber)
                    prn.agregarSalto()

                    prn.escribirTextoSinSalto("Fecha:  ")
                    prn.escribirTextoSinSalto(docDate)
                    prn.agregarSalto()

                    prn.escribirTextoSinSalto("Total:  ")
                    prn.escribirTextoSinSalto("$" + TicketSections.df.format(docTotal))
                    prn.agregarSalto()
                }



                prn.LineasIgual()

                // ===========================
                // DETALLE DE PAGOS (si hay)
                // ===========================
                if (payments != null && payments.length() > 0) {
                    prn.alineadoCentro()
                    prn.negritaOn()
                    prn.escribirTexto("DETALLE DE PAGOS")
                    prn.negritaOff()
                    prn.alineadoIzquierda()

                    // Find the most recent payment
                    var mostRecentPayment: JSONObject? = null
                    var mostRecentTimestamp = Long.MIN_VALUE
                    
                    for (j in 0 until payments.length()) {
                        val payment = payments.getJSONObject(j)
                        val rawPaymentDate = payment.optString("created_at", "")
                        val timestamp = try {
                            val inputFormat = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSSSSS'Z'", Locale.getDefault())
                            inputFormat.timeZone = TimeZone.getTimeZone("UTC")
                            inputFormat.parse(rawPaymentDate)?.time ?: 0L
                        } catch (e: Exception) {
                            0L
                        }
                        
                        if (timestamp > mostRecentTimestamp) {
                            mostRecentTimestamp = timestamp
                            mostRecentPayment = payment
                        }
                    }
                    
                    // Only print payments within 1 millisecond of the most recent
                    if (mostRecentPayment != null) {
                        for (j in 0 until payments.length()) {
                            val payment = payments.getJSONObject(j)
                            val rawPaymentDate = payment.optString("created_at", "")
                            val timestamp = try {
                                val inputFormat = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSSSSS'Z'", Locale.getDefault())
                                inputFormat.timeZone = TimeZone.getTimeZone("UTC")
                                inputFormat.parse(rawPaymentDate)?.time ?: 0L
                            } catch (e: Exception) {
                                0L
                            }
                            
                            if (kotlin.math.abs(timestamp - mostRecentTimestamp) <= 1) {
                                val paymentDate = try {
                                    val inputFormat = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSSSSS'Z'", Locale.getDefault())
                                    inputFormat.timeZone = TimeZone.getTimeZone("UTC")
                                    val date = inputFormat.parse(rawPaymentDate)
                                    SimpleDateFormat("dd/MM/yyyy", Locale.getDefault()).format(date!!)
                                } catch (e: Exception) {
                                    rawPaymentDate
                                }
                                val paymentTime = try {
                                    val inputFormat = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSSSSS'Z'", Locale.getDefault())
                                    inputFormat.timeZone = TimeZone.getTimeZone("UTC")
                                    val date = inputFormat.parse(rawPaymentDate)
                                    SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(date!!)
                                } catch (e: Exception) {
                                    ""
                                }
                                val paymentAmount = payment.optString("amount", "0")
                                val previousAmount = payment.optString("account_amount", "0")
                                val newAmount = payment.optString("new_amount", "0")
                                val paymentAmountDouble = paymentAmount.toDoubleOrNull() ?: 0.0
                                
                                val paymentable = payment.optJSONObject("paymentable")
                                val paymentMethod = paymentable?.optString("payment_method_name", "N/A") ?: "N/A"
                                val amountStr = "$" + TicketSections.df.format(paymentAmountDouble)

                                prn.escribirTextoSinSalto(paymentDate)
                                if (paymentTime.isNotEmpty()) {
                                    prn.agregarCaracteresDerecha((caracteres - paymentDate.length).coerceAtLeast(0), paymentTime)
                                }
                                prn.agregarSalto()
                                
                                prn.escribirTextoSinSalto(paymentMethod)
                                prn.agregarSalto()
                                
                                prn.escribirTextoSinSalto("Saldo anterior: ")
                                prn.agregarCaracteresDerecha((caracteres - 16).coerceAtLeast(0), "$" + TicketSections.df.format(previousAmount.toDoubleOrNull() ?: 0.0))
                                prn.agregarSalto()
                                
                                prn.escribirTextoSinSalto("Pago: ")
                                prn.agregarCaracteresDerecha((caracteres - 6).coerceAtLeast(0), amountStr)
                                prn.agregarSalto()
                                
                                prn.escribirTextoSinSalto("Nuevo saldo: ")
                                prn.agregarCaracteresDerecha((caracteres - 13).coerceAtLeast(0), "$" + TicketSections.df.format(newAmount.toDoubleOrNull() ?: 0.0))
                                prn.agregarSalto()

                                if (j < payments.length() - 1) {
                                    prn.LineasGuion()
                                }
                            }
                        }
                    }
                    prn.LineasIgual()

                }

    

                // ===========================
                // RESUMEN DE CUENTA
                // ===========================
                prn.alineadoCentro()
                prn.negritaOn()
                prn.escribirTexto("RESUMEN DE CUENTA")
                prn.negritaOff()
                prn.alineadoIzquierda()

                // Monto original (amount)
                val originalAmount = js.optDouble("amount", 0.0)
                val originalAmountValue = if (originalAmount > 1000) originalAmount / 100.0 else originalAmount

                // Monto abonado acumulado (payed_amount)
                val payedAmount = js.optDouble("payed_amount", 0.0)
                val payedAmountValue = if (payedAmount > 1000) payedAmount / 100.0 else payedAmount



                val labelWidth = 18 // "Monto original:" length

                prn.escribirTextoSinSalto("Monto original :")
                prn.agregarCaracteresDerecha(caracteres - 16, "$" + TicketSections.df.format(originalAmountValue))
                prn.agregarSalto()

                prn.escribirTextoSinSalto("Abonado acum.  :")
                prn.agregarCaracteresDerecha(caracteres - 16, "$" + TicketSections.df.format(payedAmountValue))
                prn.agregarSalto()

                                // Saldo pendiente (balance)
                val balance = js.optDouble("balance", 0.0)
                val balanceValue = if (balance > 1000) balance / 100.0 else balance
                prn.negritaOn()
                prn.escribirTextoSinSalto("Saldo pendiente:")
                prn.agregarCaracteresDerecha(caracteres - 16, "$" + TicketSections.df.format(balanceValue))
                prn.negritaOff()
                prn.agregarSalto()
                prn.LineasGuion()
                // ===========================
                // OBSERVACIÓN (si existe)
                // ===========================
                val observation = js.optString("observation", "")
                if (observation.isNotEmpty() && observation != "null") {
                    prn.alineadoIzquierda()
                    prn.escribirTextoSinSalto("Obs: ")
                    prn.escribirTextoSinSalto(observation)
                    prn.agregarSalto()
                    prn.agregarSalto()
                }

                // ===========================
                // PIE DE PÁGINA
                // ===========================


                // Usuario que imprime
                val user = AppStorage.getUserData(context)
                val userName = user?.name
                if (userName?.isNotEmpty() == true) {
                    prn.escribirTextoSinSalto("Usuario: ")
                    prn.escribirTextoSinSalto(userName)
                    prn.agregarSalto()
                }

                // Fecha y hora de impresión
                val currentDateTime = SimpleDateFormat("dd/MM/yyyy HH:mm:ss", Locale.getDefault()).format(Date())
                prn.escribirTextoSinSalto("Impreso: ")
                prn.escribirTextoSinSalto(currentDateTime)
                prn.agregarSalto()

                prn.alineadoCentro()
                prn.agregarSalto()
                prn.negritaOn()
                prn.escribirTexto("*** Gracias por su pago ***")
                prn.negritaOff()
                prn.agregarSalto()
                prn.agregarSalto()
                // ===========================
                // SALTOS Y CORTE
                // ===========================
                val lineBreaks = printerConfig?.optInt("line_breaks") ?: 0
                for (j in 0 until lineBreaks) {
                    prn.agregarSalto()
                }

                if (tipo == PrinterType.BLUETOOTH.type) {
                    prn.feed(6)
                } else {
                    if (lineSpacing == true) {
                        prn.feed(7)
                    } else {
                        prn.feed(14)
                    }
                }

                prn.cortar()

                enviarImprimirConCopias(prn.getTrabajo(), configCopies)

        } catch (e: JSONException) {
            throw com.wanqara.posnative.printers.core.print.queue.PrintException(
                com.wanqara.posnative.printers.core.print.queue.PrintError.JsonParseError(
                    "documento", e.message?.substringBefore("(") ?: "campo desconocido", e.message ?: "Error de formato JSON"
                )
            )
        }
    }

    fun abrirGaveta() {
        val prn = PrinterHelpers(50, 1)
        prn.abrirGaveta1()
        prn.abrirGaveta2()
        enviarImprimir(prn.getTrabajo())
    }



    /**
     * Sends ESC/POS job with N copies in a SINGLE socket connection.
     * The payload bytes are written N times in one stream without reconnecting.
     */
    fun enviarImprimirConCopias(trabajo: String, copias: Int) {
        val bytes = trabajo.toByteArray(Charsets.ISO_8859_1)
        if (copias <= 1) {
            enviarBytes(bytes)
        } else {
            val fullPayload = java.io.ByteArrayOutputStream(bytes.size * copias)
            repeat(copias) { fullPayload.write(bytes) }
            enviarBytes(fullPayload.toByteArray())
        }
    }

    /**
     * Sends the ESC/POS text job (pre-built by PrinterHelpers) as raw bytes.
     * Bypasses escpos-coffee entirely for text payloads.
     */
    fun enviarImprimir(trabajo: String) {
        enviarBytes(trabajo.toByteArray(Charsets.ISO_8859_1))
    }

    /**
     * Core transport: sends a raw byte array to the configured printer in ONE write+flush.
     *
     * - WiFi: plain java.net.Socket
     * - Bluetooth: existing RFCOMM stream
     * - USB: existing USB output stream
     *
     * No escpos-coffee involvement — raw bytes go straight to the printer hardware.
     */
    private fun enviarBytes(payload: ByteArray) {
        android.util.Log.d("PrinterBuilder", "enviarBytes: ${payload.size} bytes via $tipo")
        val startTs = System.currentTimeMillis()
        var success = false
        var error: String? = null
        try {
            when (tipo) {
                PrinterType.WIFI.type -> {
                    try {
                        java.net.Socket().use { socket ->
                            socket.connect(
                                java.net.InetSocketAddress(this.address, this.port!!),
                                5000
                            )
                            socket.soTimeout = 10000
                            socket.tcpNoDelay = true
                            val out = socket.getOutputStream()
                            out.write(payload)
                            out.flush()
                            success = true
                        }
                    } catch (e: java.net.ConnectException) {
                        error = "Impresora WiFi no accesible (${this.address}:${this.port})"
                        throw com.wanqara.posnative.printers.core.print.queue.PrintException(
                            com.wanqara.posnative.printers.core.print.queue.PrintError.WifiConnectionFailed(
                                address ?: "desconocida", port ?: 0,
                                "No se pudo conectar — verifique que la impresora está encendida y en la misma red"
                            )
                        )
                    } catch (e: java.net.SocketTimeoutException) {
                        error = "Timeout conectando a impresora WiFi (${this.address}:${this.port})"
                        throw com.wanqara.posnative.printers.core.print.queue.PrintException(
                            com.wanqara.posnative.printers.core.print.queue.PrintError.WifiConnectionFailed(
                                address ?: "desconocida", port ?: 0,
                                "Tiempo de espera agotado — la impresora no respondió en 5 segundos"
                            )
                        )
                    } catch (e: java.io.IOException) {
                        error = e.message ?: "Error de comunicación WiFi"
                        throw com.wanqara.posnative.printers.core.print.queue.PrintException(
                            com.wanqara.posnative.printers.core.print.queue.PrintError.WifiConnectionFailed(
                                address ?: "desconocida", port ?: 0, error!!
                            )
                        )
                    }
                }
                PrinterType.BLUETOOTH.type -> {
                    var writeError: Exception? = null
                    for (attempt in 1..BT_WRITE_RETRIES) {
                        try {
                            val stream = ensureBluetoothConnection()
                            // Write in chunks — BT thermal printers have small receive
                            // buffers (~4KB). A single large write() overflows the buffer
                            // and the printer silently drops data.
                            val chunkSize = 512
                            var offset = 0
                            while (offset < payload.size) {
                                val end = minOf(offset + chunkSize, payload.size)
                                stream.write(payload, offset, end - offset)
                                stream.flush()
                                offset = end
                                if (offset < payload.size) Thread.sleep(50)
                            }
                            // BT printers need time to process the full payload
                            // before the socket closes
                            Thread.sleep(3000)
                            success = true
                            break
                        } catch (pe: com.wanqara.posnative.printers.core.print.queue.PrintException) {
                            throw pe
                        } catch (e: java.io.IOException) {
                            writeError = e
                            android.util.Log.w("PrinterBuilder", "BT write attempt $attempt failed: ${e.message}")
                            closeBluetooth()
                            if (attempt < BT_WRITE_RETRIES) Thread.sleep(500)
                        }
                    }
                    if (!success) {
                        error = writeError?.message ?: "Error de escritura Bluetooth"
                        throw com.wanqara.posnative.printers.core.print.queue.PrintException(
                            com.wanqara.posnative.printers.core.print.queue.PrintError.TransportFailed(
                                "Bluetooth",
                                "Error enviando datos después de $BT_WRITE_RETRIES intentos: $error"
                            )
                        )
                    }
                }
                else -> {
                    val stream = usbOutputStream
                        ?: throw com.wanqara.posnative.printers.core.print.queue.PrintException(
                            com.wanqara.posnative.printers.core.print.queue.PrintError.StreamNull("USB")
                        )
                    stream.write(payload)
                    stream.flush()
                    success = true
                }
            }
        } catch (pe: com.wanqara.posnative.printers.core.print.queue.PrintException) {
            throw pe
        } catch (e: Exception) {
            error = e.message ?: "Error de transporte desconocido"
            throw com.wanqara.posnative.printers.core.print.queue.PrintException(
                com.wanqara.posnative.printers.core.print.queue.PrintError.TransportFailed(tipo ?: "UNKNOWN", error!!)
            )
        } finally {
            val endTs = System.currentTimeMillis()
            val diagAddress = when (tipo) {
                PrinterType.BLUETOOTH.type -> bluetoothMac
                else -> address
            }
            diagnosticsListener?.invoke(
                PrinterDiagnosticsEvent(
                    transportType = tipo ?: "UNKNOWN",
                    address = diagAddress, port = port,
                    bytesLength = payload.size,
                    startTimestamp = startTs, endTimestamp = endTs,
                    success = success, errorMessage = error
                )
            )
        }
    }

    /**
     * Prints media content (images, QR codes, barcodes) using escpos-coffee.
     *
     * Unlike text tickets, media requires escpos-coffee's image encoding.
     * Strategy: escpos-coffee writes to a ByteArrayOutputStream in memory,
     * then we send all accumulated bytes in ONE write via enviarBytes().
     */
    suspend fun printMediaJob(mediaBuilder: MediaBuilder, caracteres: Int, fontName: String = "A") {
        try {
            val payload = bufferMediaJob(mediaBuilder, caracteres, fontName)
            if (payload.isEmpty()) return
            enviarBytes(payload)
        } catch (pe: com.wanqara.posnative.printers.core.print.queue.PrintException) {
            throw pe
        } catch (e: Exception) {
            throw com.wanqara.posnative.printers.core.print.queue.PrintException(
                com.wanqara.posnative.printers.core.print.queue.PrintError.TransportFailed(
                    tipo ?: "UNKNOWN", e.message ?: "Error de transporte de media"
                )
            )
        }
    }

    /**
     * Buffers media content (images/QR/barcodes) into a ByteArray WITHOUT sending.
     * Used by logo() to embed image bytes into the PrinterHelpers trabajo buffer
     * so that logo + text are sent as ONE write — critical for BT printers.
     */
    suspend fun bufferMediaJob(mediaBuilder: MediaBuilder, caracteres: Int, fontName: String = "A"): ByteArray {
        val buffer = java.io.ByteArrayOutputStream(8192)
        val style = Style()
        val escposCoffee = EscposCoffee(style, buffer, caracteres, fontName)
        escposCoffee.printMedia(mediaBuilder)
        return buffer.toByteArray()
    }

}

