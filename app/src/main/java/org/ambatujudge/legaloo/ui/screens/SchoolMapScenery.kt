package org.ambatujudge.legaloo.ui.screens

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.ambatujudge.legaloo.data.LevelNode
import org.ambatujudge.legaloo.data.LevelState
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sign
import kotlin.math.sin
import kotlin.random.Random

/**
 * Geometry shared by the school map's rows and its painted scenery, so the road
 * always runs through the node centres. Rows are laid out top to bottom from [TopPad].
 */
internal object SchoolMapLayout {
    val TopPad = 104.dp
    /** Tall enough that the active node's "MULAI" badge clears the stars of the row above. */
    val RowHeight = 172.dp
    /** Node centre, measured from the top of its row (72dp node → 36dp). */
    val NodeCenterY = 36.dp
    /** Room under the last row for the school building at the end of the road. */
    val SchoolHeight = 236.dp

    /** A wide sine wave, like a game level map: 0, -66, -82, -36, 37, 82, 65, ... */
    fun xOffset(index: Int): Dp = (-sin(index * 0.9) * 84).dp
}

private class SceneryColors(
    val skyTop: Color, val skyBottom: Color, val sun: Color,
    val grass: Color, val grassDeep: Color, val hill: Color, val hillFar: Color, val tuft: Color,
    val roadEdge: Color, val road: Color, val roadDone: Color, val roadLine: Color,
    val cloud: Color, val trunk: Color, val leaf: Color, val leafLight: Color,
    val wall: Color, val wallShade: Color, val roof: Color, val roofShade: Color, val window: Color,
    val wood: Color, val woodDark: Color, val board: Color, val chalk: Color, val shadow: Color,
)

private val LightScenery = SceneryColors(
    skyTop = Color(0xFFCFE8FF), skyBottom = Color(0xFFEAF6FF), sun = Color(0xFFFFD45C),
    grass = Color(0xFFD4EDBE), grassDeep = Color(0xFFC2E3A6), hill = Color(0xFFB3DB93), hillFar = Color(0xFFC8E6AE), tuft = Color(0xFF9CCB7A),
    roadEdge = Color(0xFFE2C48A), road = Color(0xFFF6E6C0), roadDone = Color(0xFFFFD66B), roadLine = Color(0xE6FFFFFF),
    cloud = Color.White, trunk = Color(0xFF9C6B3F), leaf = Color(0xFF5DAE57), leafLight = Color(0xFF7FC66F),
    wall = Color(0xFFFFF4DE), wallShade = Color(0xFFF0DFC0), roof = Color(0xFFE2574C), roofShade = Color(0xFFB9433A), window = Color(0xFF8EC9F2),
    wood = Color(0xFFC98D52), woodDark = Color(0xFF9C6B3F), board = Color(0xFF2F6B4F), chalk = Color.White, shadow = Color(0x14000000),
)

private val DarkScenery = SceneryColors(
    skyTop = Color(0xFF0F1A3A), skyBottom = Color(0xFF172548), sun = Color(0xFFE9EDF7),
    grass = Color(0xFF183A35), grassDeep = Color(0xFF14322E), hill = Color(0xFF1F4A40), hillFar = Color(0xFF1B4038), tuft = Color(0xFF2C5E50),
    roadEdge = Color(0xFF4A3F2E), road = Color(0xFF5E523D), roadDone = Color(0xFF8A6E2E), roadLine = Color(0x80FFFFFF),
    cloud = Color(0xFF2B3A66), trunk = Color(0xFF6B4A2C), leaf = Color(0xFF2F7A4A), leafLight = Color(0xFF3D9159),
    wall = Color(0xFFCFC3AA), wallShade = Color(0xFFB3A78E), roof = Color(0xFFA8443C), roofShade = Color(0xFF7E322C), window = Color(0xFF4E7FB0),
    wood = Color(0xFF8E6439), woodDark = Color(0xFF6B4A2C), board = Color(0xFF1F4D39), chalk = Color(0xFFE8E8E8), shadow = Color(0x33000000),
)

private enum class Deco { TREE, BOOKS, BLACKBOARD, PENCIL, BUSH }

private val decoCycle = listOf(Deco.TREE, Deco.BOOKS, Deco.BLACKBOARD, Deco.PENCIL, Deco.BUSH, Deco.TREE)

