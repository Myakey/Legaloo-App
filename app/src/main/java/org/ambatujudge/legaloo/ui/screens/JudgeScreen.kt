package org.ambatujudge.legaloo.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Gavel
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Toll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.ambatujudge.legaloo.data.JUDGE_REASONING_MAX
import org.ambatujudge.legaloo.data.JudgeCase
import org.ambatujudge.legaloo.data.JudgeOption
import org.ambatujudge.legaloo.data.KeyPointResult
import org.ambatujudge.legaloo.ui.components.ConfettiBurst
import org.ambatujudge.legaloo.ui.components.Court
import org.ambatujudge.legaloo.ui.components.CourtroomBand
import org.ambatujudge.legaloo.ui.components.JudgeAvatar
import org.ambatujudge.legaloo.ui.components.LegalooButton
import org.ambatujudge.legaloo.ui.components.LoadStatus
import org.ambatujudge.legaloo.ui.components.drawGavelScene
import org.ambatujudge.legaloo.ui.components.drawScales
import org.ambatujudge.legaloo.ui.components.drawSignature
import org.ambatujudge.legaloo.ui.components.woodDesk
import org.ambatujudge.legaloo.ui.theme.LegalooTheme
import org.ambatujudge.legaloo.viewmodel.JudgeOutcome
import org.ambatujudge.legaloo.viewmodel.JudgePhase
import org.ambatujudge.legaloo.viewmodel.JudgeUiState
import org.ambatujudge.legaloo.viewmodel.JudgeViewModel

private val Gold = Color(0xFFFAB826)
private val Serif = FontFamily.Serif
private val StrikeEasing = CubicBezierEasing(0.55f, 0f, 1f, 0.45f)
private val CardTilt = listOf(-1.4f, 1.1f, -0.7f, 1.5f)
private val FolderTilt = listOf(-1.2f, 0.9f, -0.5f, 1.3f)
private val GradingLines = listOf("Membaca alasanmu…", "Mencocokkan poin kunci…", "Menimbang keadilan…", "Menyiapkan putusan…")

private typealias FloatAnim = Animatable<Float, AnimationVector1D>

private class JudgeActions(
    val onOpen: (Int) -> Unit,
    val onChoose: (Int) -> Unit,
    val onCheck: () -> Unit,
    val onReasoningChange: (String) -> Unit,
    val onSendReasoning: () -> Unit,
    val onSendVerdictOnly: () -> Unit,
    val onReplay: () -> Unit,
    val onDone: () -> Unit,
)

/**
 * Judge Mode of one chapter, seen from the judge's bench: the case files on the desk, then the case paper,
 * verdict cards, the gavel, the written verdict and the result.
 */
@Composable
fun JudgeScreen(viewModel: JudgeViewModel, onClose: () -> Unit, modifier: Modifier = Modifier) {
    val state by viewModel.state.collectAsState()
    val inCase = state.current != null
    BackHandler(enabled = inCase) { viewModel.closeCase() }
    val actions = remember(viewModel) {
        JudgeActions(
            onOpen = viewModel::openCase,
            onChoose = viewModel::chooseVerdict,
            onCheck = viewModel::checkVerdict,
            onReasoningChange = viewModel::onReasoningChange,
            onSendReasoning = viewModel::sendReasoning,
            onSendVerdictOnly = viewModel::sendVerdictOnly,
            onReplay = viewModel::replay,
            onDone = viewModel::closeCase,
        )
    }
    val bandHeight by animateDpAsState(if (inCase) 104.dp else 150.dp, tween(450, easing = FastOutSlowInEasing), label = "band")

    Column(modifier.fillMaxSize().woodDesk().imePadding()) {
        Box(Modifier.fillMaxWidth()) {
            CourtroomBand(bandHeight)
            TopRow(
                title = state.current?.title ?: "Jadi Hakim",
                tokensLeft = state.tokensLeft,
                onBack = { if (inCase) viewModel.closeCase() else onClose() },
            )
        }
        when {
            state.isLoading || (state.loadError != null && state.cases.isEmpty()) ->
                Box(Modifier.padding(20.dp).fillMaxWidth().height(260.dp).background(MaterialTheme.colorScheme.surface, MaterialTheme.shapes.large)) {
                    LoadStatus(error = if (state.isLoading) null else state.loadError, onRetry = viewModel::load)
                }
            state.cases.isEmpty() ->
                MemoNote(Modifier.padding(24.dp)) {
                    Text("Belum ada kasus untuk bab ini.", style = MaterialTheme.typography.titleMedium, color = Court.Ink)
                }
            else -> AnimatedContent(
                targetState = state,
                contentKey = { it.caseId },
                transitionSpec = {
                    if (targetState.caseId != null) {
                        (slideInVertically(tween(420)) { it / 3 } + fadeIn(tween(300))) togetherWith
                            (scaleOut(tween(300), targetScale = 0.9f) + fadeOut(tween(250)))
                    } else {
                        (scaleIn(tween(350), initialScale = 0.92f) + fadeIn(tween(300))) togetherWith
                            (slideOutVertically(tween(350)) { it / 3 } + fadeOut(tween(250)))
                    }
                },
                modifier = Modifier.weight(1f).fillMaxWidth(),
                label = "judgeScene",
            ) { s ->
                if (s.current != null) CaseView(s, actions) else CaseList(s.cases, actions.onOpen)
            }
        }
    }
}

// ---------------- Shared pieces ----------------

/** An entrance that runs once when first composed: 0 → 1 after [delayMillis]. Read `.value` in graphicsLayer. */
@Composable
private fun rememberEntrance(delayMillis: Int, spec: AnimationSpec<Float> = spring(dampingRatio = 0.62f, stiffness = 260f)): FloatAnim {
    val a = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        delay(delayMillis.toLong())
        a.animateTo(1f, spec)
    }
    return a
}

