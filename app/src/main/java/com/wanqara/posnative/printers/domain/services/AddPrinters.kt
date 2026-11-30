package com.wanqara.posnative.printers.domain.services

import com.wanqara.posnative.printers.data.database.entities.PrintersEntity
import com.wanqara.posnative.printers.data.database.repositories.PrinterRepository


class AddPrinters constructor(private val repository: PrinterRepository) {
    suspend operator fun invoke(printersEntity: PrintersEntity) {
        try {
            repository.add(printersEntity)
        } catch (e: Exception) {
            android.util.Log.e("AddPrinters", "Error adding printer: ${e.message}", e)
        }
    }
}