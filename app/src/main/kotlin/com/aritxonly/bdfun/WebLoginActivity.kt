package com.aritxonly.bdfun

import android.os.Bundle
import androidx.compose.runtime.remember
import com.aritxonly.bdfun.di.createWebLoginController
import com.aritxonly.bdfun.input.setContent
import com.aritxonly.bdfun.ui.ActivityDiscOptions
import com.aritxonly.bdfun.ui.ActivityPageOptions
import com.aritxonly.bdfun.ui.ActivityPageSlots
import com.aritxonly.bdfun.ui.TeakActivityScaffold
import com.aritxonly.bdfun.ui.WebLoginScreen

class WebLoginActivity : BdFunActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        AppGraph.ensure(applicationContext)
        setContent {
            TeakActivityScaffold(
                settings = AppGraph.settings,
                onBack = ::finish,
                options = ActivityPageOptions(
                    title = "哔哩哔哩网页登录",
                    titleAlwaysVisible = true,
                    showScrollTop = false,
                ),
                disc = ActivityDiscOptions(showBackgroundDisc = false),
                slots = ActivityPageSlots(overlay = {
                    val controller = remember { createWebLoginController() }
                    WebLoginScreen(controller, onBack = ::finish, onSuccess = { profile ->
                        AppGraph.session.value = profile
                        setResult(RESULT_OK)
                        finish()
                    })
                }),
            ) { }
        }
    }
}
