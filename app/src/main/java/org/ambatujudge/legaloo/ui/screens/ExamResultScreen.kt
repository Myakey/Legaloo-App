package org.ambatujudge.legaloo.ui.screens

import androidx.compose.animation.animateContentSize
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.ambatujudge.legaloo.data.Course
import org.ambatujudge.legaloo.data.ExamResult
import org.ambatujudge.legaloo.data.ExamReviewItem
import org.ambatujudge.legaloo.data.LegalooRepository
import org.ambatujudge.legaloo.data.QuizOption
import org.ambatujudge.legaloo.data.StepContent
import org.ambatujudge.legaloo.data.UserProgress
import org.ambatujudge.legaloo.ui.components.LegalooButton
import org.ambatujudge.legaloo.ui.theme.LegalooTheme

private val PassGreen = Color(0xFF2E9E5B)
private val FailOrange = Color(0xFFF08A24)
private val StarGold = Color(0xFFFAB826)

/** Status line under the score, from planning 5.2-C. */
internal fun examStatusText(result: ExamResult): String = when {
    result.passed && result.nextCourseUnlocked -> "Lulus! Bab berikutnya terbuka"
    result.passed -> "Lulus!"
    result.examPassed -> "Belum mencapai KKM ${result.passingScore} kali ini, tapi ujian bab ini sudah pernah lulus."
    else -> "Belum mencapai KKM ${result.passingScore}"
}

/**
 * Result of the chapter exam just submitted ([LegalooRepository.lastExamResult]).
 * [onNextChapter] is null when there is no next chapter to open.
 */
@Composable
fun ExamResultScreen(onRetry: () -> Unit, onBack: () -> Unit, onNextChapter: ((Int) -> Unit)?, modifier: Modifier = Modifier) {
    val result by LegalooRepository.lastExamResult.collectAsState()
    val current = result
    if (current == null) {
        // E.g. the app was restarted on this screen: the result is gone, the score is on the map.
        Column(modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).padding(28.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
            Text("Hasil ujian tidak tersedia. Nilaimu tetap tercatat di peta bab.", style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(16.dp))
            LegalooButton(text = "KEMBALI KE BAB", onClick = onBack, fontSize = 17.sp)
        }
        return
    }
    val nextCourseId = remember(current) { nextCourseId(current.course) }
    ExamResultContent(
        result = current,
        questions = LegalooRepository.lastExamQuestions,
        onRetry = onRetry,
        onBack = onBack,
        onNextChapter = if (current.passed && current.nextCourseUnlocked && nextCourseId != null && onNextChapter != null) {
            { onNextChapter(nextCourseId) }
        } else null,
        modifier = modifier,
    )
}

/** The chapter after [course] in the user's list, by number. */
private fun nextCourseId(course: Course): Int? =
    LegalooRepository.courses.value.filter { it.number > course.number }.minByOrNull { it.number }?.id

@Composable
private fun ExamResultContent(
    result: ExamResult,
    questions: List<StepContent.Quiz>,
    onRetry: () -> Unit,
    onBack: () -> Unit,
    onNextChapter: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    LazyColumn(
        modifier = modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).statusBarsPadding().navigationBarsPadding(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        item {
            Text("HASIL UJIAN", style = MaterialTheme.typography.labelLarge.copy(letterSpacing = 1.5.sp), color = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.height(4.dp))
            Text(result.course.title, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onBackground, textAlign = TextAlign.Center)
        }
        item { ScoreCircle(score = result.score, passed = result.passed) }
        item {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    examStatusText(result),
                    style = MaterialTheme.typography.titleMedium,
                    color = if (result.passed) PassGreen else FailOrange,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(4.dp))
                Text("${result.correctCount} dari ${result.total} soal benar", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(12.dp))
                Row {
                    for (i in 0 until 3) {
                        Icon(
                            Icons.Filled.Star,
                            contentDescription = if (i == 0) "${result.bestStars} dari 3 bintang" else null,
                            tint = if (i < result.bestStars) StarGold else MaterialTheme.colorScheme.outline,
                            modifier = Modifier.size(32.dp),
                        )
                    }
                }
            }
        }
        item { RecordedScoreCard(result) }
        if (result.review.isNotEmpty()) {
            item {
                Text("Pembahasan soal", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onBackground, modifier = Modifier.fillMaxWidth())
            }
            itemsIndexed(result.review, key = { _, item -> item.position }) { i, item ->
                ReviewItem(number = i + 1, item = item, question = questions.getOrNull(i))
            }
        }
        item {
            Spacer(Modifier.height(8.dp))
            LegalooButton(text = "ULANGI UJIAN", onClick = onRetry, fontSize = 17.sp,
                containerColor = MaterialTheme.colorScheme.surface, edgeColor = MaterialTheme.colorScheme.outline,
                contentColor = MaterialTheme.colorScheme.primary, borderColor = MaterialTheme.colorScheme.outline)
            Spacer(Modifier.height(12.dp))
            if (onNextChapter != null) LegalooButton(text = "LANJUT KE BAB BERIKUTNYA", onClick = onNextChapter, fontSize = 17.sp)
            else LegalooButton(text = "KEMBALI KE BAB", onClick = onBack, fontSize = 17.sp)
        }
    }
}

