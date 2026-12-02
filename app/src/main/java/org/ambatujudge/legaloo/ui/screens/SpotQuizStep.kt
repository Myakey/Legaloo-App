package org.ambatujudge.legaloo.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.ambatujudge.legaloo.data.SpotDifference
import org.ambatujudge.legaloo.data.SpotScenes
import org.ambatujudge.legaloo.data.StepContent
import org.ambatujudge.legaloo.ui.theme.LegalooTheme
import kotlin.math.hypot

private val Found = Color(0xFF2E9E5B)
private val Missed = Color(0xFFD93A3A)
private val HintGold = Color(0xFFFAB826)
private val SkyBlue = Color(0xFFEAF3FF)
private val Pavement = Color(0xFFD8DCE6)
private val Asphalt = Color(0xFF59627A)
private val Ink = Color(0xFF1B2A4E)
private val SkinTone = Color(0xFFF2C29B)
private val HairBrown = Color(0xFF3B2A20)
private val SchoolNavy = Color(0xFF1F2F6B)

/** Seconds without finding a new difference before the "Minta petunjuk" button appears. */
private const val HINT_AFTER_SECONDS = 10

/** Scene aspect ratio (width / height). Tap areas below use x, y as fractions of the scene and r as a fraction of its width. */
private const val SCENE_RATIO = 4f / 3f

private class TapArea(val x: Float, val y: Float, val r: Float)

/** Where each spot of the STREET scene can be tapped. Matches the drawing in [drawStreetScene]. */
private val StreetAreas: Map<String, List<TapArea>> = mapOf(
    "PEDESTRIAN_LIGHT" to listOf(TapArea(0.36f, 0.145f, 0.05f), TapArea(0.45f, 0.52f, 0.05f)),
    "ZEBRA_CROSS" to listOf(TapArea(0.80f, 0.86f, 0.065f), TapArea(0.80f, 0.62f, 0.065f)),
    "RIDER_HELMET" to listOf(TapArea(0.22f, 0.545f, 0.04f)),
    "PASSENGER_HELMET" to listOf(TapArea(0.13f, 0.545f, 0.04f)),
    "UNDERAGE_RIDER" to listOf(TapArea(0.22f, 0.65f, 0.045f)),
    "PHONE_CROSSING" to listOf(TapArea(0.55f, 0.69f, 0.055f)),
)

private fun areasFor(scene: String): Map<String, List<TapArea>> = if (scene == SpotScenes.STREET) StreetAreas else emptyMap()

/**
 * Index of the unfound difference whose tap area contains [at] (closest one if several), or null.
 * [at] and the result use pixels of a scene [w] x [h].
 */
private fun hitDifference(spot: StepContent.Spot, found: Collection<Int>, at: Offset, w: Float, h: Float): Int? {
    val areas = areasFor(spot.scene)
    return spot.differences.indices
        .mapNotNull { i ->
            val d = areas[spot.differences[i].spot].orEmpty()
                .minOfOrNull { a -> hypot(at.x - a.x * w, at.y - a.y * h) / (a.r * w) } ?: return@mapNotNull null
            if (d <= 1f) i to d else null
        }
        .sortedWith(compareBy({ it.first in found }, { it.second }))
        .firstOrNull()?.first
}

/**
 * "Temukan Pelanggarannya": the scene is drawn twice. The top picture follows the rules, the bottom one breaks
 * every listed rule. Tapping a difference (in either picture) finds it; a tap anywhere else is a mistake.
 * The game ends when everything is found, or on a mistake with no chances left. [onFinish] gets the number found;
 * the answer is right only when all are found. [onHint] is called each time the child asks for a hint.
 */
