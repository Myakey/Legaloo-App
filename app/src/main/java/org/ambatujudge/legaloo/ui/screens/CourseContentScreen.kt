package org.ambatujudge.legaloo.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.key
import org.ambatujudge.legaloo.data.Course
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.ambatujudge.legaloo.data.LevelNode
import org.ambatujudge.legaloo.data.LevelState
import org.ambatujudge.legaloo.data.LevelType
import org.ambatujudge.legaloo.data.UnitKind
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Gavel
import androidx.compose.ui.draw.clip
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.QuestionMark
import androidx.compose.material.icons.filled.Work
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.runtime.LaunchedEffect
import org.ambatujudge.legaloo.ui.components.LoadStatus
import org.ambatujudge.legaloo.ui.components.pressClickable
import org.ambatujudge.legaloo.ui.components.pressOffset
import org.ambatujudge.legaloo.ui.components.rememberPressState
import org.ambatujudge.legaloo.ui.theme.LegalooTheme
import org.ambatujudge.legaloo.ui.theme.LocalExtraColors
import org.ambatujudge.legaloo.viewmodel.CourseViewModel
import kotlinx.coroutines.launch

private val nodeOffsets = listOf(0, -56, -14, 42, 0, -56, -14, 42)

@Composable
fun CourseContentScreen(
    courseId: Int,
    viewModel: CourseViewModel,
    onStartLesson: (levelId: Int) -> Unit = {},
    onOpenJudge: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val courses by viewModel.courses.collectAsState()
    val isLoading by viewModel.isLoading.collectAsState()
    val error by viewModel.error.collectAsState()
    LaunchedEffect(courseId) { viewModel.refresh() }
    val course = courses.firstOrNull { it.id == courseId }
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    fun showSnackbar(message: String) {
        scope.launch {
            snackbarHostState.currentSnackbarData?.dismiss()
            snackbarHostState.showSnackbar(message)
        }
    }

    Box(modifier = modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        if (course == null && (isLoading || error != null || courses.isEmpty())) {
            LoadStatus(error = error, onRetry = viewModel::refresh)
        } else if (course == null) {
            Text(
                text = "Kursus tidak ditemukan",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.align(Alignment.Center),
            )
        } else {
            Column(modifier = Modifier.fillMaxSize()) {
                CourseHeader(
                    unitLabel = course.progressLabel,
                    title = course.title,
                    stars = course.stars,
                    maxStars = course.maxStars,
                    modifier = Modifier.padding(start = 19.dp, end = 19.dp, top = 10.dp),
                )
                if (course.usesSchoolMap()) {
                    SchoolMap(
                        course = course,
                        onLockedClick = { index, level -> showSnackbar(lockedMessage(index, level)) },
                        onStartLesson = onStartLesson,
                        onOpenJudge = onOpenJudge,
                        modifier = Modifier.weight(1f).fillMaxWidth().padding(top = 10.dp),
                    )
                } else LazyColumn(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    contentPadding = PaddingValues(top = 56.dp, bottom = 32.dp),
                ) {
                    itemsIndexed(course.levels, key = { _, level -> level.id }) { index, level ->
                        LevelRow(
                            level = level,
                            index = index,
                            xOffset = nodeOffsets[index % nodeOffsets.size].dp,
                            onLockedClick = { showSnackbar(lockedMessage(index, level)) },
                            onStartClick = { onStartLesson(level.id) },
                        )
                    }
                    // Judge Mode opens once every level of the chapter is completed (exam passed).
                    if (course.judgeUnlocked) {
                        item(key = "judge") {
                            JudgeCard(stars = course.judgeStars, maxStars = course.judgeMaxStars, onClick = onOpenJudge, modifier = Modifier.padding(horizontal = 19.dp, vertical = 8.dp))
                        }
                    }
                }
            }
        }
        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier.align(Alignment.BottomCenter).padding(16.dp),
        ) { data ->
            Snackbar(
                shape = MaterialTheme.shapes.large,
                containerColor = MaterialTheme.colorScheme.onSurface,
                contentColor = MaterialTheme.colorScheme.surface,
            ) {
                Text(text = data.visuals.message, style = MaterialTheme.typography.titleMedium.copy(fontSize = 15.sp))
            }
        }
    }
}

