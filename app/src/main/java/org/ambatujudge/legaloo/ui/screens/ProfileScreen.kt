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
import org.ambatujudge.legaloo.data.AvatarBorder
import org.ambatujudge.legaloo.data.BIO_MAX
import org.ambatujudge.legaloo.data.BorderCatalog
import org.ambatujudge.legaloo.data.CoinWallet
import org.ambatujudge.legaloo.ui.components.BorderPreview
import org.ambatujudge.legaloo.ui.components.BorderStoreDialog
import org.ambatujudge.legaloo.ui.components.SpinningCoin
import org.ambatujudge.legaloo.ui.components.avatarBorder
import org.ambatujudge.legaloo.ui.components.formatCoins
import org.ambatujudge.legaloo.ui.components.rememberBorderSpin
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.horizontalScroll
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material3.OutlinedTextField
import androidx.compose.ui.graphics.graphicsLayer
import kotlinx.coroutines.delay
import org.ambatujudge.legaloo.data.SessionStore
import org.ambatujudge.legaloo.data.ThemeMode
import org.ambatujudge.legaloo.data.ThemeStore
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.outlined.PhoneAndroid
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.outlined.DeleteForever
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import org.ambatujudge.legaloo.ui.components.LegalooButton
import org.ambatujudge.legaloo.ui.components.LegalooCard
import org.ambatujudge.legaloo.ui.components.LegalooTextField
import org.ambatujudge.legaloo.ui.theme.LegalooTheme
import org.ambatujudge.legaloo.viewmodel.DeleteAccountUiState
import org.ambatujudge.legaloo.viewmodel.ProfileViewModel
import org.ambatujudge.legaloo.viewmodel.SignOut
import org.ambatujudge.legaloo.viewmodel.initialsOf

