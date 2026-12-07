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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Computer
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.data.AppSettings
import com.example.data.AppThemeMode
import com.example.data.AppUpdateState
import com.example.data.CloudSyncState
import com.example.data.LinkOpenMode
import com.example.data.MacroUpdateState
import com.example.data.WorkspacePage
import com.example.ui.theme.MdrkEmerald
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    settings: AppSettings,
    userEmail: String,
    cloudSyncState: CloudSyncState,
    appUpdateState: AppUpdateState,
    macroUpdateState: MacroUpdateState,
    macrosCount: Int,
    focusAppUpdateTrigger: Int = 0,
    onLaunchTikTokDesktop: () -> Unit = {},
    onLaunchInstagramDesktop: () -> Unit = {},
    onSetPageDesktopMode: (WorkspacePage, Boolean) -> Unit = { _, _ -> },
    onSyncProfileOnly: () -> Unit,
    onUpdateAllMacrosOnly: () -> Unit,
    onCheckForUpdate: () -> Unit,
    onDownloadUpdate: (String) -> Unit,
    onSaveUserAppRelease: (versionCode: Int, versionName: String, downloadUrl: String, releaseNotes: String) -> Unit = { _, _, _, _ -> },
    onSignOut: () -> Unit,
    onUpdateSettings: ((AppSettings) -> AppSettings) -> Unit,
    onClearCookies: () -> Unit,
    modifier: Modifier = Modifier
) {
    val listState = rememberLazyListState()
    LaunchedEffect(focusAppUpdateTrigger) {
        if (focusAppUpdateTrigger > 0) {
            listState.animateScrollToItem(2)
        }
    }

    LazyColumn(
        state = listState,
        modifier = modifier
            .fillMaxSize()
            .statusBarsPadding(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 84.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text("Réglages F20 BOT", style = MaterialTheme.typography.titleLarge)
            Text(
                text = "Compte Google actif, mises à jour séparées (Appli vs Macros) et multi-compte",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        item {
            SettingsCard(title = "Compte Google & Profil Cloud (Firestore)") {
                Text(
                    text = if (userEmail.isNotBlank()) "Compte actif : $userEmail" else "Session Google active",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold
                )
                val syncStatusText = when (cloudSyncState) {
                    CloudSyncState.Idle -> "Prêt pour synchronisation par compte"
                    CloudSyncState.Syncing -> "Synchronisation du profil en cours..."
                    is CloudSyncState.Synced -> "Profil synchronisé (${cloudSyncState.syncedRulesCount} macros)"
                    is CloudSyncState.Error -> "Erreur sync : ${cloudSyncState.message}"
                }
                val syncStatusColor = when (cloudSyncState) {
                    is CloudSyncState.Synced -> MdrkEmerald
                    is CloudSyncState.Error -> MaterialTheme.colorScheme.error
                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                }
                Text(
                    text = syncStatusText,
                    style = MaterialTheme.typography.bodySmall,
                    color = syncStatusColor
                )
                Text(
                    text = "Lors d'un changement de compte Google, les macros et les mises à jour d'appli sont collectées séparément pour le nouveau compte.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(4.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    OutlinedButton(
                        onClick = onSyncProfileOnly,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.testTag("sync_now_btn")
                    ) {
                        Text("Synchroniser profil")
                    }
                    OutlinedButton(
                        onClick = onSignOut,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.testTag("google_sign_out_btn")
                    ) {
                        Text("Changer de compte / Déconnexion")
                    }
                }
            }
        }

        item {
            val existingUrl = when (appUpdateState) {
                is AppUpdateState.UpdateAvailable -> appUpdateState.downloadUrl
                is AppUpdateState.UpToDate -> appUpdateState.downloadUrl.orEmpty()
                else -> ""
            }
            val existingSource = when (appUpdateState) {
                is AppUpdateState.UpdateAvailable -> appUpdateState.sourceLabel
                is AppUpdateState.UpToDate -> appUpdateState.sourceLabel
                else -> ""
            }
            val existingNotes = when (appUpdateState) {
                is AppUpdateState.UpdateAvailable -> appUpdateState.releaseNotes
                is AppUpdateState.UpToDate -> appUpdateState.releaseNotes.orEmpty()
                else -> ""
            }

            var showReleaseForm by rememberSaveable { mutableStateOf(false) }
            var apkUrlInput by rememberSaveable(existingUrl) { mutableStateOf(existingUrl) }
            var versionCodeInput by rememberSaveable {
                mutableStateOf((BuildConfig.VERSION_CODE + 1).toString())
            }
            var versionNameInput by rememberSaveable {
                mutableStateOf(BuildConfig.VERSION_NAME)
            }
            var releaseNotesInput by rememberSaveable(existingNotes) {
                mutableStateOf(existingNotes)
            }

            SettingsCard(title = "MAJ d'application (Appli uniquement)") {
                Text(
                    text = "Version installée : v${BuildConfig.VERSION_NAME} (Build ${BuildConfig.VERSION_CODE})",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold
                )
                val updateStatusText = when (appUpdateState) {
                    AppUpdateState.Idle -> "Canal MAJ d'application prêt (ne touche pas aux macros)"
                    AppUpdateState.Checking -> "Synchronisation de la MAJ d'application..."
                    is AppUpdateState.UpToDate -> when {
                        appUpdateState.downloadUrl != null ->
                            "Synchronisé • Lien APK prêt (v${appUpdateState.latestVersionName.ifBlank { appUpdateState.installedVersionName }})"
                        appUpdateState.remotePublished ->
                            "Application à jour (v${appUpdateState.installedVersionName})"
                        else ->
                            "À jour • Synchronisez un lien HTTPS APK pour télécharger sur téléphone"
                    }
                    is AppUpdateState.UpdateAvailable ->
                        "Nouvelle version prête : v${appUpdateState.latestVersionName} (Build ${appUpdateState.latestVersionCode})"
                    is AppUpdateState.Error -> "Erreur vérification MAJ appli : ${appUpdateState.message}"
                }
                val updateStatusColor = when (appUpdateState) {
                    is AppUpdateState.UpdateAvailable -> MaterialTheme.colorScheme.primary
                    is AppUpdateState.UpToDate -> MdrkEmerald
                    is AppUpdateState.Error -> MaterialTheme.colorScheme.error
                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                }
                Text(
                    text = updateStatusText,
                    style = MaterialTheme.typography.bodySmall,
                    color = updateStatusColor
                )
                if (existingSource.isNotBlank()) {
                    Text(
                        text = "Source : $existingSource",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (existingNotes.isNotBlank()) {
                    Text(
                        text = existingNotes,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(Modifier.height(4.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    OutlinedButton(
                        onClick = onCheckForUpdate,
                        enabled = appUpdateState !is AppUpdateState.Checking,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.testTag("check_update_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Sync,
                            contentDescription = "Synchroniser MAJ",
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("Synchroniser MAJ")
                    }
                    OutlinedButton(
                        onClick = onLaunchTikTokDesktop,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.testTag("settings_launch_tiktok_desktop_btn")
                    ) {
                        Text("TikTok Web Ordi")
                    }
                    OutlinedButton(
                        onClick = onLaunchInstagramDesktop,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.testTag("settings_launch_instagram_desktop_btn")
                    ) {
                        Text("Instagram Web Ordi")
                    }
                    if (existingUrl.isNotBlank()) {
                        val downloadLabel = when (appUpdateState) {
                            is AppUpdateState.UpdateAvailable ->
                                "Télécharger & Installer v${appUpdateState.latestVersionName}"
                            is AppUpdateState.UpToDate ->
                                "Télécharger / Réinstaller v${appUpdateState.latestVersionName.ifBlank { BuildConfig.VERSION_NAME }}"
                            else -> "Télécharger & Installer"
                        }
                        Button(
                            onClick = { onDownloadUpdate(existingUrl) },
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.testTag("download_update_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Download,
                                contentDescription = "Télécharger et installer l'application",
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(downloadLabel)
                        }
                    }
                }

                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                Text(
                    text = "Affichage des 4 pages (Web Ordi / Mobile)",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "PR • Turbo • TikTok • Insta : bascule automatique entre les 4 pages principales sans page flottante, avec choix Web Ordi ou Mobile par page.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    TextButton(
                        onClick = {
                            WorkspacePage.entries.forEach { onSetPageDesktopMode(it, false) }
                        },
                        modifier = Modifier.testTag("settings_all_pages_mobile_btn")
                    ) {
                        Text("Tout Mobile")
                    }
                    TextButton(
                        onClick = {
                            onSetPageDesktopMode(WorkspacePage.TIKTOK, true)
                            onSetPageDesktopMode(WorkspacePage.INSTAGRAM, true)
                        },
                        modifier = Modifier.testTag("settings_targets_desktop_btn")
                    ) {
                        Text("TikTok & Insta en Web Ordi")
                    }
                }
                WorkspacePage.entries.forEach { page ->
                    val isDesktop = settings.isDesktopFor(page)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = page.title,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.weight(1f)
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            FilterChip(
                                selected = !isDesktop,
                                onClick = { onSetPageDesktopMode(page, false) },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Rounded.Smartphone,
                                        contentDescription = null,
                                        modifier = Modifier.size(15.dp)
                                    )
                                },
                                label = { Text("Mobile") },
                                modifier = Modifier.testTag("settings_mode_${page.name.lowercase()}_mobile")
                            )
                            FilterChip(
                                selected = isDesktop,
                                onClick = { onSetPageDesktopMode(page, true) },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Rounded.Computer,
                                        contentDescription = null,
                                        modifier = Modifier.size(15.dp)
                                    )
                                },
                                label = { Text("Web Ordi") },
                                modifier = Modifier.testTag("settings_mode_${page.name.lowercase()}_web")
                            )
                        }
                    }
                }

                TextButton(
                    onClick = { showReleaseForm = !showReleaseForm },
                    modifier = Modifier.testTag("toggle_user_apk_form_btn")
                ) {
                    Text(
                        if (showReleaseForm) {
                            "Masquer le lien APK du compte"
                        } else if (existingUrl.isBlank()) {
                            "Configurer un lien APK à synchroniser (compte Google)"
                        } else {
                            "Modifier le lien APK synchronisé"
                        }
                    )
                }

                AnimatedVisibility(visible = showReleaseForm || (existingUrl.isBlank() && appUpdateState is AppUpdateState.UpToDate)) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = apkUrlInput,
                            onValueChange = { apkUrlInput = it },
                            label = { Text("Lien APK / Release (https://... ou market://...)") },
                            placeholder = { Text("https://exemple.com/f20bot-v1.3.0.apk") },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("user_apk_url_input")
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedTextField(
                                value = versionCodeInput,
                                onValueChange = { value ->
                                    versionCodeInput = value.filter { it.isDigit() }.take(6)
                                },
                                label = { Text("Build") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("user_apk_version_code_input")
                            )
                            OutlinedTextField(
                                value = versionNameInput,
                                onValueChange = { versionNameInput = it.take(24) },
                                label = { Text("Version") },
                                singleLine = true,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("user_apk_version_name_input")
                            )
                        }
                        OutlinedTextField(
                            value = releaseNotesInput,
                            onValueChange = { releaseNotesInput = it.take(300) },
                            label = { Text("Notes de version (optionnel)") },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("user_apk_notes_input")
                        )
                        Text(
                            text = "Par sécurité Android & Play, le lien synchronisé s'ouvre dans le navigateur / installeur du téléphone pour confirmer l'installation APK.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Button(
                            onClick = {
                                val parsedCode = versionCodeInput.toIntOrNull() ?: BuildConfig.VERSION_CODE
                                onSaveUserAppRelease(
                                    parsedCode,
                                    versionNameInput,
                                    apkUrlInput,
                                    releaseNotesInput
                                )
                            },
                            enabled = apkUrlInput.isNotBlank() && appUpdateState !is AppUpdateState.Checking,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.testTag("save_user_apk_btn")
                        ) {
                            Text("Enregistrer & Synchroniser")
                        }
                    }
                }
            }
        }

        item {
            SettingsCard(title = "MAJ des Macros (Macros uniquement)") {
                Text(
                    text = "Macros configurées pour ce compte : $macrosCount",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold
                )
                val macroStatusText = when (macroUpdateState) {
                    MacroUpdateState.Idle -> "Canal MAJ macros prêt (n'affecte pas la MAJ d'appli)"
                    MacroUpdateState.UpdatingAll -> "Mise à jour de toutes les macros depuis Firestore..."
                    is MacroUpdateState.UpdatingSingle -> "Mise à jour de ${macroUpdateState.ruleId}..."
                    is MacroUpdateState.Updated -> macroUpdateState.message
                    is MacroUpdateState.Error -> "Erreur MAJ macros : ${macroUpdateState.message}"
                }
                val macroStatusColor = when (macroUpdateState) {
                    is MacroUpdateState.Updated -> MdrkEmerald
                    is MacroUpdateState.Error -> MaterialTheme.colorScheme.error
                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                }
                Text(
                    text = macroStatusText,
                    style = MaterialTheme.typography.bodySmall,
                    color = macroStatusColor
                )
                Spacer(Modifier.height(4.dp))
                OutlinedButton(
                    onClick = onUpdateAllMacrosOnly,
                    enabled = macroUpdateState !is MacroUpdateState.UpdatingAll,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.testTag("update_all_macros_settings_btn")
                ) {
                    Text("MAJ toutes les macros")
                }
            }
        }

        item {
            SettingsCard(title = "Ouverture des liens IG / TikTok / Cibles") {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    FilterChip(
                        selected = settings.linkOpenMode == LinkOpenMode.IN_APP_DRAWER,
                        onClick = { onUpdateSettings { it.copy(linkOpenMode = LinkOpenMode.IN_APP_DRAWER) } },
                        label = { Text("Bascule directe (TikTok / Insta)") }
                    )
                    FilterChip(
                        selected = settings.linkOpenMode == LinkOpenMode.EXTERNAL_APP,
                        onClick = { onUpdateSettings { it.copy(linkOpenMode = LinkOpenMode.EXTERNAL_APP) } },
                        label = { Text("App externe (TikTok / IG)") }
                    )
                }
            }
        }

        item {
            SettingsCard(title = "Mode Multi-Compte, Relance Chrome & Limites") {
                SettingSwitchRow(
                    title = "Relancer le lien à chaque retour Chrome",
                    subtitle = "Recharge automatiquement la page des tâches après vérification",
                    checked = settings.relaunchLinkOnReturn,
                    onCheckedChange = { enabled ->
                        onUpdateSettings { it.copy(relaunchLinkOnReturn = enabled) }
                        com.example.overlay.OverlayBotEngine.setRelaunchLinkOnReturn(enabled)
                    }
                )
                SettingSwitchRow(
                    title = "Exécution arrière-plan + Bot superposé",
                    subtitle = "Laisse l'APK tourner en arrière-plan et garde le bot F20 affiché par-dessus",
                    checked = settings.keepOverlayInBackground,
                    onCheckedChange = { enabled ->
                        onUpdateSettings { it.copy(keepOverlayInBackground = enabled) }
                    }
                )
                SettingSwitchRow(
                    title = "Écran scindé x2 par défaut",
                    subtitle = "Affiche deux instances indépendantes (TurboAbonnes & PR Social)",
                    checked = settings.isSplitScreen,
                    onCheckedChange = { enabled -> onUpdateSettings { it.copy(isSplitScreen = enabled) } }
                )
                SettingSwitchRow(
                    title = "Garder l'écran allumé",
                    subtitle = "Empêche la mise en veille quand un bot est actif",
                    checked = settings.keepScreenAwake,
                    onCheckedChange = { enabled -> onUpdateSettings { it.copy(keepScreenAwake = enabled) } }
                )
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Objectif tâches (session 60 min)", style = MaterialTheme.typography.bodyMedium)
                    Text(
                        "${settings.targetTasksGoal} tâches",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                Slider(
                    value = settings.targetTasksGoal.toFloat(),
                    onValueChange = { v ->
                        val goal = (v / 10f).roundToInt() * 10
                        onUpdateSettings { it.copy(targetTasksGoal = goal) }
                    },
                    valueRange = 20f..300f
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Limite de tâches par session", style = MaterialTheme.typography.bodyMedium)
                    Text(
                        "${settings.maxTasksPerSession}",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                Slider(
                    value = settings.maxTasksPerSession.toFloat(),
                    onValueChange = { v ->
                        onUpdateSettings { it.copy(maxTasksPerSession = (v / 25f).roundToInt() * 25) }
                    },
                    valueRange = 25f..1000f
                )
            }
        }

        item {
            SettingsCard(title = "Thème de l'interface") {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = settings.themeMode == AppThemeMode.DARK,
                        onClick = { onUpdateSettings { it.copy(themeMode = AppThemeMode.DARK) } },
                        label = { Text("Sombre") },
                        modifier = Modifier.testTag("theme_dark_chip")
                    )
                    FilterChip(
                        selected = settings.themeMode == AppThemeMode.LIGHT,
                        onClick = { onUpdateSettings { it.copy(themeMode = AppThemeMode.LIGHT) } },
                        label = { Text("Clair") },
                        modifier = Modifier.testTag("theme_light_chip")
                    )
                    FilterChip(
                        selected = settings.themeMode == AppThemeMode.AUTO,
                        onClick = { onUpdateSettings { it.copy(themeMode = AppThemeMode.AUTO) } },
                        label = { Text("Système") },
                        modifier = Modifier.testTag("theme_auto_chip")
                    )
                }
            }
        }

        item {
            SettingsCard(title = "Navigation & Confidentialité") {
                Text(
                    text = "Effacez les cookies pour vous reconnecter à un autre compte pr.social, TurboAbonnes ou Instagram.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(8.dp))
                OutlinedButton(
                    onClick = onClearCookies,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.testTag("clear_cookies_btn")
                ) {
                    Text("Effacer les cookies navigateur")
                }
            }
        }
    }
}

@Composable
private fun SettingsCard(
    title: String,
    content: @Composable () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            content()
        }
    }
}

@Composable
private fun SettingSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.bodyMedium)
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
