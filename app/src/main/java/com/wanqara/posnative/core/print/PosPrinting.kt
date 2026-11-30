package com.wanqara.posnative.core.print

/**
 * Port of `wanqara-10-front/src/modules/pos/utils/printing.ts` and the schema
 * parts of `src/utils/printPlatform.ts`.
 *
 * The web opens `wanqaraprintermobile:///IMPRESION_RECIBO,<saleId>&openDrawer=false`
 * in the browser and Android hands it to the printers app
 * (Printers-Wanqara20-Android, BackgroundActivity). The native POS builds the
 * exact same URI and sends it with an explicit Intent, see [PrinterAppLauncher].
 */
object PosPrinting {
    /** Web: `MOBILE_PRINTER_SCHEMA`. */
    const val MOBILE_PRINTER_SCHEMA = "wanqaraprintermobile"

    /** Web: `ANDROID_PRINTER_PACKAGE` (Play Store release build). */
    const val ANDROID_PRINTER_PACKAGE = "com.printerswanqara.release"

    const val ELECTRONIC_INVOICE_DOCUMENT_TYPE = "01"
    const val RECEIPT_DOCUMENT_TYPE = "03"
    const val TABLE_ORDER_TYPE = "Pedido en mesa"

    private val COMANDA_STATIONS = mapOf("A" to "COCINA", "B" to "BARRA", "C" to "OTROS")

    /** Web: `buildOpenDrawerOption`. */
    fun openDrawerOption(openDrawer: Boolean?): String = "&openDrawer=${openDrawer ?: false}"

    /**
     * Web: `buildStandardAndroidPrintUrl`. Only electronic invoices (01) and
     * receipts (03) print; anything else returns null.
     */
    fun standardPrintUrl(documentType: String?, saleId: String, openDrawer: Boolean?): String? {
        val drawer = openDrawerOption(openDrawer)
        return when (documentType) {
            ELECTRONIC_INVOICE_DOCUMENT_TYPE -> "$MOBILE_PRINTER_SCHEMA:///IMPRESION_FACTURA_ELECTRONICA,$saleId$drawer"
            RECEIPT_DOCUMENT_TYPE -> "$MOBILE_PRINTER_SCHEMA:///IMPRESION_RECIBO,$saleId$drawer"
            else -> null
        }
    }

    /** Web: `collectPrinterCodes`. */
    fun collectPrinterCodes(printerCodesPerDetail: List<List<String>>): List<String> =
        printerCodesPerDetail.flatten().distinct()

    /** Web: `buildComandaCommands`. Table orders print their comandas when placed. */
    fun comandaCommands(printerCodes: List<String>, orderPrintId: String, orderType: String): List<String> {
        if (orderType == TABLE_ORDER_TYPE) return emptyList()
        return printerCodes.mapNotNull { code -> COMANDA_STATIONS[code]?.let { "IMPRESION_COMANDA:$it,$orderPrintId" } }
    }

    /** Web: `buildRestaurantAndroidPrintUrl` (restaurant sale: receipt plus the comandas unless KDS). */
    fun restaurantPrintUrl(
        documentType: String?,
        saleId: String,
        orderPrintId: String,
        printerCodes: List<String>,
        orderType: String,
        usesKds: Boolean,
        openDrawer: Boolean?,
    ): String {
        val commands = comandaCommands(printerCodes, orderPrintId, orderType)
        val cmd = if (usesKds || commands.isEmpty()) "" else "," + commands.joinToString(",")
        val action = if (documentType == ELECTRONIC_INVOICE_DOCUMENT_TYPE) "IMPRESION_FACTURA_ELECTRONICA" else "IMPRESION_RECIBO"
        return "$MOBILE_PRINTER_SCHEMA:///$action,$saleId$cmd${openDrawerOption(openDrawer)}"
    }

    /**
     * Web: "Reimprimir Última Venta" in a restaurant (saleOptionsSidebar.vue):
     * the receipt plus every comanda of the order print, no drawer option.
     */
    fun restaurantReprintUrl(documentType: String?, saleId: String, orderPrintId: String, printerCodes: List<String>, usesKds: Boolean): String {
        val commands = printerCodes.mapNotNull { code -> COMANDA_STATIONS[code]?.let { "IMPRESION_COMANDA:$it,$orderPrintId" } }
        val cmd = if (usesKds || commands.isEmpty()) "" else "," + commands.joinToString(",")
        val action = if (documentType == ELECTRONIC_INVOICE_DOCUMENT_TYPE) "IMPRESION_FACTURA_ELECTRONICA" else "IMPRESION_RECIBO"
        return "$MOBILE_PRINTER_SCHEMA:///$action,$saleId$cmd"
    }

    /**
     * Opening the drawer with no receipt. The web desktop flow posts
     * `{openDrawer: true}` to the local print service; on Android the printers
     * app has no drawer-only command yet, so this returns null and the UI says so.
     */
    fun openDrawerOnlyUrl(): String? = null
}
