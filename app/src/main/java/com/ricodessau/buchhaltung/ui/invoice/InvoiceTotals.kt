package com.ricodessau.buchhaltung.ui.invoice

import java.math.BigDecimal
import java.math.RoundingMode

data class InvoiceTaxLine(val rate: BigDecimal, val net: BigDecimal, val tax: BigDecimal)

/** Rechnungssummen, centgenau gerundet; die Steuer wird je Steuersatz berechnet. */
data class InvoiceTotals(
    val net: BigDecimal,
    val tax: BigDecimal,
    val gross: BigDecimal,
    val taxLines: List<InvoiceTaxLine>
) {
    companion object {
        fun calculate(items: List<InvoiceLineItem>, showVat: Boolean): InvoiceTotals =
            calculateLines(items.map {
                XRechnungLine(
                    it.description,
                    BigDecimal.valueOf(it.qty),
                    BigDecimal.valueOf(it.unitPrice),
                    BigDecimal.valueOf(it.taxRate)
                )
            }, showVat)

        fun calculateLines(lines: List<XRechnungLine>, showVat: Boolean): InvoiceTotals {
            val taxLines = if (!showVat) emptyList() else lines
                .groupBy { it.taxRate.stripTrailingZeros() }
                .map { (rate, group) ->
                    val net = sum(group.map { lineNet(it) })
                    InvoiceTaxLine(rate, net, cents(net.multiply(rate).movePointLeft(2)))
                }
                .sortedByDescending { it.rate }
            val net = sum(lines.map { lineNet(it) })
            val tax = sum(taxLines.map { it.tax })
            return InvoiceTotals(net, tax, net + tax, taxLines)
        }

        fun lineNet(line: XRechnungLine): BigDecimal = cents(line.quantity.multiply(line.unitPrice))

        private fun sum(values: List<BigDecimal>): BigDecimal =
            cents(values.fold(BigDecimal.ZERO) { total, value -> total + value })

        private fun cents(value: BigDecimal): BigDecimal = value.setScale(2, RoundingMode.HALF_UP)
    }
}