@Composable
fun ProfileScreen(viewModel: ProfileViewModel, onLogout: () -> Unit, onAccountDeleted: () -> Unit, modifier: Modifier = Modifier) {
    val progress by viewModel.progress.collectAsState()
    val courses by viewModel.courses.collectAsState()
    val state by viewModel.state.collectAsState()
    // Results played offline and not sent yet: logging out tries to send them, and the dialog warns they may be lost.
    val pending by viewModel.pendingCount.collectAsState()
    val email = remember { SessionStore.userEmail }
    val educationLevel = remember { SessionStore.educationLevel }
    val photo = remember(state.photo) { state.photo?.asImageBitmap() }
    val wallet by CoinWallet.state.collectAsState()
    val themeMode by ThemeStore.mode.collectAsState()
    var storeOpen by rememberSaveable { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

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

    // The session ended on this screen: logout goes to Welcome, a deleted account to the login screen.
    LaunchedEffect(state.signedOut) {
        when (state.signedOut) {
            SignOut.LOGGED_OUT -> onLogout()
            SignOut.ACCOUNT_DELETED -> onAccountDeleted()
            null -> Unit
        }
    }

    val loaded = progress != null && courses.isNotEmpty()
    ProfileContent(
        name = progress?.userName ?: SessionStore.userName,
        email = email,
        photo = photo,
        streakDays = progress?.streakCount,
        coins = wallet.coins,
        totalStars = progress?.totalStars,
        bio = wallet.bio,
        border = CoinWallet.border(wallet.equippedBorder),
        // Owned borders stay wearable even after they leave the shop.
        ownedBorders = wallet.ownedBorders.mapNotNull(CoinWallet::border),
        onSaveBio = { bio -> scope.launch { saveOnServer(snackbarHostState) { CoinWallet.updateBio(bio) } } },
        onEquipBorder = { id -> scope.launch { saveOnServer(snackbarHostState) { CoinWallet.equip(id) } } },
        onOpenStore = { storeOpen = true },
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
        themeMode = themeMode,
        onThemeChange = ThemeStore::setMode,
        educationLevel = educationLevel,
        pendingResults = pending,
        loggingOut = state.loggingOut,
        // Sends waiting offline results first, then removes this account's data (see AuthRepository.logout).
        onLogout = viewModel::logout,
        deleteAccount = state.deleteAccount,
        onDeleteAccountClick = viewModel::openDeleteAccount,
        onDeletePasswordChange = viewModel::onDeletePasswordChange,
        onConfirmDeleteAccount = viewModel::deleteAccount,
        onDismissDeleteAccount = viewModel::closeDeleteAccount,
        snackbarHostState = snackbarHostState,
        modifier = modifier,
    )
    if (storeOpen) BorderStoreDialog(onDismiss = { storeOpen = false }) { AvatarFace(photo, progress?.userName ?: SessionStore.userName, MaterialTheme.typography.titleSmall) }
}

/** Runs a wallet change on the server; its error (e.g. "Biodata maksimal 120 karakter") shows in the snackbar. */
private suspend fun saveOnServer(snackbar: SnackbarHostState, change: suspend () -> Unit) {
    try {
        change()
    } catch (e: org.ambatujudge.legaloo.data.remote.ApiException) {
        snackbar.currentSnackbarData?.dismiss()
        snackbar.showSnackbar(e.detail)
    }
}

/** The Profil screen without its ViewModel, so previews and tests can show it with any data. Null numbers show as "-". */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProfileContent(
    name: String?,
    email: String?,
    photo: ImageBitmap?,
    streakDays: Int?,
    coins: Int?,
    totalStars: Int?,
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
    /** Short text the student writes about themself (saved on the server with `PATCH /me/profile`). */
    bio: String = "",
    /** The equipped avatar border, null for the plain ring. */
    border: AvatarBorder? = null,
    ownedBorders: List<AvatarBorder> = emptyList(),
    onSaveBio: (String) -> Unit = {},
    onEquipBorder: (String?) -> Unit = {},
    onOpenStore: () -> Unit = {},
    /** The app's color theme, chosen in the TAMPILAN card. */
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    onThemeChange: (ThemeMode) -> Unit = {},
    /** The "Hapus Akun" dialog; shown while [DeleteAccountUiState.open]. */
    deleteAccount: DeleteAccountUiState = DeleteAccountUiState(),
    onDeleteAccountClick: () -> Unit = {},
    onDeletePasswordChange: (String) -> Unit = {},
    onConfirmDeleteAccount: () -> Unit = {},
    onDismissDeleteAccount: () -> Unit = {},
) {
    var choosing by rememberSaveable { mutableStateOf(false) }
    var choosingBorder by rememberSaveable { mutableStateOf(false) }
    var editingBio by rememberSaveable { mutableStateOf(false) }
    var confirming by rememberSaveable { mutableStateOf(false) }
    val colors = MaterialTheme.colorScheme

    Box(modifier.fillMaxSize().background(colors.background)) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 28.dp)) {
            Spacer(Modifier.height(16.dp))
            Text("Profil", style = MaterialTheme.typography.headlineMedium, color = colors.onBackground)
            Spacer(Modifier.height(20.dp))
            ProfilePhoto(photo = photo, name = name, busy = photoBusy, border = border, onClick = { choosing = true }, modifier = Modifier.align(Alignment.CenterHorizontally))
            Spacer(Modifier.height(6.dp))
            Row(Modifier.align(Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "Ganti foto",
                    style = MaterialTheme.typography.labelLarge,
                    color = colors.primary,
                    modifier = Modifier.clip(MaterialTheme.shapes.small).clickable { choosing = true }.padding(horizontal = 10.dp, vertical = 4.dp),
                )
                Text("·", color = colors.onSurfaceVariant)
                Text(
                    "Pilih bingkai",
                    style = MaterialTheme.typography.labelLarge,
                    color = colors.primary,
                    modifier = Modifier.clip(MaterialTheme.shapes.small).clickable { choosingBorder = true }.padding(horizontal = 10.dp, vertical = 4.dp),
                )
            }
            Spacer(Modifier.height(8.dp))
            Text(name ?: "-", style = MaterialTheme.typography.titleLarge, color = colors.onBackground, textAlign = TextAlign.Center, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.fillMaxWidth())
            if (email != null) {
                Text(email, style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant, textAlign = TextAlign.Center, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.fillMaxWidth())
            }
            Spacer(Modifier.height(14.dp))
            BioSection(bio = bio, onEdit = { editingBio = true })
            if (educationLevel != null) {
                Spacer(Modifier.height(12.dp))
                EducationLevelCard(educationLevel)
            }
            Spacer(Modifier.height(20.dp))
            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                StatCard({ Icon(Icons.Filled.LocalFireDepartment, contentDescription = null, tint = colors.secondary, modifier = Modifier.size(26.dp)) }, streakDays, "hari streak", Modifier.weight(1f).fillMaxHeight(), index = 0)
                StatCard({ Icon(Icons.Filled.Star, contentDescription = null, tint = Color(0xFFFAB826), modifier = Modifier.size(26.dp)) }, totalStars, "bintang", Modifier.weight(1f).fillMaxHeight(), index = 1)
                StatCard({ SpinningCoin(size = 26.dp) }, coins, "koin", Modifier.weight(1f).fillMaxHeight().clickable(onClickLabel = "Buka toko", onClick = onOpenStore), index = 2)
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
            Spacer(Modifier.height(12.dp))
            ThemeCard(selected = themeMode, onSelect = onThemeChange)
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
            Spacer(Modifier.height(12.dp))
            // Google Play requires deleting the account from inside the app.
            LegalooButton(
                text = "HAPUS AKUN",
                onClick = onDeleteAccountClick,
                containerColor = colors.error,
                edgeColor = lerp(colors.error, Color.Black, 0.3f),
                contentColor = colors.onError,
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
                onChooseBorder = { choosing = false; choosingBorder = true },
            )
        }
    }

    if (choosingBorder) {
        ModalBottomSheet(onDismissRequest = { choosingBorder = false }, containerColor = colors.surface) {
            BorderSheet(
                photo = photo, name = name, owned = ownedBorders, equipped = border,
                onEquip = onEquipBorder,
                onOpenStore = { choosingBorder = false; onOpenStore() },
            )
        }
    }

    if (editingBio) {
        BioDialog(initial = bio, onSave = { onSaveBio(it); editingBio = false }, onDismiss = { editingBio = false })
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

    if (deleteAccount.open) {
        DeleteAccountDialog(
            state = deleteAccount,
            onPasswordChange = onDeletePasswordChange,
            onConfirm = onConfirmDeleteAccount,
            onDismiss = onDismissDeleteAccount,
        )
    }
}

