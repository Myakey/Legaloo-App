package org.ambatujudge.legaloo.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.ambatujudge.legaloo.data.DragItem
import org.ambatujudge.legaloo.data.DragZone
import org.ambatujudge.legaloo.data.StepContent
import org.ambatujudge.legaloo.ui.theme.LegalooTheme
import org.ambatujudge.legaloo.data.DragScenes
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

// Kunci adegan & reaksi yang dikenali app (daftarnya di DragScenes). Step dengan scene tak dikenal dilewati saat parsing.
private const val SCENE_CROSSING = DragScenes.CROSSING_STREET
private const val REACTION_SAFE_CROSS = DragScenes.SAFE_CROSS
private const val REACTION_CAR_HONK = DragScenes.CAR_HONK
private const val SCENE_CLASSROOM = DragScenes.CLASSROOM
private const val REACTION_DROP_IN = DragScenes.DROP_IN

private val CorrectGreen = Color(0xFF2E9E5B)
private val Sky = Color(0xFFEAF3FF)
private val Sidewalk = Color(0xFFD8DCE6)
private val Curb = Color(0xFFB5BCCB)
private val Road = Color(0xFF59627A)
private val Navy = Color(0xFF1B2A4E)
private val Skin = Color(0xFFF2C29B)
private val Hair = Color(0xFF3B2A20)
private val Yellow = Color(0xFFFAB826)
private val ConfettiColors = listOf(Color(0xFFFAB826), Color(0xFF2E9E5B), Color(0xFF1F4FA3), Color(0xFFD93A3A), Color(0xFF7B4FB8))

/**
 * Soal interaktif: tarik tokoh ke salah satu zona. Begitu dilepas di zona, jawaban langsung dikunci ([onDrop])
 * dan animasi reaksi zona itu diputar. Zona juga bisa dipilih dengan mengetuk tombol di bawah adegan.
 */