private suspend fun FloatAnim.shakeOnce(px: Float) {
    for (k in listOf(1f, -0.8f, 0.6f, -0.4f, 0.2f, 0f)) animateTo(k * px, tween(45))
}

/** A sheet of paper lying on the desk. */
private fun Modifier.paper(shape: Shape = RoundedCornerShape(6.dp), color: Color = Court.Paper): Modifier =
    this.shadow(6.dp, shape).background(color, shape).border(1.dp, Court.PaperEdge, shape)

@Composable
private fun TopRow(title: String, tokensLeft: Int?, onBack: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier.size(38.dp).shadow(3.dp, CircleShape).background(Court.Paper, CircleShape).clip(CircleShape).clickable(onClick = onBack),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Kembali", tint = Court.Ink, modifier = Modifier.size(22.dp))
        }
        Spacer(Modifier.width(12.dp))
        AnimatedContent(
            targetState = title,
            transitionSpec = { (slideInVertically { -it } + fadeIn()) togetherWith (slideOutVertically { it } + fadeOut()) },
            modifier = Modifier.weight(1f),
            label = "judgeTitle",
        ) {
            Text(it, style = MaterialTheme.typography.titleLarge, color = Court.Ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (tokensLeft != null) {
            Row(
                Modifier.shadow(3.dp, MaterialTheme.shapes.medium).background(Court.Paper, MaterialTheme.shapes.medium)
                    .padding(horizontal = 10.dp, vertical = 5.dp)
                    .semantics(mergeDescendants = true) { contentDescription = "Token Hakim: $tokensLeft" },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Filled.Toll, contentDescription = null, tint = Color(0xFFB7791F), modifier = Modifier.size(18.dp))
                AnimatedContent(
                    targetState = tokensLeft,
                    transitionSpec = { (slideInVertically { it } + fadeIn()) togetherWith (slideOutVertically { -it } + fadeOut()) },
                    label = "tokens",
                ) { Text(" $it", style = MaterialTheme.typography.titleSmall, color = Court.Ink) }
            }
        }
    }
}

/** A yellow sticky note taped to the desk. */
@Composable
private fun MemoNote(modifier: Modifier = Modifier, rotation: Float = -1f, color: Color = Court.Memo, content: @Composable ColumnScope.() -> Unit) {
    Box(modifier.fillMaxWidth().graphicsLayer { rotationZ = rotation }) {
        Column(
            Modifier.fillMaxWidth().padding(top = 8.dp).shadow(5.dp, RoundedCornerShape(4.dp)).background(color, RoundedCornerShape(4.dp))
                .padding(start = 18.dp, end = 18.dp, top = 20.dp, bottom = 16.dp),
            content = content,
        )
        Box(
            Modifier.align(Alignment.TopCenter).size(width = 86.dp, height = 20.dp).graphicsLayer { rotationZ = -4f }
                .background(Color.White.copy(alpha = 0.55f), RoundedCornerShape(2.dp)),
        )
    }
}

@Composable
private fun InfoSlip(text: String) {
    MemoNote(rotation = 0.6f, color = Court.Slip) {
        Row(verticalAlignment = Alignment.Top) {
            Icon(Icons.Filled.Info, contentDescription = null, tint = Court.InkBlue, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
            Text(text, style = MaterialTheme.typography.bodyMedium, color = Court.Ink)
        }
    }
}

/** A rubber stamp; [progress] 0..1 slams it down from above. */
@Composable
private fun Stamp(text: String, color: Color, modifier: Modifier = Modifier, rotation: Float = -12f, progress: () -> Float = { 1f }) {
    Text(
        text,
        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Black, letterSpacing = 2.sp, fontFamily = Serif),
        color = color,
        modifier = modifier
            .graphicsLayer {
                val p = progress()
                alpha = p.coerceIn(0f, 1f)
                val s = 2.4f - 1.4f * p
                scaleX = s; scaleY = s
                rotationZ = rotation
            }
            .background(Court.Paper.copy(alpha = 0.85f), RoundedCornerShape(6.dp))
            .border(2.5.dp, color, RoundedCornerShape(6.dp))
            .padding(horizontal = 10.dp, vertical = 3.dp),
    )
}

@Composable
private fun StarRow(stars: Int, size: Int, emptyColor: Color) {
    Row {
        for (i in 0 until 3) {
            Icon(
                Icons.Filled.Star, contentDescription = if (i == 0) "$stars dari 3 bintang" else null,
                tint = if (i < stars) Gold else emptyColor, modifier = Modifier.size(size.dp),
            )
        }
    }
}

// ---------------- Case list: folders on the desk ----------------

