package com.ricodessau.buchhaltung.data.recurring

import androidx.room.*

@Dao
interface RecurringDao {

    @Query("SELECT * FROM recurring_templates ORDER BY dayOfMonth, category")
    suspend fun getAll(): List<RecurringTemplate>

    @Insert
    suspend fun insert(template: RecurringTemplate)

    @Update
    suspend fun update(template: RecurringTemplate)

    @Delete
    suspend fun delete(template: RecurringTemplate)
}
