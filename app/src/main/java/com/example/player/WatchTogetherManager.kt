package com.example.player

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.PrintWriter
import java.net.Inet4Address
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import kotlin.math.abs
import kotlin.random.Random

enum class WatchSyncAction {
    PLAY, PAUSE, SEEK, HEARTBEAT_POSITION
}

data class WatchSyncPacket(
    val action: WatchSyncAction,
    val roomCode: String,
    val positionMs: Long,
    val isPlaying: Boolean
)

data class WatchTogetherState(
    val active: Boolean = false,
    val isHost: Boolean = false,
    val hostIp: String = "",
    val port: Int = DEFAULT_PORT,
    val roomCode: String = "",
    val peerCount: Int = 1,
    val statusText: String = "Off"
) {
    val joinUrl: String get() = if (hostIp.isNotBlank()) "cinesilk://watch?ip=$hostIp&port=$port&code=$roomCode" else ""

    companion object {
        const val DEFAULT_PORT = 8989
        const val DRIFT_THRESHOLD_MS = 400L
    }
}

/**
 * Pure-Kotlin local Wi-Fi / Hotspot Watch Party sync engine using TCP sockets
 * and lightweight newline-delimited JSON packets (`PLAY`, `PAUSE`, `SEEK`, `HEARTBEAT_POSITION`).
 */
class WatchTogetherManager {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var serverSocket: ServerSocket? = null
    private var hostJob: Job? = null
    private var guestSocket: Socket? = null
    private var guestJob: Job? = null
    private var heartbeatJob: Job? = null

    private val clientWriters = mutableListOf<PrintWriter>()
    private var suppressOutgoingUntilMs: Long = 0L

    private val _state = MutableStateFlow(WatchTogetherState())
    val state: StateFlow<WatchTogetherState> = _state.asStateFlow()

    private val _incomingPackets = MutableSharedFlow<WatchSyncPacket>(extraBufferCapacity = 16)
    val incomingPackets: SharedFlow<WatchSyncPacket> = _incomingPackets.asSharedFlow()

    fun shouldApplyDriftCorrection(localPosMs: Long, remotePosMs: Long): Boolean {
        return abs(localPosMs - remotePosMs) > WatchTogetherState.DRIFT_THRESHOLD_MS
    }

    fun startHost(positionProvider: () -> Pair<Long, Boolean>): Result<WatchTogetherState> = runCatching {
        stop()
        val ip = detectLocalWifiIp() ?: "127.0.0.1"
        val code = Random.nextInt(1000, 9999).toString()
        val socket = try {
            ServerSocket(WatchTogetherState.DEFAULT_PORT)
        } catch (_: Throwable) {
            ServerSocket(0)
        }
        serverSocket = socket

        val hostState = WatchTogetherState(
            active = true,
            isHost = true,
            hostIp = ip,
            port = socket.localPort,
            roomCode = code,
            peerCount = 1,
            statusText = "Hosting • $code"
        )
        _state.value = hostState

        hostJob = scope.launch {
            while (isActive && !socket.isClosed) {
                val client = try {
                    socket.accept()
                } catch (_: Throwable) {
                    break
                }
                launch { handleHostClient(client, code) }
            }
        }

        heartbeatJob = scope.launch {
            while (isActive && _state.value.active && _state.value.isHost) {
                delay(1500L)
                val (pos, playing) = positionProvider()
                broadcastPacket(
                    WatchSyncPacket(WatchSyncAction.HEARTBEAT_POSITION, code, pos, playing)
                )
            }
        }
        hostState
    }

    fun joinParty(hostIp: String, port: Int, roomCode: String): Result<Unit> = runCatching {
        stop()
        val cleanIp = hostIp.trim()
        val cleanCode = roomCode.trim()
        require(cleanIp.isNotBlank()) { "Enter host IP address." }
        require(cleanCode.length == 4) { "Enter 4-digit room code." }

        _state.value = WatchTogetherState(
            active = true,
            isHost = false,
            hostIp = cleanIp,
            port = port,
            roomCode = cleanCode,
            peerCount = 1,
            statusText = "Connecting…"
        )

        guestJob = scope.launch {
            try {
                val socket = Socket()
                socket.connect(InetSocketAddress(cleanIp, port), 6000)
                guestSocket = socket
                val writer = PrintWriter(socket.getOutputStream(), true)
                val reader = BufferedReader(InputStreamReader(socket.getInputStream()))
                // Handshake
                writer.println(encodePacket(WatchSyncPacket(WatchSyncAction.HEARTBEAT_POSITION, cleanCode, 0L, false)))
                _state.value = _state.value.copy(peerCount = 2, statusText = "Synced • 2 Watching")

                while (isActive && !socket.isClosed) {
                    val line = reader.readLine() ?: break
                    val pkt = decodePacket(line) ?: continue
                    if (pkt.roomCode == cleanCode) {
                        suppressOutgoingUntilMs = System.currentTimeMillis() + 350L
                        _incomingPackets.tryEmit(pkt)
                    }
                }
            } catch (_: Throwable) {
                _state.value = _state.value.copy(statusText = "Disconnected", active = false)
            } finally {
                stop()
            }
        }
    }

