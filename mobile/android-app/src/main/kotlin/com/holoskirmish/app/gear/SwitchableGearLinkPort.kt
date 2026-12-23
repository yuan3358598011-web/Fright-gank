package com.holoskirmish.app.gear

import com.holoskirmish.core.ports.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*

class SwitchableGearLinkPort(
    private val fakeAdapter: FakeGearLinkAdapter,
    private val usbAdapterFactory: (String?) -> GearLinkPort?,
    private val bleAdapterFactory: (String) -> GearLinkPort?
) : GearLinkPort {

    private var activeAdapter: GearLinkPort = fakeAdapter

    private val _events = MutableSharedFlow<GearLinkEvent>()
    override val events: SharedFlow<GearLinkEvent> = _events

    private val _transportKind = MutableStateFlow(GearTransportKind.FAKE_SIMULATOR)
    override val transportKind: StateFlow<GearTransportKind> = _transportKind

    private var eventCollectionJob: Job? = null
    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())

    init {
        switchAdapter(fakeAdapter, GearTransportKind.FAKE_SIMULATOR)
    }

    private fun switchAdapter(newAdapter: GearLinkPort, kind: GearTransportKind) {
        eventCollectionJob?.cancel()
        activeAdapter = newAdapter
        _transportKind.value = kind
        eventCollectionJob = scope.launch {
            newAdapter.events.collect { event ->
                _events.emit(event)
            }
        }
    }

    fun switchToFake(): FakeGearLinkAdapter {
        scope.launch {
            activeAdapter.disconnect()
            switchAdapter(fakeAdapter, GearTransportKind.FAKE_SIMULATOR)
            fakeAdapter.connect()
        }
        return fakeAdapter
    }

    fun switchToUsb(devicePath: String? = null): Boolean {
        val adapter = usbAdapterFactory(devicePath) ?: return false
        scope.launch {
            activeAdapter.disconnect()
            switchAdapter(adapter, GearTransportKind.USB_CDC)
            adapter.connect(devicePath)
        }
        return true
    }

    fun switchToBle(deviceAddress: String): Boolean {
        val adapter = bleAdapterFactory(deviceAddress) ?: return false
        scope.launch {
            activeAdapter.disconnect()
            switchAdapter(adapter, GearTransportKind.BLE_GATT)
            adapter.connect(deviceAddress)
        }
        return true
    }

    override suspend fun connect(targetId: String?): Boolean {
        return activeAdapter.connect(targetId)
    }

    override suspend fun disconnect() {
        activeAdapter.disconnect()
    }

    override suspend fun send(command: GearLinkCommand): Boolean {
        return activeAdapter.send(command)
    }
}
