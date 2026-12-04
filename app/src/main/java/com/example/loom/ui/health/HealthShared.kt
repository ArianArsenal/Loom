package com.example.loom.ui.health

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilterChip
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.outlined.Circle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.loom.data.local.entity.SkincareProduct
import java.text.SimpleDateFormat
import java.util.Collections
import java.util.Locale

// --- FIX: Upgraded to ThreadLocal. Fixes Locale warning & performance! ---
val timelineDateFormatter = object : ThreadLocal<SimpleDateFormat>() {
    override fun initialValue(): SimpleDateFormat {
        return SimpleDateFormat("h:mm a", Locale.getDefault())
    }
}

/** "62.5", "60" — never "60.0" or float noise like "62.49999". */
fun Float.formatWeight(): String = String.format(Locale.US, "%.2f", this).trimEnd('0').trimEnd('.')

/**
 * Lets any Health card show a short message, optionally with Undo, in the screen's snackbar.
 * [show] (message, undo) — undo null means a plain message.
 */
class HealthMessenger(val show: (String, (() -> Unit)?) -> Unit)

val LocalHealthMessenger = androidx.compose.runtime.staticCompositionLocalOf { HealthMessenger { _, _ -> } }

@Composable
fun GaplessProgressBar(
    progress: Float,
    color: Color,
    modifier: Modifier = Modifier
) {
    val trackColor = color.copy(alpha = 0.2f)
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .background(trackColor)
    ) {
        Box(
            modifier = Modifier
                .fillMaxHeight()
                .fillMaxWidth(progress.coerceIn(0f, 1f))
                .background(color)
        )
    }
}

/** A routine's products in application order: move up/down, tap to edit, remove. */
@Composable
fun ReorderableProductList(
    products: List<SkincareProduct>,
    onReorder: (List<SkincareProduct>) -> Unit,
    onRemove: ((SkincareProduct) -> Unit)? = null,
    onLongClick: ((SkincareProduct) -> Unit)? = null
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        products.forEachIndexed { index, product ->
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .then(if (onLongClick != null) Modifier.clickable(onClickLabel = "Edit ${product.name}") { onLongClick(product) } else Modifier)
                    .padding(start = 8.dp)
            ) {
                Text("${index + 1}.", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.width(24.dp))
                Text("${product.timeOfUseEmoji} ", fontSize = 14.sp)
                Text(product.name, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                IconButton(
                    onClick = { onReorder(products.toMutableList().also { Collections.swap(it, index, index - 1) }) },
                    enabled = index > 0
                ) { Icon(Icons.Default.KeyboardArrowUp, contentDescription = "Move ${product.name} up") }
                IconButton(
                    onClick = { onReorder(products.toMutableList().also { Collections.swap(it, index, index + 1) }) },
                    enabled = index < products.lastIndex
                ) { Icon(Icons.Default.KeyboardArrowDown, contentDescription = "Move ${product.name} down") }
                if (onRemove != null) {
                    IconButton(onClick = { onRemove(product) }) {
                        Icon(Icons.Default.Close, contentDescription = "Remove ${product.name}", tint = MaterialTheme.colorScheme.error)
                    }
                }
            }
        }
    }
}

/** Name, brand, when it's used, how often and notes for one skincare product. */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun ProductProfileDialog(
    initialProduct: SkincareProduct,
    onDismiss: () -> Unit,
    onSave: (SkincareProduct) -> Unit,
    onDelete: (SkincareProduct) -> Unit
) {
    var editName by rememberSaveable { mutableStateOf(initialProduct.name) }
    var editBrand by rememberSaveable { mutableStateOf(initialProduct.brand) }
    var editDetails by rememberSaveable { mutableStateOf(initialProduct.details) }
    var selectedEmoji by rememberSaveable { mutableStateOf(initialProduct.timeOfUseEmoji) }
    var selectedFrequency by rememberSaveable { mutableStateOf(initialProduct.frequency) }

    val times = listOf("☀️" to "Morning", "🌙" to "Night", "☀️/🌙" to "Both", "💧" to "As needed")
    val frequencies = listOf("Daily", "2x Week", "3x Week", "As Needed")

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { com.example.loom.ui.home.components.DialogTitle("Product") },
        text = {
            Column(modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
                OutlinedTextField(
                    shape = com.example.loom.ui.home.components.LoomFieldShape,
                    value = editName, onValueChange = { editName = it },
                    label = { Text("Product name") }, singleLine = true, modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    shape = com.example.loom.ui.home.components.LoomFieldShape,
                    value = editBrand, onValueChange = { editBrand = it },
                    label = { Text("Brand (optional)") }, singleLine = true, modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(12.dp))
                Text("When", style = MaterialTheme.typography.labelMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    times.forEach { (emoji, label) ->
                        FilterChip(
                            selected = selectedEmoji == emoji, onClick = { selectedEmoji = emoji },
                            label = { Text("$emoji $label") }, colors = com.example.loom.ui.home.components.loomChipColors()
                        )
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                Text("How often", style = MaterialTheme.typography.labelMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    frequencies.forEach { freq ->
                        FilterChip(
                            selected = selectedFrequency == freq, onClick = { selectedFrequency = freq },
                            label = { Text(freq) }, colors = com.example.loom.ui.home.components.loomChipColors()
                        )
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    shape = com.example.loom.ui.home.components.LoomFieldShape,
                    value = editDetails, onValueChange = { editDetails = it },
                    label = { Text("Active ingredients / notes") },
                    minLines = 2, modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            com.example.loom.ui.home.components.DialogActions(onCancel = onDismiss, onDelete = { onDelete(initialProduct) }, deleteText = "Remove") {
                com.example.loom.ui.home.components.DialogButton(enabled = editName.isNotBlank(), onClick = {
                    onSave(initialProduct.copy(
                        name = editName.trim(), brand = editBrand.trim(), details = editDetails.trim(),
                        timeOfUseEmoji = selectedEmoji, frequency = selectedFrequency
                    ))
                }) { Text("Save") }
            }
        }
    )
}