@Composable
private fun CaseList(cases: List<JudgeCase>, onOpen: (Int) -> Unit) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        val intro = rememberEntrance(0)
        MemoNote(
            Modifier.graphicsLayer {
                val p = intro.value
                alpha = p.coerceIn(0f, 1f)
                scaleX = 0.8f + 0.2f * p; scaleY = 0.8f + 0.2f * p
            },
            rotation = -1.5f,
        ) {
            Text("Kamu hakimnya hari ini!", style = MaterialTheme.typography.titleMedium, color = Court.Ink)
            Spacer(Modifier.height(4.dp))
            Text(
                "Buka berkas, baca kasusnya, pilih kartu putusan, lalu ketuk palu. Menilai alasan memakai 1 Token Hakim.",
                style = MaterialTheme.typography.bodyMedium, color = Court.InkSoft,
            )
        }
        cases.forEachIndexed { i, case -> CaseFolder(i, case) { onOpen(case.id) } }
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun CaseFolder(index: Int, case: JudgeCase, onOpen: () -> Unit) {
    val enter = rememberEntrance(120 + index * 90)
    val open = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val pressScale by animateFloatAsState(if (pressed) 0.97f else 1f, label = "folderPress")
    val tilt = FolderTilt[index % FolderTilt.size]
    Box(
        Modifier.fillMaxWidth()
            .graphicsLayer {
                val p = enter.value
                alpha = p.coerceIn(0f, 1f)
                translationX = (1f - p) * size.width * 0.6f
                rotationZ = tilt * (1f - open.value) + (1f - p) * 10f
                val s = pressScale * (1f + open.value * 0.06f)
                scaleX = s; scaleY = s
                translationY = -open.value * 10.dp.toPx()
            }
            .drawBehind { drawFolder() }
            .clickable(interactionSource = source, indication = null, role = Role.Button) {
                if (open.isRunning) return@clickable
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                scope.launch {
                    open.animateTo(1f, tween(220, easing = FastOutSlowInEasing))
                    onOpen()
                    open.snapTo(0f)
                }
            }
            .padding(start = 16.dp, end = 16.dp, top = 30.dp, bottom = 16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(46.dp).background(Court.Paper, CircleShape).border(2.dp, Court.ManilaDark, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Filled.Gavel, contentDescription = null, tint = Court.WoodDark)
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    "BERKAS PERKARA ${index + 1}",
                    style = MaterialTheme.typography.labelMedium.copy(letterSpacing = 1.sp, fontFamily = Serif, fontWeight = FontWeight.Bold),
                    color = Court.WoodDark,
                )
                Text(case.title, style = MaterialTheme.typography.titleMedium, color = Court.Ink)
            }
            StarRow(case.bestStars, size = 18, emptyColor = Court.ManilaDark)
        }
        if (case.bestStars >= 3) {
            Stamp("TUNTAS", Court.StampGreen, Modifier.align(Alignment.TopEnd).offset(x = 4.dp, y = (-26).dp), rotation = 10f)
        }
    }
}

private fun DrawScope.drawFolder() {
    val r = 14.dp.toPx()
    val bodyTop = 16.dp.toPx()
    val tabX = 14.dp.toPx()
    val tabW = 110.dp.toPx()
    drawRoundRect(
        Color.Black.copy(alpha = 0.28f),
        topLeft = Offset(3.dp.toPx(), bodyTop + 5.dp.toPx()), size = Size(size.width, size.height - bodyTop), cornerRadius = CornerRadius(r),
    )
    drawRoundRect(Court.ManilaDark, topLeft = Offset(tabX, 0f), size = Size(tabW, bodyTop + r), cornerRadius = CornerRadius(8.dp.toPx()))
    val paperX = tabX + tabW + 8.dp.toPx()
    drawRoundRect(Court.Paper, topLeft = Offset(paperX, 5.dp.toPx()), size = Size(size.width - paperX - 14.dp.toPx(), bodyTop), cornerRadius = CornerRadius(3.dp.toPx()))
    drawLine(Court.PaperLine, Offset(paperX + 8.dp.toPx(), 10.dp.toPx()), Offset(size.width - 26.dp.toPx(), 10.dp.toPx()), strokeWidth = 1.dp.toPx())
    drawRoundRect(
        Brush.verticalGradient(listOf(Court.Manila, Court.ManilaDark.copy(alpha = 0.9f)), startY = bodyTop, endY = size.height * 1.4f),
        topLeft = Offset(0f, bodyTop), size = Size(size.width, size.height - bodyTop), cornerRadius = CornerRadius(r),
    )
    drawRoundRect(
        Court.ManilaDark, topLeft = Offset(0f, bodyTop), size = Size(size.width, size.height - bodyTop),
        cornerRadius = CornerRadius(r), style = Stroke(1.5.dp.toPx()),
    )
}

// ---------------- One case ----------------

@Composable
private fun CaseView(state: JudgeUiState, actions: JudgeActions) {
    val shake = remember { Animatable(0f) }
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().graphicsLayer { translationX = shake.value }) {
            AnimatedContent(
                targetState = state,
                contentKey = { it.phase == JudgePhase.RESULT },
                transitionSpec = { (fadeIn(tween(350)) + scaleIn(tween(350), initialScale = 0.96f)) togetherWith fadeOut(tween(200)) },
                modifier = Modifier.weight(1f).fillMaxWidth(),
                label = "caseStage",
            ) { s ->
                val outcome = s.outcome
                val case = s.current
                if (s.phase == JudgePhase.RESULT && outcome != null && case != null) ResultScene(case, outcome, shake)
                else CaseScene(s, actions)
            }
            BottomBar(state, actions, shake)
        }
        AnimatedVisibility(visible = state.phase == JudgePhase.GRADING, enter = fadeIn(), exit = fadeOut()) {
            GradingOverlay(Modifier.animateEnterExit(enter = scaleIn(spring(0.6f, 300f), initialScale = 0.7f)))
        }
    }
}

