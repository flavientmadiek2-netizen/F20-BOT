package com.example.ui.components

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.os.Build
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
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Computer
import androidx.compose.material.icons.rounded.DragIndicator
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.OpenInFull
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.data.AccountProfile
import com.example.data.BotWorkerState
import com.example.data.MacroRule
import com.example.data.WorkspacePage
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.MdrkEmerald

const val TIKTOK_MOBILE_LOGIN_URL = "https://www.tiktok.com/login?lang=fr"
const val TIKTOK_DESKTOP_WEB_URL = "https://www.tiktok.com/"
const val INSTAGRAM_MOBILE_LOGIN_URL = "https://www.instagram.com/accounts/login/"
const val INSTAGRAM_DESKTOP_WEB_URL = "https://www.instagram.com/"
const val MOBILE_CHROME_UA =
    "Mozilla/5.0 (Linux; Android 14; Pixel 7) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"
const val DESKTOP_CHROME_UA =
    "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"

fun isWebAuthOrChallengeUrl(url: String?): Boolean {
    val low = url.orEmpty().lowercase()
    if (low.isBlank() || low == "about:blank") return false
    return low.contains("tiktok.com/login") ||
        low.contains("tiktok.com/signup") ||
        low.contains("m.tiktok.com/login") ||
        low.contains("passport.tiktok.com") ||
        low.contains("tiktok.com/passport") ||
        low.contains("instagram.com/accounts/login") ||
        low.contains("instagram.com/challenge") ||
        low.contains("instagram.com/two_factor") ||
        low.contains("accounts.google.com") ||
        low.contains("facebook.com/login") ||
        low.contains("m.facebook.com/login") ||
        low.contains("appleid.apple.com") ||
        (low.contains("tiktok.com") && (
            low.contains("captcha") ||
                low.contains("verify") ||
                low.contains("auth") ||
                low.contains("oauth")
            ))
}

const val MOBILE_AUTH_CSS_JS = """
(function(){
  try {
    var oldZoom = document.getElementById('f20_zoom90_css');
    if (oldZoom && oldZoom.parentNode) oldZoom.parentNode.removeChild(oldZoom);
    var oldVert = document.getElementById('f20_vertical_only_css');
    if (oldVert && oldVert.parentNode) oldVert.parentNode.removeChild(oldVert);
    var m = document.querySelector('meta[name="viewport"]');
    if (!m) {
      m = document.createElement('meta');
      m.name = 'viewport';
      if (document.head) document.head.appendChild(m);
    }
    if (m) m.content = 'width=device-width, initial-scale=1.0, maximum-scale=2.0, user-scalable=yes';
    if (document.body) {
      document.body.style.zoom = '';
      document.body.style.touchAction = 'auto';
    }
  } catch(e) {}
})();
"""

const val VERTICAL_ONLY_WEB_CSS_JS = """
(function(){
  try {
    var m = document.querySelector('meta[name="viewport"]');
    if (!m) {
      m = document.createElement('meta');
      m.name = 'viewport';
      if (document.head) document.head.appendChild(m);
    }
    if (m) m.content = 'width=device-width, initial-scale=1.0, maximum-scale=1.0, user-scalable=no';
    if (!document.getElementById('f20_vertical_only_css')) {
      var st = document.createElement('style');
      st.id = 'f20_vertical_only_css';
      st.innerHTML = 'html, body { max-width: 100vw !important; overflow-x: hidden !important; touch-action: pan-y !important; } body { padding-top: 40px !important; padding-bottom: 14px !important; } * { max-width: 100vw; box-sizing: border-box; }';
      (document.head || document.documentElement).appendChild(st);
    }
    window.scrollTo(0, window.scrollY || 0);
  } catch(e) {}
})();
"""

const val SOCIAL_MOBILE_CSS_JS = """
(function(){
  try {
    var oldDesk = document.getElementById('f20_desktop_web_css');
    if (oldDesk && oldDesk.parentNode) oldDesk.parentNode.removeChild(oldDesk);
    var oldZoom = document.getElementById('f20_zoom90_css');
    if (oldZoom && oldZoom.parentNode) oldZoom.parentNode.removeChild(oldZoom);
    var oldVert = document.getElementById('f20_vertical_only_css');
    if (oldVert && oldVert.parentNode) oldVert.parentNode.removeChild(oldVert);
    var m = document.querySelector('meta[name="viewport"]');
    if (!m) {
      m = document.createElement('meta');
      m.name = 'viewport';
      if (document.head) document.head.appendChild(m);
    }
    if (m) m.content = 'width=device-width, initial-scale=1.0, maximum-scale=2.0, user-scalable=yes';
    if (document.body) {
      document.body.style.zoom = '';
      document.body.style.paddingTop = '';
      document.body.style.touchAction = 'auto';
    }
  } catch(e) {}
})();
"""

const val TARGET_ZOOM_90_CSS_JS = SOCIAL_MOBILE_CSS_JS

