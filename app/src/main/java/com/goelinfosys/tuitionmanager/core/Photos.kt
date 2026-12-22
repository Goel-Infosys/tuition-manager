package com.goelinfosys.tuitionmanager.core

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import java.io.File

/**
 * FR-01, FR-61: student photos and the teacher's logo, kept small inside the app (files/photos), never
 * shared. The backup file carries this folder.
 */
object Photos {
    fun dir(c: Context) = File(c.filesDir, "photos").apply { mkdirs() }

    fun file(c: Context, name: String?): File? = name?.let { File(dir(c), it) }?.takeIf { it.exists() }

    const val LOGO = "logo.png"

    /** Copies a picked picture in, scaled down to [maxPx] on its longer side. Returns the file name, or null. */
    fun save(c: Context, source: Uri, name: String, maxPx: Int = 512): String? = runCatching {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        c.contentResolver.openInputStream(source)!!.use { BitmapFactory.decodeStream(it, null, bounds) }
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= maxPx) sample *= 2
        val raw = c.contentResolver.openInputStream(source)!!.use {
            BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
        } ?: return null
        val scale = maxPx.toFloat() / maxOf(raw.width, raw.height)
        val bmp = if (scale < 1f) Bitmap.createScaledBitmap(raw, (raw.width * scale).toInt(), (raw.height * scale).toInt(), true) else raw
        val png = name.endsWith(".png")
        File(dir(c), name).outputStream().use {
            bmp.compress(if (png) Bitmap.CompressFormat.PNG else Bitmap.CompressFormat.JPEG, 85, it)
        }
        name
    }.getOrNull()

    fun delete(c: Context, name: String?) { name?.let { File(dir(c), it).delete() } }
}
