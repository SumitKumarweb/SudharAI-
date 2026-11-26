package com.sudharai.app.core

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import kotlin.coroutines.resume

data class PreparedImage(val base64DataUrl: String, val bytes: Int, val bitmap: Bitmap)

object ImageTools {
    const val MAX_WIDTH = 1024
    private const val TARGET_BYTES = 150 * 1024

    /**
     * Decodes with downsampling (never loads a 12MP frame fully into memory),
     * scales to ≤1024px wide, then JPEG ~70% (lower if still >150KB).
     */
    suspend fun prepare(context: Context, uri: Uri): PreparedImage = withContext(Dispatchers.Default) {
        // BitmapFactory (not ImageDecoder) so this works on API 26–27 too.
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        require(bounds.outWidth > 0) { "Image read nahi ho payi" }
        var sample = 1
        while (bounds.outWidth / (sample * 2) >= MAX_WIDTH) sample *= 2
        val raw = context.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
        } ?: error("Image read nahi ho payi")
        val decoded = if (raw.width > MAX_WIDTH) {
            val h = (raw.height * (MAX_WIDTH.toFloat() / raw.width)).toInt().coerceAtLeast(1)
            Bitmap.createScaledBitmap(raw, MAX_WIDTH, h, true).also { if (it !== raw) raw.recycle() }
        } else raw
        var quality = 70
        var bytes: ByteArray
        do {
            val out = ByteArrayOutputStream()
            decoded.compress(Bitmap.CompressFormat.JPEG, quality, out)
            bytes = out.toByteArray()
            quality -= 10
        } while (bytes.size > TARGET_BYTES && quality >= 40)

        val b64 = Base64.encodeToString(bytes, Base64.NO_WRAP)
        // Re-decode the compressed bytes so OCR sees exactly what the server sees.
        val small = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
        if (small !== decoded) decoded.recycle()
        PreparedImage("data:image/jpeg;base64,$b64", bytes.size, small)
    }

    /** Free on-device OCR. Used only as a cache key hint; Gemini still reads the image on a miss. */
    suspend fun ocr(bitmap: Bitmap): String? = suspendCancellableCoroutine { cont ->
        val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        recognizer.process(InputImage.fromBitmap(bitmap, 0))
            .addOnSuccessListener { cont.resume(it.text.takeIf { t -> t.isNotBlank() }?.take(600)) }
            .addOnFailureListener { cont.resume(null) }
            .addOnCompleteListener { recognizer.close() }
    }
}
