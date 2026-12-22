package com.maya.sentinel.data

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okio.ByteString
import okio.ByteString.Companion.toByteString
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.nio.charset.StandardCharsets
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import kotlin.random.Random

internal object MayaMqttCodec {
    fun buildCommandJson(cmd: String, valStr: String): String {
        return JSONObject().apply {
            put("cmd", cmd)
            put("val", valStr)
        }.toString()
    }

    fun encodeConnectPacket(clientId: String, keepAliveSec: Int): ByteArray {
        val varAndPayload = ByteArrayOutputStream()
        writeUtf8String(varAndPayload, "MQTT")
        varAndPayload.write(4) // Protocol Level 3.1.1
        varAndPayload.write(0x02) // Clean session
        varAndPayload.write((keepAliveSec shr 8) and 0xFF)
        varAndPayload.write(keepAliveSec and 0xFF)
        writeUtf8String(varAndPayload, clientId)

        val body = varAndPayload.toByteArray()
        val out = ByteArrayOutputStream()
        out.write(0x10)
        writeRemainingLength(out, body.size)
        out.write(body)
        return out.toByteArray()
    }

    fun encodeSubscribePacket(packetId: Int, topic: String): ByteArray {
        val varAndPayload = ByteArrayOutputStream()
        varAndPayload.write((packetId shr 8) and 0xFF)
        varAndPayload.write(packetId and 0xFF)
        writeUtf8String(varAndPayload, topic)
        varAndPayload.write(0x00) // QoS 0

        val body = varAndPayload.toByteArray()
        val out = ByteArrayOutputStream()
        out.write(0x82)
        writeRemainingLength(out, body.size)
        out.write(body)
        return out.toByteArray()
    }

    fun encodePublishPacket(topic: String, payload: String): ByteArray {
        val payloadBytes = payload.toByteArray(StandardCharsets.UTF_8)
        val varAndPayload = ByteArrayOutputStream()
        writeUtf8String(varAndPayload, topic)
        varAndPayload.write(payloadBytes)

        val body = varAndPayload.toByteArray()
        val out = ByteArrayOutputStream()
        out.write(0x30) // PUBLISH QoS 0
        writeRemainingLength(out, body.size)
        out.write(body)
        return out.toByteArray()
    }

    fun decodeRemainingLength(data: ByteArray, startIdx: Int): Pair<Int, Int> {
        var multiplier = 1
        var value = 0
        var idx = startIdx
        var count = 0
        while (idx < data.size && count < 4) {
            val encodedByte = data[idx].toInt() and 0xFF
            value += (encodedByte and 127) * multiplier
            count++
            idx++
            if ((encodedByte and 128) == 0) {
                return value to count
            }
            multiplier *= 128
        }
        return -1 to 0
    }

    fun extractPublishPayloads(data: ByteArray): List<String> {
        val payloads = mutableListOf<String>()
        var offset = 0
        while (offset < data.size) {
            val header = data[offset].toInt() and 0xFF
            val packetType = (header shr 4) and 0x0F
            val (remLen, lenBytes) = decodeRemainingLength(data, offset + 1)
            if (remLen < 0) break
            val payloadStart = offset + 1 + lenBytes
            val packetEnd = payloadStart + remLen
            if (packetEnd > data.size) break

            if (packetType == 3 && remLen >= 2) {
                val qos = (header shr 1) and 0x03
                val topicLen = ((data[payloadStart].toInt() and 0xFF) shl 8) or
                    (data[payloadStart + 1].toInt() and 0xFF)
                var msgStart = payloadStart + 2 + topicLen
                if (qos > 0) msgStart += 2
                if (msgStart in payloadStart..packetEnd) {
                    payloads += String(data, msgStart, packetEnd - msgStart, StandardCharsets.UTF_8)
                }
            }
            offset = packetEnd
        }
        return payloads
    }

    private fun writeUtf8String(out: ByteArrayOutputStream, text: String) {
        val bytes = text.toByteArray(StandardCharsets.UTF_8)
        out.write((bytes.size shr 8) and 0xFF)
        out.write(bytes.size and 0xFF)
        out.write(bytes)
    }

    private fun writeRemainingLength(out: ByteArrayOutputStream, length: Int) {
        var x = length
        do {
            var encodedByte = x % 128
            x /= 128
            if (x > 0) encodedByte = encodedByte or 128
            out.write(encodedByte)
        } while (x > 0)
    }
}

/**
 * Pure-Kotlin MQTT 3.1.1 over OkHttp Secure WebSocket (wss://broker.emqx.io:8084/mqtt).
 * Lifecycle-aware with exponential backoff and atomic packet ID tracking.
 */
