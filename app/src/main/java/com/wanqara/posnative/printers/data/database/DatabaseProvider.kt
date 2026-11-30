package com.wanqara.posnative.printers.data.database

import android.content.Context
import com.wanqara.posnative.printers.data.database.dao.PrinterDAO

/**
 * Printers app: `DatabaseProvider` + `DBConnection` (Room "printers_db"). The
 * POS keeps the printer list (a handful of rows) as JSON in private
 * preferences, which avoids Room and its annotation processor.
 */
object DatabaseProvider {
    @Volatile
    private var INSTANCE: Db? = null

    class Db(private val dao: PrinterDAO) {
        fun printersDAO(): PrinterDAO = dao
    }

    fun getDatabase(context: Context): Db =
        INSTANCE ?: synchronized(this) {
            INSTANCE ?: Db(JsonPrinterStore(context.applicationContext)).also { INSTANCE = it }
        }
}
