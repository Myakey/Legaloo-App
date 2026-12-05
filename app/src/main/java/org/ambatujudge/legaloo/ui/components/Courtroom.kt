package org.ambatujudge.legaloo.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin
import kotlin.random.Random

/** Fixed courtroom palette: paper and wood look the same in light and dark theme, so text on them uses [Ink]. */
object Court {
    val WoodDeep = Color(0xFF3F2311)
    val WoodDark = Color(0xFF5E3719)
    val Wood = Color(0xFF8A5A33)
    val WoodLight = Color(0xFFB07A4C)
    val Wall = Color(0xFFF1E6CF)
    val WallShade = Color(0xFFDCCAA8)
    val Panel = Color(0xFF9C6A40)
    val Paper = Color(0xFFFFFCF3)
    val PaperEdge = Color(0xFFE4D8BC)
    val PaperLine = Color(0xFFC3D3EE)
    val Ink = Color(0xFF1B2A4E)
    val InkSoft = Color(0xFF5B6683)
    val InkBlue = Color(0xFF1F4FA3)
    val Manila = Color(0xFFF3D88F)
    val ManilaDark = Color(0xFFD9B55C)
    val Memo = Color(0xFFFFF1A6)
    val Slip = Color(0xFFE6EEFB)
    val Brass = Color(0xFFE0AA3E)
    val StampRed = Color(0xFFC62828)
    val StampGreen = Color(0xFF2E8B57)
    val Robe = Color(0xFF1E1E2A)
    val Clip = Color(0xFF9AA3B5)
}

// ---------------- Desk ----------------

/** The judge's wooden desk seen from above: grain lines and a soft vignette. */
fun Modifier.woodDesk(): Modifier = drawWithCache {
    val rnd = Random(11)
    val deskW = size.width
    val deskH = size.height
    val grains = buildList {
        var y = 0f
        while (y < deskH + 40f) {
            y += 14f + rnd.nextFloat() * 28f
            val amp = 3f + rnd.nextFloat() * 9f
            val wave = 180f + rnd.nextFloat() * 280f
            val phase = rnd.nextFloat() * 6.28f
            val path = Path().apply {
                moveTo(0f, y)
                var x = 0f
                while (x <= deskW) {
                    x += 24f
                    lineTo(x, y + amp * sin(x / wave * 6.28f + phase))
                }
            }
            val color = if (rnd.nextBoolean()) Court.WoodDark.copy(alpha = 0.16f + rnd.nextFloat() * 0.14f)
            else Court.WoodLight.copy(alpha = 0.2f + rnd.nextFloat() * 0.15f)
            add(Triple(path, color, 1f + rnd.nextFloat() * 2.5f))
        }
    }
    val base = Brush.verticalGradient(listOf(Court.WoodLight, Court.Wood, Court.WoodDark))
    val vignette = Brush.radialGradient(
        listOf(Color.Transparent, Color.Black.copy(alpha = 0.3f)),
        center = Offset(deskW / 2, deskH / 2), radius = max(size.maxDimension, 1f) * 0.75f,
    )
    onDrawBehind {
        drawRect(base)
        grains.forEach { (p, c, w) -> drawPath(p, c, style = Stroke(w)) }
        drawRect(vignette)
    }
}

// ---------------- Courtroom band ----------------

private val CrowdShirts = listOf(Color(0xFF3F6FB5), Color(0xFFB5523F), Color(0xFF4F8F5E), Color(0xFF7B4FB8), Color(0xFFCB8A2E), Color(0xFF41506E))
private val CrowdSkin = listOf(Color(0xFFF1C9A5), Color(0xFFD9A47A), Color(0xFFB57B52), Color(0xFF8D5A3B))
private val CrowdHair = listOf(Color(0xFF2B1B12), Color(0xFF4A3020), Color(0xFF1A1A1A), Color(0xFF6B4A2E))

