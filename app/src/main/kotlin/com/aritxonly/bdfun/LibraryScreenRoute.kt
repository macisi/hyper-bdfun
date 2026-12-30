package com.aritxonly.bdfun

import android.content.Context
import androidx.compose.runtime.Composable
import com.aritxonly.bdfun.feature.library.application.LibrarySession
import com.aritxonly.bdfun.feature.library.application.LibrarySessionState
import com.aritxonly.bdfun.ui.LibraryScreen

@Composable
internal fun LibraryScreenRoute(
    context: Context,
    session: LibrarySession,
    state: LibrarySessionState,
    loggedIn: Boolean,
    fixedMode: Int? = 0,
    title: String = "收藏",
) {
    LibraryScreen(
        session = session,
        state = state,
        loggedIn = loggedIn,
        fixedMode = fixedMode,
        title = title,
        onNeedLogin = { navigateToLogin(context) },
    )
}
