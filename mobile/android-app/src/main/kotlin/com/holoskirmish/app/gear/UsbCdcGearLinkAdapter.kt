package com.holoskirmish.app.gear

import android.hardware.usb.*
import com.holoskirmish.core.ports.*
import com.holoskirmish.core.protocol.GearLinkCodec
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*

class UsbCdcGearLinkAdapter(
    private val usbManager: UsbManager,
    private val usbDevice: UsbDevice
) : GearLinkPort {

    private val _events = MutableSharedFlow<GearLinkEvent>()
    override val events: SharedFlow<GearLinkEvent> = _events

    private val _transportKind = MutableStateFlow(GearTransportKind.DISCONNECTED)
    override val transportKind: StateFlow<GearTransportKind> = _transportKind

    private var connection: UsbDeviceConnection? = null
    private var usbInterface: UsbInterface? = null
    private var endpointIn: UsbEndpoint? = null
    private var endpointOut: UsbEndpoint? = null
    private var receiveJob: Job? = null
    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())

    override suspend fun connect(targetId: String?): Boolean {
        try {
            val conn = usbManager.openDevice(usbDevice) ?: return false
            connection = conn

            var foundItf: UsbInterface? = null
            var inEp: UsbEndpoint? = null
            var outEp: UsbEndpoint? = null

            for (i in 0 until usbDevice.interfaceCount) {
                val itf = usbDevice.getInterface(i)
                var tempIn: UsbEndpoint? = null
                var tempOut: UsbEndpoint? = null
                for (j in 0 until itf.endpointCount) {
                    val ep = itf.getEndpoint(j)
                    if (ep.type == UsbConstants.USB_ENDPOINT_XFER_BULK) {
                        if (ep.direction == UsbConstants.USB_DIR_IN) tempIn = ep
                        else if (ep.direction == UsbConstants.USB_DIR_OUT) tempOut = ep
                    }
                }
                if (tempIn != null && tempOut != null) {
                    foundItf = itf
                    inEp = tempIn
                    outEp = tempOut
                    break
                }
            }

            if (foundItf == null || inEp == null || outEp == null) {
                conn.close()
                return false
            }

            if (!conn.claimInterface(foundItf, true)) {
                conn.close()
                return false
            }

            usbInterface = foundItf
            endpointIn = inEp
            endpointOut = outEp

            val dtrRts = UsbCdcLineControlPolicy.resolve(usbDevice.vendorId)
            val lineValue = (if (dtrRts.dtr) 1 else 0) or (if (dtrRts.rts) 2 else 0)
            conn.controlTransfer(0x21, 0x22, lineValue, foundItf.id, null, 0, 1000)

            _transportKind.value = GearTransportKind.USB_CDC
            _events.emit(GearLinkEvent.ConnectionChanged(GearTransportKind.USB_CDC, usbDevice.deviceName))

            startReceiving(conn, inEp)
            return true
        } catch (e: Exception) {
            disconnect()
            return false
        }
    }

    override suspend fun disconnect() {
        receiveJob?.cancel()
        receiveJob = null
        try {
            usbInterface?.let { itf ->
                connection?.releaseInterface(itf)
            }
        } catch (_: Exception) {}
        connection?.close()
        connection = null
        usbInterface = null
        endpointIn = null
        endpointOut = null
        _transportKind.value = GearTransportKind.DISCONNECTED
        _events.emit(GearLinkEvent.ConnectionChanged(GearTransportKind.DISCONNECTED, null))
    }

    override suspend fun send(command: GearLinkCommand): Boolean {
        val conn = connection ?: return false
        val outEp = endpointOut ?: return false
        try {
            val frame = GearLinkProtocolMapper.encodeCommand(command, 1)
            val rawBuf = ByteArray(64)
            val rawLen = GearLinkCodec.encodeRaw(frame, rawBuf, rawBuf.size)
            if (rawLen <= 0) return false

            val cobsBuf = ByteArray(128)
            val cobsLen = GearLinkCodec.cobsEncode(rawBuf, rawLen, cobsBuf, cobsBuf.size)
            if (cobsLen <= 0) return false

            val packet = ByteArray(cobsLen + 1)
            System.arraycopy(cobsBuf, 0, packet, 0, cobsLen)
            packet[cobsLen] = 0x00

            val sent = conn.bulkTransfer(outEp, packet, packet.size, 1000)
            return sent >= 0
        } catch (e: Exception) {
            return false
        }
    }

    private fun startReceiving(conn: UsbDeviceConnection, inEp: UsbEndpoint) {
        receiveJob = scope.launch {
            val accumulator = CobsStreamAccumulator { frame ->
                val event = GearLinkProtocolMapper.decodeEvent(frame)
                if (event != null) {
                    launch { _events.emit(event) }
                }
            }
            val readBuffer = ByteArray(256)
            while (isActive) {
                try {
                    val readBytes = conn.bulkTransfer(inEp, readBuffer, readBuffer.size, 100)
                    if (readBytes > 0) {
                        accumulator.feed(readBuffer, readBytes)
                    }
                } catch (e: Exception) {
                    if (!isActive) break
                    delay(50)
                }
            }
        }
    }
}
