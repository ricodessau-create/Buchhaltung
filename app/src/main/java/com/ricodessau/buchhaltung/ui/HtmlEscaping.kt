package com.ricodessau.buchhaltung.ui

/** Escapes untrusted text before inserting it into generated HTML documents. */
fun String.escapeHtml(): String = buildString(length) {
    for (character in this@escapeHtml) {
        append(
            when (character) {
                '&' -> "&amp;"
                '<' -> "&lt;"
                '>' -> "&gt;"
                '"' -> "&quot;"
                '\'' -> "&#39;"
                else -> character
            }
        )
    }
}