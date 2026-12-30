package com.aritxonly.bdfun.infra.playback

import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import com.aritxonly.bdfun.core.application.PlaybackController
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.cancel

internal fun teardownDetachedControllerAsync(
    exo: PlaybackController?,
    scope: CoroutineScope?,
    t0: Long,
    trace: (String, String) -> Unit,
    postToMain: (Runnable) -> Unit = { Handler(Looper.getMainLooper()).post(it) },
) {
    // Media3 Player 只能在主线程访问：先同步取消协程并 pause 立刻止声，再异步 post release 避免阻塞当前帧。
    scope?.cancel()
    runCatching { exo?.pause() }
    trace("BGP", "stopDetached: pause returned in ${SystemClock.elapsedRealtime() - t0}ms")
    postToMain {
        val t1 = SystemClock.elapsedRealtime()
        runCatching { exo?.release() }
        trace("BGP", "teardown: release done in ${SystemClock.elapsedRealtime() - t1}ms")
    }
}
