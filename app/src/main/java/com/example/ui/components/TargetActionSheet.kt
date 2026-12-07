package com.example.ui.components

import android.annotation.SuppressLint
import android.content.Intent
import android.graphics.Bitmap
import android.os.Message
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.TextView
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.clickable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Computer
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.data.BotWorkerState
import com.example.ui.theme.JetBrainsMonoFontFamily

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun TargetActionSheet(
    worker: BotWorkerState,
    webViewPool: RetainedWebViewPool,
    onRegisterWebView: (WebView) -> Unit,
    onUnregisterWebView: (WebView) -> Unit,
    onLoadingChanged: (Boolean) -> Unit,
    onToggleDesktopMode: () -> Unit,
    onOpenExternal: (String) -> Unit,
    onCloseAndVerify: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val targetUrl = worker.targetSheetUrl ?: return
    val poolKey = 100 + worker.slotIndex
    var lastRequestedUrl by remember(worker.slotIndex) { mutableStateOf<String?>(null) }
    var webViewRef by remember(worker.slotIndex) { mutableStateOf<WebView?>(null) }
    var recoveryAttempt by remember(worker.slotIndex) { mutableIntStateOf(0) }

    val latestLoadingChanged by androidx.compose.runtime.rememberUpdatedState(onLoadingChanged)
    val latestUnregister by androidx.compose.runtime.rememberUpdatedState(onUnregisterWebView)
    val latestDesktopMode by androidx.compose.runtime.rememberUpdatedState(worker.targetSheetDesktopMode)

    BackHandler(enabled = worker.isTargetSheetOpen) {
        onDismiss()
    }

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
        tonalElevation = 8.dp,
        modifier = modifier
            .fillMaxSize()
            .padding(8.dp)
            .testTag("target_action_sheet_${worker.slotIndex}")
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surfaceVariant)
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    val isAuthSheet = isWebAuthOrChallengeUrl(targetUrl)
                    Text(
                        text = when {
                            worker.targetSheetDesktopMode -> "${worker.targetSheetTitle} • Web Ordi"
                            isAuthSheet -> "${worker.targetSheetTitle} • Web Mobile"
                            else -> "${worker.currentTaskType.shortLabel} • ${worker.targetSheetTitle} (90%)"
                        },
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = targetUrl,
                        fontFamily = JetBrainsMonoFontFamily,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = if (worker.targetSheetDesktopMode) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.surface
                        },
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        modifier = Modifier
                            .clickable(onClick = onToggleDesktopMode)
                            .testTag("target_desktop_toggle_${worker.slotIndex}")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Computer,
                                contentDescription = "Mode Web Ordi",
                                modifier = Modifier.size(13.dp),
                                tint = if (worker.targetSheetDesktopMode) {
                                    MaterialTheme.colorScheme.onPrimary
                                } else {
                                    MaterialTheme.colorScheme.onSurface
                                }
                            )
                            Spacer(Modifier.width(3.dp))
                            Text(
                                text = "Ordi",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = if (worker.targetSheetDesktopMode) {
                                    MaterialTheme.colorScheme.onPrimary
                                } else {
                                    MaterialTheme.colorScheme.onSurface
                                }
                            )
                        }
                    }
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.primaryContainer,
                        modifier = Modifier
                            .clickable {
                                val loginUrl = if (targetUrl.lowercase().contains("tiktok")) {
                                    TIKTOK_MOBILE_LOGIN_URL
                                } else {
                                    INSTAGRAM_MOBILE_LOGIN_URL
                                }
                                lastRequestedUrl = loginUrl
                                webViewRef?.loadUrl(loginUrl)
                            }
                            .testTag("target_login_btn_${worker.slotIndex}")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Person,
                                contentDescription = "Connexion compte",
                                modifier = Modifier.size(13.dp),
                                tint = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            Spacer(Modifier.width(3.dp))
                            Text(
                                text = "Compte",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                    }
                    IconButton(onClick = { onOpenExternal(targetUrl) }) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                            contentDescription = "Ouvrir dans l'app externe",
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Fermer l'onglet cible",
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            if (worker.targetSheetLoading) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth().height(2.dp))
            }

            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                key(worker.slotIndex, recoveryAttempt) {
                    AndroidView(
                        factory = { ctx ->
                            val created = runCatching {
                                webViewPool.getOrCreate(poolKey) { useSoftwareLayer ->
                                    VerticalOnlyWebView(ctx).apply {
                                        layoutParams = ViewGroup.LayoutParams(
                                            ViewGroup.LayoutParams.MATCH_PARENT,
                                            ViewGroup.LayoutParams.MATCH_PARENT
                                        )
                                        setLayerType(
                                            if (useSoftwareLayer) View.LAYER_TYPE_SOFTWARE else View.LAYER_TYPE_NONE,
                                            null
                                        )
                                        settings.javaScriptEnabled = true
                                        settings.domStorageEnabled = true
                                        settings.databaseEnabled = true
                                        settings.allowFileAccess = false
                                        settings.allowFileAccessFromFileURLs = false
                                        settings.allowUniversalAccessFromFileURLs = false
                                        settings.cacheMode = WebSettings.LOAD_DEFAULT
                                        settings.useWideViewPort = true
                                        settings.loadWithOverviewMode = true
                                        settings.textZoom = if (latestDesktopMode) 100 else 90
                                        settings.layoutAlgorithm = WebSettings.LayoutAlgorithm.TEXT_AUTOSIZING
                                        settings.setSupportMultipleWindows(true)
                                        settings.javaScriptCanOpenWindowsAutomatically = true
                                        settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                                        applyWebViewModeSettings(this, latestDesktopMode, targetUrl)
                                        runCatching {
                                            CookieManager.getInstance().setAcceptCookie(true)
                                            CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
                                        }
                                    }
                                }
                            }
                            val wv = created.getOrNull()
                            if (wv != null) {
                                wv.webChromeClient = object : WebChromeClient() {
                                    override fun onProgressChanged(view: WebView?, newProgress: Int) {
                                        val currUrl = view?.url.orEmpty()
                                        if (newProgress >= 85 && currUrl.startsWith("http") && currUrl != "about:blank") {
                                            latestLoadingChanged(false)
                                        }
                                    }

                                    override fun onCreateWindow(
                                        view: WebView?,
                                        isDialog: Boolean,
                                        isUserGesture: Boolean,
                                        resultMsg: Message?
                                    ): Boolean {
                                        val transport = resultMsg?.obj as? WebView.WebViewTransport ?: return false
                                        val popupCatcher = runCatching {
                                            WebView(ctx).apply {
                                                if (wv.layerType == View.LAYER_TYPE_SOFTWARE) {
                                                    setLayerType(View.LAYER_TYPE_SOFTWARE, null)
                                                }
                                                settings.javaScriptEnabled = true
                                                settings.domStorageEnabled = true
                                                settings.databaseEnabled = true
                                                settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                                                settings.allowFileAccess = false
                                                settings.allowFileAccessFromFileURLs = false
                                                settings.allowUniversalAccessFromFileURLs = false
                                                settings.userAgentString = if (latestDesktopMode) DESKTOP_CHROME_UA else MOBILE_CHROME_UA
                                                runCatching {
                                                    CookieManager.getInstance().setAcceptCookie(true)
                                                    CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
                                                }
                                                webViewClient = object : WebViewClient() {
                                                    override fun shouldOverrideUrlLoading(
                                                        pView: WebView?,
                                                        req: WebResourceRequest?
                                                    ): Boolean {
                                                        val pu = req?.url?.toString().orEmpty()
                                                        if (pu.startsWith("https://", ignoreCase = true)) {
                                                            wv.loadUrl(pu)
                                                            runCatching { pView?.destroy() }
                                                            return true
                                                        }
                                                        return false
                                                    }

                                                    override fun onPageStarted(
                                                        pView: WebView?,
                                                        url: String?,
                                                        favicon: Bitmap?
                                                    ) {
                                                        val pu = url.orEmpty()
                                                        if (pu.startsWith("https://", ignoreCase = true)) {
                                                            wv.loadUrl(pu)
                                                            runCatching {
                                                                pView?.stopLoading()
                                                                pView?.destroy()
                                                            }
                                                        }
                                                    }

                                                    override fun onRenderProcessGone(
                                                        pView: WebView?,
                                                        detail: RenderProcessGoneDetail?
                                                    ): Boolean {
                                                        runCatching { pView?.destroy() }
                                                        return true
                                                    }
                                                }
                                            }
                                        }.getOrNull() ?: return false
                                        transport.webView = popupCatcher
                                        resultMsg.sendToTarget()
                                        return true
                                    }
                                }
                                wv.webViewClient = object : WebViewClient() {
                                    override fun shouldOverrideUrlLoading(
                                        view: WebView?,
                                        request: WebResourceRequest?
                                    ): Boolean {
                                        val url = request?.url?.toString().orEmpty()
                                        if (url.startsWith("intent://")) {
                                            val fallback = runCatching {
                                                Intent.parseUri(url, Intent.URI_INTENT_SCHEME)
                                                    .getStringExtra("browser_fallback_url")
                                            }.getOrNull()
                                            if (!fallback.isNullOrBlank() && fallback.startsWith("https://", ignoreCase = true)) {
                                                view?.loadUrl(fallback)
                                            }
                                            return true
                                        }
                                        return !url.startsWith("https://", ignoreCase = true)
                                    }

                                    override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                                        if (url != null && url != "about:blank") {
                                            applyWebViewModeSettings(view, latestDesktopMode, url)
                                            latestLoadingChanged(true)
                                        }
                                    }

                                    override fun onPageCommitVisible(view: WebView?, url: String?) {
                                        if (url != null && url != "about:blank") {
                                            applyAdaptiveViewportCss(
                                                view,
                                                url,
                                                isTargetSheet = true,
                                                isDesktopMode = latestDesktopMode
                                            )
                                        }
                                    }

                                    override fun onPageFinished(view: WebView?, url: String?) {
                                        if (url != null && url != "about:blank") {
                                            applyAdaptiveViewportCss(
                                                view,
                                                url,
                                                isTargetSheet = true,
                                                isDesktopMode = latestDesktopMode
                                            )
                                            runCatching { CookieManager.getInstance().flush() }
                                            latestLoadingChanged(false)
                                        }
                                    }

                                    override fun onReceivedError(
                                        view: WebView?,
                                        request: WebResourceRequest?,
                                        error: WebResourceError?
                                    ) {
                                        if (request?.isForMainFrame == true) {
                                            latestLoadingChanged(false)
                                        }
                                    }

                                    override fun onRenderProcessGone(
                                        view: WebView?,
                                        detail: RenderProcessGoneDetail?
                                    ): Boolean {
                                        view?.let { latestUnregister(it) }
                                        webViewPool.markRenderProcessGone(poolKey, view)
                                        webViewRef = null
                                        if (recoveryAttempt < 2) {
                                            recoveryAttempt++
                                        } else {
                                            latestLoadingChanged(false)
                                        }
                                        return true
                                    }
                                }
                                webViewRef = wv
                                onRegisterWebView(wv)
                                if (lastRequestedUrl != targetUrl) {
                                    lastRequestedUrl = targetUrl
                                    wv.loadUrl(targetUrl)
                                }
                                wv
                            } else {
                                TextView(ctx).apply {
                                    gravity = Gravity.CENTER
                                    text = "Impossible de charger l'aperçu — ouvrez en externe."
                                    setPadding(32, 32, 32, 32)
                                    latestLoadingChanged(false)
                                }
                            }
                        },
                        update = { view ->
                            val wv = view as? WebView ?: return@AndroidView
                            applyWebViewModeSettings(wv, latestDesktopMode, wv.url ?: targetUrl)
                            if (lastRequestedUrl != targetUrl) {
                                lastRequestedUrl = targetUrl
                                wv.loadUrl(targetUrl)
                            }
                        },
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }

            DisposableEffect(Unit) {
                onDispose {
                    webViewRef?.let { wv ->
                        latestUnregister(wv)
                        runCatching {
                            wv.stopLoading()
                            wv.loadUrl("about:blank")
                            wv.clearHistory()
                            (wv.parent as? ViewGroup)?.removeView(wv)
                        }
                    }
                    webViewRef = null
                }
            }

            // Bottom quick action bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surfaceVariant)
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = if (worker.targetSheetAutoClicked) "Action effectuée • prêt pour vérif" else worker.statusMessage,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.width(8.dp))
                val isBotActive = worker.status == com.example.data.BotRunStatus.ACTIVE
                Button(
                    onClick = if (isBotActive) onCloseAndVerify else onDismiss,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.testTag("target_close_verify_${worker.slotIndex}")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CheckCircle,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = if (isBotActive) "Retour & Vérifier" else "Terminer",
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}
