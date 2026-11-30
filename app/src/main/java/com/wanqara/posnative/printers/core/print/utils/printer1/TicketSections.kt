package com.wanqara.posnative.printers.core.print.utils.printer1

import org.json.JSONArray
import org.json.JSONObject
import java.math.BigDecimal
import java.math.RoundingMode
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale

/**
 * Reusable ESC/POS ticket section builders.
 *
 * Each section was previously copy-pasted across 5-7 print methods in PrinterBuilder.
 * Now each method calls these shared functions, so a formatting change only needs
 * to happen in ONE place.
 */
object TicketSections {

    private val esLocale = Locale("es", "US")
    private val symbols = DecimalFormatSymbols(esLocale)
    val df = DecimalFormat("0.00", symbols)

    // ══════════════════════════════════════════════════════════════
    // CONFIG helpers
    // ══════════════════════════════════════════════════════════════

    /** Extract copies from a printer config JSONObject. */
    fun getCopies(printerConfig: JSONObject?): Int {
        return printerConfig?.let { cfg ->
            when (val v = cfg.opt("copies")) {
                is Number -> v.toInt()
                is String -> v.toIntOrNull() ?: 1
                else -> 1
            }
        } ?: 1
    }

    // ══════════════════════════════════════════════════════════════
    // INIT — font, spacing, logo
    // ══════════════════════════════════════════════════════════════

    /**
     * Initialize printer: line spacing, center align, logo, font.
     */
    suspend fun initPrinter(
        prn: PrinterHelpers,
        printerConfig: JSONObject?,
        js: JSONObject?,
        builder: PrinterBuilder
    ) {
        val lineSpacing = printerConfig?.optBoolean("line_spacing")
        val logo = printerConfig?.optBoolean("logo")
        val fontType = printerConfig?.optString("font") ?: "A"

        if (lineSpacing == true) prn.lineHeight2() else prn.lineHeight()
        prn.alineadoCentro()

        // Logo
        val subsidiary = js?.optJSONObject("subsidiary")
        val image = subsidiary?.optJSONObject("image")
        val url = image?.optString("full_path", "")
        if (!url.isNullOrEmpty() && logo == true) {
            prn.logo(url, builder, fontType)
        }

        // Font
        applyFont(prn, fontType)
    }

    fun applyFont(prn: PrinterHelpers, fontType: String) {
        when (fontType.uppercase()) {
            "A" -> prn.setFontA()
            "B" -> prn.setFontB()
            "AA" -> prn.setFontAA()
            "BB" -> prn.setFontBB()
        }
    }

    // ══════════════════════════════════════════════════════════════
    // COMPANY HEADER — business name, RUC, address, phone, email
    // ══════════════════════════════════════════════════════════════

    /**
     * Prints the company header block.
     * Used by: factura, recibo, cotización, preticket, abono.
     *
     * @param includePhoneAndEmail Sale receipts/invoices pass false so header phone/email stay off.
     */
    fun printCompanyHeader(
        prn: PrinterHelpers,
        js: JSONObject?,
        sj: JSONObject?,
        includePhoneAndEmail: Boolean = true
    ) {
        if (sj == null) return
        if (sj.optString("business_name") != "null") {
            prn.escribirTextoSinSalto(sj.optString("business_name"))
            prn.agregarSalto()
        }
        prn.escribirTextoSinSalto(
            js?.getJSONObject("subsidiary")?.optString("commercial_name") ?: ""
        )
        prn.agregarSalto()
        prn.escribirTextoSinSalto("RUC: " + sj.optString("ruc"))
        prn.agregarSalto()
        prn.escribirTextoSinSalto("Dirección: " + sj.optString("address"))
        prn.agregarSalto()
        prn.escribirTextoSinSalto(
            "Sucursal: " + (js?.getJSONObject("subsidiary")?.optString("address") ?: "")
        )
        prn.agregarSalto()
        // Header phone/email — commented out for sale receipts and invoices.
        // Restore by calling printCompanyHeader(..., includePhoneAndEmail = true).
        // if (sj.optString("phone") != "null") {
        //     prn.escribirTextoSinSalto("Teléfono: " + sj.optString("phone"))
        // }
        // prn.agregarSalto()
        // if (sj.optString("email") != "null") {
        //     prn.escribirTextoSinSalto("Correo: " + sj.optString("email"))
        // }
        if (includePhoneAndEmail) {
            if (sj.optString("phone") != "null") {
                prn.escribirTextoSinSalto("Teléfono: " + sj.optString("phone"))
            }
            prn.agregarSalto()
            if (sj.optString("email") != "null") {
                prn.escribirTextoSinSalto("Correo: " + sj.optString("email"))
            }
        }
    }