@Composable
fun DragQuizStep(drag: StepContent.Drag, droppedZone: Int, checked: Boolean, onDrop: (Int) -> Unit) {
    Text(drag.question, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onBackground)
    Spacer(Modifier.height(6.dp))
    Text(
        if (checked) "Ketuk ▶ untuk melihat lagi apa yang terjadi." else "Tarik ${drag.item.label.ifBlank { "tokohnya" }} ke lokasi yang tepat.",
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Spacer(Modifier.height(12.dp))
    DragScene(drag, droppedZone, checked, onDrop)
    if (checked) {
        Spacer(Modifier.height(12.dp))
        val correct = drag.zones.getOrNull(droppedZone)?.correct == true
        Text(
            text = if (correct) drag.feedbackCorrect else drag.feedbackWrong,
            style = MaterialTheme.typography.titleMedium,
            color = if (correct) CorrectGreen else MaterialTheme.colorScheme.error,
        )
    }
}

@Composable
private fun DragScene(drag: StepContent.Drag, droppedZone: Int, checked: Boolean, onDrop: (Int) -> Unit) {
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val crossing = drag.scene == SCENE_CROSSING
    val classroom = drag.scene == SCENE_CLASSROOM
    val start = Offset(drag.item.startX, drag.item.startY)

    // Posisi kaki tokoh, dalam pecahan adegan.
    val kid = remember(drag) { Animatable(start, Offset.VectorConverter) }
    var dragging by remember { mutableStateOf(false) }
    val kidJump = remember { Animatable(0f) }
    val wiggle = remember { Animatable(0f) }
    val carX = remember { Animatable(-1f) }
    var carY by remember { mutableStateOf(0.6f) }
    var carFacesLeft by remember { mutableStateOf(false) }
    val carShake = remember { Animatable(0f) }
    val honk = remember { Animatable(0f) }
    val confetti = remember { Animatable(0f) }
    val redFlash = remember { Animatable(0f) }
    var lightGreen by remember { mutableStateOf(false) }
    var safeBadge by remember { mutableStateOf(false) }
    var replay by remember { mutableIntStateOf(0) }
    // DROP_IN: the item shrinks into its place; the bin lid opens and sparkles.
    val dropScale = remember { Animatable(1f) }
    val binOpen = remember { Animatable(0f) }
    val sparkle = remember { Animatable(0f) }

    fun zoneAt(p: Offset) = drag.zones.indexOfFirst { it.contains(p.x, p.y) }
    fun centerOf(z: DragZone) = Offset(z.x + z.w / 2, z.y + z.h * 0.6f)

    LaunchedEffect(checked, droppedZone, replay) {
        carX.snapTo(-1f); honk.snapTo(0f); confetti.snapTo(0f); redFlash.snapTo(0f); kidJump.snapTo(0f); wiggle.snapTo(0f)
        dropScale.snapTo(1f); binOpen.snapTo(0f); sparkle.snapTo(0f)
        lightGreen = false; safeBadge = false
        val zone = drag.zones.getOrNull(droppedZone)
        if (!checked || zone == null) { kid.snapTo(start); return@LaunchedEffect }
        if (replay > 0 || zoneAt(kid.value) != droppedZone) kid.snapTo(centerOf(zone))

        when {
            zone.correct && zone.reaction == REACTION_DROP_IN -> {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                val target = Offset(zone.x + zone.w / 2, zone.y + zone.h * 0.45f)
                val intoBin = zone.x > 0.6f // the bin is on the right; the shelf has no lid
                coroutineScope {
                    if (intoBin) launch { binOpen.animateTo(1f, spring(dampingRatio = 0.4f, stiffness = 400f)) }
                    launch { kidJump.animateTo(1f, tween(180)); kidJump.animateTo(0f, tween(220)) }
                    kid.animateTo(target, tween(420, easing = FastOutSlowInEasing))
                }
                dropScale.animateTo(0f, tween(260))
                coroutineScope {
                    launch { binOpen.animateTo(0f, spring(dampingRatio = 0.35f, stiffness = 500f)) }
                    if (intoBin) launch { sparkle.animateTo(1f, tween(600)) }
                }
                safeBadge = true
                confetti.animateTo(1f, tween(900, easing = FastOutSlowInEasing))
            }
            zone.correct -> {
                lightGreen = true
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                delay(250)
                coroutineScope {
                    // Berjalan menyeberang sambil sedikit bergoyang.
                    launch { kid.animateTo(Offset(kid.value.x, if (crossing) 0.95f else kid.value.y), tween(if (crossing) 1400 else 1, easing = LinearEasing)) }
                    launch { repeat(if (crossing) 7 else 0) { wiggle.animateTo(5f, tween(100)); wiggle.animateTo(-5f, tween(100)) }; wiggle.animateTo(0f, tween(80)) }
                }
                safeBadge = true
                confetti.animateTo(1f, tween(900, easing = FastOutSlowInEasing))
            }
            crossing && zone.reaction == REACTION_CAR_HONK -> {
                carY = kid.value.y
                carFacesLeft = kid.value.x < 0.5f // datang dari sisi yang masih ada ruang
                val stop = if (carFacesLeft) kid.value.x + 0.2f else kid.value.x - 0.2f
                carX.snapTo(if (carFacesLeft) 1.35f else -0.35f)
                coroutineScope {
                    launch { carX.animateTo(stop, tween(650, easing = FastOutSlowInEasing)) }
                    delay(430)
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    launch { honk.animateTo(1f, spring(dampingRatio = 0.35f, stiffness = 420f)) }
                    launch { kidJump.animateTo(1f, tween(160)); kidJump.animateTo(0f, spring(dampingRatio = 0.4f, stiffness = 300f)) }
                    launch { repeat(4) { wiggle.animateTo(14f, tween(60)); wiggle.animateTo(-14f, tween(60)) }; wiggle.animateTo(0f, tween(60)) }
                    launch { delay(200); repeat(3) { carShake.animateTo(1f, tween(40)); carShake.animateTo(-1f, tween(40)) }; carShake.animateTo(0f, tween(40)) }
                }
                delay(450)
                kid.animateTo(start, tween(650)) // lari kembali ke trotoar
                honk.animateTo(0f, tween(200))
                carX.animateTo(if (carFacesLeft) -0.4f else 1.4f, tween(900, easing = FastOutLinearInEasing))
            }
            else -> { // reaksi salah umum
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                coroutineScope {
                    launch { redFlash.animateTo(1f, tween(120)); redFlash.animateTo(0f, tween(500)) }
                    launch { repeat(4) { wiggle.animateTo(14f, tween(60)); wiggle.animateTo(-14f, tween(60)) }; wiggle.animateTo(0f, tween(60)) }
                }
                delay(300)
                kid.animateTo(start, spring(dampingRatio = 0.5f, stiffness = 200f))
            }
        }
    }

    BoxWithConstraints(
        modifier = Modifier.fillMaxWidth().aspectRatio(4f / 3f)
            .clip(MaterialTheme.shapes.large)
            .border(2.dp, MaterialTheme.colorScheme.outline, MaterialTheme.shapes.large)
            .semantics { contentDescription = drag.question },
    ) {
        val wPx = constraints.maxWidth.toFloat()
        val hPx = constraints.maxHeight.toFloat()
        val density = LocalDensity.current
        val spriteW = wPx * 0.11f
        val spriteH = spriteW * 1.7f
        val hovered = if (dragging) zoneAt(kid.value) else -1

        Canvas(Modifier.matchParentSize()) {
            when {
                crossing -> drawCrossingStreet(lightGreen)
                classroom -> drawClassroom(binOpen.value, sparkle.value)
                else -> drawRect(Sky)
            }
            if (dragging || (!crossing && !classroom)) drawZones(drag.zones, hovered, strong = !crossing && !classroom)
            if (carX.value > -0.9f) drawCar(carX.value * size.width + carShake.value * 4f, carY * size.height, carFacesLeft, skid = honk.value)
        }

        // Tokoh yang bisa ditarik.
        Canvas(
            modifier = Modifier
                .offset { IntOffset((kid.value.x * wPx - spriteW / 2).roundToInt(), (kid.value.y * hPx - spriteH).roundToInt()) }
                .size(with(density) { spriteW.toDp() }, with(density) { spriteH.toDp() })
                .graphicsLayer {
                    translationY = -kidJump.value * spriteH * 0.35f
                    rotationZ = wiggle.value
                    transformOrigin = TransformOrigin(0.5f, 1f)
                    scaleX = (if (dragging) 1.12f else 1f) * dropScale.value
                    scaleY = (if (dragging) 1.12f else 1f) * dropScale.value
                    alpha = dropScale.value.coerceIn(0f, 1f)
                }
                .pointerInput(checked, wPx, hPx) {
                    if (checked) return@pointerInput
                    var cur = kid.value // posisi terbaru, tidak menunggu snapTo selesai
                    detectDragGestures(
                        onDragStart = { cur = kid.value; dragging = true },
                        onDragEnd = {
                            dragging = false
                            val z = zoneAt(cur)
                            if (z >= 0) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onDrop(z)
                            } else scope.launch { kid.animateTo(start, spring(dampingRatio = 0.5f, stiffness = 300f)) }
                        },
                        onDragCancel = { dragging = false; scope.launch { kid.animateTo(start, spring()) } },
                        onDrag = { change, amount ->
                            change.consume()
                            cur = Offset((cur.x + amount.x / wPx).coerceIn(0.05f, 0.95f), (cur.y + amount.y / hPx).coerceIn(0.2f, 0.98f))
                            val target = cur
                            scope.launch { kid.snapTo(target) }
                        },
                    )
                },
        ) {
            when (drag.item.id) {
                "trash" -> drawTrash()
                "book" -> drawBook()
                else -> drawKid(scared = honk.value > 0.1f || redFlash.value > 0.1f)
            }
        }

        // Lapisan efek di atas tokoh.
        Canvas(Modifier.matchParentSize()) {
            if (confetti.value > 0f) drawConfetti(Offset(kid.value.x * size.width, kid.value.y * size.height - spriteH * 0.6f), confetti.value)
            if (redFlash.value > 0f) drawRect(Color.Red.copy(alpha = 0.18f * redFlash.value))
        }
        if (honk.value > 0.02f) {
            val front = if (carFacesLeft) carX.value - 0.2f else carX.value + 0.06f
            Text(
                "TIN! TIN!",
                fontSize = 20.sp, fontWeight = FontWeight.Black, color = Color(0xFFD93A3A),
                modifier = Modifier
                    .offset { IntOffset((front * wPx).roundToInt(), ((carY - 0.3f) * hPx).roundToInt()) }
                    .graphicsLayer { scaleX = honk.value; scaleY = honk.value; alpha = honk.value.coerceIn(0f, 1f); rotationZ = -8f }
                    .background(Color.White, MaterialTheme.shapes.small)
                    .padding(horizontal = 8.dp, vertical = 2.dp),
            )
        }
        if (safeBadge) {
            Text(
                if (classroom) "Tertib! 👍" else "Aman! 👍", fontSize = 18.sp, fontWeight = FontWeight.Black, color = Color.White,
                modifier = Modifier.align(Alignment.TopCenter).padding(top = 10.dp).background(CorrectGreen, MaterialTheme.shapes.small).padding(horizontal = 12.dp, vertical = 4.dp),
            )
        }
        if (crossing) {
            Text("SEKOLAH ➜", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Navy, modifier = Modifier.align(Alignment.BottomEnd).padding(8.dp))
        }
        if (checked) {
            Text(
                "▶", fontSize = 18.sp, color = Color.White,
                modifier = Modifier.align(Alignment.TopEnd).padding(8.dp).size(36.dp).clip(MaterialTheme.shapes.extraLarge)
                    .background(Navy.copy(alpha = 0.75f)).clickable { replay++ }.padding(top = 4.dp, start = 12.dp),
            )
        }
    }

    // Alternatif tanpa menarik (aksesibilitas): ketuk lokasinya.
    if (!checked) {
        Spacer(Modifier.height(10.dp))
        Text("Atau ketuk lokasinya:", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(6.dp))
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            drag.zones.forEachIndexed { i, zone ->
                Box(
                    modifier = Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium)
                        .border(2.dp, MaterialTheme.colorScheme.outline, MaterialTheme.shapes.medium)
                        .clickable { scope.launch { kid.animateTo(centerOf(zone), tween(450)); onDrop(i) } }
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                ) { Text(zone.label.ifBlank { "Lokasi ${i + 1}" }, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface) }
            }
        }
    }
}

