package com.aritxonly.bdfun.cast

import android.content.Context
import android.net.Uri
import android.os.ParcelFileDescriptor
import com.aritxonly.bdfun.core.domain.parseHttpRangeHeader
import com.aritxonly.bdfun.core.domain.resolveVideoMimeType
import java.io.BufferedOutputStream
import java.io.BufferedReader
import java.io.File
import java.io.FileInputStream
import java.io.FileNotFoundException
import java.io.IOException
import java.io.InputStreamReader
import java.net.Inet4Address
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketException
import java.net.URLEncoder
import java.security.SecureRandom
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * 零依赖局域网 HTTP Range 流服务器：把本地 content:// 或 file:// 视频按字节偏移
 * 流式暴露给 DLNA 渲染器，支持 HEAD 与 206 Partial Content（拖动进度条）。
 */
internal class LocalCastHttpServer(context: Context) {
    private val appContext = context.applicationContext
    private var serverSocket: ServerSocket? = null
    private var serverScope: CoroutineScope? = null
    @Volatile private var running = false
    @Volatile private var activeToken = ""
    @Volatile private var activeUri: Uri? = null
    @Volatile private var activeName = "video.mp4"
    @Volatile private var activeUrl: String? = null

    fun currentUrlFor(uri: Uri): String? =
        if (running && activeUri == uri) activeUrl else null

    fun start(uri: Uri, displayName: String?): String? {
        currentUrlFor(uri)?.let { return it }
        stop()
        val ip = findLanIpv4Address() ?: return null
        val server = try {
            ServerSocket(0).apply { reuseAddress = true }
        } catch (_: IOException) {
            return null
        } catch (_: SecurityException) {
            return null
        }
        val token = randomToken()
        val safeName = displayName?.trim()?.takeIf { it.isNotEmpty() } ?: "video.mp4"
        val encoded = URLEncoder.encode(safeName, "UTF-8").replace("+", "%20")
        val url = "http://$ip:${server.localPort}/$token/$encoded"
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        activeToken = token
        activeUri = uri
        activeName = safeName
        activeUrl = url
        serverSocket = server
        serverScope = scope
        running = true
        scope.launch { acceptLoop(server, scope) }
        return url
    }

    fun stop() {
        running = false
        activeUri = null
        activeToken = ""
        activeUrl = null
        val socket = serverSocket
        serverSocket = null
        if (socket != null) {
            try { socket.close() } catch (_: IOException) {}
        }
        val scope = serverScope
        serverScope = null
        scope?.cancel()
    }

    private fun acceptLoop(server: ServerSocket, scope: CoroutineScope) {
        while (running && scope.isActive) {
            val client = try { server.accept() } catch (_: IOException) { break }
            scope.launch { handleClient(client) }
        }
    }

    private fun handleClient(client: Socket) {
        try {
            client.use { socket ->
                socket.soTimeout = 15_000
                val reader = BufferedReader(InputStreamReader(socket.getInputStream()))
                val requestLine = reader.readLine() ?: return
                val parts = requestLine.split(' ')
                if (parts.size < 2) return
                val method = parts[0].uppercase()
                val path = parts[1].substringBefore('?')
                var rangeHeader: String? = null
                while (true) {
                    val line = reader.readLine() ?: break
                    if (line.isEmpty()) break
                    if (line.startsWith("Range:", ignoreCase = true)) {
                        rangeHeader = line.substringAfter(':').trim()
                    }
                }
                val output = BufferedOutputStream(socket.getOutputStream())
                val uri = activeUri
                if (uri == null || !path.startsWith("/$activeToken/")) {
                    writeStatus(output, "404 Not Found")
                    return
                }
                if (method != "GET" && method != "HEAD") {
                    writeStatus(output, "405 Method Not Allowed")
                    return
                }
                streamUri(uri, method == "HEAD", rangeHeader, output)
            }
        } catch (_: IOException) {
            // 对端中断或超时属于正常流控现象，直接关闭连接。
        }
    }

    private fun streamUri(uri: Uri, headOnly: Boolean, rangeHeader: String?, output: BufferedOutputStream) {
        val descriptor = openDescriptor(uri) ?: run { writeStatus(output, "404 Not Found"); return }
        descriptor.use { fd ->
            FileInputStream(fd.fileDescriptor).use { input ->
                val channel = input.channel
                val totalLength = channel.size()
                if (totalLength <= 0L) { writeStatus(output, "404 Not Found"); return }
                val range = if (rangeHeader != null) {
                    parseHttpRangeHeader(rangeHeader, totalLength) ?: run {
                        output.write("HTTP/1.1 416 Range Not Satisfiable\r\nContent-Range: bytes */$totalLength\r\nConnection: close\r\n\r\n".toByteArray())
                        output.flush()
                        return
                    }
                } else null
                val start = range?.first ?: 0L
                val end = range?.last ?: (totalLength - 1L)
                val length = end - start + 1L
                val headers = buildString {
                    append("HTTP/1.1 ${if (range != null) "206 Partial Content" else "200 OK"}\r\n")
                    append("Content-Type: ${resolveVideoMimeType(activeName)}\r\n")
                    append("Accept-Ranges: bytes\r\n")
                    append("Content-Length: $length\r\n")
                    if (range != null) append("Content-Range: bytes $start-$end/$totalLength\r\n")
                    append("Connection: close\r\n\r\n")
                }
                output.write(headers.toByteArray())
                if (headOnly) { output.flush(); return }
                channel.position(start)
                copyBytes(input, length, output)
                output.flush()
            }
        }
    }

    private fun copyBytes(input: FileInputStream, length: Long, output: BufferedOutputStream) {
        val buffer = ByteArray(64 * 1024)
        var remaining = length
        while (remaining > 0L && running) {
            val read = input.read(buffer, 0, minOf(buffer.size.toLong(), remaining).toInt())
            if (read <= 0) break
            output.write(buffer, 0, read)
            remaining -= read
        }
    }

    private fun openDescriptor(uri: Uri): ParcelFileDescriptor? = try {
        if (uri.scheme.equals("file", ignoreCase = true)) {
            uri.path?.let { ParcelFileDescriptor.open(File(it), ParcelFileDescriptor.MODE_READ_ONLY) }
        } else {
            appContext.contentResolver.openAssetFileDescriptor(uri, "r")?.parcelFileDescriptor
        }
    } catch (_: FileNotFoundException) {
        null
    } catch (_: SecurityException) {
        null
    }

    private fun writeStatus(output: BufferedOutputStream, status: String) {
        output.write("HTTP/1.1 $status\r\nContent-Length: 0\r\nConnection: close\r\n\r\n".toByteArray())
        output.flush()
    }

    private fun randomToken(): String {
        val bytes = ByteArray(8)
        SecureRandom().nextBytes(bytes)
        return bytes.joinToString("") { "%02x".format(it) }
    }

    private fun findLanIpv4Address(): String? = try {
        val interfaces = NetworkInterface.getNetworkInterfaces()?.toList().orEmpty()
            .sortedByDescending { it.name.startsWith("wlan", ignoreCase = true) }
        interfaces.firstNotNullOfOrNull { net ->
            if (!net.isUp || net.isLoopback) return@firstNotNullOfOrNull null
            net.inetAddresses.toList()
                .firstOrNull { addr -> addr is Inet4Address && !addr.isLoopbackAddress && addr.isSiteLocalAddress }
                ?.hostAddress
        }
    } catch (_: SocketException) {
        null
    }
}
