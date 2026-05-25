package com.ricodessau.buchhaltung.ui.dashboard

import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import androidx.room.Room
import com.ricodessau.buchhaltung.data.AppDatabase
import com.ricodessau.buchhaltung.databinding.ActivityDashboardBinding
import kotlinx.coroutines.launch

class DashboardActivity : AppCompatActivity() {

    private lateinit var binding: ActivityDashboardBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityDashboardBinding.inflate(layoutInflater)
        setContentView(binding.root)

        val db = Room.databaseBuilder(
            this,
            AppDatabase::class.java,
            "buchhaltung.db"
        ).build()

        lifecycleScope.launch {
            val income = db.transactionDao().totalIncome() ?: 0.0
            val expense = db.transactionDao().totalExpense() ?: 0.0
            val balance = income - expense

            binding.textIncome.text = "%.2f €".format(income)
            binding.textExpense.text = "%.2f €".format(expense)
            binding.textBalance.text = "%.2f €".format(balance)
        }
    }
}