/**
 * The painted school-yard behind the SD chapter 1 map: sky, hills, a winding dirt road through
 * every node (warm yellow up to the active node), school things beside the road and the school
 * at the end. Clouds drift and the flag waves; both only redraw the canvas, nothing recomposes.
 */
@Composable
internal fun SchoolMapScenery(levels: List<LevelNode>, modifier: Modifier = Modifier) {
    val c = if (MaterialTheme.colorScheme.background.luminance() < 0.5f) DarkScenery else LightScenery
    val measurer = rememberTextMeasurer()
    val abc = remember(measurer, c) {
        measurer.measure("A B C\n1+2=3", TextStyle(color = c.chalk, fontSize = 10.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, lineHeight = 12.sp))
    }
    val schoolSign = remember(measurer, c) { measurer.measure("SEKOLAH", TextStyle(color = c.chalk, fontSize = 9.sp, fontWeight = FontWeight.Bold)) }
    val chapterSign = remember(measurer) { measurer.measure("BAB 1", TextStyle(color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold)) }

    val transition = rememberInfiniteTransition(label = "scenery")
    val drift by transition.animateFloat(0f, 1f, infiniteRepeatable(tween(60_000, easing = LinearEasing)), label = "clouds")
    val wave by transition.animateFloat(0f, (2 * PI).toFloat(), infiniteRepeatable(tween(1_400, easing = LinearEasing)), label = "flag")

    val count = levels.size
    // First level not completed; == count when the whole chapter is done (road lit up to the school).
    val activeIndex = levels.indexOfFirst { it.state != LevelState.COMPLETED }.let { if (it < 0) count else it }

    Canvas(modifier) {
        val u = 1.dp.toPx()
        val w = size.width
        val cx = w / 2f
        val top = SchoolMapLayout.TopPad.toPx()
        val rowH = SchoolMapLayout.RowHeight.toPx()
        val schoolTop = top + count * rowH + 8 * u
        val stepsY = schoolTop + 172 * u

        drawBackdrop(c, u, top)
        drawSunAndClouds(c, u, drift)

        // Road: horizon → every node → round the side of the school → its front steps.
        val nodes = (0 until count).map { i -> Offset(cx + SchoolMapLayout.xOffset(i).toPx(), top + i * rowH + SchoolMapLayout.NodeCenterY.toPx()) }
        val start = Offset(cx + 24 * u, 62 * u)
        val tail = listOf(Offset(cx + 132 * u, schoolTop + 112 * u), Offset(cx, stepsY + 8 * u))
        val all = listOf(start) + nodes + tail
        val done = when {
            count == 0 -> emptyList()
            activeIndex >= count -> all
            else -> all.take(activeIndex + 2) // start + nodes[0..activeIndex]
        }
        drawRoad(c, u, all, done)

        // One school thing per row, on the side away from the node.
        for (i in 0 until count) {
            val off = SchoolMapLayout.xOffset(i).value
            val side = if (abs(off) < 20f) (if (i % 2 == 0) -1f else 1f) else -sign(off)
            val x = cx + side * (cx - 50 * u)
            val baseY = top + i * rowH + 92 * u
            when (decoCycle[i % decoCycle.size]) {
                Deco.TREE -> drawTree(c, u, x, baseY, 1f)
                Deco.BOOKS -> drawBooks(c, u, x, baseY)
                Deco.BLACKBOARD -> drawBlackboard(c, u, x, baseY, abc)
                Deco.PENCIL -> drawPencil(c, u, x, baseY - 14 * u, if (side < 0) -30f else 30f)
                Deco.BUSH -> drawBush(c, u, x, baseY)
            }
        }
        drawSignpost(c, u, cx + 82 * u, top + 70 * u, chapterSign)
        drawSchool(c, u, cx, schoolTop, wave, schoolSign)
    }
}

