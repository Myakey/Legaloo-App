package org.ambatujudge.legaloo

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.ambatujudge.legaloo.ui.screens.ProfileContent
import org.ambatujudge.legaloo.ui.theme.LegalooTheme
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/** Shows the Profil screen with fake data, so no login or network is needed. */
@RunWith(AndroidJUnit4::class)
class ProfileScreenTest {
    @get:Rule val rule = createComposeRule()

    private fun show(
        photo: ImageBitmap? = null,
        streakDays: Int? = 7,
        points: Int? = 30,
        completedLevels: Int? = 3,
        dailyGoalMinutes: Int? = 10,
        loadError: String? = null,
        onRetry: () -> Unit = {},
    ) {
        rule.setContent {
            LegalooTheme(darkTheme = false) {
                ProfileContent(
                    name = "Budi Santoso", email = "budi@legaloo.id", photo = photo,
                    streakDays = streakDays, points = points, completedLevels = completedLevels, dailyGoalMinutes = dailyGoalMinutes,
                    loadError = loadError, photoBusy = false,
                    onRetry = onRetry, onTakePhoto = {}, onPickPhoto = {}, onRemovePhoto = {}, onLogout = {},
                )
            }
        }
    }

    @Test fun showsNameEmailAndStats() {
        show()
        rule.onNodeWithText("Budi Santoso").assertIsDisplayed()
        rule.onNodeWithText("budi@legaloo.id").assertIsDisplayed()
        rule.onNodeWithText("7").assertIsDisplayed()
        rule.onNodeWithText("30").assertIsDisplayed()
        rule.onNodeWithText("3").assertIsDisplayed()
        rule.onNodeWithText("10 menit per hari").assertIsDisplayed()
    }

    @Test fun photoSheetOffersCameraAndGallery() {
        show()
        rule.onNodeWithContentDescription("Foto profil").performClick()
        rule.onNodeWithText("Ambil foto").assertIsDisplayed()
        rule.onNodeWithText("Pilih dari galeri").assertIsDisplayed()
        rule.onNodeWithText("Hapus foto").assertDoesNotExist()
    }

    @Test fun removeOptionOnlyWithPhoto() {
        show(photo = samplePhoto())
        rule.onNodeWithText("Ganti foto").performClick()
        rule.onNodeWithText("Hapus foto").assertIsDisplayed()
    }

    @Test fun placeholdersAndRetry() {
        var retried = false
        show(streakDays = null, points = null, completedLevels = null, dailyGoalMinutes = null, loadError = "Tidak dapat terhubung ke server.", onRetry = { retried = true })
        rule.onAllNodesWithText("-").assertCountEquals(3)
        rule.onNodeWithText("Tidak dapat terhubung ke server.").assertIsDisplayed()
        rule.onNodeWithText("Coba lagi").performClick()
        assertTrue(retried)
    }

    /**
     * Saves screenshots to the app's files/screenshots folder. Skipped unless run with `-e screenshots true`:
     * adb shell am instrument -w -e screenshots true -e class org.ambatujudge.legaloo.ProfileScreenTest#captureScreens org.ambatujudge.legaloo.test/androidx.test.runner.AndroidJUnitRunner
     */
    @Test fun captureScreens() {
        assumeTrue(InstrumentationRegistry.getArguments().getString("screenshots") == "true")
        var dark by mutableStateOf(false)
        val photo = samplePhoto()
        rule.setContent {
            LegalooTheme(darkTheme = dark) {
                ProfileContent(
                    name = "Budi Santoso", email = "budi@legaloo.id", photo = photo,
                    streakDays = 7, points = 30, completedLevels = 3, dailyGoalMinutes = 10,
                    loadError = null, photoBusy = false,
                    onRetry = {}, onTakePhoto = {}, onPickPhoto = {}, onRemovePhoto = {}, onLogout = {},
                )
            }
        }
        screenshot("profile-light")
        rule.onNodeWithContentDescription("Foto profil").performClick()
        screenshot("sheet-light")
        dark = true
        screenshot("sheet-dark")
        rule.onNodeWithText("BATAL").performClick()
        screenshot("profile-dark")
    }

    private fun screenshot(name: String) {
        rule.waitForIdle()
        Thread.sleep(400) // let the frame reach the screen
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val shot = instrumentation.uiAutomation.takeScreenshot() ?: return
        val dir = File(instrumentation.targetContext.filesDir, "screenshots").apply { mkdirs() }
        File(dir, "$name.png").outputStream().use { shot.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    /** A stand-in profile photo: a face on a blue background. */
    private fun samplePhoto(): ImageBitmap {
        val bitmap = Bitmap.createBitmap(240, 240, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        canvas.drawColor(0xFF7FA6F0.toInt())
        paint.color = 0xFFFAB826.toInt(); canvas.drawCircle(120f, 270f, 115f, paint)
        paint.color = 0xFFF2C29B.toInt(); canvas.drawCircle(120f, 110f, 54f, paint)
        paint.color = 0xFF3B2A20.toInt(); canvas.drawArc(66f, 52f, 174f, 136f, 180f, 180f, true, paint)
        return bitmap.asImageBitmap()
    }
}
