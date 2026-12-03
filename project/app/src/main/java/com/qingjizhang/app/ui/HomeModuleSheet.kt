package com.qingjizhang.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.qingjizhang.app.ui.components.IconAction
import com.qingjizhang.app.ui.theme.CardWhite
import com.qingjizhang.app.ui.theme.Ink
import com.qingjizhang.app.ui.theme.Muted
import com.qingjizhang.app.ui.theme.Radius
import com.qingjizhang.app.ui.theme.Sub
import com.qingjizhang.app.ui.theme.Sub2
import com.qingjizhang.app.ui.theme.Track
import com.qingjizhang.app.ui.theme.TypeScale
import com.qingjizhang.app.vm.AppViewModel
import com.qingjizhang.app.vm.canNudge
import com.qingjizhang.app.vm.nudgeHomeModule
import com.qingjizhang.app.vm.resetHomeModules
import com.qingjizhang.app.vm.setHomeModuleVisible
import kotlinx.coroutines.launch
import com.qingjizhang.app.ui.theme.ContShapes

/**
 * v2.68.0 · **首页模块的排序 / 显隐面板**。
 *
 * 为什么不再用长按拖动：卡只有 160dp 宽，长按之后还要精确横移，中间和外层横向滚动抢手势；
 * 而且一屏只看得到两张，排在第 5 位的模块得先滑过去才能拖。
 *
 * 换成竖排列表 + 上下箭头（和「账户类型管理」同一个套路）：行高 52dp、箭头 38dp 热区，
 * 六个模块一屏全看见，点一下换一位，不用滑、不会误触。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun HomeModuleSheet(
    vm: AppViewModel,
    /** 当前功能开着、首页上真的画得出来的模块 id —— 面板只列这些 */
    among: Set<String>,
    onDismiss: () -> Unit
) {
    val order by vm.homeModuleOrder.collectAsStateWithLifecycle()
    val hidden by vm.homeModuleHidden.collectAsStateWithLifecycle()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()

    fun close() {
        scope.launch { sheetState.hide() }.invokeOnCompletion { onDismiss() }
    }

    // 面板里按「用户排的顺序」列出，功能关掉的（应收应付 / 借贷被开关关掉时）根本不进列表
    val rows = order.mapNotNull { id -> HomeModule.of(id)?.takeIf { it.id in among } }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = CardWhite
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 20.dp)
        ) {
            Text("首页模块", fontSize = TypeScale.title, fontWeight = FontWeight.Bold, color = Ink)
            Spacer(Modifier.height(4.dp))
            Text(
                "上下箭头调整顺序，眼睛图标控制首页是否显示。顺序与显隐跨账本共用。",
                fontSize = TypeScale.caption,
                color = Sub,
                lineHeight = 17.sp
            )
            Spacer(Modifier.height(10.dp))

            rows.forEachIndexed { i, m ->
                val isHidden = m.id in hidden
                Row(
                    Modifier
                        .fillMaxWidth()
                        .height(52.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(moduleAccent(m))
                    )
                    Spacer(Modifier.width(11.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            m.label,
                            fontSize = TypeScale.body,
                            fontWeight = FontWeight.SemiBold,
                            color = if (isHidden) Muted else Ink,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            when {
                                isHidden -> "首页不显示"
                                i == 0 -> "排在第 1 位"
                                else -> "第 " + (i + 1) + " 位"
                            },
                            fontSize = TypeScale.caption,
                            color = if (isHidden) Muted else Sub2
                        )
                    }

                    val up = canNudge(order, m.id, -1, among)
                    val down = canNudge(order, m.id, 1, among)
                    IconAction(
                        Icons.Rounded.KeyboardArrowUp,
                        { if (up) vm.nudgeHomeModule(m.id, -1, among) },
                        tint = if (up) Sub2 else Track,
                        size = 20.dp,
                        contentDescription = "上移"
                    )
                    IconAction(
                        Icons.Rounded.KeyboardArrowDown,
                        { if (down) vm.nudgeHomeModule(m.id, 1, among) },
                        tint = if (down) Sub2 else Track,
                        size = 20.dp,
                        contentDescription = "下移"
                    )
                    IconAction(
                        if (isHidden) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                        { vm.setHomeModuleVisible(m.id, isHidden) },
                        tint = if (isHidden) Track else Sub,
                        size = 19.dp,
                        contentDescription = if (isHidden) "在首页显示" else "在首页隐藏"
                    )
                }
            }

            Spacer(Modifier.height(6.dp))
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center
            ) {
                Text(
                    "恢复默认顺序",
                    fontSize = TypeScale.caption,
                    fontWeight = FontWeight.SemiBold,
                    color = Sub,
                    modifier = Modifier
                        .clip(ContShapes.of(Radius.sm))
                        .clickable {
                            vm.resetHomeModules()
                            close()
                        }
                        .padding(horizontal = 12.dp, vertical = 9.dp)
                )
            }
        }
    }
}