    // ══════════════════════════════════════════════════════════════
    // SALE ADDITIONAL INFORMATION — { name, value } at sale level
    // ══════════════════════════════════════════════════════════════

    /**
     * Builds printable "name: value" rows from a copied list of entries.
     * Does not mutate [entries]. Skips null entries and blank/null names or values.
     * [observation] is appended last as "Observación" when it is printable.
     */
    fun additionalInformationRows(
        entries: List<Pair<String?, String?>?>?,
        observation: String?
    ): List<Pair<String, String>> {
        val rows = ArrayList<Pair<String, String>>()
        if (entries != null) {
            for (entry in entries) {
                if (entry == null) continue
                val name = printableText(entry.first) ?: continue
                val value = printableText(entry.second) ?: continue
                rows.add(name to value)
            }
        }
        printableText(observation)?.let { rows.add("Observación" to it) }
        return rows
    }

    /**
     * Copies sale-level `additional_information` into a new list of (name, value) pairs.
     * Line-item additional information is ignored. The original JSON array is not modified.
     */
    fun copySaleAdditionalInformation(js: JSONObject?): List<Pair<String?, String?>?>? {
        if (js == null) return null
        val items = js.optJSONArray("additional_information") ?: return null
        val copy = ArrayList<Pair<String?, String?>?>(items.length())
        for (i in 0 until items.length()) {
            val item = items.optJSONObject(i)
            if (item == null) {
                copy.add(null)
                continue
            }
            copy.add(jsonToNullableString(item.opt("name")) to jsonToNullableString(item.opt("value")))
        }
        return copy
    }

    /**
     * Combines sale observation with the configured branch observation.
     * Branch text is included only when printerConfig.observation is true, matching printObservation.
     */
    fun combinedObservation(
        saleObservation: String?,
        includeBranchObservation: Boolean,
        branchObservation: String?
    ): String? {
        val parts = ArrayList<String>(2)
        printableText(saleObservation)?.let { parts.add(it) }
        if (includeBranchObservation) {
            printableText(branchObservation)?.let { parts.add(it) }
        }
        if (parts.isEmpty()) return null
        return parts.joinToString(" ")
    }

    fun combinedObservation(
        js: JSONObject?,
        printerConfig: JSONObject?,
        subsidiary: JSONObject?
    ): String? {
        if (js == null) return null
        return combinedObservation(
            saleObservation = jsonToNullableString(js.opt("observation")),
            includeBranchObservation = printerConfig?.optBoolean("observation", false) == true,
            branchObservation = jsonToNullableString(subsidiary?.opt("observation"))
        )
    }

    /**
     * Prints the "Información adicional" block:
     * === / title / --- / values / ---
     * Hidden when there are no valid rows. Uses ticket-width wrapping via alineadoIzquierdaForce.
     */
    fun printAdditionalInformation(
        prn: PrinterHelpers,
        js: JSONObject?,
        printerConfig: JSONObject?,
        subsidiary: JSONObject?
    ) {
        if (js == null) return
        val rows = additionalInformationRows(
            entries = copySaleAdditionalInformation(js),
            observation = combinedObservation(js, printerConfig, subsidiary)
        )
        printAdditionalInformationRows(prn, rows)
    }

    fun printAdditionalInformationRows(prn: PrinterHelpers, rows: List<Pair<String, String>>) {
        if (rows.isEmpty()) return
        printSectionStart(prn, "Información adicional")
        for ((name, value) in rows) {
            prn.alineadoIzquierdaForce("$name: $value")
        }
        prn.LineasGuion()
    }

