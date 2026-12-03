package com.masud.keyboard.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.core.graphics.scale
import java.io.File
import java.util.UUID

/**
 * Background pictures for themes (FR-43), kept in the app's private `files/backgrounds/`
 * folder. Themes refer to them by file name only.
 */
object BackgroundImages {
    private const val DIR = "backgrounds"
    private const val MAX_WIDTH = 1440

    private fun dir(context: Context) = File(context.filesDir, DIR).apply { mkdirs() }

    fun file(context: Context, name: String) = File(dir(context), name)

    /** Saves an already-cropped picture and returns its file name. */
    fun save(context: Context, bitmap: Bitmap): String {
        val scaled = if (bitmap.width > MAX_WIDTH) {
            bitmap.scale(MAX_WIDTH, bitmap.height * MAX_WIDTH / bitmap.width)
        } else {
            bitmap
        }
        val name = "bg_${UUID.randomUUID()}.jpg"
        file(context, name).outputStream().use { scaled.compress(Bitmap.CompressFormat.JPEG, 90, it) }
        return name
    }

    /** Decodes a saved picture, downsampled to roughly [targetWidth]; null if it is missing. */
    fun load(context: Context, name: String, targetWidth: Int): Bitmap? {
        val file = file(context, name)
        if (!file.isFile) return null
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.path, bounds)
        var sample = 1
        while (targetWidth > 0 && bounds.outWidth / (sample * 2) >= targetWidth) sample *= 2
        return BitmapFactory.decodeFile(file.path, BitmapFactory.Options().apply { inSampleSize = sample })
    }

    /** Deletes pictures no theme refers to any more. */
    fun deleteUnused(context: Context, inUse: Set<String>) {
        dir(context).listFiles().orEmpty().filter { it.name !in inUse }.forEach { it.delete() }
    }
}
