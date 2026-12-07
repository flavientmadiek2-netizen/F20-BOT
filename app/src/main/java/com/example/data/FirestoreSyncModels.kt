package com.example.data

import android.util.Log
import androidx.annotation.Keep
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp
import kotlinx.coroutines.CancellationException
import org.json.JSONArray
import org.json.JSONObject

enum class OperationType(val value: String) {
    CREATE("create"),
    UPDATE("update"),
    DELETE("delete"),
    LIST("list"),
    GET("get"),
    WRITE("write")
}

fun handleFirestoreError(
    exception: Throwable,
    operationType: OperationType,
    path: String?
): String {
    val causes = generateSequence(exception) { it.cause }
    val rootError = causes.firstOrNull { it is FirebaseFirestoreException }
        ?: causes.firstOrNull { it !is CancellationException }
        ?: exception

    val currentUser = runCatching { Firebase.auth.currentUser }.getOrNull()
    val providerInfoList = currentUser?.providerData?.map { provider ->
        JSONObject().apply {
            put("providerId", provider.providerId)
            put("email", provider.email)
        }
    } ?: emptyList()

    val authInfoJson = JSONObject().apply {
        put("userId", currentUser?.uid)
        put("email", currentUser?.email)
        put("emailVerified", currentUser?.isEmailVerified)
        put("tenantId", currentUser?.tenantId)
        put("providerInfo", JSONArray(providerInfoList))
    }

    val errorInfoJson = JSONObject().apply {
        put("error", rootError.message ?: rootError.toString())
        put("operationType", operationType.value)
        put("path", path)
        put("authInfo", authInfoJson)
    }

    val jsonString = errorInfoJson.toString()
    Log.e("FirestoreError", "Firestore Error: $jsonString")
    return jsonString
}

fun formatFirestoreUserMessage(error: Throwable, fallback: String): String {
    val rootError = generateSequence(error) { it.cause }
        .firstOrNull { it is FirebaseFirestoreException }
        ?: error
    val msg = rootError.localizedMessage.orEmpty()
    val isPermissionDenied = (rootError as? FirebaseFirestoreException)?.code ==
        FirebaseFirestoreException.Code.PERMISSION_DENIED ||
        msg.contains("PERMISSION_DENIED", ignoreCase = true) ||
        msg.contains("Missing or insufficient permissions", ignoreCase = true)
    return if (isPermissionDenied) {
        "Permissions Firestore refusées : publiez firestore.rules dans Firebase Console (onglet Firestore > Règles) puis reconnectez votre compte Google."
    } else {
        msg.ifBlank { fallback }
    }
}

sealed interface CloudSyncState {
    data object Idle : CloudSyncState
    data object Syncing : CloudSyncState
    data class Synced(val lastSyncedMs: Long, val syncedRulesCount: Int) : CloudSyncState
    data class Error(val message: String) : CloudSyncState
}

sealed interface MacroUpdateState {
    data object Idle : MacroUpdateState
    data object UpdatingAll : MacroUpdateState
    data class UpdatingSingle(val ruleId: String) : MacroUpdateState
    data class Updated(
        val message: String,
        val updatedAtMs: Long,
        val updatedRuleId: String? = null
    ) : MacroUpdateState
    data class Error(val message: String, val ruleId: String? = null) : MacroUpdateState
}

sealed interface AppUpdateState {
    data object Idle : AppUpdateState
    data object Checking : AppUpdateState
    data class UpToDate(
        val installedVersionCode: Int,
        val installedVersionName: String,
        val checkedAtMs: Long,
        val remotePublished: Boolean,
        val latestVersionCode: Int = 0,
        val latestVersionName: String = "",
        val downloadUrl: String? = null,
        val releaseNotes: String? = null,
        val sourceLabel: String = ""
    ) : AppUpdateState
    data class UpdateAvailable(
        val installedVersionCode: Int,
        val installedVersionName: String,
        val latestVersionCode: Int,
        val latestVersionName: String,
        val downloadUrl: String,
        val releaseNotes: String,
        val mandatory: Boolean,
        val checkedAtMs: Long,
        val sourceLabel: String = "Firestore"
    ) : AppUpdateState
    data class Error(val message: String) : AppUpdateState
}

