package com.example.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.BotWorkerState
import com.example.data.MacroRule
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun QuickMacroConfigSheet(
    worker: BotWorkerState,
    rules: List<MacroRule>,
    onDismiss: () -> Unit,
    onApply: (
        macroId: String,
        linkDelaySeconds: Int,
        verifyDelaySeconds: Int,
        autoFollowInTarget: Boolean,
        autoVerify: Boolean,
        autoSkipBroken: Boolean,
        humanJitter: Boolean
    ) -> Unit
) {
    var selectedMacroId by remember(worker.slotIndex) { mutableStateOf(worker.activeMacroId) }
    var linkDelay by remember(worker.slotIndex) { mutableFloatStateOf(worker.linkDelaySeconds.toFloat()) }
    var verifyDelay by remember(worker.slotIndex) { mutableFloatStateOf(worker.verifyDelaySeconds.toFloat()) }
    var autoFollow by remember(worker.slotIndex) { mutableStateOf(worker.autoFollowInTarget) }
    var autoVerify by remember(worker.slotIndex) { mutableStateOf(worker.autoVerify) }
    var autoSkip by remember(worker.slotIndex) { mutableStateOf(worker.autoSkipBroken) }
    var jitter by remember(worker.slotIndex) { mutableStateOf(worker.humanJitter) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                text = "Configuration F20 BOT • ${worker.accountLabel}",
                style = MaterialTheme.typography.titleLarge
            )

            Text(
                text = "Script / Plateforme",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                rules.forEach { rule ->
                    FilterChip(
                        selected = selectedMacroId == rule.id,
                        onClick = {
                            selectedMacroId = rule.id
                            linkDelay = rule.linkDelaySeconds.toFloat()
                            verifyDelay = rule.verifyDelaySeconds.toFloat()
                            autoFollow = rule.autoFollowInTarget
                            autoVerify = rule.autoVerify
                            autoSkip = rule.autoSkipBroken
                            jitter = rule.humanJitter
                        },
                        label = { Text(rule.name) }
                    )
                }
            }

            Column {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Délai récupération lien", style = MaterialTheme.typography.bodyMedium)
                    Text(
                        "${linkDelay.roundToInt()}s",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                Slider(
                    value = linkDelay,
                    onValueChange = { linkDelay = it },
                    valueRange = 1f..15f,
                    steps = 13
                )
            }

            Column {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Temps d'attente avant vérif", style = MaterialTheme.typography.bodyMedium)
                    Text(
                        "${verifyDelay.roundToInt()}s",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                Slider(
                    value = verifyDelay,
                    onValueChange = { verifyDelay = it },
                    valueRange = 2f..20f,
                    steps = 17
                )
            }

            ToggleRow(
                title = "Auto-Follow / Like dans l'onglet cible",
                checked = autoFollow,
                onCheckedChange = { autoFollow = it }
            )
            ToggleRow(
                title = "Clic automatique sur Vérifier",
                checked = autoVerify,
                onCheckedChange = { autoVerify = it }
            )
            ToggleRow(
                title = "Passer les liens cassés",
                checked = autoSkip,
                onCheckedChange = { autoSkip = it }
            )
            ToggleRow(
                title = "Variation humaine (±0.4s)",
                checked = jitter,
                onCheckedChange = { jitter = it }
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp, bottom = 18.dp),
                horizontalArrangement = Arrangement.End
            ) {
                TextButton(onClick = onDismiss) {
                    Text("Annuler")
                }
                Button(
                    onClick = {
                        onApply(
                            selectedMacroId,
                            linkDelay.roundToInt(),
                            verifyDelay.roundToInt(),
                            autoFollow,
                            autoVerify,
                            autoSkip,
                            jitter
                        )
                        onDismiss()
                    },
                    modifier = Modifier.testTag("quick_config_apply_${worker.slotIndex}")
                ) {
                    Text("Appliquer", fontWeight = FontWeight.SemiBold)
                }
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}

@Composable
private fun ToggleRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.weight(1f)
        )
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
