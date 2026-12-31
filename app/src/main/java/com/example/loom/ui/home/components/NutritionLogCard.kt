package com.example.loom.ui.home.components

import androidx.compose.runtime.saveable.rememberSaveable
import com.example.loom.util.TextPatterns
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.loom.data.local.entity.ConsumedFoodLog
import com.example.loom.data.local.entity.DailyRecord
import com.example.loom.ui.home.HomeViewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale


private fun Float.formatWeight(): String {
    val formatted = String.format(Locale.US, "%.3f", this)
    return formatted.trimEnd('0').trimEnd('.')
}

@Composable
fun LoggedServingDisplay(servings: Float, servingUnit: String, textStyle: androidx.compose.ui.text.TextStyle, color: Color) {
    val mResult = TextPatterns.NUMBER.find(servingUnit)
    val textStr: String
    val calculatedNumStr: String
    val showMultiplier: Boolean

    // Multiply the base unit number by the servings (e.g., 4 servings * 100g = 400g)
    if (mResult != null) {
        val baseNum = mResult.value.toFloat()
        val totalNum = baseNum * servings
        calculatedNumStr = totalNum.formatWeight()
        textStr = servingUnit.replaceFirst(mResult.value, "").trim()
        showMultiplier = false
    } else {
        calculatedNumStr = ""
        textStr = servingUnit.trim()
        showMultiplier = true
    }

    val isPersian = TextPatterns.PERSIAN.containsMatchIn(textStr)
    val finalMultiplierStr = servings.formatWeight()

    Row(
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (isPersian) {
            if (textStr.isNotBlank()) Text(textStr, style = textStyle.copy(textDirection = TextDirection.Rtl), color = color)
            if (showMultiplier) {
                Text("×", style = textStyle, color = color)
                Text(finalMultiplierStr, style = textStyle, fontWeight = FontWeight.Bold, color = color)
            } else {
                Text(calculatedNumStr, style = textStyle, fontWeight = FontWeight.Bold, color = color)
            }
        } else {
            if (showMultiplier) {
                Text(finalMultiplierStr, style = textStyle, fontWeight = FontWeight.Bold, color = color)
                Text("×", style = textStyle, color = color)
            } else {
                Text(calculatedNumStr, style = textStyle, fontWeight = FontWeight.Bold, color = color)
            }
            if (textStr.isNotBlank()) Text(textStr, style = textStyle.copy(textDirection = TextDirection.Ltr), color = color)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun NutritionLogCard(
    todayRecord: DailyRecord?,
    targetCaloriesInt: Int,
    targetProteinInt: Int,
    targetCarbsInt: Int,
    targetFatsInt: Int,
    consumedList: List<ConsumedFoodLog>,
    viewModel: HomeViewModel,
    onLogMealClick: () -> Unit,
    onDeleteLog: (ConsumedFoodLog) -> Unit = { viewModel.removeConsumedFoodLog(it) }
) {
    var logDetailsToShow by remember { mutableStateOf<ConsumedFoodLog?>(null) }
    var showAllMeals by rememberSaveable { mutableStateOf(false) }

    if (logDetailsToShow != null) {
        val log = logDetailsToShow!!
        val timeStr = formatClock(log.timestamp)
        AlertDialog(
            onDismissRequest = { logDetailsToShow = null },
            title = { DialogTitle("Meal Details") },
            text = {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier.size(80.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) { com.example.loom.ui.components.EmojiOrIcon(log.emoji, com.example.loom.ui.components.EmojiIcons.MEALS, 40.dp) }
                    }
                    Spacer(modifier = Modifier.height(16.dp))

                    Text(
                        text = log.foodName,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        LoggedServingDisplay(log.servings, log.servingUnit.ifBlank { "serving" }, MaterialTheme.typography.bodyMedium, MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("•  $timeStr", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }

                    Spacer(modifier = Modifier.height(24.dp))

                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("${log.calories}", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.titleMedium)
                            Text("kcal", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("${log.protein}g", fontWeight = FontWeight.Bold, color = proteinColor(), style = MaterialTheme.typography.titleMedium)
                            Text("Protein", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("${log.carbs}g", fontWeight = FontWeight.Bold, color = MacroColors.carbs, style = MaterialTheme.typography.titleMedium)
                            Text("Carbs", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("${log.fats}g", fontWeight = FontWeight.Bold, color = MacroColors.fats, style = MaterialTheme.typography.titleMedium)
                            Text("Fats", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            },
            confirmButton = {
                Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = { onDeleteLog(log); logDetailsToShow = null }, colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)) {
                        Text("Delete")
                    }
                    Spacer(modifier = Modifier.weight(1f))
                    DialogButton(onClick = { logDetailsToShow = null }) { Text("Close") }
                }
            }
        )
    }

    HomeCard(title = "Nutrition Log", action = { HomeCardAction("+ Log Meal", onLogMealClick) }) {
        Column {
            Spacer(modifier = Modifier.height(12.dp))

            val currentCals = todayRecord?.calories ?: 0
            val over = targetCaloriesInt in 1 until currentCals
            val calProg = if (targetCaloriesInt > 0) (currentCals.toFloat() / targetCaloriesInt).coerceIn(0f, 1f) else 0f
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Bottom) {
                Column {
                    Text("Calories", style = MaterialTheme.typography.bodyMedium)
                    Text(
                        if (over) "${currentCals - targetCaloriesInt} kcal over" else "${(targetCaloriesInt - currentCals).coerceAtLeast(0)} kcal left",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (over) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Text("$currentCals / $targetCaloriesInt kcal", fontWeight = FontWeight.Bold, color = if (over) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface)
            }

            Spacer(modifier = Modifier.height(6.dp))
            GaplessProgressBar(
                progress = calProg,
                color = if (over) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.tertiary,
                modifier = Modifier.fillMaxWidth().height(8.dp)
            )

            Spacer(modifier = Modifier.height(16.dp))

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                MacroBar("Protein", todayRecord?.protein ?: 0, targetProteinInt, proteinColor(), Modifier.weight(1f))
                MacroBar("Carbs", todayRecord?.carbs ?: 0, targetCarbsInt, MacroColors.carbs, Modifier.weight(1f))
                MacroBar("Fats", todayRecord?.fats ?: 0, targetFatsInt, MacroColors.fats, Modifier.weight(1f))
            }

            Spacer(modifier = Modifier.height(24.dp))
            Text("Consumed Today", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
            HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp), color = MaterialTheme.colorScheme.surfaceVariant)

            if (consumedList.isEmpty()) {
                Text("No meals logged yet.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                val sorted = remember(consumedList) { consumedList.sortedByDescending { it.timestamp } }
                sorted.let { if (showAllMeals) it else it.take(5) }.forEach { log ->
                    key(log.id) {
                        val dismissState = rememberSwipeToDismissBoxState(
                            confirmValueChange = { dismissValue ->
                                if (dismissValue == SwipeToDismissBoxValue.EndToStart) {
                                    onDeleteLog(log)
                                    true
                                } else false
                            }
                        )

                        SwipeToDismissBox(
                            state = dismissState,
                            enableDismissFromStartToEnd = false,
                            backgroundContent = {
                                val color = if (dismissState.targetValue == SwipeToDismissBoxValue.EndToStart) MaterialTheme.colorScheme.error else Color.Transparent
                                Box(modifier = Modifier.fillMaxSize().padding(vertical = 4.dp).background(color, RoundedCornerShape(8.dp)).padding(horizontal = 16.dp), contentAlignment = Alignment.CenterEnd) {
                                    if (dismissState.targetValue != SwipeToDismissBoxValue.Settled) Icon(Icons.Default.Delete, null, tint = MaterialTheme.colorScheme.onError)
                                }
                            }
                        ) {
                            val timeStr = formatClock(log.timestamp)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(homeCardColor())
                                    .combinedClickable(
                                        onClick = { logDetailsToShow = log },
                                        onLongClick = { logDetailsToShow = log }
                                    )
                                    .padding(vertical = 8.dp, horizontal = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Surface(
                                    shape = CircleShape,
                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                                    modifier = Modifier.size(48.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        com.example.loom.ui.components.EmojiOrIcon(log.emoji, com.example.loom.ui.components.EmojiIcons.MEALS, 26.dp)
                                    }
                                }
                                Spacer(modifier = Modifier.width(16.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                                        Surface(
                                            shape = RoundedCornerShape(6.dp),
                                            color = MaterialTheme.colorScheme.secondaryContainer
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                            ) {
                                                LoggedServingDisplay(
                                                    servings = log.servings,
                                                    servingUnit = log.servingUnit.ifBlank { "serving" },
                                                    textStyle = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSecondaryContainer
                                                )
                                            }
                                        }

                                        Spacer(modifier = Modifier.width(8.dp))

                                        Text(
                                            text = log.foodName,
                                            fontWeight = FontWeight.Bold,
                                            style = MaterialTheme.typography.bodyMedium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text("${log.calories} kcal • P:${log.protein} C:${log.carbs} F:${log.fats}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Text(timeStr, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurface.copy(alpha=0.5f))
                            }
                        }
                    }
                }
                if (sorted.size > 5) {
                    TextButton(onClick = { showAllMeals = !showAllMeals }) {
                        Text(if (showAllMeals) "Show less" else "Show all ${sorted.size}", style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
        }
    }
}

@Composable
private fun MacroBar(label: String, current: Int, target: Int, color: Color, modifier: Modifier = Modifier) {
    val over = target in 1 until current
    Column(modifier = modifier) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text("${current}g / ${target}g", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = if (over) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface)
        Spacer(modifier = Modifier.height(4.dp))
        GaplessProgressBar(progress = if (target > 0) current.toFloat() / target else 0f, color = color, modifier = Modifier.fillMaxWidth().height(6.dp))
    }
}
