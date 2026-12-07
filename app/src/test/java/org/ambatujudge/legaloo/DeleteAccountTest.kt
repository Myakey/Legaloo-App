package org.ambatujudge.legaloo

import org.ambatujudge.legaloo.data.DeleteAccountRequest
import org.ambatujudge.legaloo.data.remote.ApiClient
import org.ambatujudge.legaloo.data.remote.ApiException
import org.ambatujudge.legaloo.viewmodel.DELETE_NEEDS_CONNECTION
import org.ambatujudge.legaloo.viewmodel.DeleteAccountUiState
import org.ambatujudge.legaloo.viewmodel.withError
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DeleteAccountTest {
    private val deleting = DeleteAccountUiState(open = true, password = "rahasia123", isDeleting = true)

    @Test fun bodyIsJustThePassword() {
        assertEquals("""{"password":"rahasia123"}""", ApiClient.json.encodeToString(DeleteAccountRequest.serializer(), DeleteAccountRequest("rahasia123")))
    }

    @Test fun buttonNeedsAPasswordAndOnlyOneRequest() {
        assertFalse(DeleteAccountUiState(open = true).canSubmit)
        assertTrue(DeleteAccountUiState(open = true, password = "x").canSubmit)
        assertFalse(deleting.canSubmit)
    }

    @Test fun offlineIsAFormErrorAndNothingIsQueued() {
        val s = deleting.withError(ApiException(0, "Tidak dapat terhubung ke server. Periksa koneksi internetmu."))
        assertEquals(DELETE_NEEDS_CONNECTION, s.formError)
        assertNull(s.passwordError)
        assertFalse(s.isDeleting)
        assertTrue(s.open)
    }

    @Test fun wrongOrMissingPasswordGoesUnderTheField() {
        val wrong = deleting.withError(ApiException(403, "Kata sandi salah", "password"))
        assertEquals("Kata sandi salah", wrong.passwordError)
        assertNull(wrong.formError)
        assertTrue(wrong.open)
        assertEquals("Kata sandi wajib diisi", deleting.withError(ApiException(422, "Kata sandi wajib diisi", "password")).passwordError)
    }

    @Test fun lastAdminIsAFormError() {
        val s = deleting.withError(ApiException(409, "Akun admin terakhir tidak bisa dihapus"))
        assertEquals("Akun admin terakhir tidak bisa dihapus", s.formError)
        assertNull(s.passwordError)
    }
}
