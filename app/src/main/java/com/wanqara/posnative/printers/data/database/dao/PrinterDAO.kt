package com.wanqara.posnative.printers.data.database.dao

import com.wanqara.posnative.printers.data.database.entities.PrintersEntity

/** Printers app: `PrinterDAO` (Room). Same operations, backed by [com.wanqara.posnative.printers.data.database.JsonPrinterStore]. */
interface PrinterDAO {
    fun getAll(): List<PrintersEntity>
    fun getPrinterByDocumentType(documentType: String): PrintersEntity?
    fun loadAllByIds(userIds: IntArray): List<PrintersEntity>
    fun findById(printerId: String): PrintersEntity
    fun insertAll(vararg users: PrintersEntity)
    fun delete(printer: Int)
    fun update(printer: PrintersEntity)
}
