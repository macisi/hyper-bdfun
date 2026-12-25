package com.aritxonly.bdfun.infra.storage.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.core.content.FileProvider
import java.io.File

sealed interface UpdateInstallResult {
    data object Launched : UpdateInstallResult
    data class NeedsPermission(val settingsIntent: Intent) : UpdateInstallResult
    data class Failed(val message: String) : UpdateInstallResult
}

object UpdateApkInstaller {
    fun install(context: Context, filePath: String): UpdateInstallResult {
        val file = File(filePath)
        if (!file.exists() || !file.isFile) {
            return UpdateInstallResult.Failed("安装包文件不存在，请重新下载")
        }
        if (!context.packageManager.canRequestPackageInstalls()) {
            val settingsIntent = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}"),
            )
            return UpdateInstallResult.NeedsPermission(settingsIntent)
        }
        return try {
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            UpdateInstallResult.Launched
        } catch (e: Exception) {
            UpdateInstallResult.Failed("无法拉起系统安装器：${e.message ?: "未知错误"}")
        }
    }
}