@Composable
private fun CaseScene(state: JudgeUiState, actions: JudgeActions) {
    val case = state.current ?: return
    val checked = state.phase != JudgePhase.CHOOSE
    val scroll = rememberScrollState()
    val density = LocalDensity.current
    var memoY by remember { mutableIntStateOf(0) }
    LaunchedEffect(checked) {
        if (checked) {
            delay(1500) // let the stamps land first
            scroll.animateScrollTo((memoY - with(density) { 24.dp.roundToPx() }).coerceAtLeast(0), tween(600, easing = FastOutSlowInEasing))
        }
    }
    Column(Modifier.fillMaxSize().verticalScroll(scroll).padding(horizontal = 18.dp, vertical = 14.dp)) {
        CaseFile(case)
        Spacer(Modifier.height(20.dp))
        Text("Kartu putusan", style = MaterialTheme.typography.titleMedium, color = Court.Paper)
        Text(
            if (checked) "Putusan sudah diketuk." else "Ketuk satu kartu, lalu ketuk palu di bawah.",
            style = MaterialTheme.typography.bodyMedium, color = Court.Paper.copy(alpha = 0.8f),
        )
        Spacer(Modifier.height(8.dp))
        case.options.forEachIndexed { i, option ->
            VerdictCard(i, option, selected = i == state.verdict, checked = checked) { actions.onChoose(i) }
        }
        AnimatedVisibility(
            visible = checked,
            enter = slideInHorizontally(spring(0.7f, 200f)) { -it } + fadeIn(tween(300, delayMillis = 250)),
            modifier = Modifier.onPlaced { memoY = it.positionInParent().y.toInt() },
        ) {
            Column {
                Spacer(Modifier.height(14.dp))
                ClerkMemo(state.verdictCorrect, case.explanation)
            }
        }
        AnimatedVisibility(
            visible = checked,
            enter = fadeIn(tween(300, delayMillis = 450)) + slideInVertically(tween(500, delayMillis = 450, easing = FastOutSlowInEasing)) { it / 2 },
        ) {
            Column {
                state.message?.let {
                    Spacer(Modifier.height(14.dp))
                    InfoSlip(it)
                }
                if (state.canReason) VerdictLetter(case, state, actions.onReasoningChange)
            }
        }
        Spacer(Modifier.height(16.dp))
    }
}

/** The case paper, clipped together, slides onto the desk. */
@Composable
private fun CaseFile(case: JudgeCase) {
    val enter = rememberEntrance(60, spring(0.7f, 180f))
    val text = rememberEntrance(350, tween(500))
    Box(
        Modifier.fillMaxWidth().graphicsLayer {
            val p = enter.value
            alpha = p.coerceIn(0f, 1f)
            translationY = (1f - p) * -160.dp.toPx()
            rotationZ = -1.2f - (1f - p) * 8f
        },
    ) {
        Column(Modifier.fillMaxWidth().padding(top = 12.dp).paper().padding(start = 20.dp, end = 18.dp, top = 38.dp, bottom = 18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "BERKAS PERKARA",
                    style = MaterialTheme.typography.labelLarge.copy(letterSpacing = 2.sp, fontFamily = Serif, fontWeight = FontWeight.Bold),
                    color = Court.StampRed, modifier = Modifier.weight(1f),
                )
                Text("No. ${if (case.position > 0) case.position else case.id}/HKM", style = MaterialTheme.typography.labelMedium.copy(fontFamily = Serif), color = Court.InkSoft)
            }
            Spacer(Modifier.height(6.dp))
            Box(Modifier.fillMaxWidth().height(1.5.dp).background(Court.PaperEdge))
            Column(Modifier.graphicsLayer { alpha = text.value }) {
                Spacer(Modifier.height(10.dp))
                Text(case.title, style = MaterialTheme.typography.titleMedium.copy(fontFamily = Serif, fontWeight = FontWeight.Bold), color = Court.Ink)
                Spacer(Modifier.height(6.dp))
                Text(case.scenario, style = MaterialTheme.typography.bodyLarge.copy(fontSize = 16.sp, lineHeight = 25.sp), color = Court.Ink)
            }
        }
        PaperClip(Modifier.align(Alignment.TopStart).padding(start = 24.dp).size(width = 20.dp, height = 44.dp))
    }
}

@Composable
private fun PaperClip(modifier: Modifier) {
    Canvas(modifier) {
        val s = Stroke(2.5.dp.toPx())
        drawRoundRect(Court.Clip, size = size, cornerRadius = CornerRadius(size.width / 2), style = s)
        drawRoundRect(
            Court.Clip, topLeft = Offset(size.width * 0.25f, size.height * 0.22f), size = Size(size.width * 0.5f, size.height * 0.62f),
            cornerRadius = CornerRadius(size.width / 4), style = s,
        )
    }
}

/** One verdict as a playing card, dealt onto the desk. Tap lifts it; after the gavel it gets stamped. */
@Composable
private fun VerdictCard(index: Int, option: JudgeOption, selected: Boolean, checked: Boolean, onClick: () -> Unit) {
    val deal = rememberEntrance(420 + index * 120, spring(0.68f, 210f))
    val lift by animateFloatAsState(if (selected && !checked) 1f else 0f, spring(0.5f, 400f), label = "lift")
    val showRight = checked && option.correct
    val showWrong = checked && selected && !option.correct
    val dim by animateFloatAsState(if (checked && !showRight && !showWrong) 0.5f else 1f, tween(400), label = "dim")
    val accent by animateColorAsState(
        when {
            showRight -> Court.StampGreen
            showWrong -> Court.StampRed
            selected -> Court.InkBlue
            else -> Court.PaperEdge
        },
        label = "cardAccent",
    )
    val stamp = remember { Animatable(0f) }
    val haptic = LocalHapticFeedback.current
    LaunchedEffect(showRight, showWrong) {
        if (showRight || showWrong) {
            delay(if (showWrong) 150 else 420)
            stamp.animateTo(1f, tween(240, easing = FastOutSlowInEasing))
            haptic.performHapticFeedback(if (showRight) HapticFeedbackType.Confirm else HapticFeedbackType.Reject)
        }
    }
    val shape = RoundedCornerShape(16.dp)
    val tilt = CardTilt[index % CardTilt.size]
    val source = remember { MutableInteractionSource() }
    Box(
        Modifier.fillMaxWidth().padding(vertical = 7.dp)
            .graphicsLayer {
                val p = deal.value
                alpha = p.coerceIn(0f, 1f) * dim
                translationX = (1f - p) * size.width * 0.8f
                translationY = (1f - p) * 120.dp.toPx() - lift * 10.dp.toPx()
                rotationZ = tilt * (1f - lift) + (1f - p) * 22f
                val s = 1f + lift * 0.035f
                scaleX = s; scaleY = s
                shadowElevation = (3f + lift * 12f).dp.toPx()
                this.shape = shape
            }
            .background(Court.Paper, shape)
            .border(if (selected || showRight) 3.dp else 1.5.dp, accent, shape)
            .clickable(interactionSource = source, indication = null, enabled = !checked, role = Role.RadioButton) {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onClick()
            }
            .semantics { this.selected = selected }
            .padding(14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(36.dp).background(if (selected || showRight) accent else Court.PaperEdge, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    ('A' + index).toString(),
                    style = MaterialTheme.typography.titleMedium.copy(fontFamily = Serif, fontWeight = FontWeight.Bold),
                    color = if (selected || showRight) Color.White else Court.Ink,
                )
            }
            Spacer(Modifier.width(12.dp))
            Text(option.text, style = MaterialTheme.typography.bodyLarge.copy(fontSize = 16.sp), color = Court.Ink, modifier = Modifier.weight(1f))
        }
        if (showRight || showWrong) {
            Stamp(
                if (showRight) "TEPAT" else "KURANG TEPAT",
                if (showRight) Court.StampGreen else Court.StampRed,
                Modifier.align(Alignment.TopEnd).offset(x = 6.dp, y = (-30).dp),
                rotation = if (showRight) -10f else 8f,
                progress = { stamp.value },
            )
        }
    }
}

