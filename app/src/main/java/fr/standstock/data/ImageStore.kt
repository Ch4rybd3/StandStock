package fr.standstock.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import java.io.File
import java.util.UUID

/** Photos des articles : copiées, redimensionnées et stockées dans filesDir/images. */
object ImageStore {

    private val cache = LruCache<String, ImageBitmap>(120)

    fun dir(context: Context) = File(context.filesDir, "images").apply { mkdirs() }
    fun file(context: Context, name: String) = File(dir(context), name)

    fun cached(name: String?): ImageBitmap? = name?.let { cache.get(it) }

    /** Importe une image choisie dans la galerie. Retourne le nom de fichier. */
    fun import(context: Context, uri: Uri, maxSide: Int = 1024): String? = runCatching {
        val resolver = context.contentResolver
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= maxSide) sample *= 2

        val raw = resolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
        } ?: return null

        val rotation = resolver.openInputStream(uri)?.use {
            when (ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
                ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                else -> 0f
            }
        } ?: 0f

        val scale = minOf(1f, maxSide.toFloat() / maxOf(raw.width, raw.height))
        val matrix = Matrix().apply { postRotate(rotation); postScale(scale, scale) }
        val bmp = Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, matrix, true)

        val name = "${UUID.randomUUID()}.jpg"
        file(context, name).outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 85, it) }
        name
    }.getOrNull()

    fun load(context: Context, name: String, maxSide: Int = 512): ImageBitmap? {
        cache.get(name)?.let { return it }
        val f = file(context, name)
        if (!f.exists()) return null
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(f.path, bounds)
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= maxSide) sample *= 2
        val bmp = BitmapFactory.decodeFile(f.path, BitmapFactory.Options().apply { inSampleSize = sample }) ?: return null
        return bmp.asImageBitmap().also { cache.put(name, it) }
    }

    fun delete(context: Context, name: String) {
        cache.remove(name)
        file(context, name).delete()
    }

    fun clearCache() = cache.evictAll()
}
