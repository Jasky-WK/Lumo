package com.qingjizhang.app.ui

import android.content.Intent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.qingjizhang.app.ui.components.*
import com.qingjizhang.app.ui.theme.*
import com.qingjizhang.app.util.Money
import com.qingjizhang.app.vm.AppViewModel
import com.qingjizhang.app.vm.InsightEvidence
import com.qingjizhang.app.vm.InsightItem
import com.qingjizhang.app.vm.TxnListSpec
import com.qingjizhang.app.vm.insightRangeText
import com.qingjizhang.app.vm.toast
import com.qingjizhang.app.ui.theme.ContShapes

/**
 * 洞察全文页（v2.39.0 · 总清单 §10）。
 *
 * 五段式：这个区间你花了什么 / 和上一期比哪里变了 / 时间上的三个规律 /
 * 可能记错的那几笔 / 能马上做的。
 *
 * 「分享」是这个页面存在的理由之一：厘米记账的洞察只有 App 内一句话，
 * 而一段能复制、能发给家人的文字，才是真的「有用」。
 */
@Composable
fun InsightScreen(
    vm: AppViewModel,
    onBack: () -> Unit,
    onDrillDown: (TxnListSpec) -> Unit,
    /** v2.96.0：「问一句」点结果进详情 */
    onOpenTxn: (Long) -> Unit
) {
    val report by vm.insightReport.collectAsStateWithLifecycle()
    val bundle by vm.statsBundle.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    val kind by vm.periodKind.collectAsStateWithLifecycle()
    val anchor by vm.anchor.collectAsStateWithLifecycle()
    val rangeStart by vm.rangeStart.collectAsStateWithLifecycle()
    val rangeEnd by vm.rangeEnd.collectAsStateWithLifecycle()

    /** 把引擎的「原始凭据」翻译成明细页规格 —— 只在 UI 层做，引擎不依赖 UI 包 */
    fun specOf(ev: InsightEvidence): TxnListSpec {
        val filter = if (ev.filter == 0) 1 else ev.filter
        return when (ev.kind) {
            // v2.86.1：分类证据的 id 可能是 0（未分类那一桶），走专门的未分类口径；
            // 否则 category(id = 0) 会被当成「没有分类条件」，点进去是整段时间的账单
            1 -> if (ev.id == 0L) {
                TxnListSpecs.uncategorized(kind, anchor, "", rangeStart, rangeEnd, filter)
            } else {
                TxnListSpecs.category(kind, anchor, ev.id, ev.name, "", rangeStart, rangeEnd, filter)
            }
            2 -> TxnListSpecs.tagInRange(kind, anchor, ev.name, filter, rangeStart, rangeEnd)
            3 -> TxnListSpecs.account(kind, anchor, ev.id, ev.name, "", rangeStart, rangeEnd, filter)
            4 -> TxnListSpecs.merchant(kind, anchor, ev.name, filter, rangeStart, rangeEnd)
            else -> TxnListSpecs.period(
                kind, anchor, ev.filter, title = "本期明细",
                rangeStart = rangeStart, rangeEnd = rangeEnd
            )
        }
    }

    // v2.65.0：顶栏钉住 + 模糊（原来是没有玻璃的实心栏，内容不会从它下面穿过）
    GlassPageScaffold(
        title = "洞察",
        onBack = onBack,
        actions = {
            IconAction(Icons.Rounded.Share, {
                val send = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_SUBJECT, "记账洞察 · ${bundle.period.label}")
                    putExtra(Intent.EXTRA_TEXT, report.fullText)
                }
                runCatching {
                    context.startActivity(Intent.createChooser(send, "分享洞察"))
                }
            })
        }
    ) { chromeTop ->
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = chromeTop, bottom = 40.dp)
        ) {
            // 概览三数字
            item {
                CardBox {
                    Column(Modifier.padding(horizontal = 15.dp, vertical = 14.dp)) {
                        Text(
                            bundle.period.label,
                            fontSize = TypeScale.caption,
                            color = Muted2
                        )
                        Spacer(Modifier.height(3.dp))
                        Text(
                            bundle.insightRangeText(),
                            fontSize = TypeScale.caption,
                            color = Muted2
                        )
                        Spacer(Modifier.height(12.dp))
                        Row(Modifier.fillMaxWidth()) {
                            listOf(
                                Triple("支出", bundle.expenseCents, Expense),
                                Triple("收入", bundle.incomeCents, Income),
                                Triple("结余", bundle.balanceCents, Primary)
                            ).forEachIndexed { i, (label, cents, color) ->
                                if (i > 0) Spacer(Modifier.width(8.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(label, fontSize = TypeScale.caption, color = Sub)
                                    Spacer(Modifier.height(2.dp))
                                    Text(
                                        Money.withSymbol(cents),
                                        fontSize = TypeScale.body,
                                        fontWeight = FontWeight.Bold,
                                        color = color,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                        Text(
                            "共 ${bundle.txnCount} 笔 · 日均 " + Money.withSymbol(bundle.avgPerDayCents) +
                                " · 口径：" + if (bundle.refundAsIncome) "退款计入收入" else "退款冲减支出",
                            fontSize = TypeScale.caption,
                            color = Muted2
                        )
                    }
                }
            }

            // v2.96.0：问一句 —— 入口从明细页搬到这里（底栏没有「账单」页，原入口走不到）
            item(key = "ask") {
                AskCard(vm = vm, onOpenTxn = onOpenTxn, modifier = Modifier.padding(top = 10.dp))
            }

            // 五段
            report.sections.forEach { sec ->
                item(key = "h-${sec.title}") {
                    Column(Modifier.padding(top = 20.dp, start = 4.dp, end = 4.dp)) {
                        Text(
                            sec.title,
                            fontSize = TypeScale.body,
                            fontWeight = FontWeight.Bold,
                            color = Ink
                        )
                        Spacer(Modifier.height(3.dp))
                        Text(sec.lead, fontSize = TypeScale.caption, color = Muted2)
                    }
                }
                if (sec.items.isEmpty()) {
                    item(key = "empty-${sec.title}") {
                        CardBox(Modifier.padding(top = 8.dp)) {
                            Text(
                                "这一段没有需要说明的。",
                                fontSize = TypeScale.sub,
                                color = Sub,
                                modifier = Modifier.fillMaxWidth().padding(15.dp)
                            )
                        }
                    }
                } else {
                    items(sec.items, key = { "${sec.title}-${it.ruleId}" }) { item ->
                        CardBox(Modifier.padding(top = 8.dp)) {
                            InsightFullRow(item) { ev -> onDrillDown(specOf(ev)) }
                        }
                    }
                }
            }

            item {
                Spacer(Modifier.height(18.dp))
                CardBox(Modifier.clickable {
                    clipboard.setText(AnnotatedString(report.fullText))
                    vm.toast("全文已复制")
                }) {
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 15.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconBadge(Icons.Rounded.ContentCopy, Primary, size = 30.dp, iconSize = 16.dp)
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                "复制全文",
                                fontSize = TypeScale.body,
                                fontWeight = FontWeight.SemiBold,
                                color = Ink
                            )
                            Text(
                                "纯文本，可以直接贴到聊天或备忘录里",
                                fontSize = TypeScale.caption,
                                color = Sub
                            )
                        }
                        Icon(Icons.Rounded.ChevronRight, null, tint = Muted2, modifier = Modifier.size(16.dp))
                    }
                }
                Spacer(Modifier.height(10.dp))
                Text(
                    "洞察全部在本地用规则算出（不联网、不上传）。共 ${report.items.size} 条，按影响从大到小排。",
                    fontSize = TypeScale.caption,
                    color = Muted2,
                    lineHeight = 17.sp,
                    modifier = Modifier.padding(horizontal = 4.dp)
                )
            }
        }
    }
}

