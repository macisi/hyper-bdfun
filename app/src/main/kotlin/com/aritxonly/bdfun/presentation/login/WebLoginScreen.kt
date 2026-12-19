package com.aritxonly.bdfun.ui

import androidx.lifecycle.compose.collectAsStateWithLifecycle
import android.net.Uri
import android.view.ContextThemeWrapper
import android.webkit.CookieManager
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.foundation.clickable
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.aritxonly.bdfun.core.model.user.UserProfile
import com.aritxonly.bdfun.feature.login.application.WebLoginStateHolder
import com.aritxonly.teakui.chrome.TeakChromeDefaults
import com.aritxonly.teakui.chrome.isWideFoldTopBar
import kotlinx.coroutines.delay
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.basic.TopAppBarDefaults

private const val PassportLoginUrl = "https://passport.bilibili.com/login"
private const val AccountCookieUrl = "https://api.bilibili.com/"

@Composable
internal fun WebLoginScreen(controller: WebLoginStateHolder, onBack: () -> Unit, onSuccess: (UserProfile) -> Unit) {
    val state by controller.state.collectAsStateWithLifecycle()
    val manager = remember { CookieManager.getInstance() }
    var ready by remember(controller) { mutableStateOf(false) }
    var failed by remember(controller) { mutableStateOf(false) }
    var attempt by remember(controller) { mutableIntStateOf(0) }
    LaunchedEffect(controller, attempt) {
        failed = false
        // 等 CookieManager 确认删除后才允许 WebView 导航，否则官网会带旧会话直达首页。
        ready = preparePassportSession(
            read = { url -> manager.getCookie(url).orEmpty() },
            expire = { url, cookie ->
                suspendCancellableCoroutine { continuation ->
                    manager.setCookie(url, cookie) { continuation.resume(Unit) }
                }
            },
        )
        if (!ready) {
            failed = true
            return@LaunchedEffect
        }
        while (true) {
            delay(500)
            val header = manager.getCookie(AccountCookieUrl).orEmpty()
            val session = header.cookieValue("SESSDATA")
            if (session != null && header.cookieValue("bili_jct") != null) {
                val profile = controller.complete(header)
                if (profile != null) {
                    onSuccess(profile)
                    return@LaunchedEffect
                }
                delay(3500)
            }
        }
    }
    BackHandler(onBack = onBack)
    val barHeight = if (isWideFoldTopBar()) TopAppBarDefaults.CollapsedHeight else TeakChromeDefaults.TopOverlayHeight
    Column(
        Modifier.fillMaxSize()
            .statusBarsPadding()
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom))
            .padding(top = barHeight),
    ) {
        when {
            ready -> PassportWebView(Modifier.fillMaxWidth().weight(1f))
            failed -> Text("无法准备登录页，点击重试", color = MiuixTheme.colorScheme.onBackground,
                modifier = Modifier.clickable(interactionSource = null, indication = null) { attempt++ }.padding(16.dp))
            else -> PageCenteredLoading()
        }
        state.error?.let {
            Text(it, color = MiuixTheme.colorScheme.onBackground, modifier = Modifier.padding(horizontal = 16.dp))
        }
    }
}

@Composable
private fun PassportWebView(modifier: Modifier) {
    val background = MiuixTheme.colorScheme.background
    val dark = background.luminance() < 0.5f
    val theme = if (dark) android.R.style.Theme_Material_NoActionBar else android.R.style.Theme_Material_Light_NoActionBar
    key(theme) {
        AndroidView(
            factory = { context ->
                WebView(ContextThemeWrapper(context, theme)).apply {
                    isForceDarkAllowed = false
                    settings.setAlgorithmicDarkeningAllowed(dark)
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    settings.useWideViewPort = true
                    settings.allowFileAccess = false
                    settings.allowContentAccess = false
                    webViewClient = PassportWebClient()
                    loadUrl(PassportLoginUrl)
                }
            },
            update = { it.setBackgroundColor(background.toArgb()) },
            modifier = modifier,
            onRelease = { it.destroy() },
        )
    }
}

private fun String.cookieValue(name: String): String? = splitToSequence(';')
    .map(String::trim)
    .firstOrNull { it.substringBefore('=') == name }
    ?.substringAfter('=', "")
    ?.takeIf(String::isNotEmpty)

private class PassportWebClient : WebViewClient() {
    override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean =
        request.isForMainFrame && !request.url.isOfficialWebPage()

    override fun onPageFinished(view: WebView, url: String) {
        val page = Uri.parse(url)
        if (page.scheme == "https" && page.host == "passport.bilibili.com" &&
            page.path?.trimEnd('/') == "/h5-app/passport/login") {
            view.evaluateJavascript(PassportMobileLayout, null)
        }
    }

    private fun Uri.isOfficialWebPage(): Boolean {
        val domain = host?.lowercase() ?: return false
        return scheme == "https" && (domain == "bilibili.com" || domain.endsWith(".bilibili.com"))
    }
}

// 官网登录页把协议说明绝对定位；让它随表单排版，并由应用顶栏提供返回。
private val PassportMobileLayout = """
    (() => {
        if (location.origin !== 'https://passport.bilibili.com' ||
            location.pathname.replace(/\/$/, '') !== '/h5-app/passport/login' ||
            document.getElementById('bdfun-passport-layout')) return;
        const style = document.createElement('style');
        style.id = 'bdfun-passport-layout';
        style.textContent = `
            .login-wrap > .explain-tips { position: static; margin-top: .48rem; padding-bottom: .48rem; }
            .login-wrap > .v-nav-bar-wrapper .v-nav-bar__left { display: none; }
        `;
        document.head.appendChild(style);
    })();
""".trimIndent()
