package com.derekflores.contractorofficepro.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import android.util.Base64
import android.util.LruCache
import com.derekflores.contractorofficepro.api.ImageBody
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.util.UUID
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Job photos on the phone (filesDir/media). Private: never on customer PDFs, never uploaded in this version.
 * Downscaled once when added (≤ 2048 px) and again, smaller, for the AI (≤ 1024 px, < 2 MB).
 */
class PhotoStore(private val directory: File) {
    private val thumbnails = LruCache<String, Bitmap>(64)

    fun save(jpeg: ByteArray): String {
        directory.mkdirs()
        val name = "${UUID.randomUUID()}.jpg"
        val tmp = File(directory, "$name.tmp")
        tmp.writeBytes(jpeg)
        tmp.renameTo(File(directory, name))
        return name
    }

    fun file(name: String) = File(directory, name)

    fun thumbnail(name: String, side: Int = 360): Bitmap? {
        val key = "$name#$side"
        thumbnails.get(key)?.let { return it }
        val bytes = runCatching { file(name).readBytes() }.getOrNull() ?: return null
        return decode(bytes, side)?.also { thumbnails.put(key, it) }
    }

    fun remove(name: String) {
        file(name).delete()
        thumbnails.evictAll()
    }

    fun aiImage(name: String): ImageBody? = runCatching { file(name).readBytes() }.getOrNull()?.let(::aiImage)

    companion object {
        /** Camera/gallery bytes → JPEG small enough to keep. Null if it isn't an image. */
        fun prepare(bytes: ByteArray, maxSide: Int = 2048, quality: Int = 80): ByteArray? {
            val bitmap = decode(bytes, maxSide) ?: return null
            return ByteArrayOutputStream().use { out ->
                bitmap.compress(Bitmap.CompressFormat.JPEG, quality, out)
                out.toByteArray()
            }
        }

        fun prepare(context: Context, uri: Uri): ByteArray? =
            runCatching { context.contentResolver.openInputStream(uri)?.use { it.readBytes() } }.getOrNull()?.let { prepare(it) }

        fun aiImage(bytes: ByteArray): ImageBody? {
            val jpeg = prepare(bytes, maxSide = 1024, quality = 60) ?: return null
            if (jpeg.size >= 2_000_000) return null
            return ImageBody("image/jpeg", Base64.encodeToString(jpeg, Base64.NO_WRAP))
        }

        /** Decodes with EXIF rotation applied (ImageDecoder) and the longest side ≤ maxSide. */
        fun decode(bytes: ByteArray, maxSide: Int): Bitmap? = runCatching {
            if (Build.VERSION.SDK_INT >= 28) {
                ImageDecoder.decodeBitmap(ImageDecoder.createSource(ByteBuffer.wrap(bytes))) { decoder, info, _ ->
                    val longest = max(info.size.width, info.size.height)
                    if (longest > maxSide) {
                        val scale = maxSide.toFloat() / longest
                        decoder.setTargetSize((info.size.width * scale).roundToInt(), (info.size.height * scale).roundToInt())
                    }
                    decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                }
            } else {
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
                var sample = 1
                while (max(bounds.outWidth, bounds.outHeight) / (sample * 2) >= maxSide) sample *= 2
                val full = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample })
                val longest = max(full.width, full.height)
                if (longest <= maxSide) full
                else Bitmap.createScaledBitmap(full, full.width * maxSide / longest, full.height * maxSide / longest, true)
            }
        }.getOrNull()
    }
}
