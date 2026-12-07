package com.example.overlay

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Path
import android.graphics.Rect
import android.os.Build
import android.view.Display
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import com.example.data.BotConditionStatus
import com.example.data.BotRunStatus
import com.example.data.CapturedArtifact
import com.example.data.MacroLogType
import com.example.data.NetworkFilter
import com.example.data.TaskActionType
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import kotlin.coroutines.resume

class MacroAccessibilityService : AccessibilityService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var automationJob: Job? = null
    private var commandJob: Job? = null

    private var currentActivePackage: String = ""
    private var hasVisitedTargetForCurrentTask: Boolean = false

    companion object {
        @Volatile
        var isServiceConnected: Boolean = false
            private set

        private val BROWSER_PACKAGES = setOf(
            "com.android.chrome",
            "com.chrome.beta",
            "com.chrome.dev",
            "com.chrome.canary",
            "com.sec.android.app.sbrowser",
            "org.mozilla.firefox",
            "com.brave.browser",
            "com.opera.browser",
            "com.microsoft.emmx"
        )

        private val TARGET_APP_PACKAGES = setOf(
            "com.instagram.android",
            "com.zhiliaoapp.musically",
            "com.ss.android.ugc.trill",
            "com.zhiliaoapp.musically.go",
            "com.facebook.katana",
            "com.facebook.lite",
            "com.google.android.youtube",
            "com.twitter.android",
            "com.instagram.barcelona",
            "org.telegram.messenger",
            "org.telegram.messenger.web"
        )

        private val VERIFY_KEYWORDS = listOf(
            "verifier mon abonnement",
            "verifier la tache",
            "verifier",
            "valider",
            "confirmer",
            "verify",
            "check subscription"
        )

        private val SKIP_KEYWORDS = listOf(
            "tache suivante",
            "le lien ne marche pas",
            "le lien ne fonctionne pas",
            "lien casse",
            "signaler",
            "annuler la tache",
            "passer",
            "ignorer",
            "skip"
        )

        private val START_TASK_KEYWORDS = listOf(
            "commencer",
            "effectuer",
            "faire la tache",
            "participer",
            "demarrer",
            "executer",
            "start task"
        )

        private val OPEN_TASK_KEYWORDS = listOf(
            "ouvrir le lien",
            "ouvrir la tache",
            "effectuer la tache",
            "faire la tache",
            "acceder a la tache",
            "ouvrir l'application",
            "ouvrir instagram",
            "ouvrir tiktok",
            "ouvrir youtube",
            "ouvrir facebook",
            "ouvrir",
            "commencer",
            "open link",
            "start task",
            "go to link"
        )

        private val FOLLOW_KEYWORDS = listOf(
            "suivre",
            "follow",
            "s'abonner",
            "abonnez-vous",
            "subscribe"
        )

        private val FOLLOW_DONE_KEYWORDS = listOf(
            "suivi",
            "suivie",
            "suivi(e)",
            "following",
            "abonne",
            "abonne(e)",
            "subscribed",
            "demande",
            "requested"
        )

        private val FOLLOW_EXCLUDES = FOLLOW_DONE_KEYWORDS + listOf(
            "se desabonner",
            "unfollow",
            "abonnements",
            "abonnes",
            "followers",
            "suivis"
        )

        private val LIKE_KEYWORDS = listOf(
            "j'aime",
            "aimer",
            "like"
        )

        private val LIKE_EXCLUDES = listOf(
            "je n'aime plus",
            "unlike",
            "retirer"
        )

        private val BROKEN_TARGET_KEYWORDS = listOf(
            "cette page n'est pas disponible",
            "sorry, this page isn't available",
            "page introuvable",
            "page not found",
            "user not found",
            "utilisateur introuvable",
            "compte suspendu",
            "account suspended",
            "contenu indisponible"
        )

        private val CAPTCHA_KEYWORDS = listOf(
            "captcha",
            "recaptcha",
            "hcaptcha",
            "cloudflare",
            "verify you are human",
            "prouvez que vous etes humain",
            "trop de requetes",
            "too many requests"
        )

        private val EMPTY_QUEUE_KEYWORDS = listOf(
            "aucune tache",
            "0 tache",
            "plus de taches",
            "0 disponibles",
            "no tasks available",
            "no more tasks",
            "pas de taches",
            "revenez plus tard",
            "come back later"
        )

        private val NAV_BLACKLIST_KEYWORDS = listOf(
            "accueil",
            "home",
            "profil",
            "profile",
            "retrait",
            "withdraw",
            "historique",
            "history",
            "parametre",
            "settings",
            "deconnexion",
            "logout",
            "menu",
            "fermer",
            "close",
            "tous les reseaux",
            "tous les types",
            "meilleure recompense",
            "plus recente",
            "filtrer",
            "trier"
        )
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        isServiceConnected = true
        OverlayBotEngine.setAccessibilityEnabled(true)

        commandJob?.cancel()
        commandJob = serviceScope.launch {
            OverlayBotEngine.commands.collect { cmd ->
                when (cmd) {
                    OverlayBotEngine.OverlayCommand.Start -> startAutomationLoop()
                    OverlayBotEngine.OverlayCommand.Pause -> stopAutomationLoop()
                    OverlayBotEngine.OverlayCommand.Stop -> stopAutomationLoop()
                    OverlayBotEngine.OverlayCommand.ManualReturnToChrome -> {
                        returnToBrowser(relaunchLink = OverlayBotEngine.state.value.relaunchLinkOnReturn)
                    }
                    OverlayBotEngine.OverlayCommand.TakeScreenshot -> captureScreenNow()
                    OverlayBotEngine.OverlayCommand.ToggleSplitScreen -> toggleSystemSplitScreen()
                }
            }
        }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        val pkg = event?.packageName?.toString().orEmpty()
        if (pkg.isNotBlank() && pkg != packageName) {
            currentActivePackage = pkg
            if (pkg in BROWSER_PACKAGES) {
                OverlayBotEngine.updateState {
                    it.copy(activePackage = pkg, lastBrowserPackage = pkg)
                }
            } else {
                OverlayBotEngine.updateState {
                    it.copy(activePackage = pkg)
                }
            }
        }
    }

    override fun onInterrupt() {
        stopAutomationLoop()
    }

    override fun onDestroy() {
        super.onDestroy()
        isServiceConnected = false
        OverlayBotEngine.setAccessibilityEnabled(false)
        stopAutomationLoop()
        commandJob?.cancel()
        serviceScope.cancel()
    }

    private fun stopAutomationLoop() {
        automationJob?.cancel()
        automationJob = null
    }

    private fun toggleSystemSplitScreen() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            val ok = performGlobalAction(GLOBAL_ACTION_TOGGLE_SPLIT_SCREEN)
            OverlayBotEngine.appendLog(
                MacroLogType.INFO,
                if (ok) "Mode Split écran activé" else "Split écran indisponible sur cet écran"
            )
        } else {
            OverlayBotEngine.appendLog(MacroLogType.ERROR, "Split écran requiert Android 7+")
        }
    }

    private fun captureScreenNow() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            takeScreenshot(
                Display.DEFAULT_DISPLAY,
                mainExecutor,
                object : TakeScreenshotCallback {
                    override fun onSuccess(screenshot: ScreenshotResult) {
                        serviceScope.launch(Dispatchers.IO) {
                            runCatching {
                                val hwBitmap = Bitmap.wrapHardwareBuffer(
                                    screenshot.hardwareBuffer,
                                    screenshot.colorSpace
                                )
                                if (hwBitmap != null) {
                                    val softBitmap = hwBitmap.copy(Bitmap.Config.ARGB_8888, false)
                                    hwBitmap.recycle()
                                    screenshot.hardwareBuffer.close()

                                    val capturesDir = File(filesDir, "captures").apply { mkdirs() }
                                    val ts = System.currentTimeMillis()
                                    val stamp = SimpleDateFormat("HHmmss", Locale.getDefault()).format(Date(ts))
                                    val file = File(capturesDir, "f20_capture_$stamp.png")
                                    FileOutputStream(file).use { out ->
                                        softBitmap.compress(Bitmap.CompressFormat.PNG, 95, out)
                                    }
                                    val kb = (file.length() / 1024L).coerceAtLeast(1L)
                                    softBitmap.recycle()

                                    OverlayBotEngine.onScreenshotSaved(
                                        CapturedArtifact(
                                            id = UUID.randomUUID().toString(),
                                            title = "Capture $stamp",
                                            uriOrPath = file.absolutePath,
                                            isScreenshot = true,
                                            timestampMs = ts,
                                            sizeLabel = "${kb} Ko"
                                        )
                                    )
                                }
                            }.onFailure { err ->
                                OverlayBotEngine.appendLog(MacroLogType.ERROR, "Erreur capture: ${err.message}")
                            }
                        }
                    }

                    override fun onFailure(errorCode: Int) {
                        OverlayBotEngine.appendLog(MacroLogType.ERROR, "Capture refusée (code $errorCode)")
                    }
                }
            )
        } else {
            OverlayBotEngine.appendLog(MacroLogType.ERROR, "Capture système requiert Android 11+ (utilisez la capture F20)")
        }
    }

    private fun overlayJitterMs(st: OverlayBotState): Long {
        if (!st.humanJitter) return 0L
        val minMs = st.humanizationMinDelayMs.coerceAtLeast(0).toLong()
        val maxMs = st.humanizationMaxDelayMs.coerceAtLeast(minMs.toInt()).toLong()
        return if (maxMs <= minMs) minMs else kotlin.random.Random.nextLong(minMs, maxMs + 1L)
    }

    private fun startAutomationLoop() {
        val stCheck = OverlayBotEngine.state.value
        val hasAnyKeyword = stCheck.verifyKeywords.isNotEmpty() ||
            stCheck.skipKeywords.isNotEmpty() ||
            stCheck.actionKeywords.isNotEmpty() ||
            stCheck.openTaskKeywords.isNotEmpty()
        if (!stCheck.ruleEnabled || !hasAnyKeyword) {
            OverlayBotEngine.requestStop()
            return
        }
        hasVisitedTargetForCurrentTask = false
        automationJob?.cancel()
        automationJob = serviceScope.launch {
            while (true) {
                val st = OverlayBotEngine.state.value
                if (st.runStatus != BotRunStatus.ACTIVE || !st.ruleEnabled) break

                // Check task limit for non-batch presets; batch presets repeat after batch_end_sequence
                if (st.batchSize <= 0 && st.targetTasksGoal > 0 && st.verifiedCount >= st.targetTasksGoal) {
                    OverlayBotEngine.appendLog(
                        MacroLogType.INFO,
                        "Limite de tâches atteinte : ${st.verifiedCount}/${st.targetTasksGoal}"
                    )
                    OverlayBotEngine.requestStop()
                    break
                }
                if (st.sessionStartedAtMs > 0L) {
                    val elapsedMs = (System.currentTimeMillis() - st.sessionStartedAtMs).coerceAtLeast(0L)
                    val durationLimitMs = st.sessionDurationMinutes.coerceAtLeast(1).toLong() * 60_000L
                    if (elapsedMs >= durationLimitMs) {
                        val elapsedMin = elapsedMs / 60_000L
                        OverlayBotEngine.appendLog(
                            MacroLogType.INFO,
                            "Durée maximale atteinte : ${st.verifiedCount}/${st.targetTasksGoal} tâches en ${elapsedMin} min"
                        )
                        OverlayBotEngine.requestStop()
                        break
                    }
                }

                when (st.phase) {
                    OverlayPhase.IDLE, OverlayPhase.SCANNING_LIST -> {
                        delay(st.taskClickDelayMs.toLong() + overlayJitterMs(st).coerceAtMost(900L))
                        if (OverlayBotEngine.state.value.runStatus != BotRunStatus.ACTIVE) break

                        val root = rootInActiveWindow
                        val pkg = root?.packageName?.toString() ?: currentActivePackage

                        if (pkg in TARGET_APP_PACKAGES) {
                            OverlayBotEngine.updateState {
                                it.copy(
                                    phase = OverlayPhase.ACTING_IN_TARGET,
                                    statusMessage = "Appli cible détectée..."
                                )
                            }
                            continue
                        }

                        if (pkg !in BROWSER_PACKAGES && pkg != packageName) {
                            OverlayBotEngine.updateState {
                                it.copy(statusMessage = "Ouverture Chrome sur le lien...")
                            }
                            OverlayBotEngine.launchChromeWithTaskUrl(
                                this@MacroAccessibilityService,
                                st.targetUrl,
                                st.lastBrowserPackage
                            )
                            delay(900L)
                            continue
                        }

                        if (root != null) {
                            processBrowserTaskList(root)
                        } else {
                            delay(240L)
                        }
                    }

                    OverlayPhase.READING_CONDITION, OverlayPhase.OPENING_TARGET_LINK -> {
                        delay(260L)
                        if (OverlayBotEngine.state.value.runStatus != BotRunStatus.ACTIVE) break

                        val root = rootInActiveWindow
                        val pkg = root?.packageName?.toString() ?: currentActivePackage
                        if (pkg in TARGET_APP_PACKAGES || isChromeShowingTargetSite(root)) {
                            OverlayBotEngine.updateState {
                                it.copy(
                                    phase = OverlayPhase.ACTING_IN_TARGET,
                                    statusMessage = "Profil ouvert (${it.currentNetwork})..."
                                )
                            }
                            continue
                        }

                        if (root != null) {
                            val nodes = collectVisibleNodes(root)
                            val allText = nodes.joinToString(" ") { it.text }.trim()
                            if (allText.isNotBlank()) {
                                val (taskType, network) = OverlayBotEngine.parseTaskCondition(allText)
                                OverlayBotEngine.updateState {
                                    it.copy(currentTaskType = taskType, currentNetwork = network)
                                }
                            }

                            // Priority 1: Link positioned directly below the green checkmark (✓) or modal social link
                            val linkBelowCheck = findLinkBelowGreenCheck(nodes)
                                ?: findSocialUrlNode(nodes)
                                ?: findMatchingNode(nodes, OPEN_TASK_KEYWORDS.filter { it != "commencer" })

                            if (linkBelowCheck != null) {
                                hasVisitedTargetForCurrentTask = true
                                OverlayBotEngine.updateState {
                                    it.copy(
                                        phase = OverlayPhase.OPENING_TARGET_LINK,
                                        statusMessage = "Clic lien sous check vert (${it.currentNetwork})..."
                                    )
                                }
                                OverlayBotEngine.appendLog(
                                    MacroLogType.LINK_FETCHED,
                                    "Lien sous check vert (${OverlayBotEngine.state.value.currentNetwork}) -> ouverture appli"
                                )
                                clickNodeOrTap(linkBelowCheck)

                                var enteredTarget = false
                                for (i in 0 until 16) {
                                    delay(220L)
                                    val r = rootInActiveWindow
                                    val p = r?.packageName?.toString() ?: currentActivePackage
                                    if (p in TARGET_APP_PACKAGES || isChromeShowingTargetSite(r)) {
                                        enteredTarget = true
                                        break
                                    }
                                }
                                if (enteredTarget) {
                                    OverlayBotEngine.updateState {
                                        it.copy(
                                            phase = OverlayPhase.ACTING_IN_TARGET,
                                            statusMessage = "Appli ouverte • Recherche « Suivre »..."
                                        )
                                    }
                                } else {
                                    OverlayBotEngine.updateState {
                                        it.copy(
                                            phase = OverlayPhase.SCANNING_LIST,
                                            statusMessage = "Nouvelle analyse de l'interface..."
                                        )
                                    }
                                }
                            } else if (hasVisitedTargetForCurrentTask) {
                                val verifyNode = findVerifyAboveCancelNode(nodes) ?: findMatchingNode(nodes, VERIFY_KEYWORDS)
                                if (verifyNode != null) {
                                    OverlayBotEngine.updateState {
                                        it.copy(phase = OverlayPhase.VERIFYING)
                                    }
                                } else {
                                    OverlayBotEngine.updateState {
                                        it.copy(phase = OverlayPhase.SCANNING_LIST)
                                    }
                                }
                            } else {
                                // Check if "Commencer" is still visible
                                val startBtn = findMatchingNode(nodes, START_TASK_KEYWORDS)
                                if (startBtn != null) {
                                    clickNodeOrTap(startBtn)
                                    delay(340L)
                                } else {
                                    OverlayBotEngine.updateState {
                                        it.copy(phase = OverlayPhase.SCANNING_LIST)
                                    }
                                }
                            }
                        }
                    }

                    OverlayPhase.ACTING_IN_TARGET -> {
                        hasVisitedTargetForCurrentTask = true
                        var actedOrHandled = false
                        // Poll up to ~6s for TikTok / Instagram profile to render quickly
                        for (attempt in 0 until 24) {
                            if (OverlayBotEngine.state.value.runStatus != BotRunStatus.ACTIVE) break
                            val root = rootInActiveWindow
                            val pkg = root?.packageName?.toString() ?: currentActivePackage

                            if (pkg in BROWSER_PACKAGES && !isChromeShowingTargetSite(root)) {
                                OverlayBotEngine.updateState {
                                    it.copy(
                                        phase = OverlayPhase.VERIFYING,
                                        statusMessage = "Retour Chrome détecté • Vérif..."
                                    )
                                }
                                actedOrHandled = true
                                break
                            }

                            if (root != null) {
                                val nodes = collectVisibleNodes(root)
                                val normText = OverlayBotEngine.normalizeText(nodes.joinToString(" ") { it.text })

                                // 1. Broken/unavailable profile check
                                if (BROKEN_TARGET_KEYWORDS.any { normText.contains(it) }) {
                                    OverlayBotEngine.appendLog(MacroLogType.SKIPPED, "Profil indisponible -> retour Chrome")
                                    OverlayBotEngine.updateState {
                                        it.copy(
                                            shouldSkipOnReturn = true,
                                            conditionStatus = BotConditionStatus.TARGET_BROKEN,
                                            phase = OverlayPhase.RETURNING_TO_CHROME,
                                            statusMessage = "Lien cassé • Retour Chrome..."
                                        )
                                    }
                                    actedOrHandled = true
                                    break
                                }

                                val currentTask = OverlayBotEngine.state.value.currentTaskType

                                // 2. Already completed check ("Suivi(e)" / "Following")
                                val alreadyDone = if (currentTask == TaskActionType.LIKE) {
                                    nodes.any { node ->
                                        val t = OverlayBotEngine.normalizeText(node.text)
                                        LIKE_EXCLUDES.any { t == it || t.contains(it) }
                                    }
                                } else {
                                    nodes.any { node ->
                                        val t = OverlayBotEngine.normalizeText(node.text)
                                        FOLLOW_DONE_KEYWORDS.any { t == it }
                                    }
                                }

                                if (alreadyDone) {
                                    val profileHandle = extractHandleHint(nodes)
                                    OverlayBotEngine.recordTaskDone(profileHandle)
                                    val waitMs = OverlayBotEngine.state.value.returnDelayMs.coerceAtLeast(1000)
                                    OverlayBotEngine.appendLog(MacroLogType.ACTION_CLICKED, "Déjà « Suivi(e) » -> pause ${waitMs / 1000f}s puis retour")
                                    OverlayBotEngine.updateState {
                                        it.copy(
                                            phase = OverlayPhase.WAIT_BEFORE_RETURN,
                                            countdownSec = waitMs / 1000f,
                                            statusMessage = String.format(Locale.US, "Suivi(e) ✓ • Pause %.1fs", waitMs / 1000f)
                                        )
                                    }
                                    actedOrHandled = true
                                    break
                                }

                                // 3. Perform 1 auto-click on "Suivre" -> stay returnDelayMs after click -> return
                                val activeFollowKeys = (OverlayBotEngine.state.value.actionKeywords.map {
                                    OverlayBotEngine.normalizeText(it)
                                }.filter { it.isNotBlank() } + FOLLOW_KEYWORDS).distinct()
                                val targetNode = if (currentTask == TaskActionType.LIKE) {
                                    findMatchingNode(nodes, LIKE_KEYWORDS, LIKE_EXCLUDES)
                                } else {
                                    findMatchingNode(nodes, activeFollowKeys, FOLLOW_EXCLUDES)
                                }

                                if (targetNode != null) {
                                    clickNodeOrTap(targetNode)
                                    var becameFollowed = false
                                    for (check in 0 until 4) {
                                        delay(200L)
                                        val afterRoot = rootInActiveWindow ?: break
                                        val afterNodes = collectVisibleNodes(afterRoot)
                                        becameFollowed = afterNodes.any { n ->
                                            val t = OverlayBotEngine.normalizeText(n.text)
                                            FOLLOW_DONE_KEYWORDS.any { t == it }
                                        }
                                        if (becameFollowed) break
                                    }

                                    val waitMs = OverlayBotEngine.state.value.returnDelayMs.coerceAtLeast(1000)
                                    val profileHandle = extractHandleHint(nodes)
                                    OverlayBotEngine.recordTaskDone(profileHandle)
                                    OverlayBotEngine.appendLog(
                                        MacroLogType.ACTION_CLICKED,
                                        if (becameFollowed) "« ${targetNode.text} » -> « Suivi(e) » (pause ${waitMs / 1000f}s)" else "Clic « ${targetNode.text} » (pause ${waitMs / 1000f}s)"
                                    )
                                    OverlayBotEngine.updateState {
                                        it.copy(
                                            phase = OverlayPhase.WAIT_BEFORE_RETURN,
                                            countdownSec = waitMs / 1000f,
                                            statusMessage = String.format(
                                                Locale.US,
                                                "%s -> Suivi(e) • Pause %.1fs",
                                                currentTask.shortLabel,
                                                waitMs / 1000f
                                            )
                                        )
                                    }
                                    actedOrHandled = true
                                    break
                                }
                            }
                            delay(240L)
                        }

                        if (!actedOrHandled && OverlayBotEngine.state.value.runStatus == BotRunStatus.ACTIVE) {
                            val waitMs = OverlayBotEngine.state.value.returnDelayMs.coerceAtLeast(1000)
                            OverlayBotEngine.updateState {
                                it.copy(
                                    phase = OverlayPhase.WAIT_BEFORE_RETURN,
                                    countdownSec = waitMs / 1000f,
                                    statusMessage = String.format(Locale.US, "Retour page tâche dans %.1fs", waitMs / 1000f)
                                )
                            }
                        }
                    }

                    OverlayPhase.WAIT_BEFORE_RETURN -> {
                        val currentOv = OverlayBotEngine.state.value
                        var remainingMs = currentOv.returnDelayMs.coerceAtLeast(1000) +
                            overlayJitterMs(currentOv).toInt()
                        while (remainingMs > 0 && OverlayBotEngine.state.value.runStatus == BotRunStatus.ACTIVE) {
                            val sec = remainingMs / 1000f
                            OverlayBotEngine.updateState {
                                it.copy(
                                    countdownSec = sec,
                                    statusMessage = String.format(Locale.US, "Pause post-clic : %.1fs", sec)
                                )
                            }
                            val step = minOf(200, remainingMs)
                            delay(step.toLong())
                            remainingMs -= step
                        }
                        if (OverlayBotEngine.state.value.runStatus == BotRunStatus.ACTIVE) {
                            OverlayBotEngine.updateState {
                                it.copy(
                                    phase = OverlayPhase.RETURNING_TO_CHROME,
                                    countdownSec = 0f,
                                    statusMessage = "Retour vers Chrome..."
                                )
                            }
                        }
                    }

                    OverlayPhase.RETURNING_TO_CHROME -> {
                        returnToBrowser(relaunchLink = false)
                        val ovAfterReturn = OverlayBotEngine.state.value
                        val switchWait = if (ovAfterReturn.switchBackDelayMs > 0) {
                            ovAfterReturn.switchBackDelayMs.toLong() + overlayJitterMs(ovAfterReturn)
                        } else {
                            450L
                        }
                        delay(switchWait)
                        OverlayBotEngine.updateState {
                            it.copy(
                                phase = OverlayPhase.VERIFYING,
                                statusMessage = "Recherche « Vérifier mon abonnement »..."
                            )
                        }
                    }

                    OverlayPhase.VERIFYING -> {
                        delay(200L)
                        if (OverlayBotEngine.state.value.runStatus != BotRunStatus.ACTIVE) break

                        val root = rootInActiveWindow
                        val pkg = root?.packageName?.toString() ?: currentActivePackage
                        if (pkg !in BROWSER_PACKAGES) {
                            returnToBrowser(relaunchLink = false)
                        }

                        val browserRoot = rootInActiveWindow
                        if (browserRoot != null) {
                            val nodes = collectVisibleNodes(browserRoot)
                            val ovState = OverlayBotEngine.state.value
                            val skip = ovState.shouldSkipOnReturn
                            if (skip) {
                                val activeSkipKeys = (ovState.skipKeywords.map {
                                    OverlayBotEngine.normalizeText(it)
                                }.filter { it.isNotBlank() } + SKIP_KEYWORDS).distinct()
                                val skipNode = findMatchingNode(nodes, activeSkipKeys)
                                if (skipNode != null) {
                                    clickNodeOrTap(skipNode)
                                }
                                OverlayBotEngine.updateState {
                                    it.copy(
                                        shouldSkipOnReturn = false,
                                        skippedCount = it.skippedCount + 1,
                                        phase = if (it.relaunchLinkOnReturn) OverlayPhase.RELAUNCHING_LINK else OverlayPhase.SCANNING_LIST,
                                        conditionStatus = BotConditionStatus.READY,
                                        statusMessage = "Tâche passée • Relance lien..."
                                    )
                                }
                            } else {
                                var verifyNode = findVerifyAboveCancelNode(nodes)
                                var attempt = 0
                                while (verifyNode == null && attempt < 3 && OverlayBotEngine.state.value.runStatus == BotRunStatus.ACTIVE) {
                                    dispatchScrollDownGesture()
                                    delay(260L)
                                    rootInActiveWindow?.let { scrolledRoot ->
                                        verifyNode = findVerifyAboveCancelNode(collectVisibleNodes(scrolledRoot))
                                    }
                                    attempt++
                                }
                                val taskStartMs = ovState.currentTaskStartedAtMs
                                var verifiedThisCycle = false
                                if (verifyNode != null) {
                                    clickNodeOrTap(verifyNode!!)
                                    OverlayBotEngine.appendLog(MacroLogType.VERIFY_OK, "« ${verifyNode!!.text} » cliqué")
                                    val waitAfterVerify = if (ovState.verifyWaitAfterMs > 0) {
                                        ovState.verifyWaitAfterMs.toLong() + overlayJitterMs(ovState)
                                    } else {
                                        650L
                                    }
                                    delay(waitAfterVerify)
                                    OverlayBotEngine.recordTaskCompletedDuration()
                                    verifiedThisCycle = true
                                } else {
                                    OverlayBotEngine.appendLog(MacroLogType.INFO, "Bouton Vérifier absent -> suite")
                                }

                                val nextState = OverlayBotEngine.state.value
                                val batchDone = nextState.batchSize > 0 && nextState.batchCompletedCount >= nextState.batchSize
                                if (verifiedThisCycle && batchDone && nextState.pauseBetweenBatchesSec > 0) {
                                    OverlayBotEngine.appendLog(
                                        MacroLogType.INFO,
                                        "Lot ${nextState.batchCompletedCount}/${nextState.batchSize} terminé -> pause ${nextState.pauseBetweenBatchesSec}s"
                                    )
                                    OverlayBotEngine.updateState {
                                        it.copy(
                                            phase = OverlayPhase.COOLDOWN,
                                            batchPausePendingReset = true,
                                            isEmptyQueueCooldown = false,
                                            conditionStatus = BotConditionStatus.RATE_LIMITED,
                                            statusMessage = "Lot ${nextState.batchSize}/${nextState.batchSize} • Pause ${nextState.pauseBetweenBatchesSec}s"
                                        )
                                    }
                                } else {
                                    var clickedNextTaskBtn = false
                                    if (verifiedThisCycle && nextState.postVerifyNextDelayMs > 0) {
                                        rootInActiveWindow?.let { postRoot ->
                                            val postNodes = collectVisibleNodes(postRoot)
                                            val nextKeys = (nextState.skipKeywords.map {
                                                OverlayBotEngine.normalizeText(it)
                                            }.filter { it.isNotBlank() } + listOf("tache suivante")).distinct()
                                            val nextBtn = findMatchingNode(postNodes, nextKeys)
                                            if (nextBtn != null) {
                                                clickNodeOrTap(nextBtn)
                                                clickedNextTaskBtn = true
                                                OverlayBotEngine.appendLog(MacroLogType.INFO, "Clic « ${nextBtn.text} »")
                                                delay(nextState.postVerifyNextDelayMs.toLong() + overlayJitterMs(nextState))
                                            }
                                        }
                                    }
                                    if (verifiedThisCycle && nextState.averageSecondsPerTask > 0 && taskStartMs > 0L) {
                                        val elapsed = (System.currentTimeMillis() - taskStartMs).coerceAtLeast(0L)
                                        val jitterSign = if (kotlin.random.Random.nextBoolean()) 1L else -1L
                                        val paceJitter = if (nextState.taskPaceJitterMs > 0) {
                                            kotlin.random.Random.nextLong(0L, nextState.taskPaceJitterMs.toLong() + 1L) * jitterSign
                                        } else 0L
                                        val targetMs = (nextState.averageSecondsPerTask.toLong() * 1000L + paceJitter).coerceAtLeast(1000L)
                                        val remainingPace = (targetMs - elapsed).coerceAtLeast(0L)
                                        if (remainingPace > 0L) {
                                            delay(remainingPace)
                                        }
                                    }
                                    val durText = nextState.lastTaskDurationSec?.let { String.format(Locale.US, "%.0fs", it) } ?: "OK"
                                    val shouldRelaunchNow = nextState.relaunchLinkOnReturn && !clickedNextTaskBtn
                                    OverlayBotEngine.updateState {
                                        it.copy(
                                            phase = if (shouldRelaunchNow) OverlayPhase.RELAUNCHING_LINK else OverlayPhase.SCANNING_LIST,
                                            conditionStatus = BotConditionStatus.READY,
                                            statusMessage = if (shouldRelaunchNow) {
                                                "Validé ($durText) • Relance lien de départ..."
                                            } else {
                                                "Validé ($durText) • Tâche suivante..."
                                            }
                                        )
                                    }
                                }
                            }
                        } else {
                            OverlayBotEngine.updateState {
                                it.copy(phase = OverlayPhase.RELAUNCHING_LINK)
                            }
                        }
                    }

                    OverlayPhase.RELAUNCHING_LINK -> {
                        hasVisitedTargetForCurrentTask = false
                        val curr = OverlayBotEngine.state.value
                        val wasBatchReset = curr.batchPausePendingReset
                        OverlayBotEngine.appendLog(MacroLogType.INFO, "Relance lien Chrome : ${curr.targetUrl}")
                        OverlayBotEngine.launchChromeWithTaskUrl(
                            context = this@MacroAccessibilityService,
                            url = curr.targetUrl,
                            browserPackage = curr.lastBrowserPackage.ifBlank { "com.android.chrome" }
                        )
                        // Wait for Chrome interface to reload and show tasks swiftly
                        val reloadWait = if (wasBatchReset) curr.reloadAfterBatchWaitMs.coerceAtLeast(1000).toLong() else 1000L
                        delay(reloadWait)
                        for (waitIdx in 0 until 10) {
                            if (OverlayBotEngine.state.value.runStatus != BotRunStatus.ACTIVE) break
                            val r = rootInActiveWindow
                            val p = r?.packageName?.toString() ?: currentActivePackage
                            if (p in BROWSER_PACKAGES && r != null) {
                                val n = collectVisibleNodes(r)
                                val hasTasksReady = n.any {
                                    val txt = OverlayBotEngine.normalizeText(it.text)
                                    txt.contains("commencer") || txt.contains("tous les types") ||
                                        txt.contains("meilleure recompense") || txt.contains("tous les reseaux") ||
                                        txt.contains("s'abonner") || txt.contains("tiktok") || txt.contains("instagram")
                                }
                                if (hasTasksReady) break
                            }
                            delay(240L)
                        }
                        if (OverlayBotEngine.state.value.runStatus == BotRunStatus.ACTIVE) {
                            OverlayBotEngine.updateState {
                                it.copy(
                                    phase = OverlayPhase.SCANNING_LIST,
                                    batchPausePendingReset = false,
                                    batchCompletedCount = if (wasBatchReset) 0 else it.batchCompletedCount,
                                    currentTaskStartedAtMs = System.currentTimeMillis(),
                                    statusMessage = if (wasBatchReset && it.batchSize > 0) {
                                        "Nouveau lot (0/${it.batchSize}) • Clic 1ère tâche..."
                                    } else {
                                        "Interface prête • Clic 1ère tâche..."
                                    }
                                )
                            }
                        }
                    }

                    OverlayPhase.COOLDOWN -> {
                        val currOv = OverlayBotEngine.state.value
                        val waitSecTotal = when {
                            currOv.batchPausePendingReset -> currOv.pauseBetweenBatchesSec.coerceIn(5, 600)
                            currOv.isEmptyQueueCooldown -> currOv.emptyQueueWaitSeconds.coerceIn(4, 600)
                            else -> currOv.emptyQueueWaitSeconds.coerceIn(4, 60)
                        }
                        for (sec in waitSecTotal downTo 1) {
                            if (OverlayBotEngine.state.value.runStatus != BotRunStatus.ACTIVE) break
                            OverlayBotEngine.updateState {
                                it.copy(
                                    countdownSec = sec.toFloat(),
                                    statusMessage = if (it.batchPausePendingReset) {
                                        "Pause lot (${it.batchSize}) • Relance ${sec}s"
                                    } else {
                                        "File vide • Relance ${sec}s"
                                    }
                                )
                            }
                            delay(1000L)
                        }
                        if (OverlayBotEngine.state.value.runStatus == BotRunStatus.ACTIVE) {
                            OverlayBotEngine.updateState {
                                it.copy(
                                    phase = if (it.relaunchLinkOnReturn || it.batchPausePendingReset) OverlayPhase.RELAUNCHING_LINK else OverlayPhase.SCANNING_LIST,
                                    isEmptyQueueCooldown = false,
                                    conditionStatus = BotConditionStatus.READY,
                                    statusMessage = "Relance de la page des tâches..."
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    private suspend fun processBrowserTaskList(root: AccessibilityNodeInfo) {
        findUrlBarText(root)?.let { OverlayBotEngine.syncPlatformFromChromeUrl(it) }
        OverlayBotEngine.pushWave(0.45f)
        val nodes = collectVisibleNodes(root)
        val fullNorm = OverlayBotEngine.normalizeText(nodes.joinToString(" ") { it.text })
        val currentState = OverlayBotEngine.state.value

        // 1. Safety conditions: Captcha / Rate limit
        if (CAPTCHA_KEYWORDS.any { fullNorm.contains(it) }) {
            OverlayBotEngine.appendLog(MacroLogType.ERROR, "Captcha / Limite détectée — pause")
            OverlayBotEngine.updateState {
                it.copy(
                    runStatus = BotRunStatus.PAUSED,
                    conditionStatus = BotConditionStatus.CAPTCHA_DETECTED,
                    statusMessage = "Captcha détecté • Résolvez puis reprenez"
                )
            }
            stopAutomationLoop()
            return
        }

        // 2. Empty queue condition
        val allEmptyMarkers = (EMPTY_QUEUE_KEYWORDS + currentState.emptyStateMarkers.map {
            OverlayBotEngine.normalizeText(it)
        }.filter { it.isNotBlank() }).distinct()
        if (allEmptyMarkers.any { fullNorm.contains(it) }) {
            val waitSec = currentState.emptyQueueWaitSeconds.coerceIn(4, 600)
            OverlayBotEngine.appendLog(MacroLogType.INFO, "Aucune tâche disponible — attente ${waitSec}s")
            OverlayBotEngine.updateState {
                it.copy(
                    phase = OverlayPhase.COOLDOWN,
                    isEmptyQueueCooldown = true,
                    batchPausePendingReset = false,
                    conditionStatus = BotConditionStatus.NO_TASKS_AVAILABLE,
                    statusMessage = "File vide • Pause ${waitSec}s..."
                )
            }
            return
        }

        // 3. If we already visited the social target, verify immediately above Annuler la tache
        if (hasVisitedTargetForCurrentTask) {
            val verifyNode = findVerifyAboveCancelNode(nodes) ?: findMatchingNode(nodes, VERIFY_KEYWORDS)
            if (verifyNode != null) {
                OverlayBotEngine.updateState {
                    it.copy(
                        phase = OverlayPhase.VERIFYING,
                        conditionStatus = BotConditionStatus.VERIFY_PENDING,
                        statusMessage = "Vérification en attente..."
                    )
                }
                return
            }
        }

        // 4. Link below green checkmark (or task modal social URL / action link) ready to open
        val linkBelowCheck = findLinkBelowGreenCheck(nodes)
            ?: findSocialUrlNode(nodes)
            ?: findMatchingNode(nodes, OPEN_TASK_KEYWORDS.filter { it != "commencer" && it != "ouvrir" })
        if (linkBelowCheck != null) {
            val (taskType, network) = OverlayBotEngine.parseTaskCondition(fullNorm.take(600))
            OverlayBotEngine.updateState {
                it.copy(
                    phase = OverlayPhase.OPENING_TARGET_LINK,
                    conditionStatus = BotConditionStatus.TASK_DETECTED,
                    currentTaskType = taskType,
                    currentNetwork = network,
                    statusMessage = "Lien sous check vert ($network) • Ouverture..."
                )
            }
            return
        }

        // 5. Look for "Commencer" or 1st task under "Tous les types - Meilleure récompense"
        val startOrTaskNode = findTaskStartButtonUnderNetworks(nodes, currentState.networkFilter)
            ?: findFirstTaskListItem(nodes, currentState.networkFilter)

        if (startOrTaskNode != null) {
            hasVisitedTargetForCurrentTask = false
            val (taskType, network) = OverlayBotEngine.parseTaskCondition(startOrTaskNode.contextText)
            OverlayBotEngine.appendLog(
                MacroLogType.INFO,
                "Tâche sous Meilleure récompense (${taskType.shortLabel} • $network) -> clic « ${startOrTaskNode.text} »"
            )
            OverlayBotEngine.updateState {
                it.copy(
                    phase = OverlayPhase.READING_CONDITION,
                    conditionStatus = BotConditionStatus.TASK_DETECTED,
                    currentTaskType = taskType,
                    currentNetwork = network,
                    currentTaskStartedAtMs = if (it.currentTaskStartedAtMs == 0L) System.currentTimeMillis() else it.currentTaskStartedAtMs,
                    statusMessage = "Clic « ${startOrTaskNode.text} » ($network)..."
                )
            }
            clickNodeOrTap(startOrTaskNode)
        } else {
            val verifyFallback = findVerifyAboveCancelNode(nodes) ?: findMatchingNode(nodes, VERIFY_KEYWORDS)
            if (verifyFallback != null) {
                OverlayBotEngine.updateState {
                    it.copy(
                        phase = OverlayPhase.VERIFYING,
                        conditionStatus = BotConditionStatus.VERIFY_PENDING,
                        statusMessage = "Vérification de l'abonnement..."
                    )
                }
            } else {
                OverlayBotEngine.updateState {
                    it.copy(
                        conditionStatus = BotConditionStatus.READY,
                        statusMessage = "Sélection 1ère tâche sous Meilleure récompense..."
                    )
                }
            }
        }
    }

    private suspend fun returnToBrowser(relaunchLink: Boolean) {
        val st = OverlayBotEngine.state.value
        val browserPkg = st.lastBrowserPackage.ifBlank { "com.android.chrome" }
        val activePkg = rootInActiveWindow?.packageName?.toString() ?: currentActivePackage

        if (relaunchLink) {
            OverlayBotEngine.launchChromeWithTaskUrl(this, st.targetUrl, browserPkg)
            return
        }

        if (activePkg in BROWSER_PACKAGES) {
            return
        }

        performGlobalAction(GLOBAL_ACTION_BACK)
        for (i in 0 until 5) {
            delay(150L)
            val nowPkg = rootInActiveWindow?.packageName?.toString() ?: currentActivePackage
            if (nowPkg in BROWSER_PACKAGES) return
        }

        performGlobalAction(GLOBAL_ACTION_BACK)
        for (i in 0 until 4) {
            delay(150L)
            val nowPkg = rootInActiveWindow?.packageName?.toString() ?: currentActivePackage
            if (nowPkg in BROWSER_PACKAGES) return
        }

        runCatching {
            val intent = packageManager.getLaunchIntentForPackage(browserPkg)?.apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)
            }
            if (intent != null) {
                startActivity(intent)
                for (i in 0 until 8) {
                    delay(160L)
                    val nowPkg = rootInActiveWindow?.packageName?.toString() ?: currentActivePackage
                    if (nowPkg in BROWSER_PACKAGES) return
                }
            }
        }
    }

    private data class IndexedNode(
        val node: AccessibilityNodeInfo,
        val text: String,
        val contextText: String,
        val bounds: Rect
    )

    private fun collectVisibleNodes(root: AccessibilityNodeInfo): List<IndexedNode> {
        val result = mutableListOf<IndexedNode>()
        val stack = ArrayDeque<AccessibilityNodeInfo>()
        stack.addLast(root)
        var visited = 0
        while (stack.isNotEmpty() && visited < 420) {
            val current = stack.removeFirst()
            visited++
            if (!current.isVisibleToUser) continue

            val rect = Rect()
            current.getBoundsInScreen(rect)
            val rawText = listOfNotNull(
                current.text?.toString(),
                current.contentDescription?.toString()
            ).joinToString(" ").trim()

            if (rawText.isNotBlank() && rect.width() > 6 && rect.height() > 6) {
                val parentText = current.parent?.let { p ->
                    buildString {
                        for (i in 0 until minOf(p.childCount, 8)) {
                            val ch = p.getChild(i) ?: continue
                            ch.text?.let { append(it).append(' ') }
                            ch.contentDescription?.let { append(it).append(' ') }
                        }
                    }
                }.orEmpty()
                result.add(
                    IndexedNode(
                        node = current,
                        text = rawText,
                        contextText = "$rawText $parentText".trim(),
                        bounds = rect
                    )
                )
            }
            for (i in 0 until current.childCount) {
                current.getChild(i)?.let { stack.addLast(it) }
            }
        }
        return result
    }

    private fun isChromeShowingTargetSite(root: AccessibilityNodeInfo?): Boolean {
        if (root == null) return false
        val urlNode = findUrlBarText(root) ?: return false
        val normUrl = OverlayBotEngine.normalizeText(urlNode)
        return normUrl.contains("instagram.com") ||
            normUrl.contains("tiktok.com") ||
            normUrl.contains("facebook.com") ||
            normUrl.contains("youtube.com") ||
            normUrl.contains("x.com") ||
            normUrl.contains("twitter.com") ||
            normUrl.contains("t.me")
    }

    private fun findUrlBarText(root: AccessibilityNodeInfo): String? {
        val stack = ArrayDeque<AccessibilityNodeInfo>()
        stack.addLast(root)
        var visited = 0
        while (stack.isNotEmpty() && visited < 90) {
            val n = stack.removeFirst()
            visited++
            val viewId = n.viewIdResourceName.orEmpty()
            if (viewId.contains("url_bar") || viewId.contains("location_bar")) {
                return n.text?.toString()
            }
            for (i in 0 until n.childCount) {
                n.getChild(i)?.let { stack.addLast(it) }
            }
        }
        return null
    }

    private fun findMatchingNode(
        nodes: List<IndexedNode>,
        keywords: List<String>,
        excludes: List<String> = emptyList()
    ): IndexedNode? {
        return nodes
            .sortedBy { it.bounds.top }
            .firstOrNull { item ->
                val norm = OverlayBotEngine.normalizeText(item.text)
                if (norm.isBlank() || norm.length > 60) return@firstOrNull false
                if (excludes.any { ex -> norm == ex || (ex.length >= 5 && norm.contains(ex)) }) return@firstOrNull false
                keywords.any { kw -> norm == kw || norm.contains(kw) }
            }
    }

    private fun extractHandleHint(nodes: List<IndexedNode>): String {
        val handleRegex = Regex("@[a-zA-Z0-9._]{2,32}")
        for (item in nodes) {
            val match = handleRegex.find(item.text)
            if (match != null) return match.value
        }
        return ""
    }

    private fun findFilterBarBottom(nodes: List<IndexedNode>): Int {
        val screenHeight = resources.displayMetrics.heightPixels
        val maxAnchorHeight = (screenHeight * 0.11f).toInt().coerceAtLeast(140)
        val filterCandidates = nodes.filter { item ->
            val norm = OverlayBotEngine.normalizeText(item.text)
            item.bounds.top >= (screenHeight * 0.05f).toInt() &&
                item.bounds.bottom <= (screenHeight * 0.65f).toInt() &&
                item.bounds.height() <= maxAnchorHeight &&
                norm.length <= 75 &&
                (norm.contains("meilleure recompense") ||
                    norm.contains("tous les types") ||
                    norm.contains("tous les reseaux"))
        }
        val preferred = filterCandidates
            .filter { OverlayBotEngine.normalizeText(it.text).contains("meilleure recompense") }
            .minOfOrNull { it.bounds.bottom }
        val anchorBottom = preferred ?: filterCandidates.minOfOrNull { it.bounds.bottom }
        return anchorBottom ?: (screenHeight * 0.14f).toInt()
    }

    /**
     * Finds a clickable link / URL positioned directly below a green checkmark (✓ / check)
     * or above "Confirmer ton abonnement" inside TurboAbonnes & PR Social task modals.
     */
    private fun findLinkBelowGreenCheck(nodes: List<IndexedNode>): IndexedNode? {
        val screenHeight = resources.displayMetrics.heightPixels
        val topThreshold = (screenHeight * 0.12f).toInt()
        val confirmBoxTop = nodes.firstOrNull { item ->
            val norm = OverlayBotEngine.normalizeText(item.text)
            norm.contains("confirmer ton abonnement") ||
                norm.contains("confirmer votre abonnement") ||
                norm.contains("verifier mon abonnement") ||
                norm.contains("annuler la tache")
        }?.bounds?.top

        val checkNode = nodes.firstOrNull { item ->
            if (item.bounds.top < topThreshold) return@firstOrNull false
            val norm = OverlayBotEngine.normalizeText(item.text)
            item.text.contains("✓") || item.text.contains("✔") || item.text.contains("✅") ||
                (confirmBoxTop != null && (norm == "check" || norm == "ok" || norm == "valide" ||
                    norm.contains("cliquez sur le lien") || norm.contains("etape 1")))
        }

        val minY = checkNode?.bounds?.bottom?.minus(18) ?: topThreshold
        val maxY = confirmBoxTop ?: (checkNode?.bounds?.bottom?.plus((screenHeight * 0.34f).toInt()) ?: return null)
        if (checkNode == null && confirmBoxTop == null) return null

        return nodes
            .filter { item ->
                item.bounds.top >= minY && item.bounds.top <= maxY
            }
            .sortedBy { it.bounds.top }
            .firstOrNull { item ->
                val norm = OverlayBotEngine.normalizeText(item.text)
                if (norm.contains("verifier") || norm.contains("commencer") || norm.contains("annuler") || norm.contains("confirmer")) {
                    return@firstOrNull false
                }
                norm.contains("http") ||
                    norm.contains("tiktok.com") ||
                    norm.contains("instagram.com") ||
                    norm.contains("t.me/") ||
                    norm.contains("ouvrir le lien") ||
                    norm.contains("acceder") ||
                    norm.contains("ouvrir") ||
                    norm.startsWith("@")
            }
    }

    private fun findSocialUrlNode(nodes: List<IndexedNode>): IndexedNode? {
        val minTop = findFilterBarBottom(nodes)
        val screenHeight = resources.displayMetrics.heightPixels
        return nodes
            .filter { it.bounds.top >= minTop && it.bounds.bottom <= (screenHeight * 0.90f).toInt() }
            .sortedBy { it.bounds.top }
            .firstOrNull { item ->
                val norm = OverlayBotEngine.normalizeText(item.text)
                norm.contains("instagram.com/") ||
                    norm.contains("tiktok.com/") ||
                    norm.contains("t.me/") ||
                    norm.contains("youtube.com/") ||
                    norm.contains("facebook.com/")
            }
    }

    /**
     * Locates "Commencer" button below "Tous les types - Meilleure récompense" / "Tous les réseaux"
     * matching the selected NetworkFilter.
     */
    private fun findTaskStartButtonUnderNetworks(
        nodes: List<IndexedNode>,
        filter: NetworkFilter
    ): IndexedNode? {
        val screenHeight = resources.displayMetrics.heightPixels
        val minTop = findFilterBarBottom(nodes)

        val candidates = nodes
            .filter { it.bounds.top >= minTop - 6 && it.bounds.bottom <= (screenHeight * 0.94f).toInt() }
            .sortedBy { it.bounds.top }

        val filterKeyword = when (filter) {
            NetworkFilter.TIKTOK -> "tiktok"
            NetworkFilter.INSTAGRAM -> "instagram"
            NetworkFilter.TELEGRAM -> "telegram"
            NetworkFilter.ALL -> null
        }

        if (filterKeyword != null) {
            val filtered = candidates.firstOrNull { item ->
                val norm = OverlayBotEngine.normalizeText(item.text)
                val ctx = OverlayBotEngine.normalizeText(item.contextText)
                START_TASK_KEYWORDS.any { norm.contains(it) } && ctx.contains(filterKeyword)
            }
            if (filtered != null) return filtered
        }

        return candidates.firstOrNull { item ->
            val norm = OverlayBotEngine.normalizeText(item.text)
            if (NAV_BLACKLIST_KEYWORDS.any { norm == it || norm.contains(it) }) return@firstOrNull false
            START_TASK_KEYWORDS.any { norm == it || norm.contains(it) }
        }
    }

    private fun findFirstTaskListItem(
        nodes: List<IndexedNode>,
        filter: NetworkFilter
    ): IndexedNode? {
        val screenHeight = resources.displayMetrics.heightPixels
        val topThreshold = findFilterBarBottom(nodes)
        val taskIndicators = listOf(
            "s'abonner sur tiktok", "s'abonner sur instagram",
            "suivre", "follow", "s'abonner", "abonner", "aimer", "j'aime", "like",
            "instagram", "tiktok", "telegram", "youtube", "facebook", "threads",
            "faire", "effectuer", "commencer", "demarrer", "gagner", "participer",
            "voir", "$", "€", "pts", "coin", "@"
        )

        val candidates = nodes
            .filter { it.bounds.top >= topThreshold - 10 && it.bounds.bottom <= (screenHeight * 0.94f).toInt() }
            .sortedBy { it.bounds.top }

        val filterKeyword = when (filter) {
            NetworkFilter.TIKTOK -> "tiktok"
            NetworkFilter.INSTAGRAM -> "instagram"
            NetworkFilter.TELEGRAM -> "telegram"
            NetworkFilter.ALL -> null
        }

        val matchingList = candidates.filter { item ->
            val norm = OverlayBotEngine.normalizeText(item.text)
            val ctxNorm = OverlayBotEngine.normalizeText(item.contextText)
            if (norm.length < 2 || norm.length > 180) return@filter false
            if (NAV_BLACKLIST_KEYWORDS.any { nav -> norm == nav || norm.contains(nav) }) return@filter false
            if (norm.contains("turboabonnes.com") || norm.contains("pr.social")) return@filter false
            taskIndicators.any { ind -> ctxNorm.contains(ind) }
        }

        val topItem = matchingList.firstOrNull()
        if (filterKeyword != null && topItem != null && matchingList.size > 1) {
            val topCtx = OverlayBotEngine.normalizeText(topItem.contextText)
            val otherExplicitNetwork = listOf("tiktok", "instagram", "telegram", "youtube", "facebook")
                .any { it != filterKeyword && topCtx.contains(it) }
            if (!topCtx.contains(filterKeyword) && otherExplicitNetwork) {
                val preferred = matchingList.firstOrNull {
                    OverlayBotEngine.normalizeText(it.contextText).contains(filterKeyword)
                }
                if (preferred != null) return preferred
            }
        }

        return topItem ?: candidates.firstOrNull { item ->
            val norm = OverlayBotEngine.normalizeText(item.text)
            norm.length in 2..120 &&
                !NAV_BLACKLIST_KEYWORDS.any { nav -> norm == nav || norm.contains(nav) } &&
                item.bounds.height() in 24..320
        }
    }

    private suspend fun clickNodeOrTap(item: IndexedNode) {
        var clickable: AccessibilityNodeInfo? = item.node
        var hops = 0
        while (clickable != null && !clickable.isClickable && hops < 4) {
            clickable = clickable.parent
            hops++
        }
        val clicked = clickable?.performAction(AccessibilityNodeInfo.ACTION_CLICK) == true
        if (!clicked) {
            val cx = item.bounds.centerX().toFloat().coerceAtLeast(1f)
            val cy = item.bounds.centerY().toFloat().coerceAtLeast(1f)
            dispatchTapGesture(cx, cy)
        }
        delay(130L)
    }

    /**
     * Finds "Vérifier mon abonnement" inside the "Confirmer ton abonnement" card,
     * directly above "Annuler la tâche" / "Le lien ne marche pas".
     */
    private fun findVerifyAboveCancelNode(nodes: List<IndexedNode>): IndexedNode? {
        val cancelTopY = nodes.firstOrNull { item ->
            val norm = OverlayBotEngine.normalizeText(item.text)
            norm.contains("annuler la tache") ||
                norm.contains("le lien ne marche pas") ||
                norm.contains("le lien ne fonctionne pas")
        }?.bounds?.top

        val confirmHeader = nodes.firstOrNull { item ->
            val norm = OverlayBotEngine.normalizeText(item.text)
            norm.contains("confirmer ton abonnement") || norm.contains("confirmer votre abonnement")
        }

        val candidates = nodes.filter { item ->
            val norm = OverlayBotEngine.normalizeText(item.text)
            if (norm.isBlank() || norm.length > 60) return@filter false
            if (norm.contains("annuler") || norm.contains("ne marche pas") || norm.contains("confirmer ton abonnement")) {
                return@filter false
            }
            VERIFY_KEYWORDS.any { kw -> norm == kw || norm.contains(kw) }
        }

        if (candidates.isNotEmpty()) {
            return candidates.maxByOrNull { item ->
                var score = 0
                val norm = OverlayBotEngine.normalizeText(item.text)
                if (norm.contains("verifier mon abonnement")) score += 100
                if (cancelTopY != null && item.bounds.bottom <= cancelTopY + 12 && item.bounds.top >= cancelTopY - 320) {
                    score += 60
                }
                if (confirmHeader != null && item.bounds.top >= confirmHeader.bounds.bottom - 12) {
                    score += 40
                }
                score
            }
        }

        // Fallback: any clickable text directly above "Annuler la tâche / Le lien ne marche pas" inside Confirmer ton abonnement
        if (cancelTopY != null) {
            val minTop = confirmHeader?.bounds?.bottom ?: (cancelTopY - 260)
            return nodes
                .filter { item ->
                    val norm = OverlayBotEngine.normalizeText(item.text)
                    item.bounds.top >= minTop &&
                        item.bounds.bottom <= cancelTopY + 8 &&
                        !norm.contains("annuler") &&
                        !norm.contains("ne marche pas") &&
                        !norm.contains("confirmer ton abonnement")
                }
                .sortedByDescending { it.bounds.bottom }
                .firstOrNull()
        }

        return null
    }

    private suspend fun dispatchScrollDownGesture(): Boolean =
        suspendCancellableCoroutine { cont ->
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.N) {
                if (cont.isActive) cont.resume(false)
                return@suspendCancellableCoroutine
            }
            val w = resources.displayMetrics.widthPixels.toFloat()
            val h = resources.displayMetrics.heightPixels.toFloat()
            val path = Path().apply {
                moveTo(w * 0.5f, h * 0.68f)
                lineTo(w * 0.5f, h * 0.36f)
            }
            val stroke = GestureDescription.StrokeDescription(path, 0L, 160L)
            val gesture = GestureDescription.Builder().addStroke(stroke).build()
            val dispatched = dispatchGesture(
                gesture,
                object : GestureResultCallback() {
                    override fun onCompleted(gestureDescription: GestureDescription?) {
                        if (cont.isActive) cont.resume(true)
                    }

                    override fun onCancelled(gestureDescription: GestureDescription?) {
                        if (cont.isActive) cont.resume(false)
                    }
                },
                null
            )
            if (!dispatched && cont.isActive) {
                cont.resume(false)
            }
        }

    private suspend fun dispatchTapGesture(x: Float, y: Float): Boolean =
        suspendCancellableCoroutine { cont ->
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.N) {
                if (cont.isActive) cont.resume(false)
                return@suspendCancellableCoroutine
            }
            val path = Path().apply { moveTo(x, y) }
            val stroke = GestureDescription.StrokeDescription(path, 0L, 45L)
            val gesture = GestureDescription.Builder().addStroke(stroke).build()
            val dispatched = dispatchGesture(
                gesture,
                object : GestureResultCallback() {
                    override fun onCompleted(gestureDescription: GestureDescription?) {
                        if (cont.isActive) cont.resume(true)
                    }

                    override fun onCancelled(gestureDescription: GestureDescription?) {
                        if (cont.isActive) cont.resume(false)
                    }
                },
                null
            )
            if (!dispatched && cont.isActive) {
                cont.resume(false)
            }
        }
}
