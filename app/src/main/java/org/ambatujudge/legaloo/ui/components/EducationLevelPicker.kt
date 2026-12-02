package org.ambatujudge.legaloo.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.ambatujudge.legaloo.data.EducationLevel
import org.ambatujudge.legaloo.ui.theme.LegalooTheme

/** Code shown on the cards: SMA also covers SMK. */
val EducationLevel.displayCode: String get() = if (this == EducationLevel.SMA) "SMA/SMK" else name

val EducationLevel.gradeRange: String get() = when (this) {
    EducationLevel.SD -> "Kelas 1–6"
    EducationLevel.SMP -> "Kelas 7–9"
    EducationLevel.SMA -> "Kelas 10–12"
}

/** Three cards, one per jenjang. The selected one gets a primary border and a check; [error] shows below. */
@Composable
fun EducationLevelPicker(
    selected: EducationLevel?,
    onSelect: (EducationLevel) -> Unit,
    modifier: Modifier = Modifier,
    error: String? = null,
    enabled: Boolean = true,
) {
    Column(modifier.fillMaxWidth()) {
        Text("Jenjang pendidikan", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onBackground)
        Spacer(Modifier.height(8.dp))
        Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            EducationLevel.entries.forEach { level ->
                EducationLevelCard(level, isSelected = level == selected, hasError = error != null, enabled = enabled, onClick = { onSelect(level) })
            }
        }
        if (error != null) {
            Spacer(Modifier.height(6.dp))
            Text(error, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
        }
    }
}

@Composable
private fun EducationLevelCard(level: EducationLevel, isSelected: Boolean, hasError: Boolean, enabled: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val shape = MaterialTheme.shapes.large
    val border = when {
        isSelected -> colors.primary
        hasError -> colors.error
        else -> colors.outline
    }
    val press = rememberPressState(maxDepth = 4.dp)
    Box(
        Modifier.fillMaxWidth().background(border, shape).clip(shape)
            .semantics { selected = isSelected; role = Role.RadioButton }
            .pressClickable(press) { if (enabled) onClick() },
    ) {
        Row(
            Modifier.pressOffset(press).fillMaxWidth().padding(bottom = 4.dp)
                .background(if (isSelected) colors.primary.copy(alpha = 0.08f).compositeOver(colors.surface) else colors.surface, shape)
                .border(2.dp, border, shape)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier.width(76.dp).background(if (isSelected) colors.primary else colors.surfaceVariant, MaterialTheme.shapes.medium).padding(vertical = 8.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    level.displayCode,
                    style = MaterialTheme.typography.titleSmall,
                    color = if (isSelected) colors.onPrimary else colors.onSurface,
                )
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(level.label, style = MaterialTheme.typography.titleSmall, color = colors.onSurface)
                Text(level.gradeRange, style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
            }
            if (isSelected) {
                Spacer(Modifier.width(8.dp))
                Icon(Icons.Filled.CheckCircle, contentDescription = "Terpilih", tint = colors.primary, modifier = Modifier.size(26.dp))
            }
        }
    }
}

/**
 * Last check before the jenjang is fixed (planning 5.3). Confirming calls the API;
 * "Periksa lagi" only closes the dialog. [confirmText] is "Ya, simpan" on the screen for older accounts.
 */
@Composable
fun EducationLevelConfirmDialog(
    level: EducationLevel,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    confirmText: String = "Ya, buat akun",
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Yakin dengan jenjang ${level.name}?") },
        text = {
            Text(buildAnnotatedString {
                append("Materi kursusmu akan disesuaikan untuk jenjang ${level.label}.\n\nJenjang pendidikan ")
                withStyle(SpanStyle(fontWeight = FontWeight.ExtraBold)) { append("TIDAK DAPAT DIUBAH") }
                append(" setelah akun dibuat.")
            })
        },
        confirmButton = { TextButton(onClick = onConfirm) { Text(confirmText, fontSize = 15.sp) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Periksa lagi", fontSize = 15.sp) } },
    )
}

@Preview(showBackground = true, widthDp = 395)
@Composable
private fun EducationLevelPickerPreview() {
    LegalooTheme { Column(Modifier.padding(24.dp)) { EducationLevelPicker(selected = EducationLevel.SMP, onSelect = {}) } }
}

@Preview(showBackground = true, widthDp = 395)
@Composable
private fun EducationLevelPickerErrorPreview() {
    LegalooTheme { Column(Modifier.padding(24.dp)) { EducationLevelPicker(selected = null, onSelect = {}, error = "Pilih jenjang pendidikanmu") } }
}

@Preview(showBackground = true, widthDp = 395, heightDp = 400)
@Composable
private fun EducationLevelConfirmDialogPreview() {
    LegalooTheme { EducationLevelConfirmDialog(level = EducationLevel.SMP, onConfirm = {}, onDismiss = {}) }
}
