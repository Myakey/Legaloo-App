package org.ambatujudge.legaloo.ui.screens

import android.content.ActivityNotFoundException
import android.content.res.Configuration
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.material.icons.filled.Lock
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.ambatujudge.legaloo.data.EducationLevel
import org.ambatujudge.legaloo.data.Points
import org.ambatujudge.legaloo.data.SessionStore
import org.ambatujudge.legaloo.data.AuthRepository
import org.ambatujudge.legaloo.data.LegalooRepository
import androidx.compose.runtime.produceState
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import org.ambatujudge.legaloo.ui.components.LegalooButton
import org.ambatujudge.legaloo.ui.components.LegalooCard
import org.ambatujudge.legaloo.ui.theme.LegalooTheme
import org.ambatujudge.legaloo.viewmodel.ProfileViewModel
import org.ambatujudge.legaloo.viewmodel.initialsOf

@Composable
fun ProfileScreen(viewModel: ProfileViewModel, onLogout: () -> Unit, modifier: Modifier = Modifier) {
    val progress by viewModel.progress.collectAsState()
    val courses by viewModel.courses.collectAsState()
    val state by viewModel.state.collectAsState()
    val email = remember { SessionStore.userEmail }
    val educationLevel = remember { SessionStore.educationLevel }
    val photo = remember(state.photo) { state.photo?.asImageBitmap() }
    val snackbarHostState = remember { SnackbarHostState() }
    var loggingOut by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    // Results played offline and not sent yet: logging out tries to send them, and the dialog warns they may be lost.
    val pending by produceState(0) { value = LegalooRepository.pendingCount() }

    // TakePicture needs no CAMERA permission as long as the manifest doesn't declare it.
    val takePicture = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture(), viewModel::onCameraResult)
    // The system photo picker needs no storage permission.
    val pickPhoto = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) viewModel.onPhotoPicked(uri)
    }

    LaunchedEffect(state.message) {
        val message = state.message ?: return@LaunchedEffect
        snackbarHostState.currentSnackbarData?.dismiss()
        snackbarHostState.showSnackbar(message)
        viewModel.onMessageShown()
    }

    val loaded = progress != null && courses.isNotEmpty()
    ProfileContent(
        name = progress?.userName ?: SessionStore.userName,
        email = email,
        photo = photo,
        streakDays = progress?.streakCount,
        points = if (courses.isEmpty()) null else Points.total(courses),
        completedLevels = if (courses.isEmpty()) null else Points.completedLevels(courses),
        dailyGoalMinutes = progress?.dailyGoalMinutes,
        loadError = if (loaded) null else state.loadError,
        photoBusy = state.photoBusy,
        onRetry = viewModel::refresh,
        onTakePhoto = {
            val uri = viewModel.captureUri()
            if (uri != null) {
                try {
                    takePicture.launch(uri)
                } catch (e: ActivityNotFoundException) {
                    viewModel.onAppMissing(camera = true)
                }
            }
        },
        onPickPhoto = {
            try {
                pickPhoto.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            } catch (e: ActivityNotFoundException) {
                viewModel.onAppMissing(camera = false)
            }
        },
        onRemovePhoto = viewModel::removePhoto,
        educationLevel = educationLevel,
        pendingResults = pending,
        loggingOut = loggingOut,
        // Sends waiting offline results first, then removes this account's data (see AuthRepository.logout).
        onLogout = {
            if (!loggingOut) {
                loggingOut = true
                scope.launch { AuthRepository.logout(); onLogout() }
            }
        },
        snackbarHostState = snackbarHostState,
        modifier = modifier,
    )
}

