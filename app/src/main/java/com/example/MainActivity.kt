package com.example

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Timeline
import androidx.compose.material.icons.outlined.Web
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Timeline
import androidx.compose.material.icons.rounded.Web
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.data.AppThemeMode
import com.example.data.AppUpdateState
import com.example.data.BotRunStatus
import com.example.data.FirestoreSyncRepository
import com.example.overlay.MacroOverlayService
import com.example.overlay.OverlayBotEngine
import com.example.ui.MdrkBotViewModel
import com.example.ui.auth.AuthScreen
import com.example.ui.auth.authStateFlow
import com.example.ui.auth.signOutGoogle
import com.example.ui.components.RetainedWebViewPool
import com.example.ui.navigation.AppRoute
import com.example.ui.screens.ActivityLogsScreen
import com.example.ui.screens.MacrosScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.WorkspaceScreen
import com.example.ui.theme.MdrkBotTheme
import com.example.ui.theme.MdrkEmerald
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

class MainActivity : ComponentActivity() {
    private var appViewModel: MdrkBotViewModel? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val auth = remember { Firebase.auth }
            val currentUser by auth.authStateFlow()
                .collectAsStateWithLifecycle(initialValue = auth.currentUser)
            val user = currentUser
            var skipAutoSignInAfterSignOut by rememberSaveable { mutableStateOf(false) }

            if (user == null) {
                appViewModel = null
                MdrkBotTheme(themeMode = AppThemeMode.DARK) {
                    AuthScreen(
                        onAuthSuccess = { skipAutoSignInAfterSignOut = false },
                        skipAutoSignIn = skipAutoSignInAfterSignOut
                    )
                }
            } else {
                val uid = user.uid
                key(uid) {
                    val viewModel: MdrkBotViewModel = viewModel(
                        key = uid,
                        factory = viewModelFactory {
                            initializer {
                                val app = checkNotNull(this[APPLICATION_KEY])
                                val db = FirebaseFirestore.getInstance(
                                    app.getString(R.string.firestore_database_id)
                                )
                                MdrkBotViewModel(app, FirestoreSyncRepository(db), uid)
                            }
                        }
                    )
                    appViewModel = viewModel
                    val settings by viewModel.settings.collectAsStateWithLifecycle()
                    val anyActive by viewModel.anyBotActive.collectAsStateWithLifecycle()

                    DisposableEffect(anyActive, settings.keepScreenAwake) {
                        if (anyActive && settings.keepScreenAwake) {
                            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                        } else {
                            window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                        }
                        onDispose {
                            window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                        }
                    }

                    MdrkBotTheme(themeMode = settings.themeMode) {
                        MdrkBotApp(
                            viewModel = viewModel,
                            userEmail = user.email.orEmpty(),
                            onSignOutRequested = {
                                skipAutoSignInAfterSignOut = true
                                appViewModel = null
                                viewModel.prepareForSignOut()
                            }
                        )
                    }
                }
            }
        }
    }

    override fun onStop() {
        super.onStop()
        val vm = appViewModel ?: return
        if (!isChangingConfigurations && android.provider.Settings.canDrawOverlays(this)) {
            val bgEnabled = vm.settings.value.keepOverlayInBackground
            val active = vm.anyBotActive.value ||
                OverlayBotEngine.state.value.runStatus == BotRunStatus.ACTIVE ||
                OverlayBotEngine.state.value.isOverlayVisible
            if (bgEnabled && active) {
                MacroOverlayService.start(this)
            }
        }
    }
}

