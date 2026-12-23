package com.holoskirmish.core.data

import com.holoskirmish.core.ports.*
import com.holoskirmish.core.protocol.MatchLanCodec
import kotlinx.coroutines.*
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.*
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.io.DataInputStream
import java.io.DataOutputStream
import java.util.concurrent.ConcurrentHashMap

class TcpMatchTransport : MatchTransportPort {
    private val _discoveredHosts = MutableStateFlow<List<LanDiscoveredHost>>(emptyList())
    override val discoveredHosts: Flow<List<LanDiscoveredHost>> = _discoveredHosts.asStateFlow()

    private val _inboundFrames = MutableSharedFlow<LanInboundFrame>(extraBufferCapacity = 256)
    override val inboundFrames: Flow<LanInboundFrame> = _inboundFrames.asSharedFlow()

    private val _connected = MutableStateFlow(false)
    override val connected: StateFlow<Boolean> = _connected.asStateFlow()

    private var serverSocket: ServerSocket? = null
    private var clientSocket: Socket? = null
    private var serverJob: Job? = null
    private var clientReadJob: Job? = null

    private val clientOutboundChannels = ConcurrentHashMap<String, Channel<ByteArray>>()
    private val peerSockets = ConcurrentHashMap<String, Socket>()

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override suspend fun startHost(matchId: String, hostName: String, token: String, tcpPort: Int): Int {
        stopHostInternal()
        val ss = ServerSocket()
        ss.reuseAddress = true
        ss.bind(InetSocketAddress("0.0.0.0", if (tcpPort == 0) 17501 else tcpPort))
        val actualPort = ss.localPort
        serverSocket = ss

        _discoveredHosts.value = listOf(
            LanDiscoveredHost(
                matchId = matchId,
                hostName = hostName,
                hostAddress = "127.0.0.1",
                tcpPort = actualPort,
                token = token
            )
        )

        serverJob = scope.launch {
            try {
                while (isActive) {
                    val socket = ss.accept() ?: break
                    socket.tcpNoDelay = true
                    socket.soTimeout = 100
                    val peerId = socket.remoteSocketAddress.toString()
                    peerSockets[peerId] = socket
                    val outChan = Channel<ByteArray>(256)
                    clientOutboundChannels[peerId] = outChan

                    scope.launch {
                        handleServerPeer(peerId, socket, outChan)
                    }
                }
            } catch (e: Exception) {
                // Server closed or error
            }
        }
        return actualPort
    }

    override suspend fun stopHost() {
        stopHostInternal()
    }

    private fun stopHostInternal() {
        serverJob?.cancel()
        serverJob = null
        try {
            serverSocket?.close()
        } catch (_: Exception) {}
        serverSocket = null
        peerSockets.values.forEach { 
            try { it.close() } catch (_: Exception) {}
        }
        peerSockets.clear()
        clientOutboundChannels.clear()
        _discoveredHosts.value = emptyList()
    }

    override suspend fun connectToHost(address: String, tcpPort: Int, token: String): Boolean {
        disconnect()
        return withContext(Dispatchers.IO) {
            try {
                val socket = Socket()
                socket.tcpNoDelay = true
                socket.soTimeout = 100
                socket.connect(InetSocketAddress(address.ifEmpty { "127.0.0.1" }, tcpPort), 3000)
                clientSocket = socket
                _connected.value = true

                clientReadJob = scope.launch {
                    val input = DataInputStream(socket.getInputStream())
                    val buffer = ByteArray(65536)
                    while (isActive && !socket.isClosed) {
                        try {
                            val available = input.available()
                            if (available > 0) {
                                val n = input.read(buffer, 0, minOf(available, buffer.size))
                                if (n > 0) {
                                    val frames = MatchLanCodec.readLengthPrefixedFrames(buffer.copyOfRange(0, n))
                                    for (frame in frames) {
                                        _inboundFrames.emit(LanInboundFrame("host", frame))
                                    }
                                }
                            } else {
                                delay(10)
                            }
                        } catch (e: java.net.SocketTimeoutException) {
                            // Expected due to soTimeout
                        } catch (e: Exception) {
                            break
                        }
                    }
                    _connected.value = false
                }
                true
            } catch (e: Exception) {
                _connected.value = false
                false
            }
        }
    }

    override suspend fun disconnect() {
        clientReadJob?.cancel()
        clientReadJob = null
        try {
            clientSocket?.close()
        } catch (_: Exception) {}
        clientSocket = null
        _connected.value = false
    }

    override suspend fun sendToHost(frame: ByteArray): Boolean {
        val socket = clientSocket ?: return false
        return withContext(Dispatchers.IO) {
            try {
                if (socket.isClosed) return@withContext false
                val wrapped = MatchLanCodec.wrapLengthPrefixed(frame)
                val out = DataOutputStream(socket.getOutputStream())
                out.write(wrapped)
                out.flush()
                true
            } catch (e: Exception) {
                false
            }
        }
    }

    override suspend fun sendToPeer(peerId: String, frame: ByteArray): Boolean {
        val outChan = clientOutboundChannels[peerId] ?: return false
        return outChan.trySend(MatchLanCodec.wrapLengthPrefixed(frame)).isSuccess
    }

    override suspend fun broadcastFromHost(frame: ByteArray) {
        val wrapped = MatchLanCodec.wrapLengthPrefixed(frame)
        for ((_, outChan) in clientOutboundChannels) {
            outChan.trySend(wrapped)
        }
    }

    private suspend fun handleServerPeer(peerId: String, socket: Socket, outChan: Channel<ByteArray>) {
        val input = DataInputStream(socket.getInputStream())
        val output = DataOutputStream(socket.getOutputStream())
        val buffer = ByteArray(65536)

        val writeJob = scope.launch {
            try {
                for (wrapped in outChan) {
                    output.write(wrapped)
                    output.flush()
                }
            } catch (_: Exception) {}
        }

        try {
            while (!socket.isClosed) {
                try {
                    val available = input.available()
                    if (available > 0) {
                        val n = input.read(buffer, 0, minOf(available, buffer.size))
                        if (n > 0) {
                            val frames = MatchLanCodec.readLengthPrefixedFrames(buffer.copyOfRange(0, n))
                            for (frame in frames) {
                                _inboundFrames.emit(LanInboundFrame(peerId, frame))
                            }
                        }
                    } else {
                        delay(10)
                    }
                } catch (e: java.net.SocketTimeoutException) {
                    // soTimeout
                } catch (e: Exception) {
                    break
                }
            }
        } finally {
            writeJob.cancel()
            clientOutboundChannels.remove(peerId)
            peerSockets.remove(peerId)
            try { socket.close() } catch (_: Exception) {}
        }
    }
}
