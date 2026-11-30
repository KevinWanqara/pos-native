package com.wanqara.posnative.printers.data.database.entities

import com.wanqara.posnative.printers.domain.models.Printers

/** Printers app: Room entity `PrintersEntity`; stored as JSON by JsonPrinterStore. */
data class PrintersEntity(
    var id: Int? = 0,
    var name: String,
    var fontSize: String,
    var documentType: String,
    var copyNumber: Int,
    var charactersNumber: Int,
    var type: String,
    var address: String?,
    var port: Int?,
) {
    fun getPrinterModelFromPrinterEntity(): Printers {
        return Printers(
            this.id,
            this.fontSize,
            this.name,
            this.documentType,
            this.copyNumber,
            this.charactersNumber,
            this.type,
            this.address,
            this.port
        )
    }
}
