package com.wanqara.posnative.printers.data.database.repositories

import com.wanqara.posnative.printers.data.database.dao.PrinterDAO
import com.wanqara.posnative.printers.data.database.entities.PrintersEntity

class PrinterRepository constructor(
    private val printerDAO: PrinterDAO
) {
    suspend fun add(printersEntity: PrintersEntity) {

        printersEntity.id = null
        val printersList = printerDAO.getAll()
        if (printersList.isNotEmpty()){
            printersList.forEach lit@{ it ->
                if (it.documentType == printersEntity.documentType){
                    // If a printer with the same document type exists, update its ID

                    printersEntity.id = it.id
                    return@lit
                }
            }
        }

        // Always insert as new: set id to null so Room generates a new id

        printerDAO.insertAll(printersEntity)
    }

    suspend fun getAll(): List<PrintersEntity> {
        return printerDAO.getAll()
    }
    suspend fun delete(printer: Int) {
        return printerDAO.delete(printer)
    }

    suspend fun findPrinterById(id:String): PrintersEntity {
        return printerDAO.findById(id)
    }
    suspend fun findPrinterByDocumentType(document:String): PrintersEntity? {
        return printerDAO.getPrinterByDocumentType(document)
    }
    suspend fun update(printersEntity: PrintersEntity) {
        printerDAO.update(printersEntity)
    }
}