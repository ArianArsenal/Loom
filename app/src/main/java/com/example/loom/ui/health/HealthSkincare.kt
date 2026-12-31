@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
package com.example.loom.ui.health

import androidx.compose.foundation.combinedClickable

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.loom.data.local.entity.SkincareProduct
import com.example.loom.data.local.entity.SkincareRoutine
import com.example.loom.data.repository.skincareProducts
import com.example.loom.data.repository.stepId
import com.example.loom.ui.home.components.DialogActions
import com.example.loom.ui.home.components.DialogButton
import com.example.loom.ui.home.components.DialogTitle
import com.example.loom.ui.home.components.HomeCard
import com.example.loom.ui.home.components.HomeCardAction
import com.example.loom.ui.home.components.LoomFieldShape
import kotlinx.coroutines.launch
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/**
 * Today's skincare: every routine pinned to Home (plus any other logged today). Ticking a routine logs
 * it and all its steps, exactly as on Home; routines are created and edited from here.
 */
@Composable
fun HealthSkincare(viewModel: HealthViewModel) {
    val routines by viewModel.allSkincareRoutines.collectAsStateWithLifecycle()
    val completedRoutines by viewModel.completedSkincareRoutines.collectAsStateWithLifecycle()
    val completedSteps by viewModel.completedSkincareSteps.collectAsStateWithLifecycle()

    var editingRoutineId by rememberSaveable { mutableStateOf<Int?>(null) } // 0 = new routine
    var routineToDelete by rememberSaveable { mutableStateOf<Int?>(null) }

    editingRoutineId?.let { id ->
        RoutineEditor(
            viewModel = viewModel,
            existing = routines.firstOrNull { it.id == id },
            allRoutines = routines,
            onDelete = { routineToDelete = id; editingRoutineId = null },
            onDismiss = { editingRoutineId = null }
        )
    }

    routineToDelete?.let { id ->
        val routine = routines.firstOrNull { it.id == id }
        if (routine == null) routineToDelete = null else AlertDialog(
            onDismissRequest = { routineToDelete = null },
            title = { DialogTitle("Delete \"${routine.name}\"?") },
            text = { Text("The routine and today's ticks for it are removed. Past days keep their history.") },
            confirmButton = { DialogButton(onClick = { viewModel.deleteSkincareRoutine(routine); routineToDelete = null }, destructive = true) { Text("Delete") } },
            dismissButton = { TextButton(onClick = { routineToDelete = null }) { Text("Cancel") } }
        )
    }

    val shown = remember(routines, completedRoutines) { routines.filter { it.isPinnedToHome || it.name in completedRoutines } }
    val others = remember(routines, shown) { routines - shown.toSet() }

    HomeCard(title = "Skincare", action = { HomeCardAction("+ Routine") { editingRoutineId = 0 } }) {
        Spacer(Modifier.height(4.dp))
        if (routines.isEmpty()) {
            Text("No routines yet. Create one with the products you use, in order.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else if (shown.isEmpty()) {
            Text("No routines pinned to Home. Log one below or pin it in its settings.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        shown.forEach { routine ->
            key(routine.id) {
                RoutineRow(
                    routine = routine,
                    completedSteps = completedSteps,
                    routineLogged = routine.name in completedRoutines,
                    onToggle = { done -> viewModel.setSkincareRoutineDone(routine, done) },
                    onToggleStep = { viewModel.toggleSkincareStep(routine, it) },
                    onEdit = { editingRoutineId = routine.id },
                    onDelete = { routineToDelete = routine.id }
                )
            }
        }
        if (others.isNotEmpty()) {
            var menu by remember { mutableStateOf(false) }
            Box {
                TextButton(onClick = { menu = true }) { Text("Log another routine") }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    others.forEach { r -> DropdownMenuItem(text = { Text(r.name) }, onClick = { menu = false; viewModel.setSkincareRoutineDone(r, true) }) }
                }
            }
        }
    }
}

@Composable
private fun RoutineRow(
    routine: SkincareRoutine,
    completedSteps: List<String>,
    routineLogged: Boolean,
    onToggle: (Boolean) -> Unit,
    onToggleStep: (String) -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val products = remember(routine.productsJson) { skincareProducts(routine.productsJson) }
    val doneCount = products.count { stepId(routine.name, it.name) in completedSteps }
    // A routine without products is done once logged
    val allDone = if (products.isEmpty()) routineLogged else doneCount == products.size
    var menu by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Row(
                // Tap ticks it; hold for its menu (as right-click on the laptop)
                Modifier.weight(1f).clip(RoundedCornerShape(12.dp))
                    .combinedClickable(role = Role.Checkbox, onLongClickLabel = "Options", onLongClick = { menu = true }) { onToggle(!allDone) },
                verticalAlignment = Alignment.CenterVertically
            ) {
                Checkbox(checked = allDone, onCheckedChange = null, modifier = Modifier.padding(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(routine.name, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold, textDecoration = if (allDone) TextDecoration.LineThrough else TextDecoration.None)
                    if (products.isNotEmpty()) Text("$doneCount of ${products.size} steps", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Box {
                IconButton(onClick = { menu = true }) { Icon(Icons.Default.MoreVert, contentDescription = "Options for ${routine.name}") }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    DropdownMenuItem(text = { Text("Edit routine") }, onClick = { menu = false; onEdit() })
                    DropdownMenuItem(text = { Text("Delete routine") }, onClick = { menu = false; onDelete() })
                }
            }
        }
        products.forEach { product ->
            val done = stepId(routine.name, product.name) in completedSteps
            Row(
                Modifier.fillMaxWidth().padding(start = 36.dp).clip(RoundedCornerShape(12.dp))
                    .toggleable(value = done, role = Role.Checkbox, onValueChange = { onToggleStep(product.name) })
                    .heightIn(min = 44.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Checkbox(checked = done, onCheckedChange = null, modifier = Modifier.padding(horizontal = 12.dp))
                Text("${product.timeOfUseEmoji} ", fontSize = 14.sp)
                Text(
                    product.name, style = MaterialTheme.typography.bodyMedium.copy(textDecoration = if (done) TextDecoration.LineThrough else TextDecoration.None),
                    color = if (done) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface
                )
            }
        }
    }
}

/** Create or edit a routine: name, pinned to Home, products in application order. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RoutineEditor(viewModel: HealthViewModel, existing: SkincareRoutine?, allRoutines: List<SkincareRoutine>, onDelete: () -> Unit, onDismiss: () -> Unit) {
    val library by viewModel.allSkincareProducts.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    var name by rememberSaveable { mutableStateOf(existing?.name ?: "") }
    var pinned by rememberSaveable { mutableStateOf(existing?.isPinnedToHome ?: true) }
    var productsJson by rememberSaveable { mutableStateOf(existing?.productsJson?.let { Json.encodeToString(skincareProducts(it)) } ?: "[]") }
    var renamesJson by rememberSaveable { mutableStateOf("{}") }
    var search by rememberSaveable { mutableStateOf("") }
    var dropdown by remember { mutableStateOf(false) }
    var editingIndex by rememberSaveable { mutableStateOf<Int?>(null) }

    val products: List<SkincareProduct> = remember(productsJson) { skincareProducts(productsJson) }
    val renames: Map<String, String> = remember(renamesJson) { try { Json.decodeFromString(renamesJson) } catch (_: Exception) { emptyMap() } }
    fun setProducts(list: List<SkincareProduct>) { productsJson = Json.encodeToString(list) }
    val clash = allRoutines.any { it.id != existing?.id && it.name.equals(name.trim(), ignoreCase = true) }

    editingIndex?.let { idx ->
        val product = products.getOrNull(idx)
        if (product == null) editingIndex = null else ProductProfileDialog(
            initialProduct = product,
            onDismiss = { editingIndex = null },
            onSave = { updated ->
                setProducts(products.toMutableList().also { it[idx] = updated })
                if (updated.name != product.name) {
                    // Remember the original name so today's tick follows the rename
                    val original = renames.entries.firstOrNull { it.value == product.name }?.key ?: product.name
                    renamesJson = Json.encodeToString(renames - original + (original to updated.name))
                }
                viewModel.updateLibraryProduct(product.name, updated)
                editingIndex = null
            },
            onDelete = { setProducts(products.filterIndexed { i, _ -> i != idx }); editingIndex = null }
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { DialogTitle(if (existing == null) "New routine" else "Edit routine") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                OutlinedTextField(
                    value = name, onValueChange = { name = it }, label = { Text("Name (e.g. Morning wash)") }, singleLine = true, shape = LoomFieldShape,
                    isError = clash, supportingText = if (clash) { { Text("You already have a routine with this name") } } else null,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).toggleable(value = pinned, role = Role.Switch, onValueChange = { pinned = it }).padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("Show on Home and Today")
                        Text("Off: log it from \"Log another routine\"", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Switch(checked = pinned, onCheckedChange = null)
                }
                Spacer(Modifier.height(8.dp))
                Text("Products, in the order you apply them", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                if (products.isEmpty()) Text("No products yet.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(vertical = 8.dp))
                ReorderableProductList(
                    products = products,
                    onReorder = { setProducts(it) },
                    onRemove = { p -> setProducts(products.filter { it.name != p.name }) },
                    onLongClick = { p -> editingIndex = products.indexOf(p) }
                )
                val query = search.trim()
                val matches = remember(library, query, products) {
                    library.filter { it.name.contains(query, ignoreCase = true) && products.none { p -> p.name.equals(it.name, ignoreCase = true) } }.take(30)
                }
                val inLibrary = library.any { it.name.equals(query, ignoreCase = true) }
                val alreadyAdded = products.any { it.name.equals(query, ignoreCase = true) }
                fun add(productName: String) {
                    scope.launch {
                        val stored = viewModel.skincareProduct(productName)
                        if (products.none { it.name.equals(stored.name, ignoreCase = true) }) setProducts(products + stored)
                    }
                    search = ""; dropdown = false
                }
                ExposedDropdownMenuBox(expanded = dropdown, onExpandedChange = { dropdown = it }) {
                    OutlinedTextField(
                        value = search, onValueChange = { search = it; dropdown = true }, singleLine = true, shape = LoomFieldShape,
                        placeholder = { Text("Add a product…") },
                        trailingIcon = {
                            IconButton(onClick = { if (query.isNotEmpty() && !alreadyAdded) add(query) }, enabled = query.isNotEmpty() && !alreadyAdded) {
                                Icon(Icons.Default.Add, contentDescription = "Add product")
                            }
                        },
                        modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryEditable, true).fillMaxWidth().padding(top = 8.dp)
                    )
                    if (dropdown && (matches.isNotEmpty() || (query.isNotEmpty() && !inLibrary))) {
                        ExposedDropdownMenu(expanded = true, onDismissRequest = { dropdown = false }, modifier = Modifier.heightIn(max = 220.dp)) {
                            matches.forEach { p -> DropdownMenuItem(text = { Text(p.name) }, onClick = { add(p.name) }) }
                            if (query.isNotEmpty() && !inLibrary) {
                                DropdownMenuItem(text = { Text("Add \"$query\" as a new product", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold) }, onClick = { add(query) })
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            DialogActions(onCancel = onDismiss, onDelete = if (existing != null) onDelete else null) {
                DialogButton(onClick = {
                    val routine = SkincareRoutine(id = existing?.id ?: 0, name = name.trim(), productsJson = productsJson, isPinnedToHome = pinned)
                    viewModel.saveSkincareRoutine(routine, existing, renames)
                    onDismiss()
                }, enabled = name.isNotBlank() && !clash) { Text("Save") }
            }
        }
    )
}