// ---------- Gambar adegan ----------

private fun DrawScope.drawCrossingStreet(pedestrianGreen: Boolean) {
    val w = size.width
    val h = size.height
    drawRect(Sky, size = Size(w, h * 0.24f))
    // Pohon & gedung di kejauhan.
    drawRect(Color(0xFFC9D6EA), topLeft = Offset(w * 0.72f, h * 0.06f), size = Size(w * 0.22f, h * 0.18f))
    drawCircle(Color(0xFF8CC47E), h * 0.07f, Offset(w * 0.1f, h * 0.14f))
    drawRect(Color(0xFF8A5632), topLeft = Offset(w * 0.095f, h * 0.18f), size = Size(w * 0.012f, h * 0.06f))
    // Trotoar atas, jalan, trotoar bawah.
    drawRect(Sidewalk, topLeft = Offset(0f, h * 0.24f), size = Size(w, h * 0.14f))
    drawRect(Curb, topLeft = Offset(0f, h * 0.37f), size = Size(w, h * 0.012f))
    drawRect(Road, topLeft = Offset(0f, h * 0.38f), size = Size(w, h * 0.42f))
    drawRect(Curb, topLeft = Offset(0f, h * 0.80f), size = Size(w, h * 0.012f))
    drawRect(Sidewalk, topLeft = Offset(0f, h * 0.812f), size = Size(w, h * 0.19f))
    // Marka tengah (terputus di zebra cross).
    var x = 0f
    while (x < w) {
        if (x + w * 0.06f < w * 0.4f || x > w * 0.6f) drawRect(Color.White, topLeft = Offset(x, h * 0.585f), size = Size(w * 0.06f, h * 0.01f))
        x += w * 0.1f
    }
    // Zebra cross: garis melintang di x 40–60%.
    for (i in 0 until 7) drawRect(Color.White, topLeft = Offset(w * 0.41f, h * (0.395f + i * 0.058f)), size = Size(w * 0.18f, h * 0.032f))
    // Lampu pejalan kaki.
    drawRect(Navy, topLeft = Offset(w * 0.655f, h * 0.12f), size = Size(w * 0.01f, h * 0.24f))
    drawRoundRect(Color(0xFF2B2F42), topLeft = Offset(w * 0.63f, h * 0.04f), size = Size(w * 0.06f, h * 0.13f), cornerRadius = CornerRadius(8f))
    drawCircle(if (pedestrianGreen) Color(0xFF5A2323) else Color(0xFFFF4B4B), w * 0.017f, Offset(w * 0.66f, h * 0.075f))
    drawCircle(if (pedestrianGreen) Color(0xFF3DDC84) else Color(0xFF1F4A31), w * 0.017f, Offset(w * 0.66f, h * 0.135f))
}

