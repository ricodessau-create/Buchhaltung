package com.ricodessau.buchhaltung.data.recurring

import androidx.room.withTransaction
import com.ricodessau.buchhaltung.automation.RecurringPlanner
import com.ricodessau.buchhaltung.data.AppDatabase

class RecurringRepository(private val db: AppDatabase) {

    suspend fun getAll(): List<RecurringTemplate> = db.recurringDao().getAll()

    suspend fun add(template: RecurringTemplate) = db.recurringDao().insert(template)

    suspend fun stop(template: RecurringTemplate) = db.recurringDao().delete(template)

    /** Bucht alles Fällige. Vorlage und Buchungen ändern sich gemeinsam, also nie doppelt. */
    suspend fun bookDue(today: String): Int = db.withTransaction {
        var count = 0
        db.recurringDao().getAll().forEach { template ->
            val dates = RecurringPlanner.dueDates(template, today)
            if (dates.isNotEmpty()) {
                db.transactionDao().insertAll(dates.map { RecurringPlanner.entry(template, it) })
                db.recurringDao().update(template.copy(lastMonth = dates.last().substring(0, 7)))
                count += dates.size
            }
        }
        count
    }
}
