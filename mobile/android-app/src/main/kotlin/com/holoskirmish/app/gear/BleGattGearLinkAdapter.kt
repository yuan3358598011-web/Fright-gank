package com.holoskirmish.app.gear

import android.bluetooth.*
import android.content.Context
import com.holoskirmish.core.ports.*
import com.holoskirmish.core.protocol.GearLinkCodec
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import java.util.UUID
import java.util.concurrent.atomic.AtomicInteger
import kotlin.coroutines.resume

class BleGattGearLinkAdapter(
    private val context: Context,
    private val bluetoothAdapter: BluetoothAdapter?,
    private val deviceAddress: String
) : GearLinkPort {

    companion object {
        val SERVICE_UUID: UUID = UUID.fromString("48530001-736b-6972-6d69-736800000001")
        val TX_NOTIFY_UUID: UUID = UUID.fromString("48530002-736b-6972-6d69-736800000001")
        val RX_WRITE_UUID: UUID = UUID.fromString("48530003-736b-6972-6d69-736800000001")
        val CCCD_UUID: UUID = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb")
    }

    private val _events = MutableSharedFlow<GearLinkEvent>()
    override val events: SharedFlow<GearLinkEvent> = _events

    private val _transportKind = MutableStateFlow(GearTransportKind.DISCONNECTED)
    override val transportKind: StateFlow<GearTransportKind> = _transportKind

    private var bluetoothGatt: BluetoothGatt? = null
    private var rxCharacteristic: BluetoothGattCharacteristic? = null
    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private val seqCounter = AtomicInteger(1)

    override suspend fun connect(targetId: String?): Boolean {
        val adapter = bluetoothAdapter ?: return false
        val address = targetId ?: deviceAddress
        val device = try {
            adapter.getRemoteDevice(address)
        } catch (e: Exception) {
            return false
        }

        return suspendCancellableCoroutine { continuation ->
            val callback = object : BluetoothGattCallback() {
                override fun onConnectionStateChange(gatt: BluetoothGatt, status: Int, newState: Int) {
                    if (newState == BluetoothProfile.STATE_CONNECTED) {
                        _transportKind.value = GearTransportKind.BLE_GATT
                        gatt.requestMtu(247)
                    } else if (newState == BluetoothProfile.STATE_DISCONNECTED) {
                        _transportKind.value = GearTransportKind.DISCONNECTED
                        scope.launch { _events.emit(GearLinkEvent.ConnectionChanged(GearTransportKind.DISCONNECTED, address)) }
                        if (continuation.isActive) continuation.resume(false)
                    }
                }

                override fun onMtuChanged(gatt: BluetoothGatt, mtu: Int, status: Int) {
                    gatt.discoverServices()
                }

                override fun onServicesDiscovered(gatt: BluetoothGatt, status: Int) {
                    if (status == BluetoothGatt.GATT_SUCCESS) {
                        val service = gatt.getService(SERVICE_UUID)
                        val txChar = service?.getCharacteristic(TX_NOTIFY_UUID)
                        rxCharacteristic = service?.getCharacteristic(RX_WRITE_UUID)

                        if (txChar != null) {
                            gatt.setCharacteristicNotification(txChar, true)
                            val descriptor = txChar.getDescriptor(CCCD_UUID)
                            if (descriptor != null) {
                                descriptor.value = BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
                                gatt.writeDescriptor(descriptor)
                                return // Wait for onDescriptorWrite callback before resuming!
                            }
                        }
                        scope.launch { _events.emit(GearLinkEvent.ConnectionChanged(GearTransportKind.BLE_GATT, address)) }
                        if (continuation.isActive) continuation.resume(true)
                    } else {
                        if (continuation.isActive) continuation.resume(false)
                    }
                }

                override fun onDescriptorWrite(gatt: BluetoothGatt, descriptor: BluetoothGattDescriptor, status: Int) {
                    if (descriptor.uuid == CCCD_UUID) {
                        if (status == BluetoothGatt.GATT_SUCCESS) {
                            scope.launch { _events.emit(GearLinkEvent.ConnectionChanged(GearTransportKind.BLE_GATT, address)) }
                            if (continuation.isActive) continuation.resume(true)
                        } else {
                            if (continuation.isActive) continuation.resume(false)
                        }
                    }
                }

                override fun onCharacteristicChanged(gatt: BluetoothGatt, characteristic: BluetoothGattCharacteristic, value: ByteArray) {
                    val frame = GearLinkCodec.decodeRaw(value) ?: return
                    val event = GearLinkProtocolMapper.decodeEvent(frame) ?: return
                    scope.launch { _events.emit(event) }
                }

                @Suppress("DEPRECATION")
                @Deprecated("Deprecated in Java")
                override fun onCharacteristicChanged(gatt: BluetoothGatt, characteristic: BluetoothGattCharacteristic) {
                    val value = characteristic.value ?: return
                    val frame = GearLinkCodec.decodeRaw(value) ?: return
                    val event = GearLinkProtocolMapper.decodeEvent(frame) ?: return
                    scope.launch { _events.emit(event) }
                }
            }

            bluetoothGatt = device.connectGatt(context, false, callback, BluetoothDevice.TRANSPORT_LE)
        }
    }

    override suspend fun disconnect() {
        bluetoothGatt?.disconnect()
        bluetoothGatt?.close()
        bluetoothGatt = null
        rxCharacteristic = null
        _transportKind.value = GearTransportKind.DISCONNECTED
        _events.emit(GearLinkEvent.ConnectionChanged(GearTransportKind.DISCONNECTED, null))
    }

    override suspend fun send(command: GearLinkCommand): Boolean {
        val gatt = bluetoothGatt ?: return false
        val rxChar = rxCharacteristic ?: return false
        try {
            val seq = (seqCounter.getAndIncrement() and 0xFFFF).coerceAtLeast(1)
            val frame = GearLinkProtocolMapper.encodeCommand(command, seq)
            val rawBuf = ByteArray(64)
            val rawLen = GearLinkCodec.encodeRaw(frame, rawBuf, rawBuf.size)
            if (rawLen <= 0) return false

            val packet = rawBuf.copyOf(rawLen)
            rxChar.value = packet
            rxChar.writeType = BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE
            return if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
                gatt.writeCharacteristic(rxChar, packet, BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE) == BluetoothGatt.GATT_SUCCESS
            } else {
                @Suppress("DEPRECATION")
                gatt.writeCharacteristic(rxChar)
            }
        } catch (e: Exception) {
            return false
        }
    }
}