    /**
     * Shared section open: ===, title, ---
     * Used by Formas de Pago and Información adicional so they stack as:
     * === title --- values === title --- values ---
     */
    private fun printSectionStart(prn: PrinterHelpers, title: String) {
        prn.LineasIgual()
        prn.alineadoIzquierda()
        prn.escribirTextoSinSalto(title)
        prn.agregarSalto()
        prn.LineasGuion()
    }

    /** Renders the additional-information section into a normalized ESC/POS buffer (no I/O). */
    fun bufferAdditionalInformation(
        js: JSONObject?,
        printerConfig: JSONObject?,
        subsidiary: JSONObject?,
        characters: Int
    ): String {
        val prn = PrinterHelpers(characters, 1)
        printAdditionalInformation(prn, js, printerConfig, subsidiary)
        return prn.getTrabajo()
    }

    fun bufferAdditionalInformationRows(rows: List<Pair<String, String>>, characters: Int): String {
        val prn = PrinterHelpers(characters, 1)
        printAdditionalInformationRows(prn, rows)
        return prn.getTrabajo()
    }

    internal fun printableText(raw: Any?): String? {
        if (raw == null || raw == JSONObject.NULL) return null
        val text = raw.toString().trim()
        if (text.isEmpty() || text.equals("null", ignoreCase = true)) return null
        return text
    }

    private fun jsonToNullableString(raw: Any?): String? {
        if (raw == null || raw == JSONObject.NULL) return null
        return raw.toString()
    }

    // ══════════════════════════════════════════════════════════════
    // CUSTOMER INFO — date, customer, identity, seller
    // ══════════════════════════════════════════════════════════════

    fun printCustomerInfo(
        prn: PrinterHelpers,
        js: JSONObject,
        printerConfig: JSONObject?,
        customerKey: String = "customer"
    ) {
        prn.alineadoIzquierda()
        prn.escribirTextoSinSalto("Fecha: ")
        prn.escribirTextoSinSalto(js.optString("date", "N/A"))
        prn.agregarSalto()

        val customer = js.optJSONObject(customerKey)
        if (customer != null) {
            prn.escribirTextoSinSalto("Cliente: ")
            prn.escribirTextoSinSalto(customer.optString("name", "N/A"))
            prn.agregarSalto()
            prn.escribirTextoSinSalto("Identificación: ")
            prn.escribirTextoSinSalto(customer.optString("identity", "N/A"))
        }

        if (printerConfig?.optBoolean("user") == true) {
            val userData = js.optJSONObject("user")
            if (userData != null) {
                prn.agregarSalto()
                prn.escribirTextoSinSalto("Vendedor: ")
                prn.escribirTextoSinSalto(userData.optString("name", "N/A"))
            }
        }
        prn.agregarSalto()
    }

    // ══════════════════════════════════════════════════════════════
    // ORDER INFO — sequential, turn
    // ══════════════════════════════════════════════════════════════

    fun printOrderInfo(prn: PrinterHelpers, js: JSONObject) {
        val order = js.optJSONObject("order") ?: return
        prn.escribirTextoSinSalto("Orden: ")
        prn.escribirTexto(order.optString("sequential", "N/A"))
        val turn = order.optString("turn", "")
        if (turn.isNotEmpty()) {
            prn.escribirTextoSinSalto("Turno: ")
            prn.escribirTexto(turn)
        }
        prn.agregarSalto()
    }

    // ══════════════════════════════════════════════════════════════
    // DETAILS TABLE — header + product lines with taxes
    // ══════════════════════════════════════════════════════════════

