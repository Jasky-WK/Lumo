package com.qingjizhang.app.ui

import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.qingjizhang.app.ui.theme.*
import com.qingjizhang.app.util.Money

@Composable
internal fun HomeMonthSummary(
    month: Int,
    incomeCents: Long,
    expenseCents: Long,
    budgetCents: Long,
    budgetUsedCents: Long,
    onOverview: () -> Unit,
    onReceipt: () -> Unit
) {
    val detail = buildAnnotatedString {
        append("收")
        withStyle(SpanStyle(color = Income)) {
            append(amountText(incomeCents))
        }
        append(" 支")
        withStyle(SpanStyle(color = Expense)) {
            append(amountText(expenseCents))
        }
        if (budgetCents > 0L) {
            append(" 预算余")
            append(amountText((budgetCents - budgetUsedCents).coerceAtLeast(0L)))
        }
    }
    val balanceCents = incomeCents - expenseCents
    val balance = if (balanceCents < 0L) "−" + Money.withSymbol(-balanceCents) else Money.withSymbol(balanceCents)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .pointerInput(onOverview, onReceipt) {
                detectTapGestures(onTap = { onOverview() }, onLongPress = { onReceipt() })
            }
            .padding(horizontal = 4.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text("${month}月结余", fontSize = TypeScale.caption, color = Sub)
        Spacer(Modifier.width(6.dp))
        BasicText(
            text = balance,
            style = TextStyle(
                color = Ink,
                fontSize = TypeScale.title,
                fontWeight = FontWeight.SemiBold,
                fontFeatureSettings = "tnum"
            ),
            autoSize = TextAutoSize.StepBased(minFontSize = 11.sp, maxFontSize = TypeScale.title, stepSize = 1.sp),
            maxLines = 1
        )
        Spacer(Modifier.width(8.dp))
        BasicText(
            text = detail,
            style = TextStyle(fontSize = 10.sp, color = Sub),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            autoSize = TextAutoSize.StepBased(minFontSize = 8.sp, maxFontSize = 10.sp, stepSize = 1.sp),
            modifier = Modifier.weight(1f)
        )
        Icon(
            Icons.AutoMirrored.Rounded.KeyboardArrowRight,
            contentDescription = "查看总览",
            tint = Chevron,
            modifier = Modifier.size(15.dp)
        )
    }
}
