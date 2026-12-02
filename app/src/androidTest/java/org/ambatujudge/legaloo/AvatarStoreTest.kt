package org.ambatujudge.legaloo

import android.graphics.Bitmap
import android.graphics.Color
import android.media.ExifInterface
import android.net.Uri
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.ambatujudge.legaloo.data.AvatarStore
import org.ambatujudge.legaloo.data.SessionStore
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/** Runs on a device: the photo store needs Android's image decoder and files. */
@RunWith(AndroidJUnit4::class)
class AvatarStoreTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    @Before fun setUp() {
        AvatarStore.init(context)
        AvatarStore.delete()
    }

    @After fun tearDown() {
        AvatarStore.delete()
    }

    /** A [width] x [height] JPEG in the cache folder, tagged with an EXIF orientation like a phone camera would. */
    private fun jpeg(width: Int, height: Int, orientation: Int = ExifInterface.ORIENTATION_NORMAL): Uri {
        val file = File(context.cacheDir, "test-$width-$height-$orientation.jpg")
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.rgb(31, 79, 163)) }
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 90, it) }
        ExifInterface(file.path).apply {
            setAttribute(ExifInterface.TAG_ORIENTATION, orientation.toString())
            saveAttributes()
        }
        return Uri.fromFile(file)
    }

    @Test fun savesUprightAndSmall() {
        // A landscape shot taken with the phone held upright: stored 1200x800 with "rotate 90".
        assertTrue(AvatarStore.saveFrom(jpeg(1200, 800, ExifInterface.ORIENTATION_ROTATE_90)))
        val photo = AvatarStore.load()
        assertNotNull(photo)
        assertEquals(AvatarStore.MAX_PX, photo!!.height)
        assertTrue("expected portrait, got ${photo.width}x${photo.height}", photo.width < photo.height)
    }

    @Test fun smallPhotoKeepsItsSize() {
        assertTrue(AvatarStore.saveFrom(jpeg(300, 200)))
        val photo = AvatarStore.load()!!
        assertEquals(300, photo.width)
        assertEquals(200, photo.height)
    }

    @Test fun failedSaveKeepsOldPhoto() {
        assertTrue(AvatarStore.saveFrom(jpeg(300, 200)))

        val notAnImage = File(context.cacheDir, "not-an-image.jpg").apply { writeText("bukan foto") }
        assertFalse(AvatarStore.saveFrom(Uri.fromFile(notAnImage)))
        assertFalse("no camera shot was taken", AvatarStore.saveCapture())
        AvatarStore.discardCapture()

        assertEquals(300, AvatarStore.load()?.width)
    }

    @Test fun cameraWritesThroughTheFileProvider() {
        // getUriForFile throws if the manifest provider or res/xml/file_paths.xml don't match AvatarStore.
        val uri = AvatarStore.captureUri()
        assertNotNull(uri)
        assertEquals("content", uri!!.scheme)
        assertEquals("${context.packageName}.fileprovider", uri.authority)
        assertTrue("unexpected path ${uri.path}", uri.path!!.startsWith("/avatar/"))
    }

    @Test fun sessionClearDeletesPhoto() {
        assertTrue(AvatarStore.saveFrom(jpeg(300, 200)))
        SessionStore.init(context)
        SessionStore.clear()
        assertNull(AvatarStore.load())
    }
}
