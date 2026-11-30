package com.wanqara.posnative.printers.core.print.queue

/**
 * Categorized print errors for clear, actionable notification messages.
 *
 * Every error carries:
 *  - A user-facing [displayMessage] (shown in the notification body)
 *  - A technical [logMessage]      (written to diagnostics log)
 *  - An [errorCategory]            (used for notification grouping/icons)
 */
sealed class PrintError(
    val displayMessage: String,
    val logMessage: String,
    val errorCategory: ErrorCategory
) {
    enum class ErrorCategory { CONNECTION, DATA, FORMAT, TRANSPORT, PRINTER_CONFIG, UNKNOWN }

    // ── Connection errors ───────────────────────────────────
    class BluetoothNotEnabled :
        PrintError("Bluetooth no está activado en el dispositivo", "BT adapter null or disabled", ErrorCategory.CONNECTION)

    class BluetoothConnectionFailed(address: String, cause: String) :
        PrintError("No se pudo conectar a la impresora Bluetooth ($address): $cause", "BT connect failed addr=$address cause=$cause", ErrorCategory.CONNECTION)

    class WifiConnectionFailed(address: String, port: Int, cause: String) :
        PrintError("No se pudo conectar a la impresora WiFi ($address:$port): $cause", "TCP connect failed addr=$address:$port cause=$cause", ErrorCategory.CONNECTION)

    class UsbNotFound :
        PrintError("No se detectó impresora USB conectada", "USB printer not found", ErrorCategory.CONNECTION)

    class UsbPermissionDenied :
        PrintError("Permiso USB denegado — reconecte la impresora y acepte el permiso", "USB permission denied", ErrorCategory.CONNECTION)

    // ── Printer config errors ───────────────────────────────
    class PrinterNotConfigured(documentType: String) :
        PrintError("No hay impresora configurada para \"$documentType\"", "no printer for docType=$documentType", ErrorCategory.PRINTER_CONFIG)

    class PrinterSetupFailed(documentType: String, printerType: String, cause: String) :
        PrintError("Error inicializando impresora $printerType para \"$documentType\": $cause", "setup failed docType=$documentType type=$printerType cause=$cause", ErrorCategory.PRINTER_CONFIG)

    // ── Data fetch errors ───────────────────────────────────
    class DataFetchFailed(documentType: String, id: String, cause: String) :
        PrintError("No se pudieron obtener los datos de \"$documentType\" (ID: ${id.take(8)}…): $cause", "fetch failed docType=$documentType id=$id cause=$cause", ErrorCategory.DATA)

    class DataEmpty(documentType: String, id: String) :
        PrintError("Los datos de \"$documentType\" (ID: ${id.take(8)}…) están vacíos", "empty data docType=$documentType id=$id", ErrorCategory.DATA)

    // ── Format / rendering errors ───────────────────────────
    class JsonParseError(documentType: String, field: String, cause: String) :
        PrintError("Error procesando datos de \"$documentType\" — campo: $field ($cause)", "JSON error docType=$documentType field=$field cause=$cause", ErrorCategory.FORMAT)

    class RenderError(documentType: String, cause: String) :
        PrintError("Error generando ticket para \"$documentType\": $cause", "render error docType=$documentType cause=$cause", ErrorCategory.FORMAT)

    // ── Transport / send errors ─────────────────────────────
    class TransportFailed(printerType: String, cause: String) :
        PrintError("Error enviando datos a impresora $printerType: $cause", "transport failed type=$printerType cause=$cause", ErrorCategory.TRANSPORT)

    class StreamNull(printerType: String) :
        PrintError("Canal de comunicación cerrado ($printerType) — verifique que la impresora está encendida y conectada", "output stream null type=$printerType", ErrorCategory.TRANSPORT)

    // ── Server printer errors ───────────────────────────────
    class ServerPrintFailed(address: String, endpoint: String, cause: String) :
        PrintError("Error enviando a servidor de impresión ($address): $cause", "server print failed addr=$address endpoint=$endpoint cause=$cause", ErrorCategory.TRANSPORT)

    class ServerNoResponse(address: String) :
        PrintError("El servidor de impresión ($address) no respondió — verifique que el servicio está ejecutándose", "server null response addr=$address", ErrorCategory.TRANSPORT)

    // ── Schema/batch errors ─────────────────────────────────
    class SchemaConfigEmpty :
        PrintError("El esquema de impresión no contiene configuraciones válidas", "schema configs empty", ErrorCategory.FORMAT)

    class SchemaPartialFailure(succeeded: Int, failed: Int, total: Int) :
        PrintError("Impresión parcial: $succeeded/$total completadas, $failed fallaron", "schema partial succeeded=$succeeded failed=$failed total=$total", ErrorCategory.TRANSPORT)

    // ── Unknown / catch-all ─────────────────────────────────
    class Unknown(cause: String) :
        PrintError("Error inesperado: $cause", "unknown error cause=$cause", ErrorCategory.UNKNOWN)

    class UnknownDocumentType(documentType: String) :
        PrintError("Tipo de documento no reconocido: \"$documentType\"", "unknown docType=$documentType", ErrorCategory.FORMAT)
}

/**
 * Exception wrapper so PrintError can be thrown through the call stack.
 */
class PrintException(val printError: PrintError) : Exception(printError.displayMessage)