@Composable
private fun ClerkMemo(correct: Boolean, explanation: String) {
    val color = if (correct) Court.StampGreen else Court.StampRed
    MemoNote(rotation = 1.2f) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(if (correct) Icons.Filled.CheckCircle else Icons.Filled.Cancel, contentDescription = null, tint = color, modifier = Modifier.size(24.dp))
            Spacer(Modifier.width(8.dp))
            Text(if (correct) "Putusanmu tepat!" else "Putusan ini kurang tepat.", style = MaterialTheme.typography.titleMedium, color = color)
        }
        if (explanation.isNotBlank()) {
            Spacer(Modifier.height(10.dp))
            Text("Catatan Panitera", style = MaterialTheme.typography.labelLarge.copy(fontFamily = Serif, fontWeight = FontWeight.Bold), color = Court.WoodDark)
            Spacer(Modifier.height(2.dp))
            Text(explanation, style = MaterialTheme.typography.bodyLarge, color = Court.Ink)
        }
    }
}

/** "Kenapa?" written on a verdict letter. The judge's signature draws itself as the reasoning grows. */
@Composable
private fun VerdictLetter(case: JudgeCase, state: JudgeUiState, onReasoningChange: (String) -> Unit) {
    val chosen = case.options.getOrNull(state.verdict)?.text.orEmpty()
    val lineHeight = 28.sp
    val signature by animateFloatAsState((state.reasoning.trim().length / 60f).coerceIn(0f, 1f), tween(600), label = "signature")
    val lineColor = if (state.reasoningError != null) Court.StampRed.copy(alpha = 0.5f) else Court.PaperLine
    val textStyle = MaterialTheme.typography.bodyLarge.copy(fontSize = 16.sp, lineHeight = lineHeight, color = Court.Ink)
    Column(Modifier.fillMaxWidth().padding(top = 18.dp).paper().padding(horizontal = 20.dp, vertical = 18.dp)) {
        Text(
            "SURAT PUTUSAN",
            style = MaterialTheme.typography.titleMedium.copy(fontFamily = Serif, fontWeight = FontWeight.Bold, letterSpacing = 3.sp),
            color = Court.Ink, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth(),
        )
        Text(
            "Perkara: ${case.title}", style = MaterialTheme.typography.bodySmall.copy(fontFamily = Serif),
            color = Court.InkSoft, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(10.dp))
        Box(Modifier.fillMaxWidth().height(1.dp).background(Court.Ink))
        Spacer(Modifier.height(2.dp))
        Box(Modifier.fillMaxWidth().height(1.dp).background(Court.Ink))
        Spacer(Modifier.height(12.dp))
        Text("Memutuskan:", style = MaterialTheme.typography.labelLarge.copy(fontFamily = Serif), color = Court.WoodDark)
        Text(chosen, style = MaterialTheme.typography.bodyMedium.copy(fontStyle = FontStyle.Italic), color = Court.Ink)
        Spacer(Modifier.height(12.dp))
        Text("Pertimbangan Hakim: kenapa putusan ini adil?", style = MaterialTheme.typography.labelLarge.copy(fontFamily = Serif), color = Court.WoodDark)
        Text("Tulis 1–3 kalimat.", style = MaterialTheme.typography.bodySmall, color = Court.InkSoft)
        Spacer(Modifier.height(6.dp))
        BasicTextField(
            value = state.reasoning,
            onValueChange = onReasoningChange,
            textStyle = textStyle,
            cursorBrush = SolidColor(Court.InkBlue),
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            modifier = Modifier.fillMaxWidth().heightIn(min = 112.dp).drawBehind {
                val step = lineHeight.toPx()
                var y = step - 3.dp.toPx()
                while (y < size.height) {
                    drawLine(lineColor, Offset(0f, y), Offset(size.width, y), strokeWidth = 1.dp.toPx())
                    y += step
                }
            },
            decorationBox = { inner ->
                Box {
                    if (state.reasoning.isEmpty()) Text("Menurutku putusan ini adil karena…", style = textStyle.copy(color = Court.InkSoft.copy(alpha = 0.6f)))
                    inner()
                }
            },
        )
        Row(Modifier.fillMaxWidth().padding(top = 6.dp)) {
            Text(state.reasoningError.orEmpty(), style = MaterialTheme.typography.bodySmall, color = Court.StampRed, modifier = Modifier.weight(1f))
            Text("${state.reasoning.length}/$JUDGE_REASONING_MAX", style = MaterialTheme.typography.bodySmall, color = Court.InkSoft)
        }
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Canvas(Modifier.size(width = 130.dp, height = 40.dp)) { drawSignature(signature) }
                Box(Modifier.width(140.dp).height(1.dp).background(Court.Ink))
                Text("Hakim", style = MaterialTheme.typography.labelMedium.copy(fontFamily = Serif), color = Court.InkSoft)
            }
        }
    }
}

