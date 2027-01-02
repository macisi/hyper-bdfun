package com.aritxonly.bdfun.ui

import com.aritxonly.teakui.icons.AdaptiveTeakUIIcons.Companion.current as teakIcons
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Gift
import android.content.Context
import android.content.ContextWrapper
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aritxonly.bdfun.feature.settings.presentation.LocalSettingsBindings
import com.aritxonly.teakui.material.teakMediaControlMaterial
import com.aritxonly.teakui.chrome.TeakChromeDefaults
import com.aritxonly.teakui.icons.AppGlyph
import com.aritxonly.teakui.rememberSyncedTextFieldState
import com.kyant.shapes.Capsule

@Composable
internal fun liveInputBottomRaise() =
    if (LocalSettingsBindings.current.bottomBarRaise) TeakChromeDefaults.RaisedBottomBarExtra else 0.dp

@Composable
internal fun BoxScope.LiveInputBar(
    onSend: (String) -> Unit,
    onLike: () -> Unit,
    modifier: Modifier = Modifier,
    liked: Boolean = false,
    onGifts: (() -> Unit)? = null,
) {
    val inputState = remember { LiveInputStateHolder() }
    var text by inputState::text
    var editing by remember { mutableStateOf(false) }
    var emoji by remember { mutableStateOf(false) }
    val requester = remember { FocusRequester() }
    val focus = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    fun close() { editing = false; emoji = false; focus.clearFocus(); keyboard?.hide() }
    fun send() {
        val value = text.trim()
        if (value.isEmpty()) return
        onSend(value)
        text = ""
        close()
    }
    BackHandler(enabled = editing, onBack = ::close)
    ComposerImeDismissEffect(editing, emoji, ::close)
    LaunchedEffect(editing, emoji) {
        if (editing && !emoji) {
            withFrameNanos { }
            runCatching { requester.requestFocus() }
            keyboard?.show()
        }
    }
    FullscreenCommentTheme {
        CommentEditorScrim(editing, emoji, dismiss = ::close)
        CommentEditorSheet(
            expanded = editing, showEmoji = emoji, bottomRaise = liveInputBottomRaise(), modifier = modifier,
            trigger = {
                Box(Modifier.fillMaxWidth().height(44.dp).teakMediaControlMaterial(Capsule(), Color(0xAF35363F))
                    .clip(Capsule())
                    .clickable(interactionSource = null, indication = null) { editing = true }
                    .padding(horizontal = 16.dp), contentAlignment = Alignment.CenterStart) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(text.ifBlank { "弹幕支持下～" }, Modifier.weight(1f), maxLines = 1,
                            color = Color.White, style = ComposerTextStyle)
                        ComposerIconButton(kind = ComposerIcon.Emoji, tint = Color.White.copy(0.8f),
                            onClick = { editing = true; emoji = true })
                    }
                }
            },
            collapsedAction = { LiveInputActions(onLike, onGifts, liked) },
            field = {
                Box(Modifier.fillMaxWidth().heightIn(min = 116.dp, max = 160.dp)
                    .background(composerSurfaceColor(), ContinuousCornerShape(18.dp))) {
                    val textState = rememberSyncedTextFieldState(text) { text = it }
                    BasicTextField(
                        state = textState,
                        lineLimits = TextFieldLineLimits.SingleLine,
                        textStyle = ComposerTextStyle.copy(color = Color.White),
                        cursorBrush = SolidColor(top.yukonga.miuix.kmp.theme.MiuixTheme.colorScheme.primary),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                        onKeyboardAction = { send() },
                        modifier = Modifier.fillMaxWidth().focusRequester(requester).padding(16.dp),
                        decorator = { inner -> Box {
                            if (textState.text.isEmpty()) Text("发一条友善的弹幕", color = Color.White.copy(alpha = 0.45f), style = ComposerTextStyle)
                            inner()
                        } },
                    )
                }
            },
            toolbar = {
                Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    ComposerIconButton(kind = ComposerIcon.Emoji, tint = Color.White.copy(alpha = 0.75f), onClick = {
                        emoji = !emoji
                        if (emoji) keyboard?.hide()
                    })
                    Spacer(Modifier.weight(1f))
                    ComposerPublishButton("发送", text.isNotBlank(), ::send)
                }
            },
            onPickEmoji = { text += it }, status = {},
        )
    }
}

