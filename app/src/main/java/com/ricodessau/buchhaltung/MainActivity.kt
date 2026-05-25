package com.ricodessau.buchhaltung

import android.content.Intent
import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import com.ricodessau.buchhaltung.databinding.ActivityMainBinding
import com.ricodessau.buchhaltung.ui.dashboard.DashboardActivity
import com.ricodessau.buchhaltung.ui.invoice.InvoiceActivity
import com.ricodessau.buchhaltung.ui.transaction.TransactionActivity

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        binding.btnDashboard.setOnClickListener {
            startActivity(Intent(this, DashboardActivity::class.java))
        }

        binding.btnInvoices.setOnClickListener {
            startActivity(Intent(this, InvoiceActivity::class.java))
        }

        binding.btnTransactions.setOnClickListener {
            startActivity(Intent(this, TransactionActivity::class.java))
        }
    }
}
