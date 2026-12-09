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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.qingjizhang.app.data.Category
import com.qingjizhang.app.data.LedgerQuery
import com.qingjizhang.app.data.Txn
import com.qingjizhang.app.ui.components.AppChip
import com.qingjizhang.app.ui.components.CardBox
import com.qingjizhang.app.ui.components.ChipSize
import com.qingjizhang.app.ui.components.ChipTone
import com.qingjizhang.app.ui.theme.ContShapes
import com.qingjizhang.app.ui.theme.FieldBg
import com.qingjizhang.app.ui.theme.Ink
import com.qingjizhang.app.ui.theme.Muted2
import com.qingjizhang.app.ui.theme.Primary
import com.qingjizhang.app.ui.theme.Radius
import com.qingjizhang.app.ui.theme.Sub
import com.qingjizhang.app.ui.theme.TypeScale
import com.qingjizhang.app.util.Money
import com.qingjizhang.app.vm.AppViewModel
import com.qingjizhang.app.vm.NetWorth
import java.time.LocalDate

/**
 * v2.96.0 · 洞察页顶部的「问一句」：本机自然语言查询 + 自由搜索。
 *
 * 为什么从明细页的弹窗搬到这里：
 * v2.95.0 把它做成了 `TxnListScreen` 右上角一颗 ✨，但底栏只有首页/账户/总览，
 * 没有「账单」这个页 —— 入口藏在二级页里，用户压根走不到。
 * 洞察页是「问这个区间怎么样」的地方，问一句本来就该在这儿。
 *
 * 输入即结果（没有「查」按钮）：这是个搜索框，不是表单。
 * 计算全在 `remember` 里跑，不写状态机 —— 输入变了重算一次就够。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AskCard(
    vm: AppViewModel,
    onOpenTxn: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val categories by vm.categories.collectAsStateWithLifecycle()
    val txns by vm.txns.collectAsStateWithLifecycle()
    val net by vm.netWorth.collectAsStateWithLifecycle()
    val keyboard = LocalSoftwareKeyboardController.current

    var input by remember { mutableStateOf("") }
    val answer = remember(input, txns, categories, net) {
        computeAnswer(input, categories, txns, net)
    }

    CardBox(modifier) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 15.dp, vertical = 14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Rounded.AutoAwesome,
                    contentDescription = null,
                    tint = Primary,
                    modifier = Modifier.size(15.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    "问一句",
                    fontSize = TypeScale.body,
                    fontWeight = FontWeight.SemiBold,
                    color = Ink
                )
                Spacer(Modifier.weight(1f))
                if (input.isNotBlank()) {
                    Text(
                        "清空",
                        fontSize = TypeScale.caption,
                        color = Sub,
                        modifier = Modifier
                            .clip(ContShapes.of(Radius.xs))
                            .clickable { input = "" }
                            .padding(horizontal = 6.dp, vertical = 4.dp)
                    )
                }
            }
            Spacer(Modifier.height(9.dp))
            // 占位符用「上个月花了多少」而不是「输入问题」——
            // 示例本身就是说明书，比一句「请输入问题」有用
            BasicTextField(
                value = input,
                onValueChange = { input = it },
                singleLine = true,
                textStyle = TextStyle(fontSize = TypeScale.body, color = Ink),
                cursorBrush = SolidColor(Primary),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { keyboard?.hide() }),
                decorationBox = { inner ->
                    if (input.isEmpty()) {
                        Text(
                            "上个月花了多少 · 也可以打商户名",
                            fontSize = TypeScale.body,
                            color = Muted2
                        )
                    }
                    inner()
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(ContShapes.of(Radius.field))
                    .background(FieldBg)
                    .padding(horizontal = 12.dp, vertical = 11.dp)
            )

            Spacer(Modifier.height(9.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                SAMPLES.forEach { sample ->
                    AppChip(
                        text = sample,
                        tone = ChipTone.Field,
                        size = ChipSize.Small,
                        onClick = { input = sample }
                    )
                }
            }

            answer?.let { a ->
                Spacer(Modifier.height(13.dp))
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
                    Spacer(Modifier.height(6.dp))
                    // 只列前 5 笔：这是「看一眼钱花哪了」，不是明细页
                    a.txns.forEach { t ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clip(ContShapes.of(Radius.sm))
                                .clickable { onOpenTxn(t.id) }
                                .padding(vertical = 7.dp, horizontal = 2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                t.note.ifBlank { "未填备注" },
                                fontSize = TypeScale.caption,
                                color = Ink,
                                maxLines = 1,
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
    }
}

private val SAMPLES = listOf(
    "上个月花了多少",
    "这个月吃饭花了多少",
    "最近7天支出",
    "最大一笔支出",
    "余额还有多少"
)

/**
 * 三种回答的分流顺序，顺序本身就是设计：
 * 1. 自由搜索先问一句 —— 能当关键词搜就别硬套一个规则（打「星巴克」不该回本月汇总）；
 * 2. 规则答（[LedgerQuery.answer]）；
 * 3. 余额单独取，金额来自 `netWorth` 而不是流水求和。
 */
private fun computeAnswer(
    raw: String,
    categories: List<Category>,
    txns: List<Txn>,
    net: NetWorth
): LedgerQuery.Answer? {
    if (raw.isBlank()) return null
    val today = LocalDate.now()
    LedgerQuery.freeSearch(raw, today, categories, txns)?.let { return it }
    val q = LedgerQuery.parse(raw, today, categories) ?: return null
    return if (q.metric == LedgerQuery.Metric.BALANCE) {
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