/** What the judge sees from the bench: the back wall and the gallery, ending in the desk's front lip. */
@Composable
fun CourtroomBand(height: Dp, modifier: Modifier = Modifier) {
    val t = rememberInfiniteTransition(label = "crowd")
    val phase by t.animateFloat(0f, (2 * PI).toFloat(), infiniteRepeatable(tween(3200, easing = LinearEasing)), label = "bob")
    Canvas(modifier.fillMaxWidth().height(height)) {
        val w = size.width
        val lip = 12.dp.toPx()
        val floor = size.height - lip
        drawRect(Brush.verticalGradient(listOf(Court.Wall, Court.WallShade), endY = floor), size = Size(w, floor))
        // window light
        for (i in 0..2) {
            val x = w * (0.08f + i * 0.34f)
            val beam = Path().apply {
                moveTo(x, 0f); lineTo(x + w * 0.09f, 0f); lineTo(x + w * 0.2f, floor); lineTo(x + w * 0.11f, floor); close()
            }
            drawPath(beam, Color.White.copy(alpha = 0.22f))
        }
        // wainscot
        val wainTop = floor * 0.55f
        drawRect(Court.Panel, topLeft = Offset(0f, wainTop), size = Size(w, floor - wainTop))
        drawRect(Court.WoodDark, topLeft = Offset(0f, wainTop), size = Size(w, 3.dp.toPx()))
        val pw = w / 7f
        var px = 0f
        while (px < w) {
            drawRoundRect(
                Court.WoodDark.copy(alpha = 0.35f),
                topLeft = Offset(px + pw * 0.12f, wainTop + (floor - wainTop) * 0.2f),
                size = Size(pw * 0.76f, (floor - wainTop) * 0.6f),
                cornerRadius = CornerRadius(4f), style = Stroke(2f),
            )
            px += pw
        }
        // gallery: back row, its bench, front row
        drawCrowdRow(unit = 9.dp.toPx(), baseY = floor - 10.dp.toPx(), phase = phase, row = 0)
        drawRect(Court.WoodDark, topLeft = Offset(0f, floor - 12.dp.toPx()), size = Size(w, 6.dp.toPx()))
        drawCrowdRow(unit = 12.dp.toPx(), baseY = floor + 6.dp.toPx(), phase = phase, row = 1)
        // the desk's front lip
        drawRect(Court.WoodDeep, topLeft = Offset(0f, floor), size = Size(w, lip))
        drawRect(Court.WoodLight.copy(alpha = 0.7f), topLeft = Offset(0f, floor), size = Size(w, 2.dp.toPx()))
    }
}

private fun DrawScope.drawCrowdRow(unit: Float, baseY: Float, phase: Float, row: Int) {
    val w = size.width
    val count = max(3, (w / (unit * 3.4f)).toInt())
    val spacing = w / count
    for (i in 0 until count) {
        val x = spacing * (i + 0.5f) + if (row == 0) spacing * 0.5f else 0f
        if (abs(x - w / 2) < unit * 1.8f || x > w + unit) continue // the aisle
        val bob = sin(phase + i * 1.7f + row * 0.9f) * unit * 0.12f
        val seed = i * 7 + row * 3
        val top = baseY - unit * 1.1f + bob
        drawRoundRect(
            CrowdShirts[seed % CrowdShirts.size],
            topLeft = Offset(x - unit * 1.35f, top), size = Size(unit * 2.7f, unit * 1.8f), cornerRadius = CornerRadius(unit * 0.9f),
        )
        val head = Offset(x, top - unit * 0.85f)
        drawCircle(CrowdSkin[seed % CrowdSkin.size], unit, head)
        drawArc(
            CrowdHair[(seed / 2) % CrowdHair.size], 180f, 180f, useCenter = true,
            topLeft = Offset(head.x - unit, head.y - unit * 1.05f), size = Size(unit * 2f, unit * 1.5f),
        )
    }
}

// ---------------- Gavel ----------------

/**
 * A sound block with a gavel above it. [angle] is the gavel's tilt in degrees: 0 rests the head on the block,
 * positive lifts it. [impact] 0..1 draws the rings of a strike, [glow] 0..1 a brass halo saying "tap me".
 */
