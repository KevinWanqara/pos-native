package com.wanqara.posnative.printers.core.print.utils.printer1

import android.content.Context
import com.wanqara.posnative.printers.core.printType.PrinterType
import com.wanqara.posnative.printers.domain.models.Printers
import com.wanqara.posnative.printers.api.ApiClient
import com.wanqara.posnative.printers.data.AppStorage
import com.wanqara.posnative.printers.core.print.queue.PrintError
import com.wanqara.posnative.printers.core.print.queue.PrintException

import org.json.JSONObject
import org.json.JSONArray
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Result of a single command execution within a batch.
 */
data class CommandResult(
    val command: String,
    val id: String,
    val success: Boolean,
    val errorMessage: String? = null
)

class Discrimination(
    private val allPrinters: List<Printers>,
    private val context: Context,
) {
    private val settingJson: JSONObject? = AppStorage.getSettings(context)?.let { JSONObject(it) }

    private var printer: Printers? = null
    private var printerBuilder: PrinterBuilder? = null
    /** Stores a descriptive setup error if the last setup() call failed. */
    private var lastSetupError: String? = null
    /** Cache key to detect when printer changes — avoids re-connecting to same device. */
    private var lastPrinterKey: String? = null

    private data class ParsedCommand(
        val command: String,
        val id: String,
        val openDrawer: Boolean
    )

    private data class ParsedTransactionId(
        val id: String,
        val openDrawer: Boolean?
    )

    private fun parseTransactionId(rawId: String): ParsedTransactionId {
        val cleanId = rawId.substringBefore("?").substringBefore("&").trim()
        val openDrawer = rawId
            .split("&", "?")
            .mapNotNull {
                val parts = it.split("=", limit = 2)
                if (parts.size == 2) parts[0].trim() to parts[1].trim() else null
            }
            .firstOrNull { (key, _) ->
                key.equals("openDrawer", ignoreCase = true) ||
                    key.equals("open_drawer", ignoreCase = true) ||
                    key.equals("gaveta", ignoreCase = true) ||
                    key.equals("drawer", ignoreCase = true)
            }
            ?.second
            ?.let { value ->
                when (value.lowercase()) {
                    "1", "true", "yes", "y", "si", "on", "open" -> true
                    "0", "false", "no", "n", "off", "close", "closed" -> false
                    else -> null
                }
            }

        return ParsedTransactionId(cleanId, openDrawer)
    }

    private fun setup(document: String, commands: Array<String>) {
        val start = System.currentTimeMillis()
        lastSetupError = null
        printer = allPrinters.find { it.documentType == document }

        if (printer != null) {
            // Reuse existing connection if same printer type + address
            val currentKey = "${printer!!.type}:${printer!!.address}:${printer!!.port}"
            if (printerBuilder != null && lastPrinterKey == currentKey) {
                android.util.Log.d("Discrimination", "Reusing existing connection for $document ($currentKey)")
                val dur = System.currentTimeMillis() - start
                PrintDiagnosticsBus.phaseListener?.invoke(
                    PrintDiagnosticsBus.PhaseEvent(document, "setup-reuse", dur, true))
                return
            }

            // Different printer — close old connection first
            printerBuilder?.closeAll()
            printerBuilder = null
            lastPrinterKey = null

            try {
                when (printer!!.type) {
                    PrinterType.WIFI.type -> {
                        printerBuilder = PrinterBuilder(PrinterType.WIFI.type, context)
                        printerBuilder!!.InicializarImpresoraRed(printer!!.address, printer!!.port!!)
                    }
                    PrinterType.BLUETOOTH.type -> {
                        printerBuilder = PrinterBuilder(PrinterType.BLUETOOTH.type, context)
                        val btOk = printerBuilder!!.InicializarImpresoraBluetooth(printer!!.address!!)
                        if (!btOk) {
                            lastSetupError = "No se pudo conectar a la impresora Bluetooth (${printer!!.address}) — verifique que está encendida y emparejada"
                            printerBuilder = null
                        }
                    }
                    PrinterType.SERVER.type -> {
                        printerBuilder = null  // SERVER handled via HTTP
                    }
                    else -> {
                        printerBuilder = PrinterBuilder(PrinterType.USB.type, context)
                        val usbOk = printerBuilder!!.InintUsbPrinter(context)
                        if (!usbOk) {
                            lastSetupError = "No se detectó impresora USB conectada — verifique la conexión y permisos"
                            printerBuilder = null
                        }
                    }
                }
                if (printerBuilder != null) lastPrinterKey = currentKey
            } catch (e: Exception) {
                lastSetupError = "Error inicializando impresora ${printer!!.type} para \"$document\": ${e.message}"
                printerBuilder = null
            }
        } else {
            lastSetupError = "No hay impresora configurada para el tipo de documento \"$document\""
            android.util.Log.e("Discrimination", lastSetupError!!)
            printerBuilder?.closeAll()
            printerBuilder = null
            lastPrinterKey = null
        }

        val dur = System.currentTimeMillis() - start
        val setupSuccess = printerBuilder != null || (printer != null && printer!!.type == PrinterType.SERVER.type)
        PrintDiagnosticsBus.phaseListener?.invoke(
            PrintDiagnosticsBus.PhaseEvent(document, "setup", dur, setupSuccess,
                if (!setupSuccess) "error=$lastSetupError" else null)
        )
    }

    /**
     * Executes all command pairs. Returns true if ALL commands succeeded, false otherwise.
     *
     * The [onCommandProgress] callback now includes an error reason on failure.
     * The [commandResults] list is populated with per-command results for detailed reporting.
     */
    val commandResults = mutableListOf<CommandResult>()

    suspend operator fun invoke(
        commands: Array<String>,
        onCommandProgress: ((current: Int, total: Int, command: String, success: Boolean) -> Unit)? = null
    ): Boolean {
        commandResults.clear()
        var errorCount = 0
        var errorCommand: Array<String> = arrayOf()
        if (commands.isEmpty()) return false

        // Parse commands as pairs: (command, id)
        val pendingCommandPairs = mutableListOf<Pair<String, ParsedTransactionId>>()
        var i = 0
        while (i < commands.size) {
            val rawCommand = commands[i].trim().removePrefix("//").removePrefix("wanqaraprintermobile://").trimStart('/')
            val id = commands.getOrNull(i + 1)?.trim()
            if (id.isNullOrEmpty()) {
                android.util.Log.e("Discrimination", "Invalid command format: missing ID for command '$rawCommand'")
                commandResults.add(CommandResult(rawCommand, "", false, "Formato inválido: falta ID para el comando"))
                errorCount++
                errorCommand = errorCommand.plus(rawCommand)
                i += 2
                continue
            }
            val parsedId = parseTransactionId(id)
            android.util.Log.d(
                "Discrimination",
                "PARSED_TRANSACTION_ID command=$rawCommand raw=$id id=${parsedId.id} openDrawer=${parsedId.openDrawer}"
            )
            PrintDiagnosticsBus.appendPersistentLog(
                context,
                "PARSED_TRANSACTION_ID command=$rawCommand raw=$id id=${parsedId.id} openDrawer=${parsedId.openDrawer}"
            )
            pendingCommandPairs.add(rawCommand to parsedId)
            i += 2
        }

        if (pendingCommandPairs.isEmpty()) {
            android.util.Log.e("Discrimination", "No valid command pairs found.")
            return false
        }

        val batchOpenDrawer = pendingCommandPairs
            .asReversed()
            .firstOrNull { it.second.openDrawer != null }
            ?.second
            ?.openDrawer
            ?: false
        val commandPairs = pendingCommandPairs.map { (command, parsedId) ->
            ParsedCommand(command, parsedId.id, parsedId.openDrawer ?: batchOpenDrawer)
        }
        android.util.Log.d(
            "Discrimination",
            "PARSED_BATCH_OPTIONS openDrawer=$batchOpenDrawer commands=${commandPairs.size}"
        )
        PrintDiagnosticsBus.appendPersistentLog(
            context,
            "PARSED_BATCH_OPTIONS openDrawer=$batchOpenDrawer commands=${commandPairs.size}"
        )

        val totalPairs = commandPairs.size

        for ((index, pair) in commandPairs.withIndex()) {
            val command = pair.command
            val transactionID = pair.id
            val openDrawer = pair.openDrawer
            var commandSuccess = false
            var commandErrorMsg: String? = null

            if (command.isEmpty() || transactionID.isEmpty()) {
                commandErrorMsg = "Comando o ID vacío (command='$command', id='$transactionID')"
                android.util.Log.e("Discrimination", commandErrorMsg)
                errorCount++
                errorCommand = errorCommand.plus(command)
                commandResults.add(CommandResult(command, transactionID, false, commandErrorMsg))
                onCommandProgress?.invoke(index + 1, totalPairs, command, false)
                continue
            }

            // ── Setup printer ──
            setup(command, commands)
            android.util.Log.d("Discrimination", "After setup: printerBuilder is ${if (printerBuilder != null) "NOT NULL" else "NULL"}")

            // Check setup failure early
            if (printerBuilder == null && (printer == null || printer!!.type != PrinterType.SERVER.type)) {
                commandErrorMsg = lastSetupError ?: "No se pudo inicializar la impresora para \"$command\""
                android.util.Log.e("Discrimination", commandErrorMsg)
                errorCount++
                errorCommand = errorCommand.plus(command)
                commandResults.add(CommandResult(command, transactionID, false, commandErrorMsg))
                onCommandProgress?.invoke(index + 1, totalPairs, command, false)
                continue
            }

            // ── Fetch data ──
            val fetchStart = System.currentTimeMillis()
            var fetchError: String? = null
            android.util.Log.d(
                "Discrimination",
                "FETCH_REQUEST command=$command id=$transactionID"
            )
            PrintDiagnosticsBus.appendPersistentLog(
                context,
                "FETCH_REQUEST command=$command id=$transactionID"
            )
            val jsonObject = withContext(Dispatchers.IO) {
                try {
                    when {
                        command == "IMPRESION_COTIZACION" -> {
                            android.util.Log.d("Discrimination", "FETCH_BRANCH quotes.getQuoteById id=$transactionID")
                            val quotesService = ApiClient.createQuotesService(context)
                            val quote = quotesService.getQuoteById(transactionID).data
                            JSONObject(com.google.gson.Gson().toJson(quote))
                        }
                        command == "IMPRESION_PRE_TICKET" -> {
                            android.util.Log.d("Discrimination", "FETCH_BRANCH order.getOrderById id=$transactionID")
                            val orderService = ApiClient.createOrderService(context)
                            val order = orderService.getOrderById(transactionID).data
                            JSONObject(com.google.gson.Gson().toJson(order))
                        }
                        command.startsWith("IMPRESION_COMANDA") -> {
                            android.util.Log.d("Discrimination", "FETCH_BRANCH orderPrint.getOrderPrintById id=$transactionID")
                            val orderPrintService = ApiClient.createOrderPrintService(context)
                            val orderPrint = orderPrintService.getOrderPrintById(transactionID).data
                            JSONObject(com.google.gson.Gson().toJson(orderPrint))
                        }
                        command == "IMPRESION_CIERRE_CAJA" -> {
                            android.util.Log.d("Discrimination", "FETCH_BRANCH cashRegister.getCashRegisterById id=$transactionID")
                            val cashRegisterService = ApiClient.createCashRegisterService(context)
                            val cashRegister = cashRegisterService.getCashRegisterById(transactionID).data
                            JSONObject(com.google.gson.Gson().toJson(cashRegister))
                        }
                        command == "IMPRESION_ABONO_CUENTA" -> {
                            android.util.Log.d("Discrimination", "FETCH_BRANCH paymentAccount.fetchAccount id=$transactionID")
                            val paymentAccountService = ApiClient.createPaymentAccountService(context)
                            val paymentAccount = paymentAccountService.fetchAccount(transactionID).data
                            JSONObject(com.google.gson.Gson().toJson(paymentAccount))
                        }
                        else -> {
                            android.util.Log.d("Discrimination", "FETCH_BRANCH sales.getSalesById id=$transactionID")
                            val salesService = ApiClient.createSalesService(context)
                            val sale = salesService.getSalesById(transactionID).data
                            JSONObject(com.google.gson.Gson().toJson(sale))
                        }
                    }
                } catch (e: retrofit2.HttpException) {
                    fetchError = com.wanqara.posnative.printers.api.HttpErrorHandler.handleHttp(e, "Obtener datos de \"$command\"")
                    android.util.Log.e("Discrimination", fetchError!!, e)
                    null
                } catch (e: Exception) {
                    fetchError = com.wanqara.posnative.printers.api.HttpErrorHandler.handle(e, "Obtener datos de \"$command\"")
                    android.util.Log.e("Discrimination", fetchError!!, e)
                    null
                }
            }
            val fetchDur = System.currentTimeMillis() - fetchStart
            PrintDiagnosticsBus.phaseListener?.invoke(
                PrintDiagnosticsBus.PhaseEvent(command, "fetch-data", fetchDur, jsonObject != null,
                    if (jsonObject == null) "error=$fetchError" else null)
            )

            if (jsonObject == null) {
                commandErrorMsg = fetchError ?: "No se pudieron obtener los datos para \"$command\" (ID: ${transactionID.take(8)}…)"
                android.util.Log.e("Discrimination", commandErrorMsg)
                errorCount++
                errorCommand = errorCommand.plus(command)
                commandResults.add(CommandResult(command, transactionID, false, commandErrorMsg))
                onCommandProgress?.invoke(index + 1, totalPairs, command, false)
                continue
            }

            // ── Print via ESC/POS (local printer) ──
            if (printerBuilder != null) {
                try {
                    val phaseStart = System.currentTimeMillis()
                    when (command) {
                        "IMPRESION_FACTURA_ELECTRONICA" -> {
                            printerBuilder!!.imprimirFacturaElectronica(jsonObject, settingJson, printer!!.charactersNumber, openDrawer)
                        }
                        "IMPRESION_RECIBO" -> {
                            printerBuilder!!.imprimirRecibo(jsonObject, settingJson, printer!!.charactersNumber, openDrawer)
                        }
                        "IMPRESION_COTIZACION" -> {
                            printerBuilder!!.imprimirCotizacion(jsonObject, settingJson, printer!!.charactersNumber)
                        }
                        "IMPRESION_PRE_TICKET" -> {
                            printerBuilder!!.imprimirPreticket(jsonObject, settingJson, printer!!.charactersNumber)
                        }
                        "IMPRESION_COMANDA:COCINA", "IMPRESION_COMANDA:BARRA", "IMPRESION_COMANDA:OTROS" -> {
                            val comandaType = when (command) {
                                "IMPRESION_COMANDA:COCINA" -> "A"
                                "IMPRESION_COMANDA:BARRA" -> "B"
                                "IMPRESION_COMANDA:OTROS" -> "C"
                                else -> ""
                            }
                            printerBuilder!!.imprimirComandas(jsonObject, settingJson, printer!!.charactersNumber, comandaType)
                        }
                        "IMPRESION_CIERRE_CAJA" -> {
                            printerBuilder!!.imprimirCierreCaja(jsonObject, settingJson, printer!!.charactersNumber)
                        }
                        "IMPRESION_ABONO_CUENTA" -> {
                            printerBuilder!!.imprimirAbonoCuenta(jsonObject, settingJson, printer!!.charactersNumber)
                        }
                        else -> {
                            commandErrorMsg = "Tipo de documento no reconocido: \"$command\""
                            android.util.Log.e("Discrimination", commandErrorMsg)
                            errorCount++
                            errorCommand = errorCommand.plus(command)
                        }
                    }
                    val phaseDur = System.currentTimeMillis() - phaseStart
                    PrintDiagnosticsBus.phaseListener?.invoke(PrintDiagnosticsBus.PhaseEvent(command, "print-command", phaseDur, true))

                    if (printerBuilder?.usbOutputStream != null) {
                        printerBuilder?.usbOutputStream?.flush()
                        kotlinx.coroutines.delay(200)
                    }
                    if (commandErrorMsg == null) commandSuccess = true

                } catch (pe: PrintException) {
                    commandErrorMsg = pe.printError.displayMessage
                    android.util.Log.e("Discrimination", "PrintException for $command: ${pe.printError.logMessage}", pe)
                    errorCount++
                    errorCommand = errorCommand.plus(command)
                } catch (e: Exception) {
                    commandErrorMsg = "Error imprimiendo \"$command\": ${e.message ?: "error desconocido"}"
                    android.util.Log.e("Discrimination", commandErrorMsg, e)
                    errorCount++
                    errorCommand = errorCommand.plus(command)
                }
            } else if (printer != null && printer!!.type == PrinterType.SERVER.type) {
                // ── Print via SERVER (HTTP to C# service) ──
                try {
                    val phaseStart = System.currentTimeMillis()
                    val address = printer!!.address ?: ""
                    val baseUrl = "http://$address:51512/"

                    val settingsStr = AppStorage.getSettings(context) ?: ""
                    val settingsJson = if (settingsStr.isNotEmpty()) JSONObject(settingsStr) else JSONObject()

                    val dataJson = jsonObject
                    dataJson.put("settings", settingsJson)

                    // Calculate summary for sales types
                    if (command == "IMPRESION_FACTURA_ELECTRONICA" || command == "IMPRESION_RECIBO" || command == "IMPRESION_PRE_TICKET") {
                        val summaryJson = JSONObject()
                        summaryJson.put("discount", String.format(java.util.Locale.US, "%.2f", dataJson.optDouble("discount", 0.0)))
                        summaryJson.put("subtotal", String.format(java.util.Locale.US, "%.2f", dataJson.optDouble("subtotal", 0.0)))
                        summaryJson.put("total", String.format(java.util.Locale.US, "%.2f", dataJson.optDouble("total", 0.0)))

                        val originalSummary = dataJson.optJSONObject("summary")
                        if (originalSummary != null) {
                            val subtotalRates = originalSummary.optJSONArray("subtotal_rate")
                            if (subtotalRates != null) {
                                val newSubtotalRates = JSONArray()
                                for (k in 0 until subtotalRates.length()) {
                                    val rateObj = subtotalRates.getJSONObject(k)
                                    val newRateObj = JSONObject()
                                    newRateObj.put("rate", rateObj.optString("rate"))
                                    newRateObj.put("subtotal", String.format(java.util.Locale.US, "%.2f", rateObj.optDouble("subtotal", 0.0)))
                                    newSubtotalRates.put(newRateObj)
                                }
                                summaryJson.put("subtotal_rate", newSubtotalRates)
                            }
                            val ivaRates = originalSummary.optJSONArray("iva_rate")
                            if (ivaRates != null) {
                                val newIvaRates = JSONArray()
                                for (k in 0 until ivaRates.length()) {
                                    val rateObj = ivaRates.getJSONObject(k)
                                    val newRateObj = JSONObject()
                                    newRateObj.put("rate", rateObj.optString("rate"))
                                    newRateObj.put("iva", String.format(java.util.Locale.US, "%.2f", rateObj.optDouble("iva", 0.0)))
                                    newIvaRates.put(newRateObj)
                                }
                                summaryJson.put("iva_rate", newIvaRates)
                            }
                        }
                        dataJson.put("summary", summaryJson)
                    }

                    val serverService = ApiClient.createServerPrinterService(context, baseUrl)
                    val gsonData = com.google.gson.JsonParser().parse(dataJson.toString()).asJsonObject

                    val request = when (command) {
                        "IMPRESION_FACTURA_ELECTRONICA" -> com.wanqara.posnative.printers.api.ServerPrintRequest(data = gsonData, printType = "01", openDrawer = openDrawer)
                        "IMPRESION_RECIBO" -> com.wanqara.posnative.printers.api.ServerPrintRequest(data = gsonData, printType = "03", openDrawer = openDrawer)
                        "IMPRESION_PRE_TICKET" -> com.wanqara.posnative.printers.api.ServerPrintRequest(data = gsonData)
                        "IMPRESION_COTIZACION" -> com.wanqara.posnative.printers.api.ServerPrintRequest(data = gsonData)
                        "IMPRESION_CIERRE_CAJA" -> com.wanqara.posnative.printers.api.ServerPrintRequest(data = gsonData)
                        "IMPRESION_COMANDA:COCINA" -> com.wanqara.posnative.printers.api.ServerPrintRequest(data = gsonData)
                        "IMPRESION_COMANDA:BARRA" -> com.wanqara.posnative.printers.api.ServerPrintRequest(data = gsonData)
                        "IMPRESION_COMANDA:OTROS" -> com.wanqara.posnative.printers.api.ServerPrintRequest(data = gsonData)
                        "GAVETA_DINERO" -> com.wanqara.posnative.printers.api.ServerPrintRequest(data = gsonData, openDrawer = true)
                        else -> null
                    }

                    if (request != null) {
                        val response = when (command) {
                            "IMPRESION_FACTURA_ELECTRONICA", "IMPRESION_RECIBO", "GAVETA_DINERO" -> serverService.printInvoiceTicket(request)
                            "IMPRESION_PRE_TICKET" -> serverService.printPreticket(request)
                            "IMPRESION_COTIZACION" -> serverService.printQuote(request)
                            "IMPRESION_CIERRE_CAJA" -> serverService.printCashRegister(request)
                            "IMPRESION_COMANDA:COCINA" -> serverService.printTicketA(request)
                            "IMPRESION_COMANDA:BARRA" -> serverService.printTicketB(request)
                            "IMPRESION_COMANDA:OTROS" -> serverService.printTicketC(request)
                            else -> null
                        }

                        if (response != null) {
                            val responseBody = response.string()
                            android.util.Log.d("Discrimination", "SERVER response received for $command. Body: $responseBody")
                            val phaseDur = System.currentTimeMillis() - phaseStart
                            PrintDiagnosticsBus.phaseListener?.invoke(PrintDiagnosticsBus.PhaseEvent(command, "server-print", phaseDur, true))
                            commandSuccess = true
                        } else {
                            commandErrorMsg = "El servidor de impresión ($address) no respondió — verifique que el servicio C# está ejecutándose"
                            errorCount++
                            errorCommand = errorCommand.plus(command)
                        }
                    } else {
                        commandErrorMsg = "Tipo de documento no reconocido para servidor: \"$command\""
                        android.util.Log.e("Discrimination", commandErrorMsg)
                        errorCount++
                        errorCommand = errorCommand.plus(command)
                    }
                } catch (e: Exception) {
                    commandErrorMsg = com.wanqara.posnative.printers.api.HttpErrorHandler.handle(e, "Servidor de impresión (${printer!!.address})")
                    android.util.Log.e("Discrimination", commandErrorMsg, e)
                    errorCount++
                    errorCommand = errorCommand.plus(command)
                }
            } else {
                commandErrorMsg = lastSetupError ?: "No se pudo inicializar la impresora para \"$command\""
                errorCount++
                if (!errorCommand.contains(command)) errorCommand = errorCommand.plus(command)
            }

            commandResults.add(CommandResult(command, transactionID, commandSuccess, commandErrorMsg))
            onCommandProgress?.invoke(index + 1, totalPairs, command, commandSuccess)
        }

        // Close connection only after all jobs
        printerBuilder?.closeAll()

        // Store failed commands for UI reference
        if (errorCommand.isNotEmpty()) {
            context.getSharedPreferences("print_errors", Context.MODE_PRIVATE).edit().putStringSet("Commands", setOf()).apply()
            context.getSharedPreferences("print_errors", Context.MODE_PRIVATE).edit().putStringSet("Commands", errorCommand.toSet()).apply()
        } else {
            context.getSharedPreferences("print_errors", Context.MODE_PRIVATE).edit().putStringSet("Commands", setOf()).apply()
        }

        PrintDiagnosticsBus.phaseListener?.invoke(
            PrintDiagnosticsBus.PhaseEvent(
                commandPairs.firstOrNull()?.command ?: "unknown",
                "overall", 0L, errorCount == 0,
                "errors=$errorCount"
            )
        )
        return errorCount == 0
    }

    /**
     * Returns a user-friendly summary of the first failure from the last invoke() call.
     * Useful for populating notification text.
     */
    fun firstErrorMessage(): String? {
        return commandResults.firstOrNull { !it.success }?.errorMessage
    }

    /**
     * Returns a summary of all failures from the last invoke() call.
     */
    fun errorSummary(): String {
        val failures = commandResults.filter { !it.success }
        if (failures.isEmpty()) return "Todos los trabajos completados"
        if (failures.size == 1) return failures.first().errorMessage ?: "Error desconocido"
        return "${failures.size} errores. Primero: ${failures.first().errorMessage ?: "Error desconocido"}"
    }
}
