package com.wanqara.posnative.printers.core.print.utils.printer1

import android.util.Log
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.io.IOException
import java.math.BigDecimal
import java.math.RoundingMode


class PrinterHelpers(var impresoraCaracteres: Int, var impresoraCopias: Int) {

    private var trabajo:String = ""
    private val det: JSONObject? = null

    /**
     * Appends raw ESC/POS bytes (from image/QR encoding) directly into the trabajo buffer.
     * This allows media content to be included in the same write as text content,
     * which is critical for BT printers that interpret pauses as end-of-job.
     */
    fun appendRawBytes(bytes: ByteArray) {
        trabajo += String(bytes, Charsets.ISO_8859_1)
    }

    // CONSTRUCTOR
    fun Helper(impresoraCaracteres: Int, impresoraCopias: Int) {
        this.impresoraCaracteres = impresoraCaracteres
        this.impresoraCopias = impresoraCopias
    }

    fun getTrabajo(): String {
        return narmalizarString(trabajo)
    }


    // METODOS
    private fun narmalizarString(szString: String): String {
        var szString = szString
        szString = szString.replace("Á", "A")
        szString = szString.replace("É", "E")
        szString = szString.replace("Í", "I")
        szString = szString.replace("Ó", "O")
        szString = szString.replace("Ú", "U")
        szString = szString.replace("á", "a")
        szString = szString.replace("é", "e")
        szString = szString.replace("í", "i")
        szString = szString.replace("ó", "o")
        szString = szString.replace("ú", "u")
        szString = szString.replace("ñ", "n")
        szString = szString.replace("Ñ", "N")
        szString = szString.replace("º", "o")
        szString = szString.replace("ª", "o")
        return szString
    }

    fun beep1() {
        escribirTextoSinSalto("\u001B" + "\u0042" + "\u0005" + "\u0002")
    }

    fun beep2() {
        escribirTextoSinSalto("\u001B" + "\u0042" + "\u0004" + "\u0003")
    }

    fun iniciar() {
        escribirTextoSinSalto("\u001B" + "\u0040")
        escribirTextoSinSalto("\u001B" + "\u0074" + "\u0002")
    }

    //ESC 3 19 (Set to 19 dots)
    fun lineHeight() {
        escribirTextoSinSalto("\u001B" + "\u0033" + "\u0013")
    }
    //ESC 2 (Reset to default ~30 dots)
    fun lineHeight2() {
        escribirTextoSinSalto("\u001B" + "\u0032")
    }

    fun feedFinal() {
        val desplazamientoFinal = "\n\n\n\n\n\n\n"
        trabajo += desplazamientoFinal
        trabajo = trabajo + "\u001B" + "\u0033" + "\u0013"
    }
    fun feed(n: Int) {
        // n must be between 0 and 255
        val feedCommand = "\u001B\u0064" + n.toChar()
        escribirTextoSinSalto(feedCommand)
    }
    fun negritaOff() {
        escribirTextoSinSalto("\u001B" + "\u0045" + "\u0000")
    }

    fun negritaOn() {
        escribirTextoSinSalto("\u001B" + "\u0045" + "\u0001")
    }

    fun cortar() {
        escribirTextoSinSalto("\u001B" + "\u0069")
    }

    fun setFontA() {
        dobleAnchoOff()
        escribirTextoSinSalto("\u001B" + "\u004D" + "\u0000")
    }

    fun setFontB() {
        dobleAnchoOff()
        escribirTextoSinSalto("\u001B" + "\u004D" + "\u0001")
    }
    fun setFontAA(){
        dobleAnchoOn()
        escribirTextoSinSalto("\u001B" + "\u004D" + "\u0000")
    }

    fun setFontBB() {
        dobleAnchoOn()
        escribirTextoSinSalto("\u001B" + "\u004D" + "\u0001")
    }

    fun setFontC() {
        escribirTextoSinSalto("\u001B" + "\u004D" + "\u0002")
    }

    fun setFontD() {
        escribirTextoSinSalto("\u001B" + "\u004D" + "\u0003")
    }

