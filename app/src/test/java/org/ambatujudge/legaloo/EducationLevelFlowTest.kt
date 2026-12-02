package org.ambatujudge.legaloo

import org.ambatujudge.legaloo.data.EducationLevel
import org.ambatujudge.legaloo.data.SessionStore
import org.ambatujudge.legaloo.data.remote.ApiException
import org.ambatujudge.legaloo.navigation.Routes
import org.ambatujudge.legaloo.ui.components.displayCode
import org.ambatujudge.legaloo.ui.components.gradeRange
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EducationLevelFlowTest {
    @Test fun loggedInUserWithoutJenjangStartsOnJenjangScreen() {
        assertEquals(Routes.EDUCATION_LEVEL, Routes.appStart(needsEducationLevel = true))
        assertEquals(Routes.HOME, Routes.appStart(needsEducationLevel = false))
        assertTrue(Routes.EDUCATION_LEVEL in Routes.FULL_SCREEN_ROUTES)
        assertFalse(Routes.HOME in Routes.FULL_SCREEN_ROUTES)
    }

    @Test fun onlyA409OnEducationLevelMeansNoJenjang() {
        assertTrue(SessionStore.handleMissingEducationLevel(ApiException(409, "Pilih jenjang dulu", "educationLevel")))
        assertFalse(SessionStore.handleMissingEducationLevel(ApiException(409, "Email sudah terdaftar", "email")))
        assertFalse(SessionStore.handleMissingEducationLevel(ApiException(422, "Jenjang tidak valid", "educationLevel")))
        assertFalse(SessionStore.handleMissingEducationLevel(ApiException(0, "offline")))
    }

    @Test fun cardLabels() {
        assertEquals("SMA/SMK", EducationLevel.SMA.displayCode)
        assertEquals("SD", EducationLevel.SD.displayCode)
        assertEquals("Kelas 7–9", EducationLevel.SMP.gradeRange)
    }
}
