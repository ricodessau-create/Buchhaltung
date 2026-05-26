package com.ricodessau.buchhaltung.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import com.ricodessau.buchhaltung.data.invoice.Invoice
import com.ricodessau.buchhaltung.data.invoice.InvoiceDao
import com.ricodessau.buchhaltung.data.transaction.Transaction
import com.ricodessau.buchhaltung.data.transaction.TransactionDao

@Database(
    entities = [Invoice::class, Transaction::class],
    version = 1,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {

    abstract fun invoiceDao(): InvoiceDao
    abstract fun transactionDao(): TransactionDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        fun get(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "buchhaltung.db"
                ).build().also { INSTANCE = it }
            }
        }
    }
}
