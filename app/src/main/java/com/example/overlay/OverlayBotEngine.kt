package com.example.overlay

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Browser
import com.example.data.BotConditionStatus
import com.example.data.BotRunStatus
import com.example.data.CapturedArtifact
import com.example.data.MacroLogEntry
import com.example.data.MacroLogType
import com.example.data.MacroPlatformPreset
import com.example.data.NetworkFilter
import com.example.data.TaskActionType
import com.example.data.ValidatedTaskRecord
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.text.Normalizer
import java.util.UUID

enum class OverlayPhase(val label: String) {
    IDLE("Prêt sur Chrome"),
    SCANNING_LIST("Sous « Tous les réseaux »"),
    READING_CONDITION("Clic « Commencer »"),
    OPENING_TARGET_LINK("Lien sous check vert (✓)"),
    ACTING_IN_TARGET("Profil -> « Suivre »"),
    WAIT_BEFORE_RETURN("Suivi(e) ✓ • Retour"),
    RETURNING_TO_CHROME("Retour vers Chrome"),
    VERIFYING("« Vérifier mon abonnement »"),
    RELAUNCHING_LINK("Relance lien Chrome"),
    COOLDOWN("Pause / File vide")
}

data class OverlayBotState(
    val isOverlayVisible: Boolean = false,
    val isAccessibilityEnabled: Boolean = false,
    val runStatus: BotRunStatus = BotRunStatus.STOPPED,
    val phase: OverlayPhase = OverlayPhase.IDLE,
    val platform: MacroPlatformPreset = MacroPlatformPreset.TURBO_ABONNES,
    val targetUrl: String = "https://app.turboabonnes.com/tasks",
    val networkFilter: NetworkFilter = NetworkFilter.ALL,
    val relaunchLinkOnReturn: Boolean = false,
    val sessionDurationMinutes: Int = 60,
    val targetTasksGoal: Int = 60,
    val sessionStartedAtMs: Long = 0L,
    val currentTaskStartedAtMs: Long = 0L,
    val lastTaskDurationSec: Float? = null,
    val avgTaskDurationSec: Float? = null,
    val taskClickDelayMs: Int = 0,
    val returnDelayMs: Int = 0,
    val currentTaskType: TaskActionType = TaskActionType.FOLLOW,
    val currentNetwork: String = "TikTok",
    val conditionStatus: BotConditionStatus = BotConditionStatus.READY,
    val statusMessage: String = "Aucune commande • Prêt",
    val activePackage: String = "",
    val lastBrowserPackage: String = "com.android.chrome",
    val completedCount: Int = 0,
    val verifiedCount: Int = 0,
    val skippedCount: Int = 0,
    val currentTaskHandle: String = "",
    val lastValidatedLabel: String = "Aucune tâche validée",
    val validatedTasks: List<ValidatedTaskRecord> = emptyList(),
    val countdownSec: Float = 0f,
    val isMinimized: Boolean = false,
    val shouldSkipOnReturn: Boolean = false,
    val waveformPoints: List<Float> = List(20) { 0.16f },
    val verifyKeywords: List<String> = emptyList(),
    val skipKeywords: List<String> = emptyList(),
    val actionKeywords: List<String> = emptyList(),
    val openTaskKeywords: List<String> = emptyList(),
    val ruleVersion: String = "1.0",
    val batchSize: Int = 0,
    val batchCompletedCount: Int = 0,
    val averageSecondsPerTask: Int = 0,
    val pauseBetweenBatchesSec: Int = 0,
    val reloadAfterBatchWaitMs: Int = 0,
    val emptyQueueWaitSeconds: Int = 0,
    val pauseWhenNoTasks: Boolean = false,
    val humanJitter: Boolean = false,
    val humanizationMinDelayMs: Int = 0,
    val humanizationMaxDelayMs: Int = 0,
    val taskPaceJitterMs: Int = 0,
    val switchBackDelayMs: Int = 0,
    val verifyWaitAfterMs: Int = 0,
    val postVerifyNextDelayMs: Int = 0,
    val filterLabel: String = "",
    val accountFilter: String = "",
    val emptyStateMarkers: List<String> = emptyList(),
    val ruleEnabled: Boolean = false,
    val batchPausePendingReset: Boolean = false,
    val isEmptyQueueCooldown: Boolean = false
)

object OverlayBotEngine {

    private val _state = MutableStateFlow(OverlayBotState())
    val state: StateFlow<OverlayBotState> = _state.asStateFlow()

