package com.qingjizhang.app.vm

import com.qingjizhang.app.data.AnomalyDetector
import com.qingjizhang.app.data.ArAp
import com.qingjizhang.app.data.ArApDirection
import com.qingjizhang.app.data.MonthCloseInfo
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * 通知中心（v2.39.0 · 总清单 §9）。
 *
 * 以前通知散在五个地方、各长各的：周期补记卡片、未选账户黄条、异常账单卡片、提示条、系统通知。
 * 启动后第一眼看到的往往是「补记了 N 笔」「3 笔没选账户」「2 条可能记错」三块全宽卡片，
 * **而用户最想看的结余被推到两屏以下**。也没有总量感 —— 不知道「还有几件事要处理」。
 *
 * 现在合成一个铃铛 + 一个面板 + 三个分级。**不建表**：全部从已有 Flow 派生，
 * 处置状态（已读 / 忽略 / 撤销）记在 prefs 里，账单删了通知自然消失。
 */
internal enum class NoticeLevel(val label: String) {
    /** 需要动手做的，按条计入角标 */
    TODO("待办"),

    /** 需要确认一下的，按条计入角标 */
    REMIND("提醒"),

    /** 只是顺带告诉你，不计角标（否则角标常年是红的，就没人看了） */
    FIND("发现")
}

internal data class AppNotice(
    /** 稳定标识：prefs 里记「已读」用它 */
    val key: String,
    val level: NoticeLevel,
    val title: String,
    val detail: String,
    /** 主操作文字；null = 只能看 */
    val action: String? = null,
    /** 主操作码，UI 负责翻译成具体行为 */
    val actionCode: String = "",
    /** 次要操作文字（撤销 / 忽略） */
    val secondary: String? = null,
    val secondaryCode: String = "",
    /** 跳转用（异常账单的账单 id） */
    val txnId: Long = 0L,
    /** 异常账单的忽略键 */
    val anomalyKey: String = ""
) {
    /** 计入角标的才需要提醒 */
    val counts: Boolean get() = level != NoticeLevel.FIND
}

// ---------------- 操作码（UI 与 VM 的约定，改这里要同步 NotificationPanel） ----------------
internal object NoticeAction {
    const val CATCHUP_UNDO = "catchup_undo"
    const val CATCHUP_DISMISS = "catchup_dismiss"
    const val UNASSIGNED = "unassigned"      // 去补账户
    const val ANOMALY_VIEW = "anomaly_view"  // 查看某笔
    const val ANOMALY_IGNORE = "anomaly_ignore"
    const val RECURRING = "recurring"
    const val INSIGHT = "insight"
    /** v2.43.0：月末结账 —— 去本月账单里补空档的那几天 */
    const val MONTH_CLOSE = "month_close"

    /** v2.49.0：往来款挂太久 —— 去应收应付列表 */
    const val ARAP_DUE = "arap_due"

    /** v2.49.0：还没设月度预算 / 数据体检有异常 —— 都去设置页 */
    const val SETUP = "setup"
    const val INTEGRITY = "integrity"
}

/** 往来款「挂太久」的门槛：记了整整一个月还没结清 */
internal const val AR_AP_STALE_DAYS = 30L

/**
 * 通知的输入快照（v2.43.0）。
 *
 * 加月末结账时 combine 的输入变成 5 路，四层的 `Triple` 嵌套读起来没人看得懂，
 * 换成一个小 data class：字段名就是语义，加一路只加一个字段。
 */
/**
 * 通知的「附加输入」（v2.49.0）。
 *
 * 加往来款 / 体检 / 首次配置之后，combine 的输入到了 8 路，再嵌 Triple 就没人看得懂了。
 * 这里把后加的四路收成一个对象，主流程只多 combine 一次。
 */
internal data class NoticeExtras(
    val monthClose: MonthCloseInfo? = null,
    val arAp: List<ArAp> = emptyList(),
    val integrityHealthy: Boolean = true,
    val setupNeeded: Boolean = false
)

internal data class NoticeInputs(
    val catchUp: Int,
    val unassigned: Int,
    val anomalies: List<AnomalyDetector.Flag>,
    val insights: List<InsightItem>
)

/**
 * 组装通知列表。
 *
 * 分级规则：
 * - **待办**：周期补记（可撤销）、未选账户（必须补）
 * - **提醒**：异常账单、预算预警（来自洞察 D1/D2）
 * - **发现**：洞察的结构 / 对比 / 节奏结论，最多 3 条
 *
 * @param acked 已经「全部已读」过的 key 集合；已读的条目仍然显示（待办还是要做的），
 *        只是不再计入角标。
 */