const val DESKTOP_WEB_CSS_JS = """
(function(){
  try {
    var oldZoom = document.getElementById('f20_zoom90_css');
    if (oldZoom && oldZoom.parentNode) oldZoom.parentNode.removeChild(oldZoom);
    var oldVert = document.getElementById('f20_vertical_only_css');
    if (oldVert && oldVert.parentNode) oldVert.parentNode.removeChild(oldVert);
    var m = document.querySelector('meta[name="viewport"]');
    if (!m) {
      m = document.createElement('meta');
      m.name = 'viewport';
      if (document.head) document.head.appendChild(m);
    }
    if (m) m.content = 'width=1280, initial-scale=0.35, minimum-scale=0.2, maximum-scale=3.0, user-scalable=yes';
    if (!document.getElementById('f20_desktop_web_css')) {
      var st = document.createElement('style');
      st.id = 'f20_desktop_web_css';
      st.innerHTML = 'html, body { overflow-x: auto !important; touch-action: auto !important; } body { zoom: 1 !important; }';
      (document.head || document.documentElement).appendChild(st);
    }
  } catch(e) {}
})();
"""

class VerticalOnlyWebView(context: Context) : WebView(context) {
    @Volatile
    var allowHorizontalScroll: Boolean = false

    init {
        isHorizontalScrollBarEnabled = false
        isVerticalScrollBarEnabled = true
        overScrollMode = OVER_SCROLL_IF_CONTENT_SCROLLS
    }

    override fun canScrollHorizontally(direction: Int): Boolean {
        return if (allowHorizontalScroll) super.canScrollHorizontally(direction) else false
    }

    override fun scrollTo(x: Int, y: Int) {
        if (allowHorizontalScroll) super.scrollTo(x, y) else super.scrollTo(0, y)
    }

    override fun scrollBy(x: Int, y: Int) {
        if (allowHorizontalScroll) super.scrollBy(x, y) else super.scrollBy(0, y)
    }

    override fun overScrollBy(
        deltaX: Int,
        deltaY: Int,
        scrollX: Int,
        scrollY: Int,
        scrollRangeX: Int,
        scrollRangeY: Int,
        maxOverScrollX: Int,
        maxOverScrollY: Int,
        isTouchEvent: Boolean
    ): Boolean {
        return if (allowHorizontalScroll) {
            super.overScrollBy(
                deltaX, deltaY,
                scrollX, scrollY,
                scrollRangeX, scrollRangeY,
                maxOverScrollX, maxOverScrollY,
                isTouchEvent
            )
        } else {
            super.overScrollBy(
                0, deltaY,
                0, scrollY,
                0, scrollRangeY,
                0, maxOverScrollY,
                isTouchEvent
            )
        }
    }
}

class RetainedWebViewPool {
    private val webViews = mutableMapOf<Int, WebView>()
    private val softwareFallbackSlots = mutableSetOf<Int>()

    fun getOrCreate(slotIndex: Int, factory: (useSoftwareLayer: Boolean) -> WebView): WebView {
        val existing = webViews[slotIndex]
        if (existing != null) {
            (existing.parent as? ViewGroup)?.removeView(existing)
            return existing
        }
        return factory(slotIndex in softwareFallbackSlots).also { webViews[slotIndex] = it }
    }

    fun markRenderProcessGone(slotIndex: Int, deadView: WebView?) {
        softwareFallbackSlots.add(slotIndex)
        val current = webViews[slotIndex]
        if (deadView == null || current === deadView) {
            webViews.remove(slotIndex)
        }
        runCatching {
            (deadView?.parent as? ViewGroup)?.removeView(deadView)
            deadView?.destroy()
        }
    }

