package org.ambatujudge.legaloo.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import androidx.core.content.FileProvider
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream

/**
 * The profile photo. It lives only on this phone, in filesDir/avatar, until the backend can store it.
 *
 * Every photo is turned upright (EXIF orientation) and shrunk to [MAX_PX] once, when it is saved,
 * so showing it later is a plain decode of a small JPEG. Call [init] once at startup.
 */
object AvatarStore {
    const val MAX_PX = 512
    private const val DIR = "avatar" // must match res/xml/file_paths.xml
    private const val PHOTO = "photo.jpg"
    private const val CAPTURE = "capture.jpg"

    private var appContext: Context? = null

    fun init(context: Context) {
        if (appContext == null) appContext = context.applicationContext
    }

    private fun dir(): File? = appContext?.let { File(it.filesDir, DIR).apply { mkdirs() } }
    private fun photoFile(): File? = dir()?.let { File(it, PHOTO) }
    private fun captureFile(): File? = dir()?.let { File(it, CAPTURE) }

    /** Where the camera app writes a new shot, shared through the app's FileProvider. */
    fun captureUri(): Uri? {
        val context = appContext ?: return null
        val file = captureFile() ?: return null
        return FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    }

    /** The saved photo, or null when there is none. */
    fun load(): Bitmap? = photoFile()?.takeIf { it.exists() }?.let { BitmapFactory.decodeFile(it.path) }

    /** Makes the camera's shot the photo. Returns false, keeping the current photo, if there is no readable shot. */
    fun saveCapture(): Boolean {
        val capture = captureFile() ?: return false
        return try {
            save { FileInputStream(capture) }
        } finally {
            capture.delete()
        }
    }

    /** Throws away an unfinished camera shot (the student backed out of the camera). */
    fun discardCapture() {
        captureFile()?.delete()
    }

    /** Makes a picked image the photo. Returns false, keeping the current photo, if it can't be read. */
    fun saveFrom(uri: Uri): Boolean {
        val resolver = appContext?.contentResolver ?: return false
        return save { resolver.openInputStream(uri) }
    }

    fun delete() {
        photoFile()?.delete()
        captureFile()?.delete()
    }

    private fun save(open: () -> InputStream?): Boolean = try {
        val target = photoFile()
        val bitmap = decodeUpright(open)
        if (target == null || bitmap == null) {
            false
        } else {
            // Write next to the photo, then swap, so a failed write never leaves a broken photo behind.
            val temp = File(target.parentFile, "$PHOTO.tmp")
            val written = FileOutputStream(temp).use { bitmap.compress(Bitmap.CompressFormat.JPEG, 90, it) }
            if (written) temp.renameTo(target) else temp.delete().let { false }
        }
    } catch (e: Exception) {
        false
    }

    /** Decodes at no more than about twice [MAX_PX], then applies the EXIF rotation and scales down to [MAX_PX]. */
    private fun decodeUpright(open: () -> InputStream?): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        (open() ?: return null).use { BitmapFactory.decodeStream(it, null, bounds) }
        val longest = maxOf(bounds.outWidth, bounds.outHeight)
        if (longest <= 0) return null

        var sample = 1
        while (longest / (sample * 2) >= MAX_PX) sample *= 2
        val options = BitmapFactory.Options().apply { inSampleSize = sample }
        val decoded = (open() ?: return null).use { BitmapFactory.decodeStream(it, null, options) } ?: return null

        val degrees = runCatching { (open() ?: return@runCatching 0).use(::exifDegrees) }.getOrDefault(0)
        val scale = minOf(1f, MAX_PX.toFloat() / maxOf(decoded.width, decoded.height))
        if (degrees == 0 && scale == 1f) return decoded
        val matrix = Matrix().apply {
            postScale(scale, scale)
            postRotate(degrees.toFloat())
        }
        return Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, matrix, true)
    }

    private fun exifDegrees(stream: InputStream): Int =
        when (ExifInterface(stream).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
            ExifInterface.ORIENTATION_ROTATE_90 -> 90
            ExifInterface.ORIENTATION_ROTATE_180 -> 180
            ExifInterface.ORIENTATION_ROTATE_270 -> 270
            else -> 0
        }
}
