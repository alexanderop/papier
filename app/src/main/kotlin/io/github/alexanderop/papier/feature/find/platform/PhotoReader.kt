package io.github.alexanderop.papier.feature.find.platform

import android.content.Context
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.util.Log
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import io.github.alexanderop.papier.app.elm.CaptureFor
import io.github.alexanderop.papier.app.elm.Msg
import io.github.alexanderop.papier.feature.find.PhotoLine
import java.util.concurrent.Executors

/**
 * What becomes of a photo: a cover is copied to the covers, everything else is read with ML Kit's text recognition,
 * bundled in the app. It runs on the phone, without a download or a network, and the photo is not kept. Which words
 * matter is decided by `coverQuery` and `quoteText`.
 */
object PhotoReader {
    private const val TAG = "PapierFind"

    /** Letters of a full page stay readable, and a 12-megapixel photo is not held in memory whole. */
    private const val MAX_SIDE = 2560

    private val work = Executors.newSingleThreadExecutor()
    private val main = Handler(Looper.getMainLooper())
    private val recognizer by lazy { TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS) }

    fun read(context: Context, purpose: CaptureFor, uri: Uri, dispatch: (Msg) -> Unit) {
        val files = CoverFiles(context.applicationContext)
        fun answer(msg: Msg) { main.post { dispatch(msg) } }
        work.execute {
            // A picked file can be anything, and a broken one must not take the app down.
            try {
                if (purpose is CaptureFor.Cover) {
                    files.savePhoto(purpose.photo, uri)
                    answer(Msg.Find.PhotoSaved(purpose.book, purpose.photo))
                    return@execute
                }
                val bitmap = files.decode(uri, MAX_SIDE)
                recognizer.process(InputImage.fromBitmap(bitmap, 0)).addOnCompleteListener(work) { task ->
                    bitmap.recycle()
                    val text = if (task.isSuccessful) task.result else null
                    if (text == null) Log.w(TAG, "the photo could not be read", task.exception)
                    answer(
                        if (text == null) Msg.Find.CaptureFailed
                        else Msg.Find.TextRead(purpose, text.textBlocks.flatMap { block -> block.lines.mapNotNull { line -> line.boundingBox?.let { PhotoLine(line.text, it.height(), it.top) } } }),
                    )
                }
            } catch (error: Exception) {
                Log.w(TAG, "the photo could not be opened", error)
                answer(Msg.Find.CaptureFailed)
            }
        }
    }
}
