package com.aritxonly.bdfun

import com.aritxonly.bdfun.ui.ActivityPageOptions

import android.os.Bundle
import com.aritxonly.bdfun.input.setContent
import com.aritxonly.bdfun.ui.DonationScreen
import com.aritxonly.bdfun.ui.TeakActivityScaffold

class DonationActivity : BdFunActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        AppGraph.ensure(applicationContext)
        val settings = AppGraph.settings
        setContent {
            TeakActivityScaffold(
                settings = settings,
                onBack = { finish() },
                options = ActivityPageOptions(
                    title = "捐赠",
                ),
            ) {
                DonationScreen()
            }
        }
    }
}
