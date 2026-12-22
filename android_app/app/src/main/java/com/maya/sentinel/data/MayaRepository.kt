package com.maya.sentinel.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import okio.BufferedSink
import org.json.JSONObject
import java.io.InputStream
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

class MayaRepository {
    private val fastClient = OkHttpClient.Builder()
        .connectTimeout(2200, TimeUnit.MILLISECONDS)
        .readTimeout(2500, TimeUnit.MILLISECONDS)
        .writeTimeout(2500, TimeUnit.MILLISECONDS)
        .build()

    private val heavyClient = OkHttpClient.Builder()
        .connectTimeout(4000, TimeUnit.MILLISECONDS)
        .readTimeout(30000, TimeUnit.MILLISECONDS)
        .writeTimeout(60000, TimeUnit.MILLISECONDS)
        .build()

    suspend fun fetchStatus(baseUrl: String): Result<Pair<MayaTelemetry, Long>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val t0 = System.nanoTime()
                val req = Request.Builder()
                    .url("${baseUrl.trimEnd('/')}/api/status")
                    .header("Cache-Control", "no-store")
                    .get()
                    .build()
                fastClient.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) error("HTTP ${resp.code}")
                    val body = resp.body?.string() ?: error("Empty body")
                    val latencyMs = ((System.nanoTime() - t0) / 1_000_000L).coerceAtLeast(1L)
                    MayaTelemetry.fromJson(JSONObject(body)) to latencyMs
                }
            }
        }

    suspend fun fetchHistory(baseUrl: String): Result<List<MayaHistoryPoint>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val req = Request.Builder()
                    .url("${baseUrl.trimEnd('/')}/api/history")
                    .get()
                    .build()
                fastClient.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) error("HTTP ${resp.code}")
                    val body = resp.body?.string() ?: error("Empty body")
                    MayaHistoryPoint.listFromJson(JSONObject(body))
                }
            }
        }

    suspend fun sendCommand(baseUrl: String, cmd: String, value: String = ""): Boolean =
        withContext(Dispatchers.IO) {
            runCatching {
                val encCmd = URLEncoder.encode(cmd, "UTF-8")
                val encVal = URLEncoder.encode(value, "UTF-8")
                val req = Request.Builder()
                    .url("${baseUrl.trimEnd('/')}/api/cmd?cmd=$encCmd&val=$encVal")
                    .post("".toRequestBody(null))
                    .build()
                fastClient.newCall(req).execute().use { it.isSuccessful }
            }.getOrDefault(false)
        }

    suspend fun saveSettings(baseUrl: String, s: MayaSettings, cloudId: String): Boolean =
        withContext(Dispatchers.IO) {
            runCatching {
                val json = JSONObject().apply {
                    put("coffeeTarget", s.coffeeTarget.toDouble())
                    put("highTempAlert", s.highTempAlert.toDouble())
                    put("lowTempAlert", s.lowTempAlert.toDouble())
                    put("highHumidity", s.highHumidity.toDouble())
                    put("oledSleepSec", s.oledSleepSec)
                    put("autoArmSec", s.autoArmSec)
                    put("ntfyEnabled", s.ntfyEnabled)
                    if (cloudId.length >= 4) put("cloudId", cloudId)
                }
                val body = json.toString().toRequestBody("application/json; charset=utf-8".toMediaType())
                val req = Request.Builder()
                    .url("${baseUrl.trimEnd('/')}/api/settings")
                    .post(body)
                    .build()
                fastClient.newCall(req).execute().use { it.isSuccessful }
            }.getOrDefault(false)
        }

    suspend fun fetchDiagnostics(baseUrl: String): Result<List<MayaPinDiag>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val req = Request.Builder()
                    .url("${baseUrl.trimEnd('/')}/api/diag")
                    .get()
                    .build()
                heavyClient.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) error("HTTP ${resp.code}")
                    val body = resp.body?.string() ?: error("Empty body")
                    MayaPinDiag.listFromJson(JSONObject(body))
                }
            }
        }

    suspend fun scanWifi(baseUrl: String): Result<List<MayaWifiNet>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val req = Request.Builder()
                    .url("${baseUrl.trimEnd('/')}/api/wifi/scan")
                    .get()
                    .build()
                heavyClient.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) error("HTTP ${resp.code}")
                    val body = resp.body?.string() ?: error("Empty body")
                    MayaWifiNet.listFromJson(JSONObject(body))
                }
            }
        }

    suspend fun saveWifi(baseUrl: String, ssid: String, pass: String): Boolean =
        withContext(Dispatchers.IO) {
            runCatching {
                val json = JSONObject().apply {
                    put("ssid", ssid)
                    put("pass", pass)
                }
                val body = json.toString().toRequestBody("application/json; charset=utf-8".toMediaType())
                val req = Request.Builder()
                    .url("${baseUrl.trimEnd('/')}/api/wifi")
                    .post(body)
                    .build()
                heavyClient.newCall(req).execute().use { it.isSuccessful }
            }.getOrDefault(false)
        }

    suspend fun uploadOta(
        baseUrl: String,
        streamProvider: () -> InputStream?,
        fileName: String,
        contentLength: Long,
        onProgress: (Int) -> Unit
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val fileBody = object : RequestBody() {
                override fun contentType() = "application/octet-stream".toMediaType()
                override fun contentLength() = contentLength
                override fun writeTo(sink: BufferedSink) {
                    val input = streamProvider() ?: error("Cannot open firmware binary")
                    input.use { stream ->
                        val buf = ByteArray(8192)
                        var uploaded = 0L
                        var lastPct = -1
                        while (true) {
                            val read = stream.read(buf)
                            if (read == -1) break
                            sink.write(buf, 0, read)
                            uploaded += read
                            if (contentLength > 0) {
                                val pct = ((uploaded * 100L) / contentLength).toInt().coerceIn(0, 100)
                                if (pct != lastPct) {
                                    lastPct = pct
                                    onProgress(pct)
                                }
                            }
                        }
                        sink.flush()
                    }
                }
            }

            val multipart = MultipartBody.Builder()
                .setType(MultipartBody.FORM)
                .addFormDataPart("update", fileName, fileBody)
                .build()

            val req = Request.Builder()
                .url("${baseUrl.trimEnd('/')}/api/ota")
                .post(multipart)
                .build()

            heavyClient.newCall(req).execute().use { resp ->
                val text = resp.body?.string() ?: ""
                if (!resp.isSuccessful) error("HTTP ${resp.code}: $text")
                onProgress(100)
                "OTA Complete! ESP32 rebooting..."
            }
        }
    }
}