class MayaMqttClient(
    private val scope: CoroutineScope,
    private val onTelemetryJson: (String) -> Unit,
    private val onConnectionChanged: (Boolean) -> Unit
) {
    private val wsClient = OkHttpClient.Builder()
        .connectTimeout(6, TimeUnit.SECONDS)
        .readTimeout(0, TimeUnit.MILLISECONDS)
        .pingInterval(25, TimeUnit.SECONDS)
        .build()

    @Volatile
    private var webSocket: WebSocket? = null

    @Volatile
    private var connected: Boolean = false

    @Volatile
    private var activeCloudId: String = MayaPreferences.DEFAULT_CLOUD_ID

    @Volatile
    private var shouldRun: Boolean = false

    @Volatile
    private var isForeground: Boolean = true

    private var heartbeatJob: Job? = null
    private var reconnectJob: Job? = null
    private val socketLock = Any()
    private val packetIdCounter = AtomicInteger(1)
    private val backoffScheduleMs = longArrayOf(3000L, 6000L, 12000L, 20000L, 30000L)
    private var backoffIndex = 0

    fun isConnected(): Boolean = connected

    fun connect(cloudId: String) {
        activeCloudId = cloudId
        shouldRun = true
        backoffIndex = 0
        if (isForeground) {
            openSocket()
        }
    }

    fun disconnect() {
        shouldRun = false
        closeSocketOnly()
    }

    fun setForeground(foreground: Boolean) {
        if (isForeground == foreground) return
        isForeground = foreground
        if (!foreground) {
            closeSocketOnly()
        } else if (shouldRun && !connected) {
            backoffIndex = 0
            openSocket()
        }
    }

    fun reconnectNow() {
        backoffIndex = 0
        if (shouldRun && isForeground && !connected) {
            openSocket()
        }
    }

    fun publishCommand(cmd: String, valStr: String): Boolean {
        val ws = webSocket ?: return false
        if (!connected) return false
        val json = MayaMqttCodec.buildCommandJson(cmd, valStr)
        val packet = MayaMqttCodec.encodePublishPacket("maya/$activeCloudId/cmd", json)
        return ws.send(packet.toByteString())
    }

    private fun closeSocketOnly() {
        connected = false
        heartbeatJob?.cancel()
        reconnectJob?.cancel()
        val old = synchronized(socketLock) {
            val prev = webSocket
            webSocket = null
            prev
        }
        old?.close(1000, "Client closing")
        onConnectionChanged(false)
    }

    private fun openSocket() {
        reconnectJob?.cancel()
        heartbeatJob?.cancel()
        val prev = synchronized(socketLock) {
            val p = webSocket
            webSocket = null
            p
        }
        prev?.cancel()
        connected = false

        val request = Request.Builder()
            .url("wss://broker.emqx.io:8084/mqtt")
            .header("Sec-WebSocket-Protocol", "mqtt")
            .build()

        val listener = object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                if (synchronized(socketLock) { webSocket !== this@MayaMqttClient.webSocket }) return
                val clientId = "maya-android-${Random.nextInt(10000, 99999)}"
                webSocket.send(MayaMqttCodec.encodeConnectPacket(clientId, keepAliveSec = 30).toByteString())
            }

            override fun onMessage(webSocket: WebSocket, bytes: ByteString) {
                if (synchronized(socketLock) { webSocket !== this@MayaMqttClient.webSocket }) return
                handleIncomingBytes(webSocket, bytes.toByteArray())
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                if (synchronized(socketLock) { webSocket !== this@MayaMqttClient.webSocket }) return
                handleDisconnect()
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                if (synchronized(socketLock) { webSocket !== this@MayaMqttClient.webSocket }) return
                handleDisconnect()
            }
        }
        synchronized(socketLock) {
            webSocket = wsClient.newWebSocket(request, listener)
        }
    }

    private fun handleDisconnect() {
        connected = false
        heartbeatJob?.cancel()
        onConnectionChanged(false)
        if (!shouldRun || !isForeground) return
        val delayMs = backoffScheduleMs[backoffIndex.coerceIn(0, backoffScheduleMs.lastIndex)]
        if (backoffIndex < backoffScheduleMs.lastIndex) backoffIndex++
        reconnectJob?.cancel()
        reconnectJob = scope.launch(Dispatchers.IO) {
            delay(delayMs)
            if (shouldRun && isForeground && !connected) {
                openSocket()
            }
        }
    }

    private fun startHeartbeat(ws: WebSocket) {
        heartbeatJob?.cancel()
        heartbeatJob = scope.launch(Dispatchers.IO) {
            while (isActive && shouldRun && isForeground && connected && ws === webSocket) {
                delay(22000)
                if (connected && ws === webSocket) {
                    ws.send(byteArrayOf(0xC0.toByte(), 0x00).toByteString()) // PINGREQ
                }
            }
        }
    }

    private fun handleIncomingBytes(ws: WebSocket, data: ByteArray) {
        var offset = 0
        while (offset < data.size) {
            val header = data[offset].toInt() and 0xFF
            val packetType = (header shr 4) and 0x0F
            val (remLen, lenBytes) = MayaMqttCodec.decodeRemainingLength(data, offset + 1)
            if (remLen < 0) break
            val payloadStart = offset + 1 + lenBytes
            val packetEnd = payloadStart + remLen
            if (packetEnd > data.size) break

            when (packetType) {
                2 -> { // CONNACK
                    if (remLen >= 2 && (data[payloadStart + 1].toInt() and 0xFF) == 0) {
                        backoffIndex = 0
                        connected = true
                        onConnectionChanged(true)
                        val topic = "maya/$activeCloudId/telemetry"
                        ws.send(MayaMqttCodec.encodeSubscribePacket(nextPacketId(), topic).toByteString())
                        startHeartbeat(ws)
                    }
                }
                3 -> { // PUBLISH
                    if (remLen >= 2) {
                        val qos = (header shr 1) and 0x03
                        val topicLen = ((data[payloadStart].toInt() and 0xFF) shl 8) or
                            (data[payloadStart + 1].toInt() and 0xFF)
                        var msgStart = payloadStart + 2 + topicLen
                        if (qos > 0) msgStart += 2
                        if (msgStart in payloadStart..packetEnd) {
                            val json = String(data, msgStart, packetEnd - msgStart, StandardCharsets.UTF_8)
                            onTelemetryJson(json)
                        }
                    }
                }
                else -> { /* SUBACK (9), PINGRESP (13), etc. */ }
            }
            offset = packetEnd
        }
    }

    private fun nextPacketId(): Int {
        return packetIdCounter.getAndUpdate { cur -> if (cur >= 65535) 1 else cur + 1 }
    }
}
