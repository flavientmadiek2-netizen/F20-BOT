package com.example.data

import kotlinx.serialization.Serializable

@Serializable
enum class AppThemeMode {
    DARK, LIGHT, AUTO
}

@Serializable
enum class LinkOpenMode {
    IN_APP_DRAWER,
    EXTERNAL_APP
}

@Serializable
enum class MacroPlatformPreset(val displayName: String, val defaultUrl: String) {
    PR_SOCIAL("pr.social/tasks", "https://pr.social/tasks"),
    TURBO_ABONNES("TurboAbonnes", "https://app.turboabonnes.com/tasks"),
    INSTAGRAM_WEB("Instagram Web", "https://www.instagram.com"),
    CUSTOM("Personnalisé", "https://app.turboabonnes.com/tasks")
}

@Serializable
enum class WorkspacePage(
    val pageIndex: Int,
    val shortLabel: String,
    val title: String,
    val defaultUrl: String,
    val isTaskSource: Boolean
) {
    PR_SOCIAL(0, "PR", "PR Social", "https://pr.social/tasks", true),
    TURBO_ABONNES(1, "Turbo", "TurboAbonnes", "https://app.turboabonnes.com/tasks", true),
    TIKTOK(2, "TikTok", "TikTok", "https://www.tiktok.com/", false),
    INSTAGRAM(3, "Insta", "Instagram", "https://www.instagram.com/", false);

    companion object {
        fun fromPageIndex(index: Int): WorkspacePage =
            entries.firstOrNull { it.pageIndex == index } ?: PR_SOCIAL

        fun fromTargetUrl(url: String?): WorkspacePage? {
            val low = url.orEmpty().lowercase()
            return when {
                low.contains("tiktok.com") -> TIKTOK
                low.contains("instagram.com") || low.contains("instagr.am") -> INSTAGRAM
                low.contains("pr.social") -> PR_SOCIAL
                low.contains("turboabonnes") -> TURBO_ABONNES
                else -> null
            }
        }
    }
}

@Serializable
enum class NetworkFilter(val label: String, val shortCode: String) {
    ALL("Tous les réseaux", "Tous"),
    TIKTOK("TikTok", "TikTok"),
    INSTAGRAM("Instagram", "IG"),
    TELEGRAM("Telegram", "TG")
}

@Serializable
enum class MacroTriggerType(val label: String) {
    PAGE_LOADED("Interface du site chargée dans Chrome"),
    APP_OPENED("Ouverture TikTok / Instagram / Chrome"),
    INTERVAL_TIMER("Boucle compte à rebours (60 min)"),
    FLOATING_BUTTON("Contrôle Superposition F20 BOT")
}

@Serializable
enum class MacroActionType(val label: String) {
    OPEN_CHROME_URL("Ouvrir Chrome & exécuter le lien"),
    SELECT_NETWORK_FILTER("Vérifier sous « Tous les réseaux »"),
    CLICK_START_TASK("Auto-clic « Commencer »"),
    CLICK_LINK_BELOW_CHECK("Auto-clic lien sous check vert (✓)"),
    WAIT_APP_LOAD_AND_FOLLOW("Attendre profil -> « Suivre » -> « Suivi(e) »"),
    RETURN_CHROME_AND_VERIFY("Retour Chrome -> « Vérifier mon abonnement »"),
    RELAUNCH_TASK_LINK("Relancer le lien tâches au retour"),
    TAKE_SCREENSHOT("Capture d'écran automatique")
}

@Serializable
data class MacroWorkflowStep(
    val id: String,
    val action: MacroActionType,
    val delayMs: Int = 500,
    val enabled: Boolean = true
)

@Serializable
data class CapturedArtifact(
    val id: String,
    val title: String,
    val uriOrPath: String,
    val isScreenshot: Boolean,
    val timestampMs: Long,
    val sizeLabel: String = ""
)

@Serializable
data class ValidatedTaskRecord(
    val id: String,
    val platformName: String,
    val network: String,
    val taskType: TaskActionType,
    val targetHandle: String,
    val verifiedAtMs: Long,
    val durationSec: Float? = null,
    val rewardUsd: Double = 0.0,
    val isValidated: Boolean = true
)

data class QuickLaunchApp(
    val id: String,
    val name: String,
    val packageNames: List<String>,
    val fallbackUrl: String,
    val accentHex: Long
)

