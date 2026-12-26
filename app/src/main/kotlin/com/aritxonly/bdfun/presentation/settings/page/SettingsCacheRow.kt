package com.aritxonly.bdfun.ui

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import coil3.SingletonImageLoader
import com.aritxonly.bdfun.core.model.settings.Setting
import com.aritxonly.teakui.settings.TeakSettingsActionRow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

@Composable
internal fun SettingsCacheRow(entry: Setting, runtime: SettingsPageRuntime) {
    val context = LocalContext.current.applicationContext
    val scope = rememberCoroutineScope()
    var sizeBytes by remember { mutableLongStateOf(-1L) }
    var clearing by remember { mutableStateOf(false) }

    LaunchedEffect(context) {
        sizeBytes = withContext(Dispatchers.IO) { computeDirectorySize(context.cacheDir) }
    }

    val trailing = when {
        clearing -> "清理中…"
        sizeBytes < 0L -> "计算中…"
        else -> formatCacheSize(sizeBytes)
    }

    TeakSettingsActionRow(
        title = entry.title,
        trailing = trailing,
        onClick = {
            if (clearing) return@TeakSettingsActionRow
            clearing = true
            scope.launch {
                val freed = withContext(Dispatchers.IO) {
                    val before = computeDirectorySize(context.cacheDir)
                    clearAppCaches(context)
                    val after = computeDirectorySize(context.cacheDir)
                    sizeBytes = after
                    (before - after).coerceAtLeast(0L)
                }
                clearing = false
                runtime.navigation.onNotify("已清除缓存（释放 ${formatCacheSize(freed)}）")
            }
        },
    )
}

private fun clearAppCaches(context: Context) {
    runCatching {
        val loader = SingletonImageLoader.get(context)
        loader.memoryCache?.clear()
        loader.diskCache?.clear()
    }
    runCatching { PhotoThumbCache.trim(0) }
    context.cacheDir.listFiles()?.forEach { child ->
        runCatching { child.deleteRecursively() }
    }
}

private fun computeDirectorySize(root: File?): Long {
    if (root == null || !root.exists()) return 0L
    var total = 0L
    root.walkTopDown().forEach { file ->
        if (file.isFile) total += file.length()
    }
    return total
}
