package com.wanqara.posnative.core.print

import android.content.Context
import android.net.Uri
import com.wanqara.posnative.printers.core.print.queue.PrintJobQueueManager

/**
 * Prints the POS documents inside this app.
 *
 * Web: `openMobilePrintUrl` (utils/printPlatform.ts) hands the same
 * `wanqaraprintermobile:` URL to the Wanqara printers app. The POS now has that
 * app's printing built in (package `printers`, "Impresoras" section): the URL
 * goes straight to its print queue (printers app `BackgroundActivity` ->
 * `PrintJobQueueManager.enqueue`), which resolves the configured printer per
 * document (Bluetooth, USB, Wi-Fi or print server) with the same POS session.
 */
class PrinterAppLauncher(private val context: Context) {

    sealed interface Result {
        data object Sent : Result
        /** Kept for callers written for the external app; the in-app queue never returns it. */
        data object AppMissing : Result
        data object NotPrintable : Result
    }

    /** Queues a `wanqaraprintermobile:` (or `send-to-print`) URL in the in-app print queue. */
    fun send(schemaUrl: String?): Result {
        if (schemaUrl.isNullOrBlank()) return Result.NotPrintable
        return runCatching {
            PrintJobQueueManager.enqueue(context.applicationContext, Uri.parse(schemaUrl))
            Result.Sent
        }.getOrElse { Result.NotPrintable }
    }

    /** Web: `printMobileReceipt` for the commerce POS. */
    fun printSale(documentType: String?, saleId: String, openDrawer: Boolean): Result =
        send(PosPrinting.standardPrintUrl(documentType, saleId, openDrawer))
}