    fun setFontE() {
        escribirTextoSinSalto("\u001B" + "\u004D" + "\u0004")
    }

    fun dobleAnchoOn() {
        escribirTextoSinSalto("\u001B" + "\u0021" + "\u0020")
    }

    fun dobleAnchoOff() {
        escribirTextoSinSalto("\u001B" + "\u0021" + "\u0000")
    }

    fun dobleAltoOn() {
        escribirTextoSinSalto("\u001B" + "\u0021" + "\u0010")
    }

    fun dobleAltoOff() {
        escribirTextoSinSalto("\u001B" + "\u0021" + "\u0000")
    }

    fun abrirGaveta1() {
        escribirTextoSinSalto("\u001B" + "p" + "\u0000" + "\u000F" + "\u0096")
    }

    fun abrirGaveta2() {
        escribirTextoSinSalto("\u001B" + "p" + "\u0001" + "\u000F" + "\u0096")
    }

    fun alineadoDerechaForce(texto: String) {
        var i = 0
        while (i < texto.length) {
            var text = texto.substring(i, minOf(i + impresoraCaracteres, texto.length))
            if (text.length < impresoraCaracteres) {
                var aux = ""
                for (j in 0 until impresoraCaracteres - text.length) {
                    aux = "$aux "
                }
                text = aux + text
            }
            escribirTexto(text)
            i += impresoraCaracteres
        }
    }

    fun alineadoIzquierdaForce(texto: String) {
        wrapText(texto).forEach { escribirTexto(it) }
    }

    private fun wrapText(texto: String): List<String> {
        if (impresoraCaracteres <= 0) return listOf(texto)

        val lines = mutableListOf<String>()
        texto.replace("\r\n", "\n")
            .replace('\r', '\n')
            .split('\n')
            .forEach { paragraph ->
                if (paragraph.isBlank()) {
                    lines.add("")
                    return@forEach
                }

                var currentLine = ""
                paragraph.trim().split(Regex("\\s+")).forEach { word ->
                    if (currentLine.isEmpty()) {
                        if (word.length <= impresoraCaracteres) {
                            currentLine = word
                        } else {
                            val chunks = word.chunked(impresoraCaracteres)
                            lines.addAll(chunks.dropLast(1))
                            currentLine = chunks.last()
                        }
                    } else if (currentLine.length + 1 + word.length <= impresoraCaracteres) {
                        currentLine += " $word"
                    } else {
                        lines.add(currentLine)
                        if (word.length <= impresoraCaracteres) {
                            currentLine = word
                        } else {
                            val chunks = word.chunked(impresoraCaracteres)
                            lines.addAll(chunks.dropLast(1))
                            currentLine = chunks.last()
                        }
                    }
                }

                if (currentLine.isNotEmpty()) {
                    lines.add(currentLine)
                }
            }

        return lines
    }

    fun alineadoCentroForce(texto: String) {
        var i = 0
        while (i < texto.length) {
            var text = texto.substring(i, minOf(i + impresoraCaracteres, texto.length))
            if (text.length < impresoraCaracteres) {
                var aux = ""
                var aux1 = ""
                var `val` = 1
                for (j in 0 until impresoraCaracteres - text.length) {
                    if (`val` == 1) {
                        aux = "$aux "
                        `val` = 0
                    } else {
                        aux1 = "$aux1 "
                        `val` = 1
                    }
                }
                text = aux + text + aux1
            }
            escribirTexto(text)
            i += impresoraCaracteres
        }
    }

    fun LineasGuion() {
        val maxChars = 64
        val count = if (impresoraCaracteres > maxChars) maxChars else impresoraCaracteres
        var lineasGuion = ""
        for (i in 0 until count) {
            lineasGuion += "-"
        }
        agregarTexto(lineasGuion)
    }

    fun LineasAsterisco() {
        var lineasAsterisco = ""
        for (i in 0 until impresoraCaracteres) {
            lineasAsterisco = "$lineasAsterisco*"
        }
        agregarTexto(lineasAsterisco)
    }