@Composable
fun SpotQuizStep(spot: StepContent.Spot, foundCount: Int, checked: Boolean, onFinish: (Int) -> Unit, onHint: () -> Unit = {}) {
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val total = spot.differences.size
    val found = remember(spot) { mutableStateListOf<Int>() }
    var mistakes by remember(spot) { mutableIntStateOf(0) }
    val pops = remember(spot) { mutableStateMapOf<Int, Animatable<Float, *>>() }
    /** Wrong taps as scene fractions, with their fading animation. */
    val misses = remember(spot) { mutableStateListOf<Pair<Offset, Animatable<Float, *>>>() }
    val shake = remember { Animatable(0f) }
    val heartPop = remember { Animatable(1f) }
    val confetti = remember { Animatable(0f) }
    var finished by remember(spot) { mutableStateOf(false) }
    // Back on an already-checked step: show every difference as the explanation.
    val review = checked && !finished
    val allFound = found.size == total
    val chancesLeft = (spot.maxMistakes - mistakes).coerceAtLeast(0)

    var elapsed by remember(spot) { mutableIntStateOf(0) }
    var lastProgressAt by remember(spot) { mutableIntStateOf(0) }
    var hintIndex by remember(spot) { mutableIntStateOf(-1) }
    val canAskHint = !finished && !checked && hintIndex !in spot.differences.indices.filter { it !in found } &&
        hintSpotIndex(total, found, elapsed, lastProgressAt) >= 0
    val hintAlpha = remember { Animatable(0f) }
    LaunchedEffect(finished, checked) {
        while (!finished && !checked) { delay(1000); elapsed++ }
    }
    LaunchedEffect(hintIndex) {
        if (hintIndex >= 0) { hintAlpha.snapTo(0f); hintAlpha.animateTo(1f, tween(400)) } else hintAlpha.snapTo(0f)
    }

    LaunchedEffect(finished) {
        if (!finished) return@LaunchedEffect
        if (allFound) confetti.animateTo(1f, tween(900, easing = FastOutSlowInEasing))
        delay(if (allFound) 400 else 900) // time to see what was missed
        onFinish(found.size)
    }

    fun tap(at: Offset, w: Float, h: Float) {
        if (finished || checked) return
        val hit = hitDifference(spot, found, at, w, h)
        when {
            hit != null && hit in found -> Unit // already found
            hit != null -> {
                found += hit
                lastProgressAt = elapsed
                if (hintIndex == hit) hintIndex = -1
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                val a = Animatable(0f).also { pops[hit] = it }
                scope.launch { a.animateTo(1f, spring(dampingRatio = 0.45f, stiffness = 350f)) }
                if (found.size == total) finished = true
            }
            else -> {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                val a = Animatable(1f)
                misses += Offset(at.x / w, at.y / h) to a
                scope.launch { delay(500); a.animateTo(0f, tween(400)) }
                scope.launch { repeat(3) { shake.animateTo(1f, tween(40)); shake.animateTo(-1f, tween(40)) }; shake.animateTo(0f, tween(40)) }
                scope.launch { heartPop.snapTo(1.6f); heartPop.animateTo(1f, spring(dampingRatio = 0.4f)) }
                // Up to maxMistakes wrong taps are allowed; one more ends the game.
                if (mistakes >= spot.maxMistakes) finished = true else mistakes += 1
            }
        }
    }

    val pulse by rememberInfiniteTransition(label = "pulse").animateFloat(0.85f, 1.1f, infiniteRepeatable(tween(600), RepeatMode.Reverse), label = "pulse")
    val broken = remember(spot) { spot.differences.map { it.spot }.toSet() }

    /** Circles for found / missed / hinted differences and the wrong-tap crosses, drawn on both pictures. */
    fun DrawScope.drawMarks() {
        val areas = areasFor(spot.scene)
        spot.differences.forEachIndexed { i, d ->
            areas[d.spot].orEmpty().forEach { a ->
                val c = Offset(a.x * size.width, a.y * size.height)
                val r = a.r * size.width
                when {
                    i in found -> {
                        val t = pops[i]?.value ?: 1f
                        drawCircle(Found, r * (0.5f + 0.5f * t), c, style = Stroke(5f))
                        drawCircle(Found.copy(alpha = 0.15f * t), r * (0.5f + 0.5f * t), c)
                    }
                    review -> drawCircle(Found, r, c, style = Stroke(5f))
                    finished -> drawCircle(Missed, r * pulse, c, style = Stroke(5f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(14f, 10f))))
                    i == hintIndex -> {
                        val hr = r * 1.8f * pulse
                        drawCircle(HintGold.copy(alpha = 0.22f * hintAlpha.value), hr, c)
                        drawCircle(HintGold.copy(alpha = hintAlpha.value), hr, c, style = Stroke(5f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(14f, 10f))))
                    }
                }
            }
        }
        misses.forEach { (p, a) ->
            val c = Offset(p.x * size.width, p.y * size.height)
            val d = size.width * 0.03f
            val col = Missed.copy(alpha = a.value)
            drawLine(col, Offset(c.x - d, c.y - d), Offset(c.x + d, c.y + d), strokeWidth = 7f, cap = StrokeCap.Round)
            drawLine(col, Offset(c.x + d, c.y - d), Offset(c.x - d, c.y + d), strokeWidth = 7f, cap = StrokeCap.Round)
        }
    }

    Text(spot.instruction.ifBlank { "Temukan $total pelanggaran di gambar bawah!" }, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onBackground)
    Spacer(Modifier.height(6.dp))
    Text(
        if (checked || finished) "Lingkaran hijau = ditemukan, merah = terlewat." else "Bandingkan kedua gambar, lalu ketuk yang melanggar aturan. Hati-hati, salah ketuk mengurangi kesempatan!",
        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Spacer(Modifier.height(10.dp))
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Text(
            if (review) "Pembahasan" else "Ditemukan ${found.size}/$total",
            style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary,
        )
        if (!review) Text("⏱ ${formatSeconds(elapsed)}", style = MaterialTheme.typography.labelLarge, color = if (finished) Found else MaterialTheme.colorScheme.onSurfaceVariant)
        if (!review) Text(
            "❤".repeat(chancesLeft) + "🤍".repeat(spot.maxMistakes - chancesLeft),
            fontSize = 20.sp, modifier = Modifier.graphicsLayer { scaleX = heartPop.value; scaleY = heartPop.value },
        )
    }
    Spacer(Modifier.height(8.dp))

    Column(Modifier.graphicsLayer { translationX = shake.value * 10f }) {
        for (rulesBroken in listOf(false, true)) {
            Text(
                if (rulesBroken) "GAMBAR B · cari pelanggarannya" else "GAMBAR A · sesuai aturan",
                style = MaterialTheme.typography.labelMedium, color = if (rulesBroken) Missed else Found,
            )
            Spacer(Modifier.height(4.dp))
            Box(
                Modifier.fillMaxWidth().aspectRatio(SCENE_RATIO)
                    .clip(MaterialTheme.shapes.large)
                    .border(2.dp, if (rulesBroken) Missed.copy(alpha = 0.6f) else MaterialTheme.colorScheme.outline, MaterialTheme.shapes.large)
                    .semantics { contentDescription = if (rulesBroken) "Gambar dengan pelanggaran" else "Gambar yang sesuai aturan" },
            ) {
                Canvas(Modifier.matchParentSize().pointerInput(spot, checked) { detectTapGestures { tap(it, size.width.toFloat(), size.height.toFloat()) } }) {
                    drawStreetScene(if (rulesBroken) broken else emptySet())
                    drawMarks()
                    if (rulesBroken && confetti.value > 0f) drawConfetti(Offset(size.width / 2, size.height * 0.4f), confetti.value)
                }
                if (rulesBroken && finished) {
                    Text(
                        if (allFound) "Semua ketemu dalam ${formatSeconds(elapsed)}! 🎉" else "Kesempatan habis! 💔",
                        fontSize = 18.sp, fontWeight = FontWeight.Black, color = Color.White,
                        modifier = Modifier.align(Alignment.TopCenter).padding(top = 10.dp)
                            .background(if (allFound) Found else Missed, MaterialTheme.shapes.small).padding(horizontal = 12.dp, vertical = 4.dp),
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
        }
    }

    if (canAskHint) {
        TextButton(onClick = {
            hintIndex = hintSpotIndex(total, found, elapsed, lastProgressAt)
            lastProgressAt = elapsed
            onHint()
        }) { Text("💡 Minta petunjuk (maks. 2 bintang)") }
    } else if (hintIndex >= 0 && hintIndex !in found && !finished && !checked) {
        Text(
            "💡 Coba perhatikan area yang berkedip kuning.",
            fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Ink,
            modifier = Modifier.graphicsLayer { alpha = hintAlpha.value }
                .background(Color(0xFFFFF1CC), MaterialTheme.shapes.small)
                .border(2.dp, HintGold, MaterialTheme.shapes.small)
                .padding(horizontal = 10.dp, vertical = 6.dp),
        )
    }

    // What each found difference means (all of them in review, or after the game ends).
    val explained = spot.differences.withIndex().filter { (i, _) -> i in found || review || finished }
    if (explained.isNotEmpty()) {
        Spacer(Modifier.height(8.dp))
        explained.forEach { (i, d) -> DifferenceNote(d, found = i in found || review) }
    }

    if (checked) {
        Spacer(Modifier.height(8.dp))
        val correct = foundCount == total
        Text(
            if (correct) spot.feedbackCorrect else spot.feedbackWrong,
            style = MaterialTheme.typography.titleMedium, color = if (correct) Found else MaterialTheme.colorScheme.error,
        )
    }
}

@Composable
private fun DifferenceNote(d: SpotDifference, found: Boolean) {
    Column(
        Modifier.fillMaxWidth().padding(bottom = 8.dp)
            .clip(MaterialTheme.shapes.medium)
            .background((if (found) Found else Missed).copy(alpha = 0.08f))
            .border(2.dp, (if (found) Found else Missed).copy(alpha = 0.5f), MaterialTheme.shapes.medium)
            .padding(horizontal = 12.dp, vertical = 8.dp),
    ) {
        Text((if (found) "✅ " else "❌ ") + d.label, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
        if (d.explanation.isNotBlank()) Text(d.explanation, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/**
 * The difference a hint points at: the first one not found yet, once [HINT_AFTER_SECONDS] passed
 * without finding a new one. -1 if it isn't time yet or everything is found.
 */
internal fun hintSpotIndex(total: Int, found: Collection<Int>, elapsed: Int, lastProgressAt: Int, afterSeconds: Int = HINT_AFTER_SECONDS): Int {
    if (afterSeconds <= 0 || elapsed - lastProgressAt < afterSeconds) return -1
    return (0 until total).firstOrNull { it !in found } ?: -1
}

internal fun formatSeconds(s: Int) = "%d:%02d".format(s / 60, s % 60)

// ---------- Scene STREET ----------

/** Draws the street; every spot in [broken] is drawn in its rule-breaking version. */
private fun DrawScope.drawStreetScene(broken: Set<String>) {
    val w = size.width
    val h = size.height
    // Sky, building, trees.
    drawRect(SkyBlue, size = Size(w, h * 0.32f))
    drawCircle(HintGold, w * 0.045f, Offset(w * 0.93f, h * 0.09f))
    drawRect(Color(0xFFC9D3EA), topLeft = Offset(w * 0.5f, h * 0.05f), size = Size(w * 0.22f, h * 0.27f))
    for (row in 0 until 3) for (col in 0 until 3) {
        drawRect(Color(0xFFF7FAFF), topLeft = Offset(w * (0.52f + col * 0.07f), h * (0.08f + row * 0.075f)), size = Size(w * 0.04f, h * 0.045f))
    }
    for (tx in listOf(0.1f, 0.9f)) {
        drawRect(Color(0xFF8A5632), topLeft = Offset(w * (tx - 0.006f), h * 0.24f), size = Size(w * 0.012f, h * 0.14f))
        drawCircle(Color(0xFF8CC47E), h * 0.08f, Offset(w * tx, h * 0.22f))
    }
    // Sidewalks and road.
    drawRect(Pavement, topLeft = Offset(0f, h * 0.32f), size = Size(w, h * 0.12f))
    drawRect(Asphalt, topLeft = Offset(0f, h * 0.44f), size = Size(w, h * 0.40f))
    drawRect(Pavement, topLeft = Offset(0f, h * 0.84f), size = Size(w, h * 0.16f))
    var x = 0f
    while (x < w) {
        if (x + w * 0.06f < w * 0.38f || x > w * 0.62f) drawRect(Color.White, topLeft = Offset(x, h * 0.635f), size = Size(w * 0.06f, h * 0.01f))
        x += w * 0.1f
    }
    // Zebra crossing.
    var y = h * 0.46f
    while (y < h * 0.82f) { drawRect(Color.White, topLeft = Offset(w * 0.40f, y), size = Size(w * 0.20f, h * 0.03f)); y += h * 0.06f }

    // PEDESTRIAN_LIGHT: the light is green, or red while the child still crosses.
    drawPedestrianLight(red = "PEDESTRIAN_LIGHT" in broken)
    drawPerson(cx = w * 0.45f, feetY = h * 0.60f, height = h * 0.17f, shirt = Color(0xFFD93A3A), pants = Ink)

    // PHONE_CROSSING: someone on the zebra crossing, looking ahead or at a phone.
    drawPerson(cx = w * 0.55f, feetY = h * 0.81f, height = h * 0.23f, shirt = Color(0xFF7B4FB8), pants = Color(0xFF3A3F55), phone = "PHONE_CROSSING" in broken)

    // ZEBRA_CROSS: an adult waits on the sidewalk, or crosses in the middle of the road.
    if ("ZEBRA_CROSS" in broken) drawPerson(cx = w * 0.80f, feetY = h * 0.74f, height = h * 0.24f, shirt = Color(0xFF2E9E5B), pants = Ink)
    else drawPerson(cx = w * 0.80f, feetY = h * 0.97f, height = h * 0.24f, shirt = Color(0xFF2E9E5B), pants = Ink)

    // Motorbike waiting before the crossing, with a rider and a passenger.
    drawMotorbike()
    drawSeated(
        cx = w * 0.13f, helmet = if ("PASSENGER_HELMET" in broken) null else HintGold,
        shirt = Color(0xFF4FA3D9), pants = Color(0xFF3A3F55), reachX = w * 0.19f,
    )
    val underage = "UNDERAGE_RIDER" in broken
    drawSeated(
        cx = w * 0.22f, helmet = if ("RIDER_HELMET" in broken) null else Color(0xFF1F4FA3),
        shirt = if (underage) Color.White else Color(0xFF34495E), pants = if (underage) SchoolNavy else Color(0xFF2B2F42),
        reachX = w * 0.285f, schoolUniform = underage,
    )
}

private fun DrawScope.drawPedestrianLight(red: Boolean) {
    val w = size.width
    val h = size.height
    drawRect(Color(0xFF3A3F55), topLeft = Offset(w * 0.355f, h * 0.22f), size = Size(w * 0.01f, h * 0.2f))
    drawRoundRect(Color(0xFF2B2F42), topLeft = Offset(w * 0.33f, h * 0.06f), size = Size(w * 0.06f, h * 0.17f), cornerRadius = CornerRadius(8f))
    val r = w * 0.018f
    drawCircle(if (red) Color(0xFFFF4B4B) else Color(0xFF5A2323), r, Offset(w * 0.36f, h * 0.105f))
    drawCircle(if (red) Color(0xFF1F4A31) else Color(0xFF3DDC84), r, Offset(w * 0.36f, h * 0.185f))
}

/** A standing person facing the viewer, feet at [feetY]. With [phone] they look down at a phone held in both hands. */
private fun DrawScope.drawPerson(cx: Float, feetY: Float, height: Float, shirt: Color, pants: Color, phone: Boolean = false) {
    val hh = height
    val hip = feetY - hh * 0.42f
    val shoulder = feetY - hh * 0.74f
    val headR = hh * 0.13f
    val head = Offset(cx, feetY - hh * 0.86f)
    drawLine(pants, Offset(cx - hh * 0.06f, hip), Offset(cx - hh * 0.08f, feetY), strokeWidth = hh * 0.09f, cap = StrokeCap.Round)
    drawLine(pants, Offset(cx + hh * 0.06f, hip), Offset(cx + hh * 0.1f, feetY), strokeWidth = hh * 0.09f, cap = StrokeCap.Round)
    drawRoundRect(shirt, Offset(cx - hh * 0.13f, shoulder), Size(hh * 0.26f, hip - shoulder + hh * 0.04f), CornerRadius(hh * 0.06f))
    if (phone) {
        drawLine(shirt, Offset(cx - hh * 0.12f, shoulder + hh * 0.04f), Offset(cx - hh * 0.05f, shoulder + hh * 0.2f), strokeWidth = hh * 0.07f, cap = StrokeCap.Round)
        drawLine(shirt, Offset(cx + hh * 0.12f, shoulder + hh * 0.04f), Offset(cx + hh * 0.05f, shoulder + hh * 0.2f), strokeWidth = hh * 0.07f, cap = StrokeCap.Round)
        drawRoundRect(Ink, Offset(cx - hh * 0.07f, shoulder + hh * 0.06f), Size(hh * 0.14f, hh * 0.2f), CornerRadius(hh * 0.03f))
        drawRoundRect(Color(0xFFBFD3F5), Offset(cx - hh * 0.05f, shoulder + hh * 0.08f), Size(hh * 0.1f, hh * 0.15f), CornerRadius(hh * 0.02f))
    } else {
        drawLine(shirt, Offset(cx - hh * 0.15f, shoulder + hh * 0.05f), Offset(cx - hh * 0.19f, hip), strokeWidth = hh * 0.07f, cap = StrokeCap.Round)
        drawLine(shirt, Offset(cx + hh * 0.15f, shoulder + hh * 0.05f), Offset(cx + hh * 0.19f, hip), strokeWidth = hh * 0.07f, cap = StrokeCap.Round)
    }
    drawCircle(SkinTone, headR, head)
    drawArc(HairBrown, 180f, 180f, true, Offset(head.x - headR, head.y - headR), Size(headR * 2f, headR * 1.3f))
    // Eyes look ahead, or down at the phone.
    val eyeY = if (phone) head.y + headR * 0.45f else head.y + headR * 0.05f
    drawCircle(Ink, headR * 0.13f, Offset(head.x - headR * 0.35f, eyeY))
    drawCircle(Ink, headR * 0.13f, Offset(head.x + headR * 0.35f, eyeY))
}

private fun DrawScope.drawMotorbike() {
    val w = size.width
    val h = size.height
    for (cx in listOf(w * 0.09f, w * 0.29f)) {
        drawCircle(Ink, w * 0.04f, Offset(cx, h * 0.80f))
        drawCircle(Color(0xFFC5CDE2), w * 0.016f, Offset(cx, h * 0.80f))
    }
    drawRoundRect(Color(0xFFD93A3A), Offset(w * 0.08f, h * 0.70f), Size(w * 0.22f, h * 0.07f), CornerRadius(20f))
    drawRoundRect(Ink, Offset(w * 0.08f, h * 0.675f), Size(w * 0.17f, h * 0.035f), CornerRadius(10f))
    drawLine(Color(0xFF8D96AE), Offset(w * 0.29f, h * 0.80f), Offset(w * 0.28f, h * 0.63f), strokeWidth = w * 0.012f, cap = StrokeCap.Round)
    drawLine(Ink, Offset(w * 0.265f, h * 0.625f), Offset(w * 0.3f, h * 0.615f), strokeWidth = w * 0.01f, cap = StrokeCap.Round)
    drawCircle(Color(0xFFFFE07A), w * 0.012f, Offset(w * 0.305f, h * 0.70f))
}

/** Someone sitting on the motorbike, head at about (cx, 0.545h). [reachX] is where the arm reaches forward. */
private fun DrawScope.drawSeated(cx: Float, helmet: Color?, shirt: Color, pants: Color, reachX: Float, schoolUniform: Boolean = false) {
    val w = size.width
    val h = size.height
    val hipY = h * 0.70f
    val shoulderY = h * 0.59f
    // Leg down to the footrest; school shorts show the lower leg.
    drawLine(pants, Offset(cx, hipY), Offset(cx + w * 0.04f, h * 0.74f), strokeWidth = w * 0.022f, cap = StrokeCap.Round)
    drawLine(if (schoolUniform) SkinTone else pants, Offset(cx + w * 0.04f, h * 0.74f), Offset(cx + w * 0.035f, h * 0.79f), strokeWidth = w * 0.02f, cap = StrokeCap.Round)
    // Body.
    drawRoundRect(shirt, Offset(cx - w * 0.03f, shoulderY), Size(w * 0.06f, hipY - shoulderY), CornerRadius(12f))
    drawRoundRect(Color(0xFFD9DFEF), Offset(cx - w * 0.03f, shoulderY), Size(w * 0.06f, hipY - shoulderY), CornerRadius(12f), style = Stroke(2f))
    if (schoolUniform) {
        // SMP uniform: white shirt with a school badge and a navy tie.
        drawRect(SchoolNavy, topLeft = Offset(cx - w * 0.005f, shoulderY + h * 0.005f), size = Size(w * 0.01f, h * 0.05f))
        drawRect(HintGold, topLeft = Offset(cx + w * 0.01f, shoulderY + h * 0.02f), size = Size(w * 0.012f, h * 0.018f))
    }
    drawLine(shirt, Offset(cx + w * 0.02f, shoulderY + h * 0.02f), Offset(reachX, h * 0.625f), strokeWidth = w * 0.018f, cap = StrokeCap.Round)
    // Head.
    val hc = Offset(cx, h * 0.545f)
    val r = w * 0.03f
    drawCircle(SkinTone, r, hc)
    drawCircle(Ink, w * 0.004f, Offset(hc.x + r * 0.2f, hc.y))
    drawCircle(Ink, w * 0.004f, Offset(hc.x + r * 0.6f, hc.y))
    if (helmet != null) {
        drawArc(helmet, 180f, 180f, true, Offset(hc.x - r * 1.25f, hc.y - r * 1.3f), Size(r * 2.5f, r * 2.5f))
        drawRect(Ink, topLeft = Offset(hc.x - r * 1.25f, hc.y - r * 0.1f), size = Size(r * 2.5f, r * 0.2f))
    } else {
        drawArc(HairBrown, 180f, 180f, true, Offset(hc.x - r, hc.y - r), Size(r * 2f, r * 1.3f))
    }
}

// ---------- Sample & preview ----------

/** Same shape as the backend's seed step (course 4, level 4 "Detektif Jalan Raya"). */
internal val SampleSpotStreet = StepContent.Spot(
    instruction = "Temukan 4 pelanggaran di gambar kanan!",
    scene = SpotScenes.STREET,
    differences = listOf(
        SpotDifference("RIDER_HELMET", "Pengendara motor tanpa helm", "Pengemudi sepeda motor wajib memakai helm SNI (UU No. 22 Tahun 2009)."),
        SpotDifference("PEDESTRIAN_LIGHT", "Menyeberang saat lampu merah", "Pejalan kaki menyeberang saat lampu pejalan kaki hijau."),
        SpotDifference("PHONE_CROSSING", "Menyeberang sambil main HP", "Saat menyeberang, lihat kiri dan kanan, bukan layar HP."),
        SpotDifference("UNDERAGE_RIDER", "Anak SMP mengendarai motor", "SIM C baru bisa dimiliki pada usia 17 tahun."),
    ),
    maxMistakes = 3,
    feedbackCorrect = "Hebat, detektif! Semua pelanggaran ketemu.",
    feedbackWrong = "Belum semua ketemu. Ayo coba lagi!",
)

/** Run it with "Run Preview" in Android Studio to try it on an emulator or phone. */
@Preview(showBackground = true, widthDp = 395, heightDp = 1100)
@Composable
private fun SpotQuizDemoPreview() {
    LegalooTheme {
        var found by remember { mutableIntStateOf(-1) }
        var checked by remember { mutableStateOf(false) }
        var round by remember { mutableIntStateOf(0) }
        Column(Modifier.verticalScroll(rememberScrollState()).padding(20.dp)) {
            key(round) { SpotQuizStep(SampleSpotStreet, found, checked, onFinish = { found = it; checked = true }) }
            Spacer(Modifier.height(12.dp))
            TextButton(onClick = { found = -1; checked = false; round++ }) { Text("Ulangi") }
        }
    }
}