    private val _logs = MutableStateFlow<List<MacroLogEntry>>(emptyList())
    val logs: StateFlow<List<MacroLogEntry>> = _logs.asStateFlow()

    private val _commands = MutableSharedFlow<OverlayCommand>(extraBufferCapacity = 16)
    val commands: SharedFlow<OverlayCommand> = _commands.asSharedFlow()

    private val _capturedEvents = MutableSharedFlow<CapturedArtifact>(extraBufferCapacity = 8)
    val capturedEvents: SharedFlow<CapturedArtifact> = _capturedEvents.asSharedFlow()

    private val _taskDoneEvents = MutableSharedFlow<Unit>(extraBufferCapacity = 16)
    val taskDoneEvents: SharedFlow<Unit> = _taskDoneEvents.asSharedFlow()

    private val _validatedTaskEvents = MutableSharedFlow<ValidatedTaskRecord>(extraBufferCapacity = 16)
    val validatedTaskEvents: SharedFlow<ValidatedTaskRecord> = _validatedTaskEvents.asSharedFlow()

    sealed interface OverlayCommand {
        data object Start : OverlayCommand
        data object Pause : OverlayCommand
        data object Stop : OverlayCommand
        data object ManualReturnToChrome : OverlayCommand
        data object TakeScreenshot : OverlayCommand
        data object ToggleSplitScreen : OverlayCommand
    }

    fun updateState(transform: (OverlayBotState) -> OverlayBotState) {
        _state.update(transform)
    }

    fun pushWave(value: Float) {
        val clamped = value.coerceIn(0.08f, 1.0f)
        _state.update { curr ->
            val next = if (curr.waveformPoints.size >= 20) {
                curr.waveformPoints.drop(1) + clamped
            } else {
                curr.waveformPoints + clamped
            }
            curr.copy(waveformPoints = next)
        }
    }

    fun setOverlayVisible(visible: Boolean) {
        _state.update { it.copy(isOverlayVisible = visible) }
    }

    fun setAccessibilityEnabled(enabled: Boolean) {
        _state.update { it.copy(isAccessibilityEnabled = enabled) }
    }

    fun configureTimings(
        platform: MacroPlatformPreset,
        targetUrl: String,
        taskClickDelayMs: Int,
        returnDelayMs: Int,
        networkFilter: NetworkFilter = _state.value.networkFilter,
        relaunchLinkOnReturn: Boolean = _state.value.relaunchLinkOnReturn,
        sessionDurationMinutes: Int = _state.value.sessionDurationMinutes,
        targetTasksGoal: Int = _state.value.targetTasksGoal,
        verifyKeywords: List<String> = _state.value.verifyKeywords,
        skipKeywords: List<String> = _state.value.skipKeywords,
        actionKeywords: List<String> = _state.value.actionKeywords,
        openTaskKeywords: List<String> = _state.value.openTaskKeywords,
        ruleVersion: String = _state.value.ruleVersion,
        batchSize: Int = _state.value.batchSize,
        averageSecondsPerTask: Int = _state.value.averageSecondsPerTask,
        pauseBetweenBatchesSec: Int = _state.value.pauseBetweenBatchesSec,
        reloadAfterBatchWaitMs: Int = _state.value.reloadAfterBatchWaitMs,
        emptyQueueWaitSeconds: Int = _state.value.emptyQueueWaitSeconds,
        pauseWhenNoTasks: Boolean = _state.value.pauseWhenNoTasks,
        humanJitter: Boolean = _state.value.humanJitter,
        humanizationMinDelayMs: Int = _state.value.humanizationMinDelayMs,
        humanizationMaxDelayMs: Int = _state.value.humanizationMaxDelayMs,
        taskPaceJitterMs: Int = _state.value.taskPaceJitterMs,
        switchBackDelayMs: Int = _state.value.switchBackDelayMs,
        verifyWaitAfterMs: Int = _state.value.verifyWaitAfterMs,
        postVerifyNextDelayMs: Int = _state.value.postVerifyNextDelayMs,
        filterLabel: String = _state.value.filterLabel,
        accountFilter: String = _state.value.accountFilter,
        emptyStateMarkers: List<String> = _state.value.emptyStateMarkers,
        ruleEnabled: Boolean = _state.value.ruleEnabled
    ) {
        _state.update {
            it.copy(
                platform = platform,
                targetUrl = targetUrl,
                taskClickDelayMs = taskClickDelayMs.coerceIn(0, 10000),
                returnDelayMs = returnDelayMs.coerceIn(0, 15000),
                networkFilter = networkFilter,
                relaunchLinkOnReturn = relaunchLinkOnReturn,
                sessionDurationMinutes = sessionDurationMinutes.coerceIn(5, 240),
                targetTasksGoal = targetTasksGoal.coerceIn(5, 500),
                verifyKeywords = verifyKeywords,
                skipKeywords = skipKeywords,
                actionKeywords = actionKeywords,
                openTaskKeywords = openTaskKeywords,
                ruleVersion = ruleVersion,
                batchSize = batchSize.coerceIn(0, 200),
                averageSecondsPerTask = averageSecondsPerTask.coerceIn(0, 180),
                pauseBetweenBatchesSec = pauseBetweenBatchesSec.coerceIn(0, 600),
                reloadAfterBatchWaitMs = reloadAfterBatchWaitMs.coerceIn(0, 15000),
                emptyQueueWaitSeconds = emptyQueueWaitSeconds.coerceIn(0, 600),
                pauseWhenNoTasks = pauseWhenNoTasks,
                humanJitter = humanJitter,
                humanizationMinDelayMs = humanizationMinDelayMs.coerceIn(0, 5000),
                humanizationMaxDelayMs = humanizationMaxDelayMs.coerceIn(0, 10000),
                taskPaceJitterMs = taskPaceJitterMs.coerceIn(0, 10000),
                switchBackDelayMs = switchBackDelayMs.coerceIn(0, 10000),
                verifyWaitAfterMs = verifyWaitAfterMs.coerceIn(0, 10000),
                postVerifyNextDelayMs = postVerifyNextDelayMs.coerceIn(0, 10000),
                filterLabel = filterLabel,
                accountFilter = accountFilter,
                emptyStateMarkers = emptyStateMarkers,
                ruleEnabled = ruleEnabled
            )
        }
    }

