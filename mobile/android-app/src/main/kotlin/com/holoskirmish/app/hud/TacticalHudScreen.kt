package com.holoskirmish.app.hud

import androidx.compose.animation.core.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.holoskirmish.app.ui.components.TacticalCard
import com.holoskirmish.app.ui.components.TacticalSegmentItem
import com.holoskirmish.app.ui.components.TacticalStatusPill
import com.holoskirmish.app.ui.icons.HoloIcons
import com.holoskirmish.app.ui.theme.HoloColors
import com.holoskirmish.core.ports.*

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TacticalHudScreen(
    hudModel: TacticalHudModel?,
    transportKind: GearTransportKind,
    onExitHud: () -> Unit,
    onStartSoloPractice: () -> Unit,
    onSimulateFire: () -> Unit,
    onSimulateHit: () -> Unit,
    onSimulateReload: () -> Unit,
    onSimulateUnplug: () -> Unit,
    modifier: Modifier = Modifier
) {
    var debugOpticsOverride by remember { mutableStateOf<OpticsProfile?>(null) }
    val currentOptics = debugOpticsOverride ?: hudModel?.opticsProfile ?: OpticsProfile.TIER0_PHONE_SIM

    var simPanelCollapsed by remember { mutableStateOf(false) }

    // Optical filter container background & tint
    val (containerBg, contentTint, borderTint) = when (currentOptics) {
        OpticsProfile.TIER2_WAVEGUIDE_GREEN -> Triple(Color.Black, HoloColors.WaveguideGreen, HoloColors.WaveguideGreen)
        OpticsProfile.TIER2_FULLCOLOR_2D -> Triple(HoloColors.BgCanvas, HoloColors.TacticalCyan, HoloColors.TacticalCyan)
        else -> Triple(HoloColors.BgCanvas, HoloColors.TextPrimary, HoloColors.BorderSubtle)
    }

    val isDeadState = hudModel != null && hudModel.deathState in listOf(
        DeathOverlayState.DYING,
        DeathOverlayState.DEAD_OUTSIDE_SPAWN,
        DeathOverlayState.RESPAWN_COUNTING,
        DeathOverlayState.RESPAWN_PAUSED
    )

    // Red halo or green border for death state / outer box wrapper
    val outerBoxModifier = if (isDeadState) {
        val infiniteTransition = rememberInfiniteTransition(label = "death_halo")
        val haloAlpha by infiniteTransition.animateFloat(
            initialValue = 0.3f,
            targetValue = 0.7f,
            animationSpec = infiniteRepeatable(
                animation = tween(625, easing = LinearEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "halo_alpha"
        )
        if (currentOptics == OpticsProfile.TIER2_WAVEGUIDE_GREEN) {
            modifier.fillMaxSize().background(containerBg).border(4.dp, HoloColors.WaveguideGreen)
        } else {
            modifier.fillMaxSize().background(containerBg).border(16.dp, HoloColors.DangerCrimson.copy(alpha = haloAlpha))
        }
    } else {
        modifier.fillMaxSize().background(containerBg)
    }

    Box(modifier = outerBoxModifier) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(12.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // --- 1. TOP SLOT ---
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Top-Left: Self HP bar
                    val infiniteTransition = rememberInfiniteTransition(label = "low_hp_breathe")
                    val hpAlpha by if (hudModel?.lowHp == true) {
                        infiniteTransition.animateFloat(
                            initialValue = 0.4f,
                            targetValue = 1.0f,
                            animationSpec = infiniteRepeatable(
                                animation = tween(1250, easing = FastOutSlowInEasing),
                                repeatMode = RepeatMode.Reverse
                            ),
                            label = "hp_breathe"
                        )
                    } else {
                        remember { mutableStateOf(1.0f) }
                    }

                    Surface(
                        modifier = Modifier.alpha(hpAlpha),
                        shape = RoundedCornerShape(8.dp),
                        color = HoloColors.SurfaceCard,
                        border = BorderStroke(1.dp, if (hudModel?.lowHp == true) HoloColors.DangerCrimson else borderTint)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = HoloIcons.HeartPulse,
                                contentDescription = null,
                                tint = if (hudModel?.lowHp == true) HoloColors.DangerCrimson else contentTint,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "${hudModel?.hp ?: 100}%",
                                color = if (hudModel?.lowHp == true) HoloColors.DangerCrimson else contentTint,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold
                            )
                            LinearProgressIndicator(
                                progress = { (hudModel?.hp ?: 100) / 100f },
                                modifier = Modifier.width(80.dp).height(6.dp),
                                color = if (hudModel?.lowHp == true) HoloColors.DangerCrimson else contentTint,
                                trackColor = HoloColors.BorderSubtle
                            )
                        }
                    }

                    // Top-Right: Self ammo (Strictly HIDE_ALL rule: 0 components, 0 icons, 0 prompt)
                    if (hudModel != null && hudModel.ammoPolicy != SelfAmmoHudPolicy.HIDE_ALL) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = HoloColors.SurfaceCard,
                            border = BorderStroke(1.dp, if (hudModel.lowAmmoWarn) HoloColors.AlertAmber else borderTint)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = HoloIcons.AmmoBox,
                                    contentDescription = null,
                                    tint = if (hudModel.lowAmmoWarn) HoloColors.AlertAmber else contentTint,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = hudModel.ammo?.let { "$it" } ?: "---",
                                    color = if (hudModel.lowAmmoWarn) HoloColors.AlertAmber else contentTint,
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }

                // OOB countdown bar (ONLY DEAD 1..4 hides, SPAWN_PROTECTED never hides)
                val isDead = hudModel?.dead == true || isDeadState
                if (hudModel?.oob == true && !isDead) {
                    val oobSecs = hudModel.oobRemainDs / 10.0
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(6.dp),
                        color = HoloColors.DangerCrimson.copy(alpha = 0.85f),
                        border = BorderStroke(1.dp, HoloColors.DangerCrimson)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(imageVector = HoloIcons.Warning, contentDescription = null, tint = Color.White, modifier = Modifier.size(14.dp))
                            Text(
                                text = if (hudModel.oobRemainDs > 0) "越界警告: ${oobSecs}s" else "越界已锁定 (RULE_LOCKED)",
                                color = Color.White,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }

            // --- 2. MIDDLE CORE SLOT (Modifier.weight(1f).fillMaxWidth()) ---
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                if (hudModel == null) {
                    TacticalCard(
                        modifier = Modifier.widthIn(max = 320.dp),
                        borderColor = HoloColors.BorderSubtle,
                        containerColor = HoloColors.SurfaceCard
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(imageVector = HoloIcons.Radar, contentDescription = null, tint = HoloColors.TacticalCyan, modifier = Modifier.size(36.dp))
                            Text(
                                text = "等待战术 HUD 信号或单机试玩",
                                color = HoloColors.TextSecondary,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Medium
                            )
                            Button(
                                onClick = onStartSoloPractice,
                                colors = ButtonDefaults.buttonColors(containerColor = HoloColors.TacticalGreen),
                                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp)
                            ) {
                                Icon(imageVector = HoloIcons.Play, contentDescription = null, tint = HoloColors.BgCanvas, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(text = "启动单机免建房快速试玩", color = HoloColors.BgCanvas, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                } else if (isDeadState) {
                    val promptText = HudTextCatalog.resolveChinese(hudModel.textId, hudModel.respawnOrProtectRemainS)
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = promptText.ifEmpty { "已阵亡" },
                            color = if (currentOptics == OpticsProfile.TIER2_WAVEGUIDE_GREEN) HoloColors.WaveguideGreen else HoloColors.TextPrimary,
                            fontSize = 26.sp,
                            fontWeight = FontWeight.Bold
                        )
                        if (hudModel.respawnOrProtectRemainS > 0) {
                            Text(
                                text = "剩余: ${hudModel.respawnOrProtectRemainS}s",
                                color = if (currentOptics == OpticsProfile.TIER2_WAVEGUIDE_GREEN) HoloColors.WaveguideGreen else HoloColors.AlertAmber,
                                fontSize = 24.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                } else {
                    // Alive state: strictly 100% empty/transparent center for ±15° optical waveguide clarity
                }
            }

            // --- 3. BOTTOM SINGLE INTEGRATED SLOT ---
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // Slot 1: Minimal status badges (FlowRow prevents any 360dp horizontal overflow)
                if (hudModel != null) {
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (hudModel.offlineLocal) {
                            TacticalStatusPill(icon = HoloIcons.Radio, text = "离线续战", color = HoloColors.AlertAmber)
                        }
                        if (hudModel.gearTamper) {
                            TacticalStatusPill(icon = HoloIcons.ShieldAlert, text = "装备锁定", color = HoloColors.DangerCrimson)
                        }
                        if (hudModel.deathState == DeathOverlayState.SPAWN_PROTECTED) {
                            TacticalStatusPill(icon = HoloIcons.ShieldCheck, text = "复活保护 ${hudModel.respawnOrProtectRemainS}s", color = HoloColors.TacticalGreen)
                        }
                    }
                }

                // Slot 2: Collapsible simulation control panel (ONLY if transportKind == FAKE_SIMULATOR)
                if (transportKind == GearTransportKind.FAKE_SIMULATOR) {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(8.dp),
                        color = HoloColors.SurfaceCard,
                        border = BorderStroke(1.dp, HoloColors.BorderSubtle)
                    ) {
                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(imageVector = HoloIcons.Gamepad, contentDescription = null, tint = HoloColors.AlertAmber, modifier = Modifier.size(16.dp))
                                    Text(text = "模拟试射控制板", color = HoloColors.TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                }
                                IconButton(
                                    onClick = { simPanelCollapsed = !simPanelCollapsed },
                                    modifier = Modifier.size(24.dp)
                                ) {
                                    Icon(
                                        imageVector = if (simPanelCollapsed) HoloIcons.ChevronDown else HoloIcons.ChevronUp,
                                        contentDescription = null,
                                        tint = HoloColors.TextSecondary
                                    )
                                }
                            }

                            if (!simPanelCollapsed) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Button(
                                        onClick = onSimulateFire,
                                        modifier = Modifier.weight(1f).height(36.dp),
                                        colors = ButtonDefaults.buttonColors(containerColor = HoloColors.SurfaceElevated, contentColor = HoloColors.TacticalGreen),
                                        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 8.dp)
                                    ) {
                                        Text(text = "开火", fontSize = 12.sp, maxLines = 1, fontWeight = FontWeight.Bold)
                                    }
                                    Button(
                                        onClick = onSimulateHit,
                                        modifier = Modifier.weight(1f).height(36.dp),
                                        colors = ButtonDefaults.buttonColors(containerColor = HoloColors.SurfaceElevated, contentColor = HoloColors.DangerCrimson),
                                        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 8.dp)
                                    ) {
                                        Text(text = "受击", fontSize = 12.sp, maxLines = 1, fontWeight = FontWeight.Bold)
                                    }
                                    Button(
                                        onClick = onSimulateReload,
                                        modifier = Modifier.weight(1f).height(36.dp),
                                        colors = ButtonDefaults.buttonColors(containerColor = HoloColors.SurfaceElevated, contentColor = HoloColors.AlertAmber),
                                        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 8.dp)
                                    ) {
                                        Text(text = "换弹", fontSize = 12.sp, maxLines = 1, fontWeight = FontWeight.Bold)
                                    }
                                    Button(
                                        onClick = onSimulateUnplug,
                                        modifier = Modifier.weight(1f).height(36.dp),
                                        colors = ButtonDefaults.buttonColors(containerColor = HoloColors.SurfaceElevated, contentColor = HoloColors.TextSecondary),
                                        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 8.dp)
                                    ) {
                                        Text(text = "拔线", fontSize = 12.sp, maxLines = 1, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                    }
                }

                // Slot 3: Bottom action bar (3-tier optics filter + Return button)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        TacticalSegmentItem(
                            label = "正常",
                            selected = currentOptics == OpticsProfile.TIER0_PHONE_SIM,
                            accentColor = HoloColors.TacticalCyan,
                            onClick = { debugOpticsOverride = OpticsProfile.TIER0_PHONE_SIM },
                            modifier = Modifier.weight(1f)
                        )
                        TacticalSegmentItem(
                            label = "单绿",
                            selected = currentOptics == OpticsProfile.TIER2_WAVEGUIDE_GREEN,
                            accentColor = HoloColors.WaveguideGreen,
                            onClick = { debugOpticsOverride = OpticsProfile.TIER2_WAVEGUIDE_GREEN },
                            modifier = Modifier.weight(1f)
                        )
                        TacticalSegmentItem(
                            label = "全彩",
                            selected = currentOptics == OpticsProfile.TIER2_FULLCOLOR_2D,
                            accentColor = HoloColors.TacticalGreen,
                            onClick = { debugOpticsOverride = OpticsProfile.TIER2_FULLCOLOR_2D },
                            modifier = Modifier.weight(1f)
                        )
                    }

                    Button(
                        onClick = onExitHud,
                        colors = ButtonDefaults.buttonColors(containerColor = HoloColors.SurfaceElevated, contentColor = HoloColors.TextPrimary),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                    ) {
                        Icon(imageVector = HoloIcons.ArrowBack, contentDescription = null, tint = HoloColors.TextPrimary, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(text = "返回", fontSize = 12.sp, maxLines = 1, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}