private fun DrawScope.drawZones(zones: List<DragZone>, hovered: Int, strong: Boolean) {
    val dash = PathEffect.dashPathEffect(floatArrayOf(18f, 12f))
    zones.forEachIndexed { i, z ->
        val tl = Offset(z.x * size.width, z.y * size.height)
        val sz = Size(z.w * size.width, z.h * size.height)
        if (i == hovered) drawRoundRect(Color.White.copy(alpha = 0.28f), tl, sz, CornerRadius(16f))
        drawRoundRect(Color.White.copy(alpha = if (strong) 0.9f else 0.7f), tl, sz, CornerRadius(16f), style = Stroke(width = 4f, pathEffect = dash))
    }
}

/** Mobil dengan roda di [bottomY]; [cx] = pusat mobil. [skid] 0..1 menampilkan bekas rem. */
private fun DrawScope.drawCar(cx: Float, bottomY: Float, facesLeft: Boolean, skid: Float) {
    val w = size.width * 0.26f
    val h = size.height * 0.13f
    val left = cx - w / 2
    val top = bottomY - h
    val dir = if (facesLeft) -1f else 1f
    if (skid > 0f) {
        val tailX = cx - dir * w / 2
        for (dy in listOf(-0.02f, 0.0f)) drawLine(Color.Black.copy(alpha = 0.35f * skid.coerceIn(0f, 1f)), Offset(tailX, bottomY + dy * size.height), Offset(tailX - dir * size.width * 0.18f, bottomY + dy * size.height), strokeWidth = 6f, cap = StrokeCap.Round)
    }
    drawRoundRect(Yellow, Offset(left, top + h * 0.35f), Size(w, h * 0.5f), CornerRadius(18f))
    drawRoundRect(Yellow, Offset(left + w * 0.2f, top), Size(w * 0.55f, h * 0.45f), CornerRadius(14f))
    drawRoundRect(Color(0xFFBFE3FF), Offset(left + w * 0.27f, top + h * 0.07f), Size(w * 0.18f, h * 0.3f), CornerRadius(6f))
    drawRoundRect(Color(0xFFBFE3FF), Offset(left + w * 0.5f, top + h * 0.07f), Size(w * 0.18f, h * 0.3f), CornerRadius(6f))
    drawCircle(Color(0xFFFFF3B0), h * 0.08f, Offset(cx + dir * w * 0.46f, top + h * 0.52f))
    drawCircle(Navy, h * 0.16f, Offset(left + w * 0.24f, bottomY - h * 0.12f))
    drawCircle(Navy, h * 0.16f, Offset(left + w * 0.76f, bottomY - h * 0.12f))
}