private fun DrawScope.drawBackdrop(c: SceneryColors, u: Float, top: Float) {
    val w = size.width
    val horizon = top - 4 * u
    drawRect(Brush.verticalGradient(listOf(c.skyTop, c.skyBottom), endY = horizon), size = Size(w, horizon + 40 * u))
    drawOval(c.hillFar, topLeft = Offset(-w * 0.2f, horizon - 52 * u), size = Size(w * 0.85f, 110 * u))
    drawOval(c.hill, topLeft = Offset(w * 0.38f, horizon - 40 * u), size = Size(w * 0.9f, 100 * u))
    drawRect(
        Brush.verticalGradient(listOf(c.grass, c.grassDeep), startY = horizon, endY = size.height),
        topLeft = Offset(0f, horizon), size = Size(w, size.height - horizon),
    )
    // Grass tufts and tiny flowers; a fixed seed keeps them still between frames.
    val rnd = Random(11)
    val n = ((size.height - horizon) / (22 * u)).toInt().coerceAtLeast(0)
    val flowers = listOf(Color.White, Color(0xFFF7A8C4), Color(0xFFFFE07A))
    repeat(n) {
        val x = rnd.nextFloat() * w
        val y = horizon + 12 * u + rnd.nextFloat() * (size.height - horizon - 12 * u)
        if (rnd.nextInt(4) == 0) {
            drawCircle(flowers[rnd.nextInt(flowers.size)].copy(alpha = 0.85f), 2.6f * u, Offset(x, y))
        } else {
            val s = 2f * u
            drawLine(c.tuft, Offset(x - 3 * s, y - 3 * s), Offset(x - s, y), 1.6f * u, StrokeCap.Round)
            drawLine(c.tuft, Offset(x, y - 4 * s), Offset(x, y), 1.6f * u, StrokeCap.Round)
            drawLine(c.tuft, Offset(x + 3 * s, y - 3 * s), Offset(x + s, y), 1.6f * u, StrokeCap.Round)
        }
    }
}

private fun DrawScope.drawSunAndClouds(c: SceneryColors, u: Float, drift: Float) {
    val w = size.width
    drawCircle(c.sun.copy(alpha = 0.25f), 28 * u, Offset(w - 48 * u, 36 * u))
    drawCircle(c.sun, 18 * u, Offset(w - 48 * u, 36 * u))
    val span = w + 160 * u
    listOf(Triple(0.08f, 26f, 0.9f), Triple(0.5f, 52f, 0.65f), Triple(0.8f, 22f, 1f)).forEach { (base, y, s) ->
        val x = ((base * w + drift * span) % span) - 80 * u
        val k = u * s
        drawCircle(c.cloud, 14 * k, Offset(x, y * u))
        drawCircle(c.cloud, 18 * k, Offset(x + 18 * k, y * u - 6 * k))
        drawCircle(c.cloud, 13 * k, Offset(x + 36 * k, y * u))
        drawRoundRect(c.cloud, topLeft = Offset(x, y * u - 2 * k), size = Size(36 * k, 15 * k), cornerRadius = CornerRadius(7 * k))
    }
}

/** Smooth S-curves: each segment leaves and enters its points vertically. */
private fun roadPath(points: List<Offset>, flatEnd: Boolean = false): Path = Path().apply {
    if (points.isEmpty()) return@apply
    moveTo(points[0].x, points[0].y)
    for (i in 1 until points.size) {
        val a = points[i - 1]
        val b = points[i]
        val midY = (a.y + b.y) / 2f
        if (flatEnd && i == points.lastIndex) cubicTo(a.x, b.y, (a.x + b.x) / 2f, b.y, b.x, b.y) else cubicTo(a.x, midY, b.x, midY, b.x, b.y)
    }
}

private fun DrawScope.drawRoad(c: SceneryColors, u: Float, all: List<Offset>, done: List<Offset>) {
    val path = roadPath(all, flatEnd = true)
    val round = { width: Float, effect: PathEffect? -> Stroke(width, cap = StrokeCap.Round, join = StrokeJoin.Round, pathEffect = effect) }
    drawPath(path, c.shadow, style = round(44 * u, null))
    drawPath(path, c.roadEdge, style = round(40 * u, null))
    drawPath(path, c.road, style = round(31 * u, null))
    if (done.size >= 2) drawPath(roadPath(done, flatEnd = done.size == all.size), c.roadDone, style = round(31 * u, null))
    drawPath(path, c.roadLine, style = round(3.5f * u, PathEffect.dashPathEffect(floatArrayOf(12 * u, 14 * u))))
}

private fun DrawScope.groundShadow(c: SceneryColors, x: Float, y: Float, halfW: Float, u: Float) =
    drawOval(c.shadow, topLeft = Offset(x - halfW, y - 5 * u), size = Size(halfW * 2, 10 * u))

