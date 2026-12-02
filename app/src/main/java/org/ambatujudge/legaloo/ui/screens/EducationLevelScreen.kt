package org.ambatujudge.legaloo.ui.screens

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.ambatujudge.legaloo.ui.components.AuthLayout
import org.ambatujudge.legaloo.ui.components.EducationLevelConfirmDialog
import org.ambatujudge.legaloo.ui.components.EducationLevelPicker
import org.ambatujudge.legaloo.ui.components.LegalooButton
import org.ambatujudge.legaloo.ui.components.LoadStatus
import org.ambatujudge.legaloo.ui.theme.LegalooTheme
import org.ambatujudge.legaloo.viewmodel.EducationLevelViewModel

/**
 * Pick a jenjang for an account made before jenjang existed. It is the only screen on the back stack,
 * so the system back button closes the app: it can't be skipped.
 */
@Composable
fun EducationLevelScreen(viewModel: EducationLevelViewModel, onDone: () -> Unit, modifier: Modifier = Modifier) {
    val state by viewModel.state.collectAsState()
    LaunchedEffect(state.done) { if (state.done) onDone() }

    if (state.isChecking || state.checkError != null || state.done) {
        LoadStatus(error = state.checkError, onRetry = viewModel::check, modifier = modifier)
        return
    }

    AuthLayout(modifier = modifier, bottom = {
        LegalooButton(text = "SIMPAN", onClick = viewModel::save, fontSize = 17.sp, loading = state.isSaving)
    }) {
        Text("Kamu belajar di jenjang apa?", style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.onBackground)
        Spacer(Modifier.height(6.dp))
        Text("Materi kursus akan disesuaikan dengan jenjangmu.", style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(20.dp))
        EducationLevelPicker(selected = state.selected, onSelect = viewModel::select, error = state.error, enabled = !state.isSaving)
        Spacer(Modifier.height(8.dp))
        Text("⚠ Jenjang tidak dapat diubah setelah disimpan.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }

    val level = state.selected
    if (state.confirming && level != null) {
        EducationLevelConfirmDialog(level = level, onConfirm = viewModel::confirm, onDismiss = viewModel::dismissConfirm, confirmText = "Ya, simpan")
    }
}

@Preview(showBackground = true, widthDp = 395, heightDp = 850)
@Composable
// Preview only: it never runs in the app, so constructing the ViewModel here is fine.
@android.annotation.SuppressLint("ViewModelConstructorInComposable")
private fun EducationLevelScreenPreview() {
    LegalooTheme { EducationLevelScreen(viewModel = EducationLevelViewModel(), onDone = {}) }
}
