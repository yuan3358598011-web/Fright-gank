package com.holoskirmish.app.hud

import com.holoskirmish.core.ports.TacticalHudPort
import com.holoskirmish.core.ports.TacticalHudModel
import com.holoskirmish.core.protocol.TacticalHudCodec
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

object HudTextCatalog {
    fun resolveChinese(textId: Int, remainS: Int = 0): String {
        return when (textId) {
            0 -> ""
            1 -> "已阵亡，请返回重生区"
            2 -> if (remainS > 0) "重生倒计时: ${remainS}s" else "重生倒计时中，请勿离开"
            3 -> if (remainS > 0) "重生暂停: ${remainS}s" else "已离开重生区，计时暂停"
            4 -> if (remainS > 0) "复活保护中: ${remainS}s" else "复活保护中，开火即解除"
            5 -> "已越界，请立即返回战场"
            6 -> "装备断连/异常，发射器已锁定"
            7 -> "断网本地续战中"
            8 -> "对局已暂停"
            else -> ""
        }
    }
}

class PhoneTacticalHudAdapter : TacticalHudPort {
    private val _latestFrameBytes = MutableStateFlow<ByteArray?>(null)
    override val latestFrameBytes: StateFlow<ByteArray?> = _latestFrameBytes.asStateFlow()

    private val _decodedHud = MutableStateFlow<TacticalHudModel?>(null)
    val decodedHud: StateFlow<TacticalHudModel?> = _decodedHud.asStateFlow()

    private val _droppedInvalidFrames = MutableStateFlow(0)
    val droppedInvalidFrames: StateFlow<Int> = _droppedInvalidFrames.asStateFlow()

    override suspend fun pushFrame(encoded40B: ByteArray) {
        when (val result = TacticalHudCodec.decode(encoded40B)) {
            is TacticalHudCodec.HudDecodeResult.Success -> {
                _latestFrameBytes.value = encoded40B
                _decodedHud.value = result.model
            }
            is TacticalHudCodec.HudDecodeResult.Error -> {
                _droppedInvalidFrames.value = _droppedInvalidFrames.value + 1
            }
        }
    }

    override suspend fun clear() {
        _latestFrameBytes.value = null
        _decodedHud.value = null
    }
}
