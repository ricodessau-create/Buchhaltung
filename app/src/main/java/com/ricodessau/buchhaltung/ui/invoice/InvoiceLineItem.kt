package com.ricodessau.buchhaltung.ui.invoice

data class InvoiceLineItem(
    val description: String,
    val qty: Double,
    val unitPrice: Double,
    val taxRate: Double
)