    fun LineasIgual() {
        val maxChars = 64
        val count = if (impresoraCaracteres > maxChars) maxChars else impresoraCaracteres

        var lineasAsterisco = ""
        for (i in 0 until count) {
            lineasAsterisco = "$lineasAsterisco="
        }
        agregarTexto(lineasAsterisco)
    }

    fun LineasIgualTexto(texto: String) {
        var i = 0
        while (i < texto.length) {
            var text = texto.substring(i, minOf(i + impresoraCaracteres, texto.length))
            if (text.length < impresoraCaracteres) {
                var aux = ""
                var aux1 = ""
                var `val` = 1
                for (j in 0 until impresoraCaracteres - text.length) {
                    if (`val` == 1) {
                        aux = "$aux="
                        `val` = 0
                    } else {
                        aux1 = "$aux1="
                        `val` = 1
                    }
                }
                text = aux + text + aux1
            }
            escribirTexto(text)
            i += impresoraCaracteres
        }
    }

    fun LineaGuionTexto(texto: String) {
        var i = 0
        while (i < texto.length) {
            var text = texto.substring(i, minOf(i + impresoraCaracteres, texto.length))
            if (text.length < impresoraCaracteres) {
                var aux = ""
                for (j in 0 until impresoraCaracteres - text.length) {
                    aux = aux + "_"
                }
                text = text + aux
            }
            escribirTexto(text)
            i += impresoraCaracteres
        }
    }

    fun LineasGuionSinTexto() {
        val guionLine = "_"
        for (i in 0 until impresoraCaracteres) {
            escribirTextoSinSalto(guionLine)
        }
        agregarSalto()
    }

    fun agregarTexto(texto: String?) {
        var textoProcesado = ""
        var cont = 1
        if (texto != null) {
            for (i in 0 until texto.length) {
                textoProcesado += texto[i]
                if (cont >= impresoraCaracteres) {
                    escribirTexto(textoProcesado)
                    textoProcesado = ""
                    cont = 0
                }
                cont++
            }
        }
        if (textoProcesado != "") {
            escribirTexto(textoProcesado)
        }
    }


    fun agregarCaracteres(NumeroCaracteres: Int, text: String) {
        var text = text
        var caracteresfaltantes = 0
        if (text.length < NumeroCaracteres) {
            caracteresfaltantes = NumeroCaracteres - text.length
            for (i in 0 until caracteresfaltantes) {
                text = "$text "
            }
            escribirTextoSinSalto(text.substring(0, NumeroCaracteres))
        } else {
            escribirTextoSinSalto(text.substring(0, NumeroCaracteres))
        }
    }

    fun agregarCaracteresDerecha(NumeroCaracteres: Int, text: String) {
        var text = text
        var caracteresfaltantes = 0
        var t = ""
        if (text.length < NumeroCaracteres) {
            caracteresfaltantes = NumeroCaracteres - text.length
            for (i in 0 until caracteresfaltantes) {
                t = "$t "
            }
            text = t + text
            escribirTextoSinSalto(text.substring(0, NumeroCaracteres))
        } else {
            escribirTextoSinSalto(text.substring(0, NumeroCaracteres))
        }
    }

    fun retornarCaracteresDerecha(NumeroCaracteres: Int, text: String): String {
        var text = text
        var caracteresfaltantes = 0
        var t = ""
        return if (text.length < NumeroCaracteres) {
            caracteresfaltantes = NumeroCaracteres - text.length
            for (i in 0 until caracteresfaltantes) {
                t = "$t "
            }
            text = t + text
            text.substring(0, NumeroCaracteres)
        } else {
            text.substring(0, NumeroCaracteres)
        }
    }

    fun agregarTextoUnaLinea(texto: String) {
        var i = 0
        while (i < texto.length) {
            val text = texto.substring(i, minOf(i + impresoraCaracteres, texto.length))
            escribirTexto(text)
            return
            i += impresoraCaracteres
        }
    }

    fun agregarTextoDosLineas(texto: String) {
        var j = 0
        var i = 0
        while (i < texto.length) {
            val text = texto.substring(i, minOf(i + impresoraCaracteres, texto.length))
            escribirTexto(text)
            j++
            if (j == 2) {
                return
            }
            i += impresoraCaracteres
        }
    }

