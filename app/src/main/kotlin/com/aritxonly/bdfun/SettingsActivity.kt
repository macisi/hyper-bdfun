package com.aritxonly.bdfun

import android.os.Bundle
import com.aritxonly.bdfun.input.setContent
import androidx.compose.runtime.LaunchedEffect
import com.aritxonly.bdfun.ui.syncSystemBarIcons
import com.aritxonly.bdfun.ui.usesDarkTheme

class SettingsActivity : BdFunActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            val dark = usesDarkTheme(AppGraph.settings)
            LaunchedEffect(dark) { syncSystemBarIcons(dark) }
            SettingsScreenRoute(this)
        }
    }
}
