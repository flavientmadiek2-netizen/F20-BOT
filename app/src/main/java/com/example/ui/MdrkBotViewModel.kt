package com.example.ui

import android.app.Application
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.net.Uri
import android.os.Build
import android.webkit.CookieManager
import android.webkit.WebView
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.BuildConfig
import com.example.data.AccountProfile
import com.example.data.AppSettings
import com.example.data.AppThemeMode
import com.example.data.AppUpdateState
import com.example.data.BotConditionStatus
import com.example.data.BotPhase
import com.example.data.BotRunStatus
import com.example.data.BotWorkerState
import com.example.data.CapturedArtifact
import com.example.data.CloudAppUpdate
import com.example.data.CloudSyncState
import com.example.data.CloudUserAppRelease
import com.example.data.CookieSnapshotCrypto
import com.example.data.FirestoreSyncRepository
import com.example.data.LifetimeStats
import com.example.data.LinkOpenMode
import com.example.data.MacroJsScripts
import com.example.data.MacroLogEntry
import com.example.data.MacroLogType
import com.example.data.MacroRepository
import com.example.data.MacroRule
import com.example.data.MacroUpdateState
import com.example.data.PageInspectionResult
import com.example.data.QuickLaunchApp
import com.example.data.TargetInspectionResult
import com.example.data.TaskActionType
import com.example.data.ValidatedTaskRecord
import com.example.data.WorkspacePage
import com.example.data.formatFirestoreUserMessage
import com.example.data.selectPreferredAppUpdate
import com.example.overlay.MacroOverlayService
import com.example.overlay.OverlayBotEngine
import com.example.overlay.OverlayBotState
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import kotlin.coroutines.resume
import kotlin.math.abs
import kotlin.random.Random

