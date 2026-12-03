package com.example.loom.ui.home.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.loom.data.local.entity.DailyRecord
import com.example.loom.ui.home.HomeViewModel
import java.util.Locale

@Composable
fun AnimatedWaterGlassIcon(intakeMl: Int, goalMl: Int, modifier: Modifier = Modifier) {
    val safeGoal = if (goalMl > 0) goalMl else 3000
    val targetProgress = (intakeMl.toFloat() / safeGoal.toFloat()).coerceIn(0f, 1f)

    val animatedProgress by animateFloatAsState(
        targetValue = targetProgress,
        animationSpec = tween(durationMillis = 1000, easing = FastOutSlowInEasing),
        label = "WaterFillAnimation"
    )

    val glassColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)
    val liquidColor = MaterialTheme.colorScheme.primary

    Box(
        modifier = modifier
            .size(width = 20.dp, height = 24.dp)
            .drawBehind {
                val stroke = 2.dp.toPx()
                val corner = 6.dp.toPx()
                val path = Path().apply {
                    moveTo(stroke / 2f, 0f)
                    lineTo(stroke / 2f, size.height - corner)
                    // --- FIX: Updated deprecated quadraticBezierTo to quadraticTo ---
                    quadraticTo(stroke / 2f, size.height - stroke / 2f, corner, size.height - stroke / 2f)
                    lineTo(size.width - corner, size.height - stroke / 2f)
                    quadraticTo(size.width - stroke / 2f, size.height - stroke / 2f, size.width - stroke / 2f, size.height - corner)
                    lineTo(size.width - stroke / 2f, 0f)
                }
                drawPath(path = path, color = glassColor, style = Stroke(width = stroke, cap = StrokeCap.Round))
            }
            .padding(start = 3.dp, end = 3.dp, bottom = 3.dp, top = 2.dp)
            .clip(RoundedCornerShape(bottomStart = 4.dp, bottomEnd = 4.dp)),
        contentAlignment = Alignment.BottomCenter
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(animatedProgress)
                .background(liquidColor, RoundedCornerShape(topStart = 2.dp, topEnd = 2.dp))
        )
    }
}

@Composable
fun HydrationCard(todayRecord: DailyRecord?, dailyGoal: Int, defaultWaterIncrement: Int, viewModel: HomeViewModel) {
    val intake = todayRecord?.waterIntakeMl ?: 0
    val goal = dailyGoal.coerceAtLeast(1)
    fun liters(ml: Int) = String.format(Locale.US, "%.2f", ml / 1000f).trimEnd('0').trimEnd('.')

    HomeCard(title = "Hydration", leading = { AnimatedWaterGlassIcon(intakeMl = intake, goalMl = goal, modifier = Modifier.padding(end = 10.dp)) }) {
        Spacer(modifier = Modifier.height(6.dp))
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text("${liters(intake)} / ${liters(goal)} L", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                Text(
                    if (intake >= goal) "Goal reached 🎉" else "${liters(goal - intake)} L to go",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            // Removes the last drink logged today (whatever its size)
            OutlinedIconButton(onClick = { viewModel.removeWater() }, enabled = intake > 0) {
                Icon(Icons.Default.Remove, "Remove last drink")
            }
            Spacer(modifier = Modifier.width(8.dp))
            Button(onClick = { viewModel.addWater() }, shape = RoundedCornerShape(12.dp)) {
                Text("+ ${defaultWaterIncrement}ml", fontWeight = FontWeight.Bold)
            }
        }
        Spacer(modifier = Modifier.height(12.dp))
        GaplessProgressBar(progress = intake.toFloat() / goal, color = MaterialTheme.colorScheme.primary, modifier = Modifier.fillMaxWidth().height(8.dp))
    }
}
