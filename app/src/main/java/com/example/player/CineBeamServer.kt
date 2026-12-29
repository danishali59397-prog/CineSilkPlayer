package com.example.player

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStream
import java.net.Inet4Address
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket

data class ByteRange(val start: Long, val end: Long)

object HttpRangeParser {
    fun parseRangeHeader(rangeHeader: String?, totalLength: Long): ByteRange? {
        if (rangeHeader.isNullOrBlank() || totalLength <= 0L) return null
        val trimmed = rangeHeader.trim()
        if (!trimmed.startsWith("bytes=", ignoreCase = true)) return null
        val spec = trimmed.substring(6).substringBefore(',').trim()
        val parts = spec.split('-', limit = 2)
        if (parts.size != 2) return null

        val startStr = parts[0].trim()
        val endStr = parts[1].trim()
        return try {
            val start: Long
            val end: Long
            if (startStr.isEmpty() && endStr.isNotEmpty()) {
                val suffix = endStr.toLong().coerceAtLeast(1L)
                start = (totalLength - suffix).coerceAtLeast(0L)
                end = totalLength - 1L
            } else {
                start = startStr.toLong().coerceAtLeast(0L)
                end = if (endStr.isEmpty()) totalLength - 1L else endStr.toLong().coerceAtMost(totalLength - 1L)
            }
            if (start > end || start >= totalLength) null else ByteRange(start, end)
        } catch (_: Throwable) {
            null
        }
    }
}

/**
 * Lightweight on-demand local Wi-Fi HTTP Range streaming server ("Beam to PC / TV").
 * Serves a sleek HTML5 cinema player at `/` and full Range-seekable video bytes at `/stream`.
 */
