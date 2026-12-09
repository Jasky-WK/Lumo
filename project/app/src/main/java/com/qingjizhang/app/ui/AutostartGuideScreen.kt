package com.qingjizhang.app.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BatteryAlert
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.TaskAlt
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.qingjizhang.app.ui.components.CardBox
import com.qingjizhang.app.ui.components.GlassPageScaffold
import com.qingjizhang.app.ui.components.SectionTitle
import com.qingjizhang.app.ui.components.TipBanner
import com.qingjizhang.app.ui.theme.Ink
import com.qingjizhang.app.ui.theme.Primary
import com.qingjizhang.app.ui.theme.Sub
import com.qingjizhang.app.ui.theme.TypeScale

/**
 * v2.95.0 · **自启动 / 后台保活引导**（存根 05·P2）。
 *
 * 为什么需要：国产 ROM 默认把「锁屏后清后台」「自启动」关掉，周期账单的提醒就被掐了。
 * 我们**不能**（也不该）程序化去改这些开关 —— 那需要特殊权限，而且每个 ROM 的入口都不一样。
 * 所以做成一页静态说明：告诉用户去系统里点哪几层。
 *
 * 一个必须写在前面的事实：**关掉也不影响记账正确性**。
 * 周期账单是在每次打开 App 时补齐的（见周期记账页的说明），提醒只是锦上添花。
 * 把这句放最上面，用户就不会因为「不敢关」而焦虑，也不会以为这个 App 在偷偷跑后台。
 */
@Composable
fun AutostartGuideScreen(onBack: () -> Unit) {
    GlassPageScaffold(title = "自启动与提醒", onBack = onBack) { chromeTop ->
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(top = chromeTop, bottom = 96.dp)
                .padding(horizontal = 14.dp)
        ) {
            TipBanner(
                text = "这个 App 不联网、也不常驻后台。周期账单在每次打开时自动补齐，所以即使你把后台全关掉，账也不会记错 —— 关掉的只是「到点提醒你」。",
                icon = Icons.Rounded.TaskAlt
            )

            Spacer(Modifier.height(18.dp))
            SectionTitle("按你的手机品牌点进去")
            CardBox {
                Column(Modifier.padding(horizontal = 15.dp, vertical = 6.dp)) {
                    GuideRow("华为 / 荣耀", "设置 → 应用 → 应用启动管理 → 找到 Lumo → 关掉「自动管理」，勾上「允许自启动 / 允许关联启动 / 允许后台活动」")
                    GuideRow("小米 / 红米", "设置 → 应用设置 → 应用管理 → Lumo → 自启动 打开；省电策略设为「无限制」")
                    GuideRow("OPPO / 一加 / realme", "设置 → 电池 → 应用耗电管理 → Lumo → 允许后台运行；再在「自启动」里打开")
                    GuideRow("vivo / iQOO", "设置 → 电池 → 后台耗电管理 → Lumo → 允许后台高耗电；i管家 → 自启动 打开")
                    GuideRow("三星", "设置 → 电池 → 后台使用限制 → 从「休眠应用」里移除 Lumo")
                    GuideRow("原生 / Pixel", "设置 → 应用 → Lumo → 电池 → 设为「不受限制」")
                }
            }

            Spacer(Modifier.height(18.dp))
            SectionTitle("还要开两个系统权限")
            CardBox {
                Column(Modifier.padding(horizontal = 15.dp, vertical = 6.dp)) {
                    GuideRow("通知权限", "设置 → 通知 → Lumo → 允许通知。没有它，周期提醒发不出来（记账本身不受影响）")
                    GuideRow("精确闹钟", "Android 12 起提醒需要「闹钟与提醒」权限；设置 → 应用 → 特殊权限 → 闹钟与提醒 → 允许")
                }
            }

            Spacer(Modifier.height(16.dp))
            Row(Modifier.padding(start = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.NotificationsActive, null, tint = Primary, modifier = Modifier.width(16.dp))
                Spacer(Modifier.width(6.dp))
                Text(
                    "设置完可以回周期记账页，点「一键入账」验证一次",
                    fontSize = TypeScale.caption,
                    color = Sub
                )
            }
            Spacer(Modifier.height(8.dp))
            Row(Modifier.padding(start = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.BatteryAlert, null, tint = Sub, modifier = Modifier.width(16.dp))
                Spacer(Modifier.width(6.dp))
                Text(
                    "不建议为了提醒把「省电模式」整个关掉 —— 收益很小，代价是续航",
                    fontSize = TypeScale.caption,
                    color = Sub
                )
            }
        }
    }
}

@Composable
private fun GuideRow(brand: String, path: String) {
    Column(Modifier.padding(vertical = 9.dp)) {
        Text(brand, fontSize = TypeScale.body, fontWeight = FontWeight.SemiBold, color = Ink)
        Spacer(Modifier.height(3.dp))
        Text(path, fontSize = TypeScale.caption, color = Sub, lineHeight = 17.sp)
    }
}