enum class BotRunStatus {
    STOPPED,
    ACTIVE,
    PAUSED
}

enum class BotPhase {
    IDLE,
    SCANNING,
    COUNTDOWN_FETCH,
    OPENING_TARGET,
    WAITING_ACTION,
    VERIFYING,
    COOLDOWN
}

enum class TaskActionType(val shortLabel: String) {
    FOLLOW("Suivre"),
    LIKE("Aimer"),
    COMMENT("Com."),
    VIEW("Vue"),
    UNKNOWN("Tâche")
}

enum class BotConditionStatus(val label: String) {
    READY("Prêt"),
    TASK_DETECTED("Tâche prête"),
    WAITING_LOGIN("Connexion requise"),
    NO_TASKS_AVAILABLE("File vide"),
    CAPTCHA_DETECTED("Captcha / Limite"),
    TARGET_BROKEN("Lien cassé"),
    VERIFY_PENDING("Vérif en cours"),
    VERIFY_FAILED_RETRY("Nouvel essai"),
    RATE_LIMITED("Pause sécurité")
}

enum class MacroLogType {
    INFO,
    LINK_FETCHED,
    ACTION_CLICKED,
    VERIFY_OK,
    SKIPPED,
    ERROR
}

@Serializable
data class MacroRule(
    val id: String,
    val name: String,
    val platform: MacroPlatformPreset,
    val targetUrl: String,
    val linkDelaySeconds: Int = 0,
    val linkDelayMs: Int = 0,
    val verifyDelaySeconds: Int = 0,
    val returnDelayMs: Int = 0,
    val autoFollowInTarget: Boolean = false,
    val autoVerify: Boolean = false,
    val autoSkipBroken: Boolean = false,
    val humanJitter: Boolean = false,
    val targetUrlPattern: String = "instagram.com",
    val networkFilter: NetworkFilter = NetworkFilter.ALL,
    val triggerType: MacroTriggerType = MacroTriggerType.PAGE_LOADED,
    val relaunchLinkOnReturn: Boolean = false,
    val sessionDurationMinutes: Int = 60,
    val targetTasksGoal: Int = 60,
    val verifyButtonKeywords: List<String> = emptyList(),
    val skipButtonKeywords: List<String> = emptyList(),
    val actionButtonKeywords: List<String> = emptyList(),
    val likeButtonKeywords: List<String> = emptyList(),
    val openTaskButtonKeywords: List<String> = emptyList(),
    val workflowSteps: List<MacroWorkflowStep> = emptyList(),
    val autoRefreshOnEmptyQueue: Boolean = false,
    val emptyQueueWaitSeconds: Int = 0,
    val maxRetriesPerTask: Int = 0,
    val version: String = "1.0",
    val enabled: Boolean = false,
    val batchSize: Int = 0,
    val batchDurationTargetSec: Int = 0,
    val averageSecondsPerTask: Int = 0,
    val pauseBetweenBatchesSec: Int = 0,
    val reloadAfterBatchWaitMs: Int = 0,
    val pauseWhenNoTasks: Boolean = false,
    val humanizationMinDelayMs: Int = 0,
    val humanizationMaxDelayMs: Int = 0,
    val taskPaceJitterMs: Int = 0,
    val smoothScroll: Boolean = false,
    val filterLabel: String = "",
    val accountFilter: String = "",
    val emptyStateMarkers: List<String> = emptyList(),
    val switchBackDelayMs: Int = 0,
    val verifyWaitAfterMs: Int = 0,
    val postVerifyNextDelayMs: Int = 0,
    val isBuiltIn: Boolean = false
) {
    fun hasCommands(): Boolean =
        workflowSteps.any { it.enabled } ||
            verifyButtonKeywords.isNotEmpty() ||
            skipButtonKeywords.isNotEmpty() ||
            actionButtonKeywords.isNotEmpty() ||
            likeButtonKeywords.isNotEmpty() ||
            openTaskButtonKeywords.isNotEmpty()

    fun clearedCommands(): MacroRule = copy(
        enabled = false,
        linkDelaySeconds = 0,
        linkDelayMs = 0,
        verifyDelaySeconds = 0,
        returnDelayMs = 0,
        switchBackDelayMs = 0,
        verifyWaitAfterMs = 0,
        postVerifyNextDelayMs = 0,
        autoFollowInTarget = false,
        autoVerify = false,
        autoSkipBroken = false,
        humanJitter = false,
        humanizationMinDelayMs = 0,
        humanizationMaxDelayMs = 0,
        taskPaceJitterMs = 0,
        smoothScroll = false,
        filterLabel = "",
        accountFilter = "",
        emptyStateMarkers = emptyList(),
        relaunchLinkOnReturn = false,
        batchSize = 0,
        batchDurationTargetSec = 0,
        averageSecondsPerTask = 0,
        pauseBetweenBatchesSec = 0,
        reloadAfterBatchWaitMs = 0,
        pauseWhenNoTasks = false,
        autoRefreshOnEmptyQueue = false,
        emptyQueueWaitSeconds = 0,
        maxRetriesPerTask = 0,
        verifyButtonKeywords = emptyList(),
        skipButtonKeywords = emptyList(),
        actionButtonKeywords = emptyList(),
        likeButtonKeywords = emptyList(),
        openTaskButtonKeywords = emptyList(),
        workflowSteps = emptyList()
    )

    companion object {
        fun defaultWorkflowSteps(): List<MacroWorkflowStep> = listOf(
            MacroWorkflowStep("st_open", MacroActionType.OPEN_CHROME_URL, 1200, true),
            MacroWorkflowStep("st_net", MacroActionType.SELECT_NETWORK_FILTER, 400, true),
            MacroWorkflowStep("st_start", MacroActionType.CLICK_START_TASK, 600, true),
            MacroWorkflowStep("st_check_link", MacroActionType.CLICK_LINK_BELOW_CHECK, 800, true),
            MacroWorkflowStep("st_follow", MacroActionType.WAIT_APP_LOAD_AND_FOLLOW, 2500, true),
            MacroWorkflowStep("st_verify", MacroActionType.RETURN_CHROME_AND_VERIFY, 1500, true),
            MacroWorkflowStep("st_relaunch", MacroActionType.RELAUNCH_TASK_LINK, 1000, true)
        )
    }
}

