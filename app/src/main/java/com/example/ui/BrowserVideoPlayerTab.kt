package com.example.ui

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.net.Uri
import android.view.View
import android.view.ViewGroup
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.ui.theme.AuraAccentBorderGradient
import com.example.ui.theme.AuraAmber
import com.example.ui.theme.AuraCardDark
import com.example.ui.theme.AuraCyanDim
import com.example.ui.theme.AuraCyanNeon
import com.example.ui.theme.AuraGreen
import com.example.ui.theme.AuraOrangeGold
import com.example.ui.theme.AuraSurfaceDark
import com.example.ui.theme.AuraTextMuted
import com.example.ui.theme.AuraTextPrimary
import com.example.ui.theme.AuraTextSecondary
import com.example.video.VideoDurationDetector

object BrowserUrlHelper {
    const val DEFAULT_HOME_URL = "https://www.youtube.com"
    const val DESKTOP_TV_USER_AGENT =
        "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Safari/537.36"

    private val STREAM_REGEX = Regex(
        pattern = """\.(mp4|m3u8|mpd|webm|mkv)(\?.*)?$""",
        option = RegexOption.IGNORE_CASE
    )

    fun normalizeBrowserInput(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return DEFAULT_HOME_URL
        if (trimmed.startsWith("http://", ignoreCase = true) ||
            trimmed.startsWith("https://", ignoreCase = true)
        ) {
            return trimmed
        }
        val looksLikeDomain = !trimmed.contains(" ") && trimmed.contains(".")
        return if (looksLikeDomain) {
            "https://$trimmed"
        } else {
            "https://www.google.com/search?q=${Uri.encode(trimmed)}"
        }
    }

    fun isDirectVideoStreamUrl(url: String): Boolean {
        val trimmed = url.trim()
        if (trimmed.isEmpty()) return false
        return STREAM_REGEX.containsMatchIn(trimmed)
    }
}

private data class BrowserBookmark(val title: String, val url: String)

private val TV_BOOKMARKS = listOf(
    BrowserBookmark("YouTube", "https://www.youtube.com"),
    BrowserBookmark("Google", "https://www.google.com"),
    BrowserBookmark("Vimeo", "https://vimeo.com"),
    BrowserBookmark("Dailymotion", "https://www.dailymotion.com"),
    BrowserBookmark("Twitch", "https://www.twitch.tv")
)