private fun DrawScope.drawKid(scared: Boolean) {
    val w = size.width
    val h = size.height
    // Tas, kaki, celana merah (seragam SD), baju putih.
    drawRoundRect(Color(0xFF1F4FA3), Offset(w * 0.08f, h * 0.36f), Size(w * 0.22f, h * 0.22f), CornerRadius(8f))
    drawRect(Navy, Offset(w * 0.32f, h * 0.66f), Size(w * 0.14f, h * 0.28f))
    drawRect(Navy, Offset(w * 0.54f, h * 0.66f), Size(w * 0.14f, h * 0.28f))
    drawOval(Navy, Offset(w * 0.24f, h * 0.92f), Size(w * 0.26f, h * 0.07f))
    drawOval(Navy, Offset(w * 0.5f, h * 0.92f), Size(w * 0.26f, h * 0.07f))
    drawRoundRect(Color(0xFFC8343B), Offset(w * 0.26f, h * 0.56f), Size(w * 0.48f, h * 0.14f), CornerRadius(6f))
    drawRoundRect(Color.White, Offset(w * 0.22f, h * 0.33f), Size(w * 0.56f, h * 0.27f), CornerRadius(14f))
    drawRoundRect(Color(0xFFD9DFEF), Offset(w * 0.22f, h * 0.33f), Size(w * 0.56f, h * 0.27f), CornerRadius(14f), style = Stroke(2f))
    // Lengan: terangkat saat kaget.
    val armY = if (scared) h * 0.22f else h * 0.55f
    drawLine(Color.White, Offset(w * 0.24f, h * 0.38f), Offset(w * 0.06f, armY), strokeWidth = w * 0.11f, cap = StrokeCap.Round)
    drawLine(Color.White, Offset(w * 0.76f, h * 0.38f), Offset(w * 0.94f, armY), strokeWidth = w * 0.11f, cap = StrokeCap.Round)
    drawCircle(Skin, w * 0.06f, Offset(w * 0.06f, armY))
    drawCircle(Skin, w * 0.06f, Offset(w * 0.94f, armY))
    // Kepala.
    val hc = Offset(w * 0.5f, h * 0.18f)
    val r = w * 0.3f
    drawCircle(Skin, r, hc)
    drawArc(Hair, 180f, 180f, true, Offset(hc.x - r, hc.y - r), Size(r * 2, r * 1.3f))
    drawCircle(Navy, w * 0.035f, Offset(hc.x - r * 0.35f, hc.y + r * 0.1f))
    drawCircle(Navy, w * 0.035f, Offset(hc.x + r * 0.35f, hc.y + r * 0.1f))
    if (scared) drawOval(Navy, Offset(hc.x - r * 0.15f, hc.y + r * 0.35f), Size(r * 0.3f, r * 0.4f))
    else drawArc(Navy, 20f, 140f, false, Offset(hc.x - r * 0.35f, hc.y + r * 0.15f), Size(r * 0.7f, r * 0.5f), style = Stroke(3f, cap = StrokeCap.Round))
}

