package com.holoskirmish.app.gear

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.hardware.usb.*
import android.os.Build
import com.holoskirmish.core.ports.*
import com.holoskirmish.core.protocol.GearLinkCodec
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import java.util.concurrent.atomic.AtomicInteger

class UsbCdcGearLinkAdapter(
    private val usbManager: UsbManager,
    private val usbDevice: UsbDevice
) : GearLinkPort {

    companion object {
        const val ACTION_USB_PERMISSION = "com.holoskirmish.app.USB_PERMISSION"

        fun requestPermission(context: Context, usbManager: UsbManager, device: UsbDevice) {
            val intent = Intent(ACTION_USB_PERMISSION).apply {
                setPackage(context.packageName)
            }
            val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                PendingIntent.FLAG_MUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            } else {
                PendingIntent.FLAG_UPDATE_CURRENT
            }
            val pendingIntent = PendingIntent.getBroadcast(context, 0, intent, flags)
            usbManager.requestPermission(device, pendingIntent)
        }
    }

    private val _events = MutableSharedFlow<GearLinkEvent>()
    override val events: SharedFlow<GearLinkEvent> = _events

    private val _transportKind = MutableStateFlow(GearTransportKind.DISCONNECTED)
    override val transportKind: StateFlow<GearTransportKind> = _transportKind

    private var connection: UsbDeviceConnection? = null
    private var commInterface: UsbInterface? = null
    private var dataInterface: UsbInterface? = null
    private var endpointIn: UsbEndpoint? = null
    private var endpointOut: UsbEndpoint? = null
    private var receiveJob: Job? = null
    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())

    private val seqCounter = AtomicInteger(1)

    override suspend fun connect(targetId: String?): Boolean {
        if (!usbManager.hasPermission(usbDevice)) {
            return false
        }
        try {
            val conn = usbManager.openDevice(usbDevice) ?: return false
            connection = conn

            var foundCommItf: UsbInterface? = null
            var foundDataItf: UsbInterface? = null
            var inEp: UsbEndpoint? = null
            var outEp: UsbEndpoint? = null

            for (i in 0 until usbDevice.interfaceCount) {
                val itf = usbDevice.getInterface(i)
                if (itf.interfaceClass == 2) { // USB_CLASS_COMM
                    foundCommItf = itf
                }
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
                    foundDataItf = itf
                    inEp = tempIn
                    outEp = tempOut
                }
            }

            if (foundCommItf == null && usbDevice.interfaceCount > 0) {
                foundCommItf = usbDevice.getInterface(0)
            }
            if (foundDataItf == null && usbDevice.interfaceCount > 1) {
                foundDataItf = usbDevice.getInterface(1)
            } else if (foundDataItf == null && foundCommItf != null) {
                foundDataItf = foundCommItf
            }

            if (foundDataItf == null || inEp == null || outEp == null) {
                conn.close()
                return false
            }

            if (foundCommItf != null && !conn.claimInterface(foundCommItf, true)) {
                conn.close()
                return false
            }

            if (foundDataItf != foundCommItf && !conn.claimInterface(foundDataItf, true)) {
                if (foundCommItf != null) conn.releaseInterface(foundCommItf)
                conn.close()
                return false
            }

            commInterface = foundCommItf
            dataInterface = foundDataItf
            endpointIn = inEp
            endpointOut = outEp

            val commId = (foundCommItf ?: foundDataItf).id

            // Send SET_LINE_CODING to commInterface.id (NEVER to Data interface)
            // 7 bytes LE 115200 8N1 = 0x00, 0xC2, 0x01, 0x00, 0x00, 0x00, 0x08
            val lineCoding = byteArrayOf(0x00, 0xC2.toByte(), 0x01, 0x00, 0x00, 0x00, 0x08)
            conn.controlTransfer(0x21, 0x20, 0, commId, lineCoding, lineCoding.size, 1000)

            // Send SET_CONTROL_LINE_STATE to commInterface.id
            val dtrRts = UsbCdcLineControlPolicy.resolve(usbDevice.vendorId)
            val lineValue = (if (dtrRts.dtr) 1 else 0) or (if (dtrRts.rts) 2 else 0)
            conn.controlTransfer(0x21, 0x22, lineValue, commId, null, 0, 1000)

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
            commInterface?.let { connection?.releaseInterface(it) }
            dataInterface?.let { if (it != commInterface) connection?.releaseInterface(it) }
        } catch (_: Exception) {}
        connection?.close()
        connection = null
        commInterface = null
        dataInterface = null
        endpointIn = null
        endpointOut = null
        _transportKind.value = GearTransportKind.DISCONNECTED
        _events.emit(GearLinkEvent.ConnectionChanged(GearTransportKind.DISCONNECTED, null))
    }

    override suspend fun send(command: GearLinkCommand): Boolean {
        val conn = connection ?: return false
        val outEp = endpointOut ?: return false
        try {
            val seq = (seqCounter.getAndIncrement() and 0xFFFF).coerceAtLeast(1)
            val frame = GearLinkProtocolMapper.encodeCommand(command, seq)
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
