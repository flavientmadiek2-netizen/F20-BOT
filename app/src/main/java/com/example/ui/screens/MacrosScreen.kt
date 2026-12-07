package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.AccountProfile
import com.example.data.MacroPlatformPreset
import com.example.data.MacroRepository
import com.example.data.MacroRule
import com.example.data.MacroTriggerType
import com.example.data.MacroUpdateState
import com.example.data.NetworkFilter
import com.example.overlay.OverlayBotEngine
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.MdrkEmerald
import java.util.UUID

@Composable
fun MacrosScreen(
    rules: List<MacroRule>,
    profiles: List<AccountProfile>,
    isSplitScreen: Boolean,
    macroUpdateState: MacroUpdateState,
    syncingMacroIds: Set<String>,
    onLoadRuleInSlot: (slotIndex: Int, rule: MacroRule) -> Unit,
    onSaveRule: (MacroRule) -> Unit,
    onDeleteRule: (String) -> Unit,
    onUpdateAllMacros: () -> Unit,
    onUpdateSingleMacro: (ruleId: String, pushOfficialConfig: Boolean) -> Unit,
    onSwitchProfileInSlot: (slotIndex: Int, profile: AccountProfile) -> Unit,
    onSaveProfile: (AccountProfile) -> Unit,
    modifier: Modifier = Modifier
) {
    var editingRule by remember { mutableStateOf<MacroRule?>(null) }
    var showNewProfileDialog by remember { mutableStateOf(false) }

    Scaffold(
        modifier = modifier.fillMaxSize().statusBarsPadding(),
        floatingActionButton = {
            FloatingActionButton(
                onClick = {
                    editingRule = MacroRule(
                        id = "custom_${UUID.randomUUID().toString().take(8)}",
                        name = "Macro Personnalisée",
                        platform = MacroPlatformPreset.CUSTOM,
                        targetUrl = "https://pr.social/tasks",
                        linkDelaySeconds = 2,
                        verifyDelaySeconds = 4,
                        isBuiltIn = false
                    )
                },
                modifier = Modifier
                    .navigationBarsPadding()
                    .padding(bottom = 52.dp)
                    .testTag("fab_new_macro")
            ) {
                Icon(Icons.Rounded.Add, contentDescription = "Nouvelle macro")
            }
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "Comptes & Profils",
                            style = MaterialTheme.typography.titleLarge
                        )
                        Text(
                            text = "Multi-compte pr.social / TurboAbonnes",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    FilledTonalButton(
                        onClick = { showNewProfileDialog = true },
                        modifier = Modifier.testTag("btn_add_profile")
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Profil")
                    }
                }
            }

            items(profiles, key = { it.id }) { profile ->
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.primaryContainer
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Person,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.padding(8.dp).size(18.dp)
                                )
                            }
                            Column {
                                Text(profile.label, style = MaterialTheme.typography.titleMedium)
                                Text(
                                    text = "${profile.handle} • ${profile.lastUrl}",
                                    fontFamily = JetBrainsMonoFontFamily,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            OutlinedButton(
                                onClick = { onSwitchProfileInSlot(0, profile) },
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                            ) {
                                Text("C1", style = MaterialTheme.typography.labelMedium)
                            }
                            if (isSplitScreen) {
                                OutlinedButton(
                                    onClick = { onSwitchProfileInSlot(1, profile) },
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                                ) {
                                    Text("C2", style = MaterialTheme.typography.labelMedium)
                                }
                            }
                        }
                    }
                }
            }

            item {
                Spacer(Modifier.height(6.dp))
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                            Text(
                                text = "Macros F20 (MAJ Macros uniquement)",
                                style = MaterialTheme.typography.titleLarge
                            )
                            Text(
                                text = "Mettre à jour toutes les macros ou chaque macro séparément sans toucher à l'appli",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        FilledTonalButton(
                            onClick = onUpdateAllMacros,
                            enabled = macroUpdateState !is MacroUpdateState.UpdatingAll,
                            modifier = Modifier.testTag("btn_update_all_macros")
                        ) {
                            if (macroUpdateState is MacroUpdateState.UpdatingAll) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(14.dp),
                                    strokeWidth = 2.dp
                                )
                            } else {
                                Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                            }
                            Spacer(Modifier.width(4.dp))
                            Text("MAJ Macros", style = MaterialTheme.typography.labelMedium)
                        }
                    }
                    when (macroUpdateState) {
                        is MacroUpdateState.Updated -> {
                            Text(
                                text = macroUpdateState.message,
                                style = MaterialTheme.typography.labelSmall,
                                color = MdrkEmerald
                            )
                        }
                        is MacroUpdateState.Error -> {
                            Text(
                                text = macroUpdateState.message,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                        else -> Unit
                    }
                }
            }

            items(rules, key = { it.id }) { rule ->
                MacroRuleCard(
                    rule = rule,
                    isSplitScreen = isSplitScreen,
                    isSyncing = rule.id in syncingMacroIds || macroUpdateState is MacroUpdateState.UpdatingAll,
                    isOfficialPreset = MacroRepository.officialPresetRuleById(rule.id) != null,
                    onLoadInSlot = { slot -> onLoadRuleInSlot(slot, rule) },
                    onUpdateMacroOnly = { onUpdateSingleMacro(rule.id, false) },
                    onResetOfficialPreset = { onUpdateSingleMacro(rule.id, true) },
                    onEdit = { editingRule = rule },
                    onDelete = { onDeleteRule(rule.id) }
                )
            }
        }
    }

    editingRule?.let { rule ->
        MacroRuleEditorDialog(
            initialRule = rule,
            onDismiss = { editingRule = null },
            onSave = { updated ->
                onSaveRule(updated)
                editingRule = null
            }
        )
    }

    if (showNewProfileDialog) {
        NewProfileDialog(
            rules = rules,
            onDismiss = { showNewProfileDialog = false },
            onSave = { profile ->
                onSaveProfile(profile)
                showNewProfileDialog = false
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MacroRuleCard(
    rule: MacroRule,
    isSplitScreen: Boolean,
    isSyncing: Boolean,
    isOfficialPreset: Boolean,
    onLoadInSlot: (Int) -> Unit,
    onUpdateMacroOnly: () -> Unit,
    onResetOfficialPreset: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Bolt,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Column {
                        Text(rule.name, style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = "${rule.id} • ${rule.targetUrl}",
                            fontFamily = JetBrainsMonoFontFamily,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onEdit) {
                        Icon(Icons.Rounded.Edit, contentDescription = "Éditer macro")
                    }
                    if (!rule.isBuiltIn) {
                        IconButton(onClick = onDelete) {
                            Icon(
                                Icons.Rounded.DeleteOutline,
                                contentDescription = "Supprimer macro",
                                tint = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }
            }

            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = "⚡ Déclencheur : ${rule.triggerType.label}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    val isRuleEmpty = !rule.hasCommands() || !rule.enabled
                    Text(
                        text = if (isRuleEmpty) {
                            "▶ Commandes : Aucune commande (vide)"
                        } else if (rule.batchSize > 0) {
                            "▶ Actions : Lien IG -> Suivre -> Turbo Mob -> Vérifier -> Tâche suivante (lot ${rule.batchSize}, pause ${rule.pauseBetweenBatchesSec}s)"
                        } else {
                            "▶ Actions : Commencer -> Lien check vert -> Suivre -> Suivi(e) -> Vérifier" +
                                if (rule.relaunchLinkOnReturn) " -> Relancer Chrome" else ""
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "🛡 Contrainte : ${rule.networkFilter.label} • ${rule.targetTasksGoal} tâches / ${rule.sessionDurationMinutes} min",
                        fontFamily = JetBrainsMonoFontFamily,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (rule.version != "1.0") MetaTagChip("v${rule.version}")
                if (!rule.hasCommands() || !rule.enabled) {
                    MetaTagChip(rule.networkFilter.shortCode)
                    MetaTagChip("Commandes vides")
                } else {
                    MetaTagChip("Lien ${rule.linkDelaySeconds}s")
                    MetaTagChip("Vérif ${rule.verifyDelaySeconds}s")
                    MetaTagChip(rule.networkFilter.shortCode)
                    if (rule.batchSize > 0) {
                        MetaTagChip("Lot ${rule.batchSize}")
                        if (rule.averageSecondsPerTask > 0) MetaTagChip("~${rule.averageSecondsPerTask}s/tâche")
                        if (rule.pauseBetweenBatchesSec > 0) MetaTagChip("Pause ${rule.pauseBetweenBatchesSec}s")
                    } else {
                        MetaTagChip("${rule.targetTasksGoal} tâches")
                    }
                    if (rule.emptyQueueWaitSeconds != 10) MetaTagChip("Vide ${rule.emptyQueueWaitSeconds}s")
                    if (rule.filterLabel.isNotBlank()) MetaTagChip(rule.filterLabel)
                    if (rule.accountFilter.isNotBlank()) MetaTagChip(rule.accountFilter)
                    if (rule.relaunchLinkOnReturn) MetaTagChip("Relance Chrome")
                    if (rule.autoFollowInTarget) MetaTagChip("Auto-Follow")
                    if (rule.autoVerify) MetaTagChip("Auto-Vérif")
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Button(
                    onClick = { onLoadInSlot(0) },
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(if (isSplitScreen) "Charger C1" else "Charger", fontWeight = FontWeight.SemiBold)
                }
                if (isSplitScreen) {
                    FilledTonalButton(
                        onClick = { onLoadInSlot(1) },
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Charger C2", fontWeight = FontWeight.SemiBold)
                    }
                }
                OutlinedButton(
                    onClick = onUpdateMacroOnly,
                    enabled = !isSyncing,
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                    modifier = Modifier.testTag("btn_update_macro_${rule.id}")
                ) {
                    if (isSyncing) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(14.dp),
                            strokeWidth = 2.dp
                        )
                    } else {
                        Icon(
                            Icons.Rounded.Refresh,
                            contentDescription = "Mettre à jour ${rule.name}",
                            modifier = Modifier.size(15.dp)
                        )
                    }
                    Spacer(Modifier.width(4.dp))
                    Text("MAJ", style = MaterialTheme.typography.labelMedium)
                }
                if (isOfficialPreset) {
                    OutlinedButton(
                        onClick = onResetOfficialPreset,
                        enabled = !isSyncing,
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                        modifier = Modifier.testTag("btn_sync_official_${rule.id}")
                    ) {
                        Text("Script", style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
        }
    }
}

@Composable
private fun MetaTagChip(text: String) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.surfaceVariant
    ) {
        Text(
            text = text,
            fontFamily = JetBrainsMonoFontFamily,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MacroRuleEditorDialog(
    initialRule: MacroRule,
    onDismiss: () -> Unit,
    onSave: (MacroRule) -> Unit
) {
    var name by remember { mutableStateOf(initialRule.name) }
    var targetUrl by remember { mutableStateOf(initialRule.targetUrl) }
    var targetPattern by remember { mutableStateOf(initialRule.targetUrlPattern) }
    var verifyWords by remember { mutableStateOf(initialRule.verifyButtonKeywords.joinToString(", ")) }
    var skipWords by remember { mutableStateOf(initialRule.skipButtonKeywords.joinToString(", ")) }
    var actionWords by remember { mutableStateOf(initialRule.actionButtonKeywords.joinToString(", ")) }
    var linkDelay by remember { mutableIntStateOf(initialRule.linkDelaySeconds) }
    var verifyDelay by remember { mutableIntStateOf(initialRule.verifyDelaySeconds) }
    var tasksGoal by remember { mutableIntStateOf(initialRule.targetTasksGoal) }
    var autoFollow by remember { mutableStateOf(initialRule.autoFollowInTarget) }
    var autoVerify by remember { mutableStateOf(initialRule.autoVerify) }
    var relaunchOnReturn by remember { mutableStateOf(initialRule.relaunchLinkOnReturn) }
    var networkFilter by remember { mutableStateOf(initialRule.networkFilter) }
    var triggerType by remember { mutableStateOf(initialRule.triggerType) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Éditeur Macro F20 (MacroDroid)") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Nom de la macro") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = targetUrl,
                    onValueChange = { targetUrl = it },
                    label = { Text("URL des tâches (Chrome)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = targetPattern,
                    onValueChange = { targetPattern = it },
                    label = { Text("Domaine cible (ex: tiktok.com / instagram.com)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Text("Déclencheur", style = MaterialTheme.typography.labelMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    MacroTriggerType.entries.forEach { trig ->
                        FilterChip(
                            selected = triggerType == trig,
                            onClick = { triggerType = trig },
                            label = { Text(trig.label, style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }
                Text("Réseau sous « Tous les réseaux »", style = MaterialTheme.typography.labelMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    NetworkFilter.entries.forEach { net ->
                        FilterChip(
                            selected = networkFilter == net,
                            onClick = { networkFilter = net },
                            label = { Text(net.label) }
                        )
                    }
                }
                OutlinedTextField(
                    value = actionWords,
                    onValueChange = { actionWords = it },
                    label = { Text("Mots-clés action (Suivre, S'abonner...)") },
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = verifyWords,
                    onValueChange = { verifyWords = it },
                    label = { Text("Mots-clés vérification") },
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = skipWords,
                    onValueChange = { skipWords = it },
                    label = { Text("Mots-clés passer (Tâche suivante...)") },
                    modifier = Modifier.fillMaxWidth()
                )
                Text("Délai récupération lien", style = MaterialTheme.typography.labelMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(1, 2, 3, 4, 5, 10).forEach { sec ->
                        FilterChip(
                            selected = linkDelay == sec,
                            onClick = { linkDelay = sec },
                            label = { Text("${sec}s") }
                        )
                    }
                }
                Text("Attente avant vérification", style = MaterialTheme.typography.labelMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(2, 3, 4, 6, 8).forEach { sec ->
                        FilterChip(
                            selected = verifyDelay == sec,
                            onClick = { verifyDelay = sec },
                            label = { Text("${sec}s") }
                        )
                    }
                }
                Text("Limite de tâches par session", style = MaterialTheme.typography.labelMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(20, 40, 60, 100).forEach { goal ->
                        FilterChip(
                            selected = tasksGoal == goal,
                            onClick = { tasksGoal = goal },
                            label = { Text("$goal") }
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Relancer le lien au retour Chrome", style = MaterialTheme.typography.bodyMedium)
                    Switch(checked = relaunchOnReturn, onCheckedChange = { relaunchOnReturn = it })
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Auto-Follow dans cible", style = MaterialTheme.typography.bodyMedium)
                    Switch(checked = autoFollow, onCheckedChange = { autoFollow = it })
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Auto-Vérification", style = MaterialTheme.typography.bodyMedium)
                    Switch(checked = autoVerify, onCheckedChange = { autoVerify = it })
                }
                OutlinedButton(
                    onClick = {
                        actionWords = ""
                        verifyWords = ""
                        skipWords = ""
                        linkDelay = 0
                        verifyDelay = 0
                        autoFollow = false
                        autoVerify = false
                        relaunchOnReturn = false
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("btn_clear_macro_commands")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                        tint = MaterialTheme.colorScheme.error
                    )
                    Spacer(Modifier.width(6.dp))
                    Text("Vider les commandes", color = MaterialTheme.colorScheme.error)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val splitWords: (String) -> List<String> = { raw ->
                        raw.split(",").map { it.trim() }.filter { it.isNotEmpty() }
                    }
                    val parsedAction = splitWords(actionWords)
                    val parsedVerify = splitWords(verifyWords)
                    val parsedSkip = splitWords(skipWords)
                    val hasKeywordsOrActions = parsedAction.isNotEmpty() ||
                        parsedVerify.isNotEmpty() ||
                        parsedSkip.isNotEmpty() ||
                        autoFollow ||
                        autoVerify
                    val base = if (hasKeywordsOrActions) {
                        initialRule.copy(
                            enabled = true,
                            workflowSteps = initialRule.workflowSteps.ifEmpty { MacroRule.defaultWorkflowSteps() }
                        )
                    } else {
                        initialRule.clearedCommands()
                    }
                    val updated = base.copy(
                        name = name.ifBlank { "Macro F20" },
                        targetUrl = targetUrl.ifBlank { "https://app.turboabonnes.com/" },
                        targetUrlPattern = targetPattern.ifBlank { "instagram.com" },
                        networkFilter = networkFilter,
                        triggerType = triggerType,
                        relaunchLinkOnReturn = if (hasKeywordsOrActions) relaunchOnReturn else false,
                        actionButtonKeywords = parsedAction,
                        verifyButtonKeywords = parsedVerify,
                        skipButtonKeywords = parsedSkip,
                        linkDelaySeconds = linkDelay,
                        linkDelayMs = linkDelay * 1000,
                        verifyDelaySeconds = verifyDelay,
                        returnDelayMs = verifyDelay * 1000,
                        targetTasksGoal = tasksGoal,
                        autoFollowInTarget = autoFollow,
                        autoVerify = autoVerify
                    )
                    OverlayBotEngine.setNetworkFilter(networkFilter)
                    OverlayBotEngine.setRelaunchLinkOnReturn(updated.relaunchLinkOnReturn)
                    onSave(updated)
                }
            ) {
                Text("Enregistrer")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Annuler")
            }
        }
    )
}

@Composable
private fun NewProfileDialog(
    rules: List<MacroRule>,
    onDismiss: () -> Unit,
    onSave: (AccountProfile) -> Unit
) {
    var label by remember { mutableStateOf("Compte 3") }
    var handle by remember { mutableStateOf("@compte_3") }
    var url by remember { mutableStateOf("https://pr.social/tasks") }
    var selectedMacroId by remember { mutableStateOf(rules.firstOrNull()?.id ?: "preset_pr_social") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Nouveau Profil Multi-Compte") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = label,
                    onValueChange = { label = it },
                    label = { Text("Nom du profil") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = handle,
                    onValueChange = { handle = it },
                    label = { Text("Identifiant (@handle)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = url,
                    onValueChange = { url = it },
                    label = { Text("URL de départ") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSave(
                        AccountProfile(
                            id = "acc_${UUID.randomUUID().toString().take(6)}",
                            label = label.ifBlank { "Compte" },
                            handle = handle.ifBlank { "@user" },
                            activeMacroId = selectedMacroId,
                            lastUrl = url.ifBlank { "https://pr.social/tasks" }
                        )
                    )
                }
            ) {
                Text("Ajouter")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Annuler") }
        }
    )
}
