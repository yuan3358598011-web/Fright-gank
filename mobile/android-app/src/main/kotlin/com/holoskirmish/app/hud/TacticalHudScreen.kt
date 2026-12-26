package com.holoskirmish.app.hud

import androidx.compose.animation.core.*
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
import com.holoskirmish.core.ports.*

@Composable
fun TacticalHudScreen(
    hudModel: TacticalHudModel?,
    modifier: Modifier = Modifier
) {
    var debugOpticsOverride by remember { mutableStateOf<OpticsProfile?>(null) }
    val currentOptics = debugOpticsOverride ?: hudModel?.opticsProfile ?: OpticsProfile.TIER0_PHONE_SIM

    // Optical filter container background & tint
    val (containerBg, contentTint, borderTint) = when (currentOptics) {
        OpticsProfile.TIER2_WAVEGUIDE_GREEN -> Triple(Color.Black, Color(0xFF00FF66), Color(0xFF00FF66))
        OpticsProfile.TIER2_FULLCOLOR_2D -> Triple(Color(0xFF0A0A12), Color(0xFF00E5FF), Color(0xFF00E5FF))
        else -> Triple(Color.Transparent, Color.White, Color.Cyan)
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(containerBg)
    ) {
        // 1. Alive State & Death State Overlays
        if (hudModel != null) {
            val isDeadState = hudModel.deathState in listOf(
                DeathOverlayState.DYING,
                DeathOverlayState.DEAD_OUTSIDE_SPAWN,
                DeathOverlayState.RESPAWN_COUNTING,
                DeathOverlayState.RESPAWN_PAUSED
            )

            // Red halo for death states (<= 0.8 Hz breathing or solid)
            if (isDeadState) {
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
                val promptText = HudTextCatalog.resolveChinese(hudModel.textId, hudModel.respawnOrProtectRemainS)

                if (currentOptics == OpticsProfile.TIER2_WAVEGUIDE_GREEN) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .border(4.dp, Color(0xFF00FF66))
                            .padding(24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = promptText.ifEmpty { "已阵亡" },
                                color = Color(0xFF00FF66),
                                fontSize = 24.sp,
                                fontWeight = FontWeight.Bold
                            )
                            if (hudModel.respawnOrProtectRemainS > 0) {
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(
                                    text = "剩余: ${hudModel.respawnOrProtectRemainS}s",
                                    color = Color(0xFF00FF66),
                                    fontSize = 24.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                } else {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .border(18.dp, Color.Red.copy(alpha = haloAlpha)),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            modifier = Modifier.padding(32.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = promptText.ifEmpty { "已阵亡" },
                                color = Color.White,
                                fontSize = 28.sp,
                                fontWeight = FontWeight.Bold
                            )
                            if (hudModel.respawnOrProtectRemainS > 0) {
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(
                                    text = "剩余: ${hudModel.respawnOrProtectRemainS}s",
                                    color = Color.Yellow,
                                    fontSize = 24.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                }
            } else {
                // Central core (±15° / center 40%x40%) strictly clean and transparent.
                // We keep center empty and render perimeter items in 4 corners/edges.

                // Top-Left: Self HP bar
                val infiniteTransition = rememberInfiniteTransition(label = "low_hp_breathe")
                val hpAlpha by if (hudModel.lowHp) {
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

                Box(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(16.dp)
                        .alpha(hpAlpha)
                        .background(Color.Black.copy(alpha = 0.6f), RoundedCornerShape(8.dp))
                        .border(1.dp, if (hudModel.lowHp) Color.Red else borderTint, RoundedCornerShape(8.dp))
                        .padding(12.dp)
                ) {
                    Column {
                        Text(
                            text = "生命值: ${hudModel.hp}%",
                            color = if (hudModel.lowHp) Color.Red else contentTint,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        LinearProgressIndicator(
                            progress = { hudModel.hp / 100f },
                            modifier = Modifier.width(120.dp).height(8.dp),
                            color = if (hudModel.lowHp) Color.Red else contentTint,
                            trackColor = Color.DarkGray,
                        )
                    }
                }

                // Top-Right: Self ammo count (Strictly HIDE_ALL rule: 0 components, 0 icons, 0 prompt)
                if (hudModel.ammoPolicy != SelfAmmoHudPolicy.HIDE_ALL) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(16.dp)
                            .background(Color.Black.copy(alpha = 0.6f), RoundedCornerShape(8.dp))
                            .border(1.dp, if (hudModel.lowAmmoWarn) Color.Yellow else borderTint, RoundedCornerShape(8.dp))
                            .padding(12.dp)
                    ) {
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                text = "弹药",
                                color = contentTint.copy(alpha = 0.7f),
                                fontSize = 12.sp
                            )
                            Text(
                                text = hudModel.ammo?.let { "$it" } ?: "---",
                                color = if (hudModel.lowAmmoWarn) Color.Yellow else contentTint,
                                fontSize = 20.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                // Top-Center: OOB countdown (DEAD 1..4 hides OOB completely; SPAWN_PROTECTED alive state NEVER hides OOB)
                val isDead = hudModel.dead || isDeadState
                if (hudModel.oob && !isDead) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .padding(top = 16.dp)
                            .background(Color.Red.copy(alpha = 0.8f), RoundedCornerShape(8.dp))
                            .padding(horizontal = 16.dp, vertical = 8.dp)
                    ) {
                        val oobSecs = hudModel.oobRemainDs / 10.0
                        Text(
                            text = if (hudModel.oobRemainDs > 0) "⚠️ 越界警告: ${oobSecs}s" else "🚫 越界已锁定 (RULE_LOCKED)",
                            color = Color.White,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                // Bottom-Center: Minimal badges (OFFLINE_LOCAL / GEAR_TAMPER / SPAWN_PROTECTED)
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (hudModel.offlineLocal) {
                        BadgeView("断网本地续战 (OFFLINE_LOCAL)", Color.Magenta)
                    }
                    if (hudModel.gearTamper) {
                        BadgeView("装备异常/断连锁定 (GEAR_TAMPER)", Color.Red)
                    }
                    if (hudModel.deathState == DeathOverlayState.SPAWN_PROTECTED) {
                        BadgeView("复活保护中: ${hudModel.respawnOrProtectRemainS}s", Color.Green)
                    }
                }
            }
        } else {
            // Waiting for HUD data
            Text(
                text = "等待战术 HUD 信号...",
                color = Color.Gray,
                fontSize = 18.sp,
                modifier = Modifier.align(Alignment.Center)
            )
        }

        // Debug Optical Filter Switcher Bar (Bottom-Start)
        Row(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(16.dp)
                .background(Color.Black.copy(alpha = 0.7f), RoundedCornerShape(8.dp))
                .padding(8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilterButton("正常", currentOptics == OpticsProfile.TIER0_PHONE_SIM) {
                debugOpticsOverride = OpticsProfile.TIER0_PHONE_SIM
            }
            FilterButton("单绿波导", currentOptics == OpticsProfile.TIER2_WAVEGUIDE_GREEN) {
                debugOpticsOverride = OpticsProfile.TIER2_WAVEGUIDE_GREEN
            }
            FilterButton("全彩2D", currentOptics == OpticsProfile.TIER2_FULLCOLOR_2D) {
                debugOpticsOverride = OpticsProfile.TIER2_FULLCOLOR_2D
            }
        }
    }
}

@Composable
private fun BadgeView(text: String, color: Color) {
    Box(
        modifier = Modifier
            .background(color.copy(alpha = 0.3f), RoundedCornerShape(16.dp))
            .border(1.dp, color, RoundedCornerShape(16.dp))
            .padding(horizontal = 12.dp, vertical = 6.dp)
    ) {
        Text(
            text = text,
            color = Color.White,
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium
        )
    }
}

@Composable
private fun FilterButton(text: String, selected: Boolean, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        colors = ButtonDefaults.buttonColors(
            containerColor = if (selected) Color.Cyan else Color.DarkGray,
            contentColor = if (selected) Color.Black else Color.White
        ),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
    ) {
        Text(text = text, fontSize = 12.sp)
    }
}