    fun alineadoIzquierda() {
        escribirTextoSinSalto("\u001B" + "\u0061" + "\u0000")
    }

    fun alineadoDerecha() {
        escribirTextoSinSalto("\u001B" + "\u0061" + "\u0002")
    }

    fun alineadoCentro() {
        escribirTextoSinSalto("\u001B" + "\u0061" + "\u0001")
    }

    fun escribirTexto(texto: String) {
        trabajo += """
             $texto
             
             """.trimIndent()
    }

    fun escribirTextoSinSalto(texto: String) {
        trabajo += texto
    }

    fun agregarSalto() {
        trabajo += "\n"
    }

    fun formatoText(texto: String): String {
        var msg = texto
        msg = msg.replace("Á", "A")
        msg = msg.replace("É", "E")
        msg = msg.replace("Í", "I")
        msg = msg.replace("Ó", "O")
        msg = msg.replace("Ú", "U")
        return msg
    }

    fun lineaCierre(
        cantidad: String?,
        fPago: String,
        Total: String,
        caracteresDisponibles: Int
    ): String {
        //Cantidad
        var fPago = fPago
        var Total = Total
        var _cantidad = BigDecimal(cantidad).setScale(2, RoundingMode.HALF_UP).toString()
        _cantidad = "$_cantidad "
        //Precio Unitario
        var _Total = ""
        Total = BigDecimal(Total).setScale(2, RoundingMode.HALF_UP).toString()
        if (Total.length < 5) {
            val faltante = 5 - Total.length
            for (i in 0 until faltante) {
                _Total = "$_Total "
            }
            _Total = "$_Total$Total "
        } else {
            _Total = "$Total "
        }
        val caracteresDiponibles = caracteresDisponibles - (_cantidad.length + _Total.length) - 1
        //Descripcion
        var _detalle = ""
        if (fPago.length <= caracteresDiponibles) {
            val caracteresFaltantes = caracteresDiponibles - fPago.length
            for (i in 0 until caracteresFaltantes) {
                fPago = "$fPago "
            }
            _detalle = "$fPago "
        } else {
            _detalle = fPago.substring(0, caracteresDiponibles)
            _detalle = "$_detalle "
        }
        return _cantidad + _detalle + _Total
    }

    @Throws(JSONException::class)
    fun lineaVenta(
        cantidad: String?,
        detalle: String,
        precioU: String,
        Total: String,
        impuesto: JSONArray,
        caracteresDisponibles: Int
    ): String {
        //Cantidad
        var detalle = detalle
        var precioU = precioU
        var Total = Total
        var _cantidad = BigDecimal(cantidad).setScale(2, RoundingMode.HALF_UP).toString()
        _cantidad = "$_cantidad "
        //Precio Unitario
        var _precioU = ""
        precioU = BigDecimal(precioU).setScale(2, RoundingMode.HALF_UP).toString()
        if (precioU.length < 5) {
            val faltante = 5 - precioU.length
            for (i in 0 until faltante) {
                _precioU = "$_precioU "
            }
            _precioU = "$_precioU$precioU "
        } else {
            _precioU = "$precioU "
        }
        //Precio Total
        var _total = ""
        Total = BigDecimal(Total).setScale(2, RoundingMode.HALF_UP).toString()
        if (Total.length < 5) {
            val faltante = 5 - Total.length
            for (i in 0 until faltante) {
                _total = "$_total "
            }
            _total = _total + Total
        } else {
            _total = Total
        }
        //Impuesto
        var _impuesto = " "
        var jsonObject: JSONObject
        val items = impuesto.length()
        for (j in 0 until items) {
            jsonObject = impuesto.getJSONObject(j)
            val aux = BigDecimal(jsonObject.getString("porcenjeDim"))
            if (aux.compareTo(BigDecimal.ZERO) == 1) {
                _impuesto = "\u00DC"
            }
        }
        val caracteresDiponibles =
            caracteresDisponibles - (_cantidad.length + _precioU.length + _total.length + _impuesto.length) - 1
        //Descripcion
        var _detalle = ""
        if (detalle.length <= caracteresDiponibles) {
            val caracteresFaltantes = caracteresDiponibles - detalle.length
            for (i in 0 until caracteresFaltantes) {
                detalle = "$detalle "
            }
            _detalle = "$detalle "
        } else {
            _detalle = detalle.substring(0, caracteresDiponibles)
            _detalle = "$_detalle "
        }
        return _cantidad + _detalle + _precioU + _total + _impuesto
    }



