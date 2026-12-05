package com.example.loom.ui.health

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.loom.ui.home.PinnedCardWidget
import com.example.loom.ui.home.components.CardOrderSheet
import com.example.loom.ui.home.components.LoomSnackbarHost
import kotlinx.coroutines.launch

@Composable
fun HealthScreen(viewModel: HealthViewModel, onNavigateToSpace: (String) -> Unit = {}) {
    val hidden by viewModel.hiddenHealthCards.collectAsStateWithLifecycle()
    val order by viewModel.healthCardOrder.collectAsStateWithLifecycle()
    val pinnedCards by viewModel.pinnedHealthCards.collectAsStateWithLifecycle()
    val allSpaces by viewModel.allSpaces.collectAsStateWithLifecycle()
    var showCustomize by rememberSaveable { mutableStateOf(false) }

    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val messenger = remember {
        HealthMessenger { message, undo ->
            scope.launch {
                snackbarHostState.currentSnackbarData?.dismiss()
                val result = snackbarHostState.showSnackbar(message, actionLabel = if (undo != null) "Undo" else null, duration = if (undo != null) SnackbarDuration.Long else SnackbarDuration.Short)
                if (result == SnackbarResult.ActionPerformed) undo?.invoke()
            }
        }
    }

    val pinnedById = remember(pinnedCards) { pinnedCards.associateBy { "space_${it.second.id}" } }
    fun label(id: String) = pinnedById[id]?.let { "Space card: " + (it.second.content.ifBlank { "Untitled" }) } ?: HealthCardOrder.title(id)

    if (showCustomize && hidden != null) {
        CardOrderSheet(
            title = "Customize Health",
            order = order,
            hidden = hidden!!,
            label = ::label,
            onToggle = { id, visible -> viewModel.toggleCardVisibility(id, visible) },
            onSaveOrder = { viewModel.saveHealthCardOrder(it) },
            onDismiss = { showCustomize = false }
        )
    }

    CompositionLocalProvider(LocalHealthMessenger provides messenger) {
        Scaffold(containerColor = MaterialTheme.colorScheme.background, snackbarHost = { LoomSnackbarHost(snackbarHostState) }) { padding ->
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(padding).padding(horizontal = 20.dp),
                contentPadding = PaddingValues(vertical = 24.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                item(key = "header") {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text("Health", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f).semantics { heading() })
                        Surface(shape = CircleShape, color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)) {
                            IconButton(onClick = { showCustomize = true }) { Icon(Icons.Outlined.Tune, contentDescription = "Customize Health", tint = MaterialTheme.colorScheme.onSurfaceVariant) }
                        }
                    }
                }

                // Until the hidden list has loaded, show nothing rather than cards that then vanish
                val shown = hidden?.let { h -> order.filter { it !in h } } ?: emptyList()
                if (hidden != null && shown.isEmpty()) {
                    item(key = "empty") {
                        Column(Modifier.fillMaxWidth().padding(top = 80.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(Icons.Outlined.VisibilityOff, contentDescription = null, modifier = Modifier.size(64.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f))
                            Spacer(Modifier.height(16.dp))
                            Text("All cards are hidden", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Spacer(Modifier.height(8.dp))
                            Text("Tap the tune icon to show the cards you want here.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
                            TextButton(onClick = { showCustomize = true }) { Text("Customize") }
                        }
                    }
                }

                items(shown, key = { it }) { id ->
                    Box(Modifier.animateItem()) {
                        when (id) {
                            "trends" -> TrendsCard(viewModel)
                            "workout" -> HealthWorkout(viewModel)
                            "nutrition" -> HealthNutrition(viewModel)
                            "supplements" -> SupplementsCard(viewModel)
                            "skincare" -> HealthSkincare(viewModel)
                            "hydration" -> HealthHydration(viewModel)
                            "sleep" -> SleepRecoveryCard(viewModel)
                            "bio" -> HealthBio(viewModel)
                            "measurements" -> BodyMeasurementsCard(viewModel)
                            "fasting" -> FastingTimerCard(viewModel)
                            else -> pinnedById[id]?.let { (space, card) ->
                                PinnedCardWidget(
                                    space = space, cardBlock = card, allSpaces = allSpaces, tabName = "Health",
                                    onSaveCard = { viewModel.saveWidgetCard(space.id, it) },
                                    onDeleteCard = { viewModel.deleteWidgetCard(space.id, card.id) },
                                    onNavigateToSpace = onNavigateToSpace
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
