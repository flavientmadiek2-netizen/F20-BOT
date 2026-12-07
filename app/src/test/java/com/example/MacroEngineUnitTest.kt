package com.example

import com.example.data.AppUpdateState
import com.example.data.CloudAppUpdate
import com.example.data.CloudUserAppRelease
import com.example.data.MacroJsScripts
import com.example.data.selectPreferredAppUpdate
import com.example.data.MacroPlatformPreset
import com.example.data.MacroRepository
import com.example.data.MacroTriggerType
import com.example.data.NetworkFilter
import com.example.data.TaskActionType
import com.example.overlay.OverlayBotEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MacroEngineUnitTest {

    @Test
    fun defaultMacroRulesIncludeTurboAbonnesTasksListAndPrSocial() {
        val rules = MacroRepository.defaultMacroRules()

        val turboIg = rules.first { it.id == "macro_instagram_turbo" }
        assertEquals("Macro_Instagram_Turbo", turboIg.name)
        assertEquals("2.1", turboIg.version)
        assertTrue(turboIg.enabled)
        assertTrue(turboIg.hasCommands())
        assertEquals(MacroPlatformPreset.TURBO_ABONNES, turboIg.platform)
        assertEquals("https://app.turboabonnes.com/", turboIg.targetUrl)
        assertEquals(3, turboIg.linkDelaySeconds)
        assertEquals(3000, turboIg.linkDelayMs)
        assertEquals(2, turboIg.verifyDelaySeconds)
        assertEquals(2000, turboIg.returnDelayMs)
        assertEquals(1200, turboIg.switchBackDelayMs)
        assertEquals(2500, turboIg.verifyWaitAfterMs)
        assertEquals(1800, turboIg.postVerifyNextDelayMs)
        assertEquals(20, turboIg.batchSize)
        assertEquals(540, turboIg.batchDurationTargetSec)
        assertEquals(27, turboIg.averageSecondsPerTask)
        assertEquals(60, turboIg.pauseBetweenBatchesSec)
        assertEquals(3000, turboIg.reloadAfterBatchWaitMs)
        assertEquals(240, turboIg.emptyQueueWaitSeconds)
        assertTrue(turboIg.pauseWhenNoTasks)
        assertEquals(600, turboIg.humanizationMinDelayMs)
        assertEquals(1800, turboIg.humanizationMaxDelayMs)
        assertEquals(1200, turboIg.taskPaceJitterMs)
        assertTrue(turboIg.smoothScroll)
        assertEquals("Instagram 20", turboIg.filterLabel)
        assertEquals("@f20antoine", turboIg.accountFilter)
        assertEquals(listOf("aucune tâche", "0 tâche", "plus de tâches", "0 disponibles"), turboIg.emptyStateMarkers)
        assertTrue(turboIg.autoFollowInTarget)
        assertTrue(turboIg.autoVerify)
        assertTrue(turboIg.autoSkipBroken)
        assertTrue(turboIg.humanJitter)
        assertEquals("instagram.com", turboIg.targetUrlPattern)
        assertEquals(NetworkFilter.INSTAGRAM, turboIg.networkFilter)
        assertTrue(turboIg.relaunchLinkOnReturn)
        assertEquals(60, turboIg.sessionDurationMinutes)
        assertEquals(20, turboIg.targetTasksGoal)
        assertTrue(turboIg.verifyButtonKeywords.contains("Vérifier mon abonnement"))
        assertTrue(turboIg.skipButtonKeywords.contains("Tâche suivante"))
        assertTrue(turboIg.actionButtonKeywords.contains("Suivre"))
        assertTrue(turboIg.openTaskButtonKeywords.isNotEmpty())
        assertEquals(7, turboIg.workflowSteps.size)
        assertEquals(false, turboIg.isBuiltIn)

        val turboTt = rules.first { it.id == "macro_tiktok_turbo" }
        assertEquals(MacroPlatformPreset.TURBO_ABONNES, turboTt.platform)
        assertEquals("https://app.turboabonnes.com/", turboTt.targetUrl)
        assertEquals("tiktok.com", turboTt.targetUrlPattern)
        assertEquals(NetworkFilter.TIKTOK, turboTt.networkFilter)
        assertEquals(20, turboTt.targetTasksGoal)
        assertTrue(!turboTt.enabled)
        assertTrue(!turboTt.hasCommands())

        val instaPr = rules.first { it.id == "macro_insta_pr" }
        assertEquals(MacroPlatformPreset.PR_SOCIAL, instaPr.platform)
        assertEquals("https://pr.social/tasks", instaPr.targetUrl)
        assertEquals("instagram.com", instaPr.targetUrlPattern)
        assertEquals(NetworkFilter.INSTAGRAM, instaPr.networkFilter)
        assertEquals(20, instaPr.targetTasksGoal)
        assertTrue(!instaPr.enabled)
        assertTrue(!instaPr.hasCommands())

        val tiktokPr = rules.first { it.id == "macro_tiktok_pr" }
        assertEquals(MacroPlatformPreset.PR_SOCIAL, tiktokPr.platform)
        assertEquals("https://pr.social/tasks", tiktokPr.targetUrl)
        assertEquals("tiktok.com", tiktokPr.targetUrlPattern)
        assertEquals(NetworkFilter.TIKTOK, tiktokPr.networkFilter)
        assertEquals(20, tiktokPr.targetTasksGoal)
        assertTrue(!tiktokPr.enabled)
        assertTrue(!tiktokPr.hasCommands())

        assertEquals("macro_insta_pr", MacroRepository.officialPresetRuleById("Macro_insta_pr")?.id)
        assertEquals("macro_tiktok_pr", MacroRepository.officialPresetRuleById("Macro_tiktok_pr")?.id)

        val turbo = rules.first { it.id == "preset_turbo_abonnes" }
        assertEquals("https://app.turboabonnes.com/tasks", turbo.targetUrl)
        assertEquals(MacroTriggerType.PAGE_LOADED, turbo.triggerType)
        assertEquals(NetworkFilter.ALL, turbo.networkFilter)
        assertTrue(!turbo.enabled)
        assertTrue(!turbo.hasCommands())

        val prSocial = rules.first { it.id == "preset_pr_social" }
        assertEquals("https://pr.social/tasks", prSocial.targetUrl)
        assertTrue(!prSocial.enabled)
        assertTrue(!prSocial.hasCommands())

        assertTrue(rules.any { it.platform == MacroPlatformPreset.INSTAGRAM_WEB })
        assertTrue(
            rules.filterNot { it.id == "macro_instagram_turbo" }.all { rule ->
                !rule.enabled &&
                    !rule.hasCommands() &&
                    rule.batchSize == 0 &&
                    rule.verifyButtonKeywords.isEmpty() &&
                    rule.skipButtonKeywords.isEmpty() &&
                    rule.actionButtonKeywords.isEmpty() &&
                    rule.likeButtonKeywords.isEmpty() &&
                    rule.openTaskButtonKeywords.isEmpty() &&
                    rule.workflowSteps.isEmpty() &&
                    !rule.autoFollowInTarget &&
                    !rule.autoVerify &&
                    !rule.autoSkipBroken
            }
        )
    }

    @Test
    fun tiktokAndSocialLoginUrlsTriggerMobileAuthMode() {
        assertTrue(com.example.ui.components.isWebAuthOrChallengeUrl("https://www.tiktok.com/login?lang=fr"))
        assertTrue(com.example.ui.components.isWebAuthOrChallengeUrl("https://m.tiktok.com/login/phone-or-email/email"))
        assertTrue(com.example.ui.components.isWebAuthOrChallengeUrl("https://passport.tiktok.com/passport/web/login/"))
        assertTrue(com.example.ui.components.isWebAuthOrChallengeUrl("https://www.instagram.com/accounts/login/"))
        assertTrue(!com.example.ui.components.isWebAuthOrChallengeUrl("https://app.turboabonnes.com/tasks"))
        assertTrue(!com.example.ui.components.isWebAuthOrChallengeUrl("https://pr.social/tasks"))
    }

    @Test
    fun defaultProfilesConfigureTurboAbonnesAndPrSocial() {
        val profiles = MacroRepository.defaultAccountProfiles()
        assertEquals(2, profiles.size)
        assertEquals("TurboAbonnes", profiles[0].label)
        assertEquals("PR Social", profiles[1].label)
        assertEquals("macro_instagram_turbo", profiles[0].activeMacroId)
        assertEquals("preset_pr_social", profiles[1].activeMacroId)
        assertEquals("https://app.turboabonnes.com/tasks", profiles[0].lastUrl)
        assertEquals("https://pr.social/tasks", profiles[1].lastUrl)
    }

    @Test
    fun defaultQuickLaunchAppsIncludeChromeTikTokInstagramTelegram() {
        val apps = MacroRepository.defaultQuickLaunchApps()
        val ids = apps.map { it.id }
        assertTrue(ids.containsAll(listOf("chrome", "tiktok", "instagram", "telegram")))
    }

    @Test
    fun overlayConditionParserClassifiesActionAndNetwork() {
        val (followAction, igNet) = OverlayBotEngine.parseTaskCondition("S'abonner sur Instagram @creator")
        assertEquals(TaskActionType.FOLLOW, followAction)
        assertEquals("IG", igNet)

        val (likeAction, ttNet) = OverlayBotEngine.parseTaskCondition("Aimer la vidéo TikTok")
        assertEquals(TaskActionType.LIKE, likeAction)
        assertEquals("TikTok", ttNet)
    }

    @Test
    fun inspectAndClickScriptsEmbedKeywordsAndGreenCheckDetection() {
        val inspectScript = MacroJsScripts.buildInspectPageScript(
            targetUrlPattern = "tiktok.com",
            verifyKeywords = listOf("Vérifier mon abonnement"),
            skipKeywords = listOf("Le lien ne marche pas"),
            actionKeywords = listOf("Suivre", "Follow"),
            openTaskKeywords = listOf("Commencer", "Ouvrir le lien")
        )
        assertTrue(inspectScript.contains("tiktok.com"))
        assertTrue(inspectScript.contains("Vérifier mon abonnement"))
        assertTrue(inspectScript.contains("Commencer"))
        assertTrue(inspectScript.contains("checkTopY"))
        assertTrue(inspectScript.contains("t.me"))
        assertTrue(inspectScript.contains("captchaOrLimitHint"))
        assertTrue(inspectScript.contains("noTasksHint"))
        assertTrue(inspectScript.contains("verifyFailedHint"))

        val clickScript = MacroJsScripts.buildClickButtonByKeywordsScript(listOf("Suivre", "Follow"))
        assertTrue(clickScript.contains("Suivre"))
        assertTrue(clickScript.contains("following"))

        val verifyAboveCancel = MacroJsScripts.buildClickVerifyAboveCancelScript(listOf("Vérifier mon abonnement"))
        assertTrue(verifyAboveCancel.contains("annuler la tache"))
        assertTrue(verifyAboveCancel.contains("le lien ne marche pas"))
        assertTrue(verifyAboveCancel.contains("confirmer ton abonnement"))

        val clickFirstTaskScript = MacroJsScripts.buildClickTaskBelowFiltersScript(
            openTaskKeywords = listOf("Commencer", "Ouvrir"),
            preferredNetwork = NetworkFilter.INSTAGRAM,
            smoothScroll = true
        )
        assertTrue(clickFirstTaskScript.contains("meilleure recompense"))
        assertTrue(clickFirstTaskScript.contains("preferredBottomY"))
        assertTrue(clickFirstTaskScript.contains("collectCandidates"))
        assertTrue(clickFirstTaskScript.contains("extractRichCardText"))
        assertTrue(clickFirstTaskScript.contains("cursor === 'pointer'"))
    }

    @Test
    fun targetInspectScriptSupportsFollowAndLikeConditions() {
        val followScript = MacroJsScripts.buildInspectAndActOnTargetScript(
            taskType = TaskActionType.FOLLOW,
            followKeywords = listOf("Suivre", "Follow"),
            likeKeywords = listOf("J'aime", "Like"),
            autoAct = true
        )
        assertTrue(followScript.contains("isBrokenOrUnavailable"))
        assertTrue(followScript.contains("isAlreadyCompleted"))
        assertTrue(followScript.contains("isLoginRequired"))
        assertTrue(followScript.contains("Suivre"))
        assertTrue(followScript.contains("data-e2e=\"follow-button\""))
        assertTrue(followScript.contains("nav-following"))
        assertTrue(followScript.contains("impossible de trouver ce compte"))

        val likeScript = MacroJsScripts.buildInspectAndActOnTargetScript(
            taskType = TaskActionType.LIKE,
            followKeywords = listOf("Suivre", "Follow"),
            likeKeywords = listOf("J'aime", "Like"),
            autoAct = true
        )
        assertTrue(likeScript.contains("if (true)"))
        assertTrue(likeScript.contains("J'aime"))
        assertTrue(likeScript.contains("data-e2e=\"like-icon\""))
    }

    @Test
    fun cloudAppUpdateDetectsNewerVersionAndRejectsUnsafeUrls() {
        val available = CloudAppUpdate(
            id = "latest",
            latestVersionCode = 5L,
            latestVersionName = "1.4.0",
            downloadUrl = "https://example.com/f20bot",
            releaseNotes = "Sync MAJ",
            mandatory = false
        ).toAppUpdateState(installedVersionCode = 4, installedVersionName = "1.3.0")
        assertTrue(available is AppUpdateState.UpdateAvailable)
        assertEquals("1.4.0", (available as AppUpdateState.UpdateAvailable).latestVersionName)

        val upToDate = CloudAppUpdate(
            id = "latest",
            latestVersionCode = 4L,
            latestVersionName = "1.3.0",
            downloadUrl = "https://example.com/f20bot"
        ).toAppUpdateState(installedVersionCode = 4, installedVersionName = "1.3.0")
        assertTrue(upToDate is AppUpdateState.UpToDate)

        val unsafeLink = CloudAppUpdate(
            id = "latest",
            latestVersionCode = 6L,
            latestVersionName = "2.0.0",
            downloadUrl = "javascript:alert(1)"
        ).toAppUpdateState(installedVersionCode = 4, installedVersionName = "1.3.0")
        assertTrue(unsafeLink is AppUpdateState.UpToDate)
    }

    @Test
    fun tiktokDesktopWebModeUsesWindowsChromeUserAgentAndWideViewport() {
        assertTrue(com.example.ui.components.DESKTOP_CHROME_UA.contains("Windows NT 10.0"))
        assertTrue(!com.example.ui.components.DESKTOP_CHROME_UA.contains("Mobile"))
        assertEquals("https://www.tiktok.com/", com.example.ui.components.TIKTOK_DESKTOP_WEB_URL)
        assertTrue(com.example.ui.components.DESKTOP_WEB_CSS_JS.contains("width=1280"))
        assertTrue(com.example.ui.components.DESKTOP_WEB_CSS_JS.contains("user-scalable=yes"))
    }

    @Test
    fun userAppReleaseSyncPreservesDownloadUrlAndEnforcesSafeFields() {
        assertTrue(CloudUserAppRelease.isValidSafeUrl("https://example.com/f20.apk"))
        assertTrue(CloudUserAppRelease.isValidSafeUrl("market://details?id=com.example"))
        assertTrue(!CloudUserAppRelease.isValidSafeUrl("javascript:alert(1)"))
        assertTrue(!CloudUserAppRelease.isValidSafeUrl("file:///sdcard/f20.apk"))

        val createMap = CloudUserAppRelease.toCreateMap(
            userId = "uid_123",
            versionCode = 5,
            versionName = "1.4.0",
            downloadUrl = "https://example.com/f20-v1.4.0.apk",
            releaseNotes = "Sync MAJ"
        )
        assertTrue(!createMap.containsKey("id"))
        assertEquals("uid_123", createMap["userId"])
        assertEquals(5L, createMap["latestVersionCode"])

        val updateMap = CloudUserAppRelease.toUpdateMap(
            versionCode = 6,
            versionName = "1.5.0",
            downloadUrl = "https://example.com/f20-v1.5.0.apk",
            releaseNotes = "Hotfix"
        )
        assertTrue(!updateMap.containsKey("id"))
        assertTrue(!updateMap.containsKey("userId"))
        assertEquals(6L, updateMap["latestVersionCode"])

        val globalDoc = CloudAppUpdate(
            id = "latest",
            latestVersionCode = 4L,
            latestVersionName = "1.3.0",
            downloadUrl = "https://example.com/global-v1.3.0.apk"
        )
        val userDoc = CloudUserAppRelease(
            id = "latest",
            userId = "uid_123",
            latestVersionCode = 5L,
            latestVersionName = "1.4.0",
            downloadUrl = "https://example.com/user-v1.4.0.apk"
        )
        val (preferred, source) = selectPreferredAppUpdate(globalDoc, userDoc)
        assertEquals("Firestore (Compte)", source)
        assertEquals(5L, preferred?.latestVersionCode)

        val sameVer = globalDoc.toAppUpdateState(4, "1.3.0", sourceLabel = "Firestore (Global)")
        assertTrue(sameVer is AppUpdateState.UpToDate)
        assertEquals(
            "https://example.com/global-v1.3.0.apk",
            (sameVer as AppUpdateState.UpToDate).downloadUrl
        )
    }

    @Test
    fun fourWorkspacePagesRouteUrlsAndStoreIndependentDesktopModes() {
        assertEquals(com.example.data.WorkspacePage.PR_SOCIAL, com.example.data.WorkspacePage.fromTargetUrl("https://pr.social/tasks"))
        assertEquals(com.example.data.WorkspacePage.TURBO_ABONNES, com.example.data.WorkspacePage.fromTargetUrl("https://app.turboabonnes.com/tasks"))
        assertEquals(com.example.data.WorkspacePage.TIKTOK, com.example.data.WorkspacePage.fromTargetUrl("https://www.tiktok.com/@creator"))
        assertEquals(com.example.data.WorkspacePage.INSTAGRAM, com.example.data.WorkspacePage.fromTargetUrl("https://www.instagram.com/creator/"))

        val initial = com.example.data.AppSettings()
        assertTrue(!initial.isDesktopFor(com.example.data.WorkspacePage.TIKTOK))
        val updated = initial
            .withDesktopFor(com.example.data.WorkspacePage.TIKTOK, true)
            .withDesktopFor(com.example.data.WorkspacePage.INSTAGRAM, false)
            .withDesktopFor(com.example.data.WorkspacePage.PR_SOCIAL, true)
        assertTrue(updated.isDesktopFor(com.example.data.WorkspacePage.TIKTOK))
        assertTrue(!updated.isDesktopFor(com.example.data.WorkspacePage.INSTAGRAM))
        assertTrue(updated.isDesktopFor(com.example.data.WorkspacePage.PR_SOCIAL))
        assertTrue(!updated.isDesktopFor(com.example.data.WorkspacePage.TURBO_ABONNES))
    }

    @Test
    fun cookieSnapshotCryptoHandlesLegacyAndCorruptedCiphertextSafely() {
        val crypto = com.example.data.CookieSnapshotCrypto
        assertEquals("", crypto.encrypt(""))
        assertEquals("", crypto.decryptOrLegacy(""))

        val legacy = "sessionid=abc123; csrftoken=xyz"
        assertTrue(!crypto.isEncrypted(legacy))
        assertEquals(legacy, crypto.decryptOrLegacy(legacy))

        val encryptedMarker = "f20enc:v1:invalid_base64_or_corrupted_payload"
        assertTrue(crypto.isEncrypted(encryptedMarker))
        assertEquals("", crypto.decryptOrLegacy(encryptedMarker))

        // On JVM without AndroidKeyStore, encrypt must return null (never plaintext)
        val encOnJvm = crypto.encrypt(legacy)
        assertTrue(encOnJvm == null || crypto.isEncrypted(encOnJvm))
    }

    @Test
    fun macroInstagramTurboEnabledForTurboAbonnesWhileOtherMacrosStayCleared() {
        val turbo = MacroRepository.macroInstagramTurboRule()
        assertTrue(turbo.enabled)
        assertTrue(turbo.hasCommands())

        // PR Social remains cleared and blocks OverlayBotEngine.requestStart()
        OverlayBotEngine.syncPlatformFromChromeUrl("https://pr.social/tasks")
        val prSynced = OverlayBotEngine.state.value
        assertEquals(false, prSynced.ruleEnabled)
        assertTrue(prSynced.verifyKeywords.isEmpty())
        assertTrue(prSynced.openTaskKeywords.isEmpty())
        OverlayBotEngine.requestStart()
        assertEquals(com.example.data.BotRunStatus.STOPPED, OverlayBotEngine.state.value.runStatus)

        // Switching to TURBO_ABONNES activates Macro_Instagram_Turbo v2.1
        OverlayBotEngine.syncPlatformFromChromeUrl("https://app.turboabonnes.com/")
        val turboSynced = OverlayBotEngine.state.value
        assertEquals(true, turboSynced.ruleEnabled)
        assertEquals("2.1", turboSynced.ruleVersion)
        assertEquals(20, turboSynced.batchSize)
        assertEquals(27, turboSynced.averageSecondsPerTask)
        assertEquals(60, turboSynced.pauseBetweenBatchesSec)
        assertEquals(240, turboSynced.emptyQueueWaitSeconds)
        assertEquals("Instagram 20", turboSynced.filterLabel)
        assertEquals("@f20antoine", turboSynced.accountFilter)
        assertTrue(turboSynced.verifyKeywords.contains("Vérifier mon abonnement"))
        assertTrue(turboSynced.skipKeywords.contains("Tâche suivante"))
        assertTrue(turboSynced.actionKeywords.contains("Suivre"))

        OverlayBotEngine.requestStart()
        assertEquals(com.example.data.BotRunStatus.ACTIVE, OverlayBotEngine.state.value.runStatus)
        OverlayBotEngine.requestStop()
    }
}
