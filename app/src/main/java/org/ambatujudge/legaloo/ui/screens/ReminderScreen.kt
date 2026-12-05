package org.ambatujudge.legaloo.ui.screens

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import org.ambatujudge.legaloo.data.StudyLog
import org.ambatujudge.legaloo.notifications.ReminderMessages
import org.ambatujudge.legaloo.notifications.ReminderScheduler
import org.ambatujudge.legaloo.notifications.ReminderSettings
import kotlinx.coroutines.launch
import org.ambatujudge.legaloo.ui.components.NotificationHelper
import org.ambatujudge.legaloo.ui.components.pressClickable
import org.ambatujudge.legaloo.ui.components.pressOffset
import org.ambatujudge.legaloo.ui.components.rememberPressState
import org.ambatujudge.legaloo.ui.theme.LegalooTheme
import org.ambatujudge.legaloo.ui.theme.LocalExtraColors

private val dayLabels = listOf("Sen", "Sel", "Rab", "Kam", "Jum", "Sab", "Min")

@Composable
fun ReminderScreen(onBack: () -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    // The saved reminder (alarm included) is the starting point; nothing changes until SIMPAN.
    val saved = remember { ReminderScheduler.load(context) }
    var enabled by rememberSaveable { mutableStateOf(saved.enabled) }
    var showPermissionDialog by rememberSaveable { mutableStateOf(false) }
    var hour by rememberSaveable { mutableIntStateOf(saved.hour) }
    var minute by rememberSaveable { mutableIntStateOf(saved.minute) }
    var days by rememberSaveable { mutableStateOf(saved.days) }
    var messageIndex by rememberSaveable { mutableIntStateOf(saved.messageIndex) }
    var isSaving by remember { mutableStateOf(false) }
    var exactAllowed by remember { mutableStateOf(ReminderScheduler.canBeExact(context)) }
    val streak = remember { StudyLog.streak(context) }

    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    LaunchedEffect(Unit) { NotificationHelper.createChannel(context) }

    fun snackbar(text: String) {
        scope.launch {
            snackbarHostState.currentSnackbarData?.dismiss()
            snackbarHostState.showSnackbar(text)
        }
    }

    fun persist(settings: ReminderSettings) {
        val next = ReminderScheduler.save(context, settings)
        snackbar(
            when {
                !settings.enabled -> "Pengingat dimatikan"
                next == null -> "Pilih minimal satu hari"
                else -> "Pengingat berikutnya: ${ReminderScheduler.describe(next)}"
            },
        )
    }

    // The real Android permission (Android 13+). Granted turns the reminder on; refused explains where to change it.
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) enabled = true
        else snackbar("Izin notifikasi ditolak. Aktifkan lewat Pengaturan.")
    }
    // Back from the "Alarm & pengingat" settings page.
    val exactLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        exactAllowed = ReminderScheduler.canBeExact(context)
        ReminderScheduler.reschedule(context)
    }

    // Validasi: pengingat aktif wajib punya minimal 1 hari
    val daysError = enabled && days.isEmpty()
    val canSave = !daysError && !isSaving
    val timeText = "%02d.%02d".format(hour, minute)
    val message = ReminderMessages.get(messageIndex)

    Box(modifier = modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Top bar
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Kembali",
                    tint = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.size(40.dp).clip(CircleShape).clickable { onBack() }.padding(8.dp),
                )
                Text("Pengingat Belajar", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onBackground, modifier = Modifier.padding(start = 8.dp))
            }

            Column(
                modifier = Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                // Pratinjau notifikasi
                NotificationPreview(title = message.title, body = message.bodyFor(streak), dimmed = !enabled)

                // Switch utama
                SectionCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Aktifkan pengingat", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                            Text(
                                if (enabled) "Aktif setiap $timeText" else "Dapatkan notifikasi untuk lanjut belajar",
                                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Switch(
                            checked = enabled,
                            onCheckedChange = { want ->
                                when {
                                    // Explain first, then ask Android (the dialog below).
                                    want && !NotificationHelper.hasPermission(context) -> showPermissionDialog = true
                                    want -> enabled = true
                                    else -> { enabled = false; persist(ReminderSettings(false, hour, minute, days, messageIndex)) }
                                }
                            },
                            colors = SwitchDefaults.colors(checkedTrackColor = MaterialTheme.colorScheme.primary),
                        )
                    }
                    if (enabled) {
                        Spacer(Modifier.height(8.dp))
                        Text(
                            "Tidak dikirim kalau kamu sudah belajar hari itu, jadi streak-mu aman. 🔥",
                            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (enabled && !exactAllowed && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        Spacer(Modifier.height(8.dp))
                        Text(
                            "Agar tepat waktu, izinkan \"Alarm & pengingat\" untuk Legaloo.",
                            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        TextButton(onClick = {
                            runCatching {
                                exactLauncher.launch(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:${context.packageName}")))
                            }
                        }) { Text("BUKA PENGATURAN", style = MaterialTheme.typography.labelLarge) }
                    }
                }

                // Pemilih jam
                SectionCard(dimmed = !enabled) {
                    SectionTitle("Waktu pengingat")
                    Spacer(Modifier.height(8.dp))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                        TimeColumn(value = hour, enabled = enabled, onUp = { hour = (hour + 1) % 24 }, onDown = { hour = (hour + 23) % 24 })
                        Text(":", style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.padding(horizontal = 12.dp))
                        TimeColumn(value = minute, enabled = enabled, onUp = { minute = (minute + 5) % 60 }, onDown = { minute = (minute + 55) % 60 })
                    }
                }

                // Pemilih hari
                SectionCard(dimmed = !enabled) {
                    SectionTitle("Ulangi pada hari")
                    Spacer(Modifier.height(12.dp))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        dayLabels.forEachIndexed { index, label ->
                            DayChip(label = label, selected = index in days, enabled = enabled) {
                                days = if (index in days) days - index else days + index
                            }
                        }
                    }
                    if (daysError) {
                        Spacer(Modifier.height(8.dp))
                        Text("Pilih minimal satu hari", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
                    }
                }

                // Gaya pesan
                SectionCard(dimmed = !enabled) {
                    SectionTitle("Gaya pesan")
                    ReminderMessages.all.forEachIndexed { index, msg ->
                        Row(
                            modifier = Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium).clickable(enabled = enabled) { messageIndex = index },
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RadioButton(selected = messageIndex == index, onClick = { if (enabled) messageIndex = index }, enabled = enabled)
                            Text(msg.label, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
            }

            // Tombol bawah
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                ReminderButton(
                    text = "COBA NOTIFIKASI", outlined = true,
                    onClick = {
                        if (NotificationHelper.hasPermission(context)) {
                            NotificationHelper.show(context, message.title, message.bodyFor(streak))
                        } else {
                            permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        }
                    },
                )
                ReminderButton(
                    text = "SIMPAN PENGINGAT", loading = isSaving, enabled = canSave,
                    onClick = {
                        isSaving = true
                        persist(ReminderSettings(enabled, hour, minute, days, messageIndex))
                        isSaving = false
                    },
                )
            }
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 156.dp, start = 16.dp, end = 16.dp, top = 16.dp),
        ) { data ->
            Snackbar(shape = MaterialTheme.shapes.large, containerColor = MaterialTheme.colorScheme.onSurface, contentColor = MaterialTheme.colorScheme.surface) {
                Text(text = data.visuals.message, style = MaterialTheme.typography.titleMedium.copy(fontSize = 15.sp))
            }
        }
    }

    // Penjelasan sebelum izin Android (mockup dipertahankan), lalu dialog izin asli dari sistem.
    if (showPermissionDialog) {
        AlertDialog(
            onDismissRequest = { showPermissionDialog = false },
            title = { Text("Izinkan Legaloo mengirim notifikasi?") },
            text = { Text("Notifikasi dipakai untuk mengingatkanmu melanjutkan kursus.") },
            confirmButton = {
                TextButton(onClick = {
                    showPermissionDialog = false
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) else enabled = true
                }) { Text("Izinkan") }
            },
            dismissButton = {
                TextButton(onClick = { showPermissionDialog = false }) { Text("Jangan izinkan") }
            },
        )
    }
}