@Keep
@IgnoreExtraProperties
data class CloudAppUpdate(
    @DocumentId val id: String = "",
    val latestVersionCode: Long = 0L,
    val latestVersionName: String = "",
    val downloadUrl: String = "",
    val releaseNotes: String = "",
    val mandatory: Boolean = false,
    val minSupportedVersionCode: Long = 1L,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun isSafeDownloadUrl(): Boolean {
        val trimmed = downloadUrl.trim()
        return trimmed.startsWith("https://", ignoreCase = true) ||
            trimmed.startsWith("market://", ignoreCase = true)
    }

    fun toAppUpdateState(
        installedVersionCode: Int,
        installedVersionName: String,
        nowMs: Long = System.currentTimeMillis(),
        sourceLabel: String = "Firestore"
    ): AppUpdateState {
        val remoteCode = latestVersionCode.toInt()
        val safeUrl = downloadUrl.trim().takeIf { isSafeDownloadUrl() }
        val resolvedName = latestVersionName.trim().ifBlank { if (remoteCode > 0) "v$remoteCode" else "" }
        return if (remoteCode > installedVersionCode && safeUrl != null) {
            AppUpdateState.UpdateAvailable(
                installedVersionCode = installedVersionCode,
                installedVersionName = installedVersionName,
                latestVersionCode = remoteCode,
                latestVersionName = resolvedName,
                downloadUrl = safeUrl,
                releaseNotes = releaseNotes.ifBlank { "Nouvelle version F20 BOT disponible sur Firestore." },
                mandatory = mandatory || (installedVersionCode < minSupportedVersionCode.toInt()),
                checkedAtMs = nowMs,
                sourceLabel = sourceLabel
            )
        } else {
            AppUpdateState.UpToDate(
                installedVersionCode = installedVersionCode,
                installedVersionName = installedVersionName,
                checkedAtMs = nowMs,
                remotePublished = remoteCode > 0 || safeUrl != null,
                latestVersionCode = remoteCode,
                latestVersionName = resolvedName,
                downloadUrl = safeUrl,
                releaseNotes = releaseNotes.trim().takeIf { it.isNotBlank() },
                sourceLabel = if (remoteCode > 0 || safeUrl != null) sourceLabel else ""
            )
        }
    }
}

@Keep
@IgnoreExtraProperties
data class CloudUserAppRelease(
    @DocumentId val id: String = "",
    val userId: String = "",
    val latestVersionCode: Long = 0L,
    val latestVersionName: String = "",
    val downloadUrl: String = "",
    val releaseNotes: String = "",
    val mandatory: Boolean = false,
    val minSupportedVersionCode: Long = 1L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toCloudAppUpdate(): CloudAppUpdate = CloudAppUpdate(
        id = id,
        latestVersionCode = latestVersionCode,
        latestVersionName = latestVersionName,
        downloadUrl = downloadUrl,
        releaseNotes = releaseNotes,
        mandatory = mandatory,
        minSupportedVersionCode = minSupportedVersionCode,
        updatedAt = updatedAt
    )

    companion object {
        fun isValidSafeUrl(url: String): Boolean {
            val trimmed = url.trim()
            return trimmed.startsWith("https://", ignoreCase = true) ||
                trimmed.startsWith("market://", ignoreCase = true)
        }

        fun toCreateMap(
            userId: String,
            versionCode: Int,
            versionName: String,
            downloadUrl: String,
            releaseNotes: String,
            mandatory: Boolean = false,
            minSupportedVersionCode: Int = 1
        ): Map<String, Any> = mapOf(
            "userId" to userId,
            "latestVersionCode" to versionCode.coerceIn(1, 1_000_000).toLong(),
            "latestVersionName" to versionName.trim().ifBlank { "1.4.0" }.take(40),
            "downloadUrl" to downloadUrl.trim().take(1000),
            "releaseNotes" to releaseNotes.trim().take(1000),
            "mandatory" to mandatory,
            "minSupportedVersionCode" to minSupportedVersionCode.coerceAtLeast(1).toLong(),
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
        )

        fun toUpdateMap(
            versionCode: Int,
            versionName: String,
            downloadUrl: String,
            releaseNotes: String,
            mandatory: Boolean = false,
            minSupportedVersionCode: Int = 1
        ): Map<String, Any> = mapOf(
            "latestVersionCode" to versionCode.coerceIn(1, 1_000_000).toLong(),
            "latestVersionName" to versionName.trim().ifBlank { "1.4.0" }.take(40),
            "downloadUrl" to downloadUrl.trim().take(1000),
            "releaseNotes" to releaseNotes.trim().take(1000),
            "mandatory" to mandatory,
            "minSupportedVersionCode" to minSupportedVersionCode.coerceAtLeast(1).toLong(),
            "updatedAt" to FieldValue.serverTimestamp()
        )
    }
}

