package com.maya.sentinel.data

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.net.wifi.WifiManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.net.Inet4Address
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.atomic.AtomicBoolean

data class DiscoveredDevice(
    val name: String,
    val url: String
)

class MayaDiscovery(context: Context) {
    private val appContext = context.applicationContext
    private val nsdManager =
        appContext.getSystemService(Context.NSD_SERVICE) as? NsdManager
    private val wifiManager =
        appContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager

    suspend fun discoverMayaDevices(timeoutMs: Long = 4500L): List<DiscoveredDevice> =
        withContext(Dispatchers.IO) {
            val manager = nsdManager ?: return@withContext emptyList()
            val found = linkedMapOf<String, DiscoveredDevice>()
            val active = AtomicBoolean(true)
            val resolving = AtomicBoolean(false)
            val pendingQueue = ConcurrentLinkedQueue<NsdServiceInfo>()

            val multicastLock = runCatching {
                wifiManager?.createMulticastLock("maya_mdns_lock")?.apply {
                    setReferenceCounted(false)
                    acquire()
                }
            }.getOrNull()

            fun drainResolveQueue() {
                if (!active.get()) return
                if (!resolving.compareAndSet(false, true)) return
                val next = pendingQueue.poll()
                if (next == null) {
                    resolving.set(false)
                    return
                }
                runCatching {
                    @Suppress("DEPRECATION")
                    manager.resolveService(next, object : NsdManager.ResolveListener {
                        override fun onResolveFailed(info: NsdServiceInfo, errorCode: Int) {
                            resolving.set(false)
                            drainResolveQueue()
                        }

                        override fun onServiceResolved(info: NsdServiceInfo) {
                            @Suppress("DEPRECATION")
                            val host = info.host
                            val ip = if (host is Inet4Address) host.hostAddress else host?.hostAddress
                            if (!ip.isNullOrBlank()) {
                                val port = if (info.port in 1..65535 && info.port != 80) ":${info.port}" else ""
                                val url = "http://$ip$port"
                                synchronized(found) {
                                    found[url] = DiscoveredDevice(info.serviceName ?: "MAYA", url)
                                }
                            }
                            resolving.set(false)
                            drainResolveQueue()
                        }
                    })
                }.onFailure {
                    resolving.set(false)
                    drainResolveQueue()
                }
            }

            val discoveryListener = object : NsdManager.DiscoveryListener {
                override fun onDiscoveryStarted(regType: String) {}

                override fun onServiceFound(serviceInfo: NsdServiceInfo) {
                    if (!active.get()) return
                    val name = serviceInfo.serviceName ?: ""
                    if (name.contains("maya", ignoreCase = true)) {
                        pendingQueue.offer(serviceInfo)
                        drainResolveQueue()
                    }
                }

                override fun onServiceLost(serviceInfo: NsdServiceInfo) {}
                override fun onDiscoveryStopped(serviceType: String) {}
                override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) {
                    runCatching { manager.stopServiceDiscovery(this) }
                }

                override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) {
                    runCatching { manager.stopServiceDiscovery(this) }
                }
            }

            try {
                runCatching {
                    manager.discoverServices("_http._tcp.", NsdManager.PROTOCOL_DNS_SD, discoveryListener)
                    withTimeoutOrNull(timeoutMs) {
                        while (active.get()) {
                            delay(250)
                            val count = synchronized(found) { found.size }
                            if (count > 0) {
                                delay(650)
                                break
                            }
                        }
                    }
                }
                active.set(false)
                runCatching { manager.stopServiceDiscovery(discoveryListener) }
            } finally {
                runCatching {
                    if (multicastLock?.isHeld == true) {
                        multicastLock.release()
                    }
                }
            }

            synchronized(found) { found.values.toList() }
        }
}
