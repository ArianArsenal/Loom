package com.example.loom.ui.health

import androidx.compose.material3.Switch
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.alpha
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.loom.data.local.entity.ExerciseCategory
import com.example.loom.ui.home.components.DialogActions
import com.example.loom.ui.home.components.DialogButton
import com.example.loom.ui.home.components.DialogTitle
import com.example.loom.ui.home.components.LoomSnackbarHost
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** Light and dark shade of each medal's metal. */
private fun metal(tier: MedalTier): Pair<Color, Color> = when (tier) {
    MedalTier.BRONZE -> Color(0xFFE0A06A) to Color(0xFF8C5523)
    MedalTier.SILVER -> Color(0xFFF2F2F2) to Color(0xFF8E9AA3)
    MedalTier.GOLD -> Color(0xFFFFE082) to Color(0xFFC79A1E)
    MedalTier.PLATINUM -> Color(0xFFE3F4FA) to Color(0xFF7FA3B5)
    MedalTier.DIAMOND -> Color(0xFFB2F5FF) to Color(0xFF26A6C9)
}

/** A medal: ribbon, metal disc with a star. [tier] null = not earned yet (grey outline). */
@Composable
fun MedalIcon(tier: MedalTier?, size: Dp, modifier: Modifier = Modifier) {
    val ribbon = MaterialTheme.colorScheme.primary
    val ribbonDark = MaterialTheme.colorScheme.primary.copy(alpha = 0.7f)
    val locked = MaterialTheme.colorScheme.outlineVariant
    Canvas(modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val r = w * 0.34f
        val c = Offset(w / 2f, h - r - h * 0.04f)
        // Ribbon: two straps meeting behind the disc
        if (tier != null) {
            val left = Path().apply { moveTo(w * 0.22f, 0f); lineTo(w * 0.42f, 0f); lineTo(w * 0.58f, c.y - r * 0.6f); lineTo(w * 0.40f, c.y - r * 0.6f); close() }
            val right = Path().apply { moveTo(w * 0.78f, 0f); lineTo(w * 0.58f, 0f); lineTo(w * 0.42f, c.y - r * 0.6f); lineTo(w * 0.60f, c.y - r * 0.6f); close() }
            drawPath(left, ribbonDark)
            drawPath(right, ribbon)
        }
        // Disc
        if (tier == null) {
            drawCircle(locked, radius = r, center = c, style = Stroke(width = w * 0.05f))
        } else {
            val (light, dark) = metal(tier)
            drawCircle(Brush.linearGradient(listOf(light, dark), start = Offset(c.x - r, c.y - r), end = Offset(c.x + r, c.y + r)), radius = r, center = c)
            drawCircle(dark, radius = r * 0.78f, center = c, style = Stroke(width = w * 0.035f))
            if (tier == MedalTier.DIAMOND) {
                drawCircle(Color.White.copy(alpha = 0.7f), radius = r * 0.12f, center = Offset(c.x + r * 0.55f, c.y - r * 0.55f))
            }
        }
        // Star
        val star = Path()
        val outer = r * 0.5f
        val inner = outer * 0.45f
        for (i in 0 until 10) {
            val rad = if (i % 2 == 0) outer else inner
            val angle = -PI / 2 + i * PI / 5
            val p = Offset(c.x + (rad * cos(angle)).toFloat(), c.y + (rad * sin(angle)).toFloat())
            if (i == 0) star.moveTo(p.x, p.y) else star.lineTo(p.x, p.y)
        }
        star.close()
        if (tier == null) drawPath(star, locked, style = Stroke(width = w * 0.03f))
        else drawPath(star, metal(tier).second.copy(alpha = 0.85f))
    }
}

