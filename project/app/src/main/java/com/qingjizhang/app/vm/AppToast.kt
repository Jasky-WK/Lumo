package com.qingjizhang.app.vm

import kotlinx.coroutines.flow.MutableSharedFlow
import java.util.concurrent.atomic.AtomicLong

/**
 * v2.98.0 · **全 App 唯一的通知模型**。
 *
 * ## 为什么把三条通道并成一条
 * v2.97 之前这里有三条互不相干的通道：`_snack`（一句字符串）、`_undoEvent`（删除撤销）、
 * `_savedEntry`（刚记完一笔）。三条通道的差别其实只有「带不带动作」和「语气」，
 * 却逼着 UI 写三个 collector，也逼着后来每加一种提示就再加一条通道 —— 这就是「不统一」的根。
 *
 * 现在只有一条 [AppToast]：一句话 + 一个语气 + 一个可选动作。
 * **放在哪儿弹由 UI 决定**（首页 = 顶部液态玻璃胶囊，其它页 = 底部提示条），
 * 业务代码只管说「发生了什么」，不再关心它长在屏幕哪儿。
 *
 * ## 语气从哪来
 * 绝大多数调用点只有一句字符串，所以 [toastToneOf] 按文案猜语气：
 * 「失败 / 错误」→ 错误（红），「请… / 没有 / 不能 / 无法」→ 提醒（橙），其余 → 成功（绿）。
 * 需要精确控制的地方直接传 [ToastTone]。
 */
enum class ToastTone { Success, Info, Warn, Error }

/** 通知右侧的那个动作。null = 这条通知只是告知，没有可点的按钮 */
sealed interface ToastAction {
    /** 把刚删掉的这几笔从回收站拉回来（v2.40.0 · §8.7） */
    data class UndoDelete(val ids: List<Long>) : ToastAction

    /** 把随手记刚记的那一笔撤掉（v2.97.0：撤销只给随手记） */
    data class UndoQuickAdd(val txnId: Long) : ToastAction
}

data class AppToast(
    /** 全局自增，UI 拿它当 key —— 连着来两条时整条重建、计时重来，不会叠两层 */
    val id: Long,
    val text: String,
    val tone: ToastTone = ToastTone.Success,
    val action: ToastAction? = null,
    /** 动作按钮上的字；[action] 非空时才有意义 */
    val actionLabel: String = "撤销"
) {
    val hasAction: Boolean get() = action != null
}

private val noticeSeq = AtomicLong(1L)

/** 新通知的唯一 id（原子自增，任何线程都能安全调用） */
internal fun nextToastId(): Long = noticeSeq.incrementAndGet()

/** 按文案猜语气，见 [AppToast] 的说明 */
internal fun toastToneOf(text: String): ToastTone = when {
    text.contains("失败") || text.contains("错误") || text.contains("异常") -> ToastTone.Error
    text.startsWith("请") || text.startsWith("至少") || text.startsWith("给这") ||
        text.contains("没有") || text.contains("不能") || text.contains("不支持") ||
        text.contains("无法") || text.contains("不合法") || text.contains("不对") -> ToastTone.Warn
    // 只是指路、不是结果也不是拦路：给个中性的蓝 i
    text.contains("反馈") || text.contains("请到") || text.contains("手动打开") -> ToastTone.Info
    else -> ToastTone.Success
}

internal fun toastOf(
    text: String,
    tone: ToastTone = toastToneOf(text),
    action: ToastAction? = null,
    actionLabel: String = "撤销"
): AppToast = AppToast(nextToastId(), text, tone, action, actionLabel)

/**
 * 兼容层：让全工程两百多处 `_snack.emit("一句文案")` 一行不改就接进新通道。
 *
 * 成员 `emit(AppToast)` 不接受 String，所以这里不会和它打架；
 * 真要带动作 / 指定语气的地方写 `_snack.emit(toastOf(...))` 走成员函数。
 */
internal suspend fun MutableSharedFlow<AppToast>.emit(text: String) {
    emit(toastOf(text))
}
