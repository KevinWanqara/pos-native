package com.wanqara.posnative.printers.domain.services

import com.wanqara.posnative.printers.data.database.repositories.PrinterRepository

class DeletePrinter  constructor(private val repository: PrinterRepository) {

    suspend operator fun invoke(printers: Int){
        repository.delete(printers)
    }
}