/** The Profil screen without its ViewModel, so previews and tests can show it with any data. Null numbers show as "-". */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProfileContent(
    name: String?,
    email: String?,
    photo: ImageBitmap?,
    streakDays: Int?,
    points: Int?,
    completedLevels: Int?,
    dailyGoalMinutes: Int?,
    loadError: String?,
    photoBusy: Boolean,
    onRetry: () -> Unit,
    onTakePhoto: () -> Unit,
    onPickPhoto: () -> Unit,
    onRemovePhoto: () -> Unit,
    onLogout: () -> Unit,
    modifier: Modifier = Modifier,
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
    /** Shown as the JENJANG PENDIDIKAN card between the account and the stats; hidden when null. */
    educationLevel: EducationLevel? = null,
    /** Offline results not sent yet: the logout dialog warns about them. */
    pendingResults: Int = 0,
    /** Logout is sending those results: the dialog stays open and shows "Mengirim…". */
    loggingOut: Boolean = false,
) {
    var choosing by rememberSaveable { mutableStateOf(false) }
    var confirming by rememberSaveable { mutableStateOf(false) }
    val colors = MaterialTheme.colorScheme

    Box(modifier.fillMaxSize().background(colors.background)) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 28.dp)) {
            Spacer(Modifier.height(16.dp))
            Text("Profil", style = MaterialTheme.typography.headlineMedium, color = colors.onBackground)
            Spacer(Modifier.height(20.dp))
            ProfilePhoto(photo = photo, name = name, busy = photoBusy, onClick = { choosing = true }, modifier = Modifier.align(Alignment.CenterHorizontally))
            Spacer(Modifier.height(6.dp))
            Text(
                "Ganti foto",
                style = MaterialTheme.typography.labelLarge,
                color = colors.primary,
                modifier = Modifier.align(Alignment.CenterHorizontally).clip(MaterialTheme.shapes.small).clickable { choosing = true }.padding(horizontal = 10.dp, vertical = 4.dp),
            )
            Spacer(Modifier.height(8.dp))
            Text(name ?: "-", style = MaterialTheme.typography.titleLarge, color = colors.onBackground, textAlign = TextAlign.Center, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.fillMaxWidth())
            if (email != null) {
                Text(email, style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant, textAlign = TextAlign.Center, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.fillMaxWidth())
            }
            if (educationLevel != null) {
                Spacer(Modifier.height(16.dp))
                EducationLevelCard(educationLevel)
            }
            Spacer(Modifier.height(20.dp))
            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                StatCard(Icons.Filled.LocalFireDepartment, colors.secondary, streakDays, "hari streak", Modifier.weight(1f).fillMaxHeight())
                StatCard(Icons.Filled.Star, colors.secondary, points, "poin", Modifier.weight(1f).fillMaxHeight())
                StatCard(Icons.Filled.CheckCircle, colors.primary, completedLevels, "level selesai", Modifier.weight(1f).fillMaxHeight())
            }
            if (loadError != null) {
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(loadError, style = MaterialTheme.typography.bodyMedium, color = colors.error, modifier = Modifier.weight(1f))
                    TextButton(onClick = onRetry) { Text("Coba lagi", style = MaterialTheme.typography.labelLarge) }
                }
            }
            if (dailyGoalMinutes != null) {
                Spacer(Modifier.height(12.dp))
                LegalooCard {
                    Text("TARGET HARIAN", style = MaterialTheme.typography.labelMedium.copy(letterSpacing = 1.5.sp), color = colors.primary)
                    Spacer(Modifier.height(4.dp))
                    Text("$dailyGoalMinutes menit per hari", style = MaterialTheme.typography.titleMedium, color = colors.onSurface)
                }
            }
            Spacer(Modifier.height(20.dp))
            LegalooButton(
                text = "KELUAR",
                onClick = { confirming = true },
                containerColor = colors.surface,
                edgeColor = colors.outline,
                contentColor = colors.error,
                borderColor = colors.outline,
                fontSize = 17.sp,
            )
            Spacer(Modifier.height(24.dp))
        }
        SnackbarHost(snackbarHostState, Modifier.align(Alignment.BottomCenter).padding(16.dp)) { data ->
            Snackbar(shape = MaterialTheme.shapes.large, containerColor = colors.onSurface, contentColor = colors.surface) {
                Text(data.visuals.message, style = MaterialTheme.typography.titleMedium.copy(fontSize = 15.sp))
            }
        }
    }

    if (choosing) {
        ModalBottomSheet(onDismissRequest = { choosing = false }, containerColor = colors.surface) {
            PhotoSheet(
                hasPhoto = photo != null,
                onTakePhoto = { choosing = false; onTakePhoto() },
                onPickPhoto = { choosing = false; onPickPhoto() },
                onRemovePhoto = { choosing = false; onRemovePhoto() },
                onCancel = { choosing = false },
            )
        }
    }

    if (confirming) {
        AlertDialog(
            onDismissRequest = { if (!loggingOut) confirming = false },
            title = { Text("Keluar dari akun?") },
            text = {
                Text(
                    if (pendingResults > 0) "Ada $pendingResults hasil belajar yang belum terkirim. Kami coba kirim dulu; kalau kamu sedang offline, hasil itu akan hilang.\n\nKamu perlu masuk lagi untuk melanjutkan belajar."
                    else "Kamu perlu masuk lagi untuk melanjutkan belajar.",
                )
            },
            confirmButton = {
                TextButton(enabled = !loggingOut, onClick = onLogout) {
                    Text(if (loggingOut) "Mengirim…" else "Keluar", color = colors.error)
                }
            },
            dismissButton = { TextButton(onClick = { confirming = false }) { Text("Batal") } },
        )
    }
}

