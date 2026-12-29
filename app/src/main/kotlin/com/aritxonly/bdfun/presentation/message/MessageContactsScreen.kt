package com.aritxonly.bdfun.ui

import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.aritxonly.teakui.theme.TeakUiStyle

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.aritxonly.bdfun.AppGraph
import com.aritxonly.bdfun.feature.message.application.MessageTool
import com.aritxonly.bdfun.navigateToSpace
import com.aritxonly.bdfun.presentation.common.pullrefresh.HomePullRefreshBox
import com.aritxonly.teakui.chrome.*
import com.aritxonly.teakui.teakPinnedTitleBarHeight
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.theme.MiuixTheme

private class ContactPresentationState(initial: Int) {
    var group by mutableIntStateOf(initial)
    val draftState = TextFieldState()
    var query by mutableStateOf("")
}

@Composable
internal fun MessageContactsScreen(initialGroup: Int, onBack: () -> Unit) {
    val ui = remember { ContactPresentationState(initialGroup) }
    val owner = AppGraph.session.identity
    val controller = remember(owner, ui.group, ui.query) { AppGraph.messageToolsStateHolder(MessageTool.Contacts(ui.group, ui.query)) }
    val scope = rememberMessageTaskScope(controller, controller::close)
    val state by controller.state.collectAsStateWithLifecycle()
    val list = key(controller) { rememberLazyListState() }
    val context = LocalContext.current
    val navigate = messageRouteAction()
    val title = if (initialGroup == 2) "黑名单" else "联系人"
    LaunchedEffect(controller) { controller.load() }
    MessageResumeEffect(scope) { controller.load() }
    TeakActivityScaffold(settings = AppGraph.settings, onBack = onBack, options = ActivityPageOptions(title = title, titleAlwaysVisible = true, backRevealed = true, limitContentWidth = LocalMessageNavigation.current == null)) {
        val colors = MiuixTheme.colorScheme
        val barHeight = teakPinnedTitleBarHeight(TeakChromeDefaults.TopOverlayHeight)
        var manualRefresh by remember { androidx.compose.runtime.mutableStateOf(false) }
        LaunchedEffect(state.loading) { if (!state.loading) manualRefresh = false }
        HomePullRefreshBox(
            refreshing = manualRefresh && state.loading,
            topPadding = barHeight - 8.dp,
            scrollToTop = { list.animateScrollToItem(0) },
            onRefresh = { manualRefresh = true; controller.load() },
            modifier = Modifier.fillMaxSize(),
        ) { pullModifier ->
        TrackTeakPageScroll(list)
        LazyColumn(state = list, modifier = Modifier.fillMaxSize().then(pullModifier), contentPadding = PaddingValues(
            start = TeakUiStyle.design.contentInset(16.dp),
            end = TeakUiStyle.design.contentInset(16.dp),
            top = barHeight + rememberStatusBarTop(), bottom = 40.dp)) {
            if (initialGroup != 2) item {
                com.aritxonly.teakui.navigation.TeakPagerTabs(
                    options = listOf("我的关注", "我的粉丝"), selected = ui.group,
                    onSelect = { ui.group = it; ui.query = ""; ui.draftState.clearText() },
                    itemWidth = 96.dp, backdrop = null, plain = true,
                )
                if (ui.group == 0) Row(
                    Modifier.fillMaxWidth().padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    TextField(
                        state = ui.draftState,
                        label = "搜索关注的人",
                        useLabelAsPlaceholder = true,
                        lineLimits = TextFieldLineLimits.SingleLine,
                        onKeyboardAction = { ui.query = ui.draftState.text.toString().trim() },
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        "搜索",
                        color = colors.primary,
                        modifier = Modifier.clickable { ui.query = ui.draftState.text.toString().trim() }
                            .padding(horizontal = 8.dp, vertical = 12.dp),
                    )
                }
            }
            items(state.people, key = { it.mid }) { person ->
                Row(Modifier.fillMaxWidth().clickable {
                    if (initialGroup == 2) navigateToSpace(context, person.mid)
                    else navigate(com.aritxonly.bdfun.core.navigation.Route.PrivateChat(
                        talkerId = person.mid, name = person.name, avatar = person.avatar))
                }.padding(16.dp)) {
                    MessageAvatar(person.avatar); Spacer(Modifier.width(12.dp))
                    Text(person.name, color = colors.onBackground, modifier = Modifier.weight(1f))
                    if (initialGroup == 2) Text("移除", color = colors.primary, modifier = Modifier.clickable(enabled = !state.busy) {
                        scope.launch { controller.chatPreference(person.mid, com.aritxonly.bdfun.core.domain.ChatPreferenceAction.Block, false)?.let(context::showToast) }
                    })
                }
            }
            item { MessagePageFooter(state.loading, state.error, state.more, state.people.isEmpty()) {
                scope.launch { controller.load(if (state.error != null) state.retryMore else state.more) }
            } }
        }
    }
}
}
