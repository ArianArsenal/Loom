package com.example.loom.ui.settings

import android.app.Activity
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.loom.ui.home.components.DialogButton
import com.example.loom.util.SecurityManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Full-screen lock shown over Loom when "Lock Loom" is on; fingerprint first if allowed, else the PIN. */
@Composable
fun AppLockScreen(useBiometric: Boolean, onUnlocked: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var input by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var checking by remember { mutableStateOf(false) }
    val canUseBiometric = useBiometric && remember { SecurityManager.hasBiometricHardware(context) }

    val promptBiometric = {
        SecurityManager.authenticate(context, title = "Unlock Loom", subtitle = "Confirm it's you", onSuccess = onUnlocked, onFallback = {})
    }
    LaunchedEffect(Unit) { if (canUseBiometric) promptBiometric() }
    // Back leaves the app instead of revealing what's underneath
    BackHandler { (context as? Activity)?.moveTaskToBack(true) }

    val unlock = {
        checking = true
        scope.launch {
            val ok = SecurityManager.lockoutRemainingMillis(context) == 0L &&
                withContext(Dispatchers.Default) { SecurityManager.verifyPin(context, input) }
            checking = false
            if (ok) onUnlocked() else {
                val wait = SecurityManager.lockoutRemainingMillis(context)
                error = if (wait > 0) "Too many wrong tries. Try again in ${wait / 1000 + 1} seconds." else "Wrong PIN. Try again."
                input = ""
            }
        }
    }

    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(
            modifier = Modifier.fillMaxSize().systemBarsPadding().imePadding().padding(32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(Icons.Default.Lock, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(56.dp))
            Spacer(Modifier.height(16.dp))
            Text("Loom is locked", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            Text("Enter your PIN to continue", color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
            Spacer(Modifier.height(24.dp))
            PinField(input, isError = error != null) { input = it; error = null }
            error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 4.dp)) }
            Spacer(Modifier.height(16.dp))
            DialogButton(enabled = input.length == 4 && !checking, onClick = { unlock() }) {
                Text("Unlock", modifier = Modifier.padding(horizontal = 24.dp))
            }
            if (canUseBiometric) {
                Spacer(Modifier.height(8.dp))
                TextButton(onClick = { promptBiometric() }) {
                    Icon(Icons.Default.Fingerprint, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Use fingerprint or face")
                }
            }
        }
    }
}
