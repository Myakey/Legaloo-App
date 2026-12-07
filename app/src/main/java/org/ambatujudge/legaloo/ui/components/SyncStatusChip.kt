package org.ambatujudge.legaloo.ui.components

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CloudDone
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.CloudUpload
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import org.ambatujudge.legaloo.data.SyncStatus

/** The chip's text, e.g. "Tersinkron" or "Offline · 2 belum terkirim". */
fun syncStatusLabel(status: SyncStatus): String = when (status) {
    SyncStatus.Synced -> "Tersinkron"
    is SyncStatus.Syncing -> "Menyinkronkan ${status.pending} hasil…"
    is SyncStatus.Pending -> "${status.pending} menunggu sinkron"
    is SyncStatus.Offline -> if (status.pending > 0) "Offline · ${status.pending} belum terkirim" else "Offline"
}

/**
 * Small pill showing whether the phone's data is on the server: synced, syncing, waiting, or offline.
 * Results played offline are sent automatically once online; the chip only shows it, it is not a button.
 */
@Composable
fun SyncStatusChip(status: SyncStatus, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    val label = syncStatusLabel(status)
    val (icon: ImageVector, tint: Color) = when (status) {
        SyncStatus.Synced -> Icons.Outlined.CloudDone to colors.primary
        is SyncStatus.Syncing -> Icons.Outlined.CloudUpload to colors.primary
        is SyncStatus.Pending -> Icons.Outlined.CloudUpload to colors.onSurface
        is SyncStatus.Offline -> Icons.Outlined.CloudOff to colors.onSurfaceVariant
    }
    Row(
        modifier
            .animateContentSize()
            .background(colors.surface, CircleShape)
            .border(1.5.dp, colors.outline, CircleShape)
            .padding(horizontal = 10.dp, vertical = 5.dp)
            .semantics(mergeDescendants = true) { contentDescription = "Status sinkron: $label" },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (status is SyncStatus.Syncing) {
            CircularProgressIndicator(color = tint, strokeWidth = 2.dp, modifier = Modifier.size(14.dp))
        } else {
            Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(16.dp))
        }
        Spacer(Modifier.width(6.dp))
        Text(label, style = MaterialTheme.typography.labelMedium, color = tint)
    }
}