// ---------------- Bottom bar: gavel or buttons ----------------

@Composable
private fun BottomBar(state: JudgeUiState, actions: JudgeActions, shake: FloatAnim) {
    val stage = when (state.phase) {
        JudgePhase.CHOOSE -> 0
        JudgePhase.VERDICT_CHECKED, JudgePhase.GRADING -> 1
        JudgePhase.RESULT -> 2
    }
    Box(Modifier.fillMaxWidth().background(Brush.verticalGradient(listOf(Color.Transparent, Court.WoodDeep.copy(alpha = 0.8f))))) {
        AnimatedContent(
            targetState = stage,
            transitionSpec = { (slideInVertically { it } + fadeIn()) togetherWith (slideOutVertically { it } + fadeOut()) },
            label = "judgeBar",
        ) { st ->
            Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 10.dp)) {
                when (st) {
                    0 -> GavelStation(ready = state.verdict >= 0, shake = shake, onStrike = actions.onCheck)
                    1 -> {
                        val grading = state.phase == JudgePhase.GRADING
                        if (state.canReason) {
                            LegalooButton(text = "KIRIM ALASAN (1 TOKEN)", onClick = actions.onSendReasoning, fontSize = 16.sp, loading = grading)
                            Spacer(Modifier.height(6.dp))
                            BarLink("Lewati alasan (maks. 1 bintang)", enabled = !grading, onClick = actions.onSendVerdictOnly)
                        } else {
                            LegalooButton(text = "SIMPAN PUTUSAN", onClick = actions.onSendVerdictOnly, fontSize = 17.sp, loading = grading)
                        }
                    }
                    else -> {
                        LegalooButton(text = "SELESAI", onClick = actions.onDone, fontSize = 17.sp)
                        Spacer(Modifier.height(6.dp))
                        BarLink("Main lagi", enabled = true, onClick = actions.onReplay)
                    }
                }
            }
        }
    }
}

@Composable
private fun BarLink(text: String, enabled: Boolean, onClick: () -> Unit) {
    Text(
        text, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold), color = Court.Paper, textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth().clickable(enabled = enabled, onClick = onClick).padding(6.dp),
    )
}

