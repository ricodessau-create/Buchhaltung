package com.ricodessau.buchhaltung.data

import androidx.room.Database
import androidx.room.RoomDatabase
import com.ricodessau.buchhaltung.data.invoice.Invoice
import com.ricodessau.buchhaltung.data.invoice.InvoiceDao
import com.ricodessau.buchhaltung.data.transaction.Transaction
import com.ricodessau.buchhaltung.data.transaction.TransactionDao

@Database(
    entities = [Invoice::class, Transaction::class],
    version = 1
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun invoiceDao(): InvoiceDao
    abstract fun transactionDao(): TransactionDao
}