@Composable
private fun ProfilePhoto(photo: ImageBitmap?, name: String?, busy: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    Box(
        modifier.size(116.dp)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClickLabel = "Ganti foto", onClick = onClick)
            .semantics { contentDescription = "Foto profil" },
    ) {
        Box(
            Modifier.size(112.dp).align(Alignment.Center).clip(CircleShape).background(colors.primaryContainer).border(4.dp, colors.secondary, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            if (photo != null) {
                Image(photo, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            } else {
                Text(initialsOf(name), style = MaterialTheme.typography.headlineMedium, color = colors.primary)
            }
            if (busy) {
                Box(Modifier.fillMaxSize().background(colors.surface.copy(alpha = 0.6f)), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = colors.primary, strokeWidth = 3.dp, modifier = Modifier.size(32.dp))
                }
            }
        }
        Box(
            Modifier.align(Alignment.BottomEnd).size(40.dp).background(colors.secondary, CircleShape).border(3.dp, colors.background, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Outlined.PhotoCamera, contentDescription = null, tint = colors.onSecondary, modifier = Modifier.size(20.dp))
        }
    }
}

@Composable
private fun StatCard(icon: ImageVector, tint: Color, value: Int?, label: String, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    val shape = MaterialTheme.shapes.large
    Box(modifier.background(colors.outline, shape)) {
        Column(
            Modifier.fillMaxSize().padding(bottom = 4.dp).background(colors.surface, shape).border(2.dp, colors.outline, shape).padding(horizontal = 6.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(26.dp))
            Spacer(Modifier.height(2.dp))
            Text(value?.toString() ?: "-", style = MaterialTheme.typography.titleLarge, color = colors.onSurface)
            Text(label, style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant, textAlign = TextAlign.Center)
        }
    }
}

@Composable
private fun PhotoSheet(hasPhoto: Boolean, onTakePhoto: () -> Unit, onPickPhoto: () -> Unit, onRemovePhoto: () -> Unit, onCancel: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp).padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Ganti foto profil", style = MaterialTheme.typography.titleLarge, color = colors.onSurface)
        Text("Foto hanya disimpan di HP ini.", style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
        SheetOption(Icons.Outlined.PhotoCamera, "Ambil foto", "Buka kamera HP", onClick = onTakePhoto)
        SheetOption(Icons.Outlined.PhotoLibrary, "Pilih dari galeri", "Pakai foto yang sudah ada", onClick = onPickPhoto)
        if (hasPhoto) SheetOption(Icons.Outlined.Delete, "Hapus foto", "Kembali ke inisial nama", danger = true, onClick = onRemovePhoto)
        TextButton(onClick = onCancel, modifier = Modifier.align(Alignment.CenterHorizontally)) {
            Text("BATAL", style = MaterialTheme.typography.labelLarge, color = colors.primary)
        }
    }
}

@Composable
private fun SheetOption(icon: ImageVector, title: String, subtitle: String, danger: Boolean = false, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val shape = MaterialTheme.shapes.large
    val accent = if (danger) colors.error else colors.primary
    Row(
        Modifier.fillMaxWidth().clip(shape).border(2.dp, colors.outline, shape).clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(44.dp).background(if (danger) colors.error.copy(alpha = 0.12f) else colors.primaryContainer, CircleShape), contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(24.dp))
        }
        Spacer(Modifier.width(14.dp))
        Column {
            Text(title, style = MaterialTheme.typography.titleMedium, color = if (danger) colors.error else colors.onSurface)
            Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
        }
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

@Composable
private fun ProfilePreviewContent() {
    ProfileContent(
        name = "Budi Santoso", email = "budi@legaloo.id", photo = null,
        streakDays = 7, points = 30, completedLevels = 3, dailyGoalMinutes = 10,
        loadError = null, photoBusy = false,
        onRetry = {}, onTakePhoto = {}, onPickPhoto = {}, onRemovePhoto = {}, onLogout = {},
    )
}

@Preview(showBackground = true, widthDp = 395, heightDp = 850)
@Composable
private fun ProfileScreenPreview() {
    LegalooTheme(darkTheme = false) { ProfilePreviewContent() }
}

@Preview(showBackground = true, widthDp = 395, heightDp = 850, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun ProfileScreenDarkPreview() {
    LegalooTheme(darkTheme = true) { ProfilePreviewContent() }
}