    fun setNetworkFilter(filter: NetworkFilter) {
        _state.update { it.copy(networkFilter = filter) }
        appendLog(MacroLogType.INFO, "Filtre réseau : ${filter.label}")
    }

    fun setRelaunchLinkOnReturn(enabled: Boolean) {
        _state.update { it.copy(relaunchLinkOnReturn = enabled) }
    }

    fun cycleTaskDelay() {
        val presets = listOf(300, 350, 500, 800, 1500, 3000, 4000)
        val curr = _state.value.taskClickDelayMs
        val next = presets.firstOrNull { it > curr } ?: presets.first()
        _state.update { it.copy(taskClickDelayMs = next) }
        appendLog(MacroLogType.INFO, "Délai overlay réglé à ${next / 1000f}s")
    }

    fun applyMacroRule(rule: com.example.data.MacroRule) {
        configureTimings(
            platform = rule.platform,
            targetUrl = rule.targetUrl,
            taskClickDelayMs = rule.linkDelayMs,
            returnDelayMs = rule.returnDelayMs,
            networkFilter = rule.networkFilter,
            relaunchLinkOnReturn = rule.relaunchLinkOnReturn,
            sessionDurationMinutes = rule.sessionDurationMinutes,
            targetTasksGoal = rule.targetTasksGoal,
            verifyKeywords = rule.verifyButtonKeywords,
            skipKeywords = rule.skipButtonKeywords,
            actionKeywords = rule.actionButtonKeywords,
            openTaskKeywords = rule.openTaskButtonKeywords,
            ruleVersion = rule.version,
            batchSize = rule.batchSize,
            averageSecondsPerTask = rule.averageSecondsPerTask,
            pauseBetweenBatchesSec = rule.pauseBetweenBatchesSec,
            reloadAfterBatchWaitMs = rule.reloadAfterBatchWaitMs,
            emptyQueueWaitSeconds = rule.emptyQueueWaitSeconds,
            pauseWhenNoTasks = rule.pauseWhenNoTasks,
            humanJitter = rule.humanJitter,
            humanizationMinDelayMs = rule.humanizationMinDelayMs,
            humanizationMaxDelayMs = rule.humanizationMaxDelayMs,
            taskPaceJitterMs = rule.taskPaceJitterMs,
            switchBackDelayMs = rule.switchBackDelayMs,
            verifyWaitAfterMs = rule.verifyWaitAfterMs,
            postVerifyNextDelayMs = rule.postVerifyNextDelayMs,
            filterLabel = rule.filterLabel,
            accountFilter = rule.accountFilter,
            emptyStateMarkers = rule.emptyStateMarkers,
            ruleEnabled = rule.enabled && rule.hasCommands()
        )
    }