/* ---------- Komponen ---------- */

@Composable
private fun NotificationPreview(title: String, body: String, dimmed: Boolean) {
    Column(modifier = Modifier.alpha(if (dimmed) 0.5f else 1f)) {
        Text("PRATINJAU NOTIFIKASI", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth()
                .clip(MaterialTheme.shapes.large)
                .background(MaterialTheme.colorScheme.surface)
                .border(2.dp, MaterialTheme.colorScheme.outline, MaterialTheme.shapes.large)
                .padding(14.dp),
            verticalAlignment = Alignment.Top,
        ) {
            Box(
                modifier = Modifier.size(40.dp).background(MaterialTheme.colorScheme.primary, MaterialTheme.shapes.small),
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.Filled.Notifications, contentDescription = null, tint = Color.White, modifier = Modifier.size(22.dp)) }
            Spacer(Modifier.width(12.dp))
            Column {
                Text("Legaloo • sekarang", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                Text(body, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
            }
        }
    }
}

@Composable
private fun SectionCard(dimmed: Boolean = false, content: @Composable () -> Unit) {
    Column(
        modifier = Modifier.fillMaxWidth().alpha(if (dimmed) 0.5f else 1f)
            .clip(MaterialTheme.shapes.large)
            .background(MaterialTheme.colorScheme.surface)
            .border(2.dp, MaterialTheme.colorScheme.outline, MaterialTheme.shapes.large)
            .padding(16.dp),
    ) { content() }
}

@Composable
private fun SectionTitle(text: String) {
    Text(text, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
}

@Composable
private fun TimeColumn(value: Int, enabled: Boolean, onUp: () -> Unit, onDown: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(
            Icons.Filled.KeyboardArrowUp, contentDescription = "Tambah", tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(40.dp).clip(CircleShape).clickable(enabled = enabled) { onUp() }.padding(6.dp),
        )
        Text("%02d".format(value), style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.onSurface)
        Icon(
            Icons.Filled.KeyboardArrowDown, contentDescription = "Kurangi", tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(40.dp).clip(CircleShape).clickable(enabled = enabled) { onDown() }.padding(6.dp),
        )
    }
}

@Composable
private fun DayChip(label: String, selected: Boolean, enabled: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier.size(40.dp).clip(CircleShape)
            .background(if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface)
            .border(2.dp, if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline, CircleShape)
            .clickable(enabled = enabled) { onClick() },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label, fontSize = 11.sp, style = MaterialTheme.typography.labelMedium,
            color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
        )
    }
}

