package com.holoskirmish.app.di

import android.bluetooth.BluetoothManager
import android.content.Context
import android.hardware.usb.UsbManager
import android.os.SystemClock
import com.holoskirmish.app.arena.MockSpawnZoneAdapter
import com.holoskirmish.app.arena.NoOpArenaLocationAdapter
import com.holoskirmish.app.gear.BleGattGearLinkAdapter
import com.holoskirmish.app.gear.BleGearScanner
import com.holoskirmish.app.gear.FakeGearLinkAdapter
import com.holoskirmish.app.gear.SwitchableGearLinkPort
import com.holoskirmish.app.gear.UsbCdcGearLinkAdapter
import com.holoskirmish.app.hud.PhoneTacticalHudAdapter
import com.holoskirmish.app.lan.AndroidLanDiscovery
import com.holoskirmish.app.lan.AndroidNetworkPreflightProbe
import com.holoskirmish.core.data.coreDataModule
import com.holoskirmish.core.ports.ArenaLocationPort
import com.holoskirmish.core.ports.GearLinkPort
import com.holoskirmish.core.ports.MonotonicClock
import com.holoskirmish.core.ports.SpawnZonePort
import com.holoskirmish.core.ports.TacticalHudPort
import org.koin.android.ext.koin.androidContext
import org.koin.dsl.module

class AndroidMonotonicClock : MonotonicClock {
    override fun nowMs(): Long = SystemClock.elapsedRealtime()
}

val androidAppModule = module {
    single<MonotonicClock> { AndroidMonotonicClock() }
    single { FakeGearLinkAdapter() }
    single {
        val ctx = androidContext()
        SwitchableGearLinkPort(
            fakeAdapter = get(),
            usbAdapterFactory = { targetPath ->
                val usbManager = ctx.getSystemService(Context.USB_SERVICE) as? UsbManager
                val device = usbManager?.deviceList?.values?.firstOrNull { dev ->
                    targetPath == null || dev.deviceName == targetPath
                }
                if (usbManager != null && device != null) {
                    UsbCdcGearLinkAdapter(usbManager, device)
                } else {
                    null
                }
            },
            bleAdapterFactory = { address ->
                val btManager = ctx.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
                BleGattGearLinkAdapter(
                    context = ctx,
                    bluetoothAdapter = btManager?.adapter,
                    deviceAddress = address
                )
            }
        )
    }
    single<GearLinkPort> { get<SwitchableGearLinkPort>() }
    single { PhoneTacticalHudAdapter() }
    single<TacticalHudPort> { get<PhoneTacticalHudAdapter>() }
    single<SpawnZonePort> { MockSpawnZoneAdapter() }
    single<ArenaLocationPort> { NoOpArenaLocationAdapter() }
    single { AndroidLanDiscovery(androidContext()) }
    single { AndroidNetworkPreflightProbe(androidContext()) }
    single { BleGearScanner(androidContext()) }
}

val allAppModules = listOf(
    androidAppModule,
    coreDataModule,
)