    fun sendLocalAction(action: WatchSyncAction, positionMs: Long, isPlaying: Boolean) {
        val st = _state.value
        if (!st.active) return
        if (System.currentTimeMillis() < suppressOutgoingUntilMs) return
        val pkt = WatchSyncPacket(action, st.roomCode, positionMs, isPlaying)
        broadcastPacket(pkt)
    }

    private fun broadcastPacket(pkt: WatchSyncPacket) {
        val encoded = encodePacket(pkt)
        scope.launch {
            if (_state.value.isHost) {
                synchronized(clientWriters) {
                    val dead = mutableListOf<PrintWriter>()
                    clientWriters.forEach { w ->
                        try {
                            w.println(encoded)
                            if (w.checkError()) dead.add(w)
                        } catch (_: Throwable) {
                            dead.add(w)
                        }
                    }
                    clientWriters.removeAll(dead)
                    val total = 1 + clientWriters.size
                    _state.value = _state.value.copy(
                        peerCount = total,
                        statusText = if (total > 1) "Synced • $total Watching" else "Waiting • ${_state.value.roomCode}"
                    )
                }
            } else {
                try {
                    guestSocket?.getOutputStream()?.let { out ->
                        PrintWriter(out, true).println(encoded)
                    }
                } catch (_: Throwable) {
                }
            }
        }
    }

    private fun handleHostClient(client: Socket, expectedCode: String) {
        var writer: PrintWriter? = null
        try {
            val reader = BufferedReader(InputStreamReader(client.getInputStream()))
            val out = PrintWriter(client.getOutputStream(), true)
            writer = out
            val firstLine = reader.readLine() ?: return
            val hello = decodePacket(firstLine)
            if (hello == null || hello.roomCode != expectedCode) return

            synchronized(clientWriters) {
                clientWriters.add(out)
                val total = 1 + clientWriters.size
                _state.value = _state.value.copy(peerCount = total, statusText = "Synced • $total Watching")
            }

            while (scope.isActive && !client.isClosed) {
                val line = reader.readLine() ?: break
                val pkt = decodePacket(line) ?: continue
                if (pkt.roomCode != expectedCode) continue
                suppressOutgoingUntilMs = System.currentTimeMillis() + 350L
                _incomingPackets.tryEmit(pkt)
                // Relay to any other guests
                synchronized(clientWriters) {
                    val raw = encodePacket(pkt)
                    clientWriters.filter { it !== out }.forEach { other ->
                        try { other.println(raw) } catch (_: Throwable) {}
                    }
                }
            }
        } catch (_: Throwable) {
        } finally {
            writer?.let { w ->
                synchronized(clientWriters) {
                    clientWriters.remove(w)
                    val total = 1 + clientWriters.size
                    if (_state.value.active) {
                        _state.value = _state.value.copy(
                            peerCount = total,
                            statusText = if (total > 1) "Synced • $total Watching" else "Waiting • $expectedCode"
                        )
                    }
                }
            }
            try { client.close() } catch (_: Throwable) {}
        }
    }

    fun stop() {
        heartbeatJob?.cancel()
        heartbeatJob = null
        hostJob?.cancel()
        hostJob = null
        guestJob?.cancel()
        guestJob = null
        synchronized(clientWriters) { clientWriters.clear() }
        try { serverSocket?.close() } catch (_: Throwable) {}
        serverSocket = null
        try { guestSocket?.close() } catch (_: Throwable) {}
        guestSocket = null
        _state.value = WatchTogetherState()
    }

    private fun encodePacket(pkt: WatchSyncPacket): String {
        return JSONObject().apply {
            put("a", pkt.action.name)
            put("c", pkt.roomCode)
            put("p", pkt.positionMs)
            put("pl", pkt.isPlaying)
        }.toString()
    }

    private fun decodePacket(raw: String): WatchSyncPacket? {
        return try {
            val obj = JSONObject(raw)
            val action = WatchSyncAction.valueOf(obj.getString("a"))
            WatchSyncPacket(
                action = action,
                roomCode = obj.optString("c", ""),
                positionMs = obj.optLong("p", 0L),
                isPlaying = obj.optBoolean("pl", false)
            )
        } catch (_: Throwable) {
            null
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
