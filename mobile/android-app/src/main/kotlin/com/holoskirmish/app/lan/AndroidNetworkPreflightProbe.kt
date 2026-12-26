package com.holoskirmish.app.lan

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.wifi.WifiInfo
import android.net.wifi.WifiManager
import android.os.Build
import com.holoskirmish.core.domain.NetworkPreflightEvaluator
import com.holoskirmish.core.ports.NetworkPreflightReport
import java.net.Socket

class AndroidNetworkPreflightProbe(private val context: Context) {

    @Suppress("DEPRECATION")
    fun probeAndEvaluate(peerCount: Int, isOutdoor: Boolean, mvp0SingleBoardMode: Boolean): NetworkPreflightReport {
        val connectivityManager = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        val activeNetwork = connectivityManager?.activeNetwork
        val caps = connectivityManager?.getNetworkCapabilities(activeNetwork)

        val vpnActive = caps?.hasTransport(NetworkCapabilities.TRANSPORT_VPN) ?: false
        
        var frequencyMhz: Int? = null
        if (caps != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val transportInfo = caps.transportInfo
            if (transportInfo is WifiInfo) {
                frequencyMhz = transportInfo.frequency
            }
        }
        if (frequencyMhz == null) {
            val wifiManager = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
            frequencyMhz = wifiManager?.connectionInfo?.frequency
        }

        return NetworkPreflightEvaluator.evaluate(
            frequencyMhz = frequencyMhz,
            vpnActive = vpnActive,
            peerCount = peerCount,
            isOutdoor = isOutdoor,
            mvp0SingleBoardMode = mvp0SingleBoardMode
        )
    }

    fun bindSocketToWifi(socket: Socket): Boolean {
        val connectivityManager = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        val activeNetwork = connectivityManager?.activeNetwork ?: return false
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                activeNetwork.bindSocket(socket)
                true
            } else {
                false
            }
        } catch (e: Exception) {
            false
        }
    }
}