private fun DrawScope.drawTree(c: SceneryColors, u: Float, x: Float, baseY: Float, s: Float) {
    val k = u * s
    groundShadow(c, x, baseY, 24 * k, u)
    drawRoundRect(c.trunk, topLeft = Offset(x - 5 * k, baseY - 32 * k), size = Size(10 * k, 32 * k), cornerRadius = CornerRadius(3 * k))
    drawCircle(c.leaf, 17 * k, Offset(x - 16 * k, baseY - 36 * k))
    drawCircle(c.leaf, 17 * k, Offset(x + 16 * k, baseY - 36 * k))
    drawCircle(c.leaf, 23 * k, Offset(x, baseY - 48 * k))
    drawCircle(c.leafLight, 9 * k, Offset(x - 8 * k, baseY - 57 * k))
    drawCircle(c.leafLight, 5 * k, Offset(x + 12 * k, baseY - 40 * k))
    // a couple of red fruits
    drawCircle(Color(0xFFE2574C), 3.2f * k, Offset(x + 6 * k, baseY - 30 * k))
    drawCircle(Color(0xFFE2574C), 3.2f * k, Offset(x - 14 * k, baseY - 44 * k))
}

private fun DrawScope.drawBush(c: SceneryColors, u: Float, x: Float, baseY: Float) {
    groundShadow(c, x, baseY, 30 * u, u)
    drawCircle(c.leaf, 14 * u, Offset(x - 16 * u, baseY - 10 * u))
    drawCircle(c.leaf, 14 * u, Offset(x + 16 * u, baseY - 10 * u))
    drawCircle(c.leafLight, 17 * u, Offset(x, baseY - 16 * u))
    listOf(Offset(-18f, -16f), Offset(-2f, -26f), Offset(12f, -14f), Offset(22f, -6f)).forEachIndexed { i, o ->
        val center = Offset(x + o.x * u, baseY + o.y * u)
        drawCircle(if (i % 2 == 0) Color(0xFFF7A8C4) else Color.White, 3.6f * u, center)
        drawCircle(Color(0xFFFFD45C), 1.5f * u, center)
    }
}

private fun DrawScope.drawBooks(c: SceneryColors, u: Float, x: Float, baseY: Float) {
    groundShadow(c, x, baseY, 32 * u, u)
    val colors = listOf(Color(0xFFE2574C), Color(0xFF3F7FD9), Color(0xFFF2B53A))
    colors.forEachIndexed { i, color ->
        val bw = (56 - i * 7) * u
        val bh = 12 * u
        val left = x - bw / 2 + (if (i == 1) 4 * u else 0f)
        val t = baseY - bh * (i + 1)
        drawRoundRect(color, topLeft = Offset(left, t), size = Size(bw, bh - 1 * u), cornerRadius = CornerRadius(3 * u))
        drawRect(Color(0xFFFFF8E6), topLeft = Offset(left + bw - 7 * u, t + 2 * u), size = Size(5 * u, bh - 5 * u))
        drawLine(Color.White.copy(alpha = 0.5f), Offset(left + 6 * u, t + bh / 2), Offset(left + bw - 14 * u, t + bh / 2), 1.2f * u)
    }
    // Apple for the teacher on top.
    val ay = baseY - 36 * u - 7 * u
    drawCircle(Color(0xFFE2574C), 7.5f * u, Offset(x - 3 * u, ay))
    drawCircle(Color(0xFFE2574C), 7.5f * u, Offset(x + 3 * u, ay))
    drawLine(c.trunk, Offset(x, ay - 6 * u), Offset(x + 1 * u, ay - 11 * u), 1.8f * u, StrokeCap.Round)
    drawOval(c.leaf, topLeft = Offset(x + 2 * u, ay - 13 * u), size = Size(8 * u, 4.5f * u))
}

