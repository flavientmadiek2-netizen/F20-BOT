package com.example.ui.screens

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.DragIndicator
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.OpenInFull
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Splitscreen
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.AccountProfile
import com.example.data.AppSettings
import com.example.data.BotRunStatus
import com.example.data.BotWorkerState
import com.example.data.CapturedArtifact
import com.example.data.MacroRule
import com.example.data.WorkspacePage
import com.example.overlay.OverlayBotState
import com.example.ui.MdrkBotViewModel
import com.example.ui.components.ChromeOverlayPanel
import com.example.ui.components.F20ToolsSheet
import com.example.ui.components.QuickMacroConfigSheet
import com.example.ui.components.RetainedWebViewPool
import com.example.ui.components.WebViewBrowserPane
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.MdrkEmerald
import com.example.ui.theme.MdrkViolet
import java.util.Locale

@Composable
fun WorkspaceScreen(
    viewModel: MdrkBotViewModel,
    workers: List<BotWorkerState>,
    overlayState: OverlayBotState,
    settings: AppSettings,
    rules: List<MacroRule>,
    profiles: List<AccountProfile>,
    artifacts: List<CapturedArtifact>,
    webViewPool: RetainedWebViewPool,
    onSendToAppUpdate: () -> Unit,
    modifier: Modifier = Modifier
) {
    var configSlotIndex by remember { mutableStateOf<Int?>(null) }
    var useChromeOverlayMode by rememberSaveable { mutableStateOf(false) }
    var showToolsSheet by remember { mutableStateOf(false) }
    var topDockMinimized by rememberSaveable { mutableStateOf(false) }

    val activePage by viewModel.activeWorkspacePage.collectAsStateWithLifecycle()
    val secondaryPage by viewModel.secondaryWorkspacePage.collectAsStateWithLifecycle()

    val taskWorkers = workers.filter { it.workspacePage.isTaskSource }
    val totalSessionUsd = taskWorkers.sumOf { it.sessionEarningsUsd }
    val anyActive = taskWorkers.any { it.status == BotRunStatus.ACTIVE }

    val primaryWorker = workers.getOrNull(activePage.pageIndex) ?: workers.firstOrNull()
    val secondaryWorker = workers.getOrNull(secondaryPage.pageIndex)
        ?.takeIf { it.slotIndex != primaryWorker?.slotIndex }
        ?: workers.firstOrNull { it.slotIndex != primaryWorker?.slotIndex }

    val density = LocalDensity.current
    val statusBarTopPx = WindowInsets.statusBars.getTop(density).toFloat() + with(density) { 2.dp.toPx() }
    val initialDockXPx = with(density) { 6.dp.toPx() }
    var dockOffsetX by remember { mutableFloatStateOf(initialDockXPx) }
    var dockOffsetY by remember { mutableFloatStateOf(statusBarTopPx) }
    var dockWidthPx by remember { mutableFloatStateOf(0f) }
    var dockHeightPx by remember { mutableFloatStateOf(0f) }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val containerWidthPx = constraints.maxWidth
        val containerHeightPx = constraints.maxHeight
        val latestContainerW by rememberUpdatedState(containerWidthPx)
        val latestContainerH by rememberUpdatedState(containerHeightPx)
        val latestDockW by rememberUpdatedState(dockWidthPx)
        val latestDockH by rememberUpdatedState(dockHeightPx)
        val latestMinY by rememberUpdatedState(statusBarTopPx)

        LaunchedEffect(containerWidthPx, containerHeightPx, dockWidthPx, dockHeightPx, statusBarTopPx) {
            if (containerWidthPx > 0 && dockWidthPx > 0f) {
                val maxX = (containerWidthPx - dockWidthPx).coerceAtLeast(0f)
                dockOffsetX = dockOffsetX.coerceIn(0f, maxX)
            }
            if (containerHeightPx > 0 && dockHeightPx > 0f) {
                val maxY = (containerHeightPx - dockHeightPx).coerceAtLeast(statusBarTopPx)
                dockOffsetY = dockOffsetY.coerceIn(statusBarTopPx, maxY)
            }
        }
        if (useChromeOverlayMode) {
            ChromeOverlayPanel(
                overlayState = overlayState,
                onLaunchApp = { viewModel.launchQuickApp(it) },
                onLaunchTikTokDesktop = {
                    useChromeOverlayMode = false
                    viewModel.launchTikTokDesktopWeb()
                },
                onSendToAppUpdate = onSendToAppUpdate,
                onLaunchSplitPair = { a, b -> viewModel.launchSplitPair(a, b) },
                onOpenTools = { showToolsSheet = true },
                onMessage = viewModel::emitSnackbar,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            if (settings.isSplitScreen && primaryWorker != null && secondaryWorker != null) {
                Column(modifier = Modifier.fillMaxSize()) {
                    Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                        PaneWrapper(
                            slotIndex = primaryWorker.slotIndex,
                            worker = primaryWorker,
                            allWorkers = workers,
                            viewModel = viewModel,
                            rules = rules,
                            profiles = profiles,
                            webViewPool = webViewPool,
                            compactMode = true,
                            isTopPane = true,
                            onOpenConfig = { slot -> configSlotIndex = slot },
                            onSendToAppUpdate = onSendToAppUpdate
                        )
                    }
                    HorizontalDivider(
                        thickness = 2.dp,
                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)
                    )
                    Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                        PaneWrapper(
                            slotIndex = secondaryWorker.slotIndex,
                            worker = secondaryWorker,
                            allWorkers = workers,
                            viewModel = viewModel,
                            rules = rules,
                            profiles = profiles,
                            webViewPool = webViewPool,
                            compactMode = true,
                            isTopPane = false,
                            onOpenConfig = { slot -> configSlotIndex = slot },
                            onSendToAppUpdate = onSendToAppUpdate
                        )
                    }
                }
            } else if (primaryWorker != null) {
                Box(modifier = Modifier.fillMaxSize()) {
                    PaneWrapper(
                        slotIndex = primaryWorker.slotIndex,
                        worker = primaryWorker,
                        allWorkers = workers,
                        viewModel = viewModel,
                        rules = rules,
                        profiles = profiles,
                        webViewPool = webViewPool,
                        compactMode = false,
                        isTopPane = true,
                        onOpenConfig = { slot -> configSlotIndex = slot },
                        onSendToAppUpdate = onSendToAppUpdate
                    )
                }
            }
        }

        // Compact, Reducible & Freely Draggable Top Dock + 4-Page Switcher
        Box(
            modifier = Modifier
                .align(Alignment.TopStart)
                .graphicsLayer {
                    val maxX = if (containerWidthPx > 0 && dockWidthPx > 0f) {
                        (containerWidthPx - dockWidthPx).coerceAtLeast(0f)
                    } else Float.MAX_VALUE
                    val maxY = if (containerHeightPx > 0 && dockHeightPx > 0f) {
                        (containerHeightPx - dockHeightPx).coerceAtLeast(statusBarTopPx)
                    } else Float.MAX_VALUE
                    translationX = dockOffsetX.coerceIn(0f, maxX)
                    translationY = dockOffsetY.coerceIn(statusBarTopPx, maxY)
                }
                .onSizeChanged {
                    dockWidthPx = it.width.toFloat()
                    dockHeightPx = it.height.toFloat()
                }
                .pointerInput(Unit) {
                    detectDragGestures { change, dragAmount ->
                        change.consume()
                        val maxX = if (latestContainerW > 0 && latestDockW > 0f) {
                            (latestContainerW - latestDockW).coerceAtLeast(0f)
                        } else Float.MAX_VALUE
                        val maxY = if (latestContainerH > 0 && latestDockH > 0f) {
                            (latestContainerH - latestDockH).coerceAtLeast(latestMinY)
                        } else Float.MAX_VALUE
                        dockOffsetX = (dockOffsetX + dragAmount.x).coerceIn(0f, maxX)
                        dockOffsetY = (dockOffsetY + dragAmount.y).coerceIn(latestMinY, maxY)
                    }
                }
        ) {
            if (topDockMinimized) {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.80f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)),
                    shadowElevation = 4.dp,
                    modifier = Modifier
                        .animateContentSize(animationSpec = spring(stiffness = Spring.StiffnessMedium))
                        .testTag("workspace_top_dock_mini")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DragIndicator,
                            contentDescription = "Déplacer barre du haut",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.78f),
                            modifier = Modifier.size(13.dp)
                        )
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = null,
                            tint = MdrkViolet,
                            modifier = Modifier.size(13.dp)
                        )
                        if (anyActive) {
                            Box(
                                modifier = Modifier
                                    .size(6.dp)
                                    .clip(CircleShape)
                                    .background(MdrkEmerald)
                            )
                        }
                        Text(
                            text = if (useChromeOverlayMode) "Overlay" else activePage.shortLabel,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            softWrap = false
                        )
                        if (!useChromeOverlayMode) {
                            Box(
                                modifier = Modifier
                                    .size(22.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (anyActive) MaterialTheme.colorScheme.errorContainer
                                        else MaterialTheme.colorScheme.primary
                                    )
                                    .clickable {
                                        if (anyActive) viewModel.stopAllBots() else viewModel.startAllBots()
                                    }
                                    .testTag("global_start_stop_btn"),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = if (anyActive) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
                                    contentDescription = if (anyActive) "Tout arrêter" else "Tout démarrer",
                                    tint = if (anyActive) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onPrimary,
                                    modifier = Modifier.size(13.dp)
                                )
                            }
                        }
                        Box(
                            modifier = Modifier
                                .size(22.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.8f))
                                .clickable { topDockMinimized = false }
                                .testTag("workspace_top_dock_expand"),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.OpenInFull,
                                contentDescription = "Agrandir barre du haut",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(12.dp)
                            )
                        }
                    }
                }
            } else {
                Column(
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                    modifier = Modifier
                        .widthIn(max = 560.dp)
                        .fillMaxWidth()
                        .padding(horizontal = 6.dp)
                        .animateContentSize(animationSpec = spring(stiffness = Spring.StiffnessMedium))
                ) {
                    Surface(
                        shape = RoundedCornerShape(13.dp),
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.58f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.42f)),
                        shadowElevation = 3.dp,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 6.dp, vertical = 3.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.DragIndicator,
                                    contentDescription = "Déplacer barre du haut",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f),
                                    modifier = Modifier.size(13.dp)
                                )
                                Icon(
                                    imageVector = Icons.Rounded.AutoAwesome,
                                    contentDescription = null,
                                    tint = MdrkViolet,
                                    modifier = Modifier.size(14.dp)
                                )
                                Column {
                                    Text(
                                        text = "F20",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1
                                    )
                                    Text(
                                        text = if (useChromeOverlayMode) {
                                            "Overlay • ${overlayState.verifiedCount}/${overlayState.targetTasksGoal}"
                                        } else {
                                            String.format(
                                                Locale.US,
                                                "%s • +$%.3f",
                                                if (settings.isSplitScreen) "x2" else activePage.shortLabel,
                                                totalSessionUsd
                                            )
                                        },
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontSize = 8.5.sp,
                                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.82f),
                                        maxLines = 1
                                    )
                                }
                            }

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.85f),
                                    modifier = Modifier
                                        .clickable { onSendToAppUpdate() }
                                        .testTag("workspace_top_app_update_btn")
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 4.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.SystemUpdate,
                                            contentDescription = "Synchroniser et télécharger MAJ d'appli",
                                            modifier = Modifier.size(12.dp),
                                            tint = MaterialTheme.colorScheme.onSecondaryContainer
                                        )
                                        Spacer(Modifier.width(2.dp))
                                        Text(
                                            text = "MAJ",
                                            fontSize = 9.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                    }
                                }

                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f),
                                    modifier = Modifier
                                        .clickable { showToolsSheet = true }
                                        .testTag("btn_open_f20_tools")
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 4.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Build,
                                            contentDescription = "Outils Applis & Captures",
                                            modifier = Modifier.size(12.dp),
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Spacer(Modifier.width(2.dp))
                                        Text(
                                            text = "Outils",
                                            fontSize = 9.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                    }
                                }

                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = if (useChromeOverlayMode || overlayState.isOverlayVisible) {
                                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.85f)
                                    } else {
                                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f)
                                    },
                                    border = if (useChromeOverlayMode || overlayState.isOverlayVisible) {
                                        BorderStroke(1.dp, MaterialTheme.colorScheme.primary)
                                    } else null,
                                    modifier = Modifier
                                        .clickable { useChromeOverlayMode = !useChromeOverlayMode }
                                        .testTag("mode_chrome_overlay")
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 4.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Layers,
                                            contentDescription = "Superposition Chrome",
                                            modifier = Modifier.size(12.dp),
                                            tint = if (useChromeOverlayMode || overlayState.isOverlayVisible) {
                                                MaterialTheme.colorScheme.onPrimaryContainer
                                            } else {
                                                MaterialTheme.colorScheme.onSurfaceVariant
                                            }
                                        )
                                        Spacer(Modifier.width(2.dp))
                                        Text(
                                            text = "Chrome",
                                            fontSize = 9.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                    }
                                }

                                if (!useChromeOverlayMode) {
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = if (settings.isSplitScreen) {
                                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.85f)
                                        } else {
                                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f)
                                        },
                                        border = if (settings.isSplitScreen) {
                                            BorderStroke(1.dp, MaterialTheme.colorScheme.primary)
                                        } else null,
                                        modifier = Modifier
                                            .clickable { viewModel.toggleSplitScreen(!settings.isSplitScreen) }
                                            .testTag("toggle_split_screen_btn")
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 4.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Splitscreen,
                                                contentDescription = "Mode Split Multi-Compte",
                                                modifier = Modifier.size(12.dp),
                                                tint = if (settings.isSplitScreen) {
                                                    MaterialTheme.colorScheme.onPrimaryContainer
                                                } else {
                                                    MaterialTheme.colorScheme.onSurfaceVariant
                                                }
                                            )
                                            Spacer(Modifier.width(2.dp))
                                            Text(
                                                text = if (settings.isSplitScreen) "x2" else "Split",
                                                fontSize = 9.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1,
                                                softWrap = false
                                            )
                                        }
                                    }

                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = if (anyActive) {
                                            MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.90f)
                                        } else {
                                            MaterialTheme.colorScheme.primary.copy(alpha = 0.90f)
                                        },
                                        modifier = Modifier
                                            .clickable {
                                                if (anyActive) viewModel.stopAllBots() else viewModel.startAllBots()
                                            }
                                            .testTag("global_start_stop_btn")
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 4.dp)
                                        ) {
                                            Icon(
                                                imageVector = if (anyActive) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
                                                contentDescription = if (anyActive) "Tout arrêter" else "Tout démarrer",
                                                tint = if (anyActive) {
                                                    MaterialTheme.colorScheme.onErrorContainer
                                                } else {
                                                    MaterialTheme.colorScheme.onPrimary
                                                },
                                                modifier = Modifier.size(12.dp)
                                            )
                                            Spacer(Modifier.width(2.dp))
                                            Text(
                                                text = if (anyActive) "Stop" else "Lancer",
                                                fontSize = 9.sp,
                                                fontWeight = FontWeight.Bold,
                                                maxLines = 1,
                                                softWrap = false,
                                                color = if (anyActive) {
                                                    MaterialTheme.colorScheme.onErrorContainer
                                                } else {
                                                    MaterialTheme.colorScheme.onPrimary
                                                }
                                            )
                                        }
                                    }
                                }

                                Box(
                                    modifier = Modifier
                                        .size(22.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.78f))
                                        .clickable { topDockMinimized = true }
                                        .testTag("workspace_top_dock_minimize"),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Remove,
                                        contentDescription = "Réduire barre du haut",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(13.dp)
                                    )
                                }
                            }
                        }
                    }

                    if (!useChromeOverlayMode) {
                        WorkspaceFourPageSwitcherBar(
                            activePage = activePage,
                            secondaryPage = if (settings.isSplitScreen) secondaryPage else null,
                            workers = workers,
                            settings = settings,
                            onSelectPage = { page -> viewModel.selectWorkspacePage(page) },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        }
    }

    if (showToolsSheet) {
        F20ToolsSheet(
            artifacts = artifacts,
            isInAppSplit = settings.isSplitScreen,
            onToggleInAppSplit = { viewModel.toggleSplitScreen(it) },
            onLaunchApp = { viewModel.launchQuickApp(it) },
            onLaunchTikTokDesktop = {
                useChromeOverlayMode = false
                viewModel.launchTikTokDesktopWeb()
            },
            onSendToAppUpdate = onSendToAppUpdate,
            onLaunchSplitPair = { a, b -> viewModel.launchSplitPair(a, b) },
            onTakeScreenshot = { viewModel.captureWorkspaceScreenshot(activePage.pageIndex) },
            onPickedFile = { title, uri, isImg -> viewModel.addPickedArtifact(title, uri, isImg) },
            onDeleteArtifact = { viewModel.removeArtifact(it) },
            onDismiss = { showToolsSheet = false }
        )
    }

    val activeConfigSlot = configSlotIndex
    val activeWorker = activeConfigSlot?.let { workers.getOrNull(it) }
    if (activeConfigSlot != null && activeWorker != null) {
        QuickMacroConfigSheet(
            worker = activeWorker,
            rules = rules,
            onDismiss = { configSlotIndex = null },
            onApply = { macroId, linkDelay, verifyDelay, autoFollow, autoVerify, autoSkip, jitter ->
                viewModel.applyQuickConfig(
                    slotIndex = activeConfigSlot,
                    macroId = macroId,
                    linkDelaySeconds = linkDelay,
                    verifyDelaySeconds = verifyDelay,
                    autoFollowInTarget = autoFollow,
                    autoVerify = autoVerify,
                    autoSkipBroken = autoSkip,
                    humanJitter = jitter
                )
            }
        )
    }
}

