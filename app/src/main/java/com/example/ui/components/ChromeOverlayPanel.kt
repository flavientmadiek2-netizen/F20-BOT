package com.example.ui.components

import android.Manifest
import android.accessibilityservice.AccessibilityServiceInfo
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.view.accessibility.AccessibilityManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.AccessibilityNew
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Computer
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Splitscreen
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.data.BotRunStatus
import com.example.data.MacroPlatformPreset
import com.example.data.MacroRepository
import com.example.data.NetworkFilter
import com.example.data.QuickLaunchApp
import com.example.overlay.MacroAccessibilityService
import com.example.overlay.MacroOverlayService
import com.example.overlay.OverlayBotEngine
import com.example.overlay.OverlayBotState
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.MdrkEmerald
import com.example.ui.theme.MdrkViolet
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ChromeOverlayPanel(
    overlayState: OverlayBotState,
    onLaunchApp: (QuickLaunchApp) -> Unit,
    onLaunchTikTokDesktop: () -> Unit,
    onSendToAppUpdate: () -> Unit,
    onLaunchSplitPair: (QuickLaunchApp, QuickLaunchApp) -> Unit,
    onOpenTools: () -> Unit,
    onMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val quickApps = remember { MacroRepository.defaultQuickLaunchApps() }

    var canDrawOverlays by remember { mutableStateOf(Settings.canDrawOverlays(context)) }
    var isAccessibilityReady by remember { mutableStateOf(isAccessibilityServiceEnabled(context)) }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { _ ->
        launchOverlayAndChrome(
            context = context,
            canDrawOverlays = Settings.canDrawOverlays(context),
            isAccessibilityReady = isAccessibilityServiceEnabled(context),
            targetUrl = overlayState.targetUrl,
            onMessage = onMessage
        )
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                canDrawOverlays = Settings.canDrawOverlays(context)
                isAccessibilityReady = isAccessibilityServiceEnabled(context)
                OverlayBotEngine.setAccessibilityEnabled(isAccessibilityReady)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .statusBarsPadding(),
        contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 52.dp, bottom = 84.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                tonalElevation = 2.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Layers,
                            contentDescription = null,
                            tint = MdrkViolet,
                            modifier = Modifier.size(20.dp)
                        )
                        Column {
                            Text(
                                text = "F20 BOT • Superposition Chrome",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Sous « Tous les réseaux » -> Commencer -> Lien check vert -> Suivre -> Suivi(e) -> Relance Chrome",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    PermissionStatusCard(
                        title = "1. Superposition (par-dessus les applis)",
                        subtitle = "Affiche le contrôle F20 BOT sur Chrome, TikTok, Instagram et Telegram",
                        granted = canDrawOverlays,
                        buttonLabel = if (canDrawOverlays) "Activé" else "Autoriser",
                        icon = Icons.Rounded.Layers,
                        testTag = "btn_perm_overlay",
                        onClick = {
                            val intent = Intent(
                                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                Uri.parse("package:${context.packageName}")
                            )
                            runCatching { context.startActivity(intent) }
                        }
                    )

                    PermissionStatusCard(
                        title = "2. Service d'accessibilité F20 BOT",
                        subtitle = "Auto-clic Commencer, lien sous check vert, Suivre -> Suivi(e), retour & relance Chrome",
                        granted = isAccessibilityReady,
                        buttonLabel = if (isAccessibilityReady) "Activé" else "Activer",
                        icon = Icons.Rounded.AccessibilityNew,
                        testTag = "btn_perm_accessibility",
                        onClick = {
                            val intent = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
                            runCatching { context.startActivity(intent) }
                        }
                    )
                }
            }
        }

        item {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Choix Site, Réseau & Cadence (60m / 60+ tâches)",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        FilterChip(
                            selected = overlayState.platform == MacroPlatformPreset.TURBO_ABONNES,
                            onClick = {
                                OverlayBotEngine.applyMacroRule(
                                    com.example.data.MacroRepository.macroInstagramTurboRule()
                                )
                            },
                            label = { Text("TurboAbonnes") },
                            modifier = Modifier.testTag("chip_overlay_turbo")
                        )
                        FilterChip(
                            selected = overlayState.platform == MacroPlatformPreset.PR_SOCIAL,
                            onClick = {
                                OverlayBotEngine.applyMacroRule(
                                    com.example.data.MacroRepository.macroInstaPrRule()
                                )
                            },
                            label = { Text("pr.social/tasks") },
                            modifier = Modifier.testTag("chip_overlay_prsocial")
                        )
                    }

                    Text(
                        text = "Filtre sous « Tous les réseaux »",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        NetworkFilter.entries.forEach { filter ->
                            FilterChip(
                                selected = overlayState.networkFilter == filter,
                                onClick = { OverlayBotEngine.setNetworkFilter(filter) },
                                label = { Text(filter.label) }
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                            Text(
                                text = "Relancer le lien à chaque retour Chrome",
                                style = MaterialTheme.typography.bodyMedium
                            )
                            Text(
                                text = "Recharge ${overlayState.targetUrl} après chaque vérification",
                                fontFamily = JetBrainsMonoFontFamily,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = overlayState.relaunchLinkOnReturn,
                            onCheckedChange = { OverlayBotEngine.setRelaunchLinkOnReturn(it) }
                        )
                    }

                    Text(
                        text = "Délai clic tâche (${overlayState.taskClickDelayMs / 1000f}s) • Retour (${overlayState.returnDelayMs / 1000f}s)",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(350 to "0,35s", 500 to "0,5s", 800 to "0,8s", 1500 to "1,5s").forEach { (ms, label) ->
                            FilterChip(
                                selected = overlayState.taskClickDelayMs == ms,
                                onClick = {
                                    OverlayBotEngine.configureTimings(
                                        platform = overlayState.platform,
                                        targetUrl = overlayState.targetUrl,
                                        taskClickDelayMs = ms,
                                        returnDelayMs = overlayState.returnDelayMs
                                    )
                                },
                                label = { Text(label) }
                            )
                        }
                    }
                }
            }
        }

        // Quick launch apps & Split + Capture
        item {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Applis, Split 2 Interfaces & Capture",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        quickApps.forEach { app ->
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = Color(app.accentHex).copy(alpha = 0.14f),
                                border = BorderStroke(1.dp, Color(app.accentHex).copy(alpha = 0.45f)),
                                modifier = Modifier.clickable { onLaunchApp(app) }
                            ) {
                                Text(
                                    text = app.name,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                                )
                            }
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilledTonalButton(
                            onClick = { onLaunchSplitPair(quickApps[0], quickApps[1]) },
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.Splitscreen, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(5.dp))
                            Text("Split Chrome+TikTok", maxLines = 1)
                        }
                        OutlinedButton(
                            onClick = onOpenTools,
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Icon(Icons.Rounded.CameraAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(5.dp))
                            Text("Captures / Fichiers")
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilledTonalButton(
                            onClick = onLaunchTikTokDesktop,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("overlay_launch_tiktok_desktop")
                        ) {
                            Icon(Icons.Rounded.Computer, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(5.dp))
                            Text("TikTok Web Ordi", maxLines = 1)
                        }
                        Button(
                            onClick = onSendToAppUpdate,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("overlay_send_app_update")
                        ) {
                            Icon(Icons.Rounded.SystemUpdate, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(5.dp))
                            Text("MAJ d'appli", maxLines = 1)
                        }
                    }
                }
            }
        }

        item {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    val remMin = OverlayBotEngine.remainingSessionMinutes()
                    val avgText = overlayState.avgTaskDurationSec?.let { String.format(Locale.US, "%.0fs/tâche", it) } ?: "30-50s/tâche"
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Session 60m (${remMin}m rest.)",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = String.format(
                                Locale.US,
                                "Faites: %d • Validées: %d/%d • %s",
                                overlayState.completedCount,
                                overlayState.verifiedCount,
                                overlayState.targetTasksGoal,
                                avgText
                            ),
                            fontFamily = JetBrainsMonoFontFamily,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }

                    Text(
                        text = overlayState.statusMessage,
                        fontFamily = JetBrainsMonoFontFamily,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Text(
                        text = "Dernière validée : ${overlayState.lastValidatedLabel}",
                        fontFamily = JetBrainsMonoFontFamily,
                        style = MaterialTheme.typography.labelSmall,
                        color = MdrkEmerald
                    )

                    Button(
                        onClick = {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                            ) {
                                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            } else {
                                launchOverlayAndChrome(
                                    context = context,
                                    canDrawOverlays = Settings.canDrawOverlays(context),
                                    isAccessibilityReady = isAccessibilityServiceEnabled(context),
                                    targetUrl = overlayState.targetUrl,
                                    onMessage = onMessage
                                )
                            }
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("btn_launch_chrome_overlay")
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Ouvrir Chrome + F20 Superposition", fontWeight = FontWeight.Bold)
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilledTonalButton(
                            onClick = {
                                if (!Settings.canDrawOverlays(context)) {
                                    onMessage("Autorisez d'abord la superposition")
                                    return@FilledTonalButton
                                }
                                MacroOverlayService.start(context)
                                if (overlayState.runStatus == BotRunStatus.ACTIVE) {
                                    OverlayBotEngine.requestPause()
                                } else {
                                    OverlayBotEngine.requestStart()
                                }
                            },
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(if (overlayState.runStatus == BotRunStatus.ACTIVE) "Pause Bot" else "Start Bot")
                        }

                        OutlinedButton(
                            onClick = {
                                OverlayBotEngine.requestStop()
                                MacroOverlayService.stop(context)
                            },
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.Stop, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Fermer Overlay")
                        }
                    }

                    FilledTonalButton(
                        onClick = {
                            if (!Settings.canDrawOverlays(context)) {
                                onMessage("Autorisez d'abord la superposition pour le mode arrière-plan")
                                val intent = Intent(
                                    Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                    Uri.parse("package:${context.packageName}")
                                )
                                runCatching { context.startActivity(intent) }
                                return@FilledTonalButton
                            }
                            MacroOverlayService.start(context)
                            if (overlayState.runStatus != BotRunStatus.ACTIVE) {
                                OverlayBotEngine.requestStart()
                            }
                            (context as? Activity)?.moveTaskToBack(true)
                        },
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("btn_background_overlay_mode")
                    ) {
                        Icon(Icons.Rounded.Layers, contentDescription = null, modifier = Modifier.size(17.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Passer en arrière-plan (Bot superposé)", fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}

@Composable
private fun PermissionStatusCard(
    title: String,
    subtitle: String,
    granted: Boolean,
    buttonLabel: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    testTag: String,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
        border = BorderStroke(
            1.dp,
            if (granted) MdrkEmerald.copy(alpha = 0.5f) else MaterialTheme.colorScheme.outline
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = if (granted) Icons.Rounded.CheckCircle else icon,
                contentDescription = null,
                tint = if (granted) MdrkEmerald else Color(0xFFF59E0B),
                modifier = Modifier.size(20.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall)
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            FilledTonalButton(
                onClick = onClick,
                enabled = !granted,
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                modifier = Modifier.testTag(testTag)
            ) {
                if (!granted) {
                    Icon(Icons.Rounded.WarningAmber, contentDescription = null, modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(4.dp))
                }
                Text(buttonLabel, style = MaterialTheme.typography.labelMedium)
            }
        }
    }
}

private fun launchOverlayAndChrome(
    context: Context,
    canDrawOverlays: Boolean,
    isAccessibilityReady: Boolean,
    targetUrl: String,
    onMessage: (String) -> Unit
) {
    if (!canDrawOverlays) {
        onMessage("Activez d'abord « Afficher par-dessus les applications »")
        val intent = Intent(
            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
            Uri.parse("package:${context.packageName}")
        )
        runCatching { context.startActivity(intent) }
        return
    }

    MacroOverlayService.start(context)
    if (isAccessibilityReady) {
        OverlayBotEngine.requestStart()
    } else {
        onMessage("Overlay F20 affiché • Activez l'accessibilité pour l'auto-clic")
    }

    if (!OverlayBotEngine.launchChromeWithTaskUrl(context, targetUrl)) {
        onMessage("Impossible d'ouvrir Chrome")
    }
}

fun isAccessibilityServiceEnabled(context: Context): Boolean {
    if (MacroAccessibilityService.isServiceConnected) return true
    val am = context.getSystemService(Context.ACCESSIBILITY_SERVICE) as? AccessibilityManager ?: return false
    val enabledServices = am.getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK)
    val expectedId = "${context.packageName}/${MacroAccessibilityService::class.java.name}"
    val expectedShort = "${context.packageName}/.overlay.MacroAccessibilityService"
    return enabledServices.any { info ->
        val id = info.id
        id == expectedId || id == expectedShort || id.contains("MacroAccessibilityService")
    }
}