    @Throws(JSONException::class)
    fun lineaDetails(
        cantidad: String?,
        detalle: String?,
        precioU: String?,
        Total: String?,
        caracteresDisponibles: Int? = 0
    ): String {
        val tag = "PrinterHelpers"

        // Validate and log nulls
        if (cantidad.isNullOrBlank()) Log.e(tag, "cantidad is null or blank")
        if (detalle.isNullOrBlank()) Log.e(tag, "detalle is null or blank")
        if (precioU.isNullOrBlank()) Log.e(tag, "precioU is null or blank")
        if (Total.isNullOrBlank()) Log.e(tag, "Total is null or blank")
        if (caracteresDisponibles == null) Log.e(tag, "caracteresDisponibles is null")

        // Safe values
        val safeCantidad = cantidad?.takeIf { it.isNotBlank() } ?: "0"
        val safeDetalle = detalle ?: ""
        val safePrecioU = precioU?.takeIf { it.isNotBlank() } ?: "0"
        val safeTotal = Total?.takeIf { it.isNotBlank() } ?: "0"
        val safeCaracteres = caracteresDisponibles ?: 0

        //Cantidad
        val _cantidad = "${BigDecimal(safeCantidad).setScale(2, RoundingMode.HALF_UP)} "

        //Precio Unitario
        val precioUFormatted = BigDecimal(safePrecioU).setScale(2, RoundingMode.HALF_UP).toString()
        val _precioU = " ".repeat((5 - precioUFormatted.length).coerceAtLeast(0)) + precioUFormatted + " "

        //Precio Total
        val totalFormatted = BigDecimal(safeTotal).setScale(2, RoundingMode.HALF_UP).toString()
        val _total = " ".repeat((5 - totalFormatted.length).coerceAtLeast(0)) + totalFormatted

        //Caracteres disponibles para detalle
        val caracteresDiponibles = (safeCaracteres - (_cantidad.length + _precioU.length + _total.length) - 1).coerceAtLeast(0)

        //Descripcion
        val _detalle = if (safeDetalle.length <= caracteresDiponibles) {
            safeDetalle.padEnd(caracteresDiponibles, ' ') + " "
        } else {
            safeDetalle.take(caracteresDiponibles) + " "
        }

        return _cantidad + _detalle + _precioU + _total
    }

    @Throws(IOException::class, JSONException::class, InterruptedException::class)
    fun lineaVentaDobleR(
        cantidad: String?,
        detalle: String,
        precioU: String,
        Total: String,
        impuesto: JSONObject?,
        caracteresDisponibles: Int
    ): String {
        //Cantidad
        var detalle = detalle
        var precioU = precioU
        var Total = Total
        var _cantidad = BigDecimal(cantidad).setScale(2, RoundingMode.HALF_UP).toString()
        _cantidad = "$_cantidad "
        //Precio Unitario
        var _precioU = ""
        precioU = BigDecimal(precioU).setScale(2, RoundingMode.HALF_UP).toString()
        if (precioU.length < 6) {
            val faltante = 6 - precioU.length
            for (i in 0 until faltante) {
                _precioU = "$_precioU "
            }
            _precioU = "$_precioU$precioU "
        } else {
            _precioU = "$precioU "
        }
        //Precio Total
        var _total = ""
        Total = BigDecimal(Total).setScale(2, RoundingMode.HALF_UP).toString()
        if (Total.length < 6) {
            val faltante = 6 - Total.length
            for (i in 0 until faltante) {
                _total = "$_total "
            }
            _total = _total + Total
        } else {
            _total = Total
        }
        //Impuesto
        val _impuesto = ""
        val caracteresDiponibles =
            caracteresDisponibles * 2 - (_cantidad.length + _precioU.length + _total.length + _impuesto.length) - 1
        val caracteresDis =
            caracteresDisponibles - (_cantidad.length + _precioU.length + _total.length + _impuesto.length) - 1
        //Descripcion
        var _detalle = ""
        if (detalle.length <= caracteresDis) {
            val caracteresFaltantes = caracteresDis - detalle.length
            for (i in 0 until caracteresFaltantes) {
                detalle = "$detalle "
            }
            _detalle = "$detalle "
        } else if (detalle.length <= caracteresDiponibles) {
            val caracteresFaltantes = caracteresDiponibles - detalle.length
            for (i in 0 until caracteresFaltantes) {
                detalle = "$detalle "
            }
            _detalle = "$detalle "
        } else {
            _detalle = detalle.substring(0, caracteresDiponibles)
            _detalle = "$_detalle "
        }
        return _cantidad + _detalle + _precioU + _total + _impuesto
    }