@Composable
private fun CourseHeader(unitLabel: String, title: String, stars: Int, maxStars: Int, modifier: Modifier = Modifier) {
    Box(modifier = modifier.fillMaxWidth().background(LocalExtraColors.current.primaryEdge, MaterialTheme.shapes.large)) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp)
                .background(MaterialTheme.colorScheme.primary, MaterialTheme.shapes.large)
                .padding(horizontal = 18.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(text = unitLabel, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.secondary)
                Text(text = title, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onPrimary)
            }
            if (maxStars > 0) {
                Icon(Icons.Filled.Star, contentDescription = null, tint = StarGold, modifier = Modifier.size(22.dp))
                Text(text = " $stars/$maxStars", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onPrimary)
            }
        }
    }
}

private val StarGold = Color(0xFFFAB826)

/** "Jadi Hakim" at the end of a finished chapter's map. */
@Composable
private fun JudgeCard(stars: Int, maxStars: Int, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val press = rememberPressState(maxDepth = 4.dp)
    val extra = LocalExtraColors.current
    val shape = MaterialTheme.shapes.large
    Box(modifier.fillMaxWidth().background(extra.secondaryEdge, shape).clip(shape).pressClickable(press, onClick)) {
        Row(
            Modifier.pressOffset(press).fillMaxWidth().padding(bottom = 4.dp).background(MaterialTheme.colorScheme.secondary, shape).padding(horizontal = 18.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(48.dp).background(MaterialTheme.colorScheme.primary, CircleShape), contentAlignment = Alignment.Center) {
                Icon(Icons.Filled.Gavel, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(26.dp))
            }
            Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
                Text("JADI HAKIM", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSecondary)
                Text("Putuskan kasus dan jelaskan alasanmu", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSecondary)
            }
            if (maxStars > 0) {
                Icon(Icons.Filled.Star, contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp))
                Text(" $stars/$maxStars", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSecondary)
            }
        }
    }
}

/** Snackbar for a locked node. A locked first unit means the whole chapter waits for the previous exam. */
internal fun lockedMessage(index: Int, level: LevelNode): String =
    if (index == 0 && level.unitKind != null) "Raih minimal 1 bintang di ujian bab sebelumnya" else "Selesaikan level sebelumnya dulu ya!"

/** Small name under a unit node; null for old content without units. */
internal fun unitName(kind: UnitKind?): String? = when (kind) {
    UnitKind.INTRO -> "Pengenalan"
    UnitKind.ILLUSTRATED -> "Ilustrasi"
    UnitKind.QUIZ -> "Kuis"
    UnitKind.ADVANCED -> "Lanjutan"
    UnitKind.EXAM -> "Ujian"
    UnitKind.PRACTICE -> "Praktik"
    null -> null
}

/** Stars show only on levels that give them: units 3 and 5, or any old level without a unit. */
internal fun LevelNode.showsStars(): Boolean = state == LevelState.COMPLETED && (unitKind?.givesStars ?: true)

/** SD chapter 1 gets the decorated school-yard map; every other chapter keeps the plain one. */
internal fun Course.usesSchoolMap(): Boolean = educationLevel == "SD" && number == 1

/** Level map drawn as a road to school (see [SchoolMapScenery]); rows follow [SchoolMapLayout]. */
@Composable
private fun SchoolMap(
    course: Course,
    onLockedClick: (Int, LevelNode) -> Unit,
    onStartLesson: (levelId: Int) -> Unit,
    onOpenJudge: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(modifier.verticalScroll(rememberScrollState())) {
        SchoolMapScenery(levels = course.levels, modifier = Modifier.matchParentSize())
        Column(Modifier.fillMaxWidth()) {
            Spacer(Modifier.height(SchoolMapLayout.TopPad))
            course.levels.forEachIndexed { index, level ->
                key(level.id) {
                    LevelRow(
                        level = level,
                        index = index,
                        xOffset = SchoolMapLayout.xOffset(index),
                        onLockedClick = { onLockedClick(index, level) },
                        onStartClick = { onStartLesson(level.id) },
                        rowHeight = SchoolMapLayout.RowHeight,
                        onScenery = true,
                    )
                }
            }
            Spacer(Modifier.height(SchoolMapLayout.SchoolHeight))
            if (course.judgeUnlocked) {
                JudgeCard(stars = course.judgeStars, maxStars = course.judgeMaxStars, onClick = onOpenJudge, modifier = Modifier.padding(horizontal = 19.dp, vertical = 8.dp))
            }
            Spacer(Modifier.height(32.dp))
        }
    }
}

/** On the painted map, labels and stars sit on a light pill so they stay readable over grass and road. */
private fun Modifier.sceneryPill(enabled: Boolean, color: Color): Modifier =
    if (enabled) background(color, CircleShape).padding(horizontal = 10.dp, vertical = 2.dp) else this

