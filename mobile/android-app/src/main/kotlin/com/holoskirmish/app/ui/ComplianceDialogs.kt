package com.holoskirmish.app.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun ClosedVenueComplianceDialog(
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(text = "合法封闭场地使用与拆箱运输须知", fontWeight = FontWeight.Bold, fontSize = 18.sp)
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(text = "1. 本系统配合之激光对抗装备非仿真枪，仅限合法封闭场地内使用。")
                Text(text = "2. 户外运输及往返场馆途中，必须严格执行拆箱收纳、枪弹分离（如适用）规范。")
                Text(text = "3. 严格遵循人眼安全标准，严禁近距离对人眼直射发射端。")
                Text(text = "请确认您已充分理解并承诺严格遵守上述安全与合规要求。")
            }
        },
        confirmButton = {
            Button(onClick = onConfirm) {
                Text("我已阅读并同意")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("取消")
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
        title = {
            Text(text = "PIPL 位置信息单独授权声明", fontWeight = FontWeight.Bold, fontSize = 18.sp)
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(text = "根据《个人信息保护法》（PIPL）要求，本应用特此告知并征求您对位置信息的单独授权：")
                Text(text = "• 仅用于局域网战术对局内实时阵位测算与越界判定；")
                Text(text = "• 0 云端上传、0 长期落盘存储；")
                Text(text = "• 赛事对局结束后所有定位数据立即自动清零。")
                Text(text = "是否同意并授权本应用在对局期间使用位置服务？")
            }
        },
        confirmButton = {
            Button(onClick = onConfirm) {
                Text("同意并授权")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("拒绝")
            }
        }
    )
}
