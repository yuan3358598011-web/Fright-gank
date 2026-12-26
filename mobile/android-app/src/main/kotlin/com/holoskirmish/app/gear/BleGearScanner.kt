package com.holoskirmish.app.gear

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanFilter
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.os.ParcelUuid
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.ConcurrentHashMap

data class ScannedGearDevice(
    val name: String,
    val address: String,
    val rssi: Int
)

class BleGearScanner(private val context: Context) {
    private val bluetoothManager = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
    private val bluetoothAdapter: BluetoothAdapter? = bluetoothManager?.adapter
    private val scanner = bluetoothAdapter?.bluetoothLeScanner

    private val _devices = MutableStateFlow<List<ScannedGearDevice>>(emptyList())
    val devices: StateFlow<List<ScannedGearDevice>> = _devices.asStateFlow()

    private val scannedMap = ConcurrentHashMap<String, ScannedGearDevice>()

    private val scanCallback = object : ScanCallback() {
        override fun onScanResult(callbackType: Int, result: ScanResult) {
            val device = result.device
            val address = device?.address ?: return
            val name = try {
                device.name ?: "HoloSkirmish HitRig"
            } catch (_: SecurityException) {
                "HoloSkirmish HitRig"
            }
            val rssi = result.rssi
            scannedMap[address] = ScannedGearDevice(name = name, address = address, rssi = rssi)
            _devices.value = scannedMap.values.toList()
        }

        override fun onBatchScanResults(results: List<ScanResult>) {
            for (result in results) {
                onScanResult(0, result)
            }
        }

        override fun onScanFailed(errorCode: Int) {
            // Scan failed handle
        }
    }

    @SuppressLint("MissingPermission")
    fun startScan() {
        try {
            scannedMap.clear()
            _devices.value = emptyList()
            val filter = ScanFilter.Builder()
                .setServiceUuid(ParcelUuid(BleGattGearLinkAdapter.SERVICE_UUID))
                .build()
            val settings = ScanSettings.Builder()
                .setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY)
                .build()
            scanner?.startScan(listOf(filter), settings, scanCallback)
        } catch (_: SecurityException) {
        } catch (_: Exception) {
        }
    }

    @SuppressLint("MissingPermission")
    fun stopScan() {
        try {
            scanner?.stopScan(scanCallback)
        } catch (_: SecurityException) {
        } catch (_: Exception) {
        }
    }
}