internal tailrec fun Context.findLiveActivity(): android.app.Activity? = when (this) {
    is android.app.Activity -> this
    is ContextWrapper -> baseContext.findLiveActivity()
    else -> null
}

private val likeBurstIcons = listOf("💗", "👍", "💖", "❤️", "🎉", "✨")

@Composable
private fun LiveInputActions(onLike: () -> Unit, onGifts: (() -> Unit)?, liked: Boolean) {
    // 每次点击都独立出一组彩色图标向上散开，连点时由最近一次点击驱动按钮回弹。
    val bursts = remember { mutableStateListOf<Int>() }
    var nextBurst by remember { mutableIntStateOf(0) }
    var taps by remember { mutableIntStateOf(0) }
    val haptics = rememberTeakHaptics()
    val scale = remember { Animatable(1f) }
    LaunchedEffect(taps) {
        if (taps == 0) return@LaunchedEffect
        scale.snapTo(0.82f)
        scale.animateTo(1.26f, tween(durationMillis = 90))
        scale.animateTo(
            1f,
            spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMediumLow),
        )
    }
    Box {
        Box(Modifier.size(44.dp).teakMediaControlMaterial(CircleShape, Color(0xAF35363F)).clip(CircleShape)
            .clickable {
                taps++
                repeat(2) {
                    nextBurst++
                    bursts.add(nextBurst)
                }
                while (bursts.size > 16) bursts.removeAt(0)
                haptics.like()
                onLike()
            }, contentAlignment = Alignment.Center) {
            AppGlyph(teakIcons.drawables.like(true), size = 23.dp,
                tint = if (liked) top.yukonga.miuix.kmp.theme.MiuixTheme.colorScheme.primary else Color.White, contentDescription = "点赞",
                modifier = Modifier.graphicsLayer { scaleX = scale.value; scaleY = scale.value })
        }
        bursts.forEach { id ->
            key(id) { LikeBurstParticle(id) { bursts.remove(id) } }
        }
    }
    if (onGifts != null) {
        Spacer(Modifier.width(6.dp))
        Box(Modifier.size(44.dp).background(Color(0xAF35363F), CircleShape).clip(CircleShape)
            .clickable(onClick = onGifts), contentAlignment = Alignment.Center) {
            AppGlyph(MiuixIcons.Symbol.Gift, Color.White, size = 27.dp, contentDescription = "礼物")
        }
    }
}

/** 两枚一组左右散开；越大越高、停留越久，保证连点时也有明显反馈。 */
@Composable
private fun BoxScope.LikeBurstParticle(id: Int, onFinished: () -> Unit) {
    val progress = remember { Animatable(0f) }
    val icon = likeBurstIcons[(id - 1) % likeBurstIcons.size]
    val direction = if (id % 2 == 1) -1f else 1f
    val drift = direction * (16 + (id * 7) % 18)
    val rise = 86 + (id * 11) % 34
    val rotation = -direction * (8 + (id * 5) % 12)
    val sizeSp = 22 + (id % 3) * 4
    val duration = 900 + (id % 3) * 80
    LaunchedEffect(Unit) {
        progress.animateTo(1f, tween(durationMillis = duration, easing = FastOutSlowInEasing))
        onFinished()
    }
    Text(
        text = icon,
        fontSize = sizeSp.sp,
        maxLines = 1,
        softWrap = false,
        modifier = Modifier.align(Alignment.Center).clearAndSetSemantics {}.graphicsLayer {
            val p = progress.value
            val pop = if (p < 0.16f) 0.45f + p / 0.16f * 0.85f else 1.3f - (p - 0.16f) / 0.84f * 0.25f
            translationX = drift.dp.toPx() * p
            translationY = -rise.dp.toPx() * p
            rotationZ = rotation * p
            scaleX = pop
            scaleY = pop
            alpha = when {
                p < 0.08f -> p / 0.08f
                p > 0.62f -> ((1f - p) / 0.38f).coerceIn(0f, 1f)
                else -> 1f
            }
        },
    )
}
