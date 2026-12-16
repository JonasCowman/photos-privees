package com.photoschantier

import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.os.Handler
import android.os.Looper
import android.util.LruCache
import android.widget.ImageView
import java.io.File
import java.util.concurrent.Executors

/** Vignettes : décodées en arrière-plan, gardées en mémoire. */
object Thumbs {
    private val pool = Executors.newFixedThreadPool(2)
    private val main = Handler(Looper.getMainLooper())
    private val cache = object : LruCache<String, Bitmap>((Runtime.getRuntime().maxMemory() / 8).toInt()) {
        override fun sizeOf(key: String, value: Bitmap) = value.byteCount
    }

    // ImageDecoder applique l'orientation EXIF : les photos prises en portrait s'affichent droites.
    fun decode(f: File, size: Int): Bitmap? = try {
        ImageDecoder.decodeBitmap(ImageDecoder.createSource(f)) { d, info, _ ->
            d.setTargetSampleSize(maxOf(1, minOf(info.size.width, info.size.height) / size))
        }
    } catch (e: Exception) {
        null
    }

    fun load(iv: ImageView, f: File, size: Int) {
        val key = "${f.path}#${f.lastModified()}@$size"
        iv.tag = key
        val b = cache.get(key)
        iv.setImageBitmap(b)
        if (b != null) return
        pool.execute {
            val bm = decode(f, size) ?: return@execute
            cache.put(key, bm)
            main.post { if (iv.tag == key) iv.setImageBitmap(bm) }
        }
    }
}
