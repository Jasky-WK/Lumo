package com.qingjizhang.app.util

import android.content.Context
import android.os.Process
import android.os.SystemClock

/**
 * 启动耗时探针（v2.16.0 / P0-2）。
 *
 * 为什么需要它：Baseline Profile 能优化冷启动，但**先得有个数字**。
 * Macrobenchmark 要在电脑上接设备跑，日常开发/发版不会每次做；
 * 这里用 `Process.getStartElapsedRealtime()`（API 24+，从进程 fork 算起）
 * 记录三个点，写进 BootLog 的内存环形缓冲——用户「帮助 → 导出诊断日志」
 * 就能带出来，不用连电脑也能拿到真机数字。
 *
 * 三个点：
 * 1. [markFirstFrame] 首帧绘制完成（TTID 的近似值，含进程启动）
 * 2. [markDbReady]     数据库可用（含升级首启的整条迁移链）
 * 3. [markFullyDrawn]  首屏数据到位、主动调用 `reportFullyDrawn()`（TTFD 的近似值）
 *
 * 只记录、不阻塞、不上报：数值仅进本机日志。
 */
object StartupTrace {

    /** 进程启动到现在经过的毫秒（API 24+；异常时退回 0） */
    private fun sinceProcessStart(): Long = runCatching {
        SystemClock.elapsedRealtime() - Process.getStartElapsedRealtime()
    }.getOrDefault(0L)

    @Volatile private var firstFrameMs = -1L
    @Volatile private var dbReadyMs = -1L
    @Volatile private var fullyDrawnMs = -1L

    /** 首帧绘制完成（重复调用只记第一次） */
    fun markFirstFrame(context: Context) {
        if (firstFrameMs >= 0L) return
        firstFrameMs = sinceProcessStart()
        BootLog.log(context, "启动：首帧 ${firstFrameMs}ms")
    }

    /** 数据库可用（重复调用只记第一次） */
    fun markDbReady(context: Context) {
        if (dbReadyMs >= 0L) return
        dbReadyMs = sinceProcessStart()
        BootLog.log(context, "启动：数据库就绪 ${dbReadyMs}ms")
    }

    /** 首屏数据到位（重复调用只记第一次） */
    fun markFullyDrawn(context: Context) {
        if (fullyDrawnMs >= 0L) return
        fullyDrawnMs = sinceProcessStart()
        BootLog.log(context, "启动：首屏可交互 ${fullyDrawnMs}ms")
    }

    /** 最近一次首帧耗时（毫秒，未测到为 -1）；给「关于」页或排查时读 */
    val lastFirstFrameMs: Long get() = firstFrameMs
    val lastDbReadyMs: Long get() = dbReadyMs
    val lastFullyDrawnMs: Long get() = fullyDrawnMs

    /** 一句话摘要，便于贴到反馈里 */
    fun summary(): String = buildString {
        append("首帧 ")
        append(if (firstFrameMs >= 0) "${firstFrameMs}ms" else "未测到")
        append(" / 库就绪 ")
        append(if (dbReadyMs >= 0) "${dbReadyMs}ms" else "未测到")
        append(" / 可交互 ")
        append(if (fullyDrawnMs >= 0) "${fullyDrawnMs}ms" else "未测到")
    }
}