    @Throws(JSONException::class)
    fun lineaVentaDoble(
        cantidad: String,
        detalle: String,
        precioU: String,
        Total: String,
        impuesto: JSONArray,
        caracteresDisponibles: Int
    ): String {
        //Cantidad
        var detalle = detalle
        var precioU = precioU
        var Total = Total
        var _cantidad = BigDecimal(cantidad).setScale(2, RoundingMode.HALF_UP).toString()
        _cantidad = "$_cantidad "
        //Precio Unitario
        var _precioU = ""
        precioU = BigDecimal(precioU).setScale(2, RoundingMode.HALF_UP).toString()
        if (precioU.length < 5) {
            val faltante = 5 - precioU.length
            for (i in 0 until faltante) {
                _precioU = "$_precioU "
            }
            _precioU = "$_precioU$precioU "
        } else {
            _precioU = "$precioU "
        }
        //Precio Total
        var _total = ""
        Total = BigDecimal(Total).setScale(2, RoundingMode.HALF_UP).toString()
        if (Total.length < 6) {
            val faltante = 6 - Total.length
            for (i in 0 until faltante) {
                _total = "$_total "
            }
            _total = _total + Total
        } else {
            _total = Total
        }
        //Impuesto
        var _impuesto = " "
        var jsonObject: JSONObject
        val items = impuesto.length()
        for (j in 0 until items) {
            jsonObject = impuesto.getJSONObject(j)
            var rev = false
            if (jsonObject.has("porcenjeDim")) {
                if (jsonObject["porcenjeDim"] != null) {
                    rev = true
                }
            }
            if (rev) {
                val aux = BigDecimal(jsonObject.getString("porcenjeDim"))
                if (aux.compareTo(BigDecimal.ZERO) == 1) {
                    _impuesto = "\u00DC"
                }
            }
        }
        val caracteresDiponibles =
            caracteresDisponibles * 2 - (_cantidad.length + _precioU.length + _total.length + _impuesto.length) - 1
        val caracteresDis =
            caracteresDisponibles - (_cantidad.length + _precioU.length + _total.length + _impuesto.length) - 1
        //Descripcion
        var _detalle = ""
        if (detalle.length <= caracteresDis) {
            val caracteresFaltantes = caracteresDis - detalle.length
            for (i in 0 until caracteresFaltantes) {
                detalle = "$detalle "
            }
            _detalle = "$detalle "
        } else if (detalle.length <= caracteresDiponibles) {
            val caracteresFaltantes = caracteresDiponibles - detalle.length
            for (i in 0 until caracteresFaltantes) {
                detalle = "$detalle "
            }
            _detalle = "$detalle "
        } else {
            _detalle = detalle.substring(0, caracteresDiponibles)
            _detalle = "$_detalle "
        }
        return _cantidad + _detalle + _precioU + _total + _impuesto
    }

