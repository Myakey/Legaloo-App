package org.ambatujudge.legaloo.ui.screens

import org.ambatujudge.legaloo.ui.components.RejectedNotice
import org.ambatujudge.legaloo.ui.components.SyncStatusChip
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.ambatujudge.legaloo.data.StudyDay
import org.ambatujudge.legaloo.ui.components.LegalooButton
import org.ambatujudge.legaloo.ui.components.LegalooCard
import org.ambatujudge.legaloo.ui.components.LoadStatus
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.graphicsLayer
import org.ambatujudge.legaloo.ui.components.rememberAnimatedProgress
import kotlinx.coroutines.delay
import org.ambatujudge.legaloo.ui.theme.LegalooTheme
import org.ambatujudge.legaloo.ui.theme.LocalExtraColors
import org.ambatujudge.legaloo.viewmodel.HomeViewModel
import org.ambatujudge.legaloo.viewmodel.initialsOf
import org.ambatujudge.legaloo.data.CoinRules
import org.ambatujudge.legaloo.data.CoinWallet
import org.ambatujudge.legaloo.ui.components.BorderStoreDialog
import org.ambatujudge.legaloo.ui.components.SpinningCoin
import org.ambatujudge.legaloo.ui.components.formatCoins
import org.ambatujudge.legaloo.ui.components.pressClickable
import org.ambatujudge.legaloo.ui.components.pressOffset
import org.ambatujudge.legaloo.ui.components.rememberPressState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.keyframes
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics

@Composable
fun HomeScreen(viewModel: HomeViewModel, onContinueClick: (Int) -> Unit, onReminderClick: () -> Unit = {}, onLeaderboardClick: () -> Unit = {}, modifier: Modifier = Modifier) {
    val loaded by viewModel.progress.collectAsState()
    val courses by viewModel.courses.collectAsState()
    val error by viewModel.error.collectAsState()
    val syncStatus by viewModel.syncStatus.collectAsState()
    val rejected by viewModel.rejected.collectAsState()
    LaunchedEffect(Unit) { viewModel.refresh() }
    val progress = loaded ?: return LoadStatus(error = error, onRetry = viewModel::refresh, modifier = modifier.background(MaterialTheme.colorScheme.background))
    val currentCourse = courses.firstOrNull { it.id == progress.currentCourseId }
    val extra = LocalExtraColors.current
    val flameTransition = rememberInfiniteTransition(label = "flame")
    val wallet by CoinWallet.state.collectAsState()
    var storeOpen by rememberSaveable { mutableStateOf(false) }
    val flameScale by flameTransition.animateFloat(initialValue = 1f, targetValue = 1.18f, animationSpec = infiniteRepeatable(animation = tween(durationMillis = 700, easing = FastOutSlowInEasing), repeatMode = RepeatMode.Reverse), label = "flameScale")
    Column(modifier = modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).verticalScroll(rememberScrollState()).padding(horizontal = 28.dp)) {
        Spacer(Modifier.height(16.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            Text("Halo, ${progress.userName}!", style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.onBackground, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            Icon(
                imageVector = Icons.Filled.Notifications,
                contentDescription = "Pengingat belajar",
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(40.dp).clip(CircleShape).clickable { onReminderClick() }.padding(8.dp),
            )
            Spacer(Modifier.width(4.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.LocalFireDepartment, contentDescription = null, tint = MaterialTheme.colorScheme.secondary, modifier = Modifier.size(28.dp).graphicsLayer { scaleX = flameScale; scaleY = flameScale })
                Spacer(Modifier.width(8.dp))
                Text("${progress.streakCount} hari", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onBackground)
            }
        }
        Spacer(Modifier.height(6.dp))
        SyncStatusChip(syncStatus)
        if (rejected.isNotEmpty()) {
            Spacer(Modifier.height(10.dp))
            RejectedNotice(rejected, onDismiss = { viewModel.dismissRejected() })
        }
        Spacer(Modifier.height(14.dp))
        LegalooCard(modifier = Modifier.enterUp(0)) {
            Text("TARGET HARI INI", style = MaterialTheme.typography.labelMedium.copy(letterSpacing = 1.5.sp), color = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                DailyProgressBar(progress = if (progress.dailyGoalMinutes == 0) 0f else progress.minutesStudied.toFloat() / progress.dailyGoalMinutes.toFloat(), modifier = Modifier.weight(1f))
                Spacer(Modifier.width(12.dp))
                Text("${progress.minutesStudied}/${progress.dailyGoalMinutes} mnt", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
            }
        }
        Spacer(Modifier.height(12.dp))
        LegalooCard(modifier = Modifier.enterUp(1)) {
            Text("STREAK MINGGU INI", style = MaterialTheme.typography.labelMedium.copy(letterSpacing = 1.5.sp), color = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.height(14.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                progress.week.forEachIndexed { index, day -> DayBubble(day, index) }
            }
        }
        Spacer(Modifier.height(12.dp))
        LegalooCard(modifier = Modifier.enterUp(2)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                // Tapping the stars opens the leaderboard.
                Column(Modifier.weight(1f).clip(MaterialTheme.shapes.medium).clickable(onClickLabel = "Lihat peringkat") { onLeaderboardClick() }) {
                    Text("BINTANG", style = MaterialTheme.typography.labelMedium.copy(letterSpacing = 1.5.sp), color = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.height(6.dp))
                    Text("⭐ ${progress.totalStars}", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface)
                    Text("Lihat peringkat ›", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                }
                Column(Modifier.weight(1f)) {
                    Text("TOKEN HAKIM", style = MaterialTheme.typography.labelMedium.copy(letterSpacing = 1.5.sp), color = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.height(6.dp))
                    Text("⚖️ ${progress.tokensLeft}/${progress.tokensMax}", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface)
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        Box(Modifier.enterUp(3)) {
            WalletAndStoreRow(coins = wallet.coins, weekly = wallet.weeklyStreak ?: CoinRules.weeklyStreak(progress.streakCount), onOpenStore = { storeOpen = true })
        }
        Spacer(Modifier.height(12.dp))
        LegalooCard(modifier = Modifier.enterUp(4), containerColor = MaterialTheme.colorScheme.primary, borderColor = extra.primaryEdge, edgeColor = extra.primaryEdge) {
            Text("LANJUTKAN PELAJARAN", style = MaterialTheme.typography.labelMedium.copy(letterSpacing = 1.5.sp), color = MaterialTheme.colorScheme.secondary)
            Spacer(Modifier.height(8.dp))
            // Built from the course's levels; progress.currentUnitNumber is a static admin field on the server.
            val unitText = when {
                currentCourse == null -> "Unit ${progress.currentUnitNumber}"
                currentCourse.activeUnit == null -> "Bab ${currentCourse.number} · Selesai"
                else -> "Bab ${currentCourse.number} · Unit ${currentCourse.activeUnit}"
            }
            Text("$unitText · ${currentCourse?.title ?: "-"}", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onPrimary)
            Spacer(Modifier.height(12.dp))
            LegalooButton(text = "LANJUTKAN", onClick = { onContinueClick(progress.currentCourseId) })
        }
        Spacer(Modifier.height(24.dp))
    }
    if (storeOpen) {
        BorderStoreDialog(onDismiss = { storeOpen = false }) {
            Text(initialsOf(progress.userName), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
        }
    }
}

/**
 * The wallet (coins + this week's streak bonus) and the small square store tile that opens the border store popup.
 */
@Composable
private fun WalletAndStoreRow(coins: Int, weekly: Int, onOpenStore: () -> Unit) {
    val multiplier = CoinRules.multiplier(weekly)
    val colors = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        val cardShape = MaterialTheme.shapes.large
        Box(Modifier.weight(1f).fillMaxHeight().background(colors.outline, cardShape)) {
        Column(Modifier.fillMaxSize().padding(bottom = 4.dp).background(colors.surface, cardShape).border(2.dp, colors.outline, cardShape).padding(horizontal = 16.dp, vertical = 14.dp)) {
            Text("DOMPET KOIN", style = MaterialTheme.typography.labelMedium.copy(letterSpacing = 1.5.sp), color = colors.primary)
            Spacer(Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                SpinningCoin(size = 26.dp)
                Spacer(Modifier.width(8.dp))
                val shown by animateIntAsState(coins, tween(700), label = "coins")
                Text(formatCoins(shown), style = MaterialTheme.typography.titleLarge, color = colors.onSurface)
            }
            Spacer(Modifier.height(6.dp))
            // Streak bonus for this week: ×1.5 from day 3, ×2 on day 5.
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                for (i in 1..CoinRules.WEEKLY_STREAK_MAX) {
                    Box(Modifier.size(10.dp).background(if (i <= weekly) colors.secondary else colors.surfaceVariant, CircleShape))
                }
                Spacer(Modifier.width(4.dp))
                Text(CoinRules.multiplierLabel(multiplier), style = MaterialTheme.typography.labelLarge, color = if (multiplier > 1) Color(0xFFE8572E) else colors.onSurfaceVariant)
            }
            Text(
                when {
                    weekly >= 5 -> "Bonus maksimal minggu ini!"
                    weekly >= 3 -> "${5 - weekly} hari lagi untuk ×2"
                    else -> "${3 - weekly} hari lagi untuk ×1,5"
                },
                style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant,
            )
        }
        }
        StoreTile(onClick = onOpenStore, modifier = Modifier.fillMaxHeight().aspectRatio(1f, matchHeightConstraintsFirst = true))
    }
}

/** Small square that wiggles now and then to invite a tap. */
@Composable
private fun StoreTile(onClick: () -> Unit, modifier: Modifier = Modifier) {
    val extra = LocalExtraColors.current
    val press = rememberPressState(maxDepth = 4.dp)
    val wiggle = rememberInfiniteTransition(label = "storeWiggle")
    val angle by wiggle.animateFloat(
        initialValue = 0f, targetValue = 0f,
        animationSpec = infiniteRepeatable(keyframes {
            durationMillis = 3200
            0f at 0; -10f at 150; 10f at 300; -6f at 450; 0f at 600; 0f at 3200
        }),
        label = "angle",
    )
    val shape = MaterialTheme.shapes.large
    Box(modifier.background(extra.secondaryEdge, shape).pressClickable(press, onClick).semantics { contentDescription = "Buka toko bingkai" }) {
        Column(
            Modifier.pressOffset(press).fillMaxSize().padding(bottom = 4.dp).background(MaterialTheme.colorScheme.secondary, shape).padding(8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Text("🛍️", fontSize = 34.sp, modifier = Modifier.graphicsLayer { rotationZ = angle })
            Spacer(Modifier.height(4.dp))
            Text("TOKO", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSecondary)
            Text("Bingkai", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSecondary)
        }
    }
}

/** Cards slide up and fade in one after the other when Home opens. */
@Composable
private fun Modifier.enterUp(index: Int): Modifier {
    val anim = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        delay(60L * index)
        anim.animateTo(1f, spring(dampingRatio = 0.75f, stiffness = 260f))
    }
    return this.graphicsLayer { alpha = anim.value.coerceIn(0f, 1f); translationY = (1f - anim.value) * 40.dp.toPx() }
}

  @Composable
  private fun DailyProgressBar(progress: Float, modifier: Modifier = Modifier) {
      val animated = rememberAnimatedProgress(progress)
      Box(modifier = modifier.height(18.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceVariant)) {
          Box(Modifier.fillMaxWidth(animated).fillMaxHeight().background(MaterialTheme.colorScheme.primary, CircleShape))
      }
  }

@Composable
private fun DayBubble(day: StudyDay, index: Int) {
    val face = if (day.completed) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.surfaceVariant
    val textColor = if (day.completed) MaterialTheme.colorScheme.onSecondary else MaterialTheme.colorScheme.onSurfaceVariant
    var visible by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { kotlinx.coroutines.delay(200L + index * 60L); visible = true }
    val scale by animateFloatAsState(targetValue = if (visible) 1f else 0f, animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessLow), label = "bubbleScale")
    Box(Modifier.width(38.dp).height(36.dp).graphicsLayer { scaleX = scale; scaleY = scale }.background(face, CircleShape), contentAlignment = Alignment.Center) {
        Text(day.label, style = MaterialTheme.typography.titleMedium.copy(fontSize = 16.sp), color = textColor)
    }
}

@Preview(showBackground = true, widthDp = 395, heightDp = 850)
@Composable
// Preview only: it never runs in the app, so constructing the ViewModel here is fine.
@android.annotation.SuppressLint("ViewModelConstructorInComposable")
private fun HomeScreenPreview() {
    LegalooTheme { HomeScreen(viewModel = HomeViewModel(), onContinueClick = {}) }
}