/**
 * In-Built Web Browser Video Player for Android TV.
 * Features:
 * - Full HTML5 WebView video playback with native fullscreen CustomView support
 * - URL & Google Search bar + quick TV video bookmarks
 * - Automatic video stream & > 4 minute HTML5 video duration detection
 * - One-tap handoff of detected direct streams into the Pro ExoPlayer
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun BrowserVideoPlayerView(
    onOpenStreamInExoPlayer: (url: String, title: String?) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current

    var urlText by remember { mutableStateOf(BrowserUrlHelper.DEFAULT_HOME_URL) }
    var currentPageTitle by remember { mutableStateOf("YouTube") }
    var loadProgress by remember { mutableIntStateOf(100) }
    var isLoading by remember { mutableStateOf(false) }
    var canGoBack by remember { mutableStateOf(false) }
    var canGoForward by remember { mutableStateOf(false) }
    var isDesktopUa by remember { mutableStateOf(true) }
    var isBrowserFullscreen by remember { mutableStateOf(false) }

    // Video & > 4 Min Detection on current page
    var detectedStreamUrl by remember { mutableStateOf<String?>(null) }
    var detectedHtml5DurationSec by remember { mutableIntStateOf(-1) }

    // HTML5 CustomView Fullscreen state
    var customVideoView by remember { mutableStateOf<View?>(null) }
    var customViewCallback by remember { mutableStateOf<WebChromeClient.CustomViewCallback?>(null) }

    var webViewRef by remember { mutableStateOf<WebView?>(null) }

    fun navigateTo(rawInput: String) {
        val target = BrowserUrlHelper.normalizeBrowserInput(rawInput)
        urlText = target
        detectedStreamUrl = if (BrowserUrlHelper.isDirectVideoStreamUrl(target)) target else null
        detectedHtml5DurationSec = -1
        webViewRef?.loadUrl(target)
    }

    fun probeHtml5VideoOnPage(view: WebView?) {
        val wv = view ?: return
        val probeJs = """
            (function() {
                try {
                    var vids = document.querySelectorAll('video');
                    if (!vids || vids.length === 0) return JSON.stringify({dur:-1, src:""});
                    var best = vids[0];
                    for (var i = 0; i < vids.length; i++) {
                        if ((vids[i].duration || 0) > (best.duration || 0)) best = vids[i];
                    }
                    var d = (best.duration && isFinite(best.duration)) ? Math.round(best.duration) : -1;
                    var s = best.currentSrc || best.src || "";
                    return JSON.stringify({dur:d, src:s});
                } catch(e) {
                    return JSON.stringify({dur:-1, src:""});
                }
            })();
        """.trimIndent()
        try {
            wv.evaluateJavascript(probeJs) { rawResult ->
                if (!rawResult.isNullOrBlank() && rawResult != "null") {
                    val cleaned = rawResult
                        .removeSurrounding("\"")
                        .replace("\\\"", "\"")
                    val durMatch = Regex(""""dur":(-?\d+)""").find(cleaned)
                    val srcMatch = Regex(""""src":"([^"]*)"""").find(cleaned)
                    val durSec = durMatch?.groupValues?.getOrNull(1)?.toIntOrNull() ?: -1
                    val srcUrl = srcMatch?.groupValues?.getOrNull(1).orEmpty()
                    if (durSec > 0) {
                        detectedHtml5DurationSec = durSec
                    }
                    if (srcUrl.startsWith("http") && BrowserUrlHelper.isDirectVideoStreamUrl(srcUrl)) {
                        detectedStreamUrl = srcUrl
                    }
                }
            }
        } catch (_: Exception) {}
    }

    // Back handler exits native HTML5 video fullscreen or fullscreen browser cleanly
    BackHandler(enabled = customVideoView != null || isBrowserFullscreen) {
        if (customVideoView != null) {
            customViewCallback?.onCustomViewHidden()
            customVideoView = null
            customViewCallback = null
        } else if (isBrowserFullscreen) {
            isBrowserFullscreen = false
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            try {
                customViewCallback?.onCustomViewHidden()
            } catch (_: Exception) {}
            webViewRef?.apply {
                stopLoading()
                onPause()
                destroy()
            }
            webViewRef = null
        }
    }

    // Native HTML5 <video> fullscreen CustomView overlay
    if (customVideoView != null) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
                .testTag("browser_custom_video_fullscreen")
        ) {
            AndroidView(
                factory = { customVideoView!! },
                modifier = Modifier.fillMaxSize()
            )
            TvRemoteButton(
                text = "EXIT VIDEO FULLSCREEN",
                icon = Icons.Default.FullscreenExit,
                isSmall = true,
                isAccent = true,
                onClick = {
                    try {
                        customViewCallback?.onCustomViewHidden()
                    } catch (_: Exception) {}
                    customVideoView = null
                    customViewCallback = null
                },
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(16.dp),
                testTag = "btn_browser_exit_custom_fs"
            )
        }
        return
    }

    Card(
        colors = CardDefaults.cardColors(containerColor = AuraSurfaceDark),
        border = BorderStroke(1.5.dp, AuraAccentBorderGradient),
        shape = RoundedCornerShape(18.dp),
        modifier = modifier
            .fillMaxSize()
            .testTag("browser_video_player_root")
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(if (isBrowserFullscreen) 6.dp else 12.dp)
        ) {
            // Top Browser Navigation & URL Bar
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                IconButton(
                    onClick = {
                        if (webViewRef?.canGoBack() == true) {
                            webViewRef?.goBack()
                        }
                    },
                    enabled = canGoBack,
                    modifier = Modifier.testTag("btn_browser_back")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Browser Back",
                        tint = if (canGoBack) AuraCyanNeon else AuraTextMuted,
                        modifier = Modifier.size(18.dp)
                    )
                }

                IconButton(
                    onClick = {
                        if (webViewRef?.canGoForward() == true) {
                            webViewRef?.goForward()
                        }
                    },
                    enabled = canGoForward,
                    modifier = Modifier.testTag("btn_browser_forward")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                        contentDescription = "Browser Forward",
                        tint = if (canGoForward) AuraCyanNeon else AuraTextMuted,
                        modifier = Modifier.size(18.dp)
                    )
                }

                IconButton(
                    onClick = {
                        if (isLoading) webViewRef?.stopLoading() else webViewRef?.reload()
                    },
                    modifier = Modifier.testTag("btn_browser_reload")
                ) {
                    Icon(
                        imageVector = Icons.Default.Refresh,
                        contentDescription = "Reload Page",
                        tint = AuraCyanNeon,
                        modifier = Modifier.size(18.dp)
                    )
                }

                OutlinedTextField(
                    value = urlText,
                    onValueChange = { urlText = it },
                    placeholder = { Text("Enter URL or search YouTube / video...", fontSize = 12.sp, color = AuraTextMuted) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                    keyboardActions = KeyboardActions(onGo = { navigateTo(urlText) }),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = AuraTextPrimary,
                        unfocusedTextColor = AuraTextPrimary,
                        focusedBorderColor = AuraCyanNeon,
                        unfocusedBorderColor = AuraCyanDim.copy(alpha = 0.5f),
                        focusedContainerColor = Color(0xFF120A06),
                        unfocusedContainerColor = Color(0xFF120A06)
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .onKeyEvent { keyEvent ->
                            if (keyEvent.type == KeyEventType.KeyDown &&
                                (keyEvent.key == Key.Enter || keyEvent.key == Key.NumPadEnter)
                            ) {
                                navigateTo(urlText)
                                true
                            } else {
                                false
                            }
                        }
                        .testTag("input_browser_url")
                )

                TvRemoteButton(
                    text = "GO",
                    isSmall = true,
                    isAccent = true,
                    onClick = { navigateTo(urlText) },
                    testTag = "btn_browser_go"
                )

                TvRemoteButton(
                    text = if (isDesktopUa) "TV / PC" else "MOBILE",
                    isSmall = true,
                    isSecondary = true,
                    onClick = {
                        isDesktopUa = !isDesktopUa
                        webViewRef?.let { wv ->
                            wv.settings.userAgentString = if (isDesktopUa) {
                                BrowserUrlHelper.DESKTOP_TV_USER_AGENT
                            } else {
                                WebSettings.getDefaultUserAgent(context)
                            }
                            wv.reload()
                        }
                        Toast.makeText(
                            context,
                            if (isDesktopUa) "Switched to TV / Desktop player mode" else "Switched to Mobile player mode",
                            Toast.LENGTH_SHORT
                        ).show()
                    },
                    testTag = "btn_browser_ua"
                )

                TvRemoteButton(
                    text = if (isBrowserFullscreen) "EXIT" else "FULL",
                    icon = if (isBrowserFullscreen) Icons.Default.FullscreenExit else Icons.Default.Fullscreen,
                    isSmall = true,
                    isSecondary = true,
                    onClick = { isBrowserFullscreen = !isBrowserFullscreen },
                    testTag = "btn_browser_fullscreen"
                )
            }

            if (isLoading && loadProgress < 100) {
                Spacer(modifier = Modifier.height(4.dp))
                LinearProgressIndicator(
                    progress = { (loadProgress / 100f).coerceIn(0f, 1f) },
                    color = AuraCyanNeon,
                    trackColor = AuraCardDark,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(3.dp)
                )
            }

            if (!isBrowserFullscreen) {
                Spacer(modifier = Modifier.height(8.dp))

                // Quick Bookmarks + Browser Video Controls + > 4 Min Detection Strip
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                ) {
                    TV_BOOKMARKS.forEach { bookmark ->
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(AuraCardDark)
                                .border(1.dp, AuraCyanDim.copy(alpha = 0.4f), RoundedCornerShape(10.dp))
                                .clickable { navigateTo(bookmark.url) }
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                                .testTag("btn_bookmark_${bookmark.title.lowercase()}")
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Default.Language,
                                    contentDescription = bookmark.title,
                                    tint = AuraOrangeGold,
                                    modifier = Modifier.size(13.dp)
                                )
                                Spacer(modifier = Modifier.width(5.dp))
                                Text(
                                    text = bookmark.title,
                                    color = AuraTextPrimary,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }

                    TvRemoteButton(
                        text = "▶/⏸ VIDEO",
                        icon = Icons.Default.PlayArrow,
                        isSmall = true,
                        isSecondary = true,
                        onClick = {
                            webViewRef?.evaluateJavascript(
                                "(function(){var v=document.querySelector('video');if(v){if(v.paused)v.play();else v.pause();}})();",
                                null
                            )
                        },
                        testTag = "btn_browser_video_play_pause"
                    )

                    TvRemoteButton(
                        text = "NEXT ⏭",
                        icon = Icons.Default.SkipNext,
                        isSmall = true,
                        isSecondary = true,
                        onClick = {
                            webViewRef?.evaluateJavascript(
                                "(function(){var n=document.querySelector('.ytp-next-button, [aria-label*=\"Next\"]');if(n)n.click();})();",
                                null
                            )
                        },
                        testTag = "btn_browser_next_video"
                    )

                    TvRemoteButton(
                        text = "▲ UP",
                        isSmall = true,
                        isSecondary = true,
                        onClick = { webViewRef?.scrollBy(0, -340) },
                        testTag = "btn_browser_scroll_up"
                    )

                    TvRemoteButton(
                        text = "▼ DOWN",
                        isSmall = true,
                        isSecondary = true,
                        onClick = { webViewRef?.scrollBy(0, 340) },
                        testTag = "btn_browser_scroll_down"
                    )

                    TvRemoteButton(
                        text = "DETECT >4M",
                        icon = Icons.Default.Timer,
                        isSmall = true,
                        isSecondary = true,
                        onClick = {
                            probeHtml5VideoOnPage(webViewRef)
                            Toast.makeText(context, "Scanning page video duration...", Toast.LENGTH_SHORT).show()
                        },
                        testTag = "btn_browser_detect_video"
                    )

                    TvRemoteButton(
                        text = "CLEAR CACHE",
                        icon = Icons.Default.CleaningServices,
                        isSmall = true,
                        isSecondary = true,
                        onClick = {
                            webViewRef?.clearCache(true)
                            Toast.makeText(context, "Browser video cache cleared", Toast.LENGTH_SHORT).show()
                        },
                        testTag = "btn_browser_clear_cache"
                    )
                }
            }

            // Live Detected Stream or > 4 Min Banner
            if (detectedHtml5DurationSec > 0 || detectedStreamUrl != null) {
                Spacer(modifier = Modifier.height(6.dp))
                val isOver4Min = detectedHtml5DurationSec > 240
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (isOver4Min) AuraGreen.copy(alpha = 0.16f) else AuraCardDark)
                        .border(
                            1.dp,
                            if (isOver4Min) AuraGreen else AuraOrangeGold.copy(alpha = 0.6f),
                            RoundedCornerShape(10.dp)
                        )
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    Text(
                        text = when {
                            isOver4Min -> "> 4 MIN VIDEO DETECTED (${VideoDurationDetector.formatDuration(detectedHtml5DurationSec * 1000L)}) • $currentPageTitle"
                            detectedHtml5DurationSec > 0 -> "HTML5 Video (${VideoDurationDetector.formatDuration(detectedHtml5DurationSec * 1000L)}) • $currentPageTitle"
                            else -> "Direct Stream Detected: ${detectedStreamUrl?.take(64)}"
                        },
                        color = if (isOver4Min) AuraGreen else AuraAmber,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )

                    if (detectedStreamUrl != null) {
                        Spacer(modifier = Modifier.width(8.dp))
                        TvRemoteButton(
                            text = "OPEN IN EXOPLAYER",
                            isSmall = true,
                            isAccent = true,
                            onClick = {
                                detectedStreamUrl?.let { stream ->
                                    onOpenStreamInExoPlayer(stream, currentPageTitle)
                                }
                            },
                            testTag = "btn_browser_open_in_exoplayer"
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Embedded Android WebView Browser Container
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color.Black)
                    .border(1.dp, AuraCyanDim.copy(alpha = 0.35f), RoundedCornerShape(14.dp))
            ) {
                AndroidView(
                    factory = { ctx ->
                        try {
                            WebView(ctx).apply {
                                layoutParams = FrameLayout.LayoutParams(
                                    ViewGroup.LayoutParams.MATCH_PARENT,
                                    ViewGroup.LayoutParams.MATCH_PARENT
                                )
                                settings.apply {
                                    javaScriptEnabled = true
                                    domStorageEnabled = true
                                    mediaPlaybackRequiresUserGesture = false
                                    useWideViewPort = true
                                    loadWithOverviewMode = true
                                    builtInZoomControls = false
                                    displayZoomControls = false
                                    mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                                    userAgentString = BrowserUrlHelper.DESKTOP_TV_USER_AGENT
                                }

                                webViewClient = object : WebViewClient() {
                                    override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                                        isLoading = true
                                        if (!url.isNullOrBlank()) {
                                            urlText = url
                                            if (BrowserUrlHelper.isDirectVideoStreamUrl(url)) {
                                                detectedStreamUrl = url
                                            }
                                        }
                                    }

                                    override fun onPageFinished(view: WebView?, url: String?) {
                                        isLoading = false
                                        loadProgress = 100
                                        canGoBack = view?.canGoBack() == true
                                        canGoForward = view?.canGoForward() == true
                                        if (!url.isNullOrBlank()) urlText = url
                                        view?.title?.takeIf { it.isNotBlank() }?.let { currentPageTitle = it }
                                        probeHtml5VideoOnPage(view)
                                    }

                                    override fun shouldInterceptRequest(
                                        view: WebView?,
                                        request: WebResourceRequest?
                                    ): WebResourceResponse? {
                                        val reqUrl = request?.url?.toString().orEmpty()
                                        if (BrowserUrlHelper.isDirectVideoStreamUrl(reqUrl)) {
                                            view?.post { detectedStreamUrl = reqUrl }
                                        }
                                        return super.shouldInterceptRequest(view, request)
                                    }
                                }

                                webChromeClient = object : WebChromeClient() {
                                    override fun onProgressChanged(view: WebView?, newProgress: Int) {
                                        loadProgress = newProgress
                                    }

                                    override fun onReceivedTitle(view: WebView?, title: String?) {
                                        if (!title.isNullOrBlank()) currentPageTitle = title
                                    }

                                    override fun onShowCustomView(view: View?, callback: CustomViewCallback?) {
                                        if (view == null) return
                                        customViewCallback?.onCustomViewHidden()
                                        customVideoView = view
                                        customViewCallback = callback
                                    }

                                    override fun onHideCustomView() {
                                        customVideoView = null
                                        customViewCallback = null
                                    }
                                }

                                webViewRef = this
                                loadUrl(BrowserUrlHelper.DEFAULT_HOME_URL)
                            }
                        } catch (_: Throwable) {
                            // Graceful fallback for headless JVM Robolectric environments without WebView provider
                            FrameLayout(ctx)
                        }
                    },
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("in_built_browser_webview")
                )
            }
        }
    }
}
