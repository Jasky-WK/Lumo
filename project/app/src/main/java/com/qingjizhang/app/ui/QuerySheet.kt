package com.qingjizhang.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.qingjizhang.app.data.LedgerQuery
import com.qingjizhang.app.ui.components.AppChip
import com.qingjizhang.app.ui.components.AppDialog
import com.qingjizhang.app.ui.components.ChipSize
import com.qingjizhang.app.ui.components.ChipTone
import com.qingjizhang.app.ui.theme.FieldBg
import com.qingjizhang.app.ui.theme.Ink
import com.qingjizhang.app.ui.theme.Primary
import com.qingjizhang.app.ui.theme.Radius
import com.qingjizhang.app.ui.theme.Sub
import com.qingjizhang.app.ui.theme.TypeScale
import com.qingjizhang.app.ui.theme.ContShapes
import com.qingjizhang.app.util.Money
import com.qingjizhang.app.vm.AppViewModel
import java.time.LocalDate

/**
 * v2.95.0 · 「问一句」：本机自然语言查询的输入与结果。
 *
 * 纯规则、不联网（见 [LedgerQuery]）。所以这个弹窗的定位是**快捷筛账**，
 * 不是聊天助手：不问它开放问题，只认那 8 类问法。
 *
 * 为什么把示例问法做成 chip 而不是写一段帮助文字：
 * 规则查询的失败率取决于「用户会不会说」—— 摆 4 个能问的句子，比解释一遍语法有效得多。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun QuerySheet(
    vm: AppViewModel,
    onOpenTxn: (Long) -> Unit,
    onDismiss: () -> Unit
) {
    val categories by vm.categories.collectAsStateWithLifecycle()
    val txns by vm.txns.collectAsStateWithLifecycle()
    val net by vm.netWorth.collectAsStateWithLifecycle()

    var input by remember { mutableStateOf("") }
    var parsed by remember { mutableStateOf<LedgerQuery.Query?>(null) }
    var answer by remember { mutableStateOf<LedgerQuery.Answer?>(null) }

    fun run() {
        val q = LedgerQuery.parse(input, LocalDate.now(), categories) ?: return
        parsed = q
        answer = if (q.metric == LedgerQuery.Metric.BALANCE) {
            LedgerQuery.Answer(
                headline = "净资产 ¥" + Money.text(net.netCents),
                sub = "总资产 ¥" + Money.text(net.assetsCents) +
                    " · 总负债 ¥" + Money.text(net.debtsCents),
                txns = emptyList()
            )
        } else {
            LedgerQuery.answer(q, txns)
        }
    }

    AppDialog(
        onDismissRequest = onDismiss,
        keyboard = true,
        title = { Text("问一句", fontSize = TypeScale.title, fontWeight = FontWeight.Bold) },
        text = {
            Column {
                // 输入框：走 FieldBg + 圆角，和全站输入框同一套皮
                BasicTextField(
                    value = input,
                    onValueChange = { input = it },
                    singleLine = true,
                    textStyle = TextStyle(fontSize = TypeScale.body, color = Ink),
                    cursorBrush = SolidColor(Primary),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(ContShapes.of(Radius.field))
                        .background(FieldBg)
                        .padding(horizontal = 12.dp, vertical = 11.dp)
                )

                Spacer(Modifier.height(10.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(
                        "上个月花了多少",
                        "这个月吃饭花了多少",
                        "最近7天支出",
                        "今年收入多少",
                        "最大一笔支出",
                        "这个月几笔",
                        "余额还有多少"
                    ).forEach { sample ->
                        AppChip(
                            text = sample,
                            tone = ChipTone.Field,
                            size = ChipSize.Small,
                            onClick = {
                                input = sample
                                run()
                            }
                        )
                    }
                }

                answer?.let { a ->
                    Spacer(Modifier.height(14.dp))
                    Text(
                        a.headline,
                        fontSize = TypeScale.title,
                        fontWeight = FontWeight.Bold,
                        color = Ink
                    )
                    if (a.sub.isNotBlank()) {
                        Spacer(Modifier.height(3.dp))
                        Text(a.sub, fontSize = TypeScale.caption, color = Sub)
                    }
                    if (a.txns.isNotEmpty()) {
                        Spacer(Modifier.height(8.dp))
                        // 只列前 5 笔：这里是「看一眼钱花哪了」，不是明细页
                        a.txns.forEach { t ->
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .clip(ContShapes.of(Radius.sm))
                                    .clickable { onOpenTxn(t.id); onDismiss() }
                                    .padding(vertical = 6.dp, horizontal = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    t.note.ifBlank { "未填备注" },
                                    fontSize = TypeScale.caption,
                                    color = Ink,
                                    modifier = Modifier.weight(1f)
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    "¥" + Money.text(LedgerQuery.effectiveCents(t)),
                                    fontSize = TypeScale.caption,
                                    fontWeight = FontWeight.Bold,
                                    color = Ink
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { run() },
                enabled = input.isNotBlank()
            ) {
                Text("查", fontWeight = FontWeight.Bold, color = Primary)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("关闭", color = Sub)
            }
        }
    )
}
