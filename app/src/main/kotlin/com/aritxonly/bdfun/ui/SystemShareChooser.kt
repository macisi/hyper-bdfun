package com.aritxonly.bdfun.ui

import android.content.BroadcastReceiver
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.drawable.Icon
import android.os.Build
import android.service.chooser.ChooserAction
import androidx.annotation.RequiresApi
import com.aritxonly.bdfun.R
import com.aritxonly.bdfun.core.domain.parseShareTargets

internal const val ACTION_SHARE_CHOOSER_COPY = "com.aritxonly.bdfun.action.SHARE_CHOOSER_COPY"
internal const val EXTRA_SHARE_COPY_TEXT = "extra_share_copy_text"
internal const val EXTRA_SHARE_TOAST_MESSAGE = "extra_share_toast_message"

class ShareChooserActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context?, intent: Intent?) {
        if (context == null || intent?.action != ACTION_SHARE_CHOOSER_COPY) return
        val copyText = intent.getStringExtra(EXTRA_SHARE_COPY_TEXT).orEmpty()
        if (copyText.isBlank()) return
        val toastMessage = intent.getStringExtra(EXTRA_SHARE_TOAST_MESSAGE).orEmpty()
        context.getSystemService(ClipboardManager::class.java)
            ?.setPrimaryClip(ClipData.newPlainText("bdfun-share", copyText))
        context.showToast(toastMessage.ifBlank { "已复制" })
    }
}

internal fun buildSystemShareChooserIntent(context: Context, text: String): Intent {
    val send = Intent(Intent.ACTION_SEND)
        .setType("text/plain")
        .putExtra(Intent.EXTRA_TEXT, text)
    val chooser = Intent.createChooser(send, "分享")
        .addFlags(Intent.FLAG_ACTIVITY_NO_USER_ACTION)
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
        ShareChooserApi34.attachCustomActions(context, chooser, text)
    }
    return chooser
}

@RequiresApi(34)
private object ShareChooserApi34 {
    fun attachCustomActions(context: Context, chooser: Intent, text: String) {
        val targets = parseShareTargets(text)
        val actions = buildList {
            if (targets.url != null) {
                add(
                    createAction(
                        context = context,
                        requestCode = 5101,
                        iconRes = R.drawable.ic_share_copy_link,
                        label = "仅复制链接",
                        copyText = targets.url!!,
                        toastMessage = "已复制链接",
                    ),
                )
            }
            if (targets.bvid != null) {
                add(
                    createAction(
                        context = context,
                        requestCode = 5102,
                        iconRes = R.drawable.ic_share_copy_code,
                        label = "复制 BV 号",
                        copyText = targets.bvid!!,
                        toastMessage = "已复制 ${targets.bvid}",
                    ),
                )
            }
            if (isEmpty() && text.isNotBlank()) {
                add(
                    createAction(
                        context = context,
                        requestCode = 5103,
                        iconRes = R.drawable.ic_share_copy_code,
                        label = "复制文案",
                        copyText = text,
                        toastMessage = "已复制",
                    ),
                )
            }
        }
        if (actions.isNotEmpty()) {
            chooser.putExtra(Intent.EXTRA_CHOOSER_CUSTOM_ACTIONS, actions.toTypedArray())
        }
    }

    private fun createAction(
        context: Context,
        requestCode: Int,
        iconRes: Int,
        label: String,
        copyText: String,
        toastMessage: String,
    ): ChooserAction {
        val intent = Intent(context, ShareChooserActionReceiver::class.java).apply {
            action = ACTION_SHARE_CHOOSER_COPY
            putExtra(EXTRA_SHARE_COPY_TEXT, copyText)
            putExtra(EXTRA_SHARE_TOAST_MESSAGE, toastMessage)
        }
        val pending = android.app.PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            android.app.PendingIntent.FLAG_UPDATE_CURRENT or android.app.PendingIntent.FLAG_IMMUTABLE,
        )
        return ChooserAction.Builder(Icon.createWithResource(context, iconRes), label, pending).build()
    }
}