internal fun DrawScope.drawConfetti(origin: Offset, t: Float) {
    val n = 16
    for (i in 0 until n) {
        val a = 2 * PI * i / n
        val d = size.width * 0.28f * t
        val p = Offset(origin.x + (cos(a) * d).toFloat(), origin.y + (sin(a) * d).toFloat() + size.height * 0.1f * t * t)
        drawCircle(ConfettiColors[i % ConfettiColors.size].copy(alpha = 1f - t * 0.8f), size.width * (0.012f + 0.006f * (i % 3)), p)
    }
}

// ---------- Adegan kelas (CLASSROOM) ----------

private val Wall = Color(0xFFFFF4DE)
private val Floor = Color(0xFFE2B887)
private val FloorLine = Color(0xFFC99A66)
private val Wood = Color(0xFFA9714B)
private val WoodDark = Color(0xFF7E5034)
private val BinGreen = Color(0xFF2E9E5B)

/** Kelas: rak buku di kiri, jendela di atas tengah, meja di tengah, tempat sampah di kanan. [binOpen] 0..1 membuka tutupnya. */
private fun DrawScope.drawClassroom(binOpen: Float, sparkle: Float) {
    val w = size.width
    val h = size.height
    drawRect(Wall, size = Size(w, h * 0.62f))
    drawRect(Floor, topLeft = Offset(0f, h * 0.62f), size = Size(w, h * 0.38f))
    for (i in 1..4) drawLine(FloorLine, Offset(0f, h * (0.62f + i * 0.09f)), Offset(w, h * (0.62f + i * 0.09f)), strokeWidth = 2f)
    drawRect(Color(0xFFE9D9B8), topLeft = Offset(0f, h * 0.6f), size = Size(w, h * 0.025f))
    // Jendela dengan langit dan awan.
    drawRoundRect(Color.White, Offset(w * 0.37f, h * 0.06f), Size(w * 0.26f, h * 0.34f), CornerRadius(10f))
    drawRect(Color(0xFFBFE3FF), Offset(w * 0.385f, h * 0.08f), Size(w * 0.23f, h * 0.3f))
    drawCircle(Color.White, h * 0.04f, Offset(w * 0.45f, h * 0.18f))
    drawCircle(Color.White, h * 0.05f, Offset(w * 0.49f, h * 0.17f))
    drawRect(Color.White, Offset(w * 0.495f, h * 0.08f), Size(w * 0.01f, h * 0.3f))
    drawRect(Color.White, Offset(w * 0.385f, h * 0.225f), Size(w * 0.23f, h * 0.01f))
    // Jam dinding.
    drawCircle(Color.White, h * 0.05f, Offset(w * 0.78f, h * 0.14f))
    drawCircle(Navy, h * 0.05f, Offset(w * 0.78f, h * 0.14f), style = Stroke(3f))
    drawLine(Navy, Offset(w * 0.78f, h * 0.14f), Offset(w * 0.78f, h * 0.105f), strokeWidth = 3f)
    drawLine(Navy, Offset(w * 0.78f, h * 0.14f), Offset(w * 0.8f, h * 0.15f), strokeWidth = 3f)
    // Rak buku.
    drawRect(WoodDark, Offset(w * 0.03f, h * 0.2f), Size(w * 0.23f, h * 0.56f))
    drawRect(Wood, Offset(w * 0.045f, h * 0.22f), Size(w * 0.2f, h * 0.52f))
    val bookColors = listOf(Color(0xFFD93A3A), Color(0xFF1F4FA3), Color(0xFFFAB826), Color(0xFF2E9E5B), Color(0xFF7B4FB8))
    for (shelf in 0 until 3) {
        val y = h * (0.22f + shelf * 0.175f)
        drawRect(WoodDark, Offset(w * 0.045f, y + h * 0.15f), Size(w * 0.2f, h * 0.02f))
        // Rak tengah punya satu celah kosong untuk buku yang dikembalikan.
        for (b in 0 until 6) {
            if (shelf == 1 && b == 3) continue
            drawRect(bookColors[(b + shelf) % bookColors.size], Offset(w * (0.055f + b * 0.031f), y + h * (0.04f + (b % 2) * 0.015f)), Size(w * 0.025f, h * (0.11f - (b % 2) * 0.015f)))
        }
    }
    // Meja dan kursi.
    drawRoundRect(Wood, Offset(w * 0.34f, h * 0.55f), Size(w * 0.32f, h * 0.05f), CornerRadius(6f))
    drawRect(WoodDark, Offset(w * 0.36f, h * 0.6f), Size(w * 0.02f, h * 0.22f))
    drawRect(WoodDark, Offset(w * 0.62f, h * 0.6f), Size(w * 0.02f, h * 0.22f))
    drawRect(Color(0xFF8C5E3C), Offset(w * 0.38f, h * 0.6f), Size(w * 0.24f, h * 0.05f))
    drawRoundRect(Color(0xFF1F4FA3), Offset(w * 0.4f, h * 0.505f), Size(w * 0.07f, h * 0.045f), CornerRadius(4f))
    // Tempat sampah.
    val binLeft = w * 0.79f
    val binTop = h * 0.62f
    drawRoundRect(BinGreen, Offset(binLeft, binTop), Size(w * 0.14f, h * 0.26f), CornerRadius(10f))
    for (i in 1..3) drawLine(Color(0xFF237A46), Offset(binLeft + w * 0.035f * i, binTop + h * 0.04f), Offset(binLeft + w * 0.035f * i, binTop + h * 0.22f), strokeWidth = 3f)
    rotateLid(binOpen, Offset(binLeft, binTop)) {
        drawRoundRect(Color(0xFF237A46), Offset(binLeft - w * 0.01f, binTop - h * 0.035f), Size(w * 0.16f, h * 0.04f), CornerRadius(8f))
    }
    drawText("♻", Offset(binLeft + w * 0.07f, binTop + h * 0.15f), h * 0.07f)
    if (sparkle > 0f) {
        val n = 6
        for (i in 0 until n) {
            val a = 2 * PI * i / n
            val r = w * 0.09f * sparkle
            val c = Offset(binLeft + w * 0.07f + (cos(a) * r).toFloat(), binTop - h * 0.02f + (sin(a) * r * 0.7f).toFloat())
            drawCircle(Yellow.copy(alpha = 1f - sparkle), w * 0.012f, c)
        }
    }
}

