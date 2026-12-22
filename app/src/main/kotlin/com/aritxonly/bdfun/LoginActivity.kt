package com.aritxonly.bdfun

import android.content.Intent
import android.os.Bundle
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.remember
import com.aritxonly.bdfun.input.setContent
import com.aritxonly.bdfun.ui.ActivityDiscOptions
import com.aritxonly.bdfun.ui.ActivityPageOptions
import com.aritxonly.bdfun.ui.ActivityPageSlots
import com.aritxonly.bdfun.ui.LoginScreen
import com.aritxonly.bdfun.ui.TeakActivityScaffold

class LoginActivity : BdFunActivity() {
    private val webLogin = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == RESULT_OK) finish()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        AppGraph.ensure(applicationContext)
        val settings = AppGraph.settings
        setContent {
            TeakActivityScaffold(
                settings = settings,
                onBack = ::finish,
                options = ActivityPageOptions(showScrollTop = false),
                disc = ActivityDiscOptions(showBackgroundDisc = false),
                slots = ActivityPageSlots(overlay = {
                    // SegmentedBar samples the page backdrop; keep it outside its recording tree.
                    val controller = remember { AppGraph.createQrLogin() }
                    LoginScreen(controller, onBack = ::finish, onSuccess = ::completeLogin, onWebLogin = {
                        webLogin.launch(Intent(this@LoginActivity, WebLoginActivity::class.java))
                    })
                }),
            ) { }
        }
    }

    private fun completeLogin(profile: com.aritxonly.bdfun.core.model.user.UserProfile?) {
        AppGraph.session.value = profile
        finish()
    }
}
