package com.qingjizhang.app.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalContext
import androidx.navigation.NavHostController
import com.qingjizhang.app.data.AutoCapture
import com.qingjizhang.app.data.CaptureCenter
import com.qingjizhang.app.vm.AppViewModel
import com.qingjizhang.app.vm.openTxnList
import kotlinx.coroutines.flow.first

/**
 * v2.10.0：桌面小组件、提醒通知、桌面快捷方式带进来的动作，统一在这里落地。
 *
 * 原来这段逻辑写在 AppRoot 里（一个 900 行的 Compose 文件已经很长），
 * 抽出来只依赖 [nav] + [vm] + 两个回调，改落点时不用再翻主页面。
 *
 * ⚠️ 必须先等 NavController 挂上导航图再跳转：冷启动的头几帧只显示启动画面，
 * 此时 navigate 会抛「Navigation graph has not been set」。
 */
@Composable
internal fun WidgetActionsEffect(
    action: String?,
    actionCategoryId: Long,
    nav: NavHostController,
    vm: AppViewModel,
    /** 打开记一笔（带分类 id） */
    onQuickAdd: (Long) -> Unit,
    /** v2.13.0：把自动识别到的账目填进记一笔面板 */
    onCaptureDraft: (AutoCapture.Draft) -> Unit,
    /** v2.13.0：从别的 App 分享进来的文本 */
    sharedText: String? = null,
    onActionHandled: () -> Unit
) {
    // 桌面小组件「记一笔」「模板记账」「剩余预算」/ 周期提醒通知 / 桌面快捷方式点进来时，直接落到对应界面。
    //
    // F22：这里必须先等 NavController 挂上导航图再跳转。冷启动（例如从桌面「本月明细」快捷方式
    // 直接进 App）的头几帧只显示启动画面、上面的 `return` 让 NavHost 还没参与组合，
    // 此时直接 navigate 会抛 IllegalArgumentException「Navigation graph has not been set for NavController」。
    // 等到有回退栈条目（= NavHost 已组合并挂图）时再执行，动作本身不会丢。
    val context = LocalContext.current
    LaunchedEffect(action, actionCategoryId) {
        val pending = action ?: return@LaunchedEffect
        if (nav.currentDestination == null) {
            nav.currentBackStackEntryFlow.first()
        }
        when (pending) {
            "quick_add" -> {
                onQuickAdd(actionCategoryId)
                onActionHandled()
            }
            "recurring" -> {
                nav.navigate(Routes.RECURRING) { launchSingleTop = true }
                onActionHandled()
            }
            "budget" -> {
                // 剩余预算小组件点「未设置预算」：进设置页配预算（月度预算与自定义预算都在那儿）
                nav.navigate(Routes.SETTINGS) { launchSingleTop = true }
                onActionHandled()
            }
            // v2.9.0：自动备份提醒通知 → 备份管理页
            "backup" -> {
                nav.navigate(Routes.BACKUP) { launchSingleTop = true }
                onActionHandled()
            }
            // v2.10.0：剩余预算小组件（已设预算）→ 总览
            "overview" -> {
                nav.navigate(Routes.OVERVIEW) { launchSingleTop = true }
                onActionHandled()
            }
            // N42：桌面快捷方式「本月明细」→ 本月账单明细页
            "month_txns" -> {
                vm.openTxnList(TxnListSpecs.month(0, "本月 1 号以来"))
                onActionHandled()
            }
            // v2.13.0：点「识别到一笔」的通知 → 打开预填好的记一笔
            "capture" -> {
                CaptureCenter.load(context)
                CaptureCenter.latest()?.let(onCaptureDraft)
                onActionHandled()
            }
            // v2.13.0：从别的 App 分享文本过来 → 直接解析并预填（不进队列，用户就在眼前）
            "capture_share" -> {
                val text = sharedText.orEmpty()
                if (text.isNotBlank()) {
                    AutoCapture.parse(
                        AutoCapture.Input("", text, AutoCapture.Source.SHARE)
                    )?.let(onCaptureDraft)
                }
                onActionHandled()
            }
        }
    }
}
