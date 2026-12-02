package org.ambatujudge.legaloo.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Icon
import androidx.compose.ui.Alignment
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.ambatujudge.legaloo.data.EducationLevel
import org.ambatujudge.legaloo.data.SessionStore
import org.ambatujudge.legaloo.data.AuthRepository
import org.ambatujudge.legaloo.data.LegalooRepository
import androidx.compose.runtime.produceState
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import org.ambatujudge.legaloo.ui.components.LegalooButton
import org.ambatujudge.legaloo.ui.components.LegalooCard

@Composable
fun ProfileScreen(onLogout: () -> Unit, modifier: Modifier = Modifier) {
    val name = remember { SessionStore.userName }
    val email = remember { SessionStore.userEmail }
    val educationLevel = remember { SessionStore.educationLevel }
    var confirming by remember { mutableStateOf(false) }
    var loggingOut by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    // Results played offline and not sent yet: logging out tries to send them, and warns they may be lost.
    val pending by produceState(0, confirming) { value = LegalooRepository.pendingCount() }

    Column(modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).padding(horizontal = 28.dp)) {
        Spacer(Modifier.height(16.dp))
        Text("Profil", style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.onBackground)
        Spacer(Modifier.height(24.dp))
        LegalooCard {
            Text("AKUN", style = MaterialTheme.typography.labelMedium.copy(letterSpacing = 1.5.sp), color = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.height(8.dp))
            Text(name ?: "-", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (email != null) {
                Text(email, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        if (educationLevel != null) {
            Spacer(Modifier.height(16.dp))
            EducationLevelCard(educationLevel)
        }
        Spacer(Modifier.height(24.dp))
        LegalooButton(
            text = "KELUAR",
            onClick = { confirming = true },
            containerColor = MaterialTheme.colorScheme.surface,
            edgeColor = MaterialTheme.colorScheme.outline,
            contentColor = MaterialTheme.colorScheme.error,
            borderColor = MaterialTheme.colorScheme.outline,
            fontSize = 17.sp,
        )
    }

    if (confirming) {
        AlertDialog(
            onDismissRequest = { if (!loggingOut) confirming = false },
            title = { Text("Keluar dari akun?") },
            text = {
                Text(
                    if (pending > 0) "Ada $pending hasil belajar yang belum terkirim. Kami coba kirim dulu; kalau kamu sedang offline, hasil itu akan hilang.\n\nKamu perlu masuk lagi untuk melanjutkan belajar."
                    else "Kamu perlu masuk lagi untuk melanjutkan belajar.",
                )
            },
            confirmButton = {
                TextButton(enabled = !loggingOut, onClick = {
                    loggingOut = true
                    scope.launch {
                        AuthRepository.logout()
                        confirming = false
                        onLogout()
                    }
                }) {
                    Text(if (loggingOut) "Mengirim…" else "Keluar", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { TextButton(onClick = { confirming = false }) { Text("Batal") } },
        )
    }
}

/** The account's jenjang: fixed since registration, so it is shown with a lock and no action. */
@Composable
private fun EducationLevelCard(level: EducationLevel) {
    LegalooCard {
        Text("JENJANG PENDIDIKAN", style = MaterialTheme.typography.labelMedium.copy(letterSpacing = 1.5.sp), color = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                level.name,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.background(MaterialTheme.colorScheme.primary, MaterialTheme.shapes.small).padding(horizontal = 10.dp, vertical = 4.dp),
            )
            Spacer(Modifier.width(10.dp))
            Text(level.label, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
            Icon(Icons.Filled.Lock, contentDescription = "Terkunci", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
        }
        Spacer(Modifier.height(8.dp))
        Text("Dipilih saat pendaftaran dan tidak dapat diubah.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
