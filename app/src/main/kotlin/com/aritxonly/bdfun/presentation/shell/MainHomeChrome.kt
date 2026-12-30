package com.aritxonly.bdfun

import androidx.compose.runtime.Composable
import com.aritxonly.bdfun.feature.settings.presentation.SettingsBindings
import com.aritxonly.bdfun.ui.useSingleRowSearchResults

@Composable
internal fun androidx.compose.foundation.layout.BoxScope.MainHomeChrome(
    settings: SettingsBindings,
    shell: MainShellState,
    pageFloat: () -> Float,
) {
    val activeChrome = shell.channels[shell.ui.homeChannel].chrome
    if (!(shell.topSearch.active && shell.topSearch.hasResultContext && useSingleRowSearchResults())) {
        MainTopBarChrome(
            shell = shell,
            pageIndex = 0,
            pageFloat = pageFloat,
            surface = activeChrome,
        ) {
            MainHomeBarContent(
                settings = settings,
                shell = shell,
                session = shell.topSearch,
                reveal = shell.searchReveal,
                showTabs = true,
            )
        }
    }
}
