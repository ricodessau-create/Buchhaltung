package com.ricodessau.buchhaltung.data

import android.content.Context

class CompanyPreferences(context: Context) {

    private val prefs = context.getSharedPreferences("company_prefs", Context.MODE_PRIVATE)

    var name: String
        get() = prefs.getString("name", "") ?: ""
        set(v) { prefs.edit().putString("name", v).apply() }

    var street: String
        get() = prefs.getString("street", "") ?: ""
        set(v) { prefs.edit().putString("street", v).apply() }

    var postalCode: String
        get() = prefs.getString("postalCode", "") ?: ""
        set(v) { prefs.edit().putString("postalCode", v).apply() }

    var city: String
        get() = prefs.getString("city", "") ?: ""
        set(v) { prefs.edit().putString("city", v).apply() }

    var countryCode: String
        get() = prefs.getString("countryCode", "DE") ?: "DE"
        set(v) { prefs.edit().putString("countryCode", v.uppercase()).apply() }

    var contactPerson: String
        get() = prefs.getString("contactPerson", "") ?: ""
        set(v) { prefs.edit().putString("contactPerson", v).apply() }

    var phone: String
        get() = prefs.getString("phone", "") ?: ""
        set(v) { prefs.edit().putString("phone", v).apply() }

    var email: String
        get() = prefs.getString("email", "") ?: ""
        set(v) { prefs.edit().putString("email", v).apply() }

    var taxId: String
        get() = prefs.getString("taxId", "") ?: ""
        set(v) { prefs.edit().putString("taxId", v).apply() }

    /** Art des Betriebs für Anlage EÜR und Steuererklärung, z. B. „IT-Dienstleistungen“. */
    var businessType: String
        get() = prefs.getString("businessType", "") ?: ""
        set(v) { prefs.edit().putString("businessType", v).apply() }

    /** true = selbständige Arbeit (Anlage S), false = Gewerbebetrieb (Anlage G). */
    var isFreelancer: Boolean
        get() = prefs.getBoolean("isFreelancer", false)
        set(v) { prefs.edit().putBoolean("isFreelancer", v).apply() }

    var iban: String
        get() = prefs.getString("iban", "") ?: ""
        set(v) { prefs.edit().putString("iban", v).apply() }

    var bank: String
        get() = prefs.getString("bank", "") ?: ""
        set(v) { prefs.edit().putString("bank", v).apply() }

    var showMwst: Boolean
        get() = prefs.getBoolean("showMwst", true)
        set(v) { prefs.edit().putBoolean("showMwst", v).apply() }

    /** Letztes Jahr, dessen Abschluss als erledigt markiert ist. */
    var closedYear: Int
        get() = prefs.getInt("closedYear", 0)
        set(v) { prefs.edit().putInt("closedYear", v).apply() }

    var lastYearEndReminder: String
        get() = prefs.getString("lastYearEndReminder", "") ?: ""
        set(v) { prefs.edit().putString("lastYearEndReminder", v).apply() }

    var lastInvoiceNumber: Int
        get() = prefs.getInt("lastInvoiceNumber", 0)
        set(v) { prefs.edit().putInt("lastInvoiceNumber", v).apply() }
}
