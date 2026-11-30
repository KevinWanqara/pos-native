package com.wanqara.posnative.printers.domain.services

import com.wanqara.posnative.printers.data.database.repositories.PrinterRepository
import com.wanqara.posnative.printers.domain.models.Printers

class GetPrinter constructor(private val printerRepository: PrinterRepository) {

    suspend operator fun invoke(id:String): Printers {
        return printerRepository.findPrinterById(id).getPrinterModelFromPrinterEntity()
    }
    suspend fun getPrinterByDocument(document:String): Printers? {
        return printerRepository.findPrinterByDocumentType(document)?.getPrinterModelFromPrinterEntity()
    }
}