@Composable
private fun ScoreCircle(score: Int, passed: Boolean) {
    val color = if (passed) PassGreen else FailOrange
    Box(
        Modifier.padding(vertical = 8.dp).size(150.dp).background(color.copy(alpha = 0.12f), CircleShape).border(8.dp, color, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(score.toString(), style = MaterialTheme.typography.displayMedium, color = color)
            Text("/100", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun RecordedScoreCard(result: ExamResult) {
    Column(
        Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceVariant, MaterialTheme.shapes.large).padding(16.dp),
    ) {
        Text("Nilai tercatat: ${result.recordedScore} (percobaan pertama)", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
        if (!result.isFirstAttempt) {
            Spacer(Modifier.height(4.dp))
            Text("Percobaan ke-${result.attemptNumber} tidak mengubah nilai tercatat.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.height(4.dp))
        Text("Ujian ulang boleh kapan saja untuk latihan.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** One reviewed question: ✔/✘ and the question; tap to show your answer, the right one and the explanation. */
@Composable
private fun ReviewItem(number: Int, item: ExamReviewItem, question: StepContent.Quiz?) {
    var expanded by rememberSaveable(item.position) { mutableStateOf(false) }
    val mark = if (item.correct) PassGreen else MaterialTheme.colorScheme.error
    Column(
        Modifier.fillMaxWidth()
            .background(MaterialTheme.colorScheme.surface, MaterialTheme.shapes.large)
            .border(2.dp, MaterialTheme.colorScheme.outline, MaterialTheme.shapes.large)
            .clickable(role = Role.Button, onClickLabel = if (expanded) "Tutup pembahasan" else "Lihat pembahasan") { expanded = !expanded }
            .padding(14.dp)
            .animateContentSize(),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                if (item.correct) Icons.Filled.CheckCircle else Icons.Filled.Cancel,
                contentDescription = if (item.correct) "Benar" else "Salah",
                tint = mark, modifier = Modifier.size(24.dp),
            )
            Spacer(Modifier.width(10.dp))
            Text(
                question?.question ?: "Soal $number",
                style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface,
                maxLines = if (expanded) Int.MAX_VALUE else 2, modifier = Modifier.weight(1f),
            )
            Icon(if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (expanded) {
            Spacer(Modifier.height(10.dp))
            val options = question?.options.orEmpty()
            val yours = item.selectedIndex?.let { options.getOrNull(it)?.text ?: "Pilihan ${it + 1}" } ?: "Tidak dijawab"
            val right = options.getOrNull(item.correctIndex)?.text ?: "Pilihan ${item.correctIndex + 1}"
            Text("Jawabanmu: $yours", style = MaterialTheme.typography.bodyMedium, color = mark)
            if (!item.correct) Text("Jawaban benar: $right", style = MaterialTheme.typography.bodyMedium, color = PassGreen)
            item.explanation?.takeIf { it.isNotBlank() }?.let {
                Spacer(Modifier.height(8.dp))
                ExplanationCard(it)
            }
        }
    }
}

@Preview(showBackground = true, widthDp = 395, heightDp = 900)
@Composable
private fun ExamResultPreview() {
    val q = StepContent.Quiz("Indonesia adalah negara hukum. Artinya…", listOf(QuizOption("Semua orang harus taat hukum"), QuizOption("Hukum hanya berlaku di kota")))
    LegalooTheme {
        ExamResultContent(
            result = ExamResult(
                score = 80, correctCount = 8, total = 10, attemptNumber = 2, isFirstAttempt = false, recordedScore = 60,
                passed = true, examPassed = true, nextCourseUnlocked = true, stars = 2, bestStars = 2,
                review = listOf(ExamReviewItem(1, 0, 0, true, "Semua orang, termasuk pemimpin, harus taat hukum."), ExamReviewItem(2, null, 0, false, null)),
                course = Course(1, 1, "Aturan di Sekitarku", 1f, "BAB 1", false, emptyList()),
                progress = UserProgress("Budi", 7, 6, 10, emptyList(), 2, 1),
            ),
            questions = listOf(q, q),
            onRetry = {}, onBack = {}, onNextChapter = {},
        )
    }
}
