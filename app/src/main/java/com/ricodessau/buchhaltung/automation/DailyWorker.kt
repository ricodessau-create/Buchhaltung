package com.ricodessau.buchhaltung.automation

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.ricodessau.buchhaltung.MainActivity
import com.ricodessau.buchhaltung.R
import com.ricodessau.buchhaltung.data.AppDatabase
import com.ricodessau.buchhaltung.data.CompanyPreferences
import com.ricodessau.buchhaltung.data.recurring.RecurringRepository
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.flow.first

/** Bucht einmal täglich Fälliges und erinnert an den Jahresabschluss. */
class DailyWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val db = AppDatabase.get(applicationContext)
        val today = IsoDate.today()
        RecurringRepository(db).bookDue(today)

        val prefs = CompanyPreferences(applicationContext)
        val year = today.take(4).toInt() - 1
        val hasEntries = db.transactionDao().getByYear(year.toString()).first().isNotEmpty()
        val key = YearEndCheck.reminderDue(today, prefs.closedYear, prefs.lastYearEndReminder, hasEntries)
        if (key != null && notifyYearEnd(year)) prefs.lastYearEndReminder = key
        return Result.success()
    }

    /** false = Der Nutzer hat Benachrichtigungen nicht erlaubt. */
    private fun notifyYearEnd(year: Int): Boolean {
        val context = applicationContext
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return false
        if (Build.VERSION.SDK_INT >= 26) {
            context.getSystemService(NotificationManager::class.java)
                .createNotificationChannel(NotificationChannel(CHANNEL, "Erinnerungen", NotificationManager.IMPORTANCE_DEFAULT))
        }
        val open = PendingIntent.getActivity(
            context, 0, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val notification = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_reports)
            .setContentTitle("Jahresabschluss $year")
            .setContentText("Prüfe, was für EÜR und Steuererklärung noch fehlt.")
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        NotificationManagerCompat.from(context).notify(YEAR_END_ID, notification)
        return true
    }

    companion object {
        private const val CHANNEL = "reminders"
        private const val YEAR_END_ID = 1

        fun schedule(context: Context) {
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                "daily",
                ExistingPeriodicWorkPolicy.KEEP,
                PeriodicWorkRequestBuilder<DailyWorker>(1, TimeUnit.DAYS).build()
            )
        }
    }
}