    @Throws(JSONException::class)
    fun lineaVentaDobleResumida(
        cantidad: String?,
        detalle: String,
        precioU: String?,
        Total: String?,
        impuesto: JSONArray,
        caracteresDisponibles: Int
    ): String {
        //Cantidad
        var detalle = detalle
        var _cantidad = BigDecimal(cantidad).setScale(2, RoundingMode.HALF_UP).toString()
        _cantidad = "$_cantidad   "
        //Precio Unitario
        val _precioU = ""

        //Precio Total
        val _total = ""

        //Impuesto
        var _impuesto = " "
        var jsonObject: JSONObject
        val items = impuesto.length()
        for (j in 0 until items) {
            jsonObject = impuesto.getJSONObject(j)
            val aux = BigDecimal(jsonObject.getString("porcenjeDim"))
            if (aux.compareTo(BigDecimal.ZERO) == 1) {
                _impuesto = "\u00DC"
            }
        }
        val caracteresDiponibles =
            caracteresDisponibles * 2 - (_cantidad.length + _precioU.length + _total.length + _impuesto.length) - 1
        val caracteresDis =
            caracteresDisponibles - (_cantidad.length + _precioU.length + _total.length + _impuesto.length) - 1
        //Descripcion
        var _detalle = ""
        if (detalle.length < caracteresDis) {
            val caracteresFaltantes = caracteresDis - detalle.length
            for (i in 0 until caracteresFaltantes) {
                detalle = "$detalle "
            }
            _detalle = "$detalle "
        } else if (detalle.length < caracteresDiponibles) {
            val caracteresFaltantes = caracteresDiponibles - detalle.length
            for (i in 0 until caracteresFaltantes) {
                detalle = "$detalle "
            }
            _detalle = "$detalle "
        } else {
            _detalle = detalle.substring(0, caracteresDiponibles)
            _detalle = "$_detalle "
        }
        return _cantidad + _detalle + _precioU + _total + _impuesto
    }

    fun lineaDobleDetalleComanda(
        signo: String,
        cantidad: String?,
        detalle: String,
        observacion: String,
        caracteresDisponibles: Int
    ): String {
        //Cantidad
        var detalle = detalle
        var _cantidad = BigDecimal(cantidad).setScale(2, RoundingMode.HALF_UP).toString()
        _cantidad = "$_cantidad   "
        //Precio Unitario
        val _precioU = ""

        //Precio Total
        val _total = ""

        //Impuesto
        val _impuesto = " "
        val caracteresDiponibles =
            caracteresDisponibles * 2 - (_cantidad.length + _precioU.length + _total.length + _impuesto.length) - 1
        val caracteresDis =
            caracteresDisponibles - (_cantidad.length + _precioU.length + _total.length + _impuesto.length) - 1
        //Descripcion
        var _detalle = ""
        if (observacion != "") {
            detalle = "$detalle ($observacion)"
        }
        if (detalle.length < caracteresDis) {
            val caracteresFaltantes = caracteresDis - detalle.length
            for (i in 0 until caracteresFaltantes) {
                detalle = "$detalle "
            }
            _detalle = "$detalle "
        } else if (detalle.length < caracteresDiponibles) {
            val caracteresFaltantes = caracteresDiponibles - detalle.length
            for (i in 0 until caracteresFaltantes) {
                detalle = "$detalle "
            }
            _detalle = "$detalle "
        } else {
            _detalle = detalle.substring(0, caracteresDiponibles)
            _detalle = "$_detalle "
        }
        return "$signo $_cantidad$_detalle"
    }



     suspend fun logo(url: String, printerBuilder: PrinterBuilder, fontName: String = "A") {
        val mediaMap = mapOf("imgU" to listOf(url))
        val mediaBuilder = com.wanqara.posnative.printers.core.print.messageBuilder.MediaBuilder(mediaMap)
        try {
            // Buffer image bytes into trabajo so logo + text go as ONE write
            // This is critical for BT printers that interpret silence as end-of-job
            val logoBytes = printerBuilder.bufferMediaJob(mediaBuilder, impresoraCaracteres, fontName)
            if (logoBytes.isNotEmpty()) {
                appendRawBytes(logoBytes)
            }
        } catch (e: Exception) {
            Log.e("PrinterHelpers", "Error printing logo from $url", e)
        }
    }

}
