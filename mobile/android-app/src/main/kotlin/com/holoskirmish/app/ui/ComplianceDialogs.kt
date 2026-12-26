package com.holoskirmish.app.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.holoskirmish.app.ui.icons.HoloIcons
import com.holoskirmish.app.ui.theme.HoloColors

@Composable
fun ClosedVenueComplianceDialog(
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = HoloColors.SurfaceCard,
        shape = RoundedCornerShape(16.dp),
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = HoloIcons.ShieldAlert,
                    contentDescription = null,
                    tint = HoloColors.AlertAmber,
                    modifier = Modifier.size(24.dp)
                )
                Text(
                    text = "合法封闭场地使用与拆箱运输须知",
                    color = HoloColors.TextPrimary,
                    fontWeight = FontWeight.Bold,
                    fontSize = 18.sp
                )
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(text = "1. 本系统配合之红外对战发射器非仿真枪，仅限合法封闭场地内使用。", color = HoloColors.TextPrimary, fontSize = 14.sp)
                Text(text = "2. 户外运输及往返场馆途中，必须严格执行拆箱收纳、枪弹分离（如适用）规范。", color = HoloColors.TextPrimary, fontSize = 14.sp)
                Text(text = "3. 严格遵循人眼安全标准，严禁近距离对人眼直射发射端。", color = HoloColors.TextPrimary, fontSize = 14.sp)
                Spacer(modifier = Modifier.height(4.dp))
                Text(text = "请确认您已充分理解并承诺严格遵守上述安全与合规要求。", color = HoloColors.TextSecondary, fontSize = 13.sp, fontWeight = FontWeight.Medium)
            }
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                colors = ButtonDefaults.buttonColors(
                    containerColor = HoloColors.TacticalGreen,
                    contentColor = HoloColors.BgCanvas
                )
            ) {
                Text("我已阅读并同意", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("取消", color = HoloColors.TextSecondary)
            }
        }
    )
}

@Composable
fun PiplLocationPrivacyDialog(
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = HoloColors.SurfaceCard,
        shape = RoundedCornerShape(16.dp),
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = HoloIcons.Radar,
                    contentDescription = null,
                    tint = HoloColors.TacticalCyan,
                    modifier = Modifier.size(24.dp)
                )
                Text(
                    text = "PIPL 位置信息单独授权声明",
                    color = HoloColors.TextPrimary,
                    fontWeight = FontWeight.Bold,
                    fontSize = 18.sp
                )
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(text = "根据《个人信息保护法》（PIPL）要求，本应用特此告知并征求您对位置信息的单独授权：", color = HoloColors.TextPrimary, fontSize = 14.sp)
                Text(text = "• 仅用于局域网战术对局内实时阵位测算与越界判定；", color = HoloColors.TextSecondary, fontSize = 13.sp)
                Text(text = "• 0 云端上传、0 长期落盘存储；", color = HoloColors.TextSecondary, fontSize = 13.sp)
                Text(text = "• 赛事对局结束后所有定位数据立即自动清零。", color = HoloColors.TextSecondary, fontSize = 13.sp)
                Spacer(modifier = Modifier.height(4.dp))
                Text(text = "是否同意并授权本应用在对局期间使用位置服务？", color = HoloColors.TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Medium)
            }
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                colors = ButtonDefaults.buttonColors(
                    containerColor = HoloColors.TacticalGreen,
                    contentColor = HoloColors.BgCanvas
                )
            ) {
                Text("同意并授权", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("拒绝", color = HoloColors.DangerCrimson)
            }
        }
    )
}
