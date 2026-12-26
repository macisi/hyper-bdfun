package com.aritxonly.bdfun

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.aritxonly.bdfun.design.ApplyHyperDialogWindowBlur
import com.aritxonly.bdfun.ui.rememberImageRequest
import com.github.panpf.zoomimage.CoilZoomAsyncImage
import com.github.panpf.zoomimage.rememberCoilZoomState
import com.github.panpf.zoomimage.zoom.ReadMode

internal val LocalChatImageOpen = staticCompositionLocalOf<(String) -> Unit> { {} }

@Composable
internal fun ChatImageDialog(url: String?, onDismiss: () -> Unit) {
    if (url == null) return
    val zoomState = rememberCoilZoomState()
    LaunchedEffect(zoomState) {
        zoomState.zoomable.setReadMode(ReadMode(decider = ReadMode.LongImageDecider(sameDirectionMultiple = 2.0f)))
    }
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        val blurActive = ApplyHyperDialogWindowBlur(blurBehindRadius = 24.dp, dimAmount = 0f)
        CoilZoomAsyncImage(
            model = rememberImageRequest(url),
            contentDescription = "私信图片，可双指缩放",
            contentScale = ContentScale.Fit,
            zoomState = zoomState,
            scrollBar = null,
            onTap = { onDismiss() },
            modifier = Modifier
                .fillMaxSize()
                .background(if (blurActive) Color(0xCC000000) else Color.Black),
        )
    }
}
