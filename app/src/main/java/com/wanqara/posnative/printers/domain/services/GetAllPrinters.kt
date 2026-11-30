package com.wanqara.posnative.printers.domain.services

import com.wanqara.posnative.printers.data.database.repositories.PrinterRepository
import com.wanqara.posnative.printers.domain.models.Printers

class GetAllPrinters constructor(private val repository: PrinterRepository) {
    suspend fun getAll(): List<Printers> {
        return repository.getAll().map { it -> it.getPrinterModelFromPrinterEntity() }
    }

}