private fun DrawScope.drawPencil(c: SceneryColors, u: Float, x: Float, y: Float, angle: Float) {
    groundShadow(c, x, y + 22 * u, 34 * u, u)
    rotate(angle, pivot = Offset(x, y)) {
        drawRect(Color(0xFFF29BB0), topLeft = Offset(x - 42 * u, y - 7 * u), size = Size(9 * u, 14 * u))
        drawRect(Color(0xFFB8BCC8), topLeft = Offset(x - 34 * u, y - 7 * u), size = Size(6 * u, 14 * u))
        drawRect(Color(0xFFF7C843), topLeft = Offset(x - 28 * u, y - 7 * u), size = Size(46 * u, 14 * u))
        drawRect(Color(0xFFE0A92A), topLeft = Offset(x - 28 * u, y - 1 * u), size = Size(46 * u, 2.5f * u))
        val tip = Path().apply { moveTo(x + 18 * u, y - 7 * u); lineTo(x + 34 * u, y); lineTo(x + 18 * u, y + 7 * u); close() }
        drawPath(tip, Color(0xFFF3D9A8))
        val lead = Path().apply { moveTo(x + 28 * u, y - 2.7f * u); lineTo(x + 34 * u, y); lineTo(x + 28 * u, y + 2.7f * u); close() }
        drawPath(lead, Color(0xFF3A3A48))
    }
}

private fun DrawScope.drawBlackboard(c: SceneryColors, u: Float, x: Float, baseY: Float, text: TextLayoutResult) {
    groundShadow(c, x, baseY, 30 * u, u)
    drawLine(c.woodDark, Offset(x - 26 * u, baseY), Offset(x - 14 * u, baseY - 74 * u), 4 * u, StrokeCap.Round)
    drawLine(c.woodDark, Offset(x + 26 * u, baseY), Offset(x + 14 * u, baseY - 74 * u), 4 * u, StrokeCap.Round)
    drawRoundRect(c.wood, topLeft = Offset(x - 36 * u, baseY - 82 * u), size = Size(72 * u, 50 * u), cornerRadius = CornerRadius(4 * u))
    drawRoundRect(c.board, topLeft = Offset(x - 31 * u, baseY - 77 * u), size = Size(62 * u, 40 * u), cornerRadius = CornerRadius(2 * u))
    drawText(text, topLeft = Offset(x - text.size.width / 2f, baseY - 57 * u - text.size.height / 2f))
    drawRect(c.chalk, topLeft = Offset(x + 18 * u, baseY - 35 * u), size = Size(8 * u, 2.5f * u))
}

private fun DrawScope.drawSignpost(c: SceneryColors, u: Float, x: Float, baseY: Float, text: TextLayoutResult) {
    groundShadow(c, x, baseY, 16 * u, u)
    drawRect(c.woodDark, topLeft = Offset(x - 3 * u, baseY - 52 * u), size = Size(6 * u, 52 * u))
    val bw = text.size.width + 22 * u
    val board = Path().apply {
        val l = x - bw / 2
        val t = baseY - 62 * u
        moveTo(l, t); lineTo(l + bw, t); lineTo(l + bw + 9 * u, t + 13 * u); lineTo(l + bw, t + 26 * u); lineTo(l, t + 26 * u); close()
    }
    drawPath(board, c.wood)
    drawPath(board, c.woodDark, style = Stroke(2 * u))
    drawText(text, topLeft = Offset(x - text.size.width / 2f, baseY - 49 * u - text.size.height / 2f))
}

