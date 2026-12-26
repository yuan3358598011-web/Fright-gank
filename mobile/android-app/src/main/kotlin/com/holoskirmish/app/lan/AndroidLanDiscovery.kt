package com.holoskirmish.app.lan

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import com.holoskirmish.core.ports.LanDiscoveredHost
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import java.net.DatagramPacket
import java.net.DatagramSocket
import kotlinx.coroutines.*

class AndroidLanDiscovery(private val context: Context) {
    private val nsdManager = context.getSystemService(Context.NSD_SERVICE) as? NsdManager

    fun discoverHosts(): Flow<List<LanDiscoveredHost>> = callbackFlow {
        val hostsMap = mutableMapOf<String, LanDiscoveredHost>()

        val discoveryListener = object : NsdManager.DiscoveryListener {
            override fun onDiscoveryStarted(regType: String) {}
            override fun onServiceFound(service: NsdServiceInfo) {
                if (service.serviceType.contains("_holoskirmish")) {
                    nsdManager?.resolveService(service, object : NsdManager.ResolveListener {
                        override fun onServiceResolved(resolvedInfo: NsdServiceInfo) {
                            val host = LanDiscoveredHost(
                                matchId = resolvedInfo.serviceName,
                                hostName = resolvedInfo.serviceName,
                                hostAddress = resolvedInfo.host?.hostAddress ?: "127.0.0.1",
                                tcpPort = resolvedInfo.port,
                                token = ""
                            )
                            hostsMap[host.matchId] = host
                            trySend(hostsMap.values.toList())
                        }
                        override fun onResolveFailed(serviceInfo: NsdServiceInfo, errorCode: Int) {}
                    })
                }
            }
            override fun onServiceLost(service: NsdServiceInfo) {
                hostsMap.remove(service.serviceName)
                trySend(hostsMap.values.toList())
            }
            override fun onDiscoveryStopped(serviceType: String) {}
            override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) {}
            override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) {}
        }

        try {
            nsdManager?.discoverServices("_holoskirmish._tcp", NsdManager.PROTOCOL_DNS_SD, discoveryListener)
        } catch (_: Exception) {}

        val udpJob = CoroutineScope(Dispatchers.IO).launch {
            try {
                val socket = DatagramSocket(17500)
                val buf = ByteArray(1024)
                while (isActive) {
                    val packet = DatagramPacket(buf, buf.size)
                    socket.receive(packet)
                    // Directed broadcast discovery processing
                }
            } catch (_: Exception) {}
        }

        awaitClose {
            try {
                nsdManager?.stopServiceDiscovery(discoveryListener)
            } catch (_: Exception) {}
            udpJob.cancel()
        }
    }
}
