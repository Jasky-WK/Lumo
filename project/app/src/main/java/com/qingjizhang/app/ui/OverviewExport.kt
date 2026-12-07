package com.qingjizhang.app.ui

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.qingjizhang.app.ui.components.*
import com.qingjizhang.app.ui.theme.*
import com.qingjizhang.app.util.shareFile
import com.qingjizhang.app.vm.AppViewModel
import com.qingjizhang.app.vm.exportExcel
import java.io.File
import com.qingjizhang.app.ui.theme.ContShapes

/**
 * v2.32.0：导出弹窗（原来在报表页底部的那块，现在挂到总览顶栏常驻）。
 *
 * 为什么提到顶栏：导出的范围**永远等于当前区间**，所以它不属于任何一个视图段——
 * 停在排行视图想导趋势图、停在日历想导 Excel，都是同一个入口。
 *
 * 两个动作：
 * - 保存图片：汇总卡（跟随当前区间），走 [MonthlyReportSheet] 预览后再存；
 * - 导出 Excel：直接出 .xlsx，出完在这里给「分享」，不用去文件管理器找。
 */
@Composable
internal fun ExportDialog(vm: AppViewModel, onDismiss: () -> Unit) {
    val stats by vm.reportStats.collectAsStateWithLifecycle()
    val lastExcel by vm.lastExcelPath.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var showCard by remember { mutableStateOf(false) }

    if (showCard) {
        // 两个浮层不同时存在：先关掉选择弹窗再开图片预览
        MonthlyReportSheet(vm = vm, stats = stats, onDismiss = { showCard = false })
        return
    }

    AppDialog(
        onDismissRequest = onDismiss,
        title = {
            Text("导出", fontSize = TypeScale.title, fontWeight = FontWeight.Bold, color = Ink)
        },
        text = {
            Column {
                Text(
                    stats.ledgerName + " · " + stats.title,
                    fontSize = TypeScale.caption,
                    color = Muted2
                )
                Spacer(Modifier.height(12.dp))
                ExportRow(
                    icon = Icons.Rounded.Image,
                    title = "保存汇总图片",
                    subtitle = "一张卡片，跟随当前区间",
                    color = Primary
                ) { showCard = true }
                Spacer(Modifier.height(8.dp))
                // v2.86.0：默认只导当前区间。以前一律全量，用户在 App 里看「今年」、
                // Excel 里还夹着去年，按时段求和永远比 App 多一截。
                ExportRow(
                    icon = Icons.Rounded.TableChart,
                    title = "导出 Excel · 当前区间",
                    subtitle = stats.title + " · 金额可求和",
                    color = Income
                ) {
                    vm.exportExcel(allTime = false)
                    Toast.makeText(context, "正在导出 Excel…", Toast.LENGTH_SHORT).show()
                }
                Spacer(Modifier.height(8.dp))
                ExportRow(
                    icon = Icons.Rounded.TableChart,
                    title = "导出 Excel · 全部时间",
                    subtitle = "整本账（含所有年份）",
                    color = Income
                ) {
                    vm.exportExcel(allTime = true)
                    Toast.makeText(context, "正在导出 Excel…", Toast.LENGTH_SHORT).show()
                }

                // v2.10.0：导完直接分享，不用再去文件管理器里找
                lastExcel?.let { path ->
                    Spacer(Modifier.height(14.dp))
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(ContShapes.of(Radius.md))
                            .background(FieldBgAlt)
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Rounded.Description, null, tint = Income, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(9.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                "上次导出",
                                fontSize = TypeScale.caption,
                                color = Sub
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                File(path).name,
                                fontSize = TypeScale.sub,
                                color = Ink,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Text(
                            "分享",
                            fontSize = TypeScale.sub,
                            fontWeight = FontWeight.SemiBold,
                            color = Primary,
                            modifier = Modifier
                                .clip(ContShapes.of(Radius.md))
                                .clickable {
                                    runCatching {
                                        shareFile(
                                            context,
                                            File(path),
                                            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                                            "分享账单表格"
                                        )
                                    }.onFailure {
                                        Toast.makeText(context, "分享失败：找不到文件", Toast.LENGTH_SHORT).show()
                                    }
                                }
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("关闭", color = Sub, fontWeight = FontWeight.SemiBold)
            }
        }
    )
}

@Composable
private fun ExportRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    color: Color,
    onClick: () -> Unit
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(ContShapes.of(Radius.md))
            .background(FieldBgAlt)
            .clickable { onClick() }
            .padding(horizontal = 12.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, null, tint = color, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(11.dp))
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = TypeScale.body, fontWeight = FontWeight.SemiBold, color = Ink)
            Spacer(Modifier.height(2.dp))
            Text(subtitle, fontSize = TypeScale.caption, color = Muted2)
        }
        Icon(Icons.Rounded.ChevronRight, null, tint = Chevron, modifier = Modifier.size(18.dp))
    }
}
