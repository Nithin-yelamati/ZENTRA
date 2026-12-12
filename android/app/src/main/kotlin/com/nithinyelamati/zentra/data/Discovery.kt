package com.nithinyelamati.zentra.data

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.ArrayDeque

data class FoundPc(val serviceName: String, val name: String, val host: String, val port: Int)

/**
 * Finds PCs advertising `_zentra._tcp` with Android's built-in NSD (mDNS). Results are only
 * hints for the UI; trust comes solely from pairing.
 */
class PcDiscovery(context: Context) {
    private val nsd = context.getSystemService(Context.NSD_SERVICE) as NsdManager
    private val _pcs = MutableStateFlow<List<FoundPc>>(emptyList())
    val pcs: StateFlow<List<FoundPc>> = _pcs.asStateFlow()
    private val _searching = MutableStateFlow(false)
    val searching: StateFlow<Boolean> = _searching.asStateFlow()

    private var listener: NsdManager.DiscoveryListener? = null
    private val queue = ArrayDeque<NsdServiceInfo>()
    private var resolving = false
    private val lock = Any()

    fun start() {
        synchronized(lock) {
            if (listener != null) return
            val l = object : NsdManager.DiscoveryListener {
                override fun onDiscoveryStarted(serviceType: String) { _searching.value = true }
                override fun onDiscoveryStopped(serviceType: String) { _searching.value = false }
                override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) {
                    _searching.value = false
                    synchronized(lock) { listener = null }
                }
                override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) {}
                override fun onServiceFound(info: NsdServiceInfo) = enqueue(info)
                override fun onServiceLost(info: NsdServiceInfo) {
                    _pcs.value = _pcs.value.filterNot { it.serviceName == info.serviceName }
                }
            }
            listener = l
            runCatching { nsd.discoverServices("_zentra._tcp", NsdManager.PROTOCOL_DNS_SD, l) }
                .onFailure { listener = null }
        }
    }

    fun stop() {
        val l = synchronized(lock) { listener.also { listener = null; queue.clear() } } ?: return
        runCatching { nsd.stopServiceDiscovery(l) }
        _searching.value = false
    }

    // Older Android versions allow only one resolve at a time, so resolve sequentially.
    private fun enqueue(info: NsdServiceInfo) {
        synchronized(lock) {
            queue.add(info)
            if (resolving) return
            resolving = true
        }
        resolveNext()
    }

    @Suppress("DEPRECATION")
    private fun resolveNext() {
        val next = synchronized(lock) { queue.poll() ?: run { resolving = false; null } } ?: return
        nsd.resolveService(next, object : NsdManager.ResolveListener {
            override fun onResolveFailed(info: NsdServiceInfo, errorCode: Int) = resolveNext()
            override fun onServiceResolved(info: NsdServiceInfo) {
                val host = info.host?.hostAddress
                if (host != null) {
                    val name = info.attributes["name"]?.let { String(it, Charsets.UTF_8) }?.takeIf { it.isNotBlank() } ?: info.serviceName
                    val pc = FoundPc(info.serviceName, name, host, info.port)
                    _pcs.value = _pcs.value.filterNot { it.serviceName == pc.serviceName } + pc
                }
                resolveNext()
            }
        })
    }
}
