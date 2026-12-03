package com.qingjizhang.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircleOutline
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.qingjizhang.app.data.Txn
import com.qingjizhang.app.ui.components.IconBadge
import com.qingjizhang.app.ui.theme.CardWhite
import com.qingjizhang.app.ui.theme.Expense
import com.qingjizhang.app.ui.theme.FieldBg
import com.qingjizhang.app.ui.theme.Ink
import com.qingjizhang.app.ui.theme.Line
import com.qingjizhang.app.ui.theme.Primary
import com.qingjizhang.app.ui.theme.Radius
import com.qingjizhang.app.ui.theme.Sub
import com.qingjizhang.app.ui.theme.Sub2
import com.qingjizhang.app.ui.theme.Track
import com.qingjizhang.app.ui.theme.TypeScale
import com.qingjizhang.app.util.DateFmt
import com.qingjizhang.app.util.Money
import com.qingjizhang.app.vm.AppViewModel
import com.qingjizhang.app.ui.theme.ContShapes

/**
 * v2.16.2：补账户。
 *
 * 傻瓜模式不强制选账户，记下的账 accountId = 0：金额进了收支统计与预算，
 * 但没进任何账户余额。首页那条「有 N 笔支出没选账户」点进来就是这里——
 * 逐笔选一个账户即可，选完这笔从列表里消失，全部补完给一句完成提示。
 */
@Composable
fun UnassignedAccountScreen(
    vm: AppViewModel,
    onDismiss: () -> Unit
) {
    val list by vm.unassignedExpenseTxns.collectAsStateWithLifecycle()
    val accounts by vm.accounts.collectAsStateWithLifecycle()
    val accountTypes by vm.accountTypes.collectAsStateWithLifecycle()
    val categories by vm.categories.collectAsStateWithLifecycle()
    val balances by vm.balances.collectAsStateWithLifecycle()
    val balanceOf = remember(balances) { balances.associate { it.account.id to it.balanceCents } }
    val catById = remember(categories) { categories.associateBy { it.id } }

    var picking by remember { mutableStateOf<Txn?>(null) }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(
            Modifier.fillMaxSize().padding(horizontal = 0.dp),
            contentAlignment = Alignment.BottomCenter
        ) {
            Surface(
                Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(topStart = Radius.lg, topEnd = Radius.lg),
                color = CardWhite
            ) {
                Column(Modifier.navigationBarsPadding()) {
                    // 拖动条
                    Box(Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 6.dp), contentAlignment = Alignment.Center) {
                        Box(
                            Modifier
                                .size(width = 38.dp, height = 4.dp)
                                .clip(ContShapes.of(Radius.xs))
                                .background(Track)
                        )
                    }

                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text("补账户", fontSize = TypeScale.title, fontWeight = FontWeight.Bold, color = Ink)
                            Text(
                                if (list.isEmpty()) "都补完了，账户余额已经对上"
                                else "这 ${list.size} 笔支出还没挂账户，补上才会算进账户余额",
                                fontSize = TypeScale.caption,
                                color = Sub
                            )
                        }
                        Text(
                            "关闭",
                            fontSize = TypeScale.body,
                            color = Primary,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier
                                .clickable(onClick = onDismiss)
                                .padding(vertical = 6.dp)
                        )
                    }

                    if (list.isEmpty()) {
                        Column(
                            Modifier.fillMaxWidth().padding(vertical = 40.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(
                                Icons.Rounded.CheckCircleOutline,
                                contentDescription = null,
                                tint = Primary,
                                modifier = Modifier.size(40.dp)
                            )
                            Spacer(Modifier.height(10.dp))
                            Text("没有待补账户的账", fontSize = TypeScale.body, color = Sub2)
                        }
                    } else {
                        LazyColumn(Modifier.fillMaxWidth().heightIn(max = 420.dp)) {
                            items(list, key = { it.id }) { t ->
                                UnassignedRow(
                                    txn = t,
                                    name = catTitleName(catById[t.categoryId], catById) ?: "支出",
                                    onPick = { picking = t }
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                }
            }
        }

        // ⚠️ v2.37.1：这个「选账户」弹窗**必须组合在 Dialog 里面**。
        // 写在 `Dialog { }` 外面时它其实组合在主窗口里，`AppDialog` 会判定
        // 「我在主窗口」→ 走玻璃浮层 → 浮层画在主 Window 上，被本页这个全屏对话框
        // 窗口整个盖住：看得见、点不动。放进 Dialog 内容里才会被判定为独立窗口，
        // 改走系统 Dialog（独立窗口，层级正确）。
        picking?.let { t ->
            AccountPickerDialog(
                show = true,
                accounts = accounts,
                typeList = accountTypes,
                selectedId = 0L,
                balanceOf = balanceOf,
                onDismiss = { picking = null },
                onPick = { acc ->
                    vm.assignTxnAccount(t, acc.id)
                    picking = null
                }
            )
        }
    }
}

@Composable
private fun UnassignedRow(
    txn: Txn,
    name: String,
    onPick: () -> Unit
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onPick)
            .padding(horizontal = 18.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconBadge(
            categoryIcon(null, name) ?: Icons.Rounded.MoreHoriz,
            categoryColor(null, name),
            size = 34.dp,
            iconSize = 17.dp,
            radius = 17.dp
        )
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(
                name,
                fontSize = TypeScale.body,
                color = Ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                DateFmt.friendly(txn.dateMillis) + if (txn.note.isNotBlank()) " · " + txn.note else "",
                fontSize = TypeScale.caption,
                color = Sub,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(Modifier.width(10.dp))
        Column(horizontalAlignment = Alignment.End) {
            Text(
                "¥" + Money.text(txn.amountCents),
                fontSize = TypeScale.body,
                fontWeight = FontWeight.SemiBold,
                color = Expense
            )
            Text("选账户 ›", fontSize = TypeScale.caption, color = Primary)
        }
    }
}
