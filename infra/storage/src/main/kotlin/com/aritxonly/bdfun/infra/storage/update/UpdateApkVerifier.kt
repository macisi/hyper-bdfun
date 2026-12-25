package com.aritxonly.bdfun.infra.storage.update

import com.aritxonly.bdfun.core.domain.update.UpdateMirrorPolicy
import java.io.File
import java.security.MessageDigest

internal sealed interface ApkVerificationResult {
    data class Valid(val verifiedSha256: Boolean) : ApkVerificationResult
    data class Invalid(val reason: String) : ApkVerificationResult
}

internal object UpdateApkVerifier {
    private val ZIP_MAGIC = byteArrayOf(0x50, 0x4B, 0x03, 0x04)

    fun verify(file: File, expectedSha256: String?, expectedSize: Long?): ApkVerificationResult {
        if (!file.exists() || !file.isFile) return ApkVerificationResult.Invalid("安装包不存在")
        val length = file.length()
        if (length < 4L) return ApkVerificationResult.Invalid("安装包不完整")
        if (expectedSize != null && expectedSize > 0L && length != expectedSize) {
            return ApkVerificationResult.Invalid("安装包大小不匹配")
        }
        if (!hasZipHeader(file)) {
            return ApkVerificationResult.Invalid("下载内容不是有效 APK（可能被镜像页拦截）")
        }
        val normalizedExpected = UpdateMirrorPolicy.normalizeSha256(expectedSha256)
            ?: return ApkVerificationResult.Valid(verifiedSha256 = false)
        val actual = sha256Hex(file)
        if (actual != normalizedExpected) {
            return ApkVerificationResult.Invalid("SHA-256 校验失败，已拦截异常安装包")
        }
        return ApkVerificationResult.Valid(verifiedSha256 = true)
    }

    fun sha256Hex(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().buffered().use { input ->
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val read = input.read(buffer)
                if (read <= 0) break
                digest.update(buffer, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    fun cleanupStaleFiles(dir: File, keepFileName: String? = null) {
        dir.listFiles()?.forEach { child ->
            if (child.isFile && child.name != keepFileName) {
                child.delete()
            }
        }
    }

    private fun hasZipHeader(file: File): Boolean {
        val header = ByteArray(4)
        val read = file.inputStream().use { it.read(header) }
        return read == 4 && header.contentEquals(ZIP_MAGIC)
    }
}
