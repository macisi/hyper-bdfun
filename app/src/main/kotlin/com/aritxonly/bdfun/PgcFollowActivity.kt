package com.aritxonly.bdfun

import android.os.Bundle
import androidx.compose.runtime.remember
import com.aritxonly.bdfun.core.application.identity
import com.aritxonly.bdfun.core.model.pgc.PgcFollowType
import com.aritxonly.bdfun.core.navigation.Route
import com.aritxonly.bdfun.navigation.readRouteIntent
import com.aritxonly.bdfun.setSessionContent as setContent
import com.aritxonly.bdfun.ui.ActivityPageOptions
import com.aritxonly.bdfun.ui.PgcFollowScreen
import com.aritxonly.bdfun.ui.TeakActivityScaffold

class PgcFollowActivity : BdFunActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val initialTab = (readRouteIntent(intent) as? Route.PgcFollow)?.initialTab?.coerceIn(0, 1) ?: 0
        val initialType = if (initialTab == 1) PgcFollowType.Cinema else PgcFollowType.Bangumi
        setContent {
            val holder = remember { AppGraph.pgcFollowStateHolder(initialType) }
            val loggedIn = AppGraph.session.identity.mid != null || AppGraph.session.value != null
            TeakActivityScaffold(
                settings = AppGraph.settings,
                onBack = ::finish,
                options = ActivityPageOptions(title = "追番与追剧", limitContentWidth = false),
            ) {
                PgcFollowScreen(
                    holder = holder,
                    loggedIn = loggedIn,
                    onNeedLogin = { navigateToLogin(this) },
                )
            }
        }
    }
}