@Serializable
data class AccountProfile(
    val id: String,
    val label: String,
    val handle: String,
    val activeMacroId: String,
    val lastUrl: String,
    val cookieSnapshot: String = ""
)

@Serializable
data class AppSettings(
    val themeMode: AppThemeMode = AppThemeMode.DARK,
    val linkOpenMode: LinkOpenMode = LinkOpenMode.IN_APP_DRAWER,
    val isSplitScreen: Boolean = false,
    val maxTasksPerSession: Int = 250,
    val sessionDurationMinutes: Int = 60,
    val targetTasksGoal: Int = 60,
    val relaunchLinkOnReturn: Boolean = true,
    val keepOverlayInBackground: Boolean = true,
    val selectedNetworkFilter: NetworkFilter = NetworkFilter.ALL,
    val keepScreenAwake: Boolean = true,
    val defaultLinkDelaySeconds: Int = 1,
    val defaultVerifyDelaySeconds: Int = 2,
    val humanJitterEnabled: Boolean = true,
    val autoSkipBrokenEnabled: Boolean = true,
    val overlayTaskClickDelayMs: Int = 600,
    val overlayReturnDelayMs: Int = 3000,
    val prDesktopMode: Boolean = false,
    val turboDesktopMode: Boolean = false,
    val tiktokDesktopMode: Boolean = false,
    val instagramDesktopMode: Boolean = false
) {
    fun isDesktopFor(page: WorkspacePage): Boolean = when (page) {
        WorkspacePage.PR_SOCIAL -> prDesktopMode
        WorkspacePage.TURBO_ABONNES -> turboDesktopMode
        WorkspacePage.TIKTOK -> tiktokDesktopMode
        WorkspacePage.INSTAGRAM -> instagramDesktopMode
    }

    fun withDesktopFor(page: WorkspacePage, desktop: Boolean): AppSettings = when (page) {
        WorkspacePage.PR_SOCIAL -> copy(prDesktopMode = desktop)
        WorkspacePage.TURBO_ABONNES -> copy(turboDesktopMode = desktop)
        WorkspacePage.TIKTOK -> copy(tiktokDesktopMode = desktop)
        WorkspacePage.INSTAGRAM -> copy(instagramDesktopMode = desktop)
    }
}