    fun destroyAll() {
        webViews.values.forEach { wv ->
            runCatching {
                (wv.parent as? ViewGroup)?.removeView(wv)
                wv.stopLoading()
                wv.destroy()
            }
        }
        webViews.clear()
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun WebViewBrowserPane(
    worker: BotWorkerState,
    hudWorker: BotWorkerState? = worker,
    pendingReturnLabel: String? = null,
    rules: List<MacroRule>,
    profiles: List<AccountProfile>,
    compactMode: Boolean,
    isTopPane: Boolean = true,
    webViewPool: RetainedWebViewPool,
    onRegisterMainWebView: (WebView) -> Unit,
    onPopupTargetIntercepted: (String) -> Unit,
    onNavigationUpdate: (url: String?, title: String?, isLoading: Boolean, canBack: Boolean, canFwd: Boolean) -> Unit,
    onLoadUrl: (String) -> Unit,
    onGoBack: () -> Unit,
    onReload: () -> Unit,
    onSelectPreset: (MacroRule) -> Unit,
    onSelectProfile: (AccountProfile) -> Unit,
    onSnapshotCookies: () -> Unit,
    onToggleMinimizeHud: () -> Unit,
    onCycleDelayHud: () -> Unit,
    onScrollToTask: () -> Unit,
    onOpenQuickConfig: () -> Unit,
    onStopBot: () -> Unit,
    onPlayOrPauseBot: () -> Unit,
    onManualVerify: () -> Unit,
    onToggleDesktopMode: () -> Unit,
    onLaunchTikTokDesktop: () -> Unit,
    onLaunchInstagramDesktop: () -> Unit = {},
    onSelectPage: (WorkspacePage) -> Unit,
    onOpenPageUrl: (WorkspacePage, String) -> Unit,
    onReturnToOriginAndVerify: (() -> Unit)? = null,
    onSendToAppUpdate: () -> Unit,
    modifier: Modifier = Modifier
) {
    var headerCollapsed by rememberSaveable(worker.slotIndex) { mutableStateOf(true) }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        val containerWidthPx = constraints.maxWidth
        val containerHeightPx = constraints.maxHeight

        RetainedMainWebView(
            slotIndex = worker.slotIndex,
            initialUrl = worker.currentUrl,
            isDesktopMode = worker.isDesktopMode,
            webViewPool = webViewPool,
            onRegisterMainWebView = onRegisterMainWebView,
            onNavigationUpdate = onNavigationUpdate,
            onPopupTargetIntercepted = onPopupTargetIntercepted
        )

        BrowserAddressHeader(
            slotIndex = worker.slotIndex,
            workspacePage = worker.workspacePage,
            currentUrl = worker.currentUrl,
            canGoBack = worker.canGoBack,
            isLoadingPage = worker.isLoadingPage,
            isDesktopMode = worker.isDesktopMode,
            activeMacroId = worker.activeMacroId,
            pendingReturnLabel = pendingReturnLabel,
            compactMode = compactMode,
            isTopPane = isTopPane,
            containerWidthPx = containerWidthPx,
            containerHeightPx = containerHeightPx,
            collapsed = headerCollapsed,
            onToggleCollapse = { headerCollapsed = !headerCollapsed },
            rules = rules,
            profiles = profiles,
            onLoadUrl = onLoadUrl,
            onGoBack = onGoBack,
            onReload = onReload,
            onToggleDesktopMode = onToggleDesktopMode,
            onLaunchTikTokDesktop = onLaunchTikTokDesktop,
            onLaunchInstagramDesktop = onLaunchInstagramDesktop,
            onSelectPage = onSelectPage,
            onOpenPageUrl = onOpenPageUrl,
            onReturnToOriginAndVerify = onReturnToOriginAndVerify,
            onSendToAppUpdate = onSendToAppUpdate,
            onSelectPreset = onSelectPreset,
            onSelectProfile = onSelectProfile,
            onSnapshotCookies = onSnapshotCookies,
            onManualVerify = onManualVerify,
            modifier = Modifier.align(Alignment.TopStart)
        )

        // Draggable Floating F20 BOT HUD (shown on task pages or when social target was opened by an active task)
        if (hudWorker != null) {
            MdrkBotFloatingHud(
                worker = hudWorker,
                containerWidthPx = containerWidthPx,
                containerHeightPx = containerHeightPx,
                compactMode = compactMode,
                isTopPane = isTopPane,
                onToggleMinimize = onToggleMinimizeHud,
                onCycleDelay = onCycleDelayHud,
                onScrollToTask = onScrollToTask,
                onOpenConfig = onOpenQuickConfig,
                onStop = onStopBot,
                onPlayOrPause = onPlayOrPauseBot
            )
        }
    }
}

@Composable
private fun BrowserAddressHeader(
    slotIndex: Int,
    workspacePage: WorkspacePage,
    currentUrl: String,
    canGoBack: Boolean,
    isLoadingPage: Boolean,
    isDesktopMode: Boolean,
    activeMacroId: String,
    pendingReturnLabel: String?,
    compactMode: Boolean,
    isTopPane: Boolean,
    containerWidthPx: Int,
    containerHeightPx: Int,
    collapsed: Boolean,
    onToggleCollapse: () -> Unit,
    rules: List<MacroRule>,
    profiles: List<AccountProfile>,
    onLoadUrl: (String) -> Unit,
    onGoBack: () -> Unit,
    onReload: () -> Unit,
    onToggleDesktopMode: () -> Unit,
    onLaunchTikTokDesktop: () -> Unit,
    onLaunchInstagramDesktop: () -> Unit,
    onSelectPage: (WorkspacePage) -> Unit,
    onOpenPageUrl: (WorkspacePage, String) -> Unit,
    onReturnToOriginAndVerify: (() -> Unit)?,
    onSendToAppUpdate: () -> Unit,
    onSelectPreset: (MacroRule) -> Unit,
    onSelectProfile: (AccountProfile) -> Unit,
    onSnapshotCookies: () -> Unit,
    onManualVerify: () -> Unit,
    modifier: Modifier = Modifier
) {
    var urlInput by remember(slotIndex) { mutableStateOf(currentUrl) }
    var showProfileMenu by remember { mutableStateOf(false) }
    var barMinimized by rememberSaveable(slotIndex) { mutableStateOf(false) }
    val focusManager = LocalFocusManager.current

    val density = LocalDensity.current
    val minTopPx = if (isTopPane) {
        WindowInsets.statusBars.getTop(density).toFloat() + with(density) { 2.dp.toPx() }
    } else {
        with(density) { 3.dp.toPx() }
    }
    val initialTopPx = if (isTopPane) {
        WindowInsets.statusBars.getTop(density).toFloat() + with(density) { 68.dp.toPx() }
    } else {
        with(density) { 3.dp.toPx() }
    }
    val sidePadPx = with(density) { 6.dp.toPx() }
    var offsetX by remember(slotIndex, isTopPane) { mutableFloatStateOf(sidePadPx) }
    var offsetY by remember(slotIndex, isTopPane) { mutableFloatStateOf(initialTopPx) }
    var barWidthPx by remember { mutableFloatStateOf(0f) }
    var barHeightPx by remember { mutableFloatStateOf(0f) }

    val latestContainerW by rememberUpdatedState(containerWidthPx)
    val latestContainerH by rememberUpdatedState(containerHeightPx)
    val latestBarW by rememberUpdatedState(barWidthPx)
    val latestBarH by rememberUpdatedState(barHeightPx)
    val latestMinTop by rememberUpdatedState(minTopPx)

    LaunchedEffect(containerWidthPx, containerHeightPx, barWidthPx, barHeightPx, minTopPx) {
        if (containerWidthPx > 0 && barWidthPx > 0f) {
            val maxX = (containerWidthPx - barWidthPx).coerceAtLeast(0f)
            offsetX = offsetX.coerceIn(0f, maxX)
        }
        if (containerHeightPx > 0 && barHeightPx > 0f) {
            val maxY = (containerHeightPx - barHeightPx).coerceAtLeast(minTopPx)
            offsetY = offsetY.coerceIn(minTopPx, maxY)
        }
    }

    LaunchedEffect(currentUrl) {
        if (urlInput != currentUrl) {
            urlInput = currentUrl
        }
    }

    Box(
        modifier = modifier
            .graphicsLayer {
                val maxX = if (containerWidthPx > 0 && barWidthPx > 0f) {
                    (containerWidthPx - barWidthPx).coerceAtLeast(0f)
                } else Float.MAX_VALUE
                val maxY = if (containerHeightPx > 0 && barHeightPx > 0f) {
                    (containerHeightPx - barHeightPx).coerceAtLeast(minTopPx)
                } else Float.MAX_VALUE
                translationX = offsetX.coerceIn(0f, maxX)
                translationY = offsetY.coerceIn(minTopPx, maxY)
            }
            .onSizeChanged {
                barWidthPx = it.width.toFloat()
                barHeightPx = it.height.toFloat()
            }
            .pointerInput(slotIndex) {
                detectDragGestures { change, dragAmount ->
                    change.consume()
                    val maxX = if (latestContainerW > 0 && latestBarW > 0f) {
                        (latestContainerW - latestBarW).coerceAtLeast(0f)
                    } else Float.MAX_VALUE
                    val maxY = if (latestContainerH > 0 && latestBarH > 0f) {
                        (latestContainerH - latestBarH).coerceAtLeast(latestMinTop)
                    } else Float.MAX_VALUE
                    offsetX = (offsetX + dragAmount.x).coerceIn(0f, maxX)
                    offsetY = (offsetY + dragAmount.y).coerceIn(latestMinTop, maxY)
                }
            }
    ) {
        if (barMinimized) {
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.78f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.42f)),
                shadowElevation = 3.dp,
                modifier = Modifier
                    .animateContentSize(animationSpec = spring(stiffness = Spring.StiffnessMedium))
                    .testTag("address_bar_mini_$slotIndex")
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DragIndicator,
                        contentDescription = "Déplacer barre adresse",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f),
                        modifier = Modifier.size(12.dp)
                    )
                    Text(
                        text = workspacePage.shortLabel,
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    if (pendingReturnLabel != null && onReturnToOriginAndVerify != null) {
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = MdrkEmerald.copy(alpha = 0.22f),
                            border = BorderStroke(1.dp, MdrkEmerald.copy(alpha = 0.75f)),
                            modifier = Modifier
                                .clickable(onClick = onReturnToOriginAndVerify)
                                .testTag("return_origin_verify_btn_$slotIndex")
                        ) {
                            Text(
                                text = "$pendingReturnLabel ✓",
                                fontSize = 8.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = MdrkEmerald,
                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                            )
                        }
                    }
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = if (isDesktopMode) {
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.90f)
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.80f)
                        },
                        modifier = Modifier
                            .clickable(onClick = onToggleDesktopMode)
                            .testTag("toggle_desktop_mode_$slotIndex")
                    ) {
                        Text(
                            text = if (isDesktopMode) "Web" else "Mob",
                            fontSize = 8.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (isDesktopMode) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                    Box(
                        modifier = Modifier
                            .size(20.dp)
                            .clip(CircleShape)
                            .clickable(onClick = onReload),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = "Recharger",
                            modifier = Modifier.size(12.dp)
                        )
                    }
                    Box(
                        modifier = Modifier
                            .size(20.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.75f))
                            .clickable { barMinimized = false }
                            .testTag("address_bar_expand_$slotIndex"),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.OpenInFull,
                            contentDescription = "Agrandir barre adresse",
                            modifier = Modifier.size(11.dp)
                        )
                    }
                }
            }
        } else {
            Surface(
                shape = RoundedCornerShape(11.dp),
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.54f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
                modifier = Modifier
                    .widthIn(max = 560.dp)
                    .fillMaxWidth()
                    .padding(horizontal = 6.dp)
                    .animateContentSize(animationSpec = spring(stiffness = Spring.StiffnessMedium))
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 5.dp, vertical = 2.5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DragIndicator,
                            contentDescription = "Déplacer barre adresse",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.70f),
                            modifier = Modifier.size(12.dp)
                        )
                Box {
                    Surface(
                        shape = RoundedCornerShape(7.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.85f),
                        modifier = Modifier
                            .clickable { showProfileMenu = true }
                            .testTag("pane_profile_btn_$slotIndex")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Person,
                                contentDescription = "Profil",
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.size(12.dp)
                            )
                            Spacer(Modifier.width(2.dp))
                            Text(
                                text = workspacePage.shortLabel,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                    }
                    DropdownMenu(
                        expanded = showProfileMenu,
                        onDismissRequest = { showProfileMenu = false }
                    ) {
                        profiles.forEach { profile ->
                            DropdownMenuItem(
                                text = { Text("${profile.label} (${profile.handle})") },
                                onClick = {
                                    showProfileMenu = false
                                    onSelectProfile(profile)
                                }
                            )
                        }
                        DropdownMenuItem(
                            text = { Text("Sauver cookies de cette session") },
                            onClick = {
                                showProfileMenu = false
                                onSnapshotCookies()
                            }
                        )
                    }
                }

                IconButton(
                    onClick = onGoBack,
                    enabled = canGoBack,
                    modifier = Modifier.size(26.dp)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Retour",
                        modifier = Modifier.size(14.dp)
                    )
                }

                Row(
                    modifier = Modifier
                        .weight(1f)
                        .height(26.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f))
                        .padding(horizontal = 7.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Lock,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(11.dp)
                    )
                    Spacer(Modifier.width(5.dp))
                    BasicTextField(
                        value = urlInput,
                        onValueChange = { urlInput = it },
                        singleLine = true,
                        textStyle = TextStyle(
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 10.sp,
                            color = MaterialTheme.colorScheme.onSurface
                        ),
                        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Uri,
                            imeAction = ImeAction.Go
                        ),
                        keyboardActions = KeyboardActions(
                            onGo = {
                                focusManager.clearFocus()
                                onLoadUrl(urlInput)
                            }
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("url_input_$slotIndex")
                    )
                }

                if (pendingReturnLabel != null && onReturnToOriginAndVerify != null) {
                    Surface(
                        shape = RoundedCornerShape(7.dp),
                        color = MdrkEmerald.copy(alpha = 0.22f),
                        border = BorderStroke(1.dp, MdrkEmerald.copy(alpha = 0.7f)),
                        modifier = Modifier
                            .clickable(onClick = onReturnToOriginAndVerify)
                            .testTag("return_origin_verify_btn_$slotIndex")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CheckCircle,
                                contentDescription = "Retourner sur $pendingReturnLabel et vérifier",
                                tint = MdrkEmerald,
                                modifier = Modifier.size(12.dp)
                            )
                            Spacer(Modifier.width(3.dp))
                            Text(
                                text = "$pendingReturnLabel ✓",
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold,
                                color = MdrkEmerald
                            )
                        }
                    }
                }

                Surface(
                    shape = RoundedCornerShape(7.dp),
                    color = if (isDesktopMode) {
                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.92f)
                    } else {
                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.78f)
                    },
                    border = if (isDesktopMode) BorderStroke(1.dp, MaterialTheme.colorScheme.primary) else null,
                    modifier = Modifier
                        .clickable(onClick = onToggleDesktopMode)
                        .testTag("toggle_desktop_mode_$slotIndex")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp)
                    ) {
                        Icon(
                            imageVector = if (isDesktopMode) Icons.Rounded.Computer else Icons.Rounded.Smartphone,
                            contentDescription = if (isDesktopMode) "Mode Web Ordi actif — basculer Mobile" else "Mode Mobile actif — basculer Web Ordi",
                            tint = if (isDesktopMode) {
                                MaterialTheme.colorScheme.onPrimaryContainer
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            modifier = Modifier.size(12.dp)
                        )
                        Spacer(Modifier.width(3.dp))
                        Text(
                            text = if (isDesktopMode) "Web Ordi" else "Mobile",
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (isDesktopMode) {
                                MaterialTheme.colorScheme.onPrimaryContainer
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )
                    }
                }

                IconButton(
                    onClick = onReload,
                    modifier = Modifier.size(26.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = "Recharger",
                        modifier = Modifier.size(14.dp)
                    )
                }

                IconButton(
                    onClick = onToggleCollapse,
                    modifier = Modifier.size(22.dp)
                ) {
                    Icon(
                        imageVector = if (collapsed) Icons.Rounded.ExpandMore else Icons.Rounded.ExpandLess,
                        contentDescription = if (collapsed) "Afficher raccourcis" else "Réduire raccourcis",
                        modifier = Modifier.size(13.dp)
                    )
                }

                Box(
                    modifier = Modifier
                        .size(20.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.78f))
                        .clickable { barMinimized = true }
                        .testTag("address_bar_minimize_$slotIndex"),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Remove,
                        contentDescription = "Réduire barre adresse",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(12.dp)
                    )
                }
            }

            if (!collapsed) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(start = 6.dp, end = 6.dp, bottom = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    rules.take(4).forEach { rule ->
                        val isSelected = activeMacroId == rule.id
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = if (isSelected) {
                                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.85f)
                            } else {
                                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f)
                            },
                            border = if (isSelected) BorderStroke(1.dp, MaterialTheme.colorScheme.primary) else null,
                            modifier = Modifier
                                .clickable { onSelectPreset(rule) }
                                .testTag("preset_chip_${slotIndex}_${rule.id}")
                        ) {
                            Text(
                                text = rule.platform.displayName,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Medium,
                                color = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                            )
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.85f),
                        modifier = Modifier
                            .clickable(onClick = onManualVerify)
                            .testTag("manual_verify_chip_$slotIndex")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CheckCircle,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.size(11.dp)
                            )
                            Spacer(Modifier.width(3.dp))
                            Text(
                                text = "Vérifier",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = if (isDesktopMode && currentUrl.lowercase().contains("tiktok.com")) {
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.92f)
                        } else {
                            MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.85f)
                        },
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
                        modifier = Modifier
                            .clickable(onClick = onLaunchTikTokDesktop)
                            .testTag("open_tiktok_desktop_$slotIndex")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Computer,
                                contentDescription = "TikTok Web Ordi",
                                tint = MaterialTheme.colorScheme.onTertiaryContainer,
                                modifier = Modifier.size(11.dp)
                            )
                            Spacer(Modifier.width(3.dp))
                            Text(
                                text = "TikTok Ordi",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onTertiaryContainer
                            )
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = if (isDesktopMode && currentUrl.lowercase().contains("instagram.com")) {
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.92f)
                        } else {
                            MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.85f)
                        },
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
                        modifier = Modifier
                            .clickable(onClick = onLaunchInstagramDesktop)
                            .testTag("open_instagram_desktop_$slotIndex")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Computer,
                                contentDescription = "Instagram Web Ordi",
                                tint = MaterialTheme.colorScheme.onTertiaryContainer,
                                modifier = Modifier.size(11.dp)
                            )
                            Spacer(Modifier.width(3.dp))
                            Text(
                                text = "Insta Ordi",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onTertiaryContainer
                            )
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.88f),
                        modifier = Modifier
                            .clickable(onClick = onSendToAppUpdate)
                            .testTag("open_app_update_chip_$slotIndex")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.SystemUpdate,
                                contentDescription = "Envoyer vers MAJ d'appli",
                                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.size(11.dp)
                            )
                            Spacer(Modifier.width(3.dp))
                            Text(
                                text = "MAJ Appli",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.78f),
                        modifier = Modifier
                            .clickable { onOpenPageUrl(WorkspacePage.TIKTOK, TIKTOK_MOBILE_LOGIN_URL) }
                            .testTag("open_tiktok_login_$slotIndex")
                    ) {
                        Text(
                            text = "Connexion TikTok",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                        )
                    }

                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.78f),
                        modifier = Modifier
                            .clickable { onOpenPageUrl(WorkspacePage.INSTAGRAM, INSTAGRAM_MOBILE_LOGIN_URL) }
                            .testTag("open_instagram_login_$slotIndex")
                    ) {
                        Text(
                            text = "Connexion Insta",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                        )
                    }
                }
            }

            if (isLoadingPage) {
                LinearProgressIndicator(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(2.dp)
                )
            }
                }
            }
        }
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun RetainedMainWebView(
    slotIndex: Int,
    initialUrl: String,
    isDesktopMode: Boolean,
    webViewPool: RetainedWebViewPool,
    onRegisterMainWebView: (WebView) -> Unit,
    onNavigationUpdate: (url: String?, title: String?, isLoading: Boolean, canBack: Boolean, canFwd: Boolean) -> Unit,
    onPopupTargetIntercepted: (String) -> Unit
) {
    val latestNavUpdate by rememberUpdatedState(onNavigationUpdate)
    val latestPopupIntercepted by rememberUpdatedState(onPopupTargetIntercepted)
    val latestRegister by rememberUpdatedState(onRegisterMainWebView)
    val latestDesktopMode by rememberUpdatedState(isDesktopMode)

    var recoveryAttempt by remember(slotIndex) { mutableIntStateOf(0) }

    key(slotIndex, recoveryAttempt) {
        AndroidView(
            factory = { ctx ->
                val created = runCatching {
                    webViewPool.getOrCreate(slotIndex) { useSoftwareLayer ->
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
                            settings.cacheMode = WebSettings.LOAD_DEFAULT
                            settings.useWideViewPort = true
                            settings.loadWithOverviewMode = true
                            settings.mediaPlaybackRequiresUserGesture = false
                            settings.allowContentAccess = true
                            settings.allowFileAccess = false
                            settings.allowFileAccessFromFileURLs = false
                            settings.allowUniversalAccessFromFileURLs = false
                            settings.layoutAlgorithm = WebSettings.LayoutAlgorithm.TEXT_AUTOSIZING
                            settings.setSupportMultipleWindows(true)
                            settings.javaScriptCanOpenWindowsAutomatically = true
                            settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                            applyWebViewModeSettings(this, latestDesktopMode, initialUrl)

                            runCatching {
                                CookieManager.getInstance().setAcceptCookie(true)
                                CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
                            }

                            webChromeClient = object : WebChromeClient() {
                                override fun onProgressChanged(view: WebView?, newProgress: Int) {
                                    if (newProgress >= 82) {
                                        latestNavUpdate(
                                            view?.url,
                                            view?.title,
                                            false,
                                            view?.canGoBack() == true,
                                            view?.canGoForward() == true
                                        )
                                    }
                                }

                                override fun onCreateWindow(
                                    view: WebView?,
                                    isDialog: Boolean,
                                    isUserGesture: Boolean,
                                    resultMsg: Message?
                                ): Boolean {
                                    val transport = resultMsg?.obj as? WebView.WebViewTransport ?: return false
                                    val parentUrl = view?.url.orEmpty()
                                    val parentLow = parentUrl.lowercase()
                                    val parentIsTaskPlatform = parentLow.contains("turboabonnes") || parentLow.contains("pr.social")
                                    val parentIsAuth = isWebAuthOrChallengeUrl(parentUrl)
                                    val tempWebView = runCatching {
                                        WebView(ctx).apply {
                                            if (useSoftwareLayer) {
                                                setLayerType(View.LAYER_TYPE_SOFTWARE, null)
                                            }
                                            settings.javaScriptEnabled = true
                                            settings.domStorageEnabled = true
                                            settings.databaseEnabled = true
                                            settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                                            settings.allowFileAccess = false
                                            settings.allowFileAccessFromFileURLs = false
                                            settings.allowUniversalAccessFromFileURLs = false
                                            settings.mediaPlaybackRequiresUserGesture = false
                                            settings.userAgentString = if (latestDesktopMode) DESKTOP_CHROME_UA else MOBILE_CHROME_UA
                                            runCatching {
                                                CookieManager.getInstance().setAcceptCookie(true)
                                                CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
                                            }
                                            webViewClient = object : WebViewClient() {
                                                override fun shouldOverrideUrlLoading(
                                                    popupView: WebView?,
                                                    request: WebResourceRequest?
                                                ): Boolean {
                                                    val popupUrl = request?.url?.toString().orEmpty()
                                                    if (popupUrl.startsWith("https://", ignoreCase = true)) {
                                                        if (!parentIsTaskPlatform || parentIsAuth || isWebAuthOrChallengeUrl(popupUrl)) {
                                                            view?.loadUrl(popupUrl)
                                                        } else {
                                                            latestPopupIntercepted(popupUrl)
                                                        }
                                                        runCatching { popupView?.destroy() }
                                                        return true
                                                    }
                                                    return false
                                                }

                                                override fun onPageStarted(popupView: WebView?, url: String?, favicon: Bitmap?) {
                                                    val popupUrl = url.orEmpty()
                                                    if (popupUrl.startsWith("https://", ignoreCase = true)) {
                                                        if (!parentIsTaskPlatform || parentIsAuth || isWebAuthOrChallengeUrl(popupUrl)) {
                                                            view?.loadUrl(popupUrl)
                                                        } else {
                                                            latestPopupIntercepted(popupUrl)
                                                        }
                                                        runCatching {
                                                            popupView?.stopLoading()
                                                            popupView?.destroy()
                                                        }
                                                    }
                                                }

                                                override fun onRenderProcessGone(
                                                    popupView: WebView?,
                                                    detail: RenderProcessGoneDetail?
                                                ): Boolean {
                                                    runCatching { popupView?.destroy() }
                                                    return true
                                                }
                                            }
                                        }
                                    }.getOrNull() ?: return false
                                    transport.webView = tempWebView
                                    resultMsg.sendToTarget()
                                    return true
                                }
                            }

                            webViewClient = object : WebViewClient() {
                                override fun shouldOverrideUrlLoading(
                                    view: WebView?,
                                    request: WebResourceRequest?
                                ): Boolean {
                                    val u = request?.url?.toString().orEmpty()
                                    if (u.startsWith("intent://")) {
                                        val fallback = runCatching {
                                            Intent.parseUri(u, Intent.URI_INTENT_SCHEME)
                                                .getStringExtra("browser_fallback_url")
                                        }.getOrNull()
                                        if (!fallback.isNullOrBlank() && fallback.startsWith("https://", ignoreCase = true)) {
                                            val currLow = view?.url.orEmpty().lowercase()
                                            val fromTaskPlatform = currLow.contains("turboabonnes") || currLow.contains("pr.social")
                                            if (!fromTaskPlatform || isWebAuthOrChallengeUrl(fallback) || isWebAuthOrChallengeUrl(view?.url)) {
                                                view?.loadUrl(fallback)
                                            } else {
                                                latestPopupIntercepted(fallback)
                                            }
                                        }
                                        return true
                                    }
                                    if (!u.startsWith("https://", ignoreCase = true)) {
                                        return true
                                    }
                                    val isMainFrame = request?.isForMainFrame == true
                                    val lowDest = u.lowercase()
                                    val lowCurr = view?.url.orEmpty().lowercase()
                                    val onTaskPlatform = lowCurr.contains("turboabonnes") || lowCurr.contains("pr.social")
                                    val isSocialTarget = lowDest.contains("tiktok.com") ||
                                        lowDest.contains("instagram.com") ||
                                        lowDest.contains("instagr.am") ||
                                        lowDest.contains("t.me/") ||
                                        lowDest.contains("youtube.com") ||
                                        lowDest.contains("youtu.be") ||
                                        lowDest.contains("facebook.com") ||
                                        lowDest.contains("fb.watch") ||
                                        lowDest.contains("x.com") ||
                                        lowDest.contains("twitter.com") ||
                                        lowDest.contains("threads.net")
                                    if (isMainFrame && onTaskPlatform && isSocialTarget) {
                                        latestPopupIntercepted(u)
                                        return true
                                    }
                                    return false
                                }

                                override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                                    applyWebViewModeSettings(view, latestDesktopMode, url)
                                    latestNavUpdate(
                                        url,
                                        view?.title,
                                        true,
                                        view?.canGoBack() == true,
                                        view?.canGoForward() == true
                                    )
                                }

                                override fun onPageCommitVisible(view: WebView?, url: String?) {
                                    applyAdaptiveViewportCss(view, url, isDesktopMode = latestDesktopMode)
                                }

                                override fun onPageFinished(view: WebView?, url: String?) {
                                    applyAdaptiveViewportCss(view, url, isDesktopMode = latestDesktopMode)
                                    runCatching { CookieManager.getInstance().flush() }
                                    latestNavUpdate(
                                        url,
                                        view?.title,
                                        false,
                                        view?.canGoBack() == true,
                                        view?.canGoForward() == true
                                    )
                                }

                                override fun onReceivedError(
                                    view: WebView?,
                                    request: WebResourceRequest?,
                                    error: WebResourceError?
                                ) {
                                    if (request?.isForMainFrame == true) {
                                        latestNavUpdate(
                                            view?.url,
                                            view?.title,
                                            false,
                                            view?.canGoBack() == true,
                                            view?.canGoForward() == true
                                        )
                                    }
                                }

                                override fun onRenderProcessGone(
                                    view: WebView?,
                                    detail: RenderProcessGoneDetail?
                                ): Boolean {
                                    webViewPool.markRenderProcessGone(slotIndex, view)
                                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && recoveryAttempt < 2) {
                                        recoveryAttempt++
                                    }
                                    return true
                                }
                            }
                            loadUrl(initialUrl)
                        }
                    }
                }
                val wv = created.getOrNull()
                if (wv != null) {
                    latestRegister(wv)
                    wv
                } else {
                    TextView(ctx).apply {
                        gravity = Gravity.CENTER
                        text = "WebView indisponible — utilisez le mode Superposition Chrome."
                        setPadding(32, 32, 32, 32)
                    }
                }
            },
            update = { view ->
                val wv = view as? WebView ?: return@AndroidView
                applyWebViewModeSettings(wv, latestDesktopMode, wv.url)
            },
            modifier = Modifier.fillMaxSize()
        )
    }
}