    fun syncPlatformFromChromeUrl(urlText: String) {
        val norm = normalizeText(urlText)
        when {
            norm.contains("turboabonnes") -> {
                val turbo = com.example.data.MacroRepository.macroInstagramTurboRule()
                val needsSync = _state.value.platform != MacroPlatformPreset.TURBO_ABONNES ||
                    (!_state.value.ruleEnabled && turbo.enabled && turbo.hasCommands() && _state.value.ruleVersion != turbo.version)
                if (needsSync) {
                    applyMacroRule(turbo)
                }
            }
            norm.contains("pr.social") && _state.value.platform != MacroPlatformPreset.PR_SOCIAL -> {
                applyMacroRule(com.example.data.MacroRepository.macroInstaPrRule())
            }
        }
    }

    fun requestStart() {
        val current = _state.value
        val hasAnyKeyword = current.verifyKeywords.isNotEmpty() ||
            current.skipKeywords.isNotEmpty() ||
            current.actionKeywords.isNotEmpty() ||
            current.openTaskKeywords.isNotEmpty()
        if (!current.ruleEnabled || !hasAnyKeyword) {
            _state.update {
                it.copy(
                    runStatus = BotRunStatus.STOPPED,
                    phase = OverlayPhase.IDLE,
                    conditionStatus = BotConditionStatus.READY,
                    statusMessage = "Aucune commande • Rien à exécuter"
                )
            }
            appendLog(MacroLogType.INFO, "Play ignoré : aucune commande de macro configurée")
            return
        }
        val now = System.currentTimeMillis()
        _state.update {
            it.copy(
                runStatus = BotRunStatus.ACTIVE,
                phase = OverlayPhase.SCANNING_LIST,
                conditionStatus = BotConditionStatus.READY,
                shouldSkipOnReturn = false,
                batchPausePendingReset = false,
                isEmptyQueueCooldown = false,
                sessionStartedAtMs = if (it.sessionStartedAtMs == 0L) now else it.sessionStartedAtMs,
                currentTaskStartedAtMs = now,
                statusMessage = "Clic 1ère tâche (${it.platform.displayName})..."
            )
        }
        appendLog(MacroLogType.INFO, "F20 BOT démarré (${_state.value.platform.displayName} • ${_state.value.networkFilter.label})")
        _commands.tryEmit(OverlayCommand.Start)
    }

    fun requestPause() {
        _state.update {
            it.copy(
                runStatus = BotRunStatus.PAUSED,
                statusMessage = "En pause • ${it.verifiedCount}/${it.targetTasksGoal} tâches"
            )
        }
        appendLog(MacroLogType.INFO, "F20 BOT mis en pause")
        _commands.tryEmit(OverlayCommand.Pause)
    }

    fun requestStop() {
        _state.update {
            it.copy(
                runStatus = BotRunStatus.STOPPED,
                phase = OverlayPhase.IDLE,
                countdownSec = 0f,
                shouldSkipOnReturn = false,
                batchPausePendingReset = false,
                isEmptyQueueCooldown = false,
                batchCompletedCount = 0,
                sessionStartedAtMs = 0L,
                currentTaskStartedAtMs = 0L,
                conditionStatus = BotConditionStatus.READY,
                statusMessage = "Arrêté • Prêt"
            )
        }
        appendLog(MacroLogType.INFO, "F20 BOT arrêté")
        _commands.tryEmit(OverlayCommand.Stop)
    }

    fun requestManualReturnToChrome() {
        _commands.tryEmit(OverlayCommand.ManualReturnToChrome)
    }

    fun requestTakeScreenshot() {
        appendLog(MacroLogType.INFO, "Capture d'écran demandée...")
        _commands.tryEmit(OverlayCommand.TakeScreenshot)
    }

    fun requestToggleSplitScreen() {
        appendLog(MacroLogType.INFO, "Bascule mode Split 2 applis...")
        _commands.tryEmit(OverlayCommand.ToggleSplitScreen)
    }

    fun onScreenshotSaved(artifact: CapturedArtifact) {
        _capturedEvents.tryEmit(artifact)
        appendLog(MacroLogType.INFO, "Capture enregistrée : ${artifact.title}")
    }

    fun toggleMinimized() {
        _state.update { it.copy(isMinimized = !it.isMinimized) }
    }

    fun recordTaskDone(handle: String = "") {
        _state.update { st ->
            st.copy(
                completedCount = st.completedCount + 1,
                currentTaskHandle = handle.ifBlank { st.currentTaskHandle }
            )
        }
        _taskDoneEvents.tryEmit(Unit)
    }

