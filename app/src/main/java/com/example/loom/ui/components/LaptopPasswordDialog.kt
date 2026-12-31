package com.example.loom.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.loom.ui.home.components.DialogButton
import com.example.loom.ui.home.components.DialogTitle
import com.example.loom.ui.home.components.LoomFieldShape
import kotlinx.coroutines.launch

/**
 * Asks once for the laptop's Loom password to open items encrypted there. When it's right, the phone keeps the
 * key (in Android's Keystore), so after that the phone's own lock is enough.
 */
@Composable
fun LaptopPasswordDialog(hasSalt: Boolean, onTry: suspend (String) -> Boolean, onDone: (Boolean) -> Unit) {
    val scope = rememberCoroutineScope()
    var password by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var wrong by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = { if (!busy) onDone(false) },
        title = { DialogTitle("Locked with your laptop's password") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (!hasSalt) {
                    Text("This was encrypted on your laptop. Update Loom on the laptop, then bring your data over again (backup or Wi-Fi sync) so this phone can open it.")
                } else {
                    Text("This was encrypted on your laptop. Type the Loom password you use there. You'll only need it once: after that this phone's own lock opens it.")
                    OutlinedTextField(
                        value = password, onValueChange = { password = it; wrong = false }, singleLine = true, enabled = !busy,
                        label = { Text("Laptop password") }, isError = wrong, supportingText = { if (wrong) Text("That password doesn't open it") },
                        visualTransformation = PasswordVisualTransformation(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        shape = LoomFieldShape, modifier = Modifier.fillMaxWidth()
                    )
                    if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                }
            }
        },
        confirmButton = {
            if (hasSalt) DialogButton(enabled = password.isNotEmpty() && !busy, onClick = {
                busy = true
                scope.launch {
                    val ok = onTry(password)
                    busy = false
                    if (ok) onDone(true) else wrong = true
                }
            }) { Text("Open") }
            else DialogButton(onClick = { onDone(false) }) { Text("OK") }
        },
        dismissButton = { if (hasSalt) TextButton(enabled = !busy, onClick = { onDone(false) }) { Text("Cancel") } }
    )
}
