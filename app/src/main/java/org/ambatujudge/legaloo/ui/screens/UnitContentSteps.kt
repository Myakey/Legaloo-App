package org.ambatujudge.legaloo.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BrokenImage
import androidx.compose.material.icons.outlined.Lightbulb
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.SubcomposeAsyncImage
import coil.request.ImageRequest
import org.ambatujudge.legaloo.data.StepContent
import org.ambatujudge.legaloo.ui.theme.LegalooTheme

private val SolutionGreen = Color(0xFF2E9E5B)

/** Badge text for a quiz category; null (no badge) for a missing or unknown one. */
internal fun quizCategoryLabel(category: String?): String? = when (category) {
    "BASIC" -> "Dasar"
    "ILLUSTRATION" -> "Ilustrasi"
    "ANALYSIS" -> "Analisis"
    else -> null
}

/**
 * The feedback line after PERIKSA without the explanation, which shows in its own card below. The seed's feedback
 * repeats it ("Benar! Aturan dibuat agar…"), so only "Benar!" stays. If nothing is left, a plain verdict is shown.
 */
internal fun feedbackWithoutExplanation(feedback: String, explanation: String?, correct: Boolean): String {
    val fallback = if (correct) "Benar!" else "Belum tepat."
    if (explanation.isNullOrBlank()) return feedback.ifBlank { fallback }
    return feedback.replace(explanation.trim(), "").trim().ifEmpty { fallback }
}

/** `IMAGE` step: the illustration in a 3:2 frame inside a content card, caption below. */
@Composable
internal fun ImageStep(image: StepContent.Image) {
    ContentCard {
        LessonImage(url = image.imageUrl, alt = image.alt)
        if (image.caption.isNotBlank()) {
            Spacer(Modifier.height(12.dp))
            Text(image.caption, style = MaterialTheme.typography.bodyLarge.copy(fontSize = 16.sp, lineHeight = 24.sp), color = MaterialTheme.colorScheme.onSurface)
        }
    }
}

/**
 * A 3:2 picture from the lesson bucket. A spinner while it loads; if it fails (e.g. offline),
 * a grey box with [errorText] (the [alt] text by default) so the content still reads.
 */
@Composable
internal fun LessonImage(url: String, alt: String, modifier: Modifier = Modifier, errorText: String = alt) {
    val shape = MaterialTheme.shapes.medium
    SubcomposeAsyncImage(
        model = ImageRequest.Builder(LocalContext.current).data(url).crossfade(true).build(),
        contentDescription = alt.ifBlank { null },
        contentScale = ContentScale.Crop,
        modifier = modifier.fillMaxWidth().aspectRatio(3f / 2f).clip(shape).background(MaterialTheme.colorScheme.surface),
        loading = {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = MaterialTheme.colorScheme.primary, modifier = Modifier.size(32.dp), strokeWidth = 3.dp)
            }
        },
        error = { ImageErrorBox(errorText) },
    )
}

/** Shown when a picture can't be loaded: an image icon and the alt text. */
@Composable
internal fun ImageErrorBox(alt: String, modifier: Modifier = Modifier) {
    Column(
        modifier.fillMaxSize().background(Color(0xFFE3E5EC)).padding(16.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(Icons.Outlined.BrokenImage, contentDescription = null, tint = Color(0xFF6B7186), modifier = Modifier.size(36.dp))
        if (alt.isNotBlank()) {
            Spacer(Modifier.height(8.dp))
            Text(alt, style = MaterialTheme.typography.bodySmall, color = Color(0xFF4A4F63), textAlign = TextAlign.Center, maxLines = 6)
        }
    }
}

/** `CASE` step: the story, the numbered analysis, then the solution on a soft green card. */
@Composable
internal fun CaseStep(case: StepContent.Case) {
    ContentCard {
        SectionLabel("Cerita kasus")
        Spacer(Modifier.height(8.dp))
        Text(case.story, style = MaterialTheme.typography.bodyLarge.copy(fontSize = 16.sp, lineHeight = 25.sp), color = MaterialTheme.colorScheme.onSurface)
    }
    if (case.analysis.isNotEmpty()) {
        Spacer(Modifier.height(16.dp))
        SectionLabel("Analisis")
        Spacer(Modifier.height(8.dp))
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            case.analysis.forEachIndexed { i, point -> NumberedPoint(i + 1, point) }
        }
    }
    if (case.solution.isNotBlank()) {
        Spacer(Modifier.height(16.dp))
        Column(
            Modifier.fillMaxWidth().clip(MaterialTheme.shapes.large)
                .background(SolutionGreen.copy(alpha = 0.10f))
                .border(2.dp, SolutionGreen.copy(alpha = 0.55f), MaterialTheme.shapes.large)
                .padding(18.dp),
        ) {
            Text("KESIMPULAN SOLUSI", style = MaterialTheme.typography.labelLarge.copy(letterSpacing = 1.2.sp), color = SolutionGreen)
            Spacer(Modifier.height(8.dp))
            Text(case.solution, style = MaterialTheme.typography.bodyLarge.copy(fontSize = 16.sp, lineHeight = 25.sp), color = MaterialTheme.colorScheme.onSurface)
        }
    }
}