class MdrkBotViewModel @JvmOverloads constructor(
    application: Application,
    private val syncRepository: FirestoreSyncRepository = FirestoreSyncRepository(application),
    val currentUserId: String = Firebase.auth.currentUser?.uid.orEmpty()
) : AndroidViewModel(application) {

    private val repository = MacroRepository(application, currentUserId)

    val settings: StateFlow<AppSettings> = repository.settingsFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, AppSettings())

    val macroRules: StateFlow<List<MacroRule>> = repository.macroRulesFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, MacroRepository.defaultMacroRules())

    val accountProfiles: StateFlow<List<AccountProfile>> = repository.accountProfilesFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, MacroRepository.defaultAccountProfiles())

    val lifetimeStats: StateFlow<LifetimeStats> = repository.lifetimeStatsFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, LifetimeStats())

    val capturedArtifacts: StateFlow<List<CapturedArtifact>> = repository.capturedArtifactsFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    private val _workers = MutableStateFlow(
        listOf(
            BotWorkerState(
                slotIndex = WorkspacePage.PR_SOCIAL.pageIndex,
                workspacePage = WorkspacePage.PR_SOCIAL,
                accountId = "acc_2",
                accountLabel = "PR Social",
                accountHandle = "@f20_prsocial",
                currentUrl = WorkspacePage.PR_SOCIAL.defaultUrl,
                activeMacroId = "preset_pr_social"
            ),
            BotWorkerState(
                slotIndex = WorkspacePage.TURBO_ABONNES.pageIndex,
                workspacePage = WorkspacePage.TURBO_ABONNES,
                accountId = "acc_1",
                accountLabel = "TurboAbonnes",
                accountHandle = "@f20_turbo",
                currentUrl = WorkspacePage.TURBO_ABONNES.defaultUrl,
                linkDelaySeconds = 3,
                verifyDelaySeconds = 2,
                autoFollowInTarget = true,
                autoVerify = true,
                autoSkipBroken = true,
                humanJitter = true,
                activeMacroId = "macro_instagram_turbo"
            ),
            BotWorkerState(
                slotIndex = WorkspacePage.TIKTOK.pageIndex,
                workspacePage = WorkspacePage.TIKTOK,
                accountId = "page_tiktok",
                accountLabel = "TikTok",
                accountHandle = "@tiktok",
                currentUrl = WorkspacePage.TIKTOK.defaultUrl,
                statusMessage = "Page TikTok prête",
                activeMacroId = "preset_instagram_assist"
            ),
            BotWorkerState(
                slotIndex = WorkspacePage.INSTAGRAM.pageIndex,
                workspacePage = WorkspacePage.INSTAGRAM,
                accountId = "page_instagram",
                accountLabel = "Instagram",
                accountHandle = "@instagram",
                currentUrl = WorkspacePage.INSTAGRAM.defaultUrl,
                statusMessage = "Page Instagram prête",
                activeMacroId = "preset_instagram_assist"
            )
        )
    )
    val workers: StateFlow<List<BotWorkerState>> = _workers.asStateFlow()

    private val _activeWorkspacePage = MutableStateFlow(WorkspacePage.PR_SOCIAL)
    val activeWorkspacePage: StateFlow<WorkspacePage> = _activeWorkspacePage.asStateFlow()

    private val _secondaryWorkspacePage = MutableStateFlow(WorkspacePage.TURBO_ABONNES)
    val secondaryWorkspacePage: StateFlow<WorkspacePage> = _secondaryWorkspacePage.asStateFlow()

    val overlayState: StateFlow<OverlayBotState> = OverlayBotEngine.state

    val activeBotCount: StateFlow<Int> = combine(_workers, OverlayBotEngine.state) { list, ov ->
        list.count { it.status == BotRunStatus.ACTIVE } + if (ov.runStatus == BotRunStatus.ACTIVE) 1 else 0
    }
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.Eagerly, 0)

    val anyBotActive: StateFlow<Boolean> = activeBotCount
        .map { it > 0 }
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    private val _logs = MutableStateFlow<List<MacroLogEntry>>(emptyList())
    val logs: StateFlow<List<MacroLogEntry>> = combine(_logs, OverlayBotEngine.logs) { webLogs, ovLogs ->
        (webLogs + ovLogs).sortedByDescending { it.timestampMs }.take(250)
    }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    private val _cloudSyncState = MutableStateFlow<CloudSyncState>(CloudSyncState.Idle)
    val cloudSyncState: StateFlow<CloudSyncState> = _cloudSyncState.asStateFlow()

    private val _macroUpdateState = MutableStateFlow<MacroUpdateState>(MacroUpdateState.Idle)
    val macroUpdateState: StateFlow<MacroUpdateState> = _macroUpdateState.asStateFlow()

    private val _syncingMacroIds = MutableStateFlow<Set<String>>(emptySet())
    val syncingMacroIds: StateFlow<Set<String>> = _syncingMacroIds.asStateFlow()

    private val _appUpdateState = MutableStateFlow<AppUpdateState>(AppUpdateState.Idle)
    val appUpdateState: StateFlow<AppUpdateState> = _appUpdateState.asStateFlow()

    private val _showUpdateDialog = MutableStateFlow(false)
    val showUpdateDialog: StateFlow<Boolean> = _showUpdateDialog.asStateFlow()
    private var lastPromptedUpdateCode: Int = 0

    private val _cloudValidatedTasks = MutableStateFlow<List<ValidatedTaskRecord>>(emptyList())
    private val _inAppValidatedTasks = MutableStateFlow<List<ValidatedTaskRecord>>(emptyList())
    val validatedTasks: StateFlow<List<ValidatedTaskRecord>> = combine(
        _inAppValidatedTasks,
        OverlayBotEngine.state.map { it.validatedTasks },
        _cloudValidatedTasks
    ) { inApp, ov, cloud ->
        (inApp + ov + cloud)
            .distinctBy { it.id }
            .sortedByDescending { it.verifiedAtMs }
            .take(120)
    }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    private val _externalUrlEvents = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val externalUrlEvents: SharedFlow<String> = _externalUrlEvents.asSharedFlow()

    private val _snackbarEvents = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val snackbarEvents: SharedFlow<String> = _snackbarEvents.asSharedFlow()

    private val mainWebViews = ConcurrentHashMap<Int, WebView>()
    private val targetWebViews = ConcurrentHashMap<Int, WebView>()
    private val workerJobs = ConcurrentHashMap<Int, Job>()
    private val targetActionJobs = ConcurrentHashMap<Int, Job>()
    private val syncJobs = mutableListOf<Job>()

    private val lastInspectMs = ConcurrentHashMap<Int, Long>()
    private val loadingStartedAtMs = ConcurrentHashMap<Int, Long>()
    private val targetOpenedAtMs = ConcurrentHashMap<Int, Long>()
    private val reloadAfterCooldown = ConcurrentHashMap<Int, Boolean>()
    private val pendingBatchReset = ConcurrentHashMap<Int, Boolean>()
    private val hasActedOnCurrentTask = ConcurrentHashMap<Int, Boolean>()

    init {
        // Migrate cookie headers saved by older releases to device-bound Keystore ciphertext.
        viewModelScope.launch {
            val storedProfiles = repository.accountProfilesFlow.first()
            var changed = false
            val migratedProfiles = storedProfiles.map { profile ->
                val legacyCookies = profile.cookieSnapshot
                if (legacyCookies.isNotBlank() && !CookieSnapshotCrypto.isEncrypted(legacyCookies)) {
                    val encrypted = CookieSnapshotCrypto.encrypt(legacyCookies)
                    if (encrypted != null) {
                        changed = true
                        profile.copy(cookieSnapshot = encrypted)
                    } else {
                        profile
                    }
                } else {
                    profile
                }
            }
            if (changed) repository.saveAccountProfiles(migratedProfiles)
        }
        viewModelScope.launch {
            settings.collect { appSettings ->
                _workers.update { current ->
                    current.map { w ->
                        val desiredDesktop = appSettings.isDesktopFor(w.workspacePage)
                        if (w.isDesktopMode != desiredDesktop) {
                            mainWebViews[w.slotIndex]?.let { wv ->
                                com.example.ui.components.applyWebViewModeSettings(
                                    wv,
                                    isDesktopMode = desiredDesktop,
                                    url = w.currentUrl
                                )
                            }
                            w.copy(isDesktopMode = desiredDesktop)
                        } else {
                            w
                        }
                    }
                }
            }
        }
        viewModelScope.launch {
            accountProfiles.collect { profiles ->
                if (profiles.isNotEmpty()) {
                    _workers.update { current ->
                        current.map { w ->
                            if (!w.workspacePage.isTaskSource) return@map w
                            val profile = when (w.workspacePage) {
                                WorkspacePage.PR_SOCIAL -> profiles.firstOrNull {
                                    it.lastUrl.contains("pr.social", ignoreCase = true) ||
                                        it.activeMacroId.contains("pr", ignoreCase = true)
                                } ?: profiles.getOrNull(1)
                                WorkspacePage.TURBO_ABONNES -> profiles.firstOrNull {
                                    it.lastUrl.contains("turbo", ignoreCase = true) ||
                                        it.activeMacroId.contains("turbo", ignoreCase = true)
                                } ?: profiles.getOrNull(0)
                                else -> null
                            }
                            if (profile != null && w.status == BotRunStatus.STOPPED && w.followCount == 0 && w.likeOrCheckCount == 0) {
                                val rule = macroRules.value.find { it.id == profile.activeMacroId }
                                w.copy(
                                    accountId = profile.id,
                                    accountLabel = profile.label,
                                    accountHandle = profile.handle,
                                    activeMacroId = profile.activeMacroId,
                                    linkDelaySeconds = rule?.linkDelaySeconds ?: w.linkDelaySeconds,
                                    verifyDelaySeconds = rule?.verifyDelaySeconds ?: w.verifyDelaySeconds,
                                    autoFollowInTarget = rule?.autoFollowInTarget ?: w.autoFollowInTarget,
                                    autoVerify = rule?.autoVerify ?: w.autoVerify,
                                    autoSkipBroken = rule?.autoSkipBroken ?: w.autoSkipBroken,
                                    humanJitter = rule?.humanJitter ?: w.humanJitter
                                )
                            } else {
                                w
                            }
                        }
                    }
                }
            }
        }
        viewModelScope.launch {
            OverlayBotEngine.capturedEvents.collect { artifact ->
                val updated = (listOf(artifact) + capturedArtifacts.value).take(40)
                repository.saveCapturedArtifacts(updated)
                _snackbarEvents.tryEmit("Capture enregistrée : ${artifact.title}")
            }
        }
        viewModelScope.launch {
            OverlayBotEngine.taskDoneEvents.collect {
                persistStatsIncrement(follows = 1, checks = 0, skipped = 0, earnings = 0.0)
            }
        }
        viewModelScope.launch {
            OverlayBotEngine.validatedTaskEvents.collect { record ->
                persistStatsIncrement(follows = 0, checks = 1, skipped = 0, earnings = record.rewardUsd)
                if (currentUserId.isNotBlank()) {
                    syncRepository.logValidatedTask(currentUserId, record)
                }
            }
        }
        viewModelScope.launch {
            if (!repository.isPresetsV3SeededFlow.first()) {
                val officialPresets = MacroRepository.officialPresetRules()
                val officialIds = officialPresets.map { it.id }.toSet()
                val existing = repository.macroRulesFlow.first()
                val missingPresets = officialPresets.filter { preset ->
                    existing.none { it.id == preset.id }
                }
                val merged = if (missingPresets.isNotEmpty()) {
                    missingPresets + existing
                } else {
                    existing
                }
                if (merged != existing || existing.none { it.id in officialIds }) {
                    repository.saveMacroRules(merged)
                }
                repository.markPresetsV3Seeded()
            }
            if (!repository.isAllMacrosClearedV1Flow.first()) {
                val defaults = MacroRepository.defaultMacroRules()
                val existing = repository.macroRulesFlow.first()
                val clearedExisting = existing.map { rule ->
                    if (rule.id == "macro_instagram_turbo") rule else rule.clearedCommands()
                }
                val missingDefaults = defaults.filter { def ->
                    clearedExisting.none { it.id == def.id }
                }
                val updated = (missingDefaults + clearedExisting).distinctBy { it.id }
                repository.saveMacroRules(updated)
                applyMergedRulesToActiveWorkers(updated)
                repository.markAllMacrosClearedV1()
                repository.markTurboMobV21Migrated()
                repository.markTurboInstaClearedV1()
            }
            if (!repository.isMacroInstaTurboV21RestoredFlow.first()) {
                val restoredTurbo = MacroRepository.macroInstagramTurboRule()
                val existing = repository.macroRulesFlow.first()
                val updated = if (existing.any { it.id == restoredTurbo.id }) {
                    existing.map { if (it.id == restoredTurbo.id) restoredTurbo else it }
                } else {
                    listOf(restoredTurbo) + existing
                }
                repository.saveMacroRules(updated)
                val profiles = repository.accountProfilesFlow.first()
                val updatedProfiles = profiles.map { profile ->
                    if (profile.id == "acc_1" && profile.activeMacroId == "preset_turbo_abonnes") {
                        profile.copy(activeMacroId = restoredTurbo.id)
                    } else {
                        profile
                    }
                }
                if (updatedProfiles != profiles) {
                    repository.saveAccountProfiles(updatedProfiles)
                }
                _workers.update { list ->
                    list.map { w ->
                        if (w.workspacePage == WorkspacePage.TURBO_ABONNES &&
                            (w.activeMacroId == "preset_turbo_abonnes" || w.activeMacroId == restoredTurbo.id)
                        ) {
                            w.copy(activeMacroId = restoredTurbo.id)
                        } else w
                    }
                }
                applySingleRuleToWorkersAndOverlay(restoredTurbo)
                repository.markMacroInstaTurboV21Restored()
            }
        }
        startCloudSync()
    }

    private fun startCloudSync() {
        val uid = currentUserId.takeIf { it.isNotBlank() } ?: return
        _cloudSyncState.value = CloudSyncState.Syncing

        var seededRules = false
        var ensuredOfficialCloud = false
        syncJobs += viewModelScope.launch {
            syncRepository.observeMacroRules(uid)
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val rootError = firestoreError ?: error
                    _cloudSyncState.value = CloudSyncState.Error(
                        formatFirestoreUserMessage(rootError, "Erreur synchronisation macros")
                    )
                }
                .collect { cloudRules ->
                    if (cloudRules.isEmpty() && !seededRules) {
                        seededRules = true
                        ensuredOfficialCloud = true
                        val localRules = macroRules.value
                        var firstSyncErr: Throwable? = null
                        localRules.forEach { rule ->
                            val res = syncRepository.upsertMacroRule(uid, rule)
                            if (res.isFailure && firstSyncErr == null) {
                                firstSyncErr = res.exceptionOrNull()
                            }
                        }
                        val syncErr = firstSyncErr
                        if (syncErr != null) {
                            _cloudSyncState.value = CloudSyncState.Error(
                                formatFirestoreUserMessage(syncErr, "Erreur synchronisation macros")
                            )
                        } else {
                            _cloudSyncState.value = CloudSyncState.Synced(
                                lastSyncedMs = System.currentTimeMillis(),
                                syncedRulesCount = localRules.size
                            )
                        }
                    } else if (cloudRules.isNotEmpty()) {
                        seededRules = true
                        val cloudAllClearedAlready = repository.isAllMacrosCloudClearedV1Flow.first()
                        val cloudTurboV21Restored = repository.isMacroInstaTurboCloudV21RestoredFlow.first()
                        val restoredTurbo = MacroRepository.macroInstagramTurboRule()
                        if (!ensuredOfficialCloud) {
                            ensuredOfficialCloud = true
                            val officialPresets = MacroRepository.officialPresetRules()
                            officialPresets.forEach { preset ->
                                val existingCloud = cloudRules.find { it.id == preset.id }
                                val shouldUpsert = existingCloud == null ||
                                    (preset.id == restoredTurbo.id && !cloudTurboV21Restored) ||
                                    (preset.id != restoredTurbo.id && !cloudAllClearedAlready)
                                if (shouldUpsert) {
                                    syncRepository.upsertMacroRule(uid, preset)
                                }
                            }
                            if (!cloudAllClearedAlready) {
                                val officialIds = officialPresets.map { it.id }.toSet()
                                cloudRules
                                    .filter { it.id !in officialIds && (it.enabled || it.hasCommands()) }
                                    .forEach { extraRule ->
                                        syncRepository.upsertMacroRule(uid, extraRule.clearedCommands())
                                    }
                                repository.markAllMacrosCloudClearedV1()
                                repository.markTurboInstaCloudClearedV1()
                            }
                            if (!cloudTurboV21Restored) {
                                repository.markMacroInstaTurboCloudV21Restored()
                            }
                        }
                        val normalizedCloud = cloudRules.map { rule ->
                            when {
                                rule.id == restoredTurbo.id && !cloudTurboV21Restored -> restoredTurbo
                                rule.id != restoredTurbo.id && !cloudAllClearedAlready -> rule.clearedCommands()
                                else -> rule
                            }
                        }
                        val merged = normalizedCloud + macroRules.value.filter { local ->
                            normalizedCloud.none { it.id == local.id }
                        }
                        repository.saveMacroRules(merged)
                        applyMergedRulesToActiveWorkers(merged)
                        _cloudSyncState.value = CloudSyncState.Synced(
                            lastSyncedMs = System.currentTimeMillis(),
                            syncedRulesCount = normalizedCloud.size
                        )
                    }
                }
        }

        // On account sign-in / switch, collect fresh server app-update status independently
        syncJobs += viewModelScope.launch {
            checkForAppUpdate(userInitiated = false)
        }

        var initializedProfile = false
        syncJobs += viewModelScope.launch {
            syncRepository.observeUserProfile(uid)
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val rootError = firestoreError ?: error
                    _cloudSyncState.value = CloudSyncState.Error(
                        formatFirestoreUserMessage(rootError, "Erreur synchronisation profil")
                    )
                }
                .collect { profile ->
                    val user = Firebase.auth.currentUser
                    if (profile == null) {
                        if (!initializedProfile && user != null) {
                            initializedProfile = true
                            syncRepository.ensureAndSyncProfile(
                                userId = uid,
                                email = user.email.orEmpty(),
                                displayName = user.displayName ?: "F20 Operator",
                                settings = settings.value,
                                stats = lifetimeStats.value
                            )
                        }
                    } else {
                        initializedProfile = true
                        val localStats = lifetimeStats.value
                        val mergedStats = LifetimeStats(
                            totalFollows = maxOf(localStats.totalFollows, profile.totalFollows.toInt()),
                            totalChecks = maxOf(localStats.totalChecks, profile.totalChecks.toInt()),
                            totalSkipped = maxOf(localStats.totalSkipped, profile.totalSkipped.toInt()),
                            totalSessionEarningsUsd = maxOf(
                                localStats.totalSessionEarningsUsd,
                                profile.totalSessionEarningsUsd
                            )
                        )
                        if (mergedStats != localStats) {
                            repository.saveLifetimeStats(mergedStats)
                        }
                        val localSettings = settings.value
                        val syncedSettings = localSettings.copy(
                            relaunchLinkOnReturn = profile.relaunchLinkOnReturn,
                            keepOverlayInBackground = profile.keepOverlayInBackground,
                            defaultLinkDelaySeconds = profile.defaultLinkDelaySeconds.toInt().coerceIn(0, 60),
                            defaultVerifyDelaySeconds = profile.defaultVerifyDelaySeconds.toInt().coerceIn(0, 60),
                            overlayTaskClickDelayMs = profile.overlayTaskClickDelayMs.toInt().coerceIn(100, 15000),
                            overlayReturnDelayMs = profile.overlayReturnDelayMs.toInt().coerceIn(500, 30000)
                        )
                        if (syncedSettings != localSettings) {
                            repository.saveSettings(syncedSettings)
                            OverlayBotEngine.setRelaunchLinkOnReturn(syncedSettings.relaunchLinkOnReturn)
                        }
                    }
                }
        }

        syncJobs += viewModelScope.launch {
            syncRepository.observeValidatedTasks(uid)
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                }
                .collect { cloudTasks ->
                    _cloudValidatedTasks.value = cloudTasks
                }
        }

        syncJobs += viewModelScope.launch {
            val globalFlow = syncRepository.observeLatestAppUpdate()
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    emit(null)
                }
            val userReleaseFlow = syncRepository.observeUserAppRelease(uid)
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    emit(null)
                }
            combine(globalFlow, userReleaseFlow) { globalDoc, userDoc ->
                selectPreferredAppUpdate(globalDoc, userDoc)
            }.collect { (preferredDoc, sourceLabel) ->
                applyCloudAppUpdate(
                    updateDoc = preferredDoc,
                    sourceLabel = sourceLabel,
                    showPopupIfNewer = true
                )
            }
        }
    }

    private fun applyCloudAppUpdate(
        updateDoc: CloudAppUpdate?,
        sourceLabel: String = "Firestore",
        showPopupIfNewer: Boolean
    ) {
        val installedCode = BuildConfig.VERSION_CODE
        val installedName = BuildConfig.VERSION_NAME
        val nextState = updateDoc?.toAppUpdateState(
            installedVersionCode = installedCode,
            installedVersionName = installedName,
            sourceLabel = sourceLabel.ifBlank { "Firestore" }
        ) ?: AppUpdateState.UpToDate(
            installedVersionCode = installedCode,
            installedVersionName = installedName,
            checkedAtMs = System.currentTimeMillis(),
            remotePublished = false
        )
        _appUpdateState.value = nextState
        if (showPopupIfNewer && nextState is AppUpdateState.UpdateAvailable) {
            if (nextState.mandatory || lastPromptedUpdateCode < nextState.latestVersionCode) {
                lastPromptedUpdateCode = nextState.latestVersionCode
                _showUpdateDialog.value = true
            }
        }
    }

    fun checkForAppUpdate(userInitiated: Boolean = true) {
        val uid = currentUserId.takeIf { it.isNotBlank() } ?: return
        viewModelScope.launch {
            _appUpdateState.value = AppUpdateState.Checking
            val result = syncRepository.fetchMergedAppUpdate(uid)
            result.onSuccess { (updateDoc, sourceLabel) ->
                applyCloudAppUpdate(
                    updateDoc = updateDoc,
                    sourceLabel = sourceLabel,
                    showPopupIfNewer = true
                )
                if (userInitiated) {
                    when (val state = _appUpdateState.value) {
                        is AppUpdateState.UpdateAvailable -> {
                            _showUpdateDialog.value = true
                            _snackbarEvents.tryEmit("MAJ v${state.latestVersionName} synchronisée — prête à télécharger !")
                        }
                        is AppUpdateState.UpToDate -> {
                            _snackbarEvents.tryEmit(
                                when {
                                    state.downloadUrl != null ->
                                        "MAJ synchronisée (v${state.latestVersionName.ifBlank { state.installedVersionName }}) — prête à télécharger"
                                    state.remotePublished ->
                                        "Application à jour (v${state.installedVersionName})"
                                    else ->
                                        "Synchronisé • v${state.installedVersionName} (ajoutez ou publiez un lien APK)"
                                }
                            )
                        }
                        else -> Unit
                    }
                }
            }.onFailure { err ->
                val msg = formatFirestoreUserMessage(err, "Impossible de synchroniser les mises à jour")
                _appUpdateState.value = AppUpdateState.Error(msg)
                if (userInitiated) {
                    _snackbarEvents.tryEmit(msg)
                }
            }
        }
    }

    fun saveAndSyncUserAppRelease(
        versionCode: Int,
        versionName: String,
        downloadUrl: String,
        releaseNotes: String
    ) {
        val uid = currentUserId.takeIf { it.isNotBlank() }
        if (uid == null) {
            _snackbarEvents.tryEmit("Connectez un compte Google pour synchroniser la MAJ")
            return
        }
        val trimmedUrl = downloadUrl.trim()
        if (!CloudUserAppRelease.isValidSafeUrl(trimmedUrl)) {
            _snackbarEvents.tryEmit("Lien invalide : commencez par https:// ou market://")
            return
        }
        viewModelScope.launch {
            _appUpdateState.value = AppUpdateState.Checking
            val res = syncRepository.upsertUserAppRelease(
                userId = uid,
                versionCode = versionCode.coerceAtLeast(1),
                versionName = versionName.ifBlank { BuildConfig.VERSION_NAME },
                downloadUrl = trimmedUrl,
                releaseNotes = releaseNotes
            )
            res.onSuccess {
                checkForAppUpdate(userInitiated = true)
            }.onFailure { err ->
                val msg = formatFirestoreUserMessage(err, "Erreur synchronisation lien APK")
                _appUpdateState.value = AppUpdateState.Error(msg)
                _snackbarEvents.tryEmit(msg)
            }
        }
    }

    fun dismissUpdateDialog() {
        val current = _appUpdateState.value
        if (current is AppUpdateState.UpdateAvailable && current.mandatory) return
        _showUpdateDialog.value = false
    }

    fun openAppUpdateDownload(url: String) {
        val trimmed = url.trim()
        if (trimmed.startsWith("https://", ignoreCase = true) ||
            trimmed.startsWith("market://", ignoreCase = true)
        ) {
            _externalUrlEvents.tryEmit(trimmed)
        } else {
            _snackbarEvents.tryEmit("Lien de mise à jour invalide")
        }
    }

    /**
     * Synchronizes ONLY the user profile & settings/stats in Firestore.
     * Does NOT trigger app update checks and does NOT overwrite individual macros.
     */
    fun syncProfileOnly() {
        val uid = currentUserId.takeIf { it.isNotBlank() } ?: return
        val user = Firebase.auth.currentUser ?: return
        viewModelScope.launch {
            _cloudSyncState.value = CloudSyncState.Syncing
            val profileResult = syncRepository.ensureAndSyncProfile(
                userId = uid,
                email = user.email.orEmpty(),
                displayName = user.displayName ?: "F20 Operator",
                settings = settings.value,
                stats = lifetimeStats.value
            )
            if (profileResult.isSuccess) {
                _cloudSyncState.value = CloudSyncState.Synced(
                    lastSyncedMs = System.currentTimeMillis(),
                    syncedRulesCount = macroRules.value.size
                )
                _snackbarEvents.tryEmit("Profil cloud synchronisé (${user.email ?: uid})")
            } else {
                val msg = "Profil : ${
                    profileResult.exceptionOrNull()?.let { formatFirestoreUserMessage(it, "Permission refusée") }
                        ?: "Permission refusée"
                }"
                _cloudSyncState.value = CloudSyncState.Error(msg)
                _snackbarEvents.tryEmit(msg)
            }
        }
    }

    /**
     * Updates ONLY macros from/to Firestore (f20Users/{uid}/macroRules) using Source.SERVER.
     * Never checks or triggers app APK updates.
     */
    fun updateAllMacrosOnly() {
        val uid = currentUserId.takeIf { it.isNotBlank() }
        if (uid == null) {
            _snackbarEvents.tryEmit("Connectez un compte Google pour mettre à jour les macros")
            return
        }
        viewModelScope.launch {
            _macroUpdateState.value = MacroUpdateState.UpdatingAll
            val serverResult = syncRepository.fetchAllMacroRulesFromServer(uid)
            if (serverResult.isFailure) {
                val err = serverResult.exceptionOrNull()?.let {
                    formatFirestoreUserMessage(it, "Erreur MAJ macros")
                } ?: "Erreur MAJ macros"
                _macroUpdateState.value = MacroUpdateState.Error(err)
                _snackbarEvents.tryEmit("MAJ macros échouée : $err")
                return@launch
            }
            val serverRules = serverResult.getOrNull().orEmpty()
            val officialPresets = MacroRepository.officialPresetRules()
            val localOnly = macroRules.value.filter { local ->
                serverRules.none { it.id == local.id }
            }
            val missingOfficials = officialPresets.filter { preset ->
                serverRules.none { it.id == preset.id } && localOnly.none { it.id == preset.id }
            }
            val toUpload = localOnly + missingOfficials
            toUpload.forEach { rule ->
                syncRepository.upsertMacroRule(uid, rule)
            }
            val finalRules = (serverRules + toUpload).distinctBy { it.id }
            repository.saveMacroRules(finalRules)
            applyMergedRulesToActiveWorkers(finalRules)
            _cloudSyncState.value = CloudSyncState.Synced(
                lastSyncedMs = System.currentTimeMillis(),
                syncedRulesCount = finalRules.size
            )
            val msg = "${finalRules.size} macros mises à jour depuis Firestore"
            _macroUpdateState.value = MacroUpdateState.Updated(
                message = msg,
                updatedAtMs = System.currentTimeMillis()
            )
            _snackbarEvents.tryEmit(msg)
        }
    }

    /**
     * Updates ONLY a single macro rule ([ruleId]) from/to Firestore without touching other macros or app updates.
     * When [pushOfficialConfig] is true for one of the 4 official presets, pushes its official config to Firestore.
     */
    fun updateSingleMacroOnly(ruleId: String, pushOfficialConfig: Boolean = false) {
        val officialRule = MacroRepository.officialPresetRuleById(ruleId)
        val localRule = macroRules.value.find { it.id == ruleId } ?: officialRule ?: return
        val targetRule = if (pushOfficialConfig && officialRule != null) officialRule else localRule
        val uid = currentUserId.takeIf { it.isNotBlank() }

        viewModelScope.launch {
            _syncingMacroIds.update { it + ruleId }
            _macroUpdateState.value = MacroUpdateState.UpdatingSingle(ruleId)

            val resolvedRule: MacroRule = if (uid != null) {
                val res = syncRepository.syncSingleMacroRule(
                    userId = uid,
                    localRule = targetRule,
                    forcePushLocal = pushOfficialConfig
                )
                if (res.isFailure) {
                    val err = res.exceptionOrNull()?.let {
                        formatFirestoreUserMessage(it, "Erreur Firestore")
                    } ?: "Erreur Firestore"
                    _syncingMacroIds.update { it - ruleId }
                    _macroUpdateState.value = MacroUpdateState.Error(err, ruleId = ruleId)
                    _snackbarEvents.tryEmit("MAJ macro ${targetRule.name} échouée : $err")
                    return@launch
                }
                res.getOrThrow().first
            } else {
                targetRule
            }

            val current = macroRules.value.toMutableList()
            val idx = current.indexOfFirst { it.id == resolvedRule.id }
            if (idx >= 0) {
                current[idx] = resolvedRule
            } else {
                current.add(0, resolvedRule)
            }
            repository.saveMacroRules(current)
            applySingleRuleToWorkersAndOverlay(resolvedRule)

            _syncingMacroIds.update { it - ruleId }
            val msg = if (pushOfficialConfig) {
                "Script officiel « ${resolvedRule.name} » synchronisé"
            } else {
                "Macro « ${resolvedRule.name} » mise à jour"
            }
            _macroUpdateState.value = MacroUpdateState.Updated(
                message = msg,
                updatedAtMs = System.currentTimeMillis(),
                updatedRuleId = resolvedRule.id
            )
            _snackbarEvents.tryEmit(msg)
        }
    }

    private fun applyMergedRulesToActiveWorkers(merged: List<MacroRule>) {
        _workers.update { list ->
            list.map { w ->
                val rule = merged.find { it.id == w.activeMacroId }
                if (rule != null) {
                    w.copy(
                        linkDelaySeconds = rule.linkDelaySeconds,
                        verifyDelaySeconds = rule.verifyDelaySeconds,
                        autoFollowInTarget = rule.autoFollowInTarget,
                        autoVerify = rule.autoVerify,
                        autoSkipBroken = rule.autoSkipBroken,
                        humanJitter = rule.humanJitter
                    )
                } else w
            }
        }
        val slot0Rule = _workers.value.firstOrNull()?.activeMacroId?.let { activeId ->
            merged.find { it.id == activeId }
        }
        if (slot0Rule != null) {
            pushRuleToOverlayEngine(slot0Rule)
        }
    }

    private fun applySingleRuleToWorkersAndOverlay(rule: MacroRule) {
        _workers.update { list ->
            list.map { w ->
                if (w.activeMacroId == rule.id) {
                    w.copy(
                        linkDelaySeconds = rule.linkDelaySeconds,
                        verifyDelaySeconds = rule.verifyDelaySeconds,
                        autoFollowInTarget = rule.autoFollowInTarget,
                        autoVerify = rule.autoVerify,
                        autoSkipBroken = rule.autoSkipBroken,
                        humanJitter = rule.humanJitter
                    )
                } else w
            }
        }
        val currentOverlayPlatform = OverlayBotEngine.state.value.platform
        if (_workers.value.firstOrNull()?.activeMacroId == rule.id ||
            (currentOverlayPlatform == rule.platform && rule.id == "macro_instagram_turbo")
        ) {
            pushRuleToOverlayEngine(rule)
        }
    }

    private fun pushRuleToOverlayEngine(rule: MacroRule) {
        OverlayBotEngine.applyMacroRule(rule)
    }

    fun prepareForSignOut() {
        syncJobs.forEach { it.cancel() }
        syncJobs.clear()
        workerJobs.values.forEach { it.cancel() }
        workerJobs.clear()
        targetActionJobs.values.forEach { it.cancel() }
        targetActionJobs.clear()
    }

    fun registerMainWebView(slotIndex: Int, webView: WebView) {
        mainWebViews[slotIndex] = webView
    }

    fun unregisterMainWebView(slotIndex: Int, webView: WebView? = null) {
        if (webView == null || mainWebViews[slotIndex] === webView) {
            mainWebViews.remove(slotIndex)
        }
    }

    fun registerTargetWebView(slotIndex: Int, webView: WebView) {
        targetWebViews[slotIndex] = webView
    }

    fun unregisterTargetWebView(slotIndex: Int, webView: WebView? = null) {
        if (webView == null || targetWebViews[slotIndex] === webView) {
            targetWebViews.remove(slotIndex)
        }
    }

    fun updateNavigationState(
        slotIndex: Int,
        url: String?,
        title: String?,
        isLoading: Boolean,
        canGoBack: Boolean,
        canGoForward: Boolean
    ) {
        if (isLoading) {
            loadingStartedAtMs.putIfAbsent(slotIndex, System.currentTimeMillis())
        } else {
            loadingStartedAtMs.remove(slotIndex)
        }
        updateWorker(slotIndex) { w ->
            w.copy(
                currentUrl = url?.takeIf { it.isNotBlank() } ?: w.currentUrl,
                pageTitle = title?.takeIf { it.isNotBlank() } ?: w.pageTitle,
                isLoadingPage = isLoading,
                canGoBack = canGoBack,
                canGoForward = canGoForward
            )
        }
        val currentPage = WorkspacePage.fromPageIndex(slotIndex)
        if (!currentPage.isTaskSource) {
            _workers.update { list ->
                list.map { origin ->
                    if (origin.activeTargetPage == currentPage) {
                        origin.copy(targetSheetLoading = isLoading)
                    } else {
                        origin
                    }
                }
            }
        }
        if (!isLoading && !url.isNullOrBlank()) {
            lastInspectMs.remove(slotIndex)
            if (currentPage.isTaskSource) {
                viewModelScope.launch {
                    val inspected = inspectMainPage(slotIndex)
                    if (inspected != null) {
                        applyInspection(slotIndex, inspected)
                    }
                }
            }
        }
    }

    fun selectWorkspacePage(page: WorkspacePage, secondaryPane: Boolean = false) {
        if (secondaryPane) {
            val prevSecondary = _secondaryWorkspacePage.value
            if (_activeWorkspacePage.value == page) {
                _activeWorkspacePage.value = prevSecondary
            }
            _secondaryWorkspacePage.value = page
        } else {
            val prevPrimary = _activeWorkspacePage.value
            if (settings.value.isSplitScreen && _secondaryWorkspacePage.value == page) {
                _secondaryWorkspacePage.value = prevPrimary
            }
            _activeWorkspacePage.value = page
        }
    }

    /**
     * Called when main WebView intercepts a popup / window.open / target="_blank" link.
     * Switches directly to the matching main page (TikTok or Instagram) instead of a floating modal.
     */
    fun onPopupTargetIntercepted(slotIndex: Int, targetUrl: String) {
        if (targetUrl.isBlank()) return
        val worker = _workers.value.getOrNull(slotIndex) ?: return
        val originPage = WorkspacePage.fromPageIndex(slotIndex)

        viewModelScope.launch {
            if (!originPage.isTaskSource || com.example.ui.components.isWebAuthOrChallengeUrl(targetUrl)) {
                updateWorker(slotIndex) { it.copy(currentUrl = targetUrl, isLoadingPage = true) }
                mainWebViews[slotIndex]?.loadUrl(targetUrl)
                return@launch
            }
            if (worker.status != BotRunStatus.ACTIVE) {
                val targetPage = resolveSocialTargetPage(targetUrl, worker)
                val targetSlot = targetPage.pageIndex
                val useSecondary = settings.value.isSplitScreen &&
                    _secondaryWorkspacePage.value == originPage
                updateWorker(targetSlot) {
                    it.copy(
                        currentUrl = targetUrl,
                        isLoadingPage = true,
                        pendingReturnOriginSlot = null
                    )
                }
                selectWorkspacePage(targetPage, secondaryPane = useSecondary)
                mainWebViews[targetSlot]?.let { wv ->
                    com.example.ui.components.applyWebViewModeSettings(
                        wv,
                        isDesktopMode = settings.value.isDesktopFor(targetPage),
                        url = targetUrl
                    )
                    wv.loadUrl(targetUrl)
                }
            } else {
                if (worker.activeTargetPage != null && worker.targetSheetUrl == targetUrl) return@launch
                updateWorker(slotIndex) {
                    it.copy(
                        lastExtractedTargetUrl = targetUrl,
                        lastExtractedTargetHandle = extractHandleFromUrl(targetUrl) ?: it.lastExtractedTargetHandle
                    )
                }
                openTargetForWorker(slotIndex, targetUrl)
            }
        }
    }

    fun updateTargetSheetLoading(slotIndex: Int, loading: Boolean) {
        updateWorker(slotIndex) { it.copy(targetSheetLoading = loading) }
    }

    fun loadUrl(slotIndex: Int, rawUrl: String) {
        val normalized = normalizeUrl(rawUrl)
        updateWorker(slotIndex) { it.copy(currentUrl = normalized, isLoadingPage = true) }
        mainWebViews[slotIndex]?.loadUrl(normalized)
        addLog(slotIndex, MacroLogType.INFO, "Navigation -> $normalized")
    }

    fun launchTikTokDesktopWeb(
        slotIndex: Int = WorkspacePage.TIKTOK.pageIndex,
        url: String = com.example.ui.components.TIKTOK_DESKTOP_WEB_URL
    ) {
        val targetPage = WorkspacePage.TIKTOK
        val targetSlot = targetPage.pageIndex
        val normalized = normalizeUrl(url)
        updateWorker(targetSlot) {
            it.copy(
                isDesktopMode = true,
                currentUrl = normalized,
                isLoadingPage = true,
                isTargetSheetOpen = false,
                targetSheetUrl = null
            )
        }
        updateSettings { it.withDesktopFor(targetPage, true) }
        selectWorkspacePage(targetPage)
        mainWebViews[targetSlot]?.let { wv ->
            com.example.ui.components.applyWebViewModeSettings(wv, isDesktopMode = true, url = normalized)
            wv.loadUrl(normalized)
        }
        addLog(targetSlot, MacroLogType.INFO, "TikTok lancé en Mode Web Ordi")
        _snackbarEvents.tryEmit("TikTok lancé en mode Web Ordi")
    }

    fun launchInstagramDesktopWeb(
        url: String = com.example.ui.components.INSTAGRAM_DESKTOP_WEB_URL
    ) {
        val targetPage = WorkspacePage.INSTAGRAM
        val targetSlot = targetPage.pageIndex
        val normalized = normalizeUrl(url)
        updateWorker(targetSlot) {
            it.copy(
                isDesktopMode = true,
                currentUrl = normalized,
                isLoadingPage = true,
                isTargetSheetOpen = false,
                targetSheetUrl = null
            )
        }
        updateSettings { it.withDesktopFor(targetPage, true) }
        selectWorkspacePage(targetPage)
        mainWebViews[targetSlot]?.let { wv ->
            com.example.ui.components.applyWebViewModeSettings(wv, isDesktopMode = true, url = normalized)
            wv.loadUrl(normalized)
        }
        addLog(targetSlot, MacroLogType.INFO, "Instagram lancé en Mode Web Ordi")
        _snackbarEvents.tryEmit("Instagram lancé en mode Web Ordi")
    }

    fun setPageDesktopMode(page: WorkspacePage, desktopMode: Boolean, reloadPage: Boolean = true) {
        val slotIndex = page.pageIndex
        updateWorker(slotIndex) { it.copy(isDesktopMode = desktopMode, isLoadingPage = reloadPage) }
        updateSettings { it.withDesktopFor(page, desktopMode) }
        mainWebViews[slotIndex]?.let { wv ->
            val currentUrl = _workers.value.getOrNull(slotIndex)?.currentUrl ?: page.defaultUrl
            com.example.ui.components.applyWebViewModeSettings(wv, isDesktopMode = desktopMode, url = currentUrl)
            if (reloadPage) {
                wv.reload()
            }
        }
        val label = "${page.title} : ${if (desktopMode) "Mode Web Ordi" else "Mode Mobile"}"
        addLog(slotIndex, MacroLogType.INFO, label)
        _snackbarEvents.tryEmit(label)
    }

    fun toggleDesktopMode(slotIndex: Int) {
        val page = WorkspacePage.fromPageIndex(slotIndex)
        val currentDesktop = _workers.value.getOrNull(slotIndex)?.isDesktopMode
            ?: settings.value.isDesktopFor(page)
        setPageDesktopMode(page, !currentDesktop, reloadPage = true)
    }

    fun toggleTargetSheetDesktopMode(slotIndex: Int) {
        toggleDesktopMode(slotIndex)
    }

    fun goBack(slotIndex: Int) {
        mainWebViews[slotIndex]?.let { if (it.canGoBack()) it.goBack() }
    }

    fun goForward(slotIndex: Int) {
        mainWebViews[slotIndex]?.let { if (it.canGoForward()) it.goForward() }
    }

    fun reload(slotIndex: Int) {
        mainWebViews[slotIndex]?.reload()
    }

    fun startBot(slotIndex: Int) {
        val current = _workers.value.getOrNull(slotIndex) ?: return
        if (current.status == BotRunStatus.ACTIVE) return

        val activeRule = getRuleForWorker(current)
        if (!activeRule.enabled || !activeRule.hasCommands()) {
            val msg = "Aucune commande dans « ${activeRule.name} »"
            updateWorker(slotIndex) {
                it.copy(
                    status = BotRunStatus.STOPPED,
                    phase = BotPhase.IDLE,
                    conditionStatus = BotConditionStatus.READY,
                    statusMessage = "Aucune commande • Rien à exécuter"
                )
            }
            addLog(slotIndex, MacroLogType.INFO, msg)
            _snackbarEvents.tryEmit(msg)
            return
        }

        reloadAfterCooldown.remove(slotIndex)
        hasActedOnCurrentTask.remove(slotIndex)
        lastInspectMs.remove(slotIndex)
        loadingStartedAtMs.remove(slotIndex)
        val now = System.currentTimeMillis()
        updateWorker(slotIndex) {
            it.copy(
                status = BotRunStatus.ACTIVE,
                phase = BotPhase.SCANNING,
                countdownSeconds = 0f,
                totalCountdownSeconds = 1f,
                conditionStatus = BotConditionStatus.READY,
                statusMessage = "Clic 1ère tâche sous Meilleure récompense...",
                consecutiveErrors = 0,
                sessionStartedAtMs = if (it.sessionStartedAtMs == 0L) now else it.sessionStartedAtMs
            )
        }
        addLog(slotIndex, MacroLogType.INFO, "F20 BOT démarré (Lien ${current.linkDelaySeconds}s)")
        val ctx = getApplication<Application>()
        if (settings.value.keepOverlayInBackground && android.provider.Settings.canDrawOverlays(ctx)) {
            MacroOverlayService.start(ctx)
        }
        launchWorkerLoop(slotIndex)
    }

    fun pauseBot(slotIndex: Int) {
        val current = _workers.value.getOrNull(slotIndex) ?: return
        if (current.status == BotRunStatus.PAUSED) {
            resumeBot(slotIndex)
            return
        }
        if (current.status == BotRunStatus.STOPPED) {
            startBot(slotIndex)
            return
        }
        workerJobs[slotIndex]?.cancel()
        targetActionJobs[slotIndex]?.cancel()
        updateWorker(slotIndex) {
            it.copy(
                status = BotRunStatus.PAUSED,
                statusMessage = "En pause • ${it.followCount} suivis"
            )
        }
        addLog(slotIndex, MacroLogType.INFO, "Bot mis en pause")
    }

    fun resumeBot(slotIndex: Int) {
        val current = _workers.value.getOrNull(slotIndex) ?: return
        if (current.status == BotRunStatus.ACTIVE) return
        val activeRule = getRuleForWorker(current)
        if (!activeRule.enabled || !activeRule.hasCommands()) {
            val msg = "Aucune commande dans « ${activeRule.name} »"
            updateWorker(slotIndex) {
                it.copy(
                    status = BotRunStatus.STOPPED,
                    phase = BotPhase.IDLE,
                    conditionStatus = BotConditionStatus.READY,
                    statusMessage = "Aucune commande • Rien à exécuter"
                )
            }
            addLog(slotIndex, MacroLogType.INFO, msg)
            _snackbarEvents.tryEmit(msg)
            return
        }
        lastInspectMs.remove(slotIndex)
        updateWorker(slotIndex) {
            it.copy(
                status = BotRunStatus.ACTIVE,
                phase = if (it.phase == BotPhase.IDLE) BotPhase.SCANNING else it.phase,
                conditionStatus = BotConditionStatus.READY,
                statusMessage = "Reprise de la macro..."
            )
        }
        addLog(slotIndex, MacroLogType.INFO, "Bot repris")
        launchWorkerLoop(slotIndex)
    }

    fun stopBot(slotIndex: Int) {
        workerJobs[slotIndex]?.cancel()
        workerJobs.remove(slotIndex)
        targetActionJobs[slotIndex]?.cancel()
        targetActionJobs.remove(slotIndex)
        reloadAfterCooldown.remove(slotIndex)
        pendingBatchReset.remove(slotIndex)
        hasActedOnCurrentTask.remove(slotIndex)
        val prevTargetPage = _workers.value.getOrNull(slotIndex)?.activeTargetPage
        if (prevTargetPage != null) {
            updateWorker(prevTargetPage.pageIndex) { it.copy(pendingReturnOriginSlot = null) }
        }
        updateWorker(slotIndex) {
            it.copy(
                status = BotRunStatus.STOPPED,
                phase = BotPhase.IDLE,
                countdownSeconds = 0f,
                totalCountdownSeconds = 1f,
                conditionStatus = BotConditionStatus.READY,
                statusMessage = "Arrêté • Prêt",
                isTargetSheetOpen = false,
                activeTargetPage = null,
                targetSheetUrl = null,
                targetSheetAutoClicked = false,
                batchCompletedCount = 0,
                currentTaskCycleStartedAtMs = 0L
            )
        }
        addLog(slotIndex, MacroLogType.INFO, "Bot arrêté")
    }

    fun startAllBots() {
        if (settings.value.isSplitScreen) {
            startBot(WorkspacePage.PR_SOCIAL.pageIndex)
            startBot(WorkspacePage.TURBO_ABONNES.pageIndex)
        } else {
            val current = _activeWorkspacePage.value
            val slot = if (current.isTaskSource) current.pageIndex else WorkspacePage.PR_SOCIAL.pageIndex
            startBot(slot)
        }
    }

    fun stopAllBots() {
        _workers.value.filter { it.workspacePage.isTaskSource }.forEach { stopBot(it.slotIndex) }
    }

    fun toggleWidgetMinimized(slotIndex: Int) {
        updateWorker(slotIndex) { it.copy(isWidgetMinimized = !it.isWidgetMinimized) }
    }

    fun cycleLinkDelay(slotIndex: Int) {
        val presets = listOf(1, 2, 3, 5, 10)
        val current = _workers.value.getOrNull(slotIndex)?.linkDelaySeconds ?: 1
        val next = presets.firstOrNull { it > current } ?: presets.first()
        updateWorker(slotIndex) { it.copy(linkDelaySeconds = next) }
        addLog(slotIndex, MacroLogType.INFO, "Délai lien réglé à ${next}s")
    }

    fun scrollToTask(slotIndex: Int) {
        val wv = mainWebViews[slotIndex] ?: return
        val smooth = _workers.value.getOrNull(slotIndex)?.let { getRuleForWorker(it).smoothScroll } ?: false
        wv.evaluateJavascript(MacroJsScripts.buildScrollToTaskScript(smoothScroll = smooth), null)
    }

    fun applyQuickConfig(
        slotIndex: Int,
        macroId: String,
        linkDelaySeconds: Int,
        verifyDelaySeconds: Int,
        autoFollowInTarget: Boolean,
        autoVerify: Boolean,
        autoSkipBroken: Boolean,
        humanJitter: Boolean
    ) {
        val rule = macroRules.value.find { it.id == macroId }
        updateWorker(slotIndex) {
            it.copy(
                activeMacroId = macroId,
                linkDelaySeconds = linkDelaySeconds.coerceIn(1, 30),
                verifyDelaySeconds = verifyDelaySeconds.coerceIn(1, 30),
                autoFollowInTarget = autoFollowInTarget,
                autoVerify = autoVerify,
                autoSkipBroken = autoSkipBroken,
                humanJitter = humanJitter
            )
        }
        if (rule != null) {
            addLog(slotIndex, MacroLogType.INFO, "Profil macro appliqué : ${rule.name}")
        }
    }

    fun applyPresetAndLoad(slotIndex: Int, rule: MacroRule) {
        val targetPage = when (rule.platform) {
            com.example.data.MacroPlatformPreset.PR_SOCIAL -> WorkspacePage.PR_SOCIAL
            com.example.data.MacroPlatformPreset.TURBO_ABONNES -> WorkspacePage.TURBO_ABONNES
            com.example.data.MacroPlatformPreset.INSTAGRAM_WEB -> WorkspacePage.INSTAGRAM
            com.example.data.MacroPlatformPreset.CUSTOM -> WorkspacePage.fromPageIndex(slotIndex)
        }
        val targetSlot = targetPage.pageIndex
        updateWorker(targetSlot) {
            it.copy(
                activeMacroId = rule.id,
                linkDelaySeconds = rule.linkDelaySeconds,
                verifyDelaySeconds = rule.verifyDelaySeconds,
                autoFollowInTarget = rule.autoFollowInTarget,
                autoVerify = rule.autoVerify,
                autoSkipBroken = rule.autoSkipBroken,
                humanJitter = rule.humanJitter
            )
        }
        if (targetPage.isTaskSource) {
            pushRuleToOverlayEngine(rule)
        }
        selectWorkspacePage(targetPage)
        loadUrl(targetSlot, rule.targetUrl)
    }

    fun synchroniserMacroTurboAbonnes() {
        updateSingleMacroOnly("macro_instagram_turbo", pushOfficialConfig = true)
    }

    fun closeTargetSheet(slotIndex: Int, triggerVerify: Boolean = false) {
        targetActionJobs[slotIndex]?.cancel()
        val prevTargetPage = _workers.value.getOrNull(slotIndex)?.activeTargetPage
        if (prevTargetPage != null) {
            updateWorker(prevTargetPage.pageIndex) { it.copy(pendingReturnOriginSlot = null) }
        }
        updateWorker(slotIndex) {
            it.copy(
                isTargetSheetOpen = false,
                activeTargetPage = null,
                targetSheetUrl = null,
                targetSheetAutoClicked = false
            )
        }
        val originPage = WorkspacePage.fromPageIndex(slotIndex)
        selectWorkspacePage(originPage)
        if (triggerVerify) {
            viewModelScope.launch {
                delay(180L)
                executeVerifyStep(slotIndex)
            }
        }
    }

    fun returnFromTargetPageAndVerify(targetSlot: Int, triggerVerify: Boolean = true) {
        val originSlot = _workers.value.getOrNull(targetSlot)?.pendingReturnOriginSlot ?: return
        closeTargetSheet(originSlot, triggerVerify = triggerVerify)
    }

    fun manualVerifyNow(slotIndex: Int) {
        viewModelScope.launch {
            executeVerifyStep(slotIndex)
        }
    }

    fun manualSkipNow(slotIndex: Int) {
        viewModelScope.launch {
            executeSkipStep(slotIndex)
        }
    }

    fun toggleSplitScreen(enabled: Boolean) {
        viewModelScope.launch {
            repository.saveSettings(settings.value.copy(isSplitScreen = enabled))
        }
    }

    fun updateSettings(transform: (AppSettings) -> AppSettings) {
        viewModelScope.launch {
            val updated = transform(settings.value)
            repository.saveSettings(updated)
            val uid = currentUserId.takeIf { it.isNotBlank() }
            val user = Firebase.auth.currentUser
            if (uid != null && user != null) {
                syncRepository.ensureAndSyncProfile(
                    userId = uid,
                    email = user.email.orEmpty(),
                    displayName = user.displayName ?: "F20 Operator",
                    settings = updated,
                    stats = lifetimeStats.value
                )
            }
        }
    }

    fun setThemeMode(mode: AppThemeMode) {
        updateSettings { it.copy(themeMode = mode) }
    }

    fun setLinkOpenMode(mode: LinkOpenMode) {
        updateSettings { it.copy(linkOpenMode = mode) }
    }

    fun saveOrUpdateMacroRule(rule: MacroRule) {
        viewModelScope.launch {
            val current = macroRules.value.toMutableList()
            val idx = current.indexOfFirst { it.id == rule.id }
            if (idx >= 0) {
                current[idx] = rule
            } else {
                current.add(0, rule)
            }
            repository.saveMacroRules(current)
            applySingleRuleToWorkersAndOverlay(rule)
            val uid = currentUserId.takeIf { it.isNotBlank() }
            if (uid != null) {
                val res = syncRepository.upsertMacroRule(uid, rule)
                if (res.isSuccess) {
                    _cloudSyncState.value = CloudSyncState.Synced(
                        lastSyncedMs = System.currentTimeMillis(),
                        syncedRulesCount = current.size
                    )
                } else {
                    _cloudSyncState.value = CloudSyncState.Error(
                        res.exceptionOrNull()?.let { formatFirestoreUserMessage(it, "Échec sync macro") }
                            ?: "Échec sync macro"
                    )
                }
            }
            _snackbarEvents.tryEmit("Macro « ${rule.name} » enregistrée & synchronisée")
        }
    }

    fun deleteMacroRule(ruleId: String) {
        viewModelScope.launch {
            val updated = macroRules.value.filterNot { it.id == ruleId && !it.isBuiltIn }
            repository.saveMacroRules(updated)
            val uid = currentUserId.takeIf { it.isNotBlank() }
            if (uid != null) {
                syncRepository.deleteMacroRule(uid, ruleId)
            }
        }
    }

    fun saveAccountProfile(profile: AccountProfile) {
        viewModelScope.launch {
            val current = accountProfiles.value.toMutableList()
            val idx = current.indexOfFirst { it.id == profile.id }
            if (idx >= 0) {
                current[idx] = profile
            } else {
                current.add(profile)
            }
            repository.saveAccountProfiles(current)
            _workers.update { list ->
                list.map { w ->
                    if (w.accountId == profile.id) {
                        w.copy(accountLabel = profile.label, accountHandle = profile.handle)
                    } else w
                }
            }
            _snackbarEvents.tryEmit("Profil ${profile.label} sauvegardé")
        }
    }

    fun switchPaneToProfile(slotIndex: Int, profile: AccountProfile) {
        viewModelScope.launch {
            if (profile.cookieSnapshot.isNotBlank()) {
                val cookieHeader = CookieSnapshotCrypto.decryptOrLegacy(profile.cookieSnapshot)
                if (cookieHeader.isNotBlank()) {
                    applyCookiesForUrl(profile.lastUrl, cookieHeader)
                    // Migrate profiles created by older versions that stored cookie headers in plaintext.
                    if (!CookieSnapshotCrypto.isEncrypted(profile.cookieSnapshot)) {
                        CookieSnapshotCrypto.encrypt(cookieHeader)?.let { encrypted ->
                            saveAccountProfile(profile.copy(cookieSnapshot = encrypted))
                        }
                    }
                } else if (CookieSnapshotCrypto.isEncrypted(profile.cookieSnapshot)) {
                    _snackbarEvents.tryEmit("Session sauvegardée illisible sur cet appareil ; reconnectez le compte")
                }
            }
            val rule = macroRules.value.find { it.id == profile.activeMacroId }
            updateWorker(slotIndex) {
                it.copy(
                    accountId = profile.id,
                    accountLabel = profile.label,
                    accountHandle = profile.handle,
                    activeMacroId = profile.activeMacroId,
                    linkDelaySeconds = rule?.linkDelaySeconds ?: it.linkDelaySeconds,
                    verifyDelaySeconds = rule?.verifyDelaySeconds ?: it.verifyDelaySeconds
                )
            }
            loadUrl(slotIndex, profile.lastUrl)
            _snackbarEvents.tryEmit("Panneau #${slotIndex + 1} basculé sur ${profile.label}")
        }
    }

    fun snapshotCurrentCookiesToProfile(slotIndex: Int) {
        val worker = _workers.value.getOrNull(slotIndex) ?: return
        val cookies = runCatching {
            CookieManager.getInstance().getCookie(worker.currentUrl)
        }.getOrNull().orEmpty()

        val existing = accountProfiles.value.find { it.id == worker.accountId }
            ?: AccountProfile(
                id = worker.accountId,
                label = worker.accountLabel,
                handle = worker.accountHandle,
                activeMacroId = worker.activeMacroId,
                lastUrl = worker.currentUrl
            )
        val encryptedCookies = CookieSnapshotCrypto.encrypt(cookies)
        if (encryptedCookies == null) {
            _snackbarEvents.tryEmit("Impossible de chiffrer les cookies ; aucune session n'a été sauvegardée")
            return
        }
        saveAccountProfile(existing.copy(lastUrl = worker.currentUrl, cookieSnapshot = encryptedCookies))
    }

    fun clearAllWebCookies() {
        runCatching {
            CookieManager.getInstance().removeAllCookies {
                runCatching { CookieManager.getInstance().flush() }
                _snackbarEvents.tryEmit("Cookies navigateur effacés")
            }
        }.onFailure {
            _snackbarEvents.tryEmit("WebView cookies indisponibles")
        }
    }

    fun clearLogs() {
        _logs.value = emptyList()
        OverlayBotEngine.clearLogs()
    }

    fun emitSnackbar(message: String) {
        _snackbarEvents.tryEmit(message)
    }

    fun captureWorkspaceScreenshot(slotIndex: Int = 0) {
        viewModelScope.launch {
            val wv = mainWebViews[slotIndex]
            if (wv == null || wv.width <= 0 || wv.height <= 0) {
                OverlayBotEngine.requestTakeScreenshot()
                _snackbarEvents.tryEmit("Capture système déclenchée")
                return@launch
            }
            val saved = withContext(Dispatchers.IO) {
                runCatching {
                    val bitmap = Bitmap.createBitmap(wv.width, wv.height, Bitmap.Config.ARGB_8888)
                    withContext(Dispatchers.Main) {
                        val canvas = Canvas(bitmap)
                        wv.draw(canvas)
                    }
                    val dir = File(getApplication<Application>().filesDir, "captures").apply { mkdirs() }
                    val ts = System.currentTimeMillis()
                    val stamp = SimpleDateFormat("HHmmss", Locale.getDefault()).format(Date(ts))
                    val file = File(dir, "f20_web_$stamp.png")
                    FileOutputStream(file).use { out ->
                        bitmap.compress(Bitmap.CompressFormat.PNG, 95, out)
                    }
                    val kb = (file.length() / 1024L).coerceAtLeast(1L)
                    bitmap.recycle()
                    CapturedArtifact(
                        id = UUID.randomUUID().toString(),
                        title = "Capture F20 $stamp",
                        uriOrPath = file.absolutePath,
                        isScreenshot = true,
                        timestampMs = ts,
                        sizeLabel = "${kb} Ko"
                    )
                }.getOrNull()
            }
            if (saved != null) {
                val updated = (listOf(saved) + capturedArtifacts.value).take(40)
                repository.saveCapturedArtifacts(updated)
                addLog(slotIndex, MacroLogType.INFO, "Capture enregistrée : ${saved.title}")
                _snackbarEvents.tryEmit("Capture d'écran enregistrée (${saved.sizeLabel})")
            } else {
                _snackbarEvents.tryEmit("Impossible de capturer l'écran")
            }
        }
    }

    fun addPickedArtifact(title: String, uri: Uri, isScreenshot: Boolean) {
        viewModelScope.launch {
            val app = getApplication<Application>()
            val sizeKb = withContext(Dispatchers.IO) {
                runCatching {
                    app.contentResolver.openAssetFileDescriptor(uri, "r")?.use { fd ->
                        (fd.length / 1024L).coerceAtLeast(1L)
                    }
                }.getOrNull()
            }
            val item = CapturedArtifact(
                id = UUID.randomUUID().toString(),
                title = title.ifBlank { if (isScreenshot) "Image sélectionnée" else "Fichier sélectionné" },
                uriOrPath = uri.toString(),
                isScreenshot = isScreenshot,
                timestampMs = System.currentTimeMillis(),
                sizeLabel = sizeKb?.let { "${it} Ko" } ?: "Fichier"
            )
            repository.saveCapturedArtifacts((listOf(item) + capturedArtifacts.value).take(40))
            _snackbarEvents.tryEmit("Fichier ajouté : ${item.title}")

            // If JSON macro rule, offer automatic import
            if (title.endsWith(".json", ignoreCase = true)) {
                val jsonText = withContext(Dispatchers.IO) {
                    runCatching {
                        app.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                    }.getOrNull()
                }
                if (!jsonText.isNullOrBlank()) {
                    val imported = runCatching {
                        Json { ignoreUnknownKeys = true }.decodeFromString<MacroRule>(jsonText)
                    }.getOrNull()
                    if (imported != null) {
                        saveOrUpdateMacroRule(imported.copy(id = "imported_${UUID.randomUUID().toString().take(6)}", isBuiltIn = false))
                    }
                }
            }
        }
    }

    fun removeArtifact(id: String) {
        viewModelScope.launch {
            val target = capturedArtifacts.value.find { it.id == id }
            if (target != null && !target.uriOrPath.startsWith("content://")) {
                withContext(Dispatchers.IO) { runCatching { File(target.uriOrPath).delete() } }
            }
            repository.saveCapturedArtifacts(capturedArtifacts.value.filterNot { it.id == id })
        }
    }

    fun launchQuickApp(app: QuickLaunchApp, adjacent: Boolean = false): Boolean {
        val ctx = getApplication<Application>()
        val pm = ctx.packageManager
        val intent = app.packageNames.firstNotNullOfOrNull { pkg ->
            pm.getLaunchIntentForPackage(pkg)
        }
        val launchIntent = if (intent != null) {
            intent.apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                if (adjacent && Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                    addFlags(Intent.FLAG_ACTIVITY_LAUNCH_ADJACENT or Intent.FLAG_ACTIVITY_MULTIPLE_TASK)
                }
            }
        } else {
            Intent(Intent.ACTION_VIEW, Uri.parse(app.fallbackUrl)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                if (adjacent && Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                    addFlags(Intent.FLAG_ACTIVITY_LAUNCH_ADJACENT)
                }
            }
        }
        return runCatching {
            ctx.startActivity(launchIntent)
            addLog(0, MacroLogType.INFO, "Ouverture appli : ${app.name}")
            true
        }.getOrElse {
            _snackbarEvents.tryEmit("Impossible d'ouvrir ${app.name}")
            false
        }
    }

    fun launchSplitPair(appA: QuickLaunchApp, appB: QuickLaunchApp) {
        viewModelScope.launch {
            launchQuickApp(appA, adjacent = false)
            delay(450L)
            OverlayBotEngine.requestToggleSplitScreen()
            delay(550L)
            launchQuickApp(appB, adjacent = true)
            _snackbarEvents.tryEmit("Split ${appA.name} + ${appB.name} lancé")
        }
    }

    private fun launchWorkerLoop(slotIndex: Int) {
        workerJobs[slotIndex]?.cancel()
        workerJobs[slotIndex] = viewModelScope.launch {
            var tickCounter = 0
            var lastTickAt = System.currentTimeMillis()
            while (true) {
                val now = System.currentTimeMillis()
                val dtSeconds = ((now - lastTickAt).coerceIn(50L, 400L)) / 1000f
                lastTickAt = now

                val worker = _workers.value.getOrNull(slotIndex) ?: break
                if (worker.status != BotRunStatus.ACTIVE) break

                val workerRule = getRuleForWorker(worker)
                if (!workerRule.enabled || !workerRule.hasCommands()) {
                    addLog(slotIndex, MacroLogType.INFO, "Aucune commande à exécuter")
                    stopBot(slotIndex)
                    break
                }
                val ruleGoal = workerRule.targetTasksGoal
                val maxTasks = settings.value.maxTasksPerSession
                if (workerRule.batchSize <= 0 && ruleGoal > 0 && worker.verifiedCount >= ruleGoal) {
                    addLog(slotIndex, MacroLogType.INFO, "Objectif macro atteint ($ruleGoal tâches)")
                    stopBot(slotIndex)
                    break
                }
                if (maxTasks > 0 && (worker.followCount + worker.likeOrCheckCount) >= maxTasks) {
                    addLog(slotIndex, MacroLogType.INFO, "Limite de session atteinte ($maxTasks tâches)")
                    stopBot(slotIndex)
                    break
                }

                tickCounter++
                when (worker.phase) {
                    BotPhase.IDLE, BotPhase.SCANNING -> {
                        val startedLoad = loadingStartedAtMs[slotIndex]
                        val loadElapsedMs = if (startedLoad != null) (now - startedLoad) else Long.MAX_VALUE
                        if (worker.isLoadingPage && loadElapsedMs < 1200L) {
                            if (tickCounter % 5 == 0) {
                                updateWorker(slotIndex) {
                                    it.copy(
                                        statusMessage = "Chargement de la page...",
                                        waveformPoints = pushWavePoint(it.waveformPoints, 0.22f)
                                    )
                                }
                            }
                        } else {
                            val last = lastInspectMs[slotIndex] ?: 0L
                            if (now - last >= 380L) {
                                lastInspectMs[slotIndex] = now
                                val inspected = inspectMainPage(slotIndex)
                                if (inspected != null) {
                                    applyInspection(slotIndex, inspected)
                                    val updated = _workers.value.getOrNull(slotIndex) ?: break
                                    val rule = getRuleForWorker(updated)
                                    val jitter = if (updated.humanJitter) Random.nextFloat() * 0.25f else 0f

                                    when {
                                        inspected.captchaOrLimitHint -> {
                                            addLog(slotIndex, MacroLogType.ERROR, "Captcha ou limite de débit détecté — bot mis en pause")
                                            _snackbarEvents.tryEmit("Captcha/Limite détectée sur C${slotIndex + 1} — intervention requise")
                                            updateWorker(slotIndex) {
                                                it.copy(
                                                    status = BotRunStatus.PAUSED,
                                                    conditionStatus = BotConditionStatus.CAPTCHA_DETECTED,
                                                    statusMessage = "Captcha / Limite détectée • Résolvez puis reprenez",
                                                    waveformPoints = pushWavePoint(it.waveformPoints, 0.08f)
                                                )
                                            }
                                            break
                                        }
                                        inspected.isLoggedOutHint -> {
                                            val errors = updated.consecutiveErrors + 1
                                            if (errors >= 3) {
                                                addLog(slotIndex, MacroLogType.ERROR, "Session déconnectée sur la plateforme")
                                                updateWorker(slotIndex) {
                                                    it.copy(
                                                        status = BotRunStatus.PAUSED,
                                                        conditionStatus = BotConditionStatus.WAITING_LOGIN,
                                                        statusMessage = "Connexion requise • Connectez-vous puis reprenez",
                                                        consecutiveErrors = 0,
                                                        waveformPoints = pushWavePoint(it.waveformPoints, 0.10f)
                                                    )
                                                }
                                                break
                                            } else {
                                                updateWorker(slotIndex) {
                                                    it.copy(
                                                        conditionStatus = BotConditionStatus.WAITING_LOGIN,
                                                        consecutiveErrors = errors,
                                                        statusMessage = "Vérification de session...",
                                                        waveformPoints = pushWavePoint(it.waveformPoints, 0.14f)
                                                    )
                                                }
                                            }
                                        }
                                        inspected.noTasksHint -> {
                                            val waitSec = (inspected.siteCountdownSeconds ?: rule.emptyQueueWaitSeconds)
                                                .coerceIn(4, 600).toFloat()
                                            pendingBatchReset.remove(slotIndex)
                                            reloadAfterCooldown[slotIndex] = rule.autoRefreshOnEmptyQueue
                                            if (!rule.pauseWhenNoTasks && rule.autoRefreshOnEmptyQueue) {
                                                val target = rule.targetUrl.ifBlank { updated.currentUrl }
                                                mainWebViews[slotIndex]?.loadUrl(target)
                                            } else {
                                                addLog(slotIndex, MacroLogType.INFO, "File de tâches vide — pause ${waitSec.toInt()}s")
                                                updateWorker(slotIndex) {
                                                    it.copy(
                                                        phase = BotPhase.COOLDOWN,
                                                        conditionStatus = BotConditionStatus.NO_TASKS_AVAILABLE,
                                                        countdownSeconds = waitSec,
                                                        totalCountdownSeconds = waitSec,
                                                        statusMessage = String.format(Locale.US, "Aucune tâche • Nouvel essai %.0fs", waitSec),
                                                        waveformPoints = pushWavePoint(it.waveformPoints, 0.12f)
                                                    )
                                                }
                                            }
                                        }
                                        hasActedOnCurrentTask[slotIndex] == true && inspected.hasVerifyButton && updated.autoVerify -> {
                                            updateWorker(slotIndex) {
                                                it.copy(
                                                    phase = BotPhase.VERIFYING,
                                                    conditionStatus = BotConditionStatus.VERIFY_PENDING,
                                                    countdownSeconds = 0.12f,
                                                    totalCountdownSeconds = 0.12f,
                                                    statusMessage = "Clic « Vérifier mon abonnement »...",
                                                    waveformPoints = pushWavePoint(it.waveformPoints, 0.76f)
                                                )
                                            }
                                        }
                                        inspected.hasLinkBelowCheckButton -> {
                                            val mainWv = mainWebViews[slotIndex]
                                            if (mainWv != null) {
                                                val linkClicked = clickLinkBelowGreenCheck(
                                                    wv = mainWv,
                                                    targetUrlPattern = rule.targetUrlPattern,
                                                    smoothScroll = rule.smoothScroll
                                                )
                                                if (linkClicked != null) {
                                                    hasActedOnCurrentTask[slotIndex] = true
                                                    addLog(slotIndex, MacroLogType.LINK_FETCHED, "Lien cliqué : « $linkClicked »")
                                                    updateWorker(slotIndex) {
                                                        it.copy(
                                                            conditionStatus = BotConditionStatus.TASK_DETECTED,
                                                            currentTaskType = inspected.taskType,
                                                            currentTaskNetwork = inspected.taskNetwork ?: it.currentTaskNetwork,
                                                            lastExtractedTargetUrl = inspected.targetUrl ?: it.lastExtractedTargetUrl,
                                                            currentTaskCycleStartedAtMs = if (it.currentTaskCycleStartedAtMs == 0L) now else it.currentTaskCycleStartedAtMs,
                                                            statusMessage = "Lien social ouvert...",
                                                            waveformPoints = pushWavePoint(it.waveformPoints, 0.72f)
                                                        )
                                                    }
                                                    delay(300L)
                                                    val afterClick = _workers.value.getOrNull(slotIndex)
                                                    if (afterClick != null && afterClick.activeTargetPage == null && afterClick.phase == BotPhase.SCANNING && !inspected.targetUrl.isNullOrBlank()) {
                                                        val waitLinkMs = (rule.linkDelayMs.coerceAtLeast(300).toLong() + computeJitterMs(rule))
                                                        delay((waitLinkMs - 300L).coerceAtLeast(0L))
                                                        openTargetForWorker(slotIndex, inspected.targetUrl)
                                                    } else {
                                                        lastInspectMs[slotIndex] = System.currentTimeMillis() - 250L
                                                    }
                                                } else if (!inspected.targetUrl.isNullOrBlank()) {
                                                    hasActedOnCurrentTask[slotIndex] = true
                                                    updateWorker(slotIndex) {
                                                        it.copy(
                                                            currentTaskCycleStartedAtMs = if (it.currentTaskCycleStartedAtMs == 0L) now else it.currentTaskCycleStartedAtMs
                                                        )
                                                    }
                                                    openTargetForWorker(slotIndex, inspected.targetUrl)
                                                }
                                            }
                                        }
                                        inspected.hasOpenTaskButton -> {
                                            val mainWv = mainWebViews[slotIndex]
                                            if (mainWv != null) {
                                                hasActedOnCurrentTask.remove(slotIndex)
                                                val netPref = if (rule.networkFilter != com.example.data.NetworkFilter.ALL) {
                                                    rule.networkFilter
                                                } else if (slotIndex == 0) {
                                                    settings.value.selectedNetworkFilter
                                                } else {
                                                    rule.networkFilter
                                                }
                                                val opened = clickTaskBelowFilters(
                                                    wv = mainWv,
                                                    openTaskKeywords = rule.openTaskButtonKeywords,
                                                    preferredNetwork = netPref,
                                                    filterLabel = rule.filterLabel,
                                                    smoothScroll = rule.smoothScroll
                                                )
                                                if (opened != null) {
                                                    addLog(slotIndex, MacroLogType.INFO, "Clic tâche « $opened » sous ${rule.filterLabel.ifBlank { "Meilleure récompense" }}")
                                                    updateWorker(slotIndex) {
                                                        it.copy(
                                                            conditionStatus = BotConditionStatus.TASK_DETECTED,
                                                            currentTaskType = inspected.taskType,
                                                            currentTaskNetwork = inspected.taskNetwork ?: it.currentTaskNetwork,
                                                            currentTaskCycleStartedAtMs = if (it.currentTaskCycleStartedAtMs == 0L) now else it.currentTaskCycleStartedAtMs,
                                                            statusMessage = "« $opened » cliqué • Attente lien...",
                                                            waveformPoints = pushWavePoint(it.waveformPoints, 0.65f)
                                                        )
                                                    }
                                                    // Wait briefly for the modal/step with green checkmark to appear before next inspect
                                                    delay(280L)
                                                    lastInspectMs[slotIndex] = 0L
                                                }
                                            }
                                        }
                                        !inspected.targetUrl.isNullOrBlank() -> {
                                            val target = inspected.targetUrl
                                            val alreadyFailedHere = target in updated.recentlyProcessedUrls &&
                                                updated.retryCountForCurrentTask >= rule.maxRetriesPerTask
                                            if (alreadyFailedHere && updated.autoSkipBroken && inspected.hasSkipButton) {
                                                executeSkipStep(slotIndex)
                                            } else {
                                                hasActedOnCurrentTask[slotIndex] = true
                                                val baseLinkMs = maxOf(updated.linkDelaySeconds * 1000, rule.linkDelayMs).toLong()
                                                val delaySec = ((baseLinkMs + computeJitterMs(rule)) / 1000f).coerceAtLeast(0.4f)
                                                val label = extractHandleFromUrl(target)
                                                updateWorker(slotIndex) {
                                                    it.copy(
                                                        phase = BotPhase.COUNTDOWN_FETCH,
                                                        conditionStatus = BotConditionStatus.TASK_DETECTED,
                                                        currentTaskType = inspected.taskType,
                                                        currentTaskNetwork = inspected.taskNetwork ?: it.currentTaskNetwork,
                                                        countdownSeconds = delaySec,
                                                        totalCountdownSeconds = delaySec,
                                                        consecutiveErrors = 0,
                                                        lastExtractedTargetUrl = target,
                                                        lastExtractedTargetHandle = label,
                                                        currentTaskCycleStartedAtMs = if (it.currentTaskCycleStartedAtMs == 0L) now else it.currentTaskCycleStartedAtMs,
                                                        statusMessage = formatFetchCountdown(delaySec, inspected.taskType),
                                                        waveformPoints = pushWavePoint(it.waveformPoints, 0.52f)
                                                    )
                                                }
                                            }
                                        }
                                        inspected.hasVerifyButton && updated.autoVerify -> {
                                            updateWorker(slotIndex) {
                                                it.copy(
                                                    phase = BotPhase.VERIFYING,
                                                    conditionStatus = BotConditionStatus.VERIFY_PENDING,
                                                    countdownSeconds = 0.15f,
                                                    totalCountdownSeconds = 0.15f,
                                                    statusMessage = "Vérification de la tâche...",
                                                    waveformPoints = pushWavePoint(it.waveformPoints, 0.62f)
                                                )
                                            }
                                        }
                                        else -> {
                                            val mainWv = mainWebViews[slotIndex]
                                            var openedFirst: String? = null
                                            if (mainWv != null) {
                                                hasActedOnCurrentTask.remove(slotIndex)
                                                val netPref = if (rule.networkFilter != com.example.data.NetworkFilter.ALL) {
                                                    rule.networkFilter
                                                } else if (slotIndex == 0) {
                                                    settings.value.selectedNetworkFilter
                                                } else {
                                                    rule.networkFilter
                                                }
                                                openedFirst = clickTaskBelowFilters(
                                                    wv = mainWv,
                                                    openTaskKeywords = rule.openTaskButtonKeywords,
                                                    preferredNetwork = netPref,
                                                    filterLabel = rule.filterLabel,
                                                    smoothScroll = rule.smoothScroll
                                                )
                                            }
                                            if (openedFirst != null) {
                                                addLog(slotIndex, MacroLogType.INFO, "Clic 1ère tâche « $openedFirst » sous Meilleure récompense")
                                                updateWorker(slotIndex) {
                                                    it.copy(
                                                        conditionStatus = BotConditionStatus.TASK_DETECTED,
                                                        currentTaskType = inspected.taskType,
                                                        currentTaskNetwork = inspected.taskNetwork ?: it.currentTaskNetwork,
                                                        currentTaskCycleStartedAtMs = if (it.currentTaskCycleStartedAtMs == 0L) now else it.currentTaskCycleStartedAtMs,
                                                        statusMessage = "1ère tâche « $openedFirst » cliquée • Ouverture...",
                                                        waveformPoints = pushWavePoint(it.waveformPoints, 0.65f)
                                                    )
                                                }
                                                delay(260L)
                                                lastInspectMs[slotIndex] = 0L
                                            } else {
                                                if (mainWv != null && tickCounter % 4 == 1) {
                                                    evaluateJs(mainWv, MacroJsScripts.buildScrollToTaskScript(smoothScroll = rule.smoothScroll))
                                                }
                                                updateWorker(slotIndex) {
                                                    it.copy(
                                                        conditionStatus = BotConditionStatus.READY,
                                                        statusMessage = "Sélection 1ère tâche (Meilleure récompense)...",
                                                        waveformPoints = pushWavePoint(it.waveformPoints, 0.24f + Random.nextFloat() * 0.08f)
                                                    )
                                                }
                                            }
                                        }
                                    }
                                } else {
                                    updateWorker(slotIndex) {
                                        it.copy(waveformPoints = pushWavePoint(it.waveformPoints, 0.12f))
                                    }
                                }
                            } else if (tickCounter % 5 == 0) {
                                updateWorker(slotIndex) {
                                    it.copy(waveformPoints = pushWavePoint(it.waveformPoints, 0.18f + Random.nextFloat() * 0.1f))
                                }
                            }
                        }
                    }

                    BotPhase.COUNTDOWN_FETCH -> {
                        val nextCd = (worker.countdownSeconds - dtSeconds).coerceAtLeast(0f)
                        if (nextCd > 0.02f) {
                            updateWorker(slotIndex) {
                                it.copy(
                                    countdownSeconds = nextCd,
                                    statusMessage = formatFetchCountdown(nextCd, it.currentTaskType),
                                    waveformPoints = if (tickCounter % 2 == 0) {
                                        pushWavePoint(
                                            it.waveformPoints,
                                            0.30f + 0.18f * abs(kotlin.math.sin(tickCounter * 0.6f))
                                        )
                                    } else it.waveformPoints
                                )
                            }
                        } else {
                            val targetUrl = worker.lastExtractedTargetUrl
                            if (!targetUrl.isNullOrBlank()) {
                                openTargetForWorker(slotIndex, targetUrl)
                            } else {
                                updateWorker(slotIndex) {
                                    it.copy(phase = BotPhase.SCANNING, statusMessage = "Lien introuvable, nouvelle analyse...")
                                }
                            }
                        }
                    }

                    BotPhase.OPENING_TARGET, BotPhase.WAITING_ACTION -> {
                        val elapsedTargetMs = targetOpenedAtMs[slotIndex]?.let { now - it } ?: 0L
                        val targetPage = worker.activeTargetPage
                        val targetWorker = targetPage?.let { _workers.value.getOrNull(it.pageIndex) }
                        val waitingForTargetLoadOrClick = targetPage != null &&
                            !worker.targetSheetAutoClicked &&
                            elapsedTargetMs < 12_000L

                        if (waitingForTargetLoadOrClick) {
                            val holdMsg = if (targetWorker?.isLoadingPage == true || worker.targetSheetLoading) {
                                "Chargement ${targetPage?.shortLabel ?: "cible"}..."
                            } else {
                                "Auto-clic sur ${targetPage?.shortLabel ?: "cible"}..."
                            }
                            if (tickCounter % 3 == 0 || worker.statusMessage != holdMsg) {
                                updateWorker(slotIndex) {
                                    it.copy(
                                        statusMessage = holdMsg,
                                        waveformPoints = pushWavePoint(
                                            it.waveformPoints,
                                            0.46f + 0.16f * abs(kotlin.math.sin(tickCounter * 0.7f))
                                        )
                                    )
                                }
                            }
                        } else {
                            val nextCd = (worker.countdownSeconds - dtSeconds).coerceAtLeast(0f)
                            if (nextCd > 0.02f) {
                                val originLabel = WorkspacePage.fromPageIndex(slotIndex).shortLabel
                                val msg = if (worker.targetSheetAutoClicked) {
                                    String.format(Locale.US, "%s ✓ • Retour %s %.1fs", targetPage?.shortLabel ?: "Tâche", originLabel, nextCd)
                                } else {
                                    String.format(Locale.US, "Retour %s & Vérif %.1fs", originLabel, nextCd)
                                }
                                updateWorker(slotIndex) {
                                    it.copy(
                                        countdownSeconds = nextCd,
                                        statusMessage = msg,
                                        waveformPoints = if (tickCounter % 3 == 0) {
                                            pushWavePoint(
                                                it.waveformPoints,
                                                0.62f + 0.25f * abs(kotlin.math.sin(tickCounter * 0.9f))
                                            )
                                        } else it.waveformPoints
                                    )
                                }
                            } else {
                                targetActionJobs[slotIndex]?.cancel()
                                targetOpenedAtMs.remove(slotIndex)
                                hasActedOnCurrentTask[slotIndex] = true
                                if (targetPage != null) {
                                    updateWorker(targetPage.pageIndex) {
                                        it.copy(pendingReturnOriginSlot = null, statusMessage = "Page ${targetPage.title} prête")
                                    }
                                    val originPage = WorkspacePage.fromPageIndex(slotIndex)
                                    val useSecondary = settings.value.isSplitScreen && _secondaryWorkspacePage.value == targetPage
                                    selectWorkspacePage(originPage, secondaryPane = useSecondary)
                                }
                                val switchWaitSec = if (workerRule.switchBackDelayMs > 0) {
                                    ((workerRule.switchBackDelayMs.toLong() + computeJitterMs(workerRule)) / 1000f)
                                        .coerceAtLeast(0.25f)
                                } else {
                                    0.22f
                                }
                                updateWorker(slotIndex) {
                                    it.copy(
                                        isTargetSheetOpen = false,
                                        activeTargetPage = null,
                                        targetSheetUrl = null,
                                        targetSheetAutoClicked = false,
                                        phase = BotPhase.VERIFYING,
                                        conditionStatus = BotConditionStatus.VERIFY_PENDING,
                                        countdownSeconds = switchWaitSec,
                                        totalCountdownSeconds = switchWaitSec,
                                        statusMessage = "Retour ${WorkspacePage.fromPageIndex(slotIndex).shortLabel} -> Vérification..."
                                    )
                                }
                            }
                        }
                    }

                    BotPhase.VERIFYING -> {
                        val nextCd = (worker.countdownSeconds - dtSeconds).coerceAtLeast(0f)
                        if (nextCd > 0.02f) {
                            updateWorker(slotIndex) { it.copy(countdownSeconds = nextCd) }
                        } else {
                            executeVerifyStep(slotIndex)
                        }
                    }

                    BotPhase.COOLDOWN -> {
                        val nextCd = (worker.countdownSeconds - dtSeconds).coerceAtLeast(0f)
                        if (nextCd > 0.02f) {
                            val isBatchPause = pendingBatchReset[slotIndex] == true
                            val prefix = when {
                                isBatchPause -> "Pause lot (${workerRule.batchSize})"
                                worker.conditionStatus == BotConditionStatus.NO_TASKS_AVAILABLE -> "File vide • Actualisation"
                                workerRule.averageSecondsPerTask > 0 -> "Cadence ~${workerRule.averageSecondsPerTask}s • Prochaine"
                                else -> "Relance lien"
                            }
                            updateWorker(slotIndex) {
                                it.copy(
                                    countdownSeconds = nextCd,
                                    statusMessage = String.format(Locale.US, "%s dans : %.1fs", prefix, nextCd)
                                )
                            }
                        } else {
                            val isBatchReset = pendingBatchReset.remove(slotIndex) == true
                            val shouldReload = reloadAfterCooldown.remove(slotIndex) == true || isBatchReset
                            val rule = getRuleForWorker(worker)
                            if (shouldReload) {
                                val target = rule.targetUrl.ifBlank { worker.currentUrl }
                                loadingStartedAtMs[slotIndex] = System.currentTimeMillis()
                                mainWebViews[slotIndex]?.loadUrl(target)
                                lastInspectMs.remove(slotIndex)
                                if (isBatchReset) {
                                    delay(rule.reloadAfterBatchWaitMs.coerceAtLeast(500).toLong())
                                }
                            }
                            updateWorker(slotIndex) {
                                it.copy(
                                    phase = BotPhase.SCANNING,
                                    conditionStatus = BotConditionStatus.READY,
                                    batchCompletedCount = if (isBatchReset) 0 else it.batchCompletedCount,
                                    currentTaskCycleStartedAtMs = 0L,
                                    statusMessage = when {
                                        isBatchReset && rule.batchSize > 0 ->
                                            "Nouveau lot (0/${rule.batchSize}) • Clic 1ère tâche..."
                                        shouldReload -> "Relance du lien des tâches..."
                                        else -> "Sélection 1ère tâche suivante..."
                                    },
                                    lastExtractedTargetUrl = null
                                )
                            }
                        }
                    }
                }
                delay(100L)
            }
        }
    }

    private fun resolveSocialTargetPage(targetUrl: String, worker: BotWorkerState): WorkspacePage {
        val byUrl = WorkspacePage.fromTargetUrl(targetUrl)?.takeIf { !it.isTaskSource }
        if (byUrl != null) return byUrl
        val rule = getRuleForWorker(worker)
        return if (worker.currentTaskNetwork.equals("TikTok", ignoreCase = true) ||
            rule.networkFilter == com.example.data.NetworkFilter.TIKTOK
        ) {
            WorkspacePage.TIKTOK
        } else {
            WorkspacePage.INSTAGRAM
        }
    }

    private suspend fun openTargetForWorker(slotIndex: Int, targetUrl: String) {
        val worker = _workers.value.getOrNull(slotIndex) ?: return
        val handle = extractHandleFromUrl(targetUrl) ?: targetUrl.take(36)
        addLog(slotIndex, MacroLogType.LINK_FETCHED, "Lien récupéré (${worker.currentTaskType.shortLabel}) : $handle")
        hasActedOnCurrentTask[slotIndex] = true
        targetOpenedAtMs[slotIndex] = System.currentTimeMillis()

        val waitSec = worker.verifyDelaySeconds.toFloat().coerceAtLeast(1.0f)
        if (settings.value.linkOpenMode == LinkOpenMode.IN_APP_DRAWER) {
            val targetPage = resolveSocialTargetPage(targetUrl, worker)
            val targetSlot = targetPage.pageIndex
            val originPage = WorkspacePage.fromPageIndex(slotIndex)
            val useSecondary = settings.value.isSplitScreen && _secondaryWorkspacePage.value == originPage

            updateWorker(slotIndex) {
                it.copy(
                    phase = BotPhase.WAITING_ACTION,
                    countdownSeconds = waitSec,
                    totalCountdownSeconds = waitSec,
                    isTargetSheetOpen = false,
                    activeTargetPage = targetPage,
                    targetSheetUrl = targetUrl,
                    targetSheetTitle = handle,
                    targetSheetLoading = true,
                    targetSheetAutoClicked = false,
                    statusMessage = "Bascule ${originPage.shortLabel} -> ${targetPage.shortLabel} ($handle)",
                    waveformPoints = pushWavePoint(it.waveformPoints, 0.88f)
                )
            }
            updateWorker(targetSlot) {
                it.copy(
                    currentUrl = targetUrl,
                    isLoadingPage = true,
                    pendingReturnOriginSlot = slotIndex,
                    statusMessage = "${worker.currentTaskType.shortLabel} $handle (${originPage.shortLabel})"
                )
            }
            selectWorkspacePage(targetPage, secondaryPane = useSecondary)
            mainWebViews[targetSlot]?.let { targetWv ->
                com.example.ui.components.applyWebViewModeSettings(
                    targetWv,
                    isDesktopMode = settings.value.isDesktopFor(targetPage),
                    url = targetUrl
                )
                targetWv.loadUrl(targetUrl)
            }
            startTargetObservation(originSlot = slotIndex, targetSlot = targetSlot)
        } else {
            _externalUrlEvents.tryEmit(targetUrl)
            updateWorker(slotIndex) {
                it.copy(
                    phase = BotPhase.WAITING_ACTION,
                    countdownSeconds = waitSec,
                    totalCountdownSeconds = waitSec,
                    statusMessage = String.format(Locale.US, "App externe ouverte (%.1fs)", waitSec),
                    waveformPoints = pushWavePoint(it.waveformPoints, 0.85f)
                )
            }
        }
    }

    /**
     * Polls the dedicated TikTok or Instagram main WebView page directly (no floating popup) so we:
     * 1) Immediately detect broken/deleted/private pages, switch back to PR/Turbo, and auto-skip
     * 2) Detect login-required wall on TikTok/Instagram and pause cleanly on that page for sign-in
     * 3) Detect "Already Following / Already Liked" and switch back to PR/Turbo to verify
     * 4) Click Follow or Like action button matching the microtask type, then switch back to verify
     */
    private fun startTargetObservation(originSlot: Int, targetSlot: Int) {
        targetActionJobs[originSlot]?.cancel()
        targetActionJobs[originSlot] = viewModelScope.launch {
            val targetPage = WorkspacePage.fromPageIndex(targetSlot)
            val originPage = WorkspacePage.fromPageIndex(originSlot)
            repeat(34) { attempt ->
                val worker = _workers.value.getOrNull(originSlot) ?: return@launch
                if (worker.activeTargetPage != targetPage || worker.targetSheetAutoClicked) return@launch
                val targetWv = mainWebViews[targetSlot]
                if (targetWv == null) {
                    delay(240L)
                    return@repeat
                }

                val rule = getRuleForWorker(worker)
                val result = inspectAndActOnTarget(
                    wv = targetWv,
                    taskType = worker.currentTaskType,
                    followKeywords = rule.actionButtonKeywords,
                    likeKeywords = rule.likeButtonKeywords,
                    autoAct = worker.autoFollowInTarget,
                    smoothScroll = rule.smoothScroll
                )

                if (result != null && result.isLoaded) {
                    when {
                        result.isBrokenOrUnavailable -> {
                            addLog(originSlot, MacroLogType.SKIPPED, "Cible indisponible (${result.reason ?: "404"})")
                            updateWorker(targetSlot) { it.copy(pendingReturnOriginSlot = null) }
                            updateWorker(originSlot) {
                                it.copy(
                                    conditionStatus = BotConditionStatus.TARGET_BROKEN,
                                    isTargetSheetOpen = false,
                                    activeTargetPage = null,
                                    targetSheetUrl = null,
                                    targetSheetAutoClicked = false,
                                    statusMessage = "Lien cible cassé • Retour ${originPage.shortLabel}..."
                                )
                            }
                            selectWorkspacePage(originPage)
                            if (worker.autoSkipBroken) {
                                delay(220L)
                                executeSkipStep(originSlot)
                            }
                            return@launch
                        }
                        result.isLoginRequired -> {
                            addLog(originSlot, MacroLogType.ERROR, "Connexion requise sur ${targetPage.title}")
                            _snackbarEvents.tryEmit("Connectez-vous sur la page ${targetPage.title} puis reprenez")
                            workerJobs[originSlot]?.cancel()
                            updateWorker(originSlot) {
                                it.copy(
                                    status = BotRunStatus.PAUSED,
                                    conditionStatus = BotConditionStatus.WAITING_LOGIN,
                                    statusMessage = "Connexion requise sur ${targetPage.shortLabel}"
                                )
                            }
                            return@launch
                        }
                        result.isAlreadyCompleted -> {
                            val postPauseSec = ((rule.returnDelayMs.coerceAtLeast(1000).toLong() + computeJitterMs(rule)) / 1000f)
                            addLog(originSlot, MacroLogType.ACTION_CLICKED, "Action déjà effectuée (${result.reason ?: "suivi"})")
                            updateWorker(originSlot) {
                                it.copy(
                                    targetSheetAutoClicked = true,
                                    countdownSeconds = postPauseSec,
                                    totalCountdownSeconds = postPauseSec,
                                    statusMessage = String.format(Locale.US, "Suivi(e) ✓ • Retour %s %.1fs", originPage.shortLabel, postPauseSec),
                                    waveformPoints = pushWavePoint(it.waveformPoints, 0.92f)
                                )
                            }
                            return@launch
                        }
                        !result.clickedActionLabel.isNullOrBlank() -> {
                            val label = result.clickedActionLabel
                            val postPauseSec = ((rule.returnDelayMs.coerceAtLeast(1000).toLong() + computeJitterMs(rule)) / 1000f)
                            addLog(originSlot, MacroLogType.ACTION_CLICKED, "Action auto (${targetPage.shortLabel}) : « $label »")
                            updateWorker(originSlot) {
                                it.copy(
                                    targetSheetAutoClicked = true,
                                    countdownSeconds = postPauseSec,
                                    totalCountdownSeconds = postPauseSec,
                                    followCount = it.followCount + 1,
                                    likeOrCheckCount = it.likeOrCheckCount + 1,
                                    statusMessage = String.format(Locale.US, "« %s » cliqué • Retour %s %.1fs", label, originPage.shortLabel, postPauseSec),
                                    waveformPoints = pushWavePoint(it.waveformPoints, 0.96f)
                                )
                            }
                            persistStatsIncrement(follows = 1, checks = 0, skipped = 0, earnings = 0.0)
                            return@launch
                        }
                    }
                }
                if (attempt < 33) delay(250L)
            }
        }
    }

    private suspend fun executeVerifyStep(slotIndex: Int) {
        val worker = _workers.value.getOrNull(slotIndex) ?: return
        val mainWv = mainWebViews[slotIndex]
        if (mainWv == null) {
            updateWorker(slotIndex) { it.copy(phase = BotPhase.SCANNING) }
            return
        }
        val rule = getRuleForWorker(worker)
        val prevBalance = worker.detectedBalanceUsd
        val prevTaskUrl = worker.lastExtractedTargetUrl

        var clicked = clickVerifyAboveCancel(mainWv, rule.verifyButtonKeywords, smoothScroll = rule.smoothScroll)
        if (clicked == null) {
            scrollToTask(slotIndex)
            delay(220L)
            clicked = clickVerifyAboveCancel(mainWv, rule.verifyButtonKeywords, smoothScroll = rule.smoothScroll)
        }
        if (clicked != null) {
            val verifyClickedAt = System.currentTimeMillis()
            addLog(slotIndex, MacroLogType.INFO, "Clic auto sur « $clicked »")
            updateWorker(slotIndex) {
                it.copy(
                    conditionStatus = BotConditionStatus.VERIFY_PENDING,
                    statusMessage = "Validation de la tâche...",
                    waveformPoints = pushWavePoint(it.waveformPoints, 0.98f)
                )
            }

            // Adaptive polling for verification response
            var confirmed = false
            var explicitlyFailed = false
            var latestInspection: PageInspectionResult? = null

            for (poll in 0 until 12) {
                delay(240L)
                val after = inspectMainPage(slotIndex)
                latestInspection = after
                if (after != null) {
                    val newBalance = after.balanceUsd
                    val balanceIncreased = newBalance != null && prevBalance > 0.0 && newBalance > prevBalance
                    val taskChanged = after.targetUrl != null && after.targetUrl != prevTaskUrl
                    val verifyDisappeared = !after.hasVerifyButton && !after.verifyFailedHint

                    if (after.verifySucceededHint || balanceIncreased || taskChanged || (poll >= 1 && verifyDisappeared)) {
                        confirmed = true
                        break
                    }
                    if (after.verifyFailedHint) {
                        explicitlyFailed = true
                        break
                    }
                }
            }

            if (confirmed) {
                hasActedOnCurrentTask.remove(slotIndex)
                if (rule.verifyWaitAfterMs > 0) {
                    val desiredWaitMs = rule.verifyWaitAfterMs.toLong() + computeJitterMs(rule)
                    val elapsedVerify = System.currentTimeMillis() - verifyClickedAt
                    val remainingVerifyWait = (desiredWaitMs - elapsedVerify).coerceAtLeast(0L)
                    if (remainingVerifyWait > 0L) delay(remainingVerifyWait)
                }

                val newBalance = latestInspection?.balanceUsd
                val balanceDelta = if (newBalance != null && prevBalance > 0.0 && newBalance > prevBalance) {
                    newBalance - prevBalance
                } else {
                    0.0
                }
                val reward = if (balanceDelta > 0.0) balanceDelta else worker.detectedRewardUsd
                val nextVerified = worker.verifiedCount + 1
                val nextBatchCount = worker.batchCompletedCount + 1
                val nextEarnings = worker.sessionEarningsUsd + reward
                val nextProcessed = if (prevTaskUrl != null) {
                    (worker.recentlyProcessedUrls + prevTaskUrl).takeLastSet(30)
                } else worker.recentlyProcessedUrls

                val now = System.currentTimeMillis()
                val handleLabel = worker.lastExtractedTargetHandle ?: rule.platform.displayName
                val validatedRecord = ValidatedTaskRecord(
                    id = UUID.randomUUID().toString(),
                    platformName = rule.platform.displayName,
                    network = worker.currentTaskNetwork ?: "Social",
                    taskType = worker.currentTaskType,
                    targetHandle = handleLabel,
                    verifiedAtMs = now,
                    durationSec = worker.lastTaskDurationSec,
                    rewardUsd = reward
                )
                _inAppValidatedTasks.update { curr -> (listOf(validatedRecord) + curr).take(100) }
                if (currentUserId.isNotBlank()) {
                    viewModelScope.launch {
                        syncRepository.logValidatedTask(currentUserId, validatedRecord)
                    }
                }

                // Step 6: Click "Tâche suivante" if configured before pacing / batch check
                var clickedNextTaskBtn = false
                val batchFinished = rule.batchSize > 0 && nextBatchCount >= rule.batchSize
                if (!batchFinished && rule.postVerifyNextDelayMs > 0) {
                    val nextBtnKeys = (rule.skipButtonKeywords + listOf("Tâche suivante")).distinct()
                    val clickedNext = clickInWebView(mainWv, nextBtnKeys, smoothScroll = rule.smoothScroll)
                    if (clickedNext != null) {
                        clickedNextTaskBtn = true
                        addLog(slotIndex, MacroLogType.INFO, "Clic auto sur « $clickedNext »")
                        delay(rule.postVerifyNextDelayMs.toLong() + computeJitterMs(rule))
                    }
                }

                val cycleElapsedMs = if (worker.currentTaskCycleStartedAtMs > 0L) {
                    (System.currentTimeMillis() - worker.currentTaskCycleStartedAtMs).coerceAtLeast(0L)
                } else {
                    0L
                }
                val remainingPaceMs = if (!batchFinished && rule.averageSecondsPerTask > 0) {
                    val jitterSign = if (Random.nextBoolean()) 1L else -1L
                    val paceJitter = if (rule.taskPaceJitterMs > 0) {
                        Random.nextLong(0L, rule.taskPaceJitterMs.toLong() + 1L) * jitterSign
                    } else 0L
                    val targetCycleMs = (rule.averageSecondsPerTask.toLong() * 1000L + paceJitter).coerceAtLeast(1000L)
                    (targetCycleMs - cycleElapsedMs).coerceAtLeast(0L)
                } else {
                    0L
                }

                val shouldRelaunchNow = (settings.value.relaunchLinkOnReturn || rule.relaunchLinkOnReturn) && !clickedNextTaskBtn
                when {
                    batchFinished && rule.pauseBetweenBatchesSec > 0 -> {
                        val batchPauseSec = rule.pauseBetweenBatchesSec.coerceAtLeast(5).toFloat()
                        reloadAfterCooldown[slotIndex] = true
                        pendingBatchReset[slotIndex] = true
                        updateWorker(slotIndex) {
                            it.copy(
                                phase = BotPhase.COOLDOWN,
                                conditionStatus = BotConditionStatus.RATE_LIMITED,
                                countdownSeconds = batchPauseSec,
                                totalCountdownSeconds = batchPauseSec,
                                verifiedCount = nextVerified,
                                batchCompletedCount = nextBatchCount,
                                currentTaskCycleStartedAtMs = 0L,
                                likeOrCheckCount = it.likeOrCheckCount + 1,
                                sessionEarningsUsd = nextEarnings,
                                detectedBalanceUsd = newBalance ?: (it.detectedBalanceUsd + reward),
                                consecutiveErrors = 0,
                                retryCountForCurrentTask = 0,
                                lastExtractedTargetUrl = null,
                                recentlyProcessedUrls = nextProcessed,
                                statusMessage = "Lot ${rule.batchSize}/${rule.batchSize} terminé • Pause ${batchPauseSec.toInt()}s",
                                waveformPoints = pushWavePoint(it.waveformPoints, 1.0f)
                            )
                        }
                        addLog(
                            slotIndex = slotIndex,
                            type = MacroLogType.VERIFY_OK,
                            message = "Lot ${rule.batchSize} terminé -> pause ${batchPauseSec.toInt()}s puis rechargement du lien",
                            amountUsd = reward
                        )
                    }
                    remainingPaceMs >= 800L -> {
                        val paceSec = remainingPaceMs / 1000f
                        reloadAfterCooldown[slotIndex] = shouldRelaunchNow
                        pendingBatchReset.remove(slotIndex)
                        updateWorker(slotIndex) {
                            it.copy(
                                phase = BotPhase.COOLDOWN,
                                conditionStatus = BotConditionStatus.READY,
                                countdownSeconds = paceSec,
                                totalCountdownSeconds = paceSec,
                                verifiedCount = nextVerified,
                                batchCompletedCount = nextBatchCount,
                                currentTaskCycleStartedAtMs = 0L,
                                likeOrCheckCount = it.likeOrCheckCount + 1,
                                sessionEarningsUsd = nextEarnings,
                                detectedBalanceUsd = newBalance ?: (it.detectedBalanceUsd + reward),
                                consecutiveErrors = 0,
                                retryCountForCurrentTask = 0,
                                lastExtractedTargetUrl = null,
                                recentlyProcessedUrls = nextProcessed,
                                statusMessage = String.format(
                                    Locale.US,
                                    "Validé (%d/%d) • Cadence ~%ds (%.1fs)",
                                    nextBatchCount,
                                    rule.batchSize.takeIf { b -> b > 0 } ?: rule.targetTasksGoal,
                                    rule.averageSecondsPerTask,
                                    paceSec
                                ),
                                waveformPoints = pushWavePoint(it.waveformPoints, 1.0f)
                            )
                        }
                        addLog(
                            slotIndex = slotIndex,
                            type = MacroLogType.VERIFY_OK,
                            message = "Tâche validée ($handleLabel) • Cadence ~${rule.averageSecondsPerTask}s/tâche",
                            amountUsd = reward
                        )
                    }
                    else -> {
                        if (shouldRelaunchNow) {
                            val startUrl = rule.targetUrl.ifBlank { worker.currentUrl }
                            loadingStartedAtMs[slotIndex] = System.currentTimeMillis()
                            mainWebViews[slotIndex]?.loadUrl(startUrl)
                            lastInspectMs.remove(slotIndex)
                        }
                        updateWorker(slotIndex) {
                            it.copy(
                                phase = if (shouldRelaunchNow || clickedNextTaskBtn) BotPhase.SCANNING else BotPhase.COOLDOWN,
                                conditionStatus = BotConditionStatus.READY,
                                isLoadingPage = if (shouldRelaunchNow) true else it.isLoadingPage,
                                countdownSeconds = if (shouldRelaunchNow || clickedNextTaskBtn) 0f else 1.0f,
                                totalCountdownSeconds = 1.0f,
                                verifiedCount = nextVerified,
                                batchCompletedCount = nextBatchCount,
                                currentTaskCycleStartedAtMs = 0L,
                                likeOrCheckCount = it.likeOrCheckCount + 1,
                                sessionEarningsUsd = nextEarnings,
                                detectedBalanceUsd = newBalance ?: (it.detectedBalanceUsd + reward),
                                consecutiveErrors = 0,
                                retryCountForCurrentTask = 0,
                                lastExtractedTargetUrl = null,
                                recentlyProcessedUrls = nextProcessed,
                                statusMessage = if (shouldRelaunchNow) {
                                    String.format(Locale.US, "Validé ! +$%.4f • Relance lien...", reward)
                                } else {
                                    String.format(Locale.US, "Validé ! +$%.4f", reward)
                                },
                                waveformPoints = pushWavePoint(it.waveformPoints, 1.0f)
                            )
                        }
                        addLog(
                            slotIndex = slotIndex,
                            type = MacroLogType.VERIFY_OK,
                            message = if (clickedNextTaskBtn) {
                                "Tâche validée ($handleLabel) -> Tâche suivante"
                            } else {
                                "Tâche validée ($handleLabel) -> Relance lien de départ"
                            },
                            amountUsd = reward
                        )
                    }
                }
                persistStatsIncrement(follows = 0, checks = 1, skipped = 0, earnings = reward)
            } else {
                val retries = worker.retryCountForCurrentTask + 1
                if (explicitlyFailed) {
                    addLog(slotIndex, MacroLogType.ERROR, "Vérif refusée (${latestInspection?.visibleErrorMessage ?: "non détecté"})")
                }
                if (retries >= rule.maxRetriesPerTask && worker.autoSkipBroken) {
                    executeSkipStep(slotIndex)
                } else if (explicitlyFailed && !prevTaskUrl.isNullOrBlank() && retries < rule.maxRetriesPerTask) {
                    // Retry opening target to perform the action again
                    updateWorker(slotIndex) {
                        it.copy(
                            conditionStatus = BotConditionStatus.VERIFY_FAILED_RETRY,
                            retryCountForCurrentTask = retries,
                            statusMessage = "Non validé • Nouvelle tentative..."
                        )
                    }
                    openTargetForWorker(slotIndex, prevTaskUrl)
                } else {
                    updateWorker(slotIndex) {
                        it.copy(
                            phase = BotPhase.COOLDOWN,
                            conditionStatus = BotConditionStatus.VERIFY_FAILED_RETRY,
                            countdownSeconds = 1.8f,
                            totalCountdownSeconds = 1.8f,
                            retryCountForCurrentTask = retries,
                            statusMessage = "En attente de confirmation...",
                            waveformPoints = pushWavePoint(it.waveformPoints, 0.35f)
                        )
                    }
                }
            }
        } else {
            val errors = worker.consecutiveErrors + 1
            if (worker.autoSkipBroken && errors >= 2) {
                executeSkipStep(slotIndex)
            } else {
                updateWorker(slotIndex) {
                    it.copy(
                        phase = BotPhase.COOLDOWN,
                        conditionStatus = BotConditionStatus.VERIFY_FAILED_RETRY,
                        countdownSeconds = 1.4f,
                        totalCountdownSeconds = 1.4f,
                        consecutiveErrors = errors,
                        statusMessage = "Bouton Vérifier non trouvé",
                        waveformPoints = pushWavePoint(it.waveformPoints, 0.2f)
                    )
                }
            }
        }
    }

    private suspend fun executeSkipStep(slotIndex: Int) {
        val worker = _workers.value.getOrNull(slotIndex) ?: return
        val mainWv = mainWebViews[slotIndex] ?: return
        val rule = getRuleForWorker(worker)
        val skippedLabel = clickInWebView(mainWv, rule.skipButtonKeywords)
        val prevUrl = worker.lastExtractedTargetUrl
        val nextProcessed = if (prevUrl != null) {
            (worker.recentlyProcessedUrls + prevUrl).takeLastSet(30)
        } else worker.recentlyProcessedUrls

        updateWorker(slotIndex) {
            it.copy(
                phase = BotPhase.COOLDOWN,
                conditionStatus = BotConditionStatus.READY,
                countdownSeconds = 1.3f,
                totalCountdownSeconds = 1.3f,
                skippedCount = it.skippedCount + 1,
                retryCountForCurrentTask = 0,
                consecutiveErrors = 0,
                lastExtractedTargetUrl = null,
                recentlyProcessedUrls = nextProcessed,
                statusMessage = if (skippedLabel != null) "Tâche passée ($skippedLabel)" else "Tâche ignorée",
                waveformPoints = pushWavePoint(it.waveformPoints, 0.3f)
            )
        }
        addLog(slotIndex, MacroLogType.SKIPPED, "Tâche ignorée (${skippedLabel ?: "condition non remplie"})")
        persistStatsIncrement(follows = 0, checks = 0, skipped = 1, earnings = 0.0)
    }

    private suspend fun inspectMainPage(slotIndex: Int): PageInspectionResult? {
        val wv = mainWebViews[slotIndex] ?: return null
        val worker = _workers.value.getOrNull(slotIndex) ?: return null
        val rule = getRuleForWorker(worker)
        val js = MacroJsScripts.buildInspectPageScript(
            targetUrlPattern = rule.targetUrlPattern,
            verifyKeywords = rule.verifyButtonKeywords,
            skipKeywords = rule.skipButtonKeywords,
            actionKeywords = rule.actionButtonKeywords,
            openTaskKeywords = rule.openTaskButtonKeywords,
            emptyStateMarkers = rule.emptyStateMarkers,
            filterLabel = rule.filterLabel,
            accountFilter = rule.accountFilter
        )
        val raw = evaluateJs(wv, js) ?: return null
        return runCatching {
            val unescaped = JSONObject("{\"v\":$raw}").getString("v")
            val obj = JSONObject(unescaped)
            if (obj.has("error")) return@runCatching null
            val rawType = obj.optString("taskType", "FOLLOW")
            val parsedType = runCatching { TaskActionType.valueOf(rawType) }.getOrDefault(TaskActionType.FOLLOW)
            PageInspectionResult(
                balanceUsd = if (obj.isNull("balanceUsd")) null else obj.optDouble("balanceUsd"),
                rewardUsd = if (obj.isNull("rewardUsd")) null else obj.optDouble("rewardUsd"),
                accountHandle = obj.optString("accountHandle").takeIf { it.isNotBlank() && it != "null" },
                targetUrl = obj.optString("targetUrl").takeIf { it.isNotBlank() && it != "null" },
                taskType = parsedType,
                taskNetwork = obj.optString("taskNetwork").takeIf { it.isNotBlank() && it != "null" },
                hasVerifyButton = obj.optBoolean("hasVerifyButton", false),
                hasSkipButton = obj.optBoolean("hasSkipButton", false),
                hasActionButton = obj.optBoolean("hasActionButton", false),
                hasOpenTaskButton = obj.optBoolean("hasOpenTaskButton", false),
                hasLinkBelowCheckButton = obj.optBoolean("hasLinkBelowCheckButton", false),
                taskTitle = obj.optString("taskTitle").takeIf { it.isNotBlank() && it != "null" },
                isLoggedOutHint = obj.optBoolean("isLoggedOutHint", false),
                verifySucceededHint = obj.optBoolean("verifySucceededHint", false),
                verifyFailedHint = obj.optBoolean("verifyFailedHint", false),
                noTasksHint = obj.optBoolean("noTasksHint", false),
                captchaOrLimitHint = obj.optBoolean("captchaOrLimitHint", false),
                siteCountdownSeconds = if (obj.isNull("siteCountdownSeconds")) null else obj.optInt("siteCountdownSeconds"),
                visibleErrorMessage = obj.optString("visibleErrorMessage").takeIf { it.isNotBlank() && it != "null" }
            )
        }.getOrNull()
    }

    private suspend fun inspectAndActOnTarget(
        wv: WebView,
        taskType: TaskActionType,
        followKeywords: List<String>,
        likeKeywords: List<String>,
        autoAct: Boolean,
        smoothScroll: Boolean = false
    ): TargetInspectionResult? {
        val js = MacroJsScripts.buildInspectAndActOnTargetScript(
            taskType = taskType,
            followKeywords = followKeywords,
            likeKeywords = likeKeywords,
            autoAct = autoAct,
            smoothScroll = smoothScroll
        )
        val raw = evaluateJs(wv, js) ?: return null
        return runCatching {
            val unescaped = JSONObject("{\"v\":$raw}").getString("v")
            val obj = JSONObject(unescaped)
            TargetInspectionResult(
                isLoaded = obj.optBoolean("isLoaded", false),
                isBrokenOrUnavailable = obj.optBoolean("isBrokenOrUnavailable", false),
                isLoginRequired = obj.optBoolean("isLoginRequired", false),
                isAlreadyCompleted = obj.optBoolean("isAlreadyCompleted", false),
                hasActionButton = obj.optBoolean("hasActionButton", false),
                clickedActionLabel = obj.optString("clickedActionLabel").takeIf { it.isNotBlank() && it != "null" },
                reason = obj.optString("reason").takeIf { it.isNotBlank() && it != "null" }
            )
        }.getOrNull()
    }

    private suspend fun clickTaskBelowFilters(
        wv: WebView,
        openTaskKeywords: List<String>,
        preferredNetwork: com.example.data.NetworkFilter,
        filterLabel: String = "",
        smoothScroll: Boolean = false
    ): String? {
        val js = MacroJsScripts.buildClickTaskBelowFiltersScript(
            openTaskKeywords = openTaskKeywords,
            preferredNetwork = preferredNetwork,
            filterLabel = filterLabel,
            smoothScroll = smoothScroll
        )
        val raw = evaluateJs(wv, js) ?: return null
        return runCatching {
            val unescaped = JSONObject("{\"v\":$raw}").getString("v")
            val obj = JSONObject(unescaped)
            if (obj.optBoolean("clicked", false)) {
                obj.optString("label").ifBlank { "Commencer" }
            } else null
        }.getOrNull()
    }

    private suspend fun clickLinkBelowGreenCheck(
        wv: WebView,
        targetUrlPattern: String = "",
        smoothScroll: Boolean = false
    ): String? {
        val js = MacroJsScripts.buildClickLinkBelowGreenCheckScript(
            targetUrlPattern = targetUrlPattern,
            smoothScroll = smoothScroll
        )
        val raw = evaluateJs(wv, js) ?: return null
        return runCatching {
            val unescaped = JSONObject("{\"v\":$raw}").getString("v")
            val obj = JSONObject(unescaped)
            if (obj.optBoolean("clicked", false)) {
                obj.optString("label").ifBlank { "Lien" }
            } else null
        }.getOrNull()
    }

    private suspend fun clickVerifyAboveCancel(
        wv: WebView,
        verifyKeywords: List<String>,
        smoothScroll: Boolean = false
    ): String? {
        val js = MacroJsScripts.buildClickVerifyAboveCancelScript(
            verifyKeywords = verifyKeywords,
            smoothScroll = smoothScroll
        )
        val raw = evaluateJs(wv, js) ?: return null
        return runCatching {
            val unescaped = JSONObject("{\"v\":$raw}").getString("v")
            val obj = JSONObject(unescaped)
            if (obj.optBoolean("clicked", false)) {
                obj.optString("label").ifBlank { "Vérifier mon abonnement" }
            } else null
        }.getOrNull()
    }

    private suspend fun clickInWebView(
        wv: WebView,
        keywords: List<String>,
        smoothScroll: Boolean = false
    ): String? {
        val js = MacroJsScripts.buildClickButtonByKeywordsScript(
            keywords = keywords,
            smoothScroll = smoothScroll
        )
        val raw = evaluateJs(wv, js) ?: return null
        return runCatching {
            val unescaped = JSONObject("{\"v\":$raw}").getString("v")
            val obj = JSONObject(unescaped)
            if (obj.optBoolean("clicked", false)) {
                obj.optString("label").ifBlank { keywords.firstOrNull().orEmpty() }
            } else null
        }.getOrNull()
    }

    private fun computeJitterMs(rule: MacroRule, applyJitter: Boolean = true): Long {
        if (!rule.humanJitter || !applyJitter) return 0L
        val minMs = rule.humanizationMinDelayMs.coerceAtLeast(0).toLong()
        val maxMs = rule.humanizationMaxDelayMs.coerceAtLeast(minMs.toInt()).toLong()
        return if (maxMs <= minMs) minMs else Random.nextLong(minMs, maxMs + 1L)
    }

    private suspend fun evaluateJs(webView: WebView, script: String): String? =
        withContext(Dispatchers.Main) {
            suspendCancellableCoroutine { cont ->
                runCatching {
                    webView.evaluateJavascript(script) { value ->
                        if (cont.isActive) cont.resume(value)
                    }
                }.onFailure {
                    if (cont.isActive) cont.resume(null)
                }
            }
        }

    private fun applyInspection(slotIndex: Int, result: PageInspectionResult) {
        updateWorker(slotIndex) { w ->
            w.copy(
                detectedBalanceUsd = result.balanceUsd ?: w.detectedBalanceUsd,
                detectedRewardUsd = result.rewardUsd ?: w.detectedRewardUsd,
                accountHandle = result.accountHandle ?: w.accountHandle,
                lastDetectedTaskTitle = result.taskTitle ?: w.lastDetectedTaskTitle,
                currentTaskNetwork = result.taskNetwork ?: w.currentTaskNetwork
            )
        }
    }

    private fun getRuleForWorker(worker: BotWorkerState): MacroRule {
        return macroRules.value.find { it.id == worker.activeMacroId }
            ?: macroRules.value.firstOrNull()
            ?: MacroRepository.defaultMacroRules().first()
    }

    private fun persistStatsIncrement(follows: Int, checks: Int, skipped: Int, earnings: Double) {
        viewModelScope.launch {
            val curr = lifetimeStats.value
            val updatedStats = curr.copy(
                totalFollows = curr.totalFollows + follows,
                totalChecks = curr.totalChecks + checks,
                totalSkipped = curr.totalSkipped + skipped,
                totalSessionEarningsUsd = curr.totalSessionEarningsUsd + earnings
            )
            repository.saveLifetimeStats(updatedStats)
            val uid = currentUserId.takeIf { it.isNotBlank() }
            val user = Firebase.auth.currentUser
            if (uid != null && user != null && (checks > 0 || skipped > 0)) {
                syncRepository.ensureAndSyncProfile(
                    userId = uid,
                    email = user.email.orEmpty(),
                    displayName = user.displayName ?: "F20 Operator",
                    settings = settings.value,
                    stats = updatedStats
                )
            }
        }
    }

    private fun applyCookiesForUrl(url: String, cookieHeader: String) {
        runCatching {
            val cm = CookieManager.getInstance()
            cm.setAcceptCookie(true)
            cookieHeader.split(";").forEach { pair ->
                val trimmed = pair.trim()
                if (trimmed.isNotEmpty()) {
                    cm.setCookie(url, trimmed)
                }
            }
            cm.flush()
        }
    }

    private fun updateWorker(slotIndex: Int, transform: (BotWorkerState) -> BotWorkerState) {
        _workers.update { list ->
            list.mapIndexed { idx, item -> if (idx == slotIndex) transform(item) else item }
        }
    }

    private fun addLog(slotIndex: Int, type: MacroLogType, message: String, amountUsd: Double? = null) {
        val label = _workers.value.getOrNull(slotIndex)?.accountLabel ?: "Compte ${slotIndex + 1}"
        val entry = MacroLogEntry(
            id = UUID.randomUUID().toString(),
            timestampMs = System.currentTimeMillis(),
            slotIndex = slotIndex,
            accountLabel = label,
            type = type,
            message = message,
            amountUsd = amountUsd
        )
        _logs.update { current -> (listOf(entry) + current).take(250) }
    }

    private fun pushWavePoint(points: List<Float>, nextValue: Float): List<Float> {
        val clamped = nextValue.coerceIn(0.06f, 1.0f)
        return if (points.size >= 24) points.drop(1) + clamped else points + clamped
    }

    private fun Set<String>.takeLastSet(limit: Int): Set<String> {
        return if (size <= limit) this else this.drop(size - limit).toSet()
    }

    private fun formatFetchCountdown(seconds: Float, taskType: TaskActionType): String {
        return String.format(Locale.US, "Tâche %s • Ouverture dans %.1fs", taskType.shortLabel, seconds.coerceAtLeast(0f))
    }

    private fun extractHandleFromUrl(url: String): String? {
        val clean = url.substringBefore("?").trimEnd('/')
        val seg = clean.substringAfterLast('/', "")
        return seg.takeIf { it.isNotBlank() && it.length <= 36 }?.let { "@$it" }
    }

    private fun normalizeUrl(raw: String): String {
        val trimmed = raw.trim()
        return when {
            trimmed.isBlank() -> "https://pr.social/tasks"
            trimmed.startsWith("http://") || trimmed.startsWith("https://") -> trimmed
            else -> "https://$trimmed"
        }
    }

    override fun onCleared() {
        super.onCleared()
        syncJobs.forEach { it.cancel() }
        syncJobs.clear()
        workerJobs.values.forEach { it.cancel() }
        workerJobs.clear()
        targetActionJobs.values.forEach { it.cancel() }
        targetActionJobs.clear()
    }
}
