package com.example.loom.ui.settings

import kotlinx.coroutines.launch
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.saveable.rememberSaveable
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BugReportScreen(onNavigateBack: () -> Unit) {
    val context = LocalContext.current

    var title by rememberSaveable { mutableStateOf("") }
    var description by rememberSaveable { mutableStateOf("") }

    val tags = listOf("UI / UX", "Logic / Functionality", "Performance", "Crash", "Feature Request", "Other")
    var expanded by rememberSaveable { mutableStateOf(false) }
    var selectedTag by rememberSaveable { mutableStateOf(tags[0]) }
    var triedToSend by rememberSaveable { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    Scaffold(
        snackbarHost = { com.example.loom.ui.home.components.LoomSnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text("Report a Bug", fontWeight = androidx.compose.ui.text.font.FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        },
    ) { paddingValues ->
        // Scrolls and leaves room for the keyboard, so the description is never squashed
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .imePadding()
                .verticalScroll(androidx.compose.foundation.rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text(
                text = "Help us improve Loom! Provide a brief title and a detailed description of the issue you encountered.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            // Category Dropdown
            ExposedDropdownMenuBox(
                expanded = expanded,
                onExpandedChange = { expanded = !expanded }
            ) {
                OutlinedTextField(
                    shape = com.example.loom.ui.home.components.LoomFieldShape,
                    value = selectedTag,
                    onValueChange = {},
                    readOnly = true,
                    label = { Text("Category") },
                    trailingIcon = {
                        ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded)
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .menuAnchor(MenuAnchorType.PrimaryNotEditable, enabled = true)
                )
                ExposedDropdownMenu(
                    expanded = expanded,
                    onDismissRequest = { expanded = false }
                ) {
                    tags.forEach { tag ->
                        DropdownMenuItem(
                            text = { Text(tag) },
                            onClick = {
                                selectedTag = tag
                                expanded = false
                            }
                        )
                    }
                }
            }

            // Title Field
            OutlinedTextField(
                shape = com.example.loom.ui.home.components.LoomFieldShape,
                value = title,
                onValueChange = { title = it },
                isError = triedToSend && title.isBlank(),
                supportingText = if (triedToSend && title.isBlank()) { { Text("Add a short title") } } else null,
                label = { Text("Issue Title") },
                placeholder = { Text("e.g., App crashes when saving a new task") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true
            )

            // Description Field
            OutlinedTextField(
                shape = com.example.loom.ui.home.components.LoomFieldShape,
                value = description,
                onValueChange = { description = it },
                isError = triedToSend && description.isBlank(),
                supportingText = if (triedToSend && description.isBlank()) { { Text("Describe what happened") } } else null,
                label = { Text("Description & Steps to Reproduce") },
                placeholder = { Text("1. Go to Home Screen\n2. Click 'Add Task'\n3. Observe error...") },
                minLines = 6,
                modifier = Modifier.fillMaxWidth()
            )

            Button(
                onClick = {
                    triedToSend = true
                    // Only leave once an email app actually took the report; otherwise keep the text
                    if (title.isNotBlank() && description.isNotBlank()) {
                        if (sendBugReportEmail(context, selectedTag, title, description)) onNavigateBack()
                        else scope.launch { snackbarHostState.showSnackbar("No email app found. Your report was kept.") }
                    }
                },
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth().height(52.dp)
            ) {
                Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("Send report")
            }
        }
    }
}

// Intent Logic to Launch Gmail / Email Client
private fun sendBugReportEmail(context: Context, tag: String, title: String, description: String): Boolean {
    val deviceModel = Build.MODEL
    val androidVersion = Build.VERSION.RELEASE
    val sdkInt = Build.VERSION.SDK_INT

    // Automatically fetch the real app version from your build.gradle
    val appVersion = try {
        context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "Unknown"
    } catch (_: Exception) {
        "unknown"
    }

    // Using trimMargin() with the '|' character ensures a perfectly flush left-alignment
    val emailBody = """
        |**Bug Description:**
        |$description
        |
        |-----------------------
        |**Diagnostic Info (Do not edit):**
        |Tag: $tag
        |Device: $deviceModel
        |Android Version: $androidVersion (API $sdkInt)
        |App Version: $appVersion
    """.trimMargin()

    val subject = "Loom Bug Report: [$tag] $title"
    // Many email apps ignore EXTRA_SUBJECT/EXTRA_TEXT for SENDTO, so put them in the mailto: URI too
    val mailto = "mailto:arianmohseni1382@gmail.com?subject=" + Uri.encode(subject) + "&body=" + Uri.encode(emailBody)
    val intent = Intent(Intent.ACTION_SENDTO).apply {
        data = mailto.toUri()
        putExtra(Intent.EXTRA_EMAIL, arrayOf("arianmohseni1382@gmail.com"))
        putExtra(Intent.EXTRA_SUBJECT, subject)
        putExtra(Intent.EXTRA_TEXT, emailBody)
    }

    return if (intent.resolveActivity(context.packageManager) != null) {
        context.startActivity(Intent.createChooser(intent, "Send Bug Report via..."))
        true
    } else {
        false
    }
}