private inline fun DrawScope.rotateLid(open: Float, pivot: Offset, block: DrawScope.() -> Unit) {
    withTransform({ rotate(-55f * open, pivot) }, block)
}

/** Simbol kecil tanpa font khusus: hanya lingkaran panah sederhana. */
private fun DrawScope.drawText(@Suppress("UNUSED_PARAMETER") symbol: String, center: Offset, size: Float) {
    drawCircle(Color.White.copy(alpha = 0.9f), size * 0.5f, center, style = Stroke(size * 0.12f))
    drawLine(Color.White.copy(alpha = 0.9f), Offset(center.x + size * 0.5f, center.y), Offset(center.x + size * 0.3f, center.y - size * 0.2f), strokeWidth = size * 0.12f, cap = StrokeCap.Round)
}

/** Bungkus jajan yang diremas. */
private fun DrawScope.drawTrash() {
    val w = size.width
    val h = size.height
    val c = Offset(w * 0.5f, h * 0.78f)
    drawOval(Color.Black.copy(alpha = 0.15f), Offset(w * 0.15f, h * 0.9f), Size(w * 0.7f, h * 0.08f))
    val path = Path().apply {
        moveTo(c.x - w * 0.38f, c.y)
        lineTo(c.x - w * 0.2f, c.y - h * 0.16f)
        lineTo(c.x + w * 0.05f, c.y - h * 0.2f)
        lineTo(c.x + w * 0.36f, c.y - h * 0.1f)
        lineTo(c.x + w * 0.3f, c.y + h * 0.12f)
        lineTo(c.x - w * 0.05f, c.y + h * 0.15f)
        lineTo(c.x - w * 0.32f, c.y + h * 0.1f)
        close()
    }
    drawPath(path, Color(0xFFF0629B))
    drawPath(path, Color(0xFFB8336E), style = Stroke(3f))
    drawLine(Color.White, Offset(c.x - w * 0.15f, c.y - h * 0.05f), Offset(c.x + w * 0.15f, c.y + h * 0.02f), strokeWidth = 4f, cap = StrokeCap.Round)
    drawLine(Color(0xFFFAB826), Offset(c.x - w * 0.1f, c.y + h * 0.06f), Offset(c.x + w * 0.2f, c.y - h * 0.08f), strokeWidth = 5f, cap = StrokeCap.Round)
}

