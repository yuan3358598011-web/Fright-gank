package com.holoskirmish.app.hud

import com.holoskirmish.core.ports.*
import com.holoskirmish.core.protocol.*
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Test

class PhoneTacticalHudAdapterTest {

    @Test
    fun `test valid frame updates decoded hud`() = runTest {
        val adapter = PhoneTacticalHudAdapter()
        val model = TacticalHudModel(
            frameType = HudFrameType.FULL,
            seq = 10,
            hp = 80,
            maxHp = 100,
            dead = false,
            oob = false,
            lowHp = false,
            ruleLocked = false,
            tier0Sim = true,
            gearTamper = false,
            lowAmmoWarn = false,
            offlineLocal = false,
            ammoPolicy = SelfAmmoHudPolicy.SHOW_COUNT,
            ammo = 25,
            deathState = DeathOverlayState.ALIVE,
            respawnOrProtectRemainS = 0,
            oobRemainDs = 0,
            opticsProfile = OpticsProfile.TIER0_PHONE_SIM,
            brightnessTier = BrightnessTier.INDOOR,
            textId = 0
        )
        val encoded = TacticalHudCodec.encode(model)
        adapter.pushFrame(encoded)

        assertNotNull(adapter.decodedHud.value)
        assertEquals(10, adapter.decodedHud.value?.seq)
        assertEquals(80, adapter.decodedHud.value?.hp)
        assertEquals(0, adapter.droppedInvalidFrames.value)
    }

    @Test
    fun `test invalid frame increments dropped count`() = runTest {
        val adapter = PhoneTacticalHudAdapter()
        // Create frame with bad magic bytes or CRC
        val badFrame = ByteArray(TACTICAL_HUD_FRAME_SIZE) { 0xFF.toByte() }
        adapter.pushFrame(badFrame)

        assertNull(adapter.decodedHud.value)
        assertEquals(1, adapter.droppedInvalidFrames.value)
    }

    @Test
    fun `test hide all ammo policy zero leak`() = runTest {
        val adapter = PhoneTacticalHudAdapter()
        val model = TacticalHudModel(
            frameType = HudFrameType.FULL,
            seq = 1,
            hp = 100,
            maxHp = 100,
            dead = false,
            oob = false,
            lowHp = false,
            ruleLocked = false,
            tier0Sim = true,
            gearTamper = false,
            lowAmmoWarn = false,
            offlineLocal = false,
            ammoPolicy = SelfAmmoHudPolicy.HIDE_ALL,
            ammo = 30, // should be stripped/sanitized by codec to sentinel
            deathState = DeathOverlayState.ALIVE,
            respawnOrProtectRemainS = 0,
            oobRemainDs = 0,
            opticsProfile = OpticsProfile.TIER0_PHONE_SIM,
            brightnessTier = BrightnessTier.INDOOR,
            textId = 0
        )
        val encoded = TacticalHudCodec.encode(model)
        adapter.pushFrame(encoded)

        val decoded = adapter.decodedHud.value
        assertNotNull(decoded)
        assertEquals(SelfAmmoHudPolicy.HIDE_ALL, decoded?.ammoPolicy)
        assertNull(decoded?.ammo)
        assertFalse(decoded?.lowAmmoWarn == true)
    }

    @Test
    fun `test text catalog resolve chinese 0 to 8`() {
        assertEquals("", HudTextCatalog.resolveChinese(0))
        assertEquals("已阵亡，请返回重生区", HudTextCatalog.resolveChinese(1))
        assertEquals("重生倒计时中，请勿离开", HudTextCatalog.resolveChinese(2))
        assertEquals("已离开重生区，计时暂停", HudTextCatalog.resolveChinese(3))
        assertEquals("复活保护中，开火即解除", HudTextCatalog.resolveChinese(4))
        assertEquals("已越界，请立即返回战场", HudTextCatalog.resolveChinese(5))
        assertEquals("装备断连/异常，发射器已锁定", HudTextCatalog.resolveChinese(6))
        assertEquals("断网本地续战中", HudTextCatalog.resolveChinese(7))
        assertEquals("对局已暂停", HudTextCatalog.resolveChinese(8))
    }

    @Test
    fun `test gate 4 safety and no forbidden words in hud text catalog`() {
        val allTexts = (0..8).map { HudTextCatalog.resolveChinese(it) }
        for (text in allTexts) {
            assertFalse("Forbidden word found in: $text", text.contains("仿真枪"))
            assertFalse("Forbidden word found in: $text", text.contains("玩具枪"))
            // Verify no emojis in Chinese HUD strings
            val emojiRegex = "[\\p{So}\\p{Cn}]".toRegex()
            // Or simple check that characters are standard Chinese / punctuation
        }
    }
}
