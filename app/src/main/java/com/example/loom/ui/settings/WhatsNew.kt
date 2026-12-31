package com.example.loom.ui.settings

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.loom.ui.home.components.DialogButton
import com.example.loom.ui.home.components.DialogTitle

/** What changed in each version (Settings ▸ About), newest first, as the laptop shows its own. */
object WhatsNew {
    val versions: List<Pair<String, List<String>>> = listOf(
        "2.0" to listOf(
            "Wi-Fi sync with Loom on your laptop: pair once with a code, then press Sync on both",
            "Works with everything the laptop and iPhone app make: icons, indents, warm-up sets, encrypted items",
            "Habits: icons from emojis, doodles or the full icon pack, your own areas, \"Every day\", and habits that complete themselves (water goal, skincare, supplements)",
            "Home: today's birthdays, your own birthday, and your profile picture",
            "Calendar: today keeps its ring, birthdays show in the calendar you use",
            "Journal: several tags per entry, private tags, and voice notes",
            "Workouts: a session timer, a note per exercise, and warm-up sets",
            "Progress photos under Measurements, side by side",
            "5,400 English foods, with All · English · فارسی in Log Meal",
            "Daily targets you type yourself stay exactly as typed",
            "Tasks: a due time, a reminder, and repeats like \"2nd Monday\", \"from when it's finished\" or \"until\"",
            "Open journal entries and spaces you encrypted on the laptop, with its password (asked once)",
            "Spaces: the laptop's 10 layouts, grouped \"/\" menu, indents, a calendar per date block, formulas like round, if and days, find & replace, and picking several blocks to copy or move",
            "Spaces list: hold a space to hide it, make it private, duplicate it or put it under another; group the list by tag",
            "The laptop's look: its own icons in their colours, \"Journal\", and a festive Christmas look (Settings ▸ Appearance)",
            "Metric or Imperial units, your birth date, bedtime and wake time, meal slots, fasting stages and photo captions"
        )
    )
}

@Composable
fun WhatsNewDialog(onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { DialogTitle("What's new") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                WhatsNew.versions.forEach { (v, items) ->
                    Text("Loom $v", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                    items.forEach { Text("• $it", style = MaterialTheme.typography.bodyMedium) }
                }
            }
        },
        confirmButton = { DialogButton(onClick = onDismiss) { Text("OK") } }
    )
}