fun DrawScope.drawGavelScene(angle: Float, impact: Float, glow: Float) {
    val w = size.width
    val h = size.height
    val bx = w * 0.36f
    val blockTop = h * 0.7f
    val bw = h * 0.7f
    val bh = h * 0.17f
    if (glow > 0f) {
        val r = h * 0.62f
        drawCircle(
            Brush.radialGradient(listOf(Court.Brass.copy(alpha = 0.5f * glow), Color.Transparent), center = Offset(bx, blockTop), radius = r),
            radius = r, center = Offset(bx, blockTop),
        )
    }
    drawOval(Color.Black.copy(alpha = 0.25f), topLeft = Offset(bx - bw * 0.6f, blockTop + bh * 0.6f), size = Size(bw * 1.2f, bh * 0.7f))
    drawRoundRect(Court.WoodDeep, topLeft = Offset(bx - bw / 2, blockTop), size = Size(bw, bh), cornerRadius = CornerRadius(bh * 0.35f))
    drawRoundRect(Court.WoodDark, topLeft = Offset(bx - bw / 2, blockTop), size = Size(bw, bh * 0.55f), cornerRadius = CornerRadius(bh * 0.35f))
    if (impact > 0f && impact < 1f) {
        val a = 1f - impact
        for (k in 0..1) {
            val p = (impact - k * 0.18f).coerceAtLeast(0f)
            val rx = bw * 0.4f + p * w * 0.45f
            val ry = rx * 0.32f
            drawOval(Court.Brass.copy(alpha = a), topLeft = Offset(bx - rx, blockTop - ry), size = Size(rx * 2, ry * 2), style = Stroke(3.dp.toPx() * a + 1f))
        }
        for (s in 0 until 7) {
            val ang = PI + s * PI / 6
            val r1 = bw * 0.45f + impact * h * 0.3f
            val r2 = r1 + h * 0.16f * a
            drawLine(
                Court.Brass.copy(alpha = a),
                Offset(bx + (cos(ang) * r1).toFloat(), blockTop + (sin(ang) * r1 * 0.7f).toFloat()),
                Offset(bx + (cos(ang) * r2).toFloat(), blockTop + (sin(ang) * r2 * 0.7f).toFloat()),
                strokeWidth = 3.dp.toPx(), cap = StrokeCap.Round,
            )
        }
    }
    val headW = h * 0.26f
    val headH = h * 0.5f
    val cy = blockTop - headH / 2
    val pivot = Offset(w * 0.93f, cy)
    rotate(angle, pivot) {
        val handleH = h * 0.085f
        drawRoundRect(
            Brush.verticalGradient(listOf(Court.WoodLight, Court.Wood), startY = cy - handleH / 2, endY = cy + handleH / 2),
            topLeft = Offset(bx, cy - handleH / 2), size = Size(pivot.x - bx, handleH), cornerRadius = CornerRadius(handleH / 2),
        )
        drawCircle(Court.WoodDark, handleH * 0.75f, pivot)
        drawRoundRect(Court.WoodDark, topLeft = Offset(bx - headW / 2, cy - headH / 2), size = Size(headW, headH), cornerRadius = CornerRadius(headW * 0.3f))
        drawRoundRect(Court.Wood, topLeft = Offset(bx - headW * 0.32f, cy - headH / 2), size = Size(headW * 0.38f, headH), cornerRadius = CornerRadius(headW * 0.2f))
        drawRect(Court.Brass, topLeft = Offset(bx - headW / 2, cy - headH * 0.3f), size = Size(headW, headH * 0.08f))
        drawRect(Court.Brass, topLeft = Offset(bx - headW / 2, cy + headH * 0.22f), size = Size(headW, headH * 0.08f))
    }
}

// ---------------- Scales of justice ----------------

/** Scales whose beam tilts by [tilt] degrees; the pans keep hanging straight down. */
fun DrawScope.drawScales(tilt: Float, color: Color, accent: Color) {
    val w = size.width
    val h = size.height
    val cx = w / 2
    val top = h * 0.16f
    val baseY = h * 0.92f
    drawLine(color, Offset(cx, top), Offset(cx, baseY), strokeWidth = w * 0.04f, cap = StrokeCap.Round)
    drawRoundRect(color, topLeft = Offset(cx - w * 0.2f, baseY - h * 0.035f), size = Size(w * 0.4f, h * 0.07f), cornerRadius = CornerRadius(h * 0.03f))
    val arm = w * 0.36f
    val rad = tilt * PI / 180
    val left = Offset(cx - (arm * cos(rad)).toFloat(), top - (arm * sin(rad)).toFloat())
    val right = Offset(cx + (arm * cos(rad)).toFloat(), top + (arm * sin(rad)).toFloat())
    drawLine(color, left, right, strokeWidth = w * 0.03f, cap = StrokeCap.Round)
    for (end in listOf(left, right)) {
        val rimY = end.y + h * 0.34f
        val half = w * 0.13f
        drawLine(color, end, Offset(end.x - half, rimY), strokeWidth = 2.dp.toPx())
        drawLine(color, end, Offset(end.x + half, rimY), strokeWidth = 2.dp.toPx())
        drawArc(accent, 0f, 180f, useCenter = true, topLeft = Offset(end.x - half, rimY - h * 0.06f), size = Size(half * 2, h * 0.12f))
    }
    drawCircle(accent, w * 0.045f, Offset(cx, top))
}

// ---------------- Signature ----------------