/** 全文页里的一条：结论 + 依据 + 建议 + 下钻 */
@Composable
private fun InsightFullRow(item: InsightItem, onDrill: (InsightEvidence) -> Unit) {
    var expanded by remember(item.ruleId) { mutableStateOf(false) }
    val motion = LocalAppMotion.current
    // 箭头 180° 翻转（#13）：展开时朝上，收起时朝下
    val arrowDeg by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = motion.quick(220),
        label = "adviceArrow"
    )
    Column(Modifier.fillMaxWidth().padding(horizontal = 15.dp, vertical = 13.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                item.ruleId,
                fontSize = TypeScale.caption,
                fontWeight = FontWeight.Bold,
                color = Muted2,
                modifier = Modifier
                    .clip(ContShapes.of(Radius.xs))
                    .background(FieldBgAlt)
                    .padding(horizontal = 5.dp, vertical = 2.dp)
            )
            Spacer(Modifier.width(7.dp))
            Text(
                item.title,
                fontSize = TypeScale.body,
                fontWeight = FontWeight.SemiBold,
                color = Ink,
                lineHeight = 20.sp,
                modifier = Modifier.weight(1f)
            )
        }
        if (item.reason.isNotBlank()) {
            Spacer(Modifier.height(5.dp))
            Text(
                item.reason,
                fontSize = TypeScale.sub,
                color = Sub,
                lineHeight = 19.sp
            )
        }
        if (item.advice.isNotBlank()) {
            Spacer(Modifier.height(7.dp))
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(ContShapes.of(Radius.sm))
                    .background(PrimaryBg)
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.Top
            ) {
                Icon(
                    Icons.Rounded.Lightbulb,
                    null,
                    tint = Primary,
                    modifier = Modifier.size(14.dp).padding(top = 1.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    item.advice,
                    fontSize = TypeScale.caption,
                    color = Primary,
                    lineHeight = 17.sp,
                    // v2.95.0（#13 文本展开）：默认 3 行，点「展开」看全
                    maxLines = if (expanded) Int.MAX_VALUE else 3,
                    overflow = TextOverflow.Ellipsis
                )
            }
            // 超过 3 行才给展开入口：短句后面挂一个「展开」等于骗点击
            if (item.advice.length > 60) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(ContShapes.of(Radius.xs))
                        .clickable { expanded = !expanded }
                        .padding(top = 6.dp, end = 2.dp),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        if (expanded) "收起" else "展开",
                        fontSize = TypeScale.caption,
                        color = Primary
                    )
                    Icon(
                        Icons.Rounded.KeyboardArrowDown,
                        contentDescription = null,
                        tint = Primary,
                        modifier = Modifier.size(15.dp).rotate(arrowDeg)
                    )
                }
            }
        }
        item.evidence?.let { ev ->
            Spacer(Modifier.height(7.dp))
            Text(
                "查看相关账单 ›",
                fontSize = TypeScale.caption,
                fontWeight = FontWeight.SemiBold,
                color = Primary,
                modifier = Modifier
                    .clip(ContShapes.of(Radius.sm))
                    .clickable { onDrill(ev) }
                    .padding(vertical = 3.dp, horizontal = 2.dp)
            )
        }
    }
}