/** Trophy room: milestones, then a row of medals per body part. Has its own message bar (it's a separate window). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TrophyRoomSheet(viewModel: HealthViewModel, onDismiss: () -> Unit) {
    val state by viewModel.achievements.collectAsStateWithLifecycle()
    val showLocked by viewModel.achievementsShowLocked.collectAsStateWithLifecycle()
    val templates by viewModel.exerciseTemplates.collectAsStateWithLifecycle()
    var lockedInfo by rememberSaveable { mutableStateOf<String?>(null) }
    lockedInfo?.let { name ->
        AlertDialog(
            onDismissRequest = { lockedInfo = null },
            title = { DialogTitle(name) },
            text = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    MedalIcon(null, 48.dp)
                    Spacer(Modifier.width(12.dp))
                    Text("Not started yet. Log it once and tick your sets to earn Bronze, then beat that session to climb.")
                }
            },
            confirmButton = { DialogButton(onClick = { lockedInfo = null }) { Text("OK") } }
        )
    }
    var openName by rememberSaveable { mutableStateOf<String?>(null) }
    var menu by remember { mutableStateOf(false) }
    var confirmReset by rememberSaveable { mutableStateOf(false) }
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    openName?.let { name -> state.exercises.firstOrNull { it.name == name }?.let { MedalDetailDialog(it) { openName = null } } }
    if (confirmReset) {
        AlertDialog(
            onDismissRequest = { confirmReset = false },
            title = { DialogTitle("Reset achievements?") },
            text = { Text("Medals, PRs and milestones start over from today. Your workout log stays as it is.") },
            confirmButton = {
                DialogActions(onCancel = { confirmReset = false }) {
                    DialogButton(onClick = {
                        confirmReset = false
                        scope.launch {
                            val old = viewModel.resetAchievements()
                            val r = snackbar.showSnackbar("Achievements reset", actionLabel = "Undo", duration = SnackbarDuration.Long)
                            if (r == SnackbarResult.ActionPerformed) viewModel.restoreAchievementsSince(old)
                        }
                    }, destructive = true) { Text("Reset") }
                }
            }
        )
    }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        LazyColumn(Modifier.fillMaxWidth().navigationBarsPadding(), contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 24.dp)) {
            item("header") {
                Row(Modifier.fillMaxWidth().padding(start = 24.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Achievements", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                        Text(
                            "${state.exercises.size} medal${if (state.exercises.size == 1) "" else "s"} · ${state.totalPrs} PR${if (state.totalPrs == 1) "" else "s"} · ${state.prsThisMonth} this month",
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Box {
                        IconButton(onClick = { menu = true }) { Icon(Icons.Default.MoreVert, contentDescription = "More options") }
                        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                            DropdownMenuItem(text = { Text("Reset achievements") }, onClick = { menu = false; confirmReset = true })
                        }
                    }
                }
                LoomSnackbarHost(snackbar)
                Row(
                    Modifier.fillMaxWidth()
                        .toggleable(value = showLocked, role = androidx.compose.ui.semantics.Role.Switch) { viewModel.setAchievementsShowLocked(it) }
                        .padding(horizontal = 24.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("Show locked", style = MaterialTheme.typography.bodyLarge)
                        Text("Greyed out until you earn them", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Switch(checked = showLocked, onCheckedChange = null)
                }
            }
            // One row per milestone group; without "Show locked", earned ones plus the next to aim for
            Achievements.MILESTONE_GROUPS.forEach { group ->
                val all = state.milestones.filter { it.group == group }
                val shown = if (showLocked) all else all.filter { it.achieved } + listOfNotNull(all.firstOrNull { !it.achieved })
                if (shown.isNotEmpty()) {
                    item("mt_$group") { SectionTitle(group) }
                    item("mr_$group") {
                        LazyRow(contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 24.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            items(shown, key = { it.id }) { MilestoneTile(it) }
                        }
                    }
                }
            }
            if (state.exercises.isEmpty()) {
                item("empty") {
                    Text(
                        "Tick your sets as you finish them. Each exercise earns a medal, and it levels up as you beat your best: Silver at +10 %, Gold +25 %, Platinum +50 %, Diamond at double your first session.",
                        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(24.dp)
                    )
                }
            }
            ExerciseCategory.ALL.forEach { category ->
                val list = state.exercises.filter { it.category == category }
                // With "Show locked", the library's other exercises of this body part follow, greyed out
                val earned = list.mapTo(HashSet()) { it.name.lowercase() }
                val locked = if (!showLocked) emptyList() else templates
                    .filter { ExerciseCategory.of(it.category) == category && it.name.trim().lowercase() !in earned }
                    .map { it.name.trim() }.distinctBy { it.lowercase() }.sortedBy { it.lowercase() }
                if (list.isNotEmpty() || locked.isNotEmpty()) {
                    item("t_$category") { SectionTitle(category) }
                    item("r_$category") {
                        LazyRow(contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 24.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            items(list, key = { it.name }) { a -> MedalTile(a) { openName = a.name } }
                            items(locked, key = { "locked_$it" }) { name -> LockedMedalTile(name) { lockedInfo = name } }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(text, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(start = 24.dp, top = 18.dp, bottom = 8.dp))
}

@Composable
private fun MedalTile(a: ExerciseAchievement, onClick: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
        modifier = Modifier.width(132.dp).clickable(onClickLabel = "Details", onClick = onClick)
            .semantics(mergeDescendants = true) { contentDescription = "${a.name}, ${a.tier.label} medal, best ${a.bestLabel}, ${Achievements.toNextLabel(a)}" }
    ) {
        Column(Modifier.padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            MedalIcon(a.tier, 52.dp)
            Spacer(Modifier.height(6.dp))
            Text(a.name, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center, modifier = Modifier.height(40.dp))
            Text(a.bestLabel, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
            Spacer(Modifier.height(6.dp))
            LinearProgressIndicator(progress = { a.progress }, modifier = Modifier.fillMaxWidth().height(4.dp), drawStopIndicator = {})
            Text(Achievements.toNextLabel(a), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, modifier = Modifier.padding(top = 4.dp))
        }
    }
}

@Composable
private fun MilestoneTile(m: Milestone) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = if (m.achieved) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
        modifier = Modifier.width(120.dp).semantics(mergeDescendants = true) {
            contentDescription = "${m.title}, ${m.description}, " + if (m.achieved) "achieved" else "locked, ${(m.progress * 100).toInt()} percent"
        }
    ) {
        Column(Modifier.padding(12.dp).alpha(if (m.achieved) 1f else 0.55f), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.size(44.dp), contentAlignment = Alignment.Center) {
                // Locked: grey, faded emoji with a small lock
                // Gold when done, grey when locked (as on the laptop)
                com.example.loom.ui.components.UiIcon(m.emoji, 34.dp, tone = if (m.achieved) "gold" else "muted")
                if (!m.achieved) com.example.loom.ui.components.UiIcon("lock-outline", 14.dp, Modifier.align(Alignment.BottomEnd), tone = "muted")
            }
            Text(m.title, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, maxLines = 1, color = if (m.achieved) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface)
            Text(m.description, style = MaterialTheme.typography.labelSmall, maxLines = 2, textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.height(32.dp))
            Spacer(Modifier.height(4.dp))
            if (m.achieved) Text("✓ Done", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
            else LinearProgressIndicator(progress = { m.progress }, modifier = Modifier.fillMaxWidth().height(4.dp), drawStopIndicator = {})
        }
    }
}

/** An exercise from the library not done yet: grey medal, "Not started". */
@Composable
private fun LockedMedalTile(name: String, onClick: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f),
        modifier = Modifier.width(132.dp).clickable(onClickLabel = "How to earn it", onClick = onClick)
            .semantics(mergeDescendants = true) { contentDescription = "$name, locked, not started" }
    ) {
        Column(Modifier.padding(12.dp).alpha(0.5f), horizontalAlignment = Alignment.CenterHorizontally) {
            MedalIcon(null, 52.dp)
            Spacer(Modifier.height(6.dp))
            Text(name, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center, modifier = Modifier.height(40.dp))
            Text("🔒 Not started", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
        }
    }
}

