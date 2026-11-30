package com.wanqara.posnative.printers.core.print

import com.wanqara.posnative.printers.core.print.messageBuilder.BodyBuilder
import com.wanqara.posnative.printers.core.print.messageBuilder.MediaBuilder
import com.wanqara.posnative.printers.core.print.messageBuilder.MessageBuilder
import com.wanqara.posnative.printers.core.print.messageBuilder.TitleBuilder

interface PrinterLibraryRepository {

    suspend fun print(messageBuilder: MessageBuilder)

    fun printTitle(titleBuilder: TitleBuilder)

    fun printBody(bodyBuilder: BodyBuilder)

    suspend fun printMedia(mediaBuilder: MediaBuilder)

    fun cut()

    fun printWifiTest(host: String, port: Int, fontType: String)
    fun printBluetoothTest(fontType: String)
    fun printUSBTest(fontType: String)

    fun openCashDrawer()
}