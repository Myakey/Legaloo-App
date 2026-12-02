package org.ambatujudge.legaloo

import org.ambatujudge.legaloo.data.belongsToAnotherAccount
import org.ambatujudge.legaloo.ui.screens.feedbackWithoutExplanation
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Fixes from the Prompt 10 verification. */
class VerificationFixesTest {
    @Test fun offlineQueueSurvivesReLoginOfTheSameAccount() {
        assertFalse(belongsToAnotherAccount(owner = "budi", userId = "budi")) // token expired, logs in again: keep
        assertFalse(belongsToAnotherAccount(owner = null, userId = "budi")) // nothing recorded yet: keep
        assertTrue(belongsToAnotherAccount(owner = "budi", userId = "siti")) // another account: wipe first
    }

    @Test fun feedbackKeepsOnlyTheVerdictWhenItRepeatsTheExplanation() {
        val explanation = "Aturan dibuat agar kehidupan bersama menjadi aman, tertib, dan adil."
        assertEquals("Benar!", feedbackWithoutExplanation("Benar! $explanation", explanation, correct = true))
        assertEquals("Belum tepat.", feedbackWithoutExplanation("Belum tepat. $explanation", explanation, correct = false))
        // Feedback that is only the explanation still says right or wrong.
        assertEquals("Benar!", feedbackWithoutExplanation(explanation, explanation, correct = true))
        // Different texts: both are kept as they are.
        assertEquals("Hebat sekali!", feedbackWithoutExplanation("Hebat sekali!", explanation, correct = true))
        assertEquals("Hebat sekali!", feedbackWithoutExplanation("Hebat sekali!", null, correct = true))
        assertEquals("Belum tepat.", feedbackWithoutExplanation("", null, correct = false))
    }
}