/** Buku perpustakaan kelas. */
private fun DrawScope.drawBook() {
    val w = size.width
    val h = size.height
    drawOval(Color.Black.copy(alpha = 0.15f), Offset(w * 0.1f, h * 0.92f), Size(w * 0.8f, h * 0.07f))
    drawRoundRect(Color(0xFF1F4FA3), Offset(w * 0.12f, h * 0.48f), Size(w * 0.76f, h * 0.44f), CornerRadius(8f))
    drawRect(Color.White, Offset(w * 0.18f, h * 0.84f), Size(w * 0.66f, h * 0.06f))
    drawRect(Color(0xFF163B7D), Offset(w * 0.12f, h * 0.48f), Size(w * 0.1f, h * 0.44f))
    drawRoundRect(Color(0xFFFAB826), Offset(w * 0.32f, h * 0.58f), Size(w * 0.44f, h * 0.1f), CornerRadius(4f))
}

// ---------- Contoh & preview ----------

/** Contoh soal SD Bab 3 (lalu lintas). Juga dipakai sebagai acuan format JSON step DRAG. */
internal val SampleDragCrossing = StepContent.Drag(
    question = "Tarik Rina ke tempat menyeberang yang aman!",
    scene = SCENE_CROSSING,
    item = DragItem(id = "rina", label = "Rina", startX = 0.2f, startY = 0.36f),
    zones = listOf(
        DragZone("kiri", "Jalan sebelah kiri", x = 0.0f, y = 0.38f, w = 0.39f, h = 0.42f, correct = false, reaction = REACTION_CAR_HONK),
        DragZone("zebra", "Zebra cross", x = 0.4f, y = 0.38f, w = 0.2f, h = 0.42f, correct = true, reaction = REACTION_SAFE_CROSS),
        DragZone("kanan", "Jalan sebelah kanan", x = 0.61f, y = 0.38f, w = 0.39f, h = 0.42f, correct = false, reaction = REACTION_CAR_HONK),
    ),
    feedbackCorrect = "Benar! Menyeberanglah di zebra cross saat lampu pejalan kaki hijau.",
    feedbackWrong = "Hampir tertabrak! Menyeberang harus di zebra cross, bukan di sembarang tempat.",
)

/** Jalankan dengan Interactive Mode / "Run Preview" di Android Studio untuk mencoba drag di emulator atau HP. */
@Preview(showBackground = true, widthDp = 395, heightDp = 820)
@Composable
private fun DragQuizDemoPreview() {
    LegalooTheme {
        var zone by remember { mutableIntStateOf(-1) }
        var checked by remember { mutableStateOf(false) }
        Column(Modifier.verticalScroll(rememberScrollState()).padding(20.dp)) {
            DragQuizStep(SampleDragCrossing, zone, checked) { zone = it; checked = true }
            Spacer(Modifier.height(12.dp))
            TextButton(onClick = { zone = -1; checked = false }) { Text("Ulangi") }
        }
    }
}
