package com.qingjizhang.app.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.qingjizhang.app.ui.theme.Ink
import com.qingjizhang.app.ui.theme.Sub
import com.qingjizhang.app.ui.theme.TypeScale

/**
 * v2.9.2：统一的「标题 + 说明 + 开关」行。
 *
 * 之前账户编辑页和记一笔的口径弹窗各写了一份，内边距与点击行为不一致：
 * - 账户编辑页：只有开关可点，左右 15dp / 上下 13dp；
 * - 记一笔：整行可点，无左右内边距 / 上下 11dp。
 *
 * 现在合成一个组件，用 [rowClickable] 与内边距参数表达差异；新代码优先整行可点（更好按）。
 */
@Composable
fun SwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    rowClickable: Boolean = true,
    horizontalPadding: Dp = 0.dp,
    verticalPadding: Dp = 11.dp,
    titleColor: Color = Ink
) {
    Row(
        modifier
            .fillMaxWidth()
            .then(if (rowClickable) Modifier.clickable { onCheckedChange(!checked) } else Modifier)
            .padding(horizontal = horizontalPadding, vertical = verticalPadding),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = TypeScale.body, color = titleColor)
            Spacer(Modifier.height(3.dp))
            Text(subtitle, fontSize = TypeScale.caption, color = Sub, lineHeight = 16.sp)
        }
        Spacer(Modifier.width(12.dp))
        ToggleSwitch(checked = checked, onChange = onCheckedChange)
    }
}