/** "Poin kunci" card under a READ step's paragraphs. */
@Composable
internal fun KeyPointsCard(points: List<String>) {
    val accent = MaterialTheme.colorScheme.secondary
    Column(
        Modifier.fillMaxWidth().clip(MaterialTheme.shapes.large)
            .background(accent.copy(alpha = 0.14f))
            .border(2.dp, accent.copy(alpha = 0.6f), MaterialTheme.shapes.large)
            .padding(18.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Outlined.Lightbulb, contentDescription = null, tint = MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(6.dp))
            Text("Poin kunci", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
        }
        Spacer(Modifier.height(10.dp))
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            points.forEach { point ->
                Row {
                    Text("•", style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.padding(end = 8.dp))
                    Text(point, style = MaterialTheme.typography.bodyLarge.copy(fontSize = 16.sp, lineHeight = 23.sp), color = MaterialTheme.colorScheme.onSurface)
                }
            }
        }
    }
}

/** Small outlined badge above a quiz question: Dasar / Ilustrasi / Analisis. */
@Composable
internal fun CategoryBadge(label: String) {
    Text(
        label.uppercase(),
        style = MaterialTheme.typography.labelMedium.copy(letterSpacing = 1.sp),
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.clip(MaterialTheme.shapes.small)
            .border(1.5.dp, MaterialTheme.colorScheme.primary, MaterialTheme.shapes.small)
            .padding(horizontal = 8.dp, vertical = 3.dp),
    )
}

/** Shown after PERIKSA: why the right answer is right. */
@Composable
internal fun ExplanationCard(text: String) {
    Column(
        Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium)
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .padding(horizontal = 14.dp, vertical = 12.dp),
    ) {
        Text("Pembahasan", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.height(4.dp))
        Text(text, style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 21.sp), color = MaterialTheme.colorScheme.onSurface)
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(text.uppercase(), style = MaterialTheme.typography.labelLarge.copy(letterSpacing = 1.2.sp, fontWeight = FontWeight.ExtraBold), color = MaterialTheme.colorScheme.primary)
}

@Composable
private fun NumberedPoint(number: Int, text: String) {
    Row(verticalAlignment = Alignment.Top) {
        Box(Modifier.size(26.dp).background(MaterialTheme.colorScheme.primary, CircleShape), contentAlignment = Alignment.Center) {
            Text(number.toString(), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onPrimary)
        }
        Spacer(Modifier.width(10.dp))
        Text(text, style = MaterialTheme.typography.bodyLarge.copy(fontSize = 16.sp, lineHeight = 23.sp), color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.padding(top = 2.dp))
    }
}

// ---- Previews ----

@Preview(showBackground = true, widthDp = 395)
@Composable
private fun ImageStepErrorPreview() {
    LegalooTheme {
        Column(Modifier.padding(20.dp)) {
            ContentCard {
                Box(Modifier.fillMaxWidth().aspectRatio(3f / 2f).clip(MaterialTheme.shapes.medium)) {
                    ImageErrorBox("Ilustrasi kartun tiga panel: rumah, sekolah, dan jalan, masing-masing dengan contoh aturannya.")
                }
                Spacer(Modifier.height(12.dp))
                Text("Aturan ada di rumah, sekolah, dan jalan.", style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
            }
        }
    }
}

@Preview(showBackground = true, widthDp = 395)
@Composable
private fun CaseStepPreview() {
    LegalooTheme {
        Column(Modifier.padding(20.dp)) {
            CaseStep(
                StepContent.Case(
                    story = "Saat istirahat, Beni langsung menyerobot ke depan antrean kantin karena lapar.",
                    analysis = listOf("Beni melanggar aturan antre.", "Teman lain dirugikan.", "Aturan antre ada agar semua mendapat giliran secara adil."),
                    solution = "Beni sebaiknya kembali ke belakang antrean dan meminta maaf.",
                ),
            )
            Spacer(Modifier.height(16.dp))
            KeyPointsCard(listOf("Aturan = petunjuk boleh dan tidak boleh", "Hukum = aturan dari negara"))
        }
    }
}