@Composable
private fun ReminderButton(
    text: String,
    loading: Boolean = false,
    enabled: Boolean = true,
    outlined: Boolean = false,
    onClick: () -> Unit,
) {
    val press = rememberPressState(maxDepth = 4.dp)
    val face = if (outlined) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.secondary
    val edge = if (outlined) MaterialTheme.colorScheme.outline else LocalExtraColors.current.secondaryEdge
    val contentColor = if (outlined) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
    Box(modifier = Modifier.fillMaxWidth().height(56.dp).alpha(if (enabled || loading) 1f else 0.5f).pressClickable(press) { if (enabled) onClick() }) {
        Box(modifier = Modifier.fillMaxWidth().height(52.dp).offset(y = 4.dp).background(edge, MaterialTheme.shapes.large))
        Box(
            modifier = Modifier.pressOffset(press).fillMaxWidth().height(52.dp)
                .background(face, MaterialTheme.shapes.large)
                .then(if (outlined) Modifier.border(2.dp, MaterialTheme.colorScheme.outline, MaterialTheme.shapes.large) else Modifier),
            contentAlignment = Alignment.Center,
        ) {
            if (loading) CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 3.dp, color = contentColor)
            else Text(text, style = MaterialTheme.typography.labelLarge.copy(fontSize = 16.sp), color = contentColor)
        }
    }
}

@Preview(showBackground = true, widthDp = 395, heightDp = 850)
@Composable
private fun ReminderScreenPreview() { LegalooTheme { ReminderScreen(onBack = {}) } }