/** The gavel on its block. Wiggles once a card is chosen; tapping it strikes, shakes the desk and checks the verdict. */
@Composable
private fun GavelStation(ready: Boolean, shake: FloatAnim, onStrike: () -> Unit) {
    val angle = remember { Animatable(28f) }
    val impact = remember { Animatable(0f) }
    var striking by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val shakePx = with(LocalDensity.current) { 9.dp.toPx() }
    val idle = rememberInfiniteTransition(label = "gavelIdle")
    val wiggle by idle.animateFloat(-6f, 6f, infiniteRepeatable(tween(420, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "wiggle")
    val glow by idle.animateFloat(0.35f, 1f, infiniteRepeatable(tween(700), RepeatMode.Reverse), label = "glow")
    val bounce by idle.animateFloat(0f, 1f, infiniteRepeatable(tween(500, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "hint")
    val readyAlpha by animateFloatAsState(if (ready) 1f else 0.75f, label = "gavelReady")
    val strike: () -> Unit = {
        if (ready && !striking) {
            striking = true
            scope.launch {
                angle.animateTo(44f, tween(150, easing = FastOutSlowInEasing))
                angle.animateTo(-3f, tween(100, easing = StrikeEasing))
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                launch {
                    impact.snapTo(0f)
                    impact.animateTo(1f, tween(520, easing = LinearOutSlowInEasing))
                }
                launch { shake.shakeOnce(shakePx) }
                launch { angle.animateTo(28f, spring(dampingRatio = 0.4f, stiffness = 320f)) }
                delay(380)
                onStrike()
                striking = false
            }
        }
    }
    Row(
        Modifier.fillMaxWidth().height(112.dp)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, enabled = ready, role = Role.Button, onClick = strike)
            .semantics(mergeDescendants = true) { contentDescription = if (ready) "Ketuk palu untuk memutuskan" else "Pilih kartu putusan dulu" },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.weight(1f).graphicsLayer { translationY = if (ready && !striking) -bounce * 5.dp.toPx() else 0f }) {
            Row(
                Modifier.shadow(4.dp, RoundedCornerShape(14.dp)).background(Court.Paper, RoundedCornerShape(14.dp)).padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Filled.Gavel, contentDescription = null, tint = if (ready) Court.WoodDark else Court.InkSoft, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                AnimatedContent(targetState = ready, transitionSpec = { fadeIn() togetherWith fadeOut() }, label = "gavelHint") { r ->
                    Text(
                        if (r) "Ketuk palu untuk memutuskan!" else "Pilih satu kartu putusan dulu",
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = Court.Ink,
                    )
                }
            }
        }
        Canvas(Modifier.width(170.dp).fillMaxHeight().graphicsLayer { alpha = readyAlpha }) {
            drawGavelScene(
                angle = angle.value + if (ready && !striking) wiggle else 0f,
                impact = impact.value,
                glow = if (ready && !striking) glow else 0f,
            )
        }
    }
}

// ---------------- Grading ----------------

@Composable
private fun GradingOverlay(cardModifier: Modifier = Modifier) {
    val t = rememberInfiniteTransition(label = "grading")
    val tilt by t.animateFloat(-14f, 14f, infiniteRepeatable(tween(900, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "tilt")
    val dotsAnim = t.animateFloat(0f, 3.99f, infiniteRepeatable(tween(1200, easing = LinearEasing)), label = "dots")
    val dots by remember { derivedStateOf { dotsAnim.value.toInt() } }
    var line by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(1600)
            line = (line + 1) % GradingLines.size
        }
    }
    Box(
        Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.55f))
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {},
        contentAlignment = Alignment.Center,
    ) {
        Column(cardModifier.padding(32.dp).paper(RoundedCornerShape(16.dp)).padding(28.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Canvas(Modifier.size(150.dp)) { drawScales(tilt, Court.WoodDark, Court.Brass) }
            Spacer(Modifier.height(8.dp))
            Text(
                "Hakim sedang menilai" + ".".repeat(dots),
                style = MaterialTheme.typography.titleMedium, color = Court.Ink,
                modifier = Modifier.width(220.dp), textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(4.dp))
            AnimatedContent(
                targetState = line,
                transitionSpec = { (slideInVertically { it } + fadeIn()) togetherWith (slideOutVertically { -it } + fadeOut()) },
                label = "gradingLine",
            ) { Text(GradingLines[it], style = MaterialTheme.typography.bodyMedium, color = Court.InkSoft) }
        }
    }
}

// ---------------- Result ----------------

@Composable
private fun ResultScene(case: JudgeCase, outcome: JudgeOutcome, shake: FloatAnim) {
    val haptic = LocalHapticFeedback.current
    val shakePx = with(LocalDensity.current) { 10.dp.toPx() }
    val gavel = remember { Animatable(34f) }
    val impact = remember { Animatable(0f) }
    val paper = remember { Animatable(0f) }
    val seal = remember { Animatable(0f) }
    val stars = remember { List(3) { Animatable(0f) } }
    var confetti by remember { mutableStateOf(false) }
    var showFeedback by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        launch { paper.animateTo(1f, spring(0.7f, 200f)) }
        delay(350)
        gavel.animateTo(-3f, tween(110, easing = StrikeEasing))
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        launch { impact.animateTo(1f, tween(520, easing = LinearOutSlowInEasing)) }
        launch { shake.shakeOnce(shakePx) }
        launch { gavel.animateTo(14f, spring(0.4f, 300f)) }
        delay(250)
        repeat(outcome.stars.coerceIn(0, 3)) { i ->
            launch { stars[i].animateTo(1f, spring(0.4f, 380f)) }
            haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
            delay(280)
        }
        if (outcome.verdictCorrect && outcome.stars > 0) confetti = true
        delay(120)
        launch { seal.animateTo(1f, tween(240, easing = FastOutSlowInEasing)) }
        delay(220)
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        delay(200)
        showFeedback = true
    }
    val verdictColor = if (outcome.verdictCorrect) Court.StampGreen else Court.StampRed
    Box(Modifier.fillMaxSize()) {
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Canvas(Modifier.padding(top = 28.dp).size(width = 200.dp, height = 96.dp)) { drawGavelScene(gavel.value, impact.value, glow = 0f) }
            Box(
                Modifier.fillMaxWidth().graphicsLayer {
                    val p = paper.value
                    alpha = p.coerceIn(0f, 1f)
                    translationY = (1f - p) * 80.dp.toPx()
                    rotationZ = -0.8f + (1f - p) * 6f
                },
            ) {
                Column(Modifier.fillMaxWidth().padding(top = 8.dp).paper().padding(22.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("PUTUSAN", style = MaterialTheme.typography.titleLarge.copy(fontFamily = Serif, fontWeight = FontWeight.Bold, letterSpacing = 4.sp), color = Court.Ink)
                    Text(case.title, style = MaterialTheme.typography.bodyMedium.copy(fontFamily = Serif), color = Court.InkSoft, textAlign = TextAlign.Center)
                    Spacer(Modifier.height(14.dp))
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.semantics(mergeDescendants = true) { contentDescription = "${outcome.stars} dari 3 bintang" },
                    ) {
                        for (i in 0 until 3) ResultStar { stars[i].value }
                    }
                    Spacer(Modifier.height(12.dp))
                    Text(if (outcome.verdictCorrect) "Putusanmu tepat!" else "Putusanmu kurang tepat.", style = MaterialTheme.typography.titleMedium, color = verdictColor)
                    if (outcome.bestStars > outcome.stars) {
                        Text("Rekor terbaikmu tetap ${outcome.bestStars} bintang.", style = MaterialTheme.typography.bodyMedium, color = Court.InkSoft)
                    }
                }
                Seal(outcome.verdictCorrect, Modifier.align(Alignment.TopEnd).offset(x = 6.dp, y = (-6).dp)) { seal.value }
            }
            Spacer(Modifier.height(16.dp))
            if (outcome.feedback.isNotBlank()) {
                AnimatedVisibility(visible = showFeedback, enter = slideInVertically(spring(0.7f, 220f)) { it / 2 } + fadeIn()) {
                    JudgeSpeech(outcome.feedback)
                }
            }
            if (outcome.points.isNotEmpty()) {
                AnimatedVisibility(visible = showFeedback, enter = fadeIn(tween(300, delayMillis = 150))) {
                    Text(
                        "Poin kunci", style = MaterialTheme.typography.titleMedium, color = Court.Paper,
                        modifier = Modifier.fillMaxWidth().padding(top = 14.dp),
                    )
                }
                outcome.points.forEachIndexed { i, point -> KeyPointRow(point, visible = showFeedback, delayMillis = 250 + i * 140) }
            }
            outcome.note?.takeIf { it.isNotBlank() }?.let {
                AnimatedVisibility(visible = showFeedback, enter = fadeIn(tween(300, delayMillis = 400))) {
                    Column {
                        Spacer(Modifier.height(10.dp))
                        InfoSlip(it)
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
        }
        ConfettiBurst(confetti, Modifier.fillMaxSize())
    }
}

@Composable
private fun ResultStar(progress: () -> Float) {
    Box(Modifier.size(58.dp), contentAlignment = Alignment.Center) {
        Icon(Icons.Filled.Star, contentDescription = null, tint = Court.PaperEdge, modifier = Modifier.fillMaxSize())
        Icon(
            Icons.Filled.Star, contentDescription = null, tint = Gold,
            modifier = Modifier.fillMaxSize().graphicsLayer {
                val p = progress()
                alpha = p.coerceIn(0f, 1f)
                scaleX = p; scaleY = p
                rotationZ = (1f - p) * -200f
            },
        )
    }
}

@Composable
private fun Seal(ok: Boolean, modifier: Modifier, progress: () -> Float) {
    val color = if (ok) Court.StampGreen else Court.StampRed
    Box(
        modifier.size(76.dp)
            .graphicsLayer {
                val p = progress()
                alpha = p.coerceIn(0f, 1f)
                val s = 2.6f - 1.6f * p
                scaleX = s; scaleY = s
                rotationZ = -14f
            }
            .background(Court.Paper.copy(alpha = 0.7f), CircleShape)
            .border(3.dp, color, CircleShape).padding(5.dp).border(1.5.dp, color, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(Icons.Filled.Gavel, contentDescription = null, tint = color, modifier = Modifier.size(16.dp))
            Text("DIPUTUS", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Black, letterSpacing = 1.sp), color = color)
        }
    }
}

@Composable
private fun JudgeSpeech(feedback: String) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
        JudgeAvatar(Modifier.size(54.dp).shadow(4.dp, CircleShape).clip(CircleShape))
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f).paper(RoundedCornerShape(topStart = 4.dp, topEnd = 18.dp, bottomEnd = 18.dp, bottomStart = 18.dp)).padding(14.dp)) {
            Text("Kata Pak Hakim", style = MaterialTheme.typography.labelLarge, color = Court.InkBlue)
            Spacer(Modifier.height(4.dp))
            Text(feedback, style = MaterialTheme.typography.bodyLarge, color = Court.Ink)
        }
    }
}