internal fun buildNotices(
    catchUpCount: Int,
    unassignedCount: Int,
    anomalies: List<AnomalyDetector.Flag>,
    insights: List<InsightItem>,
    acked: Set<String> = emptySet(),
    /** v2.43.0：月末结账提醒（判定在 [com.qingjizhang.app.data.MonthClose]，这里只负责文案与分级） */
    monthClose: MonthCloseInfo? = null,
    /** v2.49.0：未结清的往来款（判定「超过 [AR_AP_STALE_DAYS] 天」在这里做，纯函数便于单测） */
    arAp: List<ArAp> = emptyList(),
    /** v2.49.0：数据体检是否正常（false 才出一条待办） */
    integrityHealthy: Boolean = true,
    /** v2.49.0：新用户还没设任何预算 */
    setupNeeded: Boolean = false,
    /** 判断账龄用，单测可注入 */
    today: LocalDate = LocalDate.now(),
    zone: ZoneId = ZoneId.systemDefault()
): List<AppNotice> {
    val out = mutableListOf<AppNotice>()

    // ---- 待办 ----
    if (catchUpCount > 0) {
        out += AppNotice(
            key = "catchup:$catchUpCount",
            level = NoticeLevel.TODO,
            title = "已自动补记 $catchUpCount 笔周期账单",
            detail = "补错了可以撤销，规则会回到补记前",
            action = "撤销",
            actionCode = NoticeAction.CATCHUP_UNDO,
            secondary = "知道了",
            secondaryCode = NoticeAction.CATCHUP_DISMISS
        )
    }
    if (unassignedCount > 0) {
        out += AppNotice(
            key = "unassigned:$unassignedCount",
            level = NoticeLevel.TODO,
            title = "有 $unassignedCount 笔支出没选账户",
            detail = "金额已计入统计，但没进任何账户余额",
            action = "去补",
            actionCode = NoticeAction.UNASSIGNED
        )
    }

    // v2.49.0：数据体检（待办）。正常时不出现 —— 这条只在真的查出悬空引用时才有意义，
    // 平时挂在面板里只会让人以为「是不是坏了」。
    if (!integrityHealthy) {
        out += AppNotice(
            key = "integrity",
            level = NoticeLevel.TODO,
            title = "数据体检有异常",
            detail = "可能有个别账单 / 预算指向了已删除的记录，去设置页跑一次体检看看",
            action = "去设置",
            actionCode = NoticeAction.INTEGRITY
        )
    }
    // v2.49.0：还没配预算（待办）。只提醒一次「没设预算」，
    // 不催别的 —— 新用户最容易被一堆引导劝退。
    if (setupNeeded) {
        out += AppNotice(
            key = "setup:budget",
            level = NoticeLevel.TODO,
            title = "还没设月度预算",
            detail = "设一个上限，首页会按天算「今天还能花多少」",
            action = "去设置",
            actionCode = NoticeAction.SETUP
        )
    }

    // ---- 提醒 ----
    // v2.43.0：月末结账。放在提醒级（不是待办）—— 空档那几天可能真的没花钱，
    // 不应该像「3 笔没选账户」那样硬性计入要做的清单。
    monthClose?.let { m ->
        out += AppNotice(
            key = "monthclose:${m.monthKey}",
            level = NoticeLevel.REMIND,
            title = "「${m.label}」还有 ${m.missingDays} 天一笔没记",
            detail = "月末了。如果只是忘了记，点开本月账单补上；那几天本来就没花钱就忽略这条",
            action = "看本月账单",
            actionCode = NoticeAction.MONTH_CLOSE
        )
    }
    // v2.49.0：往来款挂太久。应收应付是「还没真正发生的钱」，不计余额也不进账单流，
    // 一旦忘了就永远想不起来 —— 这正是最该由通知接管的一类。
    // 门槛 30 天而不是「到期日」：表里没有约定期限字段（见 ArAp 的注释），
    // 记了整整一个月还没结清，就可以问一句了。
    val stale = arAp.filter { it.status == com.qingjizhang.app.data.ArApStatus.PENDING }
        .filter { it.amountCents - it.settledCents > 0L }
        .filter {
            val day = Instant.ofEpochMilli(it.dateMillis).atZone(zone).toLocalDate()
            java.time.temporal.ChronoUnit.DAYS.between(day, today) >= AR_AP_STALE_DAYS
        }
    if (stale.isNotEmpty()) {
        val recv = stale.filter { it.direction == ArApDirection.RECEIVABLE }
            .sumOf { it.amountCents - it.settledCents }
        val pay = stale.filter { it.direction == ArApDirection.PAYABLE }
            .sumOf { it.amountCents - it.settledCents }
        val parts = buildList {
            if (recv > 0L) add("待收 ¥" + com.qingjizhang.app.util.Money.text(recv))
            if (pay > 0L) add("待还 ¥" + com.qingjizhang.app.util.Money.text(pay))
        }
        out += AppNotice(
            key = "arap:${stale.size}",
            level = NoticeLevel.REMIND,
            title = "有 ${stale.size} 笔往来款挂了一个多月",
            detail = parts.joinToString(" · ") + "，还没结清",
            action = "看往来款",
            actionCode = NoticeAction.ARAP_DUE
        )
    }
    anomalies.take(3).forEach { f ->
        out += AppNotice(
            key = "anomaly:${f.key}",
            level = NoticeLevel.REMIND,
            title = f.title,
            detail = f.detail,
            action = "查看",
            actionCode = NoticeAction.ANOMALY_VIEW,
            secondary = "忽略",
            secondaryCode = NoticeAction.ANOMALY_IGNORE,
            txnId = f.txnIds.firstOrNull() ?: 0L,
            anomalyKey = f.key
        )
    }
    insights.filter { it.ruleId == "D1" || it.ruleId == "D2" }.forEach { item ->
        out += AppNotice(
            key = "insight:${item.ruleId}",
            level = NoticeLevel.REMIND,
            title = item.title,
            detail = item.reason,
            action = "看洞察",
            actionCode = NoticeAction.INSIGHT
        )
    }

    // ---- 发现（不计角标）----
    insights.filter { it.group == InsightGroup.STRUCTURE || it.group == InsightGroup.COMPARE || it.group == InsightGroup.RHYTHM }
        .take(3)
        .forEach { item ->
            out += AppNotice(
                key = "find:${item.ruleId}",
                level = NoticeLevel.FIND,
                title = item.title,
                detail = item.reason,
                action = "看洞察",
                actionCode = NoticeAction.INSIGHT
            )
        }

    return out
}

/** 角标数：未读的待办 + 提醒条数（发现类永远不计） */
internal fun badgeCount(notices: List<AppNotice>, acked: Set<String>): Int =
    notices.count { it.counts && it.key !in acked }
