package org.ambatujudge.legaloo.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Gavel
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Toll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.text.KeyboardOptions
import org.ambatujudge.legaloo.data.JUDGE_REASONING_MAX
import org.ambatujudge.legaloo.data.JudgeCase
import org.ambatujudge.legaloo.data.JudgeOption
import org.ambatujudge.legaloo.data.KeyPointResult
import org.ambatujudge.legaloo.ui.components.LegalooButton
import org.ambatujudge.legaloo.ui.components.LegalooCard
import org.ambatujudge.legaloo.ui.components.LoadStatus
import org.ambatujudge.legaloo.ui.components.pressClickable
import org.ambatujudge.legaloo.ui.components.pressOffset
import org.ambatujudge.legaloo.ui.components.rememberPressState
import org.ambatujudge.legaloo.ui.theme.LegalooTheme
import org.ambatujudge.legaloo.viewmodel.JudgeOutcome
import org.ambatujudge.legaloo.viewmodel.JudgePhase
import org.ambatujudge.legaloo.viewmodel.JudgeUiState
import org.ambatujudge.legaloo.viewmodel.JudgeViewModel

private val RightGreen = Color(0xFF2E9E5B)
private val Gold = Color(0xFFFAB826)

/** Judge Mode of one chapter: the case list, or the case being played. */
@Composable
fun JudgeScreen(viewModel: JudgeViewModel, onClose: () -> Unit, modifier: Modifier = Modifier) {
    val state by viewModel.state.collectAsState()
    val inCase = state.current != null
    BackHandler(enabled = inCase) { viewModel.closeCase() }

    Column(modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).imePadding()) {
        TopRow(
            title = state.current?.title ?: "Jadi Hakim",
            tokensLeft = state.tokensLeft,
            onBack = { if (inCase) viewModel.closeCase() else onClose() },
        )
        when {
            state.isLoading || (state.loadError != null && state.cases.isEmpty()) ->
                LoadStatus(error = if (state.isLoading) null else state.loadError, onRetry = viewModel::load)
            state.cases.isEmpty() ->
                Text("Belum ada kasus untuk bab ini.", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(28.dp))
            inCase -> CaseView(
                state = state,
                onChoose = viewModel::chooseVerdict,
                onCheck = viewModel::checkVerdict,
                onReasoningChange = viewModel::onReasoningChange,
                onSendReasoning = viewModel::sendReasoning,
                onSendVerdictOnly = viewModel::sendVerdictOnly,
                onReplay = viewModel::replay,
                onDone = viewModel::closeCase,
            )
            else -> CaseList(cases = state.cases, onOpen = viewModel::openCase)
        }
    }
}

@Composable
private fun TopRow(title: String, tokensLeft: Int?, onBack: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(
            Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Kembali",
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(28.dp).clip(CircleShape).clickable(onClick = onBack),
        )
        Spacer(Modifier.width(12.dp))
        Text(title, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onBackground, modifier = Modifier.weight(1f), maxLines = 1)
        if (tokensLeft != null) {
            Row(
                Modifier.background(Gold.copy(alpha = 0.18f), MaterialTheme.shapes.medium).padding(horizontal = 10.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Filled.Toll, contentDescription = null, tint = Color(0xFFB7791F), modifier = Modifier.size(18.dp))
                Text(" $tokensLeft", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
            }
        }
    }
}