fun applyWebViewModeSettings(view: WebView?, isDesktopMode: Boolean, url: String? = view?.url) {
    if (view == null) return
    val low = url.orEmpty().lowercase()
    val targetUa = if (isDesktopMode) DESKTOP_CHROME_UA else MOBILE_CHROME_UA
    if (view.settings.userAgentString != targetUa) {
        view.settings.userAgentString = targetUa
    }
    val isSocialPage = low.contains("tiktok.com") || low.contains("instagram.com") || low.contains("instagr.am")
    val allowHAndZoom = isDesktopMode || isSocialPage || isWebAuthOrChallengeUrl(url)
    (view as? VerticalOnlyWebView)?.apply {
        allowHorizontalScroll = allowHAndZoom
        isHorizontalScrollBarEnabled = isDesktopMode
    }
    view.settings.useWideViewPort = true
    view.settings.loadWithOverviewMode = true
    view.settings.mediaPlaybackRequiresUserGesture = false
    view.settings.setSupportZoom(allowHAndZoom)
    view.settings.builtInZoomControls = allowHAndZoom
    view.settings.displayZoomControls = false
}

fun applyAdaptiveViewportCss(
    view: WebView?,
    url: String?,
    isTargetSheet: Boolean = false,
    isDesktopMode: Boolean = false
) {
    if (view == null) return
    val lowUrl = url.orEmpty().lowercase()
    applyWebViewModeSettings(view, isDesktopMode, url)
    if (isDesktopMode) {
        view.settings.textZoom = 100
        view.evaluateJavascript(DESKTOP_WEB_CSS_JS, null)
        return
    }
    val isAuth = isWebAuthOrChallengeUrl(lowUrl)
    if (isAuth) {
        view.settings.textZoom = 100
        view.evaluateJavascript(MOBILE_AUTH_CSS_JS, null)
    } else if (isTargetSheet || lowUrl.contains("tiktok.com") || lowUrl.contains("instagram.com")) {
        view.settings.textZoom = 100
        view.evaluateJavascript(SOCIAL_MOBILE_CSS_JS, null)
    } else {
        view.settings.textZoom = 100
        view.evaluateJavascript(VERTICAL_ONLY_WEB_CSS_JS, null)
    }
}