fun selectPreferredAppUpdate(
    globalUpdate: CloudAppUpdate?,
    userRelease: CloudUserAppRelease?
): Pair<CloudAppUpdate?, String> {
    val userUpdate = userRelease?.toCloudAppUpdate()
    val validGlobal = globalUpdate?.takeIf { it.isSafeDownloadUrl() || it.latestVersionCode > 0L }
    val validUser = userUpdate?.takeIf { it.isSafeDownloadUrl() || it.latestVersionCode > 0L }
    return when {
        validGlobal == null && validUser == null -> null to ""
        validGlobal != null && validUser == null -> validGlobal to "Firestore (Global)"
        validGlobal == null && validUser != null -> validUser to "Firestore (Compte)"
        else -> {
            val g = validGlobal!!
            val u = validUser!!
            when {
                u.isSafeDownloadUrl() && !g.isSafeDownloadUrl() -> u to "Firestore (Compte)"
                g.isSafeDownloadUrl() && !u.isSafeDownloadUrl() -> g to "Firestore (Global)"
                u.latestVersionCode > g.latestVersionCode -> u to "Firestore (Compte)"
                else -> g to "Firestore (Global)"
            }
        }
    }
}

@Keep
@IgnoreExtraProperties
data class UserSyncProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val email: String = "",
    val displayName: String = "",
    val totalFollows: Long = 0L,
    val totalChecks: Long = 0L,
    val totalSkipped: Long = 0L,
    val totalSessionEarningsUsd: Double = 0.0,
    val relaunchLinkOnReturn: Boolean = true,
    val keepOverlayInBackground: Boolean = true,
    val defaultLinkDelaySeconds: Long = 1L,
    val defaultVerifyDelaySeconds: Long = 2L,
    val overlayTaskClickDelayMs: Long = 600L,
    val overlayReturnDelayMs: Long = 3000L,
    val installedVersionCode: Long = 5L,
    val installedVersionName: String = "1.4.0",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class CloudMacroRule(
    @DocumentId val id: String = "",
    val userId: String = "",
    val name: String = "",
    val platform: String = MacroPlatformPreset.TURBO_ABONNES.name,
    val targetUrl: String = "https://app.turboabonnes.com/tasks",
    val linkDelaySeconds: Long = 1L,
    val linkDelayMs: Long = 500L,
    val verifyDelaySeconds: Long = 3L,
    val returnDelayMs: Long = 3000L,
    val autoFollowInTarget: Boolean = true,
    val autoVerify: Boolean = true,
    val autoSkipBroken: Boolean = true,
    val humanJitter: Boolean = true,
    val targetUrlPattern: String = "instagram.com",
    val networkFilter: String = NetworkFilter.ALL.name,
    val relaunchLinkOnReturn: Boolean = true,
    val sessionDurationMinutes: Long = 60L,
    val targetTasksGoal: Long = 60L,
    val verifyButtonKeywords: List<String> = emptyList(),
    val skipButtonKeywords: List<String> = emptyList(),
    val actionButtonKeywords: List<String> = emptyList(),
    val openTaskButtonKeywords: List<String> = emptyList(),
    val builtIn: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toDomain(): MacroRule {
        val resolvedPlatform = enumValues<MacroPlatformPreset>()
            .firstOrNull { it.name == platform } ?: MacroPlatformPreset.CUSTOM
        val resolvedFilter = enumValues<NetworkFilter>()
            .firstOrNull { it.name == networkFilter } ?: NetworkFilter.ALL
        val officialBase = MacroRepository.officialPresetRuleById(id)
        val fallbackRule = officialBase ?: MacroRule(id = "", name = "", platform = resolvedPlatform, targetUrl = "")
        val resolvedVerify = verifyButtonKeywords.ifEmpty { fallbackRule.verifyButtonKeywords }
        val resolvedSkip = skipButtonKeywords.ifEmpty { fallbackRule.skipButtonKeywords }
        val resolvedAction = actionButtonKeywords.ifEmpty { fallbackRule.actionButtonKeywords }
        val resolvedOpenTask = openTaskButtonKeywords.ifEmpty { fallbackRule.openTaskButtonKeywords }
        val hasAnyCloudCommands = autoFollowInTarget || autoVerify ||
            resolvedVerify.isNotEmpty() || resolvedSkip.isNotEmpty() ||
            resolvedAction.isNotEmpty() || resolvedOpenTask.isNotEmpty()
        val resolvedSteps = if (hasAnyCloudCommands) {
            officialBase?.workflowSteps?.ifEmpty { MacroRule.defaultWorkflowSteps() }
                ?: MacroRule.defaultWorkflowSteps()
        } else {
            emptyList()
        }
        val resolvedEnabled = hasAnyCloudCommands
        return MacroRule(
            id = id.ifBlank { "cloud_rule_${System.currentTimeMillis()}" },
            name = name.ifBlank { officialBase?.name ?: resolvedPlatform.displayName },
            platform = resolvedPlatform,
            targetUrl = targetUrl.ifBlank { officialBase?.targetUrl ?: resolvedPlatform.defaultUrl },
            linkDelaySeconds = linkDelaySeconds.toInt().coerceIn(0, 60),
            linkDelayMs = linkDelayMs.toInt().coerceIn(0, 30000),
            verifyDelaySeconds = verifyDelaySeconds.toInt().coerceIn(0, 60),
            returnDelayMs = returnDelayMs.toInt().coerceIn(0, 30000),
            autoFollowInTarget = autoFollowInTarget,
            autoVerify = autoVerify,
            autoSkipBroken = autoSkipBroken,
            humanJitter = humanJitter,
            targetUrlPattern = targetUrlPattern,
            networkFilter = resolvedFilter,
            relaunchLinkOnReturn = relaunchLinkOnReturn,
            sessionDurationMinutes = sessionDurationMinutes.toInt().coerceIn(1, 1440),
            targetTasksGoal = targetTasksGoal.toInt().coerceIn(1, 5000),
            verifyButtonKeywords = resolvedVerify,
            skipButtonKeywords = resolvedSkip,
            actionButtonKeywords = resolvedAction,
            likeButtonKeywords = fallbackRule.likeButtonKeywords,
            openTaskButtonKeywords = resolvedOpenTask,
            workflowSteps = resolvedSteps,
            autoRefreshOnEmptyQueue = officialBase?.autoRefreshOnEmptyQueue ?: true,
            emptyQueueWaitSeconds = officialBase?.emptyQueueWaitSeconds ?: 10,
            version = officialBase?.version ?: "1.0",
            enabled = resolvedEnabled,
            batchSize = officialBase?.batchSize ?: 0,
            batchDurationTargetSec = officialBase?.batchDurationTargetSec ?: 0,
            averageSecondsPerTask = officialBase?.averageSecondsPerTask ?: 0,
            pauseBetweenBatchesSec = officialBase?.pauseBetweenBatchesSec ?: 0,
            reloadAfterBatchWaitMs = officialBase?.reloadAfterBatchWaitMs ?: 3000,
            pauseWhenNoTasks = officialBase?.pauseWhenNoTasks ?: true,
            humanizationMinDelayMs = officialBase?.humanizationMinDelayMs ?: 600,
            humanizationMaxDelayMs = officialBase?.humanizationMaxDelayMs ?: 1800,
            taskPaceJitterMs = officialBase?.taskPaceJitterMs ?: 0,
            smoothScroll = officialBase?.smoothScroll ?: false,
            filterLabel = officialBase?.filterLabel ?: "",
            accountFilter = officialBase?.accountFilter ?: "",
            emptyStateMarkers = officialBase?.emptyStateMarkers ?: emptyList(),
            switchBackDelayMs = officialBase?.switchBackDelayMs ?: 0,
            verifyWaitAfterMs = officialBase?.verifyWaitAfterMs ?: 0,
            postVerifyNextDelayMs = officialBase?.postVerifyNextDelayMs ?: 0,
            isBuiltIn = builtIn
        )
    }

    companion object {
        private fun sanitizeKeywords(list: List<String>): List<String> =
            list.map { it.trim().take(100) }.filter { it.isNotEmpty() }.take(8)

        fun toCreateMap(userId: String, rule: MacroRule): Map<String, Any> = mapOf(
            "userId" to userId,
            "name" to rule.name.trim().ifBlank { rule.platform.displayName }.take(120),
            "platform" to rule.platform.name,
            "targetUrl" to rule.targetUrl.trim().ifBlank { rule.platform.defaultUrl }.take(500),
            "linkDelaySeconds" to rule.linkDelaySeconds.coerceIn(0, 60).toLong(),
            "linkDelayMs" to rule.linkDelayMs.coerceIn(0, 30000).toLong(),
            "verifyDelaySeconds" to rule.verifyDelaySeconds.coerceIn(0, 60).toLong(),
            "returnDelayMs" to rule.returnDelayMs.coerceIn(0, 30000).toLong(),
            "autoFollowInTarget" to rule.autoFollowInTarget,
            "autoVerify" to rule.autoVerify,
            "autoSkipBroken" to rule.autoSkipBroken,
            "humanJitter" to rule.humanJitter,
            "targetUrlPattern" to rule.targetUrlPattern.take(120),
            "networkFilter" to rule.networkFilter.name,
            "relaunchLinkOnReturn" to rule.relaunchLinkOnReturn,
            "sessionDurationMinutes" to rule.sessionDurationMinutes.coerceIn(1, 1440).toLong(),
            "targetTasksGoal" to rule.targetTasksGoal.coerceIn(1, 5000).toLong(),
            "verifyButtonKeywords" to sanitizeKeywords(rule.verifyButtonKeywords),
            "skipButtonKeywords" to sanitizeKeywords(rule.skipButtonKeywords),
            "actionButtonKeywords" to sanitizeKeywords(rule.actionButtonKeywords),
            "openTaskButtonKeywords" to sanitizeKeywords(rule.openTaskButtonKeywords),
            "builtIn" to rule.isBuiltIn,
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
        )

        fun toUpdateMap(rule: MacroRule): Map<String, Any> = mapOf(
            "name" to rule.name.trim().ifBlank { rule.platform.displayName }.take(120),
            "platform" to rule.platform.name,
            "targetUrl" to rule.targetUrl.trim().ifBlank { rule.platform.defaultUrl }.take(500),
            "linkDelaySeconds" to rule.linkDelaySeconds.coerceIn(0, 60).toLong(),
            "linkDelayMs" to rule.linkDelayMs.coerceIn(0, 30000).toLong(),
            "verifyDelaySeconds" to rule.verifyDelaySeconds.coerceIn(0, 60).toLong(),
            "returnDelayMs" to rule.returnDelayMs.coerceIn(0, 30000).toLong(),
            "autoFollowInTarget" to rule.autoFollowInTarget,
            "autoVerify" to rule.autoVerify,
            "autoSkipBroken" to rule.autoSkipBroken,
            "humanJitter" to rule.humanJitter,
            "targetUrlPattern" to rule.targetUrlPattern.take(120),
            "networkFilter" to rule.networkFilter.name,
            "relaunchLinkOnReturn" to rule.relaunchLinkOnReturn,
            "sessionDurationMinutes" to rule.sessionDurationMinutes.coerceIn(1, 1440).toLong(),
            "targetTasksGoal" to rule.targetTasksGoal.coerceIn(1, 5000).toLong(),
            "verifyButtonKeywords" to sanitizeKeywords(rule.verifyButtonKeywords),
            "skipButtonKeywords" to sanitizeKeywords(rule.skipButtonKeywords),
            "actionButtonKeywords" to sanitizeKeywords(rule.actionButtonKeywords),
            "openTaskButtonKeywords" to sanitizeKeywords(rule.openTaskButtonKeywords),
            "builtIn" to rule.isBuiltIn,
            "updatedAt" to FieldValue.serverTimestamp()
        )
    }
}

