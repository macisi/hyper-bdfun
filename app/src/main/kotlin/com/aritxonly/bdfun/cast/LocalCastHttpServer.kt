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
import java.io.InputStreamReader
import java.net.Inet4Address
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.net.URLEncoder
import java.security.SecureRandom
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

/**
 * 零依赖局域网 HTTP Range 流服务器：把本地 content:// 或 file:// 视频按字节偏移
 * 流式暴露给 DLNA 渲染器，支持 HEAD 与 206 Partial Content（拖动进度条）。
 */
internal class LocalCastHttpServer(context: Context) {
    private val appContext = context.applicationContext
    private var serverSocket: ServerSocket? = null
    private var executor: ExecutorService? = null
    @Volatile private var running = false
    @Volatile private var activeToken = ""
    @Volatile private var activeUri: Uri? = null
    @Volatile private var activeName = "video.mp4"

    fun start(uri: Uri, displayName: String?): String? {
        stop()
        val ip = findLanIpv4Address() ?: return null
        val server = runCatching {
            ServerSocket(0).apply { reuseAddress = true }
        }.getOrNull() ?: return null
        val token = randomToken()
        val safeName = displayName?.trim()?.takeIf { it.isNotEmpty() } ?: "video.mp4"
        val pool = Executors.newCachedThreadPool()
        activeToken = token
        activeUri = uri
        activeName = safeName
        serverSocket = server
        executor = pool
        running = true
        pool.execute { acceptLoop(server) }
        val encoded = URLEncoder.encode(safeName, "UTF-8").replace("+", "%20")
        return "http://$ip:${server.localPort}/$token/$encoded"
    }

    fun stop() {
        running = false
        activeUri = null
        activeToken = ""
        val socket = serverSocket
        serverSocket = null
        runCatching { socket?.close() }
        val pool = executor
        executor = null
        runCatching { pool?.shutdownNow() }
    }

    private fun acceptLoop(server: ServerSocket) {
        while (running) {
            val client = runCatching { server.accept() }.getOrNull() ?: break
            val pool = executor ?: run { runCatching { client.close() }; break }
            pool.execute { handleClient(client) }
        }
    }

    private fun handleClient(client: Socket) {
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
                val mime = resolveVideoMimeType(activeName)
                val status = if (range != null) "206 Partial Content" else "200 OK"
                val headers = buildString {
                    append("HTTP/1.1 $status\r\n")
                    append("Content-Type: $mime\r\n")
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

    private fun openDescriptor(uri: Uri): ParcelFileDescriptor? = runCatching {
        if (uri.scheme.equals("file", ignoreCase = true)) {
            val path = uri.path ?: return null
            ParcelFileDescriptor.open(File(path), ParcelFileDescriptor.MODE_READ_ONLY)
        } else {
            appContext.contentResolver.openAssetFileDescriptor(uri, "r")?.parcelFileDescriptor
        }
    }.getOrNull()

    private fun writeStatus(output: BufferedOutputStream, status: String) {
        output.write("HTTP/1.1 $status\r\nContent-Length: 0\r\nConnection: close\r\n\r\n".toByteArray())
        output.flush()
    }

    private fun randomToken(): String {
        val bytes = ByteArray(8)
        SecureRandom().nextBytes(bytes)
        return bytes.joinToString("") { "%02x".format(it) }
    }

    private fun findLanIpv4Address(): String? = runCatching {
        val interfaces = NetworkInterface.getNetworkInterfaces()?.toList().orEmpty()
            .sortedByDescending { it.name.startsWith("wlan", ignoreCase = true) }
        interfaces.firstNotNullOfOrNull { net ->
            if (!net.isUp || net.isLoopback) return@firstNotNullOfOrNull null
            net.inetAddresses.toList()
                .firstOrNull { addr -> addr is Inet4Address && !addr.isLoopbackAddress && addr.isSiteLocalAddress }
                ?.hostAddress
        }
    }.getOrNull()
}
