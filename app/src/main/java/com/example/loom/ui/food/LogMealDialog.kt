package com.example.loom.ui.food

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.loom.data.local.entity.FoodItem
import com.example.loom.ui.home.ServingUnitDisplay
import com.example.loom.ui.home.components.DialogButton
import com.example.loom.ui.home.components.DialogTitle
import com.example.loom.ui.home.components.LoomFieldShape
import com.example.loom.ui.home.components.MacroColors
import com.example.loom.ui.home.components.loomChipColors
import com.example.loom.ui.home.components.proteinColor
import com.example.loom.util.NumberInput
import com.example.loom.util.TextPatterns
import kotlinx.coroutines.flow.StateFlow
import java.util.Locale
import kotlin.math.roundToInt

/** What the Log Meal dialog needs from a screen's ViewModel (Home and Health both provide it). */
interface MealLogging {
    val foodSearch: StateFlow<Pair<String, List<FoodItem>>>
    val selectedFoodVariants: StateFlow<List<FoodItem>>
    val favoriteFoods: StateFlow<Set<String>>
    fun updateFoodSearchQuery(query: String)
    fun fetchFoodVariants(foodName: String)
    fun clearFoodVariants()
    fun logFoodItem(food: FoodItem, servings: Float)
    fun logManualMeal(name: String, cals: Int, pro: Int, carbs: Int, fats: Int)
    fun addFoodItemToPantry(food: FoodItem)
    fun deleteFoodFromPantry(food: FoodItem)
    fun toggleFavoriteFood(name: String)
    /** All · English · فارسی (as on the laptop) */
    val foodLang: StateFlow<String>
    fun setFoodLang(lang: String)
}

private fun Float.trimmed(): String = String.format(Locale.US, "%.2f", this).trimEnd('0').trimEnd('.')

