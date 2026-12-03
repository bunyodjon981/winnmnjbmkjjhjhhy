package com.example.ui.screens

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.view.MotionEvent
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.data.ScreenRuleEntity
import com.example.data.UserPreferencesRepository
import com.example.ui.components.ElementEditorSheet
import com.example.web.DemoMiniAppHtml
import com.example.web.WebInspectorScript
import com.example.web.WebTappedTarget
import org.json.JSONObject

@SuppressLint("SetJavaScriptEnabled", "ClickableViewAccessibility")
@Composable
fun BrowserScreen(
    currentUrl: String,
    currentHost: String,
    currentHostRules: List<ScreenRuleEntity>,
    isWebInspectArmed: Boolean,
    activeTarget: WebTappedTarget?,
    activeExistingRule: ScreenRuleEntity?,
    buildRulesJson: () -> String,
    onToggleWebInspectArmed: () -> Unit,
    onNavigateUrl: (String) -> String,
    onUrlChangedFromWebView: (String) -> Unit,
    onElementDoubleTapped: (pageUrl: String, jsonPayload: String) -> Unit,
    onDismissEditor: () -> Unit,
    onSaveText: (String) -> Unit,
    onHideElement: () -> Unit,
    onSaveImage: (Uri?) -> Unit,
    onRestoreOriginal: () -> Unit,
    modifier: Modifier = Modifier
) {
    val focusManager = LocalFocusManager.current
    var urlInput by remember(currentUrl) { mutableStateOf(currentUrl) }
    var canGoBack by remember { mutableStateOf(false) }
    var canGoForward by remember { mutableStateOf(false) }
    var loadProgress by remember { mutableIntStateOf(100) }
    var pageRenderCounter by remember { mutableIntStateOf(0) }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }

    BackHandler(enabled = canGoBack) {
        webViewRef?.goBack()
    }

    LaunchedEffect(currentHostRules, pageRenderCounter, isWebInspectArmed) {
        val wv = webViewRef ?: return@LaunchedEffect
        val rulesJson = buildRulesJson()
        val quoted = JSONObject.quote(rulesJson)
        wv.evaluateJavascript(
            "${WebInspectorScript.INJECTED_JS}; window.__ekranInspectArmed = $isWebInspectArmed; window.__ekranApplyRules(JSON.parse($quoted));",
            null
        )
    }

    fun loadIntoWebView(wv: WebView, targetUrl: String) {
        if (targetUrl.startsWith(UserPreferencesRepository.DEMO_MINI_APP_URL)) {
            wv.loadDataWithBaseURL(
                UserPreferencesRepository.DEMO_MINI_APP_URL,
                DemoMiniAppHtml.HTML,
                "text/html",
                "UTF-8",
                null
            )
        } else {
            wv.loadUrl(targetUrl)
        }
    }

    Column(modifier = modifier.fillMaxSize()) {
        Surface(
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 2.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    IconButton(
                        onClick = { webViewRef?.goBack() },
                        enabled = canGoBack,
                        modifier = Modifier.testTag("browser_back_button")
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Orqaga")
                    }
                    IconButton(
                        onClick = { webViewRef?.goForward() },
                        enabled = canGoForward,
                        modifier = Modifier.testTag("browser_forward_button")
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowForward, contentDescription = "Oldinga")
                    }
                    OutlinedTextField(
                        value = urlInput,
                        onValueChange = { urlInput = it },
                        singleLine = true,
                        placeholder = { Text("Sayt manzilini kiriting...") },
                        leadingIcon = {
                            Icon(
                                Icons.Rounded.Public,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                        },
                        trailingIcon = {
                            if (urlInput.isNotEmpty()) {
                                IconButton(onClick = { urlInput = "" }) {
                                    Icon(Icons.Rounded.Close, contentDescription = "Tozalash")
                                }
                            }
                        },
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Uri,
                            imeAction = ImeAction.Go
                        ),
                        keyboardActions = KeyboardActions(
                            onGo = {
                                focusManager.clearFocus()
                                val normalized = onNavigateUrl(urlInput)
                                urlInput = normalized
                                webViewRef?.let { loadIntoWebView(it, normalized) }
                            }
                        ),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("browser_url_input")
                    )
                    IconButton(
                        onClick = {
                            focusManager.clearFocus()
                            val wv = webViewRef ?: return@IconButton
                            if (currentUrl.startsWith(UserPreferencesRepository.DEMO_MINI_APP_URL)) {
                                loadIntoWebView(wv, currentUrl)
                            } else {
                                wv.reload()
                            }
                        },
                        modifier = Modifier.testTag("browser_refresh_button")
                    ) {
                        Icon(Icons.Rounded.Refresh, contentDescription = "Qayta yuklash")
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val bookmarks = listOf(
                        "Mini-App Namunasi" to UserPreferencesRepository.DEMO_MINI_APP_URL,
                        "Wikipedia" to "https://uz.m.wikipedia.org/",
                        "Kun.uz" to "https://kun.uz/",
                        "Google" to "https://www.google.com/"
                    )
                    bookmarks.forEach { (label, url) ->
                        AssistChip(
                            onClick = {
                                focusManager.clearFocus()
                                val normalized = onNavigateUrl(url)
                                urlInput = normalized
                                webViewRef?.let { loadIntoWebView(it, normalized) }
                            },
                            label = { Text(label, maxLines = 1) }
                        )
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(
                            if (isWebInspectArmed) {
                                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f)
                            } else {
                                MaterialTheme.colorScheme.surfaceVariant
                            }
                        )
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.TouchApp,
                            contentDescription = null,
                            tint = if (isWebInspectArmed) {
                                MaterialTheme.colorScheme.onPrimaryContainer
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (isWebInspectArmed) {
                                "Matn/rasmga 2× bosing (3 barmoq 2s — yopish)"
                            } else {
                                "Tahlil yopiq (ochish: 3 barmoq 2s bosing)"
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (isWebInspectArmed) {
                                MaterialTheme.colorScheme.onPrimaryContainer
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Text(
                        text = "${currentHostRules.size} ta faol",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        if (loadProgress in 1..99) {
            LinearProgressIndicator(
                progress = { loadProgress / 100f },
                modifier = Modifier.fillMaxWidth()
            )
        }

        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            AndroidView(
                factory = { ctx ->
                    val handler = Handler(Looper.getMainLooper())
                    var threeFingerActive = false
                    val holdRunnable = Runnable {
                        if (threeFingerActive) {
                            threeFingerActive = false
                            onToggleWebInspectArmed()
                        }
                    }

                    WebView(ctx).apply {
                        settings.javaScriptEnabled = true
                        settings.domStorageEnabled = true
                        settings.useWideViewPort = true
                        settings.loadWithOverviewMode = true
                        settings.builtInZoomControls = false
                        settings.mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE

                        setOnTouchListener { _, event ->
                            when (event.actionMasked) {
                                MotionEvent.ACTION_POINTER_DOWN -> {
                                    if (event.pointerCount >= 3 && !threeFingerActive) {
                                        threeFingerActive = true
                                        handler.postDelayed(holdRunnable, 2000L)
                                    }
                                }
                                MotionEvent.ACTION_POINTER_UP,
                                MotionEvent.ACTION_UP,
                                MotionEvent.ACTION_CANCEL -> {
                                    val remaining = if (event.actionMasked == MotionEvent.ACTION_POINTER_UP) {
                                        event.pointerCount - 1
                                    } else 0
                                    if (remaining < 3 && threeFingerActive) {
                                        threeFingerActive = false
                                        handler.removeCallbacks(holdRunnable)
                                    }
                                }
                            }
                            false // Never block WebView touch events
                        }

                        addJavascriptInterface(
                            object {
                                @JavascriptInterface
                                fun onElementDoubleTapped(payload: String) {
                                    post {
                                        onElementDoubleTapped(url ?: currentUrl, payload)
                                    }
                                }
                            },
                            "EkranBridge"
                        )

                        webChromeClient = object : WebChromeClient() {
                            override fun onProgressChanged(view: WebView?, newProgress: Int) {
                                loadProgress = newProgress
                            }
                        }

                        webViewClient = object : WebViewClient() {
                            override fun shouldOverrideUrlLoading(
                                view: WebView?,
                                request: WebResourceRequest?
                            ): Boolean {
                                val nextUrl = request?.url?.toString() ?: return false
                                if (nextUrl.startsWith(UserPreferencesRepository.DEMO_MINI_APP_URL)) {
                                    view?.let { loadIntoWebView(it, nextUrl) }
                                    return true
                                }
                                return false
                            }

                            override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                                canGoBack = view?.canGoBack() == true
                                canGoForward = view?.canGoForward() == true
                                if (!url.isNullOrBlank() && url != "about:blank") {
                                    urlInput = url
                                    onUrlChangedFromWebView(url)
                                }
                            }

                            override fun onPageFinished(view: WebView?, url: String?) {
                                canGoBack = view?.canGoBack() == true
                                canGoForward = view?.canGoForward() == true
                                loadProgress = 100
                                if (!url.isNullOrBlank() && url != "about:blank") {
                                    urlInput = url
                                    onUrlChangedFromWebView(url)
                                }
                                pageRenderCounter++
                            }
                        }

                        webViewRef = this
                        loadIntoWebView(this, currentUrl)
                    }
                },
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("inspector_webview")
            )
        }
    }

    if (activeTarget != null) {
        ElementEditorSheet(
            scopeDisplayName = activeTarget.host,
            elementType = activeTarget.elementType,
            originalText = activeTarget.originalText,
            existingRule = activeExistingRule,
            onDismiss = onDismissEditor,
            onSaveText = onSaveText,
            onHideElement = onHideElement,
            onSaveImage = onSaveImage,
            onRestoreOriginal = if (activeExistingRule != null) onRestoreOriginal else null
        )
    }
}