private fun DrawScope.drawSchool(c: SceneryColors, u: Float, cx: Float, top: Float, wave: Float, sign: TextLayoutResult) {
    val bodyTop = top + 62 * u
    val bodyBottom = top + 160 * u

    // Fence on the left, behind the flag.
    val railY = bodyBottom - 6 * u
    val fenceEnd = cx - 104 * u
    if (fenceEnd > 0f) {
        drawLine(c.wall, Offset(0f, railY - 12 * u), Offset(fenceEnd, railY - 12 * u), 3 * u)
        drawLine(c.wall, Offset(0f, railY), Offset(fenceEnd, railY), 3 * u)
        var px = 6 * u
        while (px < fenceEnd) {
            drawRoundRect(c.wall, topLeft = Offset(px - 2.5f * u, railY - 22 * u), size = Size(5 * u, 26 * u), cornerRadius = CornerRadius(2.5f * u))
            px += 15 * u
        }
    }

    drawOval(c.shadow, topLeft = Offset(cx - 112 * u, bodyBottom - 4 * u), size = Size(224 * u, 14 * u))
    // Body and roof.
    drawRoundRect(c.wall, topLeft = Offset(cx - 100 * u, bodyTop), size = Size(200 * u, bodyBottom - bodyTop), cornerRadius = CornerRadius(4 * u))
    drawRect(c.wallShade, topLeft = Offset(cx - 100 * u, bodyBottom - 10 * u), size = Size(200 * u, 10 * u))
    val roof = Path().apply { moveTo(cx - 114 * u, bodyTop + 2 * u); lineTo(cx, top + 8 * u); lineTo(cx + 114 * u, bodyTop + 2 * u); close() }
    drawPath(roof, c.roof)
    drawRect(c.roofShade, topLeft = Offset(cx - 106 * u, bodyTop), size = Size(212 * u, 6 * u))
    // Clock in the gable.
    val clock = Offset(cx, top + 40 * u)
    drawCircle(Color.White, 12 * u, clock)
    drawCircle(c.roofShade, 12 * u, clock, style = Stroke(2.5f * u))
    drawLine(c.roofShade, clock, Offset(clock.x, clock.y - 7 * u), 2 * u, StrokeCap.Round)
    drawLine(c.roofShade, clock, Offset(clock.x + 5 * u, clock.y), 2 * u, StrokeCap.Round)
    // Name board.
    drawRoundRect(c.board, topLeft = Offset(cx - 34 * u, bodyTop + 10 * u), size = Size(68 * u, 18 * u), cornerRadius = CornerRadius(3 * u))
    drawText(sign, topLeft = Offset(cx - sign.size.width / 2f, bodyTop + 19 * u - sign.size.height / 2f))
    // Windows.
    listOf(-88f, -56f, 30f, 62f).forEach { dx ->
        val l = cx + dx * u
        val t = bodyTop + 40 * u
        drawRoundRect(c.window, topLeft = Offset(l, t), size = Size(26 * u, 24 * u), cornerRadius = CornerRadius(2 * u))
        drawLine(Color.White, Offset(l + 13 * u, t), Offset(l + 13 * u, t + 24 * u), 2 * u)
        drawLine(Color.White, Offset(l, t + 12 * u), Offset(l + 26 * u, t + 12 * u), 2 * u)
        drawRect(c.wallShade, topLeft = Offset(l - 2 * u, t + 24 * u), size = Size(30 * u, 3 * u))
    }
    // Door and steps.
    drawRoundRect(c.woodDark, topLeft = Offset(cx - 17 * u, bodyBottom - 50 * u), size = Size(34 * u, 50 * u), cornerRadius = CornerRadius(14 * u, 14 * u))
    drawRect(c.woodDark, topLeft = Offset(cx - 17 * u, bodyBottom - 30 * u), size = Size(34 * u, 30 * u))
    drawLine(c.wood, Offset(cx, bodyBottom - 46 * u), Offset(cx, bodyBottom), 1.5f * u)
    drawCircle(Color(0xFFFFD45C), 2.2f * u, Offset(cx + 7 * u, bodyBottom - 22 * u))
    drawRect(c.wallShade, topLeft = Offset(cx - 26 * u, bodyBottom), size = Size(52 * u, 6 * u))
    drawRect(c.wallShade, topLeft = Offset(cx - 32 * u, bodyBottom + 6 * u), size = Size(64 * u, 6 * u))

    drawBush(c, u, cx - 78 * u, bodyBottom + 10 * u)

    // Flag pole with a waving red-and-white flag.
    val poleX = cx - 128 * u
    val poleTop = top + 4 * u
    drawLine(Color(0xFFB8BCC8), Offset(poleX, bodyBottom + 10 * u), Offset(poleX, poleTop), 3 * u)
    drawCircle(Color(0xFFFFD45C), 3.5f * u, Offset(poleX, poleTop))
    val fw = 40 * u
    val fh = 13 * u
    val steps = 12
    fun flagBand(y0: Float, color: Color) {
        val p = Path()
        for (k in 0..steps) {
            val f = k / steps.toFloat()
            val dy = sin(wave + f * 4f) * 3f * u * f
            if (k == 0) p.moveTo(poleX, y0 + dy) else p.lineTo(poleX + f * fw, y0 + dy)
        }
        for (k in steps downTo 0) {
            val f = k / steps.toFloat()
            val dy = sin(wave + f * 4f) * 3f * u * f
            p.lineTo(poleX + f * fw, y0 + fh + dy)
        }
        p.close()
        drawPath(p, color)
    }
    flagBand(poleTop + 6 * u, Color(0xFFE23B3B))
    flagBand(poleTop + 6 * u + fh, Color(0xFFF7F7F7))
}