/** Log a meal from the pantry (search, pick a serving, set servings) or by typing its macros. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LogMealDialog(logging: MealLogging, onDismiss: () -> Unit) {
    var isManual by rememberSaveable { mutableStateOf(false) }
    var showAddFood by rememberSaveable { mutableStateOf(false) }
    var dropdown by rememberSaveable { mutableStateOf(false) }
    var searchText by rememberSaveable { mutableStateOf("") }
    var selectedName by rememberSaveable { mutableStateOf<String?>(null) }
    var selectedVariantId by rememberSaveable { mutableStateOf<Int?>(null) }
    var servingsText by rememberSaveable { mutableStateOf("1") }
    var confirmDeleteFood by rememberSaveable { mutableStateOf(false) }

    val search by logging.foodSearch.collectAsStateWithLifecycle()
    val variants by logging.selectedFoodVariants.collectAsStateWithLifecycle()
    val favorites by logging.favoriteFoods.collectAsStateWithLifecycle()
    val selectedVariant = variants.firstOrNull { it.id == selectedVariantId }

    // Rotation keeps the picked food: load its servings again
    LaunchedEffect(Unit) {
        logging.updateFoodSearchQuery(searchText)
        selectedName?.let { logging.fetchFoodVariants(it) }
    }
    // One serving size only: pick it, nothing to choose
    LaunchedEffect(variants) { if (selectedVariantId == null && variants.size == 1) selectedVariantId = variants[0].id }

    var mealName by rememberSaveable { mutableStateOf("") }
    var calories by rememberSaveable { mutableStateOf("") }
    var protein by rememberSaveable { mutableStateOf("") }
    var carbs by rememberSaveable { mutableStateOf("") }
    var fats by rememberSaveable { mutableStateOf("") }
    val amounts = listOf(calories, protein, carbs, fats).map(NumberInput::amount)
    val manualValid = amounts.all { it != null } && amounts.any { (it ?: 0f) > 0f }
    val servings = NumberInput.positive(servingsText)

    if (showAddFood) AddToPantryDialog(initialName = searchText.trim(), logging = logging, onDismiss = { showAddFood = false })

    if (confirmDeleteFood && selectedVariant != null) {
        AlertDialog(
            onDismissRequest = { confirmDeleteFood = false },
            title = { DialogTitle("Remove from pantry?") },
            text = { Text("\"${selectedVariant.name}\" (${selectedVariant.servingUnit}) is removed from your pantry. Meals you already logged stay.") },
            confirmButton = {
                DialogButton(onClick = {
                    logging.deleteFoodFromPantry(selectedVariant)
                    selectedVariantId = null; selectedName = null; searchText = ""; logging.clearFoodVariants(); logging.updateFoodSearchQuery("")
                    confirmDeleteFood = false
                }, destructive = true) { Text("Remove") }
            },
            dismissButton = { TextButton(onClick = { confirmDeleteFood = false }) { Text("Cancel") } }
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { DialogTitle("Log Meal") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    listOf("From Pantry" to false, "Manual" to true).forEachIndexed { index, (label, manual) ->
                        SegmentedButton(
                            selected = isManual == manual, onClick = { isManual = manual },
                            shape = SegmentedButtonDefaults.itemShape(index = index, count = 2),
                            colors = SegmentedButtonDefaults.colors(activeContainerColor = MaterialTheme.colorScheme.primary, activeContentColor = MaterialTheme.colorScheme.onPrimary)
                        ) { Text(label) }
                    }
                }
                Spacer(Modifier.height(16.dp))

                if (isManual) {
                    OutlinedTextField(shape = LoomFieldShape, value = mealName, onValueChange = { mealName = it }, label = { Text("Name (optional)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    Spacer(Modifier.height(8.dp))
                    MacroField(calories, { calories = it }, "Calories", "kcal", Modifier.fillMaxWidth())
                    Spacer(Modifier.height(8.dp))
                    MacroField(protein, { protein = it }, "Protein", "g", Modifier.fillMaxWidth())
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        MacroField(carbs, { carbs = it }, "Carbs", "g", Modifier.weight(1f))
                        MacroField(fats, { fats = it }, "Fats", "g", Modifier.weight(1f))
                    }
                } else {
                    val results = search.second
                    val lang by logging.foodLang.collectAsStateWithLifecycle()
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(bottom = 6.dp)) {
                        listOf("all" to "All", "en" to "English", "fa" to "فارسی").forEach { (k, label) ->
                            FilterChip(selected = lang == k, onClick = { logging.setFoodLang(k); dropdown = searchText.isNotBlank() }, label = { Text(label) })
                        }
                    }
                    ExposedDropdownMenuBox(expanded = dropdown, onExpandedChange = { dropdown = it }) {
                        OutlinedTextField(
                            shape = LoomFieldShape, value = searchText,
                            onValueChange = {
                                searchText = it; logging.updateFoodSearchQuery(it); dropdown = true
                                selectedName = null; selectedVariantId = null; logging.clearFoodVariants()
                            },
                            placeholder = { Text(when (lang) { "en" -> "Search English foods…"; "fa" -> "Search Persian foods…"; else -> "Search Persian & English foods…" }) },
                            modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryEditable, true).fillMaxWidth(),
                            singleLine = true,
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = dropdown) }
                        )
                        if (results.isNotEmpty() && dropdown) {
                            ExposedDropdownMenu(expanded = true, onDismissRequest = { dropdown = false }, modifier = Modifier.heightIn(max = 280.dp)) {
                                results.forEachIndexed { index, food ->
                                    val favourite = food.name in favorites
                                    DropdownMenuItem(
                                        contentPadding = PaddingValues(start = 16.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
                                        text = {
                                            Text(
                                                food.name, fontWeight = FontWeight.Medium,
                                                style = MaterialTheme.typography.titleMedium.copy(textDirection = if (TextPatterns.PERSIAN.containsMatchIn(food.name)) TextDirection.Rtl else TextDirection.Ltr)
                                            )
                                        },
                                        trailingIcon = {
                                            IconButton(onClick = { logging.toggleFavoriteFood(food.name) }) {
                                                Icon(
                                                    if (favourite) Icons.Filled.Star else Icons.Outlined.StarOutline,
                                                    contentDescription = if (favourite) "Remove ${food.name} from favourites" else "Add ${food.name} to favourites",
                                                    tint = if (favourite) MacroColors.carbs else MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                        },
                                        onClick = {
                                            // Forget the previous food's serving so it can't be logged by mistake
                                            selectedVariantId = null; servingsText = "1"; logging.clearFoodVariants()
                                            searchText = food.name; selectedName = food.name
                                            logging.fetchFoodVariants(food.name); dropdown = false
                                        }
                                    )
                                    if (index < results.lastIndex) HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.surfaceVariant)
                                }
                            }
                        }
                    }

                    if (selectedName == null) {
                        val hint = when {
                            searchText.isBlank() && results.isEmpty() -> "Type a food name to search. Favourites and foods you ate recently show here."
                            searchText.isNotBlank() && search.first == searchText && results.isEmpty() -> "No foods found. Add it to your pantry below."
                            searchText.isBlank() -> "Favourites and recent foods are in the list."
                            else -> null
                        }
                        if (hint != null) Text(hint, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 8.dp, start = 4.dp))
                    } else {
                        Spacer(Modifier.height(16.dp))
                        Text("Serving size", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.height(8.dp))
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(variants, key = { it.id }) { variant ->
                                FilterChip(
                                    selected = selectedVariantId == variant.id, onClick = { selectedVariantId = variant.id },
                                    label = { ServingUnitDisplay(variant.servingUnit, MaterialTheme.typography.labelMedium) },
                                    colors = loomChipColors()
                                )
                            }
                        }
                    }

                    if (selectedVariant != null) {
                        Spacer(Modifier.height(16.dp))
                        val m = servings ?: 0f
                        OutlinedTextField(
                            shape = LoomFieldShape, value = servingsText, onValueChange = { servingsText = it },
                            isError = servings == null,
                            supportingText = if (servings == null) { { Text("Enter an amount above 0, like 1 or 0.5") } } else null,
                            label = { Text("Servings") }, singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(Modifier.height(12.dp))
                        Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f), modifier = Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(16.dp)) {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                                    Text(m.trimmed(), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                    Text("  ×  ", style = MaterialTheme.typography.titleMedium)
                                    ServingUnitDisplay(selectedVariant.servingUnit, MaterialTheme.typography.titleMedium)
                                    Text("  =  ", style = MaterialTheme.typography.titleMedium)
                                    Text("${(selectedVariant.calories * m).roundToInt()} kcal", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                                }
                                Spacer(Modifier.height(16.dp))
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                                    MacroPreview((selectedVariant.protein * m).roundToInt(), "Protein", proteinColor())
                                    MacroPreview((selectedVariant.carbs * m).roundToInt(), "Carbs", MacroColors.carbs)
                                    MacroPreview((selectedVariant.fats * m).roundToInt(), "Fats", MacroColors.fats)
                                }
                            }
                        }
                        if (selectedVariant.isUserCreated) {
                            TextButton(onClick = { confirmDeleteFood = true }, colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)) { Text("Remove this food from my pantry") }
                        }
                    } else {
                        Spacer(Modifier.height(8.dp))
                        TextButton(onClick = { showAddFood = true }, modifier = Modifier.fillMaxWidth()) { Text("+ Add New Food to Pantry") }
                    }
                }
            }
        },
        confirmButton = {
            if (isManual) {
                DialogButton(onClick = {
                    val (c, p, cb, f) = amounts.map { (it ?: 0f).roundToInt() }
                    logging.logManualMeal(mealName.trim(), c, p, cb, f); onDismiss()
                }, enabled = manualValid) { Text("Add Macros") }
            } else {
                DialogButton(onClick = {
                    val food = selectedVariant ?: return@DialogButton
                    logging.logFoodItem(food, servings ?: return@DialogButton); onDismiss()
                }, enabled = selectedVariant != null && servings != null) { Text("Log Food") }
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
private fun MacroPreview(grams: Int, label: String, color: androidx.compose.ui.graphics.Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text("${grams}g", fontWeight = FontWeight.Bold, color = color)
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun MacroField(value: String, onChange: (String) -> Unit, label: String, suffix: String, modifier: Modifier) {
    OutlinedTextField(
        shape = LoomFieldShape, value = value, onValueChange = onChange, label = { Text(label) }, suffix = { Text(suffix) }, singleLine = true,
        isError = NumberInput.amount(value) == null,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = modifier
    )
}

/** A new pantry food: name, serving and macros per serving. */
@Composable
fun AddToPantryDialog(initialName: String, logging: MealLogging, onDismiss: () -> Unit) {
    var name by rememberSaveable { mutableStateOf(initialName) }
    var serving by rememberSaveable { mutableStateOf("1 serving") }
    var cals by rememberSaveable { mutableStateOf("") }
    var pro by rememberSaveable { mutableStateOf("") }
    var carbs by rememberSaveable { mutableStateOf("") }
    var fats by rememberSaveable { mutableStateOf("") }
    val amounts = listOf(cals, pro, carbs, fats).map(NumberInput::amount)
    val valid = name.isNotBlank() && serving.isNotBlank() && cals.isNotBlank() && amounts.all { it != null }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { DialogTitle("Add to Pantry") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                OutlinedTextField(shape = LoomFieldShape, value = name, onValueChange = { name = it }, label = { Text("Food name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(shape = LoomFieldShape, value = serving, onValueChange = { serving = it }, label = { Text("Serving (e.g. 100 g, 1 plate)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(8.dp))
                Text("Per serving", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.height(4.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MacroField(cals, { cals = it }, "Calories", "kcal", Modifier.weight(1f))
                    MacroField(pro, { pro = it }, "Protein", "g", Modifier.weight(1f))
                }
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MacroField(carbs, { carbs = it }, "Carbs", "g", Modifier.weight(1f))
                    MacroField(fats, { fats = it }, "Fats", "g", Modifier.weight(1f))
                }
            }
        },
        confirmButton = {
            DialogButton(onClick = {
                logging.addFoodItemToPantry(
                    FoodItem(name = name.trim(), servingUnit = serving.trim(), calories = amounts[0] ?: 0f, protein = amounts[1] ?: 0f, carbs = amounts[2] ?: 0f, fats = amounts[3] ?: 0f)
                )
                onDismiss()
            }, enabled = valid) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
