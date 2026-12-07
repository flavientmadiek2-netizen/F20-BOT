package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

private val Context.mdrkDataStore: DataStore<Preferences> by preferencesDataStore(name = "f20_bot_prefs")

class MacroRepository @JvmOverloads constructor(
    private val context: Context,
    userScopeId: String = ""
) {

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private val scopeSuffix: String = userScopeId.trim()
        .replace(Regex("[^a-zA-Z0-9_-]"), "_")
        .take(64)
        .ifBlank { "anon" }

    private val settingsKey = stringPreferencesKey("app_settings_$scopeSuffix")
    private val macroRulesKey = stringPreferencesKey("macro_rules_$scopeSuffix")
    private val accountProfilesKey = stringPreferencesKey("account_profiles_$scopeSuffix")
    private val lifetimeStatsKey = stringPreferencesKey("lifetime_stats_$scopeSuffix")
    private val capturedArtifactsKey = stringPreferencesKey("captured_artifacts")
    private val presetsV3SeededKey = booleanPreferencesKey("presets_v3_seeded_$scopeSuffix")
    private val turboMobV21MigratedKey = booleanPreferencesKey("turbo_mob_v21_migrated_$scopeSuffix")
    private val turboInstaClearedV1Key = booleanPreferencesKey("turbo_insta_commands_cleared_v1_$scopeSuffix")
    private val turboInstaCloudClearedV1Key = booleanPreferencesKey("turbo_insta_cloud_cleared_v1_$scopeSuffix")
    private val allMacrosClearedV1Key = booleanPreferencesKey("all_macro_commands_cleared_v1_$scopeSuffix")
    private val allMacrosCloudClearedV1Key = booleanPreferencesKey("all_macro_commands_cloud_cleared_v1_$scopeSuffix")
    private val macroInstaTurboV21RestoredKey = booleanPreferencesKey("macro_insta_turbo_v21_restored_$scopeSuffix")
    private val macroInstaTurboCloudV21RestoredKey = booleanPreferencesKey("macro_insta_turbo_cloud_v21_restored_$scopeSuffix")

    val settingsFlow: Flow<AppSettings> = context.mdrkDataStore.data.map { prefs ->
        prefs[settingsKey]?.let { raw ->
            runCatching { json.decodeFromString<AppSettings>(raw) }.getOrNull()
        } ?: AppSettings()
    }

    val macroRulesFlow: Flow<List<MacroRule>> = context.mdrkDataStore.data.map { prefs ->
        val decoded = prefs[macroRulesKey]?.let { raw ->
            runCatching { json.decodeFromString<List<MacroRule>>(raw) }.getOrNull()
        }
        if (decoded.isNullOrEmpty()) defaultMacroRules() else decoded
    }

    val isPresetsV3SeededFlow: Flow<Boolean> = context.mdrkDataStore.data.map { prefs ->
        prefs[presetsV3SeededKey] ?: false
    }

    val isTurboMobV21MigratedFlow: Flow<Boolean> = context.mdrkDataStore.data.map { prefs ->
        prefs[turboMobV21MigratedKey] ?: false
    }

    val isTurboInstaClearedV1Flow: Flow<Boolean> = context.mdrkDataStore.data.map { prefs ->
        prefs[turboInstaClearedV1Key] ?: false
    }

    val isTurboInstaCloudClearedV1Flow: Flow<Boolean> = context.mdrkDataStore.data.map { prefs ->
        prefs[turboInstaCloudClearedV1Key] ?: false
    }

    val isAllMacrosClearedV1Flow: Flow<Boolean> = context.mdrkDataStore.data.map { prefs ->
        prefs[allMacrosClearedV1Key] ?: false
    }

    val isAllMacrosCloudClearedV1Flow: Flow<Boolean> = context.mdrkDataStore.data.map { prefs ->
        prefs[allMacrosCloudClearedV1Key] ?: false
    }

    val isMacroInstaTurboV21RestoredFlow: Flow<Boolean> = context.mdrkDataStore.data.map { prefs ->
        prefs[macroInstaTurboV21RestoredKey] ?: false
    }

    val isMacroInstaTurboCloudV21RestoredFlow: Flow<Boolean> = context.mdrkDataStore.data.map { prefs ->
        prefs[macroInstaTurboCloudV21RestoredKey] ?: false
    }

    val accountProfilesFlow: Flow<List<AccountProfile>> = context.mdrkDataStore.data.map { prefs ->
        val decoded = prefs[accountProfilesKey]?.let { raw ->
            runCatching { json.decodeFromString<List<AccountProfile>>(raw) }.getOrNull()
        }
        if (decoded.isNullOrEmpty()) defaultAccountProfiles() else decoded
    }

    val lifetimeStatsFlow: Flow<LifetimeStats> = context.mdrkDataStore.data.map { prefs ->
        prefs[lifetimeStatsKey]?.let { raw ->
            runCatching { json.decodeFromString<LifetimeStats>(raw) }.getOrNull()
        } ?: LifetimeStats()
    }

    val capturedArtifactsFlow: Flow<List<CapturedArtifact>> = context.mdrkDataStore.data.map { prefs ->
        prefs[capturedArtifactsKey]?.let { raw ->
            runCatching { json.decodeFromString<List<CapturedArtifact>>(raw) }.getOrNull()
        } ?: emptyList()
    }

    suspend fun saveSettings(settings: AppSettings) {
        context.mdrkDataStore.edit { prefs ->
            prefs[settingsKey] = json.encodeToString(settings)
        }
    }

    suspend fun saveMacroRules(rules: List<MacroRule>) {
        context.mdrkDataStore.edit { prefs ->
            prefs[macroRulesKey] = json.encodeToString(rules)
        }
    }

    suspend fun markPresetsV3Seeded() {
        context.mdrkDataStore.edit { prefs ->
            prefs[presetsV3SeededKey] = true
        }
    }

    suspend fun markTurboMobV21Migrated() {
        context.mdrkDataStore.edit { prefs ->
            prefs[turboMobV21MigratedKey] = true
        }
    }

    suspend fun markTurboInstaClearedV1() {
        context.mdrkDataStore.edit { prefs ->
            prefs[turboInstaClearedV1Key] = true
        }
    }

    suspend fun markTurboInstaCloudClearedV1() {
        context.mdrkDataStore.edit { prefs ->
            prefs[turboInstaCloudClearedV1Key] = true
        }
    }

    suspend fun markAllMacrosClearedV1() {
        context.mdrkDataStore.edit { prefs ->
            prefs[allMacrosClearedV1Key] = true
        }
    }

    suspend fun markAllMacrosCloudClearedV1() {
        context.mdrkDataStore.edit { prefs ->
            prefs[allMacrosCloudClearedV1Key] = true
        }
    }

    suspend fun markMacroInstaTurboV21Restored() {
        context.mdrkDataStore.edit { prefs ->
            prefs[macroInstaTurboV21RestoredKey] = true
        }
    }

    suspend fun markMacroInstaTurboCloudV21Restored() {
        context.mdrkDataStore.edit { prefs ->
            prefs[macroInstaTurboCloudV21RestoredKey] = true
        }
    }

    suspend fun saveAccountProfiles(profiles: List<AccountProfile>) {
        context.mdrkDataStore.edit { prefs ->
            prefs[accountProfilesKey] = json.encodeToString(profiles)
        }
    }

    suspend fun saveLifetimeStats(stats: LifetimeStats) {
        context.mdrkDataStore.edit { prefs ->
            prefs[lifetimeStatsKey] = json.encodeToString(stats)
        }
    }

    suspend fun saveCapturedArtifacts(items: List<CapturedArtifact>) {
        context.mdrkDataStore.edit { prefs ->
            prefs[capturedArtifactsKey] = json.encodeToString(items.take(40))
        }
    }

    companion object {
        fun defaultQuickLaunchApps(): List<QuickLaunchApp> = listOf(
            QuickLaunchApp(
                id = "chrome",
                name = "Chrome",
                packageNames = listOf("com.android.chrome", "com.chrome.beta", "com.sec.android.app.sbrowser"),
                fallbackUrl = "https://app.turboabonnes.com/tasks",
                accentHex = 0xFF4285F4
            ),
            QuickLaunchApp(
                id = "tiktok",
                name = "TikTok",
                packageNames = listOf("com.zhiliaoapp.musically", "com.ss.android.ugc.trill", "com.zhiliaoapp.musically.go"),
                fallbackUrl = "https://www.tiktok.com/login?lang=fr",
                accentHex = 0xFFEE1D52
            ),
            QuickLaunchApp(
                id = "instagram",
                name = "Instagram",
                packageNames = listOf("com.instagram.android"),
                fallbackUrl = "https://www.instagram.com",
                accentHex = 0xFFE1306C
            ),
            QuickLaunchApp(
                id = "telegram",
                name = "Telegram",
                packageNames = listOf("org.telegram.messenger", "org.telegram.messenger.web"),
                fallbackUrl = "https://web.telegram.org",
                accentHex = 0xFF229ED9
            )
        )

        fun macroInstagramTurboRule(): MacroRule = MacroRule(
            id = "macro_instagram_turbo",
            name = "Macro_Instagram_Turbo",
            version = "2.1",
            enabled = true,
            platform = MacroPlatformPreset.TURBO_ABONNES,
            targetUrl = "https://app.turboabonnes.com/",
            linkDelaySeconds = 3,
            linkDelayMs = 3000,
            verifyDelaySeconds = 2,
            returnDelayMs = 2000,
            switchBackDelayMs = 1200,
            verifyWaitAfterMs = 2500,
            postVerifyNextDelayMs = 1800,
            autoFollowInTarget = true,
            autoVerify = true,
            autoSkipBroken = true,
            humanJitter = true,
            humanizationMinDelayMs = 600,
            humanizationMaxDelayMs = 1800,
            taskPaceJitterMs = 1200,
            smoothScroll = true,
            targetUrlPattern = "instagram.com",
            networkFilter = NetworkFilter.INSTAGRAM,
            filterLabel = "Instagram 20",
            accountFilter = "@f20antoine",
            emptyStateMarkers = listOf(
                "aucune tâche",
                "0 tâche",
                "plus de tâches",
                "0 disponibles"
            ),
            triggerType = MacroTriggerType.PAGE_LOADED,
            relaunchLinkOnReturn = true,
            sessionDurationMinutes = 60,
            targetTasksGoal = 20,
            batchSize = 20,
            batchDurationTargetSec = 540,
            averageSecondsPerTask = 27,
            pauseBetweenBatchesSec = 60,
            reloadAfterBatchWaitMs = 3000,
            pauseWhenNoTasks = true,
            autoRefreshOnEmptyQueue = true,
            emptyQueueWaitSeconds = 240,
            maxRetriesPerTask = 2,
            verifyButtonKeywords = listOf("Vérifier mon abonnement", "Verifier mon abonnement", "Vérifier"),
            skipButtonKeywords = listOf("Tâche suivante", "Passer"),
            actionButtonKeywords = listOf("Suivre", "Follow", "S'abonner"),
            likeButtonKeywords = emptyList(),
            openTaskButtonKeywords = listOf("Commencer", "Ouvrir"),
            workflowSteps = listOf(
                MacroWorkflowStep("check_insta_tasks_available", MacroActionType.SELECT_NETWORK_FILTER, 400, true),
                MacroWorkflowStep("click_insta_link", MacroActionType.CLICK_LINK_BELOW_CHECK, 3000, true),
                MacroWorkflowStep("click_follow", MacroActionType.WAIT_APP_LOAD_AND_FOLLOW, 2000, true),
                MacroWorkflowStep("switch_back_turbo_mob", MacroActionType.OPEN_CHROME_URL, 1200, true),
                MacroWorkflowStep("verify_subscription", MacroActionType.RETURN_CHROME_AND_VERIFY, 2500, true),
                MacroWorkflowStep("next_task", MacroActionType.CLICK_START_TASK, 1800, true),
                MacroWorkflowStep("pace_to_27s_avg", MacroActionType.RELAUNCH_TASK_LINK, 3000, true)
            ),
            isBuiltIn = false
        )

        fun macroTiktokTurboRule(): MacroRule = MacroRule(
            id = "macro_tiktok_turbo",
            name = "TurboAbonnes TikTok Auto",
            platform = MacroPlatformPreset.TURBO_ABONNES,
            targetUrl = "https://app.turboabonnes.com/",
            targetUrlPattern = "tiktok.com",
            networkFilter = NetworkFilter.TIKTOK,
            triggerType = MacroTriggerType.PAGE_LOADED,
            sessionDurationMinutes = 60,
            targetTasksGoal = 20,
            isBuiltIn = false
        ).clearedCommands()

        fun macroInstaPrRule(): MacroRule = MacroRule(
            id = "macro_insta_pr",
            name = "PR Social Instagram Auto",
            platform = MacroPlatformPreset.PR_SOCIAL,
            targetUrl = "https://pr.social/tasks",
            targetUrlPattern = "instagram.com",
            networkFilter = NetworkFilter.INSTAGRAM,
            triggerType = MacroTriggerType.PAGE_LOADED,
            sessionDurationMinutes = 60,
            targetTasksGoal = 20,
            isBuiltIn = false
        ).clearedCommands()

        fun macroTiktokPrRule(): MacroRule = MacroRule(
            id = "macro_tiktok_pr",
            name = "PR Social TikTok Auto",
            platform = MacroPlatformPreset.PR_SOCIAL,
            targetUrl = "https://pr.social/tasks",
            targetUrlPattern = "tiktok.com",
            networkFilter = NetworkFilter.TIKTOK,
            triggerType = MacroTriggerType.PAGE_LOADED,
            sessionDurationMinutes = 60,
            targetTasksGoal = 20,
            isBuiltIn = false
        ).clearedCommands()

        fun officialPresetRules(): List<MacroRule> = listOf(
            macroInstagramTurboRule(),
            macroTiktokTurboRule(),
            macroInstaPrRule(),
            macroTiktokPrRule()
        )

        fun officialPresetRuleById(id: String): MacroRule? {
            return when (id.trim().lowercase()) {
                "macro_instagram_turbo" -> macroInstagramTurboRule()
                "macro_tiktok_turbo" -> macroTiktokTurboRule()
                "macro_insta_pr" -> macroInstaPrRule()
                "macro_tiktok_pr" -> macroTiktokPrRule()
                else -> null
            }
        }

        fun defaultMacroRules(): List<MacroRule> = officialPresetRules() + listOf(
            MacroRule(
                id = "preset_turbo_abonnes",
                name = "TurboAbonnes (TikTok + IG • 60/h)",
                platform = MacroPlatformPreset.TURBO_ABONNES,
                targetUrl = "https://app.turboabonnes.com/tasks",
                targetUrlPattern = "tiktok.com",
                networkFilter = NetworkFilter.ALL,
                triggerType = MacroTriggerType.PAGE_LOADED,
                sessionDurationMinutes = 60,
                targetTasksGoal = 60,
                isBuiltIn = true
            ).clearedCommands(),
            MacroRule(
                id = "preset_pr_social",
                name = "pr.social Auto-Follow (IG + TikTok)",
                platform = MacroPlatformPreset.PR_SOCIAL,
                targetUrl = "https://pr.social/tasks",
                targetUrlPattern = "instagram.com",
                networkFilter = NetworkFilter.ALL,
                triggerType = MacroTriggerType.PAGE_LOADED,
                sessionDurationMinutes = 60,
                targetTasksGoal = 60,
                isBuiltIn = true
            ).clearedCommands(),
            MacroRule(
                id = "preset_instagram_assist",
                name = "Instagram / TikTok Direct Assist",
                platform = MacroPlatformPreset.INSTAGRAM_WEB,
                targetUrl = "https://www.instagram.com",
                targetUrlPattern = "instagram.com",
                networkFilter = NetworkFilter.INSTAGRAM,
                triggerType = MacroTriggerType.APP_OPENED,
                sessionDurationMinutes = 60,
                targetTasksGoal = 60,
                isBuiltIn = true
            ).clearedCommands()
        )

        fun defaultAccountProfiles(): List<AccountProfile> = listOf(
            AccountProfile(
                id = "acc_1",
                label = "TurboAbonnes",
                handle = "@f20_turbo",
                activeMacroId = "macro_instagram_turbo",
                lastUrl = "https://app.turboabonnes.com/tasks"
            ),
            AccountProfile(
                id = "acc_2",
                label = "PR Social",
                handle = "@f20_prsocial",
                activeMacroId = "preset_pr_social",
                lastUrl = "https://pr.social/tasks"
            )
        )
    }
}
