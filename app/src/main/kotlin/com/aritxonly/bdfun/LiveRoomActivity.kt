package com.aritxonly.bdfun

import android.os.Bundle
import com.aritxonly.bdfun.input.setContent
import androidx.activity.enableEdgeToEdge

class LiveRoomActivity : BdFunActivity() {
    override val managesOrientationOnConfigurationChange = true
    internal var liveAudioOnlyActive: Boolean = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        androidx.core.view.WindowCompat.getInsetsController(window, window.decorView).apply {
            isAppearanceLightStatusBars = false
            isAppearanceLightNavigationBars = false
        }
        AppGraph.ensure(applicationContext)
        com.aritxonly.bdfun.ui.BackgroundPlayback.stopDetached()
        val requestedRoomId = intent.getLongExtra(EXTRA_ROOM_ID, 0L)
        setContent { LiveRoomTheme(AppGraph.settings) { LiveRoomRoute(this, requestedRoomId) } }
    }

    override fun onResume() {
        super.onResume()
        com.aritxonly.bdfun.ui.BackgroundPlayback.stopKeepAlive()
    }

    override fun onPause() {
        val background = com.aritxonly.bdfun.ui.BackgroundPlayback
        val playback = background.state.value
        if ((AppGraph.settings.backgroundPlay || liveAudioOnlyActive) &&
            playback.active && playback.playback.playWhenReady
        ) {
            background.startKeepAlive(this)
        }
        super.onPause()
    }

    companion object { const val EXTRA_ROOM_ID = "room_id" }
}
