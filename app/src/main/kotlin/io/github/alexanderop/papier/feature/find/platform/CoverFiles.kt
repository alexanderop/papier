package io.github.alexanderop.papier.feature.find.platform

import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import io.github.alexanderop.papier.core.PHOTO_PREFIX
import io.github.alexanderop.papier.core.coverKey
import java.io.File
import java.io.IOException

/**
 * The pictures on the phone: covers of the library in `files/covers`, small ones of search results in the cache, which
 * the system may empty. Both are named by [coverKey].
 */
class CoverFiles(context: Context) {
    private val kept = File(context.filesDir, "covers")
    private val passing = File(context.cacheDir, "covers")
    private val resolver = context.contentResolver

    fun keys(): Set<String> = (kept.list().orEmpty().toList() + passing.list().orEmpty()).filterNot { it.endsWith(TEMP) }.toSet()

    fun save(url: String, bytes: ByteArray, passing: Boolean) = write(if (passing) this.passing else kept, coverKey(url)) { it.writeBytes(bytes) }

    /** Copies the photo at [uri], small enough to load fast and sharp enough for a full page. */
    fun savePhoto(photo: String, uri: Uri) {
        val bitmap = decode(uri, MAX_SIDE)
        try {
            write(kept, coverKey(PHOTO_PREFIX + photo)) { file -> file.outputStream().use { check(bitmap.compress(Bitmap.CompressFormat.JPEG, QUALITY, it)) } }
        } finally {
            bitmap.recycle()
        }
    }

    fun decode(uri: Uri, longest: Int): Bitmap = ImageDecoder.decodeBitmap(ImageDecoder.createSource(resolver, uri)) { decoder, info, _ ->
        decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        val side = maxOf(info.size.width, info.size.height)
        if (side > longest) decoder.setTargetSize((info.size.width * longest / side).coerceAtLeast(1), (info.size.height * longest / side).coerceAtLeast(1))
    }

    /** Whole or not at all: a half-written picture would be drawn half, forever. */
    private fun write(directory: File, key: String, fill: (File) -> Unit) {
        directory.mkdirs()
        val temp = File(directory, key + TEMP)
        try {
            fill(temp)
            if (!temp.renameTo(File(directory, key))) throw IOException("Cannot place $key")
        } finally {
            temp.delete()
        }
    }

    /** Deletes every kept picture not in [keys]. */
    fun keep(keys: Set<String>) {
        kept.listFiles().orEmpty().filter { it.name !in keys }.forEach { it.delete() }
    }

    companion object {
        private const val TEMP = ".tmp"
        private const val MAX_SIDE = 1000
        private const val QUALITY = 88
    }
}
