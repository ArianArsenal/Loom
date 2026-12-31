package com.example.loom.ui.sandbox.blocks

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import com.example.loom.data.models.SandboxBlock
import com.example.loom.ui.sandbox.ZWSP
import com.example.loom.util.CodeSyntaxTransformation

private val CODE_LANGUAGES = listOf("Plain text", "Kotlin", "Java", "Python", "JavaScript", "TypeScript", "C", "C++", "C#", "Go", "Rust", "Swift", "SQL", "HTML", "CSS", "JSON", "Shell")

@Composable
fun CodeBlockRenderer(
    textState: TextFieldValue,
    handleTextChange: (TextFieldValue) -> Unit,
    modifier: Modifier, // --- FIX: Renamed modifier ---
    isReadOnly: Boolean,
    onDeleteBlock: (String, Boolean) -> Unit,
    block: SandboxBlock? = null,
    onUpdate: (SandboxBlock) -> Unit = {}
) {
    val clipboard = LocalClipboardManager.current
    var showLanguages by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    var copied by remember { mutableStateOf(false) }
    LaunchedEffect(copied) { if (copied) { kotlinx.coroutines.delay(1500); copied = false } }

    Surface(color = Color(0xFF1E1E1E), shape = RoundedCornerShape(8.dp), modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Language, copy and delete
            Row(modifier = Modifier.fillMaxWidth().padding(start = 12.dp, end = 4.dp, top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Box {
                    TextButton(onClick = { if (!isReadOnly && block != null) showLanguages = true }, contentPadding = PaddingValues(horizontal = 4.dp)) {
                        Text(block?.secondaryContent?.ifBlank { null } ?: "Plain text", color = Color.Gray, style = MaterialTheme.typography.labelSmall, fontFamily = FontFamily.Monospace)
                    }
                    DropdownMenu(expanded = showLanguages, onDismissRequest = { showLanguages = false }) {
                        CODE_LANGUAGES.forEach { lang ->
                            DropdownMenuItem(text = { Text(lang) }, onClick = {
                                showLanguages = false
                                block?.let { onUpdate(it.copy(secondaryContent = if (lang == "Plain text") "" else lang)) }
                            })
                        }
                    }
                }
                Spacer(Modifier.weight(1f))
                TextButton(onClick = { clipboard.setText(AnnotatedString(textState.text.replace(ZWSP, ""))); copied = true }, contentPadding = PaddingValues(horizontal = 8.dp)) {
                    Icon(Icons.Default.ContentCopy, null, tint = Color.Gray, modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(if (copied) "Copied" else "Copy", color = Color.Gray, style = MaterialTheme.typography.labelSmall)
                }
                if (!isReadOnly) {
                    IconButton(onClick = { confirmDelete = true }, modifier = Modifier.size(32.dp)) {
                        Icon(Icons.Default.Close, "Delete Code", tint = Color.Gray, modifier = Modifier.size(16.dp))
                    }
                }
            }
            BasicTextField(
                value = textState,
                onValueChange = handleTextChange,
                visualTransformation = remember(block?.secondaryContent) { CodeSyntaxTransformation(block?.secondaryContent.orEmpty()) },
                textStyle = MaterialTheme.typography.bodyMedium.copy(color = Color(0xFFD4D4D4), fontFamily = FontFamily.Monospace),
                modifier = modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp), // --- FIX: Applied renamed modifier ---
                cursorBrush = SolidColor(Color.White),
                readOnly = isReadOnly,
                decorationBox = { inner -> Box{ if (textState.text.isEmpty()) Text("// write code here", color = Color.Gray, fontFamily = FontFamily.Monospace); inner() } }
            )
        }
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { com.example.loom.ui.home.components.DialogTitle("Delete this code block?") },
            text = { Text("The page's Undo button can bring it back.") },
            confirmButton = {
                com.example.loom.ui.home.components.DialogActions(onCancel = { confirmDelete = false }) {
                    com.example.loom.ui.home.components.DialogButton(onClick = { confirmDelete = false; onDeleteBlock("", true) }, destructive = true) { Text("Delete") }
                }
            }
        )
    }
}
