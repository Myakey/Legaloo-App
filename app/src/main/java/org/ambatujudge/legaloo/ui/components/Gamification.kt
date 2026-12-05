package org.ambatujudge.legaloo.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.ambatujudge.legaloo.data.AvatarBorder
import org.ambatujudge.legaloo.data.BorderStyle
import org.ambatujudge.legaloo.data.CoinReward
import org.ambatujudge.legaloo.data.CoinRules
import org.ambatujudge.legaloo.data.CoinWallet
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

val CoinGold = Color(0xFFFAB826)
private val CoinDark = Color(0xFFD9930B)
private val CoinLight = Color(0xFFFFE08A)

// ---------------- Coin ----------------

/** A gold coin with a star, drawn so it needs no image asset. */
@Composable
fun CoinIcon(modifier: Modifier = Modifier, size: Dp = 22.dp) {
    Canvas(modifier.size(size)) { drawCoin() }
}

fun DrawScope.drawCoin(center: Offset = this.center, radius: Float = size.minDimension / 2f) {
    drawCircle(CoinDark, radius, center)
    drawCircle(CoinGold, radius * 0.86f, center.copy(y = center.y - radius * 0.06f))
    drawCircle(CoinLight, radius * 0.86f, center.copy(y = center.y - radius * 0.06f), style = Stroke(radius * 0.08f))
    drawPath(starPath(center.copy(y = center.y - radius * 0.06f), radius * 0.48f, radius * 0.2f), CoinDark)
}

internal fun starPath(center: Offset, outer: Float, inner: Float, points: Int = 5): Path = Path().apply {
    for (i in 0 until points * 2) {
        val r = if (i % 2 == 0) outer else inner
        val a = -PI / 2 + i * PI / points
        val p = Offset(center.x + (cos(a) * r).toFloat(), center.y + (sin(a) * r).toFloat())
        if (i == 0) moveTo(p.x, p.y) else lineTo(p.x, p.y)
    }
    close()
}

/** "1.250" style numbers. */
fun formatCoins(value: Int): String = "%,d".format(value).replace(',', '.')

/** Coin + amount in a pill. The number counts up/down when it changes; [bounce] 0..1 pops the pill. */
@Composable
fun WalletChip(coins: Int, modifier: Modifier = Modifier, bounce: Float = 0f) {
    val shown = remember { Animatable(coins.toFloat()) }
    LaunchedEffect(coins) { shown.animateTo(coins.toFloat(), tween(600, easing = FastOutSlowInEasing)) }
    Row(
        modifier
            .graphicsLayer { val s = 1f + 0.18f * bounce; scaleX = s; scaleY = s }
            .background(MaterialTheme.colorScheme.surface, CircleShape)
            .border(2.dp, CoinGold, CircleShape)
            .padding(start = 6.dp, end = 12.dp, top = 4.dp, bottom = 4.dp)
            .semantics { contentDescription = "$coins koin" },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CoinIcon(size = 22.dp)
        Spacer(Modifier.width(6.dp))
        Text(formatCoins(shown.value.roundToInt()), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
    }
}

// ---------------- Avatar border ----------------

/**
 * Draws [border] as a ring of [width] around the content (the content should be a circle of the same size).
 * Null draws the default plain yellow ring.
 */
fun Modifier.avatarBorder(border: AvatarBorder?, width: Dp, default: Color, spin: Float = 0f): Modifier = drawWithContent {
    drawContent()
    val stroke = width.toPx()
    val radius = size.minDimension / 2f - stroke / 2f
    when (val style = border?.style) {
        null -> drawCircle(default, radius, style = Stroke(stroke))
        is BorderStyle.Solid -> drawCircle(Color(style.color), radius, style = Stroke(stroke))
        is BorderStyle.Gradient -> rotate(spin) { drawCircle(Brush.sweepGradient(style.colors.map { Color(it) }), radius, style = Stroke(stroke)) }
        is BorderStyle.StarPattern -> {
            drawCircle(Brush.sweepGradient(listOf(Color(style.base), Color(style.accent), Color(style.base), Color(style.accent), Color(style.base))), radius, style = Stroke(stroke))
            val count = 10
            for (i in 0 until count) {
                val a = 2 * PI * i / count + spin / 180f * PI
                val p = Offset(center.x + (cos(a) * radius).toFloat(), center.y + (sin(a) * radius).toFloat())
                val big = i % 2 == 0
                drawPath(starPath(p, stroke * (if (big) 0.62f else 0.4f), stroke * (if (big) 0.26f else 0.17f)), Color(style.star))
            }
        }
    }
}

/** A small round preview of a border (store and picker). Gradients and stars turn slowly. */
@Composable
fun BorderPreview(border: AvatarBorder?, modifier: Modifier = Modifier, size: Dp = 64.dp, content: @Composable () -> Unit = {}) {
    val spin = rememberBorderSpin(border)
    Box(
        modifier.size(size).avatarBorder(border, width = size * 0.11f, default = MaterialTheme.colorScheme.outline, spin = spin),
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.size(size * 0.7f).background(MaterialTheme.colorScheme.primaryContainer, CircleShape), contentAlignment = Alignment.Center) { content() }
    }
}

/** Slow rotation for gradient and star borders; 0 for plain ones. */
@Composable
fun rememberBorderSpin(border: AvatarBorder?): Float {
    if (border == null || border.style is BorderStyle.Solid) return 0f
    val t = rememberInfiniteTransition(label = "borderSpin")
    val angle by t.animateFloat(0f, 360f, infiniteRepeatable(tween(9000, easing = LinearEasing)), label = "angle")
    return angle
}

