package pl.rodzinnyinbox.ingestion

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

class OcrProcessor(private val context: Context) {

    private val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)

    /**
     * Przetwarza URI obrazu (content://) do tekstu.
     * Wywołaj natychmiast po otrzymaniu URI w Activity.onCreate — URI traci ważność.
     */
    suspend fun extractText(imageUri: Uri): String {
        val bitmap = loadAndScaleBitmap(imageUri)
        val image = InputImage.fromBitmap(bitmap, 0)
        val result = recognizer.process(image).await()
        // Sortuj bloki pionowo (bounding box.top) — domyślna kolejność bywa chaotyczna w zrzutach czatu
        val sortedText = result.textBlocks
            .sortedBy { it.boundingBox?.top ?: 0 }
            .joinToString("\n") { it.text }
        return sortedText.trim()
    }

    private fun loadAndScaleBitmap(uri: Uri): Bitmap {
        val stream = context.contentResolver.openInputStream(uri)
            ?: error("Nie można otworzyć obrazu: $uri")
        val raw = BitmapFactory.decodeStream(stream)
        stream.close()
        val maxDim = 2048
        val w = raw.width
        val h = raw.height
        if (w <= maxDim && h <= maxDim) return raw
        val scale = maxDim.toFloat() / maxOf(w, h)
        return Bitmap.createScaledBitmap(raw, (w * scale).toInt(), (h * scale).toInt(), true)
    }
}

// Task → suspend coroutine adapter
private suspend fun <T> com.google.android.gms.tasks.Task<T>.await(): T =
    suspendCancellableCoroutine { cont ->
        addOnSuccessListener { cont.resume(it) }
        addOnFailureListener { cont.resumeWithException(it) }
    }