private data class BottomNavItem(
    val route: AppRoute,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

@Composable
private fun MdrkBotApp(
    viewModel: MdrkBotViewModel,
    userEmail: String,
    onSignOutRequested: () -> Unit
) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = backStackEntry?.destination
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    val snackbarHostState = remember { SnackbarHostState() }
    val webViewPool = remember { RetainedWebViewPool() }

    DisposableEffect(Unit) {
        onDispose {
            webViewPool.destroyAll()
        }
    }

    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val activeBotCount by viewModel.activeBotCount.collectAsStateWithLifecycle()
    val rules by viewModel.macroRules.collectAsStateWithLifecycle()
    val profiles by viewModel.accountProfiles.collectAsStateWithLifecycle()
    val appUpdateState by viewModel.appUpdateState.collectAsStateWithLifecycle()
    val macroUpdateState by viewModel.macroUpdateState.collectAsStateWithLifecycle()
    val syncingMacroIds by viewModel.syncingMacroIds.collectAsStateWithLifecycle()
    val showUpdateDialog by viewModel.showUpdateDialog.collectAsStateWithLifecycle()

    val openExternalUrl: (String) -> Unit = { url ->
        val safeUrl = url.trim()
        val isSafeScheme = safeUrl.startsWith("https://", ignoreCase = true) ||
            safeUrl.startsWith("http://", ignoreCase = true) ||
            safeUrl.startsWith("market://", ignoreCase = true)
        if (isSafeScheme) {
            runCatching {
                val intent = Intent(Intent.ACTION_VIEW, Uri.parse(safeUrl)).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(intent)
            }.onFailure {
                viewModel.emitSnackbar("Aucune application trouvée pour ouvrir ce lien")
            }
        }
    }

    LaunchedEffect(Unit) {
        viewModel.externalUrlEvents.collect { url ->
            openExternalUrl(url)
        }
    }

    LaunchedEffect(Unit) {
        viewModel.snackbarEvents.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    val navItems = remember {
        listOf(
            BottomNavItem(
                route = AppRoute.Workspace,
                labelRes = R.string.nav_workspace,
                selectedIcon = Icons.Rounded.Web,
                unselectedIcon = Icons.Outlined.Web,
                testTag = "nav_workspace"
            ),
            BottomNavItem(
                route = AppRoute.Macros,
                labelRes = R.string.nav_macros,
                selectedIcon = Icons.Rounded.Bolt,
                unselectedIcon = Icons.Outlined.Bolt,
                testTag = "nav_macros"
            ),
            BottomNavItem(
                route = AppRoute.Activity,
                labelRes = R.string.nav_activity,
                selectedIcon = Icons.Rounded.Timeline,
                unselectedIcon = Icons.Outlined.Timeline,
                testTag = "nav_activity"
            ),
            BottomNavItem(
                route = AppRoute.Settings,
                labelRes = R.string.nav_settings,
                selectedIcon = Icons.Rounded.Settings,
                unselectedIcon = Icons.Outlined.Settings,
                testTag = "nav_settings"
            )
        )
    }

    val navigateToTab: (AppRoute) -> Unit = { route ->
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    var focusAppUpdateTrigger by remember { mutableIntStateOf(0) }
    val sendToAppUpdate: () -> Unit = {
        viewModel.checkForAppUpdate(userInitiated = true)
        focusAppUpdateTrigger++
        navigateToTab(AppRoute.Settings)
    }

    val isWideScreen = LocalConfiguration.current.screenWidthDp >= 600

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = {
            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier
                    .navigationBarsPadding()
                    .padding(bottom = if (!isWideScreen) 104.dp else 8.dp)
            )
        }
    ) { innerPadding ->
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            if (isWideScreen) {
                NavigationRail {
                    navItems.forEach { item ->
                        val selected = currentDestination?.hasRoute(item.route::class) == true
                        NavigationRailItem(
                            selected = selected,
                            onClick = { navigateToTab(item.route) },
                            icon = {
                                Icon(
                                    imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                    contentDescription = stringResource(item.labelRes)
                                )
                            },
                            label = { Text(stringResource(item.labelRes), maxLines = 1) },
                            modifier = Modifier.testTag(item.testTag)
                        )
                    }
                }
            }

            Box(modifier = Modifier.weight(1f).fillMaxSize()) {
                NavHost(
                    navController = navController,
                    startDestination = AppRoute.Workspace,
                    enterTransition = { fadeIn(animationSpec = tween(110)) },
                    exitTransition = { fadeOut(animationSpec = tween(80)) },
                    popEnterTransition = { fadeIn(animationSpec = tween(110)) },
                    popExitTransition = { fadeOut(animationSpec = tween(80)) }
                ) {
                        composable<AppRoute.Workspace> {
                            val workers by viewModel.workers.collectAsStateWithLifecycle()
                            val overlayState by viewModel.overlayState.collectAsStateWithLifecycle()
                            val artifacts by viewModel.capturedArtifacts.collectAsStateWithLifecycle()
                            WorkspaceScreen(
                                viewModel = viewModel,
                                workers = workers,
                                overlayState = overlayState,
                                settings = settings,
                                rules = rules,
                                profiles = profiles,
                                artifacts = artifacts,
                                webViewPool = webViewPool,
                                onSendToAppUpdate = sendToAppUpdate
                            )
                        }
                        composable<AppRoute.Macros> {
                            MacrosScreen(
                                rules = rules,
                                profiles = profiles,
                                isSplitScreen = settings.isSplitScreen,
                                macroUpdateState = macroUpdateState,
                                syncingMacroIds = syncingMacroIds,
                                onLoadRuleInSlot = { slot, rule ->
                                    viewModel.applyPresetAndLoad(slot, rule)
                                    navigateToTab(AppRoute.Workspace)
                                },
                                onSaveRule = viewModel::saveOrUpdateMacroRule,
                                onDeleteRule = viewModel::deleteMacroRule,
                                onUpdateAllMacros = viewModel::updateAllMacrosOnly,
                                onUpdateSingleMacro = viewModel::updateSingleMacroOnly,
                                onSwitchProfileInSlot = { slot, profile ->
                                    viewModel.switchPaneToProfile(slot, profile)
                                    navigateToTab(AppRoute.Workspace)
                                },
                                onSaveProfile = viewModel::saveAccountProfile
                            )
                        }
                        composable<AppRoute.Activity> {
                            val workers by viewModel.workers.collectAsStateWithLifecycle()
                            val logs by viewModel.logs.collectAsStateWithLifecycle()
                            val lifetimeStats by viewModel.lifetimeStats.collectAsStateWithLifecycle()
                            val validatedTasks by viewModel.validatedTasks.collectAsStateWithLifecycle()
                            ActivityLogsScreen(
                                workers = workers,
                                overlayState = OverlayBotEngine.state.collectAsStateWithLifecycle().value,
                                logs = logs,
                                validatedTasks = validatedTasks,
                                lifetimeStats = lifetimeStats,
                                onClearLogs = viewModel::clearLogs
                            )
                        }
                        composable<AppRoute.Settings> {
                            val cloudSyncState by viewModel.cloudSyncState.collectAsStateWithLifecycle()
                            SettingsScreen(
                                settings = settings,
                                userEmail = userEmail,
                                cloudSyncState = cloudSyncState,
                                appUpdateState = appUpdateState,
                                macroUpdateState = macroUpdateState,
                                macrosCount = rules.size,
                                focusAppUpdateTrigger = focusAppUpdateTrigger,
                                onLaunchTikTokDesktop = {
                                    viewModel.launchTikTokDesktopWeb()
                                    navigateToTab(AppRoute.Workspace)
                                },
                                onLaunchInstagramDesktop = {
                                    viewModel.launchInstagramDesktopWeb()
                                    navigateToTab(AppRoute.Workspace)
                                },
                                onSetPageDesktopMode = viewModel::setPageDesktopMode,
                                onSyncProfileOnly = viewModel::syncProfileOnly,
                                onUpdateAllMacrosOnly = viewModel::updateAllMacrosOnly,
                                onCheckForUpdate = { viewModel.checkForAppUpdate(userInitiated = true) },
                                onDownloadUpdate = viewModel::openAppUpdateDownload,
                                onSaveUserAppRelease = viewModel::saveAndSyncUserAppRelease,
                                onSignOut = {
                                    signOutGoogle(
                                        credentialManager = credentialManager,
                                        scope = scope,
                                        onBeforeSignOut = onSignOutRequested
                                    )
                                },
                                onUpdateSettings = viewModel::updateSettings,
                                onClearCookies = viewModel::clearAllWebCookies
                            )
                        }
                }

                val pendingUpdate = appUpdateState
                if (showUpdateDialog && pendingUpdate is AppUpdateState.UpdateAvailable) {
                    AlertDialog(
                        onDismissRequest = { viewModel.dismissUpdateDialog() },
                        title = {
                            Text("Mise à jour v${pendingUpdate.latestVersionName} disponible")
                        },
                        text = {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(
                                    text = "Version installée : v${pendingUpdate.installedVersionName} -> Nouvelle : v${pendingUpdate.latestVersionName}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = pendingUpdate.releaseNotes,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        },
                        confirmButton = {
                            Button(
                                onClick = {
                                    viewModel.openAppUpdateDownload(pendingUpdate.downloadUrl)
                                    if (!pendingUpdate.mandatory) {
                                        viewModel.dismissUpdateDialog()
                                    }
                                },
                                modifier = Modifier.testTag("dialog_download_update_btn")
                            ) {
                                Text("Télécharger & Installer")
                            }
                        },
                        dismissButton = if (!pendingUpdate.mandatory) {
                            {
                                TextButton(onClick = { viewModel.dismissUpdateDialog() }) {
                                    Text("Plus tard")
                                }
                            }
                        } else null
                    )
                }

                if (!isWideScreen) {
                    FloatingBottomChipBar(
                        navItems = navItems,
                        currentDestination = currentDestination,
                        activeBotCount = activeBotCount,
                        onSelect = navigateToTab,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
        }
    }
}

@Composable
private fun FloatingBottomChipBar(
    navItems: List<BottomNavItem>,
    currentDestination: androidx.navigation.NavDestination?,
    activeBotCount: Int,
    onSelect: (AppRoute) -> Unit,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    val navBottomPx = WindowInsets.navigationBars.getBottom(density).toFloat()
    val raisedBottomPx = with(density) { 68.dp.toPx() }
    val topSafePx = with(density) { 48.dp.toPx() }

    var isExpanded by rememberSaveable { mutableStateOf(true) }
    var isOnRightEdge by rememberSaveable { mutableStateOf(true) }
    var hasInitializedPos by remember { mutableStateOf(false) }
    var offsetX by remember { mutableFloatStateOf(0f) }
    var offsetY by remember { mutableFloatStateOf(0f) }
    var barWidthPx by remember { mutableFloatStateOf(0f) }
    var barHeightPx by remember { mutableFloatStateOf(0f) }

    val activeItem = navItems.firstOrNull { item ->
        currentDestination?.hasRoute(item.route::class) == true
    } ?: navItems.first()

    val capsuleShape = if (isOnRightEdge) {
        RoundedCornerShape(topStart = 24.dp, bottomStart = 24.dp, topEnd = 0.dp, bottomEnd = 0.dp)
    } else {
        RoundedCornerShape(topStart = 0.dp, bottomStart = 0.dp, topEnd = 24.dp, bottomEnd = 24.dp)
    }

    BoxWithConstraints(modifier = modifier) {
        val containerWidthPx = with(density) { maxWidth.toPx() }
        val containerHeightPx = with(density) { maxHeight.toPx() }

        val latestContainerW by rememberUpdatedState(containerWidthPx)
        val latestContainerH by rememberUpdatedState(containerHeightPx)
        val latestBarW by rememberUpdatedState(barWidthPx)
        val latestBarH by rememberUpdatedState(barHeightPx)

        LaunchedEffect(containerWidthPx, containerHeightPx, barWidthPx, barHeightPx, navBottomPx, isOnRightEdge) {
            if (containerWidthPx > 0f && containerHeightPx > 0f && barWidthPx > 0f && barHeightPx > 0f) {
                val maxX = (containerWidthPx - barWidthPx).coerceAtLeast(0f)
                val maxY = (containerHeightPx - navBottomPx - barHeightPx - with(density) { 8.dp.toPx() })
                    .coerceAtLeast(topSafePx)
                if (!hasInitializedPos) {
                    offsetX = if (isOnRightEdge) maxX else 0f
                    offsetY = (containerHeightPx - navBottomPx - barHeightPx - raisedBottomPx)
                        .coerceIn(topSafePx, maxY)
                    hasInitializedPos = true
                } else {
                    offsetX = if (isOnRightEdge) maxX else 0f
                    offsetY = offsetY.coerceIn(topSafePx, maxY)
                }
            }
        }

        Box(
            modifier = Modifier
                .graphicsLayer {
                    val maxX = if (containerWidthPx > 0f && barWidthPx > 0f) {
                        (containerWidthPx - barWidthPx).coerceAtLeast(0f)
                    } else Float.MAX_VALUE
                    val maxY = if (containerHeightPx > 0f && barHeightPx > 0f) {
                        (containerHeightPx - navBottomPx - barHeightPx - with(density) { 8.dp.toPx() })
                            .coerceAtLeast(topSafePx)
                    } else Float.MAX_VALUE
                    translationX = offsetX.coerceIn(0f, maxX)
                    translationY = offsetY.coerceIn(topSafePx, maxY)
                }
                .onSizeChanged { size ->
                    val newW = size.width.toFloat()
                    val newH = size.height.toFloat()
                    if (hasInitializedPos && containerWidthPx > 0f && newW > 0f) {
                        offsetX = if (isOnRightEdge) (containerWidthPx - newW).coerceAtLeast(0f) else 0f
                    }
                    barWidthPx = newW
                    barHeightPx = newH
                }
                .pointerInput(Unit) {
                    detectDragGestures(
                        onDragEnd = {
                            if (latestContainerW > 0f && latestBarW > 0f) {
                                val centerX = offsetX + latestBarW * 0.5f
                                val maxX = (latestContainerW - latestBarW).coerceAtLeast(0f)
                                val snapRight = centerX > latestContainerW * 0.5f
                                isOnRightEdge = snapRight
                                offsetX = if (snapRight) maxX else 0f
                            }
                        }
                    ) { change, dragAmount ->
                        change.consume()
                        val maxX = if (latestContainerW > 0f && latestBarW > 0f) {
                            (latestContainerW - latestBarW).coerceAtLeast(0f)
                        } else Float.MAX_VALUE
                        val maxY = if (latestContainerH > 0f && latestBarH > 0f) {
                            (latestContainerH - navBottomPx - latestBarH - with(density) { 8.dp.toPx() })
                                .coerceAtLeast(topSafePx)
                        } else Float.MAX_VALUE
                        offsetX = (offsetX + dragAmount.x).coerceIn(0f, maxX)
                        offsetY = (offsetY + dragAmount.y).coerceIn(topSafePx, maxY)
                    }
                }
        ) {
            Surface(
                shape = capsuleShape,
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.44f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.40f)),
                shadowElevation = 4.dp,
                modifier = Modifier
                    .wrapContentWidth()
                    .widthIn(max = 420.dp)
                    .animateContentSize(animationSpec = spring(stiffness = Spring.StiffnessMediumLow))
                    .testTag("floating_bottom_chip_bar")
            ) {
                if (isExpanded) {
                    val startPad = if (isOnRightEdge) 6.dp else 4.dp
                    val endPad = if (isOnRightEdge) 4.dp else 6.dp
                    Row(
                        modifier = Modifier.padding(start = startPad, end = endPad, top = 4.dp, bottom = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val collapseButton: @Composable () -> Unit = {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(28.dp)
                                    .clip(CircleShape)
                                    .clickable { isExpanded = false }
                                    .testTag("bottom_chip_collapse_toggle")
                            ) {
                                Icon(
                                    imageVector = if (isOnRightEdge) Icons.Rounded.ChevronRight else Icons.Rounded.ChevronLeft,
                                    contentDescription = "Masquer les autres onglets",
                                    tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f),
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }

                        if (isOnRightEdge) {
                            collapseButton()
                        }

                        navItems.forEach { item ->
                            val selected = currentDestination?.hasRoute(item.route::class) == true
                            val label = stringResource(item.labelRes)
                            val chipBg = if (selected) {
                                MaterialTheme.colorScheme.onSurface.copy(alpha = 0.88f)
                            } else {
                                Color.Transparent
                            }
                            val contentTint = if (selected) {
                                MaterialTheme.colorScheme.surface
                            } else {
                                MaterialTheme.colorScheme.onSurface.copy(alpha = 0.88f)
                            }

                            Surface(
                                shape = RoundedCornerShape(18.dp),
                                color = chipBg,
                                modifier = Modifier
                                    .height(33.dp)
                                    .clip(RoundedCornerShape(18.dp))
                                    .clickable { onSelect(item.route) }
                                    .testTag(item.testTag)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 7.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Center
                                ) {
                                    Box {
                                        Icon(
                                            imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                            contentDescription = label,
                                            tint = contentTint,
                                            modifier = Modifier.size(13.dp)
                                        )
                                        if (item.route is AppRoute.Workspace && activeBotCount > 0) {
                                            Box(
                                                modifier = Modifier
                                                    .size(5.dp)
                                                    .align(Alignment.TopEnd)
                                                    .clip(CircleShape)
                                                    .background(MdrkEmerald)
                                            )
                                        }
                                    }
                                    Spacer(Modifier.width(3.dp))
                                    Text(
                                        text = label,
                                        fontSize = 9.5.sp,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                        color = contentTint,
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }

                        if (!isOnRightEdge) {
                            collapseButton()
                        }
                    }
                } else {
                    val activeLabel = stringResource(activeItem.labelRes)
                    val startPad = if (isOnRightEdge) 8.dp else 5.dp
                    val endPad = if (isOnRightEdge) 5.dp else 8.dp
                    Row(
                        modifier = Modifier
                            .clickable { isExpanded = true }
                            .padding(start = startPad, end = endPad, top = 4.dp, bottom = 4.dp)
                            .testTag("bottom_chip_expand_toggle"),
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val chevronIcon: @Composable () -> Unit = {
                            Icon(
                                imageVector = if (isOnRightEdge) Icons.Rounded.ChevronLeft else Icons.Rounded.ChevronRight,
                                contentDescription = "Afficher tous les onglets",
                                tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.88f),
                                modifier = Modifier.size(17.dp)
                            )
                        }
                        val activeCircleBadge: @Composable () -> Unit = {
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.90f),
                                modifier = Modifier.size(34.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = activeItem.selectedIcon,
                                        contentDescription = activeLabel,
                                        tint = MaterialTheme.colorScheme.surface,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    if (activeBotCount > 0) {
                                        Box(
                                            modifier = Modifier
                                                .align(Alignment.TopEnd)
                                                .padding(5.dp)
                                                .size(6.dp)
                                                .clip(CircleShape)
                                                .background(MdrkEmerald)
                                        )
                                    }
                                }
                            }
                        }

                        if (isOnRightEdge) {
                            chevronIcon()
                            activeCircleBadge()
                        } else {
                            activeCircleBadge()
                            chevronIcon()
                        }
                    }
                }
            }
        }
    }
}