@Serializable
data class LifetimeStats(
    val totalFollows: Int = 0,
    val totalChecks: Int = 0,
    val totalSkipped: Int = 0,
    val totalSessionEarningsUsd: Double = 0.0
)

data class BotWorkerState(
    val slotIndex: Int,
    val accountId: String,
    val accountLabel: String,
    val accountHandle: String,
    val currentUrl: String,
    val pageTitle: String = "",
    val isLoadingPage: Boolean = false,
    val canGoBack: Boolean = false,
    val canGoForward: Boolean = false,
    val status: BotRunStatus = BotRunStatus.STOPPED,
    val phase: BotPhase = BotPhase.IDLE,
    val countdownSeconds: Float = 0f,
    val totalCountdownSeconds: Float = 1f,
    val statusMessage: String = "Aucune commande • Prêt",
    val conditionStatus: BotConditionStatus = BotConditionStatus.READY,
    val currentTaskType: TaskActionType = TaskActionType.FOLLOW,
    val currentTaskNetwork: String? = null,
    val followCount: Int = 0,
    val verifiedCount: Int = 0,
    val likeOrCheckCount: Int = 0,
    val skippedCount: Int = 0,
    val sessionEarningsUsd: Double = 0.0,
    val detectedBalanceUsd: Double = 0.0,
    val detectedRewardUsd: Double = 0.002,
    val lastExtractedTargetUrl: String? = null,
    val lastExtractedTargetHandle: String? = null,
    val lastDetectedTaskTitle: String? = null,
    val linkDelaySeconds: Int = 0,
    val verifyDelaySeconds: Int = 0,
    val autoFollowInTarget: Boolean = false,
    val autoVerify: Boolean = false,
    val autoSkipBroken: Boolean = false,
    val humanJitter: Boolean = false,
    val waveformPoints: List<Float> = List(24) { 0.14f },
    val isWidgetMinimized: Boolean = false,
    val isTargetSheetOpen: Boolean = false,
    val targetSheetUrl: String? = null,
    val targetSheetTitle: String = "Profil cible",
    val targetSheetLoading: Boolean = false,
    val targetSheetAutoClicked: Boolean = false,
    val isDesktopMode: Boolean = false,
    val targetSheetDesktopMode: Boolean = false,
    val workspacePage: WorkspacePage = WorkspacePage.fromPageIndex(slotIndex),
    val activeTargetPage: WorkspacePage? = null,
    val pendingReturnOriginSlot: Int? = null,
    val activeMacroId: String = "preset_turbo_abonnes",
    val consecutiveErrors: Int = 0,
    val retryCountForCurrentTask: Int = 0,
    val recentlyProcessedUrls: Set<String> = emptySet(),
    val sessionStartedAtMs: Long = 0L,
    val lastTaskDurationSec: Float? = null,
    val batchCompletedCount: Int = 0,
    val currentTaskCycleStartedAtMs: Long = 0L
)

data class MacroLogEntry(
    val id: String,
    val timestampMs: Long,
    val slotIndex: Int,
    val accountLabel: String,
    val type: MacroLogType,
    val message: String,
    val amountUsd: Double? = null
)

data class PageInspectionResult(
    val balanceUsd: Double? = null,
    val rewardUsd: Double? = null,
    val accountHandle: String? = null,
    val targetUrl: String? = null,
    val taskType: TaskActionType = TaskActionType.FOLLOW,
    val taskNetwork: String? = null,
    val hasVerifyButton: Boolean = false,
    val hasSkipButton: Boolean = false,
    val hasActionButton: Boolean = false,
    val hasOpenTaskButton: Boolean = false,
    val hasLinkBelowCheckButton: Boolean = false,
    val taskTitle: String? = null,
    val isLoggedOutHint: Boolean = false,
    val verifySucceededHint: Boolean = false,
    val verifyFailedHint: Boolean = false,
    val noTasksHint: Boolean = false,
    val captchaOrLimitHint: Boolean = false,
    val siteCountdownSeconds: Int? = null,
    val visibleErrorMessage: String? = null
)

data class TargetInspectionResult(
    val isLoaded: Boolean = false,
    val isBrokenOrUnavailable: Boolean = false,
    val isLoginRequired: Boolean = false,
    val isAlreadyCompleted: Boolean = false,
    val hasActionButton: Boolean = false,
    val clickedActionLabel: String? = null,
    val confirmedFollowingState: Boolean = false,
    val reason: String? = null
)