/** Draws its content without colour (for locked badges). */
private fun Modifier.grayscale(): Modifier = this.drawWithContent {
    val paint = androidx.compose.ui.graphics.Paint().apply {
        colorFilter = androidx.compose.ui.graphics.ColorFilter.colorMatrix(androidx.compose.ui.graphics.ColorMatrix().apply { setToSaturation(0f) })
    }
    drawIntoCanvas { canvas ->
        canvas.saveLayer(androidx.compose.ui.geometry.Rect(androidx.compose.ui.geometry.Offset.Zero, size), paint)
        drawContent()
        canvas.restore()
    }
}

/** A medal's ladder, its best per session and the PRs that got it there. */
@Composable
private fun MedalDetailDialog(a: ExerciseAchievement, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { DialogTitle(a.name) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    MedalIcon(a.tier, 64.dp)
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text("${a.tier.label} medal", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text("Best ${a.bestLabel}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(Achievements.toNextLabel(a), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                    }
                }
                Spacer(Modifier.height(12.dp))
                val measure = when (a.kind) { ScoreKind.ONE_REP_MAX -> "Estimated 1-rep max"; ScoreKind.REPS -> "Most reps"; ScoreKind.SECONDS -> "Longest time" }
                Text("$measure per session", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (a.sessions.size >= 2) MiniLineChart(a.sessions.map { it.second }, MaterialTheme.colorScheme.primary, Modifier.fillMaxWidth().height(90.dp).padding(vertical = 6.dp))
                else Text("Log it again to see your progress here.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(8.dp))
                MedalTier.entries.forEach { t ->
                    val target = a.baseline * t.factor
                    val reached = a.tier.ordinal >= t.ordinal
                    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                        MedalIcon(if (reached) t else null, 24.dp)
                        Spacer(Modifier.width(8.dp))
                        Text(t.label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f), fontWeight = if (t == a.tier) FontWeight.Bold else FontWeight.Normal)
                        Text(if (t == MedalTier.BRONZE) "first session" else Achievements.scoreLabel(a.kind, target), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                Spacer(Modifier.height(12.dp))
                Text("Personal records", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (a.prs.isEmpty()) Text("Beat your first session to set a PR.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                a.prs.take(10).forEach { pr ->
                    Column(Modifier.padding(vertical = 4.dp)) {
                        Text(pr.date, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        pr.records.forEach { Text("🏅 $it", style = MaterialTheme.typography.bodySmall) }
                    }
                }
            }
        },
        confirmButton = { DialogButton(onClick = onDismiss) { Text("Close") } }
    )
}

/** "Gold unlocked!" with the medal springing in, shown when a tick takes an exercise up a level. */
@Composable
fun TierUpDialog(exercise: String, tier: MedalTier, onDismiss: () -> Unit) {
    val scale = remember { Animatable(0.3f) }
    LaunchedEffect(tier) { scale.animateTo(1f, spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessLow)) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { DialogTitle("${tier.label} unlocked!") },
        text = {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                MedalIcon(tier, 112.dp, Modifier.scale(scale.value))
                Spacer(Modifier.height(12.dp))
                Text("$exercise reached ${tier.label}. Keep it up!", textAlign = TextAlign.Center)
            }
        },
        confirmButton = { DialogButton(onClick = onDismiss) { Text("Nice!") } }
    )
}