    fun recordTaskCompletedDuration(handle: String = "") {
        val now = System.currentTimeMillis()
        var emittedRecord: ValidatedTaskRecord? = null
        _state.update { st ->
            val durSec = if (st.currentTaskStartedAtMs > 0L) {
                ((now - st.currentTaskStartedAtMs) / 1000f).coerceIn(2f, 180f)
            } else null
            val newVerified = st.verifiedCount + 1
            val newBatchCount = st.batchCompletedCount + 1
            val newAvg = if (durSec != null) {
                val prevAvg = st.avgTaskDurationSec
                if (prevAvg == null) durSec else ((prevAvg * (newVerified - 1)) + durSec) / newVerified
            } else st.avgTaskDurationSec
            val targetLabel = handle.ifBlank { st.currentTaskHandle }.ifBlank { st.platform.displayName }
            val durTag = durSec?.let { " (${it.toInt()}s)" }.orEmpty()
            val record = ValidatedTaskRecord(
                id = UUID.randomUUID().toString(),
                platformName = st.platform.displayName,
                network = st.currentNetwork,
                taskType = st.currentTaskType,
                targetHandle = targetLabel,
                verifiedAtMs = now,
                durationSec = durSec
            )
            emittedRecord = record
            st.copy(
                verifiedCount = newVerified,
                batchCompletedCount = newBatchCount,
                lastTaskDurationSec = durSec,
                avgTaskDurationSec = newAvg,
                currentTaskStartedAtMs = now,
                currentTaskHandle = "",
                lastValidatedLabel = "✓ ${st.currentNetwork} $targetLabel$durTag",
                validatedTasks = (listOf(record) + st.validatedTasks).take(100)
            )
        }
        emittedRecord?.let { _validatedTaskEvents.tryEmit(it) }
    }

    fun remainingSessionMinutes(): Int {
        val st = _state.value
        if (st.sessionStartedAtMs <= 0L) return st.sessionDurationMinutes
        val elapsedMin = ((System.currentTimeMillis() - st.sessionStartedAtMs) / 60_000L).toInt()
        return (st.sessionDurationMinutes - elapsedMin).coerceAtLeast(0)
    }

    fun launchChromeWithTaskUrl(context: Context, url: String, browserPackage: String = "com.android.chrome"): Boolean {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
            setPackage(browserPackage)
            putExtra(Browser.EXTRA_APPLICATION_ID, context.packageName)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        }
        return runCatching {
            context.startActivity(intent)
            true
        }.getOrElse {
            runCatching {
                val fallback = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                    putExtra(Browser.EXTRA_APPLICATION_ID, context.packageName)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(fallback)
                true
            }.getOrDefault(false)
        }
    }

    fun appendLog(type: MacroLogType, message: String, amountUsd: Double? = null) {
        val entry = MacroLogEntry(
            id = UUID.randomUUID().toString(),
            timestampMs = System.currentTimeMillis(),
            slotIndex = 0,
            accountLabel = "F20 Chrome",
            type = type,
            message = message,
            amountUsd = amountUsd
        )
        _logs.update { curr -> (listOf(entry) + curr).take(150) }
    }

    fun clearLogs() {
        _logs.value = emptyList()
    }

    fun parseTaskCondition(rawText: String): Pair<TaskActionType, String> {
        val norm = normalizeText(rawText)
        val actionType = when {
            norm.contains("like") || norm.contains("j'aime") || norm.contains("aimez") || norm.contains("aimer") || norm.contains("coeur") ->
                TaskActionType.LIKE
            norm.contains("comment") ->
                TaskActionType.COMMENT
            norm.contains("voir") || norm.contains("regarder") || norm.contains("watch") || norm.contains("vue") ->
                TaskActionType.VIEW
            norm.contains("suiv") || norm.contains("follow") || norm.contains("abonn") || norm.contains("subscrib") ->
                TaskActionType.FOLLOW
            else -> TaskActionType.FOLLOW
        }
        val network = when {
            norm.contains("tiktok") -> "TikTok"
            norm.contains("telegram") || norm.contains("t.me") -> "TG"
            norm.contains("youtube") || norm.contains("youtu.be") -> "YT"
            norm.contains("facebook") || norm.contains("fb") -> "FB"
            norm.contains("twitter") || norm.contains("x.com") -> "X"
            norm.contains("threads") -> "Threads"
            else -> "IG"
        }
        return actionType to network
    }

    fun normalizeText(input: String): String {
        val decomposed = Normalizer.normalize(input, Normalizer.Form.NFD)
        return decomposed.replace(Regex("\\p{InCombiningDiacriticalMarks}+"), "")
            .trim()
            .lowercase()
    }
}