    /**
     * Prints the details table with all products.
     * @param filterPending If true, only prints items with pending_amount != 0 (preticket).
     */
    fun printDetailsTable(
        prn: PrinterHelpers,
        js: JSONObject,
        caracteres: Int,
        filterPending: Boolean = false
    ) {
        prn.LineasGuion()
        prn.escribirTextoSinSalto("Cant Descripción")
        prn.agregarCaracteres((caracteres - 26).coerceAtLeast(0), "")
        prn.escribirTextoSinSalto("P.U. Total")
        prn.agregarSalto()
        prn.LineasIgual()

        val detalles = js.getJSONArray("details")
        for (j in 0 until detalles.length()) {
            val jo = detalles.getJSONObject(j)

            if (filterPending && jo.optDouble("pending_amount", 0.0) == 0.0) continue

            val product = jo.getJSONObject("product")

            prn.agregarTexto(
                prn.lineaDetails(
                    jo.optString("amount"),
                    product.optString("name"),
                    detailUnitPrice(jo).toPlainString(),
                    jo.optString("total_amount"),
                    caracteres
                )
            )
        }
        prn.LineasIgual()
    }

    /**
     * P.U. of a detail line: what one unit cost, tax included and discount taken off
     * (`total_amount / amount`), so Cant × P.U. always matches the Total column.
     * The catalog `product.price` is not used: it misses the line's discount and its
     * price list (A/B/C or custom), and it moves when the catalog changes after the sale.
     * Zero when the line has no amount or no total, like the Windows printer service.
     */
    fun detailUnitPrice(detail: JSONObject): BigDecimal {
        val amount = decimalOrNull(detail.opt("amount")) ?: return BigDecimal.ZERO
        val total = decimalOrNull(detail.opt("total_amount")) ?: return BigDecimal.ZERO
        if (amount.signum() == 0) return BigDecimal.ZERO
        return total.divide(amount, 10, RoundingMode.HALF_UP)
    }

    private fun decimalOrNull(raw: Any?): BigDecimal? {
        if (raw == null || raw == JSONObject.NULL) return null
        return raw.toString().trim().toBigDecimalOrNull()
    }

    // ══════════════════════════════════════════════════════════════
    // TOTALS — discount, subtotal, tax rates, tip, total, change
    // ══════════════════════════════════════════════════════════════

    /**
     * Prints the totals summary block.
     * @param showTaxBreakdown Whether to show subtotal/IVA per rate (configurable per doc type).
     */
    fun printTotals(
        prn: PrinterHelpers,
        js: JSONObject,
        showTaxBreakdown: Boolean = true
    ) {
        prn.alineadoDerecha()

        if (js.has("discount")) {
            prn.escribirTextoSinSalto("Descuentos:")
            prn.agregarCaracteresDerecha(10, df.format(js.getDouble("discount")))
            prn.agregarSalto()
        }
        prn.escribirTextoSinSalto("Subtotal:")
        prn.agregarCaracteresDerecha(10, df.format(js.getDouble("subtotal")))
        prn.agregarSalto()

        if (showTaxBreakdown) {
            val taxesArray = js.optJSONArray("taxes")
            if (taxesArray != null) {
                val taxList = mutableListOf<JSONObject>()
                for (j in 0 until taxesArray.length()) {
                    taxList.add(taxesArray.getJSONObject(j))
                }
                taxList.sortBy { it.optDouble("rate", 0.0) }

                for (dl in taxList) {
                    val rate = dl.optString("rate").toDoubleOrNull()?.toInt()
                    prn.escribirTextoSinSalto("Subtotal $rate%:")
                    prn.agregarCaracteresDerecha(10, df.format(dl.getDouble("base")))
                    prn.agregarSalto()
                }
                for (dl in taxList) {
                    val rate = dl.optString("rate").toDoubleOrNull()?.toInt()
                    prn.escribirTextoSinSalto("IVA $rate%:")
                    prn.agregarCaracteresDerecha(10, df.format(dl.getDouble("amount")))
                    prn.agregarSalto()
                }
            }
        }

        // Tip
        val tip = js.optString("additional_tip", "")
        if (!tip.isNullOrEmpty()) {
            prn.escribirTextoSinSalto("Propina:")
            prn.agregarCaracteresDerecha(10, df.format(js.getDouble("additional_tip")))
            prn.agregarSalto()
        }

        // Total + Entrega + Cambio
        val total = js.getDouble("total") + js.optDouble("additional_tip", 0.0)
        val received = js.optDouble("received_payment", 0.0)
        prn.escribirTextoSinSalto("Total:")
        prn.agregarCaracteresDerecha(10, df.format(total))
        prn.agregarSalto()
        prn.escribirTextoSinSalto("Entrega:")
        prn.agregarCaracteresDerecha(10, df.format(received))
        prn.agregarSalto()
        prn.escribirTextoSinSalto("Cambio:")
        prn.agregarCaracteresDerecha(10, df.format(js.optDouble("change_amount", 0.0)).replace("-", ""))
        prn.agregarSalto()
    }