@Composable
private fun LevelRow(
    level: LevelNode,
    xOffset: Dp,
    onLockedClick: () -> Unit,
    onStartClick: () -> Unit,
    index: Int = 0,
    rowHeight: Dp? = null,
    onScenery: Boolean = false,
) {
    val pill = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f)
    // Nodes pop in one after the other when the map opens.
    val pop = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        kotlinx.coroutines.delay(70L * index)
        pop.animateTo(1f, androidx.compose.animation.core.spring(dampingRatio = 0.5f, stiffness = 320f))
    }
    Box(modifier = Modifier.graphicsLayer { scaleX = pop.value; scaleY = pop.value; alpha = pop.value.coerceIn(0f, 1f) }.fillMaxWidth().height(rowHeight ?: if (level.unitKind != null) 128.dp else 110.dp), contentAlignment = Alignment.TopCenter) {
        Column(modifier = Modifier.offset(x = xOffset), horizontalAlignment = Alignment.CenterHorizontally) {
            Box {
                LevelNodeView(level = level, onLockedClick = onLockedClick, onStartClick = onStartClick)
                level.examScore?.let { ScoreBadge(it, Modifier.align(Alignment.TopEnd).offset(x = 12.dp, y = (-8).dp)) }
            }
            unitName(level.unitKind)?.let {
                Text(it, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.offset(y = 4.dp).sceneryPill(onScenery, pill))
            }
            // Best result so far, kept on the map (stars never go down).
            if (level.showsStars()) {
                Row(modifier = Modifier.offset(y = if (onScenery) 6.dp else 4.dp).sceneryPill(onScenery, pill)) {
                    for (i in 0 until 3) {
                        Icon(
                            Icons.Filled.Star,
                            contentDescription = if (i == 0) "${level.stars} dari 3 bintang" else null,
                            tint = if (i < level.stars) StarGold else MaterialTheme.colorScheme.outline,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
        }
    }
}

/** The exam's recorded score (first attempt) on its node: green from the KKM, orange below. */
@Composable
private fun ScoreBadge(score: Int, modifier: Modifier = Modifier) {
    Text(
        score.toString(),
        style = MaterialTheme.typography.labelLarge,
        color = Color.White,
        modifier = modifier
            .background(if (score >= 70) Color(0xFF2E9E5B) else Color(0xFFF08A24), MaterialTheme.shapes.small)
            .border(2.dp, MaterialTheme.colorScheme.surface, MaterialTheme.shapes.small)
            .padding(horizontal = 7.dp, vertical = 2.dp)
            .semantics { contentDescription = "Nilai tercatat $score" },
    )
}

@Composable
private fun LevelNodeView(level: LevelNode, onLockedClick: () -> Unit, onStartClick: () -> Unit) {
    val extra = LocalExtraColors.current
    val icon = nodeIcon(level)
    when (level.state) {
        LevelState.COMPLETED -> StandardNode(
            face = MaterialTheme.colorScheme.secondary, edge = extra.secondaryEdge,
            icon = icon, shakeOnClick = false, onClick = onStartClick, // completed levels can be replayed
        )
        LevelState.LOCKED -> StandardNode(
            face = extra.lockedFill, edge = extra.lockedEdge,
            icon = icon, shakeOnClick = true, onClick = onLockedClick,
        )
        LevelState.ACTIVE -> ActiveNode(icon = icon, onClick = onStartClick)
    }
}

/** Book, picture, question mark, case and trophy for units 1–5; old content keeps star / dumbbell by type. */
private fun nodeIcon(level: LevelNode): ImageVector = when (level.unitKind) {
    UnitKind.INTRO -> Icons.AutoMirrored.Filled.MenuBook
    UnitKind.ILLUSTRATED -> Icons.Filled.Image
    UnitKind.QUIZ -> Icons.Filled.QuestionMark
    UnitKind.ADVANCED -> Icons.Filled.Work
    UnitKind.EXAM -> Icons.Filled.EmojiEvents
    UnitKind.PRACTICE -> Icons.Filled.TouchApp
    null -> if (level.type == LevelType.LESSON) Icons.Filled.Star else Icons.Filled.FitnessCenter
}

@Composable
private fun NodeIcon(icon: ImageVector) {
    Icon(
        imageVector = icon,
        contentDescription = null,
        tint = Color.White,
        modifier = Modifier.size(28.dp),
    )
}

@Composable
private fun StandardNode(face: Color, edge: Color, icon: ImageVector, shakeOnClick: Boolean, onClick: () -> Unit) {
    val press = rememberPressState(maxDepth = 6.dp)
    val shake = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    Box(
        modifier = Modifier.size(width = 72.dp, height = 78.dp)
            .graphicsLayer { translationX = shake.value.dp.toPx() }
            .pressClickable(press) {
                if (shakeOnClick) {
                    scope.launch {
                        repeat(3) { shake.animateTo(10f, tween(50)); shake.animateTo(-10f, tween(50)) }
                        shake.animateTo(0f, tween(50))
                    }
                }
                onClick()
            },
    ) {
        Box(modifier = Modifier.size(72.dp).offset(y = 6.dp).background(edge, CircleShape))
        Box(modifier = Modifier.pressOffset(press).size(72.dp).background(face, CircleShape), contentAlignment = Alignment.Center) {
            NodeIcon(icon)
        }
    }
}

@Composable
private fun ActiveNode(icon: ImageVector, onClick: () -> Unit) {
    val extra = LocalExtraColors.current
    val press = rememberPressState(maxDepth = 6.dp)
    val transition = rememberInfiniteTransition(label = "activeNode")
    val bob by transition.animateFloat(
        initialValue = 0f, targetValue = -6f,
        animationSpec = infiniteRepeatable(animation = tween(durationMillis = 700, easing = FastOutSlowInEasing), repeatMode = RepeatMode.Reverse),
        label = "bob",
    )
    val t by transition.animateFloat(
        initialValue = 0f, targetValue = 1f,
        animationSpec = infiniteRepeatable(animation = tween(durationMillis = 1400, easing = LinearOutSlowInEasing), repeatMode = RepeatMode.Restart),
        label = "halo",
    )
    Box(modifier = Modifier.offset(y = (-6).dp).size(width = 84.dp, height = 90.dp).pressClickable(press) { onClick() }) {
        Box(
            modifier = Modifier.size(84.dp)
                .graphicsLayer { val s = 1f + 0.3f * t; scaleX = s; scaleY = s; alpha = 0.8f * (1f - t) }
                .background(extra.activeRing, CircleShape),
        )
        Box(modifier = Modifier.size(84.dp).offset(y = 6.dp).background(extra.primaryEdge, CircleShape))
        Box(modifier = Modifier.pressOffset(press).size(84.dp)) {
            Box(modifier = Modifier.fillMaxSize().background(extra.activeRing, CircleShape))
            Box(
                modifier = Modifier.size(72.dp).align(Alignment.Center).background(MaterialTheme.colorScheme.primary, CircleShape),
                contentAlignment = Alignment.Center,
            ) { NodeIcon(icon) }
        }
        Box(
            modifier = Modifier.align(Alignment.TopCenter)
                .offset(y = (-34f + bob).dp)
                .background(MaterialTheme.colorScheme.surface, MaterialTheme.shapes.medium)
                .border(2.dp, MaterialTheme.colorScheme.outline, MaterialTheme.shapes.medium)
                .padding(horizontal = 12.dp, vertical = 5.dp),
        ) {
            Text(text = "MULAI", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        }
    }
}

@Preview(showBackground = true, widthDp = 395, heightDp = 850)
@Composable
// Preview only: it never runs in the app, so constructing the ViewModel here is fine.
@android.annotation.SuppressLint("ViewModelConstructorInComposable")
private fun CourseContentScreenPreview() {
    LegalooTheme { CourseContentScreen(courseId = 1, viewModel = CourseViewModel()) }
}

@Preview(showBackground = true, widthDp = 395, heightDp = 1400)
@Composable
private fun SchoolMapPreview() {
    val kinds = listOf(UnitKind.INTRO, UnitKind.ILLUSTRATED, UnitKind.QUIZ, UnitKind.ADVANCED, UnitKind.PRACTICE, UnitKind.EXAM)
    val levels = kinds.mapIndexed { i, kind ->
        LevelNode(
            id = i + 1, type = LevelType.LESSON, unitKind = kind,
            state = when { i < 3 -> LevelState.COMPLETED; i == 3 -> LevelState.ACTIVE; else -> LevelState.LOCKED },
            stars = if (kind == UnitKind.QUIZ) 3 else 0,
        )
    }
    val course = Course(
        id = 1, number = 1, title = "Mengenal Aturan dan Hukum", progress = 0.5f, unitLabel = "", isCurrent = true,
        levels = levels, stars = 3, maxStars = 9, educationLevel = "SD",
    )
    LegalooTheme { SchoolMap(course = course, onLockedClick = { _, _ -> }, onStartLesson = {}, onOpenJudge = {}) }
}