// ---------------- Coin reward overlay ----------------

/**
 * App-wide: every coin payout ([CoinWallet.rewards]) makes coins burst from the middle of the screen and fly into a
 * wallet that slides in at the top right; the wallet counts up as they land. Draws nothing the rest of the time and
 * never takes touches.
 */
@Composable
fun CoinRewardOverlay(modifier: Modifier = Modifier) {
    val queue = remember { mutableStateListOf<CoinReward>() }
    LaunchedEffect(Unit) { CoinWallet.rewards.collect { queue.add(it) } }
    val reward = queue.firstOrNull()
    if (reward != null) {
        // Keyed so two quick rewards play one after the other.
        androidx.compose.runtime.key(reward) {
            CoinFlight(reward, modifier) { queue.remove(reward) }
        }
    }
}

private const val FLYING_COINS = 10

@Composable
private fun CoinFlight(reward: CoinReward, modifier: Modifier, onDone: () -> Unit) {
    var walletVisible by remember { mutableStateOf(false) }
    var balance by remember { mutableIntStateOf(reward.balanceBefore) }
    val bounce = remember { Animatable(0f) }
    val flights = remember { List(FLYING_COINS) { Animatable(0f) } }
    var labelVisible by remember { mutableStateOf(false) }

    LaunchedEffect(reward) {
        delay(900) // let the result screen's stars pop first
        walletVisible = true
        labelVisible = true
        delay(250)
        val perCoin = reward.coins.toFloat() / FLYING_COINS
        flights.forEachIndexed { i, a ->
            launch {
                delay(i * 70L)
                a.animateTo(1f, tween(650, easing = FastOutSlowInEasing))
                balance = (reward.balanceBefore + perCoin * (i + 1)).roundToInt().coerceAtMost(reward.balanceAfter)
                bounce.snapTo(1f)
                bounce.animateTo(0f, spring(dampingRatio = 0.35f, stiffness = 500f))
            }
        }
        delay(FLYING_COINS * 70L + 900)
        balance = reward.balanceAfter
        delay(900)
        labelVisible = false
        walletVisible = false
        delay(400)
        onDone()
    }

    BoxWithConstraints(modifier.fillMaxSize()) {
        val density = LocalDensity.current
        val w = constraints.maxWidth.toFloat()
        val h = constraints.maxHeight.toFloat()
        val statusTop = with(density) { WindowInsets.statusBars.getTop(this).toFloat() }
        val start = Offset(w / 2f, h * 0.42f)
        val end = Offset(w - with(density) { 56.dp.toPx() }, statusTop + with(density) { 26.dp.toPx() })

        // "+30 koin" with the streak bonus, under the burst.
        AnimatedVisibility(
            visible = labelVisible,
            enter = scaleIn(spring(dampingRatio = 0.45f, stiffness = 400f)) + fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.Center).offset(y = 40.dp),
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    Modifier.background(CoinGold, CircleShape).padding(horizontal = 16.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CoinIcon(size = 24.dp)
                    Spacer(Modifier.width(6.dp))
                    Text("+${formatCoins(reward.coins)} koin", fontSize = 20.sp, fontWeight = FontWeight.Black, color = Color(0xFF1B2A4E))
                }
                if (reward.multiplier > 1.0) {
                    Text(
                        "🔥 Bonus streak ${reward.weeklyStreak} hari ${CoinRules.multiplierLabel(reward.multiplier)}",
                        style = MaterialTheme.typography.labelLarge,
                        color = Color.White,
                        modifier = Modifier.background(Color(0xFFE8572E), CircleShape).padding(horizontal = 12.dp, vertical = 4.dp),
                    )
                }
            }
        }

        // The flying coins: a curved path from the middle to the wallet, spreading out first.
        Canvas(Modifier.fillMaxSize()) {
            flights.forEachIndexed { i, a ->
                val t = a.value
                if (t <= 0f || t >= 1f) return@forEachIndexed
                val angle = 2 * PI * i / FLYING_COINS
                val spread = Offset(start.x + (cos(angle) * w * 0.22f).toFloat(), start.y + (sin(angle) * w * 0.16f).toFloat())
                val u = 1 - t
                // Quadratic Bézier: start → spread point → wallet.
                val p = Offset(
                    u * u * start.x + 2 * u * t * spread.x + t * t * end.x,
                    u * u * start.y + 2 * u * t * spread.y + t * t * end.y,
                )
                val r = with(density) { (14.dp - 6.dp * t).toPx() }
                drawCoin(p, r)
            }
        }

        AnimatedVisibility(
            visible = walletVisible,
            enter = slideInHorizontally { it * 2 } + fadeIn(),
            exit = slideOutHorizontally { it * 2 } + fadeOut(),
            modifier = Modifier.align(Alignment.TopEnd).windowInsetsPadding(WindowInsets.statusBars).padding(top = 10.dp, end = 16.dp),
        ) {
            WalletChip(coins = balance, bounce = bounce.value)
        }
    }
}

/** A coin that spins in place (store header, empty states). */
@Composable
fun SpinningCoin(modifier: Modifier = Modifier, size: Dp = 28.dp) {
    val t = rememberInfiniteTransition(label = "coinSpin")
    val s by t.animateFloat(1f, -1f, infiniteRepeatable(tween(900, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "s")
    CoinIcon(modifier.graphicsLayer { scaleX = s }, size)
}
