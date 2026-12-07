package org.ambatujudge.legaloo.ui.screens

import org.ambatujudge.legaloo.ui.components.SyncStatusChip
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.ambatujudge.legaloo.data.Course
import org.ambatujudge.legaloo.data.SessionStore
import org.ambatujudge.legaloo.ui.theme.LocalExtraColors
import org.ambatujudge.legaloo.ui.components.LoadStatus
import org.ambatujudge.legaloo.ui.components.pressClickable
import org.ambatujudge.legaloo.ui.components.pressOffset
import org.ambatujudge.legaloo.ui.components.rememberAnimatedProgress
import org.ambatujudge.legaloo.ui.components.rememberPressState
import org.ambatujudge.legaloo.viewmodel.CourseViewModel

@Composable
fun CourseListScreen(viewModel: CourseViewModel, onCourseClick: (Int) -> Unit, modifier: Modifier = Modifier) {
    val courses by viewModel.courses.collectAsState()
    val error by viewModel.error.collectAsState()
    val syncStatus by viewModel.syncStatus.collectAsState()
    LaunchedEffect(Unit) { viewModel.refresh() }
    Column(modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).padding(horizontal = 28.dp)) {
        Spacer(Modifier.height(16.dp))
        Text("Kursus", style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.onBackground)
        val educationLevel = remember { SessionStore.educationLevel }
        if (educationLevel != null) {
            Text("Materi jenjang ${educationLevel.name}", style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.height(8.dp))
        SyncStatusChip(syncStatus)
        Spacer(Modifier.height(16.dp))
        if (courses.isEmpty()) LoadStatus(error = error, onRetry = viewModel::refresh)
        else LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp), contentPadding = PaddingValues(bottom = 16.dp)) {
            items(courses, key = { it.id }) { course ->
                CourseCard(course = course, onClick = { onCourseClick(course.id) })
            }
        }
    }
}

@Composable
private fun CourseCard(course: Course, onClick: () -> Unit) {
    val press = rememberPressState(maxDepth = 4.dp)
    val colorScheme = MaterialTheme.colorScheme
    val shapes = MaterialTheme.shapes
    Box(Modifier.fillMaxWidth().background(colorScheme.outline, shapes.large).clip(shapes.large).pressClickable(press, onClick)) {
        Row(Modifier.pressOffset(press).fillMaxWidth().padding(bottom = 4.dp).background(colorScheme.surface, shapes.large).border(2.dp, colorScheme.outline, shapes.large).padding(horizontal = 16.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            NumberBadge(course)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(course.title, style = MaterialTheme.typography.titleMedium, color = colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(8.dp))
                CourseProgressBar(progress = course.progress)
            }
        }
    }
}

@Composable
private fun NumberBadge(course: Course) {
    val colorScheme = MaterialTheme.colorScheme
    val shapes = MaterialTheme.shapes
    val extra = LocalExtraColors.current
    val (face, edge, numColor) = if (!course.isCurrent) Triple(colorScheme.primary, extra.primaryEdge, colorScheme.onPrimary) else Triple(colorScheme.secondary, extra.secondaryEdge, colorScheme.onSecondary)
    Box(Modifier.width(56.dp).height(60.dp)) {
        Box(Modifier.fillMaxSize().background(edge, shapes.medium))
        Box(Modifier.fillMaxWidth().height(56.dp).background(face, shapes.medium), contentAlignment = Alignment.Center) {
            Text(course.number.toString(), style = MaterialTheme.typography.headlineSmall, color = numColor)
        }
    }
}

@Composable
private fun CourseProgressBar(progress: Float, modifier: Modifier = Modifier) {
    val animated = rememberAnimatedProgress(progress)
    Box(modifier = modifier.fillMaxWidth().height(12.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceVariant)) {
        Box(Modifier.fillMaxWidth(animated).fillMaxHeight().background(MaterialTheme.colorScheme.primary, CircleShape))
    }
}

@androidx.compose.ui.tooling.preview.Preview(showBackground = true, widthDp = 395, heightDp = 850)
@Composable
// Preview only: it never runs in the app, so constructing the ViewModel here is fine.
@android.annotation.SuppressLint("ViewModelConstructorInComposable")
private fun CourseListPreview() {
    org.ambatujudge.legaloo.ui.theme.LegalooTheme { CourseListScreen(CourseViewModel(), {}) }
}
