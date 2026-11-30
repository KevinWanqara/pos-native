package com.wanqara.posnative.printers.data.database

import android.content.Context
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import com.wanqara.posnative.printers.data.database.dao.PrinterDAO
import com.wanqara.posnative.printers.data.database.entities.PrintersEntity

/**
 * [PrinterDAO] over one JSON array in private SharedPreferences. Same rules as
 * the Room DAO: REPLACE on insert (by id), auto-increment ids, delete by id.
 */
internal class JsonPrinterStore(context: Context) : PrinterDAO {
    private val prefs = context.getSharedPreferences("wanqara_printers_db", Context.MODE_PRIVATE)
    private val gson = Gson()
    private val type = object : TypeToken<List<PrintersEntity>>() {}.type

    @Synchronized
    private fun read(): MutableList<PrintersEntity> =
        runCatching { gson.fromJson<List<PrintersEntity>>(prefs.getString(KEY, "[]"), type)?.toMutableList() }
            .getOrNull() ?: mutableListOf()

    @Synchronized
    private fun write(list: List<PrintersEntity>) {
        prefs.edit().putString(KEY, gson.toJson(list)).commit()
    }

    override fun getAll(): List<PrintersEntity> = read()

    override fun getPrinterByDocumentType(documentType: String): PrintersEntity? =
        read().firstOrNull { it.documentType == documentType }

    override fun loadAllByIds(userIds: IntArray): List<PrintersEntity> = read().filter { p -> p.id?.let { it in userIds } == true }

    override fun findById(printerId: String): PrintersEntity =
        read().first { it.id?.toString() == printerId }

    @Synchronized
    override fun insertAll(vararg users: PrintersEntity) {
        val list = read()
        users.forEach { p ->
            val id = p.id?.takeIf { it > 0 }
            if (id != null) {
                list.removeAll { it.id == id }
                list.add(p)
            } else {
                p.id = (list.mapNotNull { it.id }.maxOrNull() ?: 0) + 1
                list.add(p)
            }
        }
        write(list)
    }

    @Synchronized
    override fun delete(printer: Int) {
        write(read().filterNot { it.id == printer })
    }

    @Synchronized
    override fun update(printer: PrintersEntity) {
        val list = read()
        val i = list.indexOfFirst { it.id == printer.id }
        if (i >= 0) list[i] = printer
        write(list)
    }

    private companion object {
        const val KEY = "printers"
    }
}
