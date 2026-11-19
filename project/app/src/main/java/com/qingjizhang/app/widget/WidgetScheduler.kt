package com.qingjizhang.app.widget

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import java.time.Instant
import java.time.ZoneId

/**
 * 小组件跨天刷新（v2.73.0）。
 *
 * `updatePeriodMillis` 的系统下限是 30 分钟，且刷新时刻由系统随机安排 —— 过了 0 点，
 * 桌面还挂着昨天的「今日支出」，最长要错半小时。这里每天 0:05 排一次本地闹钟，
 * 到点刷新组件并排下一天；同时接系统的日期 / 时间 / 时区变更广播，
 * 用户手动改时间或跨时区也能立刻纠正。
 *
 * 纯本地：AlarmManager + BroadcastReceiver，不申请任何新权限、不联网。
 * 重启后闹钟会丢，此时靠 `updatePeriodMillis` 的 30 分钟兜底（数据仍是准的，只是晚一点），
 * 下次打开 App 会重新排上。
 */
object WidgetScheduler {

    /** 0:05 触发：给「跨天前那几秒还在记账」留点余量，也避开 0 点的系统广播高峰 */
    private const val TICK_HOUR = 0
    private const val TICK_MINUTE = 5

    private const val REQ_TICK = 4201

    /**
     * 下一次刷新时刻：最近的「0:05」，已经过了就排明天。
     * 用 [java.time.LocalDate.plusDays] 而不是 +86400000，夏令时切换那天也不会错位。
     */
    fun nextTickAt(now: Long, zone: ZoneId = ZoneId.systemDefault()): Long {
        val zoned = Instant.ofEpochMilli(now).atZone(zone)
        val today = zoned.toLocalDate().atTime(TICK_HOUR, TICK_MINUTE).atZone(zone)
        val todayMillis = today.toInstant().toEpochMilli()
        if (todayMillis > now) return todayMillis
        return zoned.toLocalDate().plusDays(1)
            .atTime(TICK_HOUR, TICK_MINUTE)
            .atZone(zone)
            .toInstant()
            .toEpochMilli()
    }

    /** 排下一次；重复调用只会把已有的闹钟挪到新时刻（同 requestCode + FLAG_UPDATE_CURRENT） */
    fun schedule(context: Context, now: Long = System.currentTimeMillis()) {
        val am = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        runCatching {
            // setAndAllowWhileIdle 不需要 SCHEDULE_EXACT_ALARM 权限，Doze 下也会唤醒
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, nextTickAt(now), intent(context))
        }
    }

    fun cancel(context: Context) {
        val am = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        runCatching { am.cancel(intent(context)) }
    }

    private fun intent(context: Context): PendingIntent {
        val i = Intent(context, WidgetMidnightReceiver::class.java)
            .setAction(ACTION_TICK)
        var flags = PendingIntent.FLAG_UPDATE_CURRENT
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            flags = flags or PendingIntent.FLAG_IMMUTABLE
        }
        return PendingIntent.getBroadcast(context, REQ_TICK, i, flags)
    }

    internal const val ACTION_TICK = "com.qingjizhang.app.widget.TICK"
}

/**
 * 跨天 / 改时间 / 换时区时刷新所有小组件。
 * 三种触发合一：闹钟到点（[WidgetScheduler.ACTION_TICK]）+ 系统广播。
 */
class WidgetMidnightReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        // 刷新本身只是发 4 个 AppWidget 更新广播，很轻，不需要 goAsync
        WidgetRefresh.refresh(context)
        // 闹钟是一次性的，刷完立刻排下一天；系统广播顺带校正一次时间基准
        WidgetScheduler.schedule(context)
    }
}
