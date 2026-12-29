package com.ricodessau.buchhaltung.automation

import android.content.Context
import android.net.Uri
import androidx.core.content.FileProvider
import com.ricodessau.buchhaltung.data.transaction.Transaction
import java.io.File
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** Belegfotos im privaten Ordner der App. */
class ReceiptStore(private val context: Context) {

    private val folder: File get() = File(context.filesDir, "receipts").apply { mkdirs() }

    fun newName(): String = "${UUID.randomUUID()}.jpg"

    fun file(name: String): File = File(folder, File(name).name)

    fun uri(name: String): Uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file(name))

    /** Kopiert ein ausgewähltes Bild. false = nicht lesbar. */
    fun copyFrom(source: Uri, name: String): Boolean = try {
        val input = context.contentResolver.openInputStream(source)
        if (input == null) false
        else input.use { from -> file(name).outputStream().use { to -> from.copyTo(to) } > 0 }
    } catch (e: Exception) {
        file(name).delete()
        false
    }

    fun delete(name: String) {
        if (name.isNotEmpty()) file(name).delete()
    }

    /** Packt alle Belege der Buchungen in eine ZIP-Datei; null = keine vorhanden. */
    fun zip(transactions: List<Transaction>, fileName: String): File? {
        val withReceipt = transactions.filter { it.receiptPath.isNotEmpty() && file(it.receiptPath).isFile }
        if (withReceipt.isEmpty()) return null
        val target = File(context.cacheDir, fileName)
        ZipOutputStream(target.outputStream().buffered()).use { zip ->
            withReceipt.sortedBy { it.date }.forEach { entry ->
                val category = entry.category.replace(Regex("[^\\p{L}\\d]+"), "-").trim('-')
                zip.putNextEntry(ZipEntry("${entry.date}_${category}_${"%.2f".format(entry.amount)}_${entry.id}.jpg"))
                file(entry.receiptPath).inputStream().use { it.copyTo(zip) }
                zip.closeEntry()
            }
        }
        return target
    }
}