/** Says plainly what is lost, and asks for the password again before `DELETE /me`. */
@Composable
private fun DeleteAccountDialog(state: DeleteAccountUiState, onPasswordChange: (String) -> Unit, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    AlertDialog(
        onDismissRequest = { if (!state.isDeleting) onDismiss() },
        icon = { Icon(Icons.Outlined.DeleteForever, contentDescription = null, tint = colors.error) },
        title = { Text("Hapus akun?") },
        text = {
            Column {
                Text(
                    "Semua progres, bintang, koin, dan bingkaimu akan dihapus permanen dan tidak bisa dikembalikan.",
                    style = MaterialTheme.typography.bodyMedium,
                )
                Spacer(Modifier.height(16.dp))
                LegalooTextField(
                    label = "Kata sandi",
                    value = state.password,
                    onValueChange = onPasswordChange,
                    placeholder = "Kata sandi akunmu",
                    error = state.passwordError,
                    isPassword = true,
                    enabled = !state.isDeleting,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { if (state.canSubmit) onConfirm() }),
                )
                if (state.formError != null) {
                    Spacer(Modifier.height(8.dp))
                    Text(state.formError, style = MaterialTheme.typography.bodyMedium, color = colors.error)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                enabled = state.canSubmit,
                // Disabled (no password yet, or deleting) stays red, only paler, so the spinner stays visible.
                colors = ButtonDefaults.buttonColors(
                    containerColor = colors.error,
                    contentColor = colors.onError,
                    disabledContainerColor = colors.error.copy(alpha = 0.45f),
                    disabledContentColor = colors.onError,
                ),
            ) {
                if (state.isDeleting) {
                    CircularProgressIndicator(color = colors.onError, strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Menghapus…")
                } else {
                    Text("Hapus Akun")
                }
            }
        },
        dismissButton = { TextButton(onClick = onDismiss, enabled = !state.isDeleting) { Text("Batal") } },
    )
}

@Composable
private fun ProfilePhoto(photo: ImageBitmap?, name: String?, busy: Boolean, border: AvatarBorder?, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    val spin = rememberBorderSpin(border)
    // A small squish when tapped.
    val squish = remember { Animatable(1f) }
    val scope = rememberCoroutineScope()
    Box(
        modifier.size(122.dp)
            .graphicsLayer { scaleX = squish.value; scaleY = squish.value }
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClickLabel = "Ganti foto") {
                scope.launch { squish.snapTo(0.92f); squish.animateTo(1f, spring(dampingRatio = 0.4f, stiffness = 500f)) }
                onClick()
            }
            .semantics { contentDescription = "Foto profil" },
    ) {
        Box(
            Modifier.size(118.dp).align(Alignment.Center).avatarBorder(border, width = if (border == null) 4.dp else 9.dp, default = colors.secondary, spin = spin),
            contentAlignment = Alignment.Center,
        ) {
            Box(Modifier.size(if (border == null) 110.dp else 100.dp).clip(CircleShape).background(colors.primaryContainer), contentAlignment = Alignment.Center) {
                AvatarFace(photo, name)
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
private fun StatCard(icon: @Composable () -> Unit, value: Int?, label: String, modifier: Modifier = Modifier, index: Int = 0) {
    // Pops in one after the other, and the number counts up.
    val pop = remember { Animatable(0f) }
    LaunchedEffect(Unit) { delay(120L * index); pop.animateTo(1f, spring(dampingRatio = 0.5f, stiffness = 300f)) }
    val counted by animateIntAsState(value ?: 0, tween(800), label = "stat")
    val colors = MaterialTheme.colorScheme
    val shape = MaterialTheme.shapes.large
    Box(modifier.graphicsLayer { scaleX = pop.value; scaleY = pop.value }.background(colors.outline, shape)) {
        Column(
            Modifier.fillMaxSize().padding(bottom = 4.dp).background(colors.surface, shape).border(2.dp, colors.outline, shape).padding(horizontal = 6.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            icon()
            Spacer(Modifier.height(2.dp))
            Text(if (value == null) "-" else formatCoins(counted), style = MaterialTheme.typography.titleLarge, color = colors.onSurface)
            Text(label, style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant, textAlign = TextAlign.Center)
        }
    }
}

@Composable
private fun PhotoSheet(hasPhoto: Boolean, onTakePhoto: () -> Unit, onPickPhoto: () -> Unit, onRemovePhoto: () -> Unit, onCancel: () -> Unit, onChooseBorder: () -> Unit = {}) {
    val colors = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp).padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Ganti foto profil", style = MaterialTheme.typography.titleLarge, color = colors.onSurface)
        Text("Foto hanya disimpan di HP ini.", style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
        SheetOption(Icons.Outlined.PhotoCamera, "Ambil foto", "Buka kamera HP", onClick = onTakePhoto)
        SheetOption(Icons.Outlined.PhotoLibrary, "Pilih dari galeri", "Pakai foto yang sudah ada", onClick = onPickPhoto)
        SheetOption(Icons.Outlined.AutoAwesome, "Pilih bingkai", "Hias fotomu dengan bingkai dari toko", onClick = onChooseBorder)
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

/** TAMPILAN: pick the light or dark theme, or follow the phone's setting. */
@Composable
private fun ThemeCard(selected: ThemeMode, onSelect: (ThemeMode) -> Unit) {
    val colors = MaterialTheme.colorScheme
    LegalooCard {
        Text("TAMPILAN", style = MaterialTheme.typography.labelMedium.copy(letterSpacing = 1.5.sp), color = colors.primary)
        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth().selectableGroup(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ThemeMode.entries.forEach { mode ->
                val isSelected = mode == selected
                val shape = MaterialTheme.shapes.medium
                Column(
                    Modifier.weight(1f)
                        .clip(shape)
                        .background(if (isSelected) colors.primaryContainer else colors.surface)
                        .border(2.dp, if (isSelected) colors.primary else colors.outline, shape)
                        .selectable(selected = isSelected, role = Role.RadioButton, onClick = { onSelect(mode) })
                        .padding(vertical = 10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Icon(
                        when (mode) {
                            ThemeMode.SYSTEM -> Icons.Outlined.PhoneAndroid
                            ThemeMode.LIGHT -> Icons.Outlined.LightMode
                            ThemeMode.DARK -> Icons.Outlined.DarkMode
                        },
                        contentDescription = null,
                        tint = if (isSelected) colors.primary else colors.onSurfaceVariant,
                        modifier = Modifier.size(22.dp),
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(mode.label, style = MaterialTheme.typography.labelLarge, color = if (isSelected) colors.primary else colors.onSurface)
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(
            if (selected == ThemeMode.SYSTEM) "Mengikuti pengaturan HP." else "Tema ${selected.label.lowercase()} dipakai di seluruh aplikasi.",
            style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant,
        )
    }
}

@Composable
private fun ProfilePreviewContent() {
    ProfileContent(
        name = "Budi Santoso", email = "budi@legaloo.id", photo = null,
        streakDays = 7, coins = 30, totalStars = 3, dailyGoalMinutes = 10, bio = "Kelas 5, ingin jadi hakim!",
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

/** The short bio under the name. Tap to edit (max [BIO_MAX] characters). */
@Composable
private fun BioSection(bio: String, onEdit: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val shape = MaterialTheme.shapes.large
    Row(
        Modifier.fillMaxWidth().clip(shape).background(colors.surface).border(2.dp, colors.outline, shape)
            .clickable(onClickLabel = "Ubah biodata", onClick = onEdit).padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text("BIODATA", style = MaterialTheme.typography.labelMedium.copy(letterSpacing = 1.5.sp), color = colors.primary)
            Spacer(Modifier.height(2.dp))
            Text(
                bio.ifBlank { "Tulis sedikit tentang dirimu, misalnya cita-citamu." },
                style = MaterialTheme.typography.bodyLarge,
                color = if (bio.isBlank()) colors.onSurfaceVariant else colors.onSurface,
            )
        }
        Icon(Icons.Outlined.Edit, contentDescription = null, tint = colors.primary, modifier = Modifier.size(22.dp))
    }
}

@Composable
private fun BioDialog(initial: String, onSave: (String) -> Unit, onDismiss: () -> Unit) {
    var text by rememberSaveable { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Biodata") },
        text = {
            Column {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it.take(BIO_MAX) },
                    placeholder = { Text("Contoh: Kelas 5, suka membaca, ingin jadi hakim!") },
                    minLines = 3,
                    modifier = Modifier.fillMaxWidth(),
                )
                Text("${text.length}/$BIO_MAX", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.align(Alignment.End).padding(top = 4.dp))
            }
        },
        confirmButton = { TextButton(onClick = { onSave(text) }) { Text("Simpan") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Batal") } },
    )
}

/** Owned borders to choose from, plus "Tanpa bingkai" and a link to the store. */
@Composable
private fun BorderSheet(
    photo: ImageBitmap?,
    name: String?,
    owned: List<AvatarBorder>,
    equipped: AvatarBorder?,
    onEquip: (String?) -> Unit,
    onOpenStore: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp).padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Pilih bingkai", style = MaterialTheme.typography.titleLarge, color = colors.onSurface)
        Text(
            if (owned.isEmpty()) "Kamu belum punya bingkai. Beli di toko dengan koin dari bintangmu!" else "Bingkai yang sudah kamu beli.",
            style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant,
        )
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            BorderChoice(null, "Tanpa bingkai", selected = equipped == null, photo = photo, name = name) { onEquip(null) }
            owned.forEach { b -> BorderChoice(b, b.name, selected = equipped?.id == b.id, photo = photo, name = name) { onEquip(b.id) } }
        }
        LegalooButton(text = "KE TOKO BINGKAI", onClick = onOpenStore, fontSize = 16.sp)
    }
}

@Composable
private fun BorderChoice(border: AvatarBorder?, label: String, selected: Boolean, photo: ImageBitmap?, name: String?, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val scale by animateFloatAsState(if (selected) 1.08f else 1f, spring(dampingRatio = 0.45f, stiffness = 500f), label = "choiceScale")
    Column(
        Modifier.width(84.dp).clip(MaterialTheme.shapes.medium).clickable(onClick = onClick).padding(vertical = 6.dp)
            .graphicsLayer { scaleX = scale; scaleY = scale },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        BorderPreview(border, size = 68.dp) { AvatarFace(photo, name, MaterialTheme.typography.titleSmall) }
        Spacer(Modifier.height(6.dp))
        Text(label, style = MaterialTheme.typography.labelMedium, color = if (selected) colors.primary else colors.onSurfaceVariant, textAlign = TextAlign.Center, maxLines = 2)
        if (selected) Icon(Icons.Filled.CheckCircle, contentDescription = "Dipakai", tint = colors.primary, modifier = Modifier.size(18.dp))
    }
}

/** The photo, or the initials when there is none. Fills its (circular) parent. */
@Composable
internal fun AvatarFace(photo: ImageBitmap?, name: String?, textStyle: androidx.compose.ui.text.TextStyle = MaterialTheme.typography.headlineMedium) {
    if (photo != null) {
        Image(photo, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize().clip(CircleShape))
    } else {
        Text(initialsOf(name), style = textStyle, color = MaterialTheme.colorScheme.primary)
    }
}