/** A handwritten signature drawn up to [progress] 0..1 of its length. */
fun DrawScope.drawSignature(progress: Float, color: Color = Court.InkBlue) {
    if (progress <= 0f) return
    val w = size.width
    val h = size.height
    val path = Path().apply {
        moveTo(w * 0.04f, h * 0.7f)
        cubicTo(w * 0.12f, h * 0.02f, w * 0.2f, h * 0.05f, w * 0.18f, h * 0.75f)
        cubicTo(w * 0.17f, h * 0.98f, w * 0.3f, h * 0.3f, w * 0.36f, h * 0.55f)
        cubicTo(w * 0.42f, h * 0.8f, w * 0.46f, h * 0.2f, w * 0.55f, h * 0.5f)
        cubicTo(w * 0.62f, h * 0.75f, w * 0.7f, h * 0.35f, w * 0.78f, h * 0.5f)
        cubicTo(w * 0.86f, h * 0.65f, w * 0.9f, h * 0.3f, w * 0.97f, h * 0.4f)
    }
    val measure = PathMeasure()
    measure.setPath(path, false)
    val part = Path()
    measure.getSegment(0f, measure.length * progress.coerceIn(0f, 1f), part, true)
    drawPath(part, color, style = Stroke(2.2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
}

// ---------------- Judge avatar ----------------

/** "Pak Hakim": a friendly judge in a black robe. Clip the modifier to a circle. */
@Composable
fun JudgeAvatar(modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        drawRect(Court.Slip)
        drawArc(Court.Robe, 180f, 180f, useCenter = true, topLeft = Offset(w * 0.1f, h * 0.66f), size = Size(w * 0.8f, h * 0.7f))
        val jabot = Path().apply { moveTo(w * 0.42f, h * 0.68f); lineTo(w * 0.58f, h * 0.68f); lineTo(w * 0.5f, h * 0.88f); close() }
        drawPath(jabot, Color.White)
        val face = Offset(w / 2, h * 0.45f)
        drawCircle(Color(0xFFE9B98F), w * 0.22f, face)
        drawArc(Color(0xFFDADDE5), 160f, 220f, useCenter = false, topLeft = Offset(face.x - w * 0.25f, face.y - w * 0.27f), size = Size(w * 0.5f, w * 0.5f), style = Stroke(w * 0.07f))
        val eyeY = face.y - w * 0.02f
        drawCircle(Court.Ink, w * 0.065f, Offset(face.x - w * 0.085f, eyeY), style = Stroke(w * 0.022f))
        drawCircle(Court.Ink, w * 0.065f, Offset(face.x + w * 0.085f, eyeY), style = Stroke(w * 0.022f))
        drawLine(Court.Ink, Offset(face.x - w * 0.02f, eyeY), Offset(face.x + w * 0.02f, eyeY), strokeWidth = w * 0.02f)
        drawArc(Court.Ink, 20f, 140f, useCenter = false, topLeft = Offset(face.x - w * 0.08f, face.y + w * 0.02f), size = Size(w * 0.16f, w * 0.1f), style = Stroke(w * 0.025f, cap = StrokeCap.Round))
    }
}

// ---------------- Confetti ----------------

private val ConfettiColors = listOf(Color(0xFFFAB826), Color(0xFF2E9E5B), Color(0xFF1F4FA3), Color(0xFFD93A3A), Color(0xFF7B4FB8), Color(0xFF29B6F6))

private class ConfettiPiece(val angle: Float, val speed: Float, val color: Color, val sizeDp: Float, val spin: Float, val sway: Float)

/** One burst of confetti from the upper middle, played when [play] turns true. */
@Composable
fun ConfettiBurst(play: Boolean, modifier: Modifier = Modifier, seed: Int = 5) {
    val progress = remember { Animatable(0f) }
    LaunchedEffect(play) {
        if (play) {
            progress.snapTo(0f)
            progress.animateTo(1f, tween(2600, easing = LinearEasing))
        }
    }
    val pieces = remember(seed) {
        val r = Random(seed)
        List(80) {
            ConfettiPiece(
                angle = (-PI / 2 + (r.nextFloat() - 0.5f) * PI * 0.95f).toFloat(),
                speed = 0.5f + r.nextFloat() * 0.8f,
                color = ConfettiColors[r.nextInt(ConfettiColors.size)],
                sizeDp = 6f + r.nextFloat() * 6f,
                spin = (r.nextFloat() - 0.5f) * 1440f,
                sway = r.nextFloat() * 6.28f,
            )
        }
    }
    Canvas(modifier) {
        val t = progress.value
        if (t <= 0f || t >= 1f) return@Canvas
        val origin = Offset(size.width / 2, size.height * 0.3f)
        val reach = size.minDimension * 1.1f
        val fade = 1f - ((t - 0.7f) / 0.3f).coerceIn(0f, 1f)
        pieces.forEach { c ->
            val x = origin.x + cos(c.angle) * c.speed * reach * t + sin(t * 12f + c.sway) * 8.dp.toPx()
            val y = origin.y + sin(c.angle) * c.speed * reach * t + 1.5f * reach * t * t
            val s = c.sizeDp * density
            rotate(c.spin * t, Offset(x, y)) {
                drawRect(c.color.copy(alpha = fade), topLeft = Offset(x - s / 2, y - s * 0.3f), size = Size(s, s * 0.6f))
            }
        }
    }
}
