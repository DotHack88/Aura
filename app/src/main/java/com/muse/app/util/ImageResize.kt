package com.muse.app.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import java.io.ByteArrayOutputStream
import kotlin.math.roundToInt

/**
 * Helper per il resize delle immagini (Task 6 — avatar).
 *
 * [targetSize] è puro e testabile su JVM (fissa la matematica dell'aspect
 * ratio). [uriToResizedJpeg] esegue le ops Bitmap vere (decode + compress
 * JPEG) e richiede Android: resta verificato solo in instrumented.
 */
object ImageResize {

    /** Lato lungo massimo dell'avatar in pixel (spec: ≤512). */
    const val MAX_SIDE = 512

    /** Qualità JPEG (0-100) per il resize (spec: q80). */
    const val JPEG_QUALITY = 80

    /**
     * Dimensioni target mantenendo l'aspect ratio, con il lato lungo ≤ [maxSide].
     * Un source già più piccolo viene restituito invariato; un input degenere
     * (≤0) torna a un quadrato di [maxSide]. Mai sotto 1×1.
     */
    fun targetSize(srcW: Int, srcH: Int, maxSide: Int = MAX_SIDE): Pair<Int, Int> {
        if (srcW <= 0 || srcH <= 0) return maxSide to maxSide
        if (srcW <= maxSide && srcH <= maxSide) return srcW to srcH
        val scale = maxSide.toFloat() / maxOf(srcW, srcH).toFloat()
        val tw = (srcW * scale).roundToInt().coerceAtLeast(1)
        val th = (srcH * scale).roundToInt().coerceAtLeast(1)
        return tw to th
    }

    /**
     * Decodifica [uri], lo ridimensiona a ≤ [MAX_SIDE] sul lato lungo e lo
     * ricompatta in JPEG con qualità [JPEG_QUALITY]. Ritorna i byte pronti
     * per l'upload. Lancia [IllegalStateException] se l'URI non è leggibile
     * o la decodifica fallisce (mai un risultato nullo silenzioso).
     */
    fun uriToResizedJpeg(context: Context, uri: Uri): ByteArray {
        val cr = context.contentResolver
        val bounds = cr.openInputStream(uri)?.use { input ->
            val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeStream(input, null, o)
            o
        } ?: throw IllegalStateException("URI immagine non leggibile")

        val srcW = bounds.outWidth
        val srcH = bounds.outHeight
        val (tw, th) = targetSize(srcW, srcH)

        // In-sample size per non decodificare a piena risoluzione
        var sample = 1
        while (srcW / (sample * 2) >= tw && srcH / (sample * 2) >= th) sample *= 2
        val opts = BitmapFactory.Options().apply { inSampleSize = sample }

        val decoded = cr.openInputStream(uri)?.use { input ->
            BitmapFactory.decodeStream(input, null, opts)
        } ?: throw IllegalStateException("Decodifica bitmap fallita")

        val scaled = if (decoded.width != tw || decoded.height != th) {
            Bitmap.createScaledBitmap(decoded, tw, th, true).also { decoded.recycle() }
        } else {
            decoded
        }

        val out = ByteArrayOutputStream()
        scaled.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, out)
        scaled.recycle()
        return out.toByteArray()
    }
}
