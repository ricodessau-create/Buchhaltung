package com.ricodessau.buchhaltung.automation

import android.content.Context
import android.net.Uri
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlin.coroutines.resume
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext

/** Liest den Text eines Belegfotos auf dem Gerät. */
object ReceiptScanner {

    /** null = Das Bild konnte nicht gelesen werden. */
    suspend fun scan(context: Context, uri: Uri): ReceiptData? {
        val image = withContext(Dispatchers.IO) {
            try { InputImage.fromFilePath(context, uri) } catch (e: Exception) { null }
        } ?: return null
        val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        return try {
            val lines = suspendCancellableCoroutine<List<OcrLine>?> { continuation ->
                recognizer.process(image)
                    .addOnSuccessListener { text ->
                        continuation.resume(text.textBlocks.flatMap { it.lines }.mapNotNull { line ->
                            line.boundingBox?.let { OcrLine(line.text, it.left, it.top, it.bottom) }
                        })
                    }
                    .addOnFailureListener { continuation.resume(null) }
            }
            lines?.let { ReceiptParser.parse(it, IsoDate.today()) }
        } finally {
            recognizer.close()
        }
    }
}