class CineBeamServer(private val context: Context) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var serverSocket: ServerSocket? = null
    private var acceptJob: Job? = null

    var activeUrl: String? = null
        private set

    fun start(mediaUri: Uri, title: String, mimeType: String): Result<String> = runCatching {
        stop()
        val socket = openPort(preferredPort = 8088)
        serverSocket = socket
        val ip = detectLocalWifiIp() ?: "127.0.0.1"
        val url = "http://$ip:${socket.localPort}"
        activeUrl = url

        acceptJob = scope.launch {
            while (isActive && !socket.isClosed) {
                val client = try {
                    socket.accept()
                } catch (_: Throwable) {
                    break
                }
                launch {
                    handleClient(client, mediaUri, title, mimeType.ifBlank { "video/mp4" })
                }
            }
        }
        url
    }

    fun stop() {
        acceptJob?.cancel()
        acceptJob = null
        try { serverSocket?.close() } catch (_: Throwable) {}
        serverSocket = null
        activeUrl = null
    }

    private fun openPort(preferredPort: Int): ServerSocket {
        return try {
            ServerSocket(preferredPort)
        } catch (_: Throwable) {
            ServerSocket(0)
        }
    }

    private fun handleClient(socket: Socket, mediaUri: Uri, title: String, mimeType: String) {
        try {
            socket.soTimeout = 30_000
            val reader = BufferedReader(InputStreamReader(socket.getInputStream()))
            val requestLine = reader.readLine() ?: return
            val tokens = requestLine.split(" ")
            val method = tokens.getOrElse(0) { "GET" }.uppercase()
            val path = tokens.getOrElse(1) { "/" }.substringBefore('?')

            val headers = mutableMapOf<String, String>()
            while (true) {
                val line = reader.readLine() ?: break
                if (line.isBlank()) break
                val sep = line.indexOf(':')
                if (sep > 0) {
                    headers[line.substring(0, sep).trim().lowercase()] = line.substring(sep + 1).trim()
                }
            }

            val out = socket.getOutputStream()
            when (path) {
                "/stream" -> serveStream(out, method, headers["range"], mediaUri, mimeType)
                else -> serveHtmlPage(out, title, mimeType)
            }
        } catch (_: Throwable) {
        } finally {
            try { socket.close() } catch (_: Throwable) {}
        }
    }

    private fun serveHtmlPage(out: OutputStream, title: String, mimeType: String) {
        val safeTitle = title.replace("<", "&lt;").replace(">", "&gt;")
        val isAudio = mimeType.startsWith("audio/")
        val mediaTag = if (isAudio) {
            "<audio controls autoplay playsinline src=\"/stream\"></audio>"
        } else {
            "<video controls autoplay playsinline src=\"/stream\"></video>"
        }
        val html = """
            <!doctype html>
            <html>
            <head>
              <meta charset="utf-8"/>
              <meta name="viewport" content="width=device-width,initial-scale=1"/>
              <title>$safeTitle — CineSilk Beam</title>
              <style>
                body{margin:0;background:#06080D;color:#F3F6FC;font-family:system-ui,sans-serif;display:flex;flex-direction:column;min-height:100vh;align-items:center;justify-content:center}
                header{padding:14px 20px;font-size:15px;color:#4CE6D2;letter-spacing:.04em}
                h1{margin:0 0 12px;font-size:18px;font-weight:600;padding:0 16px;text-align:center}
                video{width:min(94vw,1200px);max-height:78vh;border-radius:16px;background:#000;box-shadow:0 20px 60px rgba(76,230,210,.15)}
                audio{width:min(90vw,640px)}
              </style>
            </head>
            <body>
              <header>CINESILK BEAM • LOCAL WI-FI</header>
              <h1>$safeTitle</h1>
              $mediaTag
            </body>
            </html>
        """.trimIndent().toByteArray(Charsets.UTF_8)

        val header = buildString {
            append("HTTP/1.1 200 OK\r\n")
            append("Content-Type: text/html; charset=utf-8\r\n")
            append("Content-Length: ${html.size}\r\n")
            append("Connection: close\r\n\r\n")
        }.toByteArray(Charsets.US_ASCII)

        out.write(header)
        out.write(html)
        out.flush()
    }

    private fun serveStream(
        out: OutputStream,
        method: String,
        rangeHeader: String?,
        mediaUri: Uri,
        mimeType: String
    ) {
        val totalLen = try {
            context.contentResolver.openAssetFileDescriptor(mediaUri, "r")?.use { it.length } ?: -1L
        } catch (_: Throwable) {
            -1L
        }

        if (totalLen <= 0L) {
            val resp = "HTTP/1.1 404 Not Found\r\nContent-Length: 0\r\nConnection: close\r\n\r\n"
            out.write(resp.toByteArray(Charsets.US_ASCII))
            out.flush()
            return
        }

        val range = HttpRangeParser.parseRangeHeader(rangeHeader, totalLen)
        val start = range?.start ?: 0L
        val end = range?.end ?: (totalLen - 1L)
        val contentLen = (end - start + 1L).coerceAtLeast(0L)

        val header = buildString {
            if (range != null) {
                append("HTTP/1.1 206 Partial Content\r\n")
                append("Content-Range: bytes $start-$end/$totalLen\r\n")
            } else {
                append("HTTP/1.1 200 OK\r\n")
            }
            append("Content-Type: $mimeType\r\n")
            append("Accept-Ranges: bytes\r\n")
            append("Content-Length: $contentLen\r\n")
            append("Connection: close\r\n\r\n")
        }.toByteArray(Charsets.US_ASCII)

        out.write(header)
        out.flush()

        if (method == "HEAD") return

        context.contentResolver.openInputStream(mediaUri)?.use { input ->
            if (start > 0L) {
                var skipped = 0L
                while (skipped < start) {
                    val s = input.skip(start - skipped)
                    if (s <= 0L) {
                        if (input.read() < 0) return
                        skipped++
                    } else {
                        skipped += s
                    }
                }
            }
            val buf = ByteArray(64 * 1024)
            var remaining = contentLen
            while (remaining > 0L) {
                val toRead = minOf(buf.size.toLong(), remaining).toInt()
                val read = input.read(buf, 0, toRead)
                if (read <= 0) break
                out.write(buf, 0, read)
                remaining -= read
            }
            out.flush()
        }
    }

    private fun detectLocalWifiIp(): String? {
        return try {
            val interfaces = NetworkInterface.getNetworkInterfaces() ?: return null
            val candidates = mutableListOf<String>()
            for (iface in interfaces) {
                if (!iface.isUp || iface.isLoopback) continue
                for (addr in iface.inetAddresses) {
                    if (addr is Inet4Address && !addr.isLoopbackAddress) {
                        val ip = addr.hostAddress ?: continue
                        if (iface.name.contains("wlan", true)) return ip
                        candidates.add(ip)
                    }
                }
            }
            candidates.firstOrNull { it.startsWith("192.168.") || it.startsWith("10.") || it.startsWith("172.") }
                ?: candidates.firstOrNull()
        } catch (_: Throwable) {
            null
        }
    }
}
