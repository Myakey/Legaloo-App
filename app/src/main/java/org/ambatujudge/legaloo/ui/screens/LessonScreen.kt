package org.ambatujudge.legaloo.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Row
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.TransformOrigin
import kotlinx.coroutines.launch
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.TextButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.material.icons.filled.Star
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.ambatujudge.legaloo.data.Example
import org.ambatujudge.legaloo.data.LessonStep
import org.ambatujudge.legaloo.data.StepContent
import org.ambatujudge.legaloo.ui.components.LoadStatus
import org.ambatujudge.legaloo.ui.components.pressClickable
import org.ambatujudge.legaloo.ui.components.pressOffset
import org.ambatujudge.legaloo.ui.components.rememberPressState
import org.ambatujudge.legaloo.ui.theme.LocalExtraColors
import org.ambatujudge.legaloo.viewmodel.LessonViewModel

private val CorrectGreen = Color(0xFF2E9E5B)

@Composable
fun LessonScreen(viewModel: LessonViewModel, onClose: () -> Unit, onFinish: () -> Unit, onExamSubmitted: () -> Unit = onFinish, modifier: Modifier = Modifier) {
    val state by viewModel.state.collectAsState()
    LaunchedEffect(state.finished) { if (state.finished) onFinish() }
    LaunchedEffect(state.examSubmitted) { if (state.examSubmitted) onExamSubmitted() }
    // In an exam, leaving asks first (unsent answers are lost).
    val close = { if (viewModel.requestClose()) onClose() }

    val lesson = state.lesson
    if (lesson == null || lesson.steps.isEmpty()) {
        Column(modifier = modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).statusBarsPadding()) {
            CloseRow(onClose = onClose)
            // 403 (locked) and 404 messages come straight from the server.
            LoadStatus(error = state.loadError ?: if (lesson != null) "Materi belum tersedia" else null, onRetry = viewModel::load)
        }
        return
    }

    state.result?.let { result ->
        BackHandler { viewModel.closeResult() }
        LessonResultView(result = result, title = lesson.title, onContinue = viewModel::closeResult, modifier = modifier)
        return
    }

    BackHandler(enabled = state.step > 0 || state.isExam) { if (!viewModel.back()) close() }

    val step = lesson.steps[state.step]
    // Drag & spot steps have no PERIKSA: the game checks them, so the button waits for it to end.
    val canContinue = when {
        state.isExam -> true // questions may be left empty; KUMPULKAN says how many
        state.isInteractive -> state.isChecked
        state.quiz != null -> state.selected >= 0
        else -> true
    }
    val progress by animateFloatAsState(targetValue = (state.step + 1) / state.totalSteps.toFloat(), label = "progress")

    Column(modifier = modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).statusBarsPadding()) {
        CloseRow(onClose = close) {
            Box(modifier = Modifier.padding(horizontal = 14.dp).weight(1f).height(12.dp).clip(CircleShape).background(MaterialTheme.colorScheme.outline)) {
                Box(modifier = Modifier.fillMaxHeight().fillMaxWidth(progress).clip(CircleShape).background(MaterialTheme.colorScheme.secondary))
            }
            Text(
                if (state.isExam && state.questionNumber > 0) "Ujian · Soal ${state.questionNumber}/${state.questionSteps.size}" else "${state.step + 1}/${state.totalSteps}",
                style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        Column(modifier = Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
            // Steps slide in from the side they come from (LANJUT from the right, KEMBALI from the left).
            AnimatedContent(
                targetState = state.step,
                transitionSpec = {
                    val forward = targetState > initialState
                    (slideInHorizontally(tween(260)) { if (forward) it / 3 else -it / 3 } + fadeIn(tween(260))) togetherWith
                        (slideOutHorizontally(tween(200)) { if (forward) -it / 3 else it / 3 } + fadeOut(tween(160)))
                },
                label = "step",
            ) { shownStep ->
                Column {
                    val shown = lesson.steps[shownStep]
                    // Keyed by attempt so COBA LAGI restarts a game from scratch.
                    key(shownStep, state.currentAttempt) {
                        StepView(
                            step = shown,
                            selected = if (shownStep == state.step) state.selected else state.answers[shownStep] ?: -1,
                            checked = if (shownStep == state.step) state.isChecked else shownStep in state.checked,
                            onSelect = viewModel::select, onInteractiveAnswer = viewModel::submitInteractive, onHint = viewModel::hintShown,
                        )
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
            Mascot(
                message = when {
                    state.isExam -> step.mascotMessage.ifBlank { "Pilih jawaban yang menurutmu paling tepat." }
                    !state.isQuestion || !state.isChecked -> step.mascotMessage
                    state.selectedIsCorrect -> "Hebat, kamu benar!"
                    state.mustRetry -> "Tidak apa-apa, ayo coba lagi!"
                    else -> "Tidak apa-apa, coba lagi nanti!"
                },
            )
            state.submitError?.let {
                Spacer(Modifier.height(12.dp))
                Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
            }
            Spacer(Modifier.height(16.dp))
        }

        Row(modifier = Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 20.dp, vertical = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            MaterialButton(
                text = "KEMBALI",
                face = MaterialTheme.colorScheme.surface,
                edge = MaterialTheme.colorScheme.outline,
                contentColor = MaterialTheme.colorScheme.primary,
                borderColor = MaterialTheme.colorScheme.outline,
                enabled = !state.isSubmitting,
                modifier = Modifier.weight(0.4f),
                onClick = { if (!viewModel.back()) close() },
            )
            MaterialButton(
                text = when {
                    state.isExam -> if (state.isLastStep) "KUMPULKAN" else "LANJUT"
                    state.quiz != null && !state.isChecked -> "PERIKSA"
                    state.mustRetry -> "COBA LAGI"
                    !state.isLastStep -> "LANJUT"
                    else -> "SELESAI"
                },
                face = MaterialTheme.colorScheme.secondary,
                edge = LocalExtraColors.current.secondaryEdge,
                contentColor = MaterialTheme.colorScheme.onSurface,
                enabled = canContinue && !state.isSubmitting,
                loading = state.isSubmitting,
                modifier = Modifier.weight(0.6f),
                onClick = viewModel::primary,
            )
        }
    }

    if (state.confirmingSubmit) {
        val empty = state.unansweredCount
        AlertDialog(
            onDismissRequest = viewModel::dismissSubmit,
            title = { Text("Kumpulkan ujian?") },
            text = {
                Text(
                    if (empty > 0) "Masih ada $empty soal yang belum dijawab. Soal kosong dihitung salah."
                    else "Semua soal sudah dijawab. Setelah dikumpulkan, jawaban tidak bisa diubah.",
                )
            },
            confirmButton = { TextButton(onClick = viewModel::submitExam) { Text("Kumpulkan") } },
            dismissButton = { TextButton(onClick = viewModel::dismissSubmit) { Text("Periksa lagi") } },
        )
    }
    if (state.confirmingExit) {
        AlertDialog(
            onDismissRequest = viewModel::dismissExit,
            title = { Text("Keluar dari ujian?") },
            text = { Text("Jawabanmu tidak disimpan.") },
            confirmButton = {
                TextButton(onClick = { viewModel.dismissExit(); onClose() }) { Text("Keluar", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = viewModel::dismissExit) { Text("Lanjut ujian") } },
        )
    }
}

@Composable
private fun CloseRow(onClose: () -> Unit, content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit = {}) {
    Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(
            imageVector = Icons.Filled.Close, contentDescription = "Tutup",
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(28.dp).clip(CircleShape).clickable { onClose() },
        )
        content()
    }
}

@Composable
private fun StepView(step: LessonStep, selected: Int, checked: Boolean, onSelect: (Int) -> Unit, onInteractiveAnswer: (Int) -> Unit, onHint: () -> Unit) {
    ModeBadge(step.modeLabel)
    Spacer(Modifier.height(12.dp))
    when (val content = step.content) {
        is StepContent.Read -> {
            step.title?.let { StepTitle(it) }
            ContentCard {
                content.paragraphs.forEachIndexed { i, paragraph ->
                    if (i > 0) Spacer(Modifier.height(16.dp))
                    Text(paragraph, style = MaterialTheme.typography.bodyLarge.copy(fontSize = 17.sp, lineHeight = 28.sp), color = MaterialTheme.colorScheme.onSurface)
                }
            }
            if (content.keyPoints.isNotEmpty()) {
                Spacer(Modifier.height(16.dp))
                KeyPointsCard(content.keyPoints)
            }
        }
        is StepContent.Examples -> {
            step.title?.let { StepTitle(it) }
            content.examples.forEachIndexed { i, example ->
                if (i > 0) Spacer(Modifier.height(12.dp))
                ExampleCard(example)
            }
        }
        is StepContent.Quiz -> StepQuiz(content, selected = selected, checked = checked, onSelect = onSelect)
        is StepContent.Drag -> DragQuizStep(content, droppedZone = selected, checked = checked, onDrop = onInteractiveAnswer)
        is StepContent.Spot -> SpotQuizStep(content, foundCount = selected, checked = checked, onFinish = onInteractiveAnswer, onHint = onHint)
        is StepContent.Image -> {
            step.title?.let { StepTitle(it) }
            ImageStep(content)
        }
        is StepContent.Case -> {
            step.title?.let { StepTitle(it) }
            CaseStep(content)
        }
    }
}

@Composable
private fun StepTitle(text: String) {
    Text(text, style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.onBackground)
    Spacer(Modifier.height(16.dp))
}

@Composable
private fun ExampleCard(example: Example) {
    ContentCard {
        Text(example.label, style = MaterialTheme.typography.labelLarge, color = if (example.tone == "GOOD") CorrectGreen else MaterialTheme.colorScheme.error)
        Spacer(Modifier.height(8.dp))
        // Unknown or missing illustration keys show no picture.
        val crossing = when (example.illustration) {
            "CROSSING_GREEN" -> true to false
            "CROSSING_RED_CAR" -> false to true
            else -> null
        }
        if (crossing != null) {
            Canvas(modifier = Modifier.fillMaxWidth().height(150.dp).clip(MaterialTheme.shapes.medium)) {
                drawCrossing(pedestrianGreen = crossing.first, showCar = crossing.second)
            }
            Spacer(Modifier.height(8.dp))
        }
        Text(example.caption, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
    }
}

private fun DrawScope.drawCrossing(pedestrianGreen: Boolean, showCar: Boolean) {
    val w = size.width
    val h = size.height
    drawRect(Color(0xFFCFE8C8), size = Size(w, h * 0.3f))
    drawRect(Color(0xFF59627A), topLeft = Offset(0f, h * 0.3f), size = Size(w, h * 0.7f))
    val stripeW = w * 0.05f
    for (i in 0 until 5) {
        drawRect(Color.White, topLeft = Offset(w * 0.38f + i * stripeW * 1.8f, h * 0.3f), size = Size(stripeW, h * 0.7f))
    }
    drawRoundRect(Color(0xFF2B2F42), topLeft = Offset(w * 0.07f, 0f), size = Size(w * 0.1f, h * 0.29f), cornerRadius = CornerRadius(10f))
    val lampR = w * 0.03f
    drawCircle(if (pedestrianGreen) Color(0xFF5A2323) else Color(0xFFFF4B4B), lampR, Offset(w * 0.12f, h * 0.08f))
    drawCircle(if (pedestrianGreen) Color(0xFF3DDC84) else Color(0xFF1F4A31), lampR, Offset(w * 0.12f, h * 0.21f))
    if (showCar) {
        drawRoundRect(Color(0xFFFAB826), topLeft = Offset(w * 0.68f, h * 0.5f), size = Size(w * 0.28f, h * 0.28f), cornerRadius = CornerRadius(18f))
        drawRoundRect(Color(0xFFBFE3FF), topLeft = Offset(w * 0.72f, h * 0.54f), size = Size(w * 0.12f, h * 0.1f), cornerRadius = CornerRadius(8f))
        drawCircle(Color(0xFF1B2A4E), h * 0.05f, Offset(w * 0.75f, h * 0.78f))
        drawCircle(Color(0xFF1B2A4E), h * 0.05f, Offset(w * 0.89f, h * 0.78f))
    }
    val cx = w * 0.52f
    drawRect(Color(0xFF1B2A4E), topLeft = Offset(cx - h * 0.06f, h * 0.78f), size = Size(h * 0.045f, h * 0.14f))
    drawRect(Color(0xFF1B2A4E), topLeft = Offset(cx + h * 0.015f, h * 0.78f), size = Size(h * 0.045f, h * 0.14f))
    drawRoundRect(Color(0xFF1F4FA3), topLeft = Offset(cx - h * 0.08f, h * 0.55f), size = Size(h * 0.16f, h * 0.25f), cornerRadius = CornerRadius(14f))
    drawCircle(Color(0xFFF2C29B), h * 0.08f, Offset(cx, h * 0.48f))
    drawArc(Color(0xFF3B2A20), 180f, 180f, true, Offset(cx - h * 0.08f, h * 0.4f), Size(h * 0.16f, h * 0.14f))
}

@Composable
private fun StepQuiz(quiz: StepContent.Quiz, selected: Int, checked: Boolean, onSelect: (Int) -> Unit) {
    quiz.imageUrl?.takeIf { it.isNotBlank() }?.let { url ->
        // Illustrated questions stay answerable if the picture fails: the context is in the question too.
        LessonImage(url = url, alt = "Gambar soal", errorText = "Gambar soal belum bisa dimuat. Jawab dari teks soalnya, ya.")
        Spacer(Modifier.height(14.dp))
    }
    quizCategoryLabel(quiz.category)?.let {
        CategoryBadge(it)
        Spacer(Modifier.height(8.dp))
    }
    Text(quiz.question, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onBackground)
    Spacer(Modifier.height(16.dp))
    quiz.options.forEachIndexed { index, option ->
        val isSelected = index == selected
        val borderColor = when {
            checked && option.correct -> CorrectGreen
            checked && isSelected -> MaterialTheme.colorScheme.error
            isSelected -> MaterialTheme.colorScheme.primary
            else -> MaterialTheme.colorScheme.outline
        }
        QuizOptionRow(option.text, index, isSelected, checked, option.correct, borderColor, onSelect)
    }
    if (checked) {
        Spacer(Modifier.height(4.dp))
        val correct = quiz.options.getOrNull(selected)?.correct == true
        val explanation = quiz.explanation?.takeIf { it.isNotBlank() }
        // The feedback line is the short verdict; the explanation always gets its own Pembahasan card.
        Text(
            text = feedbackWithoutExplanation(if (correct) quiz.feedbackCorrect else quiz.feedbackWrong, explanation, correct),
            style = MaterialTheme.typography.titleMedium,
            color = if (correct) CorrectGreen else MaterialTheme.colorScheme.error,
        )
        explanation?.let {
            Spacer(Modifier.height(10.dp))
            ExplanationCard(it)
        }
    }
}

@Composable
private fun ModeBadge(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onPrimary,
        modifier = Modifier.clip(MaterialTheme.shapes.small).background(MaterialTheme.colorScheme.primary).padding(horizontal = 10.dp, vertical = 4.dp),
    )
}

@Composable
internal fun ContentCard(content: @Composable () -> Unit) {
    Column(
        modifier = Modifier.fillMaxWidth()
            .clip(MaterialTheme.shapes.large)
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .border(2.dp, MaterialTheme.colorScheme.outline, MaterialTheme.shapes.large)
            .padding(18.dp),
    ) { content() }
}

@Composable
private fun Mascot(message: String) {
    // Pak Singa hops and the bubble pops each time he says something new.
    val hop = remember { Animatable(0f) }
    val bubble = remember { Animatable(1f) }
    LaunchedEffect(message) {
        launch { hop.animateTo(-14f, tween(120)); hop.animateTo(0f, spring(dampingRatio = 0.35f, stiffness = 500f)) }
        bubble.snapTo(0.85f); bubble.animateTo(1f, spring(dampingRatio = 0.5f, stiffness = 500f))
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(modifier = Modifier.size(88.dp).graphicsLayer { translationY = hop.value.dp.toPx() }.background(MaterialTheme.colorScheme.secondary.copy(alpha = 0.25f), CircleShape), contentAlignment = Alignment.Center) {
            Text("🦁", fontSize = 48.sp)
        }
        Spacer(Modifier.size(12.dp))
        Column(modifier = Modifier.graphicsLayer { scaleX = bubble.value; scaleY = bubble.value; transformOrigin = TransformOrigin(0f, 0.5f) }.clip(MaterialTheme.shapes.medium).background(MaterialTheme.colorScheme.surfaceVariant).padding(horizontal = 12.dp, vertical = 8.dp)) {
            Text("Pak Singa", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
            Text(message, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface, textAlign = TextAlign.Start)
        }
    }
}

@Composable
private fun MaterialButton(
    text: String,
    face: Color,
    edge: Color,
    contentColor: Color,
    modifier: Modifier = Modifier,
    borderColor: Color? = null,
    enabled: Boolean = true,
    loading: Boolean = false,
    onClick: () -> Unit,
) {
    val press = rememberPressState(maxDepth = 4.dp)
    Box(modifier = modifier.height(56.dp).alpha(if (enabled || loading) 1f else 0.5f).pressClickable(press) { if (enabled) onClick() }) {
        Box(modifier = Modifier.fillMaxWidth().height(52.dp).offset(y = 4.dp).background(edge, MaterialTheme.shapes.large))
        Box(
            modifier = Modifier.pressOffset(press).fillMaxWidth().height(52.dp)
                .background(face, MaterialTheme.shapes.large)
                .then(if (borderColor != null) Modifier.border(2.dp, borderColor, MaterialTheme.shapes.large) else Modifier),
            contentAlignment = Alignment.Center,
        ) {
            if (loading) CircularProgressIndicator(color = contentColor, strokeWidth = 3.dp, modifier = Modifier.size(24.dp))
            else Text(text, style = MaterialTheme.typography.labelLarge.copy(fontSize = 16.sp), color = contentColor)
        }
    }
}

private val StarGold = Color(0xFFFAB826)

/** Shown after the server accepted the result: this play's stars, then back to the level map. */
@Composable
private fun LessonResultView(result: org.ambatujudge.legaloo.viewmodel.LessonResult, title: String, onContinue: () -> Unit, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).statusBarsPadding().navigationBarsPadding().padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.weight(1f))
        Text(if (result.showsStars) "LEVEL SELESAI!" else "UNIT SELESAI!", style = MaterialTheme.typography.labelLarge.copy(letterSpacing = 1.5.sp), color = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.height(6.dp))
        Text(title, style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.onBackground, textAlign = TextAlign.Center)
        Spacer(Modifier.height(24.dp))
        if (!result.showsStars) {
            Text("Unit selesai! Lanjut ke unit berikutnya.", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onBackground, textAlign = TextAlign.Center)
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Bottom) {
                for (i in 0 until 3) {
                    val pop = androidx.compose.runtime.remember { androidx.compose.animation.core.Animatable(0f) }
                    LaunchedEffect(Unit) {
                        kotlinx.coroutines.delay(250L + i * 220L)
                        pop.animateTo(1f, androidx.compose.animation.core.spring(dampingRatio = 0.4f, stiffness = 300f))
                    }
                    Icon(
                        Icons.Filled.Star,
                        contentDescription = null,
                        tint = if (i < result.stars) StarGold else MaterialTheme.colorScheme.outline,
                        modifier = Modifier.size(if (i == 1) 84.dp else 68.dp)
                            .graphicsLayer { scaleX = pop.value; scaleY = pop.value },
                    )
                }
            }
            Spacer(Modifier.height(16.dp))
            Text(
                when (result.stars) {
                    3 -> "Sempurna! Kamu dapat 3 bintang!"
                    2 -> "Bagus! Kamu dapat 2 bintang."
                    else -> "Kamu dapat ${result.stars} bintang. Coba lagi untuk bintang lebih banyak!"
                },
                style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onBackground, textAlign = TextAlign.Center,
            )
            result.coins?.let { coins ->
                Spacer(Modifier.height(10.dp))
                CoinEarnedLine(coins)
            }
            if (result.bestStars > result.stars) {
                Spacer(Modifier.height(6.dp))
                Text("Rekor terbaikmu tetap ${result.bestStars} bintang.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        if (result.queued) {
            Spacer(Modifier.height(10.dp))
            Text(
                "Kamu sedang offline. Hasilnya tersimpan di perangkat dan dikirim otomatis saat online.",
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center,
            )
        }
        Spacer(Modifier.weight(1f))
        Mascot(message = if (!result.showsStars) "Kerja bagus! Materinya sudah kamu pelajari." else if (result.stars == 3) "Hebat sekali! Pak Singa bangga padamu!" else "Terus berlatih, kamu pasti bisa!")
        Spacer(Modifier.height(20.dp))
        MaterialButton(
            text = "LANJUT",
            face = MaterialTheme.colorScheme.secondary,
            edge = LocalExtraColors.current.secondaryEdge,
            contentColor = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.fillMaxWidth(),
            onClick = onContinue,
        )
    }
}

/**
 * One quiz answer. Pops when picked; after PERIKSA the right answer pulses and a wrong pick shakes.
 */
@Composable
private fun QuizOptionRow(text: String, index: Int, isSelected: Boolean, checked: Boolean, isRight: Boolean, borderColor: Color, onSelect: (Int) -> Unit) {
    val scale = remember { Animatable(1f) }
    val shake = remember { Animatable(0f) }
    // Picked: a quick pop.
    LaunchedEffect(isSelected) {
        if (isSelected && !checked) { scale.snapTo(0.95f); scale.animateTo(1f, spring(dampingRatio = 0.4f, stiffness = 600f)) }
    }
    // Checked: the right answer pulses, a wrong pick shakes.
    LaunchedEffect(checked) {
        if (!checked) return@LaunchedEffect
        when {
            isRight -> { scale.animateTo(1.05f, tween(140)); scale.animateTo(1f, spring(dampingRatio = 0.35f, stiffness = 400f)) }
            isSelected -> { repeat(3) { shake.animateTo(12f, tween(45)); shake.animateTo(-12f, tween(45)) }; shake.animateTo(0f, tween(45)) }
        }
    }
    Row(
        modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp)
            .graphicsLayer { scaleX = scale.value; scaleY = scale.value; translationX = shake.value.dp.toPx() }
            .clip(MaterialTheme.shapes.large)
            .background(if (isSelected || (checked && isRight)) borderColor.copy(alpha = 0.10f) else MaterialTheme.colorScheme.surface)
            .border(2.dp, borderColor, MaterialTheme.shapes.large)
            .clickable(enabled = !checked) { onSelect(index) }
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text, style = MaterialTheme.typography.bodyLarge.copy(fontSize = 16.sp), color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
        AnimatedVisibility(visible = checked && (isRight || isSelected), enter = scaleIn(spring(dampingRatio = 0.4f, stiffness = 500f)) + fadeIn()) {
            Icon(
                if (isRight) Icons.Filled.CheckCircle else Icons.Filled.Cancel,
                contentDescription = if (isRight) "Jawaban benar" else "Jawaban salah",
                tint = borderColor, modifier = Modifier.size(24.dp),
            )
        }
    }
}

/** Under the result stars: "+30 koin" (with the streak bonus), fading in after the coins fly to the wallet. */
@Composable
private fun CoinEarnedLine(reward: org.ambatujudge.legaloo.data.CoinReward) {
    val alpha = remember { Animatable(0f) }
    LaunchedEffect(reward) { kotlinx.coroutines.delay(3800); alpha.animateTo(1f, tween(400)) } // after the flying coins and their label
    Row(Modifier.graphicsLayer { this.alpha = alpha.value }, verticalAlignment = Alignment.CenterVertically) {
        org.ambatujudge.legaloo.ui.components.CoinIcon(size = 22.dp)
        Spacer(Modifier.size(6.dp))
        val bonus = if (reward.multiplier > 1.0) " (bonus streak " + org.ambatujudge.legaloo.data.CoinRules.multiplierLabel(reward.multiplier) + ")" else ""
        Text("+" + reward.coins + " koin masuk dompet" + bonus, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onBackground)
    }
}
