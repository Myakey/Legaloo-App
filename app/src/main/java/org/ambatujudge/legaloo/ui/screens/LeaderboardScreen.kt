package org.ambatujudge.legaloo.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import org.ambatujudge.legaloo.data.Leaderboard
import org.ambatujudge.legaloo.data.LeaderboardEntry
import org.ambatujudge.legaloo.data.LeaderboardMe
import org.ambatujudge.legaloo.ui.components.LegalooCard
import org.ambatujudge.legaloo.ui.components.LoadStatus
import org.ambatujudge.legaloo.ui.theme.LegalooTheme
import org.ambatujudge.legaloo.viewmodel.LeaderboardUiState
import org.ambatujudge.legaloo.viewmodel.LeaderboardViewModel
import org.ambatujudge.legaloo.viewmodel.lastUpdatedText

private val Gold = Color(0xFFFAB826)
private val Silver = Color(0xFFB8BFCC)
private val Bronze = Color(0xFFD08B4E)

@Composable
fun LeaderboardScreen(viewModel: LeaderboardViewModel, onBack: () -> Unit, modifier: Modifier = Modifier) {
    val state by viewModel.state.collectAsState()
    Column(modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(
                Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Kembali", tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(28.dp).clip(CircleShape).clickable(onClick = onBack),
            )
            Spacer(Modifier.width(12.dp))
            Text("Peringkat", style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.onBackground, modifier = Modifier.weight(1f))
            if (state.isLoading) {
                CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 3.dp, color = MaterialTheme.colorScheme.primary)
            } else {
                Icon(
                    Icons.Filled.Refresh, contentDescription = "Perbarui", tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(32.dp).clip(CircleShape).clickable(onClick = viewModel::refresh).padding(4.dp),
                )
            }
        }
        if (state.board == null) {
            LoadStatus(error = state.error, onRetry = viewModel::refresh)
        } else {
            LeaderboardContent(state)
        }
    }
}

@Composable
private fun LeaderboardContent(state: LeaderboardUiState) {
    val board = state.board ?: return
    val now = System.currentTimeMillis()
    LazyColumn(contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
            Text("Semua pengguna Legaloo, diurutkan dari total bintang.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (state.isStale || state.updatedAt > 0) {
                Text(
                    (if (state.isStale) "${state.error} " else "") + lastUpdatedText(state.updatedAt, now) + ".",
                    style = MaterialTheme.typography.bodySmall,
                    color = if (state.isStale) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.height(8.dp))
        }
        if (board.me.rank == null) {
            item {
                LegalooCard(containerColor = Gold.copy(alpha = 0.15f), borderColor = Gold, edgeColor = Gold) {
                    Text("Kumpulkan bintang pertamamu!", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                    Text("Selesaikan kuis dan ujian bab untuk masuk peringkat.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Spacer(Modifier.height(4.dp))
            }
        }
        if (board.entries.isEmpty()) {
            item { Text("Belum ada yang punya bintang.", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(24.dp)) }
        }
        items(board.entries, key = { "${it.rank}-${it.displayName}-${it.isMe}" }) { entry ->
            RankRow(rank = entry.rank, name = entry.displayName, stars = entry.totalStars, isMe = entry.isMe)
        }
        if (board.me.isOutside(board.entries)) {
            item {
                Text("⋯", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
            }
            item { RankRow(rank = board.me.rank ?: 0, name = board.me.displayName, stars = board.me.totalStars, isMe = true) }
        }
    }
}

@Composable
private fun RankRow(rank: Int, name: String, stars: Int, isMe: Boolean) {
    val colors = MaterialTheme.colorScheme
    val shape = MaterialTheme.shapes.large
    val medal = when (rank) { 1 -> Gold; 2 -> Silver; 3 -> Bronze; else -> null }
    Row(
        Modifier.fillMaxWidth()
            .background(if (isMe) colors.primary.copy(alpha = 0.12f) else colors.surface, shape)
            .border(2.dp, if (isMe) colors.primary else colors.outline, shape)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(36.dp).background(medal ?: colors.surfaceVariant, CircleShape), contentAlignment = Alignment.Center) {
            Text(rank.toString(), style = MaterialTheme.typography.titleSmall, color = if (medal != null) Color.White else colors.onSurface)
        }
        Spacer(Modifier.width(12.dp))
        Text(
            if (isMe) "$name (Kamu)" else name,
            style = MaterialTheme.typography.titleMedium,
            color = if (isMe) colors.primary else colors.onSurface,
            maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
        )
        Icon(Icons.Filled.Star, contentDescription = null, tint = Gold, modifier = Modifier.size(20.dp))
        Text(" $stars", style = MaterialTheme.typography.titleMedium, color = colors.onSurface)
    }
}

@Preview(showBackground = true, widthDp = 395, heightDp = 700)
@Composable
private fun LeaderboardPreview() {
    val entries = listOf(
        LeaderboardEntry(1, "Siti R.", 42), LeaderboardEntry(2, "Andi P.", 30), LeaderboardEntry(3, "Dewi K.", 21),
        LeaderboardEntry(4, "Rina A.", 12), LeaderboardEntry(5, "Budi S.", 13, isMe = true),
    )
    LegalooTheme {
        Column(Modifier.background(MaterialTheme.colorScheme.background)) {
            LeaderboardContent(LeaderboardUiState(board = Leaderboard(entries, LeaderboardMe(5, "Budi S.", 13)), updatedAt = System.currentTimeMillis() - 3 * 60_000, error = "Kamu sedang offline."))
        }
    }
}
