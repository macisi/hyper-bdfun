package com.aritxonly.bdfun.di

import com.aritxonly.bdfun.AppGraph
import com.aritxonly.bdfun.feature.login.application.WebLoginStateHolder

internal fun createWebLoginController(): WebLoginStateHolder =
    WebLoginStateHolder(AppGraph::completeWebLogin)