@Composable
private fun WorkspaceFourPageSwitcherBar(
    activePage: WorkspacePage,
    secondaryPage: WorkspacePage?,
    workers: List<BotWorkerState>,
    settings: AppSettings,
    onSelectPage: (WorkspacePage) -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.62f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 3.dp, vertical = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(3.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            WorkspacePage.entries.forEach { page ->
                val isPrimary = activePage == page
                val isSecondary = secondaryPage == page
                val pageWorker = workers.getOrNull(page.pageIndex)
                val isPageRunning = pageWorker?.status == BotRunStatus.ACTIVE ||
                    workers.any { it.activeTargetPage == page && it.status == BotRunStatus.ACTIVE }
                val isDesktop = pageWorker?.isDesktopMode ?: settings.isDesktopFor(page)

                val chipBg = when {
                    isPrimary -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.92f)
                    isSecondary -> MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.78f)
                    else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.56f)
                }
                val chipTextColor = when {
                    isPrimary -> MaterialTheme.colorScheme.onPrimaryContainer
                    isSecondary -> MaterialTheme.colorScheme.onSecondaryContainer
                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                }
                val border = when {
                    isPrimary -> BorderStroke(1.dp, MaterialTheme.colorScheme.primary)
                    isSecondary -> BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.65f))
                    else -> null
                }

                Surface(
                    shape = RoundedCornerShape(7.dp),
                    color = chipBg,
                    border = border,
                    modifier = Modifier
                        .weight(1f)
                        .clickable { onSelectPage(page) }
                        .testTag("workspace_page_tab_${page.name.lowercase()}")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 4.dp, vertical = 3.5.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (isPageRunning) {
                            Box(
                                modifier = Modifier
                                    .size(5.dp)
                                    .clip(CircleShape)
                                    .background(MdrkEmerald)
                            )
                            Spacer(Modifier.width(3.dp))
                        }
                        Text(
                            text = page.shortLabel,
                            fontSize = 10.sp,
                            fontWeight = if (isPrimary) FontWeight.Bold else FontWeight.SemiBold,
                            color = chipTextColor,
                            maxLines = 1,
                            softWrap = false
                        )
                        Spacer(Modifier.width(2.dp))
                        Text(
                            text = if (isDesktop) "Web" else "Mob",
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 7.5.sp,
                            fontWeight = FontWeight.Medium,
                            color = chipTextColor.copy(alpha = 0.75f),
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PaneWrapper(
    slotIndex: Int,
    worker: BotWorkerState,
    allWorkers: List<BotWorkerState>,
    viewModel: MdrkBotViewModel,
    rules: List<MacroRule>,
    profiles: List<AccountProfile>,
    webViewPool: RetainedWebViewPool,
    compactMode: Boolean,
    isTopPane: Boolean,
    onOpenConfig: (Int) -> Unit,
    onSendToAppUpdate: () -> Unit
) {
    val originSlot = worker.pendingReturnOriginSlot
    val hudWorker = if (worker.workspacePage.isTaskSource) {
        worker
    } else {
        originSlot?.let { allWorkers.getOrNull(it) }
    }
    val hudSlot = hudWorker?.slotIndex ?: slotIndex
    val pendingReturnLabel = originSlot?.let { WorkspacePage.fromPageIndex(it).shortLabel }

    WebViewBrowserPane(
        worker = worker,
        hudWorker = hudWorker,
        pendingReturnLabel = pendingReturnLabel,
        rules = rules,
        profiles = profiles,
        compactMode = compactMode,
        isTopPane = isTopPane,
        webViewPool = webViewPool,
        onRegisterMainWebView = { viewModel.registerMainWebView(slotIndex, it) },
        onPopupTargetIntercepted = { viewModel.onPopupTargetIntercepted(slotIndex, it) },
        onNavigationUpdate = { url, title, loading, canBack, canFwd ->
            viewModel.updateNavigationState(slotIndex, url, title, loading, canBack, canFwd)
        },
        onLoadUrl = { viewModel.loadUrl(slotIndex, it) },
        onGoBack = { viewModel.goBack(slotIndex) },
        onReload = { viewModel.reload(slotIndex) },
        onSelectPreset = { viewModel.applyPresetAndLoad(slotIndex, it) },
        onSelectProfile = { viewModel.switchPaneToProfile(slotIndex, it) },
        onSnapshotCookies = { viewModel.snapshotCurrentCookiesToProfile(slotIndex) },
        onToggleMinimizeHud = { viewModel.toggleWidgetMinimized(hudSlot) },
        onCycleDelayHud = { viewModel.cycleLinkDelay(hudSlot) },
        onScrollToTask = { viewModel.scrollToTask(hudSlot) },
        onOpenQuickConfig = { onOpenConfig(hudSlot) },
        onStopBot = { viewModel.stopBot(hudSlot) },
        onPlayOrPauseBot = {
            when (hudWorker?.status) {
                BotRunStatus.ACTIVE -> viewModel.pauseBot(hudSlot)
                BotRunStatus.PAUSED -> viewModel.resumeBot(hudSlot)
                else -> viewModel.startBot(hudSlot)
            }
        },
        onManualVerify = { viewModel.manualVerifyNow(hudSlot) },
        onToggleDesktopMode = { viewModel.toggleDesktopMode(slotIndex) },
        onLaunchTikTokDesktop = { viewModel.launchTikTokDesktopWeb() },
        onLaunchInstagramDesktop = { viewModel.launchInstagramDesktopWeb() },
        onSelectPage = { page -> viewModel.selectWorkspacePage(page) },
        onOpenPageUrl = { page, url ->
            viewModel.selectWorkspacePage(page)
            viewModel.loadUrl(page.pageIndex, url)
        },
        onReturnToOriginAndVerify = if (originSlot != null) {
            { viewModel.returnFromTargetPageAndVerify(slotIndex, triggerVerify = true) }
        } else null,
        onSendToAppUpdate = onSendToAppUpdate
    )
}
