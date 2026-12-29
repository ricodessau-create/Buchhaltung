package com.ricodessau.buchhaltung

import android.os.Bundle
import android.view.Menu
import android.view.MenuItem
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import androidx.navigation.fragment.NavHostFragment
import androidx.navigation.ui.setupWithNavController
import com.ricodessau.buchhaltung.automation.DailyWorker
import com.ricodessau.buchhaltung.automation.IsoDate
import com.ricodessau.buchhaltung.data.AppDatabase
import com.ricodessau.buchhaltung.data.recurring.RecurringRepository
import com.ricodessau.buchhaltung.databinding.ActivityMainBinding
import com.ricodessau.buchhaltung.ui.padForSystemBars
import kotlinx.coroutines.launch

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        binding.root.padForSystemBars()
        setSupportActionBar(binding.toolbar)
        // Name und Symbol stehen im Layout der Kopfzeile.
        supportActionBar?.setDisplayShowTitleEnabled(false)
        DailyWorker.schedule(this)

        val navHost = supportFragmentManager
            .findFragmentById(R.id.nav_host_fragment) as NavHostFragment
        val navController = navHost.navController

        binding.bottomNavigation.setupWithNavController(navController)
    }

    override fun onStart() {
        super.onStart()
        // Auch ohne Hintergrundaufgabe aktuell, z. B. bei strengem Energiesparen.
        lifecycleScope.launch {
            val count = RecurringRepository(AppDatabase.get(this@MainActivity)).bookDue(IsoDate.today())
            if (count > 0) {
                Toast.makeText(this@MainActivity, "$count wiederkehrende Buchung(en) erfasst.", Toast.LENGTH_LONG).show()
            }
        }
    }

    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        menuInflater.inflate(R.menu.toolbar_menu, menu)
        return true
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        if (item.itemId == R.id.action_settings) {
            val navHost = supportFragmentManager
                .findFragmentById(R.id.nav_host_fragment) as NavHostFragment
            navHost.navController.navigate(R.id.settingsFragment)
            return true
        }
        return super.onOptionsItemSelected(item)
    }
}