@Keep
@IgnoreExtraProperties
data class CloudValidatedTask(
    @DocumentId val id: String = "",
    val userId: String = "",
    val platformName: String = "",
    val network: String = "",
    val taskType: String = TaskActionType.FOLLOW.name,
    val targetHandle: String = "",
    val rewardUsd: Double = 0.0,
    val durationSec: Double = 0.0,
    val validated: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null
) {
    fun toDomain(): ValidatedTaskRecord {
        val resolvedType = enumValues<TaskActionType>()
            .firstOrNull { it.name == taskType } ?: TaskActionType.FOLLOW
        return ValidatedTaskRecord(
            id = id.ifBlank { "task_${createdAt?.toDate()?.time ?: System.currentTimeMillis()}" },
            platformName = platformName.ifBlank { "Macro" },
            network = network.ifBlank { "Social" },
            taskType = resolvedType,
            targetHandle = targetHandle.ifBlank { "Cible" },
            verifiedAtMs = createdAt?.toDate()?.time ?: System.currentTimeMillis(),
            durationSec = if (durationSec > 0.0) durationSec.toFloat() else null,
            rewardUsd = rewardUsd,
            isValidated = validated
        )
    }

    companion object {
        fun toCreateMap(userId: String, record: ValidatedTaskRecord): Map<String, Any> = mapOf(
            "userId" to userId,
            "platformName" to record.platformName.trim().ifBlank { "Macro" }.take(80),
            "network" to record.network.trim().ifBlank { "Social" }.take(40),
            "taskType" to record.taskType.name,
            "targetHandle" to record.targetHandle.trim().ifBlank { "Cible" }.take(120),
            "rewardUsd" to record.rewardUsd.coerceAtLeast(0.0),
            "durationSec" to (record.durationSec?.toDouble()?.coerceAtLeast(0.0) ?: 0.0),
            "validated" to record.isValidated,
            "createdAt" to FieldValue.serverTimestamp()
        )
    }
}
