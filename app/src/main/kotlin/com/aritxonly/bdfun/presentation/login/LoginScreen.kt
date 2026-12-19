package com.aritxonly.bdfun.ui

import androidx.lifecycle.compose.collectAsStateWithLifecycle
import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.aritxonly.bdfun.core.model.user.UserProfile
import kotlinx.coroutines.launch

import androidx.compose.runtime.DisposableEffect
import com.aritxonly.bdfun.feature.login.application.QrLoginStateHolder

@Composable
internal fun LoginScreen(
    controller: QrLoginStateHolder, onBack: () -> Unit, onSuccess: (UserProfile?) -> Unit, onWebLogin: () -> Unit,
) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val state by controller.state.collectAsStateWithLifecycle()
    // 二维码编码 + 480×480 像素遍历放到后台，别卡登录页首帧。
    var bitmap by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf<Bitmap?>(null) }
    androidx.compose.runtime.LaunchedEffect(state.displayQr) {
        val url = state.displayQr?.url
        bitmap = if (url == null) null else kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
            runCatching { qrBitmap(url, 480) }.getOrNull()
        }
    }
    val scope = rememberCoroutineScope()
    DisposableEffect(controller) { onDispose { controller.close() } }
    BackHandler(onBack = onBack)
    LaunchedEffect(controller) { controller.generate() }
    LaunchedEffect(controller, state.qr?.key, lifecycle) {
        val key = state.qr?.key ?: return@LaunchedEffect
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            controller.poll(key)?.let { onSuccess(it.profile) }
        }
    }
    var tab by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableIntStateOf(0) }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .padding(horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        androidx.compose.foundation.layout.Box(Modifier.fillMaxSize().weight(1f)) {
            TeakSegmentedBar(listOf("扫码登录", "跳转登录", "账号登录"), tab, { selected ->
                if (selected == 2) onWebLogin() else tab = selected
            }, modifier = Modifier.align(Alignment.TopCenter).padding(top = 48.dp), itemWidth = 90.dp)
            Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
                if (tab == 0) {
                    LoginQrCard(bitmap, state.loading) { saveLoginQr(context, bitmap, scope) }
                } else {
                    val officialLink = controller.officialAppLoginLink()
                    LoginActionButton("跳转哔哩哔哩登录", enabled = officialLink != null) {
                        officialLink?.let { openOfficialAppLogin(context, it) }
                    }
                }
                if (state.expired) LoginStatus(state) { scope.launch { controller.generate() } }
            }
        }
    }
}
private fun saveLoginQr(
    context: android.content.Context,
    bitmap: Bitmap?,
    scope: kotlinx.coroutines.CoroutineScope,
) {
    if (bitmap == null) {
        context.showToast("二维码还没准备好")
        return
    }
    // 相册写入 + PNG 压缩放后台，避免点保存时卡住。
    scope.launch(kotlinx.coroutines.Dispatchers.IO) {
        val ok = saveQrToGallery(context, bitmap)
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
            context.showToast(if (ok) "成功保存二维码" else "保存失败")
        }
    }
}