@Composable
private fun KeyPointRow(point: KeyPointResult, visible: Boolean, delayMillis: Int) {
    val p = remember { Animatable(0f) }
    LaunchedEffect(visible) {
        if (visible) {
            delay(delayMillis.toLong())
            p.animateTo(1f, spring(0.6f, 260f))
        }
    }
    val color = if (point.covered) Court.StampGreen else Court.StampRed
    Row(
        Modifier.fillMaxWidth().padding(top = 8.dp)
            .graphicsLayer {
                alpha = p.value.coerceIn(0f, 1f)
                translationX = (1f - p.value) * 60.dp.toPx()
            }
            .paper(RoundedCornerShape(12.dp)).padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            if (point.covered) Icons.Filled.CheckCircle else Icons.Filled.Cancel,
            contentDescription = if (point.covered) "Sudah kamu sebut" else "Belum kamu sebut",
            tint = color,
            modifier = Modifier.size(24.dp).graphicsLayer {
                val s = ((p.value - 0.3f) / 0.7f).coerceIn(0f, 1.2f)
                scaleX = s; scaleY = s
            },
        )
        Spacer(Modifier.width(10.dp))
        Text(point.text, style = MaterialTheme.typography.bodyLarge, color = Court.Ink)
    }
}

// ---------------- Previews ----------------

private val PreviewCase = JudgeCase(
    id = 1, position = 1, title = "Bola di Lapangan",
    scenario = "Beni selalu membawa pulang bola milik kelas sehingga teman-temannya tidak bisa bermain saat istirahat.",
    options = listOf(
        JudgeOption("Beni dilarang bermain selamanya"),
        JudgeOption("Beni diajak bicara dan bola dipakai bergiliran", correct = true),
        JudgeOption("Bolanya dibuang saja"),
        JudgeOption("Biarkan saja, itu urusan Beni"),
    ),
    explanation = "Semua anak berhak bermain. Masalah diselesaikan dengan bicara, bukan hukuman berat.",
    bestStars = 2,
)

@Preview(showBackground = true, widthDp = 395, heightDp = 820)
@Composable
private fun JudgeCasePreview() {
    LegalooTheme {
        Box(Modifier.fillMaxSize().woodDesk()) {
            CaseView(
                JudgeUiState(cases = listOf(PreviewCase), isLoading = false, caseId = 1, verdict = 1, tokensLeft = 3),
                JudgeActions({}, {}, {}, {}, {}, {}, {}, {}),
            )
        }
    }
}

@Preview(showBackground = true, widthDp = 395, heightDp = 820)
@Composable
private fun JudgeResultPreview() {
    LegalooTheme {
        Box(Modifier.fillMaxSize().woodDesk()) {
            ResultScene(
                PreviewCase,
                JudgeOutcome(
                    stars = 2, bestStars = 2, verdictCorrect = true, graded = true,
                    points = listOf(KeyPointResult("Semua anak berhak ikut bermain", true), KeyPointResult("Beni perlu diajak bicara, bukan dihukum", false)),
                    feedback = "Alasanmu sudah bagus! Coba sebutkan juga cara menyelesaikannya dengan baik.",
                ),
                remember { Animatable(0f) },
            )
        }
    }
}
