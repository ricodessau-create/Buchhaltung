package com.ricodessau.buchhaltung.automation

import java.util.Calendar
import java.util.GregorianCalendar
import java.util.TimeZone

/** Rechnet mit Datumstexten im Format JJJJ-MM-TT (java.time gibt es erst ab Android 8). */
object IsoDate {

    private val PATTERN = Regex("^(\\d{4})-(\\d{2})-(\\d{2})$")

    fun today(): String {
        val now = Calendar.getInstance()
        return of(now.get(Calendar.YEAR), now.get(Calendar.MONTH) + 1, now.get(Calendar.DAY_OF_MONTH))
    }

    fun of(year: Int, month: Int, day: Int): String =
        "${year.toString().padStart(4, '0')}-${month.toString().padStart(2, '0')}-${day.toString().padStart(2, '0')}"

    fun ofOrNull(year: Int, month: Int, day: Int): String? =
        if (month in 1..12 && day in 1..daysInMonth(year, month)) of(year, month, day) else null

    fun isValid(date: String): Boolean {
        val (year, month, day) = PATTERN.matchEntire(date)?.destructured ?: return false
        return ofOrNull(year.toInt(), month.toInt(), day.toInt()) != null
    }

    fun daysInMonth(year: Int, month: Int): Int =
        GregorianCalendar(year, month - 1, 1).getActualMaximum(Calendar.DAY_OF_MONTH)

    fun daysBetween(from: String, to: String): Int =
        ((millis(to) - millis(from)) / 86_400_000L).toInt()

    /** Monat als fortlaufende Zahl, damit sich Monate einfach zählen lassen. */
    fun monthIndex(yearMonth: String): Int =
        yearMonth.substring(0, 4).toInt() * 12 + yearMonth.substring(5, 7).toInt() - 1

    private fun millis(date: String): Long =
        GregorianCalendar(TimeZone.getTimeZone("UTC")).apply {
            clear()
            set(date.substring(0, 4).toInt(), date.substring(5, 7).toInt() - 1, date.substring(8, 10).toInt())
        }.timeInMillis
}