@Composable
private fun CaseList(cases: List<JudgeCase>, onOpen: (Int) -> Unit) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
            "Baca kasusnya, pilih putusan yang adil, lalu jelaskan alasanmu. Menilai alasan memakai 1 Token Hakim.",
            style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        cases.forEachIndexed { i, case ->
            val press = rememberPressState(maxDepth = 4.dp)
            val shape = MaterialTheme.shapes.large
            Box(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.outline, shape).clip(shape).pressClickable(press) { onOpen(case.id) }) {
                Row(
                    Modifier.pressOffset(press).fillMaxWidth().padding(bottom = 4.dp).background(MaterialTheme.colorScheme.surface, shape)
                        .border(2.dp, MaterialTheme.colorScheme.outline, shape).padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.size(44.dp).background(MaterialTheme.colorScheme.primary, CircleShape), contentAlignment = Alignment.Center) {
                        Icon(Icons.Filled.Gavel, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimary)
                    }
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text("KASUS ${i + 1}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                        Text(case.title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                    }
                    StarRow(case.bestStars, size = 18)
                }
            }
        }
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun CaseView(
    state: JudgeUiState,
    onChoose: (Int) -> Unit,
    onCheck: () -> Unit,
    onReasoningChange: (String) -> Unit,
    onSendReasoning: () -> Unit,
    onSendVerdictOnly: () -> Unit,
    onReplay: () -> Unit,
    onDone: () -> Unit,
) {
    val case = state.current ?: return
    val outcome = state.outcome
    Column(Modifier.fillMaxSize()) {
        Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
            if (state.phase == JudgePhase.RESULT && outcome != null) {
                ResultView(outcome)
            } else {
                ContentCard {
                    Text("KASUS", style = MaterialTheme.typography.labelLarge.copy(letterSpacing = 1.2.sp), color = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.height(6.dp))
                    Text(case.scenario, style = MaterialTheme.typography.bodyLarge.copy(fontSize = 16.sp, lineHeight = 25.sp), color = MaterialTheme.colorScheme.onSurface)
                }
                Spacer(Modifier.height(16.dp))
                Text("Apa putusanmu?", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onBackground)
                Spacer(Modifier.height(10.dp))
                VerdictOptions(case.options, selected = state.verdict, checked = state.phase != JudgePhase.CHOOSE, onChoose = onChoose)
                if (state.phase != JudgePhase.CHOOSE) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        if (state.verdictCorrect) "Putusanmu tepat!" else "Putusan ini kurang tepat.",
                        style = MaterialTheme.typography.titleMedium,
                        color = if (state.verdictCorrect) RightGreen else MaterialTheme.colorScheme.error,
                    )
                    if (case.explanation.isNotBlank()) {
                        Spacer(Modifier.height(10.dp))
                        ExplanationCard(case.explanation)
                    }
                    Spacer(Modifier.height(16.dp))
                    ReasoningSection(state, onReasoningChange)
                }
                Spacer(Modifier.height(16.dp))
            }
        }
        Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp)) {
            when (state.phase) {
                JudgePhase.CHOOSE -> LegalooButton(text = "PERIKSA", onClick = { if (state.verdict >= 0) onCheck() }, fontSize = 17.sp)
                JudgePhase.VERDICT_CHECKED, JudgePhase.GRADING -> {
                    val grading = state.phase == JudgePhase.GRADING
                    if (state.canReason) {
                        LegalooButton(text = "KIRIM ALASAN (1 TOKEN)", onClick = onSendReasoning, fontSize = 16.sp, loading = grading)
                        Spacer(Modifier.height(8.dp))
                        Text(
                            "Lewati alasan (maks. 1 bintang)",
                            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth().clickable(enabled = !grading, onClick = onSendVerdictOnly).padding(6.dp),
                        )
                    } else {
                        LegalooButton(text = "SIMPAN PUTUSAN", onClick = onSendVerdictOnly, fontSize = 17.sp, loading = grading)
                    }
                }
                JudgePhase.RESULT -> {
                    LegalooButton(text = "SELESAI", onClick = onDone, fontSize = 17.sp)
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "Main lagi", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary, textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().clickable(onClick = onReplay).padding(6.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun VerdictOptions(options: List<JudgeOption>, selected: Int, checked: Boolean, onChoose: (Int) -> Unit) {
    options.forEachIndexed { index, option ->
        val isSelected = index == selected
        val border = when {
            checked && option.correct -> RightGreen
            checked && isSelected -> MaterialTheme.colorScheme.error
            isSelected -> MaterialTheme.colorScheme.primary
            else -> MaterialTheme.colorScheme.outline
        }
        Box(
            Modifier.fillMaxWidth().padding(bottom = 10.dp).clip(MaterialTheme.shapes.large)
                .background(if (isSelected || (checked && option.correct)) border.copy(alpha = 0.10f) else MaterialTheme.colorScheme.surface)
                .border(2.dp, border, MaterialTheme.shapes.large)
                .clickable(enabled = !checked) { onChoose(index) }
                .padding(horizontal = 16.dp, vertical = 14.dp),
        ) {
            Text(option.text, style = MaterialTheme.typography.bodyLarge.copy(fontSize = 16.sp), color = MaterialTheme.colorScheme.onSurface)
        }
    }
}

@Composable
private fun ReasoningSection(state: JudgeUiState, onReasoningChange: (String) -> Unit) {
    if (state.phase == JudgePhase.GRADING) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 3.dp, color = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.width(12.dp))
            Text("Hakim sedang menilai...", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onBackground)
        }
        return
    }
    state.message?.let {
        Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(12.dp))
    }
    if (!state.canReason) return
    Text("Kenapa?", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onBackground)
    Text("Jelaskan dalam 1–3 kalimat kenapa putusan itu adil.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Spacer(Modifier.height(8.dp))
    OutlinedTextField(
        value = state.reasoning,
        onValueChange = onReasoningChange,
        modifier = Modifier.fillMaxWidth().heightIn(min = 120.dp),
        placeholder = { Text("Menurutku putusan ini adil karena…") },
        isError = state.reasoningError != null,
        supportingText = {
            Row(Modifier.fillMaxWidth()) {
                Text(state.reasoningError.orEmpty(), modifier = Modifier.weight(1f), color = MaterialTheme.colorScheme.error)
                Text("${state.reasoning.length}/$JUDGE_REASONING_MAX")
            }
        },
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
        shape = MaterialTheme.shapes.large,
        colors = OutlinedTextFieldDefaults.colors(unfocusedContainerColor = MaterialTheme.colorScheme.surface, focusedContainerColor = MaterialTheme.colorScheme.surface),
    )
}

@Composable
private fun ResultView(outcome: JudgeOutcome) {
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Spacer(Modifier.height(8.dp))
        Text("HASIL SIDANG", style = MaterialTheme.typography.labelLarge.copy(letterSpacing = 1.5.sp), color = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.height(12.dp))
        StarRow(outcome.stars, size = 56)
        Spacer(Modifier.height(10.dp))
        Text(
            if (outcome.verdictCorrect) "Putusanmu tepat!" else "Putusanmu kurang tepat.",
            style = MaterialTheme.typography.titleMedium,
            color = if (outcome.verdictCorrect) RightGreen else MaterialTheme.colorScheme.error,
        )
        if (outcome.bestStars > outcome.stars) {
            Text("Rekor terbaikmu tetap ${outcome.bestStars} bintang.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
    Spacer(Modifier.height(16.dp))
    if (outcome.feedback.isNotBlank()) {
        LegalooCard {
            Text("Kata Pak Hakim", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.height(6.dp))
            Text(outcome.feedback, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
        }
        Spacer(Modifier.height(12.dp))
    }
    if (outcome.points.isNotEmpty()) {
        Text("Poin kunci", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onBackground)
        Spacer(Modifier.height(8.dp))
        outcome.points.forEach { KeyPointRow(it) }
    }
    outcome.note?.takeIf { it.isNotBlank() }?.let {
        Spacer(Modifier.height(8.dp))
        Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun KeyPointRow(point: KeyPointResult) {
    Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), verticalAlignment = Alignment.Top) {
        Icon(
            if (point.covered) Icons.Filled.CheckCircle else Icons.Filled.Cancel,
            contentDescription = if (point.covered) "Sudah kamu sebut" else "Belum kamu sebut",
            tint = if (point.covered) RightGreen else MaterialTheme.colorScheme.error,
            modifier = Modifier.size(22.dp),
        )
        Spacer(Modifier.width(10.dp))
        Text(point.text, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
    }
}

@Composable
private fun StarRow(stars: Int, size: Int) {
    Row {
        for (i in 0 until 3) {
            Icon(
                Icons.Filled.Star, contentDescription = if (i == 0) "$stars dari 3 bintang" else null,
                tint = if (i < stars) Gold else MaterialTheme.colorScheme.outline, modifier = Modifier.size(size.dp),
            )
        }
    }
}

@Preview(showBackground = true, widthDp = 395, heightDp = 800)
@Composable
private fun JudgeResultPreview() {
    LegalooTheme {
        Column(Modifier.padding(20.dp)) {
            ResultView(
                JudgeOutcome(
                    stars = 2, bestStars = 2, verdictCorrect = true, graded = true,
                    points = listOf(KeyPointResult("Semua anak berhak ikut bermain", true), KeyPointResult("Beni perlu diajak bicara, bukan dihukum", false)),
                    feedback = "Alasanmu sudah bagus! Coba sebutkan juga cara menyelesaikannya dengan baik.",
                ),
            )
        }
    }
}
