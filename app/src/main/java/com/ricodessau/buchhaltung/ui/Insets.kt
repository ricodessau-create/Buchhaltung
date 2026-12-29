package com.ricodessau.buchhaltung.ui

import android.view.View
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding

/**
 * Hält Inhalte aus Statusleiste, Navigationsleiste und Tastatur heraus. Ab Android 15 zeichnen
 * Apps immer bis an den Bildschirmrand; auf älteren Versionen sind die Abstände hier null.
 */
fun View.padForSystemBars() {
    ViewCompat.setOnApplyWindowInsetsListener(this) { view, insets ->
        val space = insets.getInsets(
            WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout() or WindowInsetsCompat.Type.ime()
        )
        view.updatePadding(left = space.left, top = space.top, right = space.right, bottom = space.bottom)
        WindowInsetsCompat.CONSUMED
    }
}
