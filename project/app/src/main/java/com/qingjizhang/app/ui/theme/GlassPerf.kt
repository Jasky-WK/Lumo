package com.qingjizhang.app.ui.theme

import android.content.SharedPreferences
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.platform.LocalContext

/**
 * 玻璃的三级性能档（v2.22.0，抄自厘米记账 07 §2 的「不可逆终态」思路）。
 *
 * 我们 v2.17.1 引入 Backdrop 真折射后，降级只看**系统 API 等级**
 * （≥31 有 RenderEffect、≥33 有 RuntimeShader），完全不看**这台机器扛不扛得住**。
 * 低端机上玻璃底栏掉帧，比缺任何功能都致命，所以补一个运行时自适应：
 *
 * - [Full]：blur + 折射 + 色散，全能力。
 * - [LensOff]：只留 blur，关掉折射与色散。RuntimeShader 每帧要全屏采样一次，
 *   是最贵的一环；关掉后仍有「糊 + 半透膜」，观感降一档但不脏。
 * - [Fake]：玻璃整体退回实心卡片（等同于用户的「减弱视觉效果」开关）。
 *
 * **三条铁律**（照抄厘米记账，每条都是踩过的坑）：
 * 1. **只降不升**。性能档是终态，一旦降档本次运行内不回头——否则会在临界值上
 *    反复横跳，用户看到的是「玻璃一会儿有一会儿没有」，比一直卡更糟。
 * 2. **连续两个窗口才降**。单个窗口超阈值可能是偶发（后台同步、系统弹窗），
 *    必须连续命中才认为真有问题。
 * 3. **结果落盘**。下次启动直接从这个档开始，不重新试探。
 */
enum class GlassPerf {
    Full,
    LensOff,
    Fake;

    /** 本次运行内是否还允许对背后内容做折射采样 */
    val allowLens: Boolean get() = this == Full
}

val LocalGlassPerf = staticCompositionLocalOf { GlassPerf.Full }

private const val PREF_PERF = "glass_perf_level"

/** 单帧超过这个时长算「慢帧」（60Hz 预算 16.7ms，留 2.3ms 余量给系统抖动） */
private const val SLOW_FRAME_NS = 19_000_000L

/** 一个统计窗口的帧数。60 帧 ≈ 1 秒，足够过滤偶发，又不会反应太慢 */
private const val WINDOW_FRAMES = 60

/** 窗口内慢帧占比超过这个值，判定该窗口「扛不住」 */
private const val SLOW_RATIO = 0.20f

/** 连续多少个「扛不住」的窗口才降档 */
private const val STRIKES_TO_DEGRADE = 2

/** 启动后先跳过的帧数：冷启动、主题切换、首屏布局这几秒的数据没有参考价值 */
private const val WARMUP_FRAMES = 90

@Stable
class GlassPerfState internal constructor(private val prefs: SharedPreferences) {

    var level by mutableStateOf(
        runCatching { GlassPerf.entries[prefs.getInt(PREF_PERF, 0).coerceIn(0, 2)] }
            .getOrDefault(GlassPerf.Full)
    )
        private set

    private var windowFrames = 0
    private var slowFrames = 0
    private var strikes = 0
    private var warmup = WARMUP_FRAMES

    /** 降到底之后就不用再统计了，直接停掉整个帧循环 */
    val observing: Boolean get() = level != GlassPerf.Fake

    fun onFrameDelta(deltaNanos: Long) {
        if (!observing) return
        // 负值/超大值都是异常帧（例如切后台回来），不计入
        if (deltaNanos <= 0L || deltaNanos > 200_000_000L) return
        if (warmup > 0) {
            warmup--
            return
        }
        windowFrames++
        if (deltaNanos > SLOW_FRAME_NS) slowFrames++
        if (windowFrames < WINDOW_FRAMES) return

        val ratio = slowFrames.toFloat() / windowFrames
        windowFrames = 0
        slowFrames = 0

        if (ratio <= SLOW_RATIO) {
            // 正常窗口要把连续计数清零，否则「卡一下—顺一下—卡一下」也会被累计成降档
            strikes = 0
            return
        }
        strikes++
        if (strikes < STRIKES_TO_DEGRADE) return
        strikes = 0

        val next = when (level) {
            GlassPerf.Full -> GlassPerf.LensOff
            GlassPerf.LensOff -> GlassPerf.Fake
            GlassPerf.Fake -> GlassPerf.Fake
        }
        level = next
        prefs.edit().putInt(PREF_PERF, next.ordinal).apply()
    }
}

@Composable
fun rememberGlassPerfState(): GlassPerfState {
    val context = LocalContext.current
    return remember {
        GlassPerfState(
            context.getSharedPreferences("glass_perf", android.content.Context.MODE_PRIVATE)
        )
    }
}

/**
 * 把每帧间隔喂给 [GlassPerfState]。挂在 AppRoot 一次即可。
 *
 * 用 `withFrameNanos` 而不是自己起 Choreographer：它天然跟 Compose 的帧节奏对齐，
 * 且降到底之后 [GlassPerfState.observing] 为 false，循环自己退出。
 */
@Composable
fun GlassPerfWatcher(state: GlassPerfState) {
    if (!state.observing) return
    LaunchedEffect(state) {
        var last = 0L
        while (state.observing) {
            withFrameNanos { now ->
                if (last != 0L) state.onFrameDelta(now - last)
                last = now
            }
        }
    }
}
