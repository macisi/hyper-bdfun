package com.aritxonly.bdfun

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import com.aritxonly.bdfun.navigateToLocalVideo
import com.aritxonly.bdfun.navigateToVideo
import com.aritxonly.bdfun.ui.ActivityPageOptions
import com.aritxonly.bdfun.ui.ActivityPageSlots
import com.aritxonly.bdfun.ui.CacheTopActions
import com.aritxonly.bdfun.ui.CachePageMenu
import com.aritxonly.bdfun.ui.CacheBatchState
import com.aritxonly.bdfun.ui.CacheBatchOverlay
import android.os.Bundle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import com.aritxonly.bdfun.input.setContent
import com.aritxonly.bdfun.ui.CacheScreen
import com.aritxonly.bdfun.ui.TeakActivityScaffold

/** 离线缓存列表。 */
class CacheActivity : BdFunActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val settings = AppGraph.settings
        setContent {
            val localVideoPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
                if (uri != null) navigateToLocalVideo(this@CacheActivity, uri)
            }
            val openLocalPicker = { localVideoPicker.launch(arrayOf("video/*")) }
            com.aritxonly.teakui.navigation.TeakMorphMenuProvider {
            val batch = androidx.compose.runtime.remember { CacheBatchState() }
            TeakActivityScaffold(
                settings = settings,
                onBack = { finish() },
                options = ActivityPageOptions(
                    title = "离线缓存",
                ),
                slots = ActivityPageSlots(
                    topBarActions = { CacheTopActions(onOpenLocal = openLocalPicker) },
                    overlay = { CacheBatchOverlay(batch) },
                    menuOverlay = { CachePageMenu(onBatch = { batch.visible = true }, onOpenLocal = openLocalPicker) },
                ),
            ) {
                CacheScreen(AppGraph.videoCache, batch, onOpenLocal = openLocalPicker) {
                    navigateToVideo(this@CacheActivity, it)
                }
            }
            }
        }
    }
}