    // ══════════════════════════════════════════════════════════════
    // PAYMENT METHODS table
    // ══════════════════════════════════════════════════════════════

    fun printPaymentMethods(prn: PrinterHelpers, js: JSONObject, caracteres: Int) {
        val paymentMethods = js.optJSONArray("payment_methods") ?: return
        printSectionStart(prn, "Formas de Pago")

        for (j in 0 until paymentMethods.length()) {
            val jo = paymentMethods.getJSONObject(j)
            val name = jo.optString("name")
            val amount = df.format(jo.optDouble("amount", 0.0))

            prn.escribirTextoSinSalto(name)
            prn.agregarCaracteres((caracteres - name.length - amount.length).coerceAtLeast(0), "")
            prn.escribirTextoSinSalto(amount)
            prn.agregarSalto()
        }
    }

    // ══════════════════════════════════════════════════════════════
    // OBSERVATION + SUBSIDIARY OBSERVATION
    // ══════════════════════════════════════════════════════════════

    fun printObservation(
        prn: PrinterHelpers,
        js: JSONObject,
        printerConfig: JSONObject?,
        subsidiary: JSONObject?
    ) {
        val observation = js.optString("observation", "")
        if (!observation.isNullOrEmpty()) {
            prn.alineadoIzquierdaForce(observation)
        }
        if (printerConfig?.optBoolean("observation", false) == true && subsidiary != null) {
            val subObs = subsidiary.optString("observation", "")
            if (!subObs.isNullOrEmpty()) {
                prn.alineadoIzquierdaForce(subObs)
            }
        }
    }

    // ══════════════════════════════════════════════════════════════
    // DELIVERY RECORD
    // ══════════════════════════════════════════════════════════════

    fun printDeliveryRecord(prn: PrinterHelpers, js: JSONObject) {
        val orderData = js.optJSONObject("order") ?: JSONObject()
        val deliveryRecord = orderData.optJSONObject("delivery_record")

        if (deliveryRecord != null) {
            prn.LineasIgual()
            val delivery = deliveryRecord.optJSONObject("delivery")
            val address = deliveryRecord.optJSONObject("address")
            prn.alineadoIzquierda()
            prn.agregarTexto("Dirección: ")
            if (address != null) {
                prn.agregarTexto(
                    deliveryRecord.optString("address_string", "N/A") + "/" +
                    address.optString("observation", "N/A")
                )
            }
            if (delivery != null) {
                prn.agregarTexto("Nombre: " + delivery.optString("name", "N/A"))
                prn.agregarTexto("Teléfono: " + delivery.optString("phone", "N/A"))
            } else {
                prn.agregarTexto("N/A")
            }
        }

        if (orderData.optString("type") == "Retiro") {
            prn.LineasIgual()
            prn.alineadoIzquierda()
            prn.agregarTexto("Retiro en local")
        }
    }

    // ══════════════════════════════════════════════════════════════
    // FOOTER — line breaks, feed, cut
    // ══════════════════════════════════════════════════════════════

    fun printFooter(
        prn: PrinterHelpers,
        printerConfig: JSONObject?,
        tipo: String?,
        lineSpacing: Boolean?
    ) {
        val lineBreaks = printerConfig?.optInt("line_breaks") ?: 0
        for (j in 0 until lineBreaks) {
            prn.agregarSalto()
        }
        if (tipo == com.wanqara.posnative.printers.core.printType.PrinterType.BLUETOOTH.type) {
            prn.feed(6)
        } else {
            prn.feed(if (lineSpacing == true) 7 else 14)
        }
        prn.cortar()
    }
}
