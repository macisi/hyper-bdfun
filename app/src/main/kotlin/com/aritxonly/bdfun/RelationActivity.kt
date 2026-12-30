package com.aritxonly.bdfun

import android.content.Context
import android.os.Bundle
import com.aritxonly.bdfun.core.navigation.Route
import com.aritxonly.bdfun.input.setContent
import com.aritxonly.bdfun.navigation.createRouteIntent
import com.aritxonly.bdfun.navigation.finishForMissingRoute
import com.aritxonly.bdfun.navigation.readRouteIntent
import com.aritxonly.bdfun.ui.*
import com.aritxonly.teakui.chrome.*

class RelationActivity : BdFunActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val route = (readRouteIntent(intent) as? Route.Relation)?.takeIf { it.mid > 0L }
            ?: run { finishForMissingRoute("用户标识"); return }
        setContent { RelationScreenRoute(route.mid, route.fans, onBack = ::finish) }
    }

    companion object {
        fun open(context: Context, mid: Long, fans: Boolean) {
            if (mid > 0) context.startActivity(createRouteIntent(context, Route.Relation(mid, fans)))
        }
    }
}
