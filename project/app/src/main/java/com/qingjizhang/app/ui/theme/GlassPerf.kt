package com.qingjizhang.app.ui.theme

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.SharedPreferences
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.Looper
import android.os.SystemClock
import android.view.FrameMetrics
import android.view.Window
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalContext
import java.lang.ref.WeakReference
import kotlin.math.ceil

/**
 * 玻璃的三级性能档（v2.22.0 引入，v2.22.2 按厘米记账 07 篇重写判定口径）。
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
 * **三条铁律**（照抄厘米记账 07 §2，每条都是踩过的坑）：
 * 1. **只降不升**。性能档是终态，一旦降档本次运行内不回头——否则会在临界值上
 *    反复横跳，用户看到的是「玻璃一会儿有一会儿没有」，比一直卡更糟。
 * 2. **连续两个中度窗口才降**（强证据窗口一窗即降）。
 * 3. **结果落盘**。下次启动直接从这个档开始，不重新试探。
 */
enum class GlassPerf(val label: String) {
    Full("完整（模糊 + 折射）"),
    LensOff("仅模糊（折射已关闭）"),
    Fake("纯色回退（降级终态）");

    /** 本次运行内是否还允许对背后内容做折射采样 */
    val allowLens: Boolean get() = this == Full
}

val LocalGlassPerf = staticCompositionLocalOf { GlassPerf.Full }

/**
 * 一个统计窗口的评估结论（对应 07 §4 的 `RuntimePerformanceEvaluator`）。
 *
 * 判定顺序严格照 07 §4：
 * ```
 * 1) 帧数 < 200        -> INSUFFICIENT
 * 2) 窗口时长 < 8000ms -> INSUFFICIENT
 * 3) 强证据            -> STRONG      （一窗即降）
 * 4) 中度掉帧          -> MODERATE    （连续 2 窗才降）
 * 5) p95 超标          -> NEUTRAL     （偶发长帧：GC / IO，打断连续计数）
 * 6) 其余              -> NORMAL
 * ```
 *
 * 注：07 文档里第 3 步的条件被记成了 `(jankRate < 0.12 || severeRate < 0.03) && ...`，
 * 按字面读「越流畅越降级」，与同节的迁移表（STRONG → APPLY_LOW）自相矛盾，
 * 应为反编译时取反方向的记录笔误。这里按**工程意图**实现：超阈值才算强证据。
 */
internal enum class PerfOutcome { INSUFFICIENT, STRONG, MODERATE, NEUTRAL, NORMAL }

private const val PREF_PERF = "glass_perf_level"

// ---------------- 阈值（07 §3 `RuntimePerformanceThresholds`，原值照抄） ----------------

/** jank 下限：18ms。60Hz 下实际取 max(2×16.67, 18) = 33.3ms */
private const val JANK_FLOOR_NS = 18_000_000L
private const val JANK_MULTIPLIER = 2.0f

/** severe 下限：36ms。60Hz 下 max(4×16.67, 36) = 66.7ms */
private const val SEVERE_FLOOR_NS = 36_000_000L
private const val SEVERE_MULTIPLIER = 4.0f

/** strong 证据的 p95 下限 */
private const val STRONG_P95_FLOOR_NS = 28_000_000L
private const val STRONG_P95_MULTIPLIER = 2.5f

/** 窗口最少帧数 / 最少时长 */
private const val MIN_ACTIVE_FRAMES = 200
private const val MIN_ACTIVE_SPAN_MS = 8_000L

/** 掉帧率门槛 */
private const val STRONG_JANK_RATE = 0.12f
private const val STRONG_SEVERE_RATE = 0.03f
private const val STRONG_SEVERE_ONLY_RATE = 0.04f
private const val MODERATE_JANK_RATE = 0.06f
private const val MODERATE_SEVERE_RATE = 0.015f
private const val NORMAL_P95_MULTIPLIER = 2.0f

/** 连续多少个中度窗口才降档 */
private const val MODERATE_WINDOWS_TO_DOWNGRADE = 2

/** 冷启动后丢弃的时长：开屏、迁移、首屏布局的数据没有参考价值 */
private const val WARMUP_AFTER_COLD_START_MS = 4_000L

/** 回前台丢弃时长（轮屏、切回来都要重新稳一下） */
private const val WARMUP_AFTER_RESUME_MS = 2_000L

/**
 * 交互冷却：距最后一次触摸超过这个时长的帧**不计入**。
 *
 * 这条容易被忽略，但它是整套监控成立的前提：用户不动屏幕时，App 本来就没帧要画，
 * 这时候的「帧耗时」既测不到真实负载，又会把偶发的一次 GC 放大成降级证据。
 * 只在「手刚碰过屏幕的 1 秒内」采样，测到的才是「用户正在操作时的流畅度」。
 */
private const val ACTIVE_INTERACTION_COOLDOWN_MS = 1_000L

/** 缓冲容量：8s @ 120Hz = 960 帧，4096 足够，且只占 32KB */
private const val BUFFER_CAPACITY = 4096

@Stable
class GlassPerfState internal constructor(private val prefs: SharedPreferences) {

    var level by mutableStateOf(
        runCatching { GlassPerf.entries[prefs.getInt(PREF_PERF, 0).coerceIn(0, 2)] }
            .getOrDefault(GlassPerf.Full)
    )
        private set

    private var strikes = 0

    /** 降到底之后就不用再统计了，监听器会自己停 */
    val observing: Boolean get() = level != GlassPerf.Fake

    /** 把评估结论喂进来（必须主线程调用，会改 State） */
    internal fun onOutcome(outcome: PerfOutcome) {
        if (!observing) return
        when (outcome) {
            // NEUTRAL 也要清零：偶发长帧打断「连续中度」的计时，这是他们的原设计
            PerfOutcome.INSUFFICIENT, PerfOutcome.NEUTRAL, PerfOutcome.NORMAL -> strikes = 0
            PerfOutcome.STRONG -> degrade()
            PerfOutcome.MODERATE -> {
                strikes++
                if (strikes >= MODERATE_WINDOWS_TO_DOWNGRADE) degrade()
            }
        }
    }

    private fun degrade() {
        strikes = 0
        val next = when (level) {
            GlassPerf.Full -> GlassPerf.LensOff
            GlassPerf.LensOff -> GlassPerf.Fake
            GlassPerf.Fake -> GlassPerf.Fake
        }
        level = next
        prefs.edit().putInt(PREF_PERF, next.ordinal).apply()
    }

    /** 设置页「重新检测性能」用：清掉落盘结论，回到 Full */
    fun redetect() {
        strikes = 0
        level = GlassPerf.Full
        prefs.edit().putInt(PREF_PERF, 0).apply()
    }
}

/**
 * 进程内单例。
 *
 * 为什么不做「每个调用点 remember 一个」：性能档是全局状态，AppRoot 拿它下发
 * `LocalGlassPerf`，设置页要拿它做「重新检测」。两处各自 remember 会得到两个
 * 互不相干的对象——设置页改档位，AppRoot 不知道，玻璃不会跟着变。
 */
private var perfSingleton: GlassPerfState? = null

/**
 * 只读当前落盘的玻璃性能档位（不建监听器、不做任何采样）。
 *
 * 给诊断日志用：用户反馈「掉帧 / 玻璃糊」时，第一件事就是确认他现在在哪一档。
 */
fun readGlassPerfLevel(context: Context): GlassPerf = runCatching {
    val prefs = context.applicationContext
        .getSharedPreferences("glass_perf", Context.MODE_PRIVATE)
    GlassPerf.entries[prefs.getInt(PREF_PERF, 0).coerceIn(0, GlassPerf.entries.size - 1)]
}.getOrDefault(GlassPerf.Full)

@Composable
fun rememberGlassPerfState(): GlassPerfState {
    val context = LocalContext.current
    return remember {
        perfSingleton ?: GlassPerfState(
            context.applicationContext.getSharedPreferences("glass_perf", Context.MODE_PRIVATE)
        ).also { perfSingleton = it }
    }
}

/**
 * 帧监控（07 §5.1）。
 *
 * **用 `Window.addOnFrameMetricsAvailableListener`，不用 `Choreographer` / `withFrameNanos`。**
 * v2.22.0 的第一版用的是 `withFrameNanos` 循环，那是个错误：它会**每帧主动请求下一帧**，
 * 让 App 永远进不了 idle —— 既费电，又等于「为了监控性能而自己制造负载」，测出来的
 * 数据还失真。FrameMetrics 是系统画完帧之后的**回调**，零主动开销。
 *
 * 指标索引：`8 = TOTAL_DURATION`、`9 = FIRST_DRAW_FRAME`、`12 = GPU_DURATION`（API 31+）。
 */
private class GlassFrameMonitor(
    activity: Activity,
    private val onOutcome: (PerfOutcome) -> Unit
) {
    private val activityRef = WeakReference(activity)
    private val main = Handler(Looper.getMainLooper())
    private val thread = HandlerThread("GlassPerf").apply { start() }
    private val handler = Handler(thread.looper)

    private var running = false
    private var lastInteractionMs = 0L
    private var warmupUntilMs = 0L

    // 环形缓冲 + 增量计数（07 §5.3 的 FrameStatsAggregator：O(1) 维护，只排序时 O(n log n)）
    private val durations = LongArray(BUFFER_CAPACITY)
    private var head = 0
    private var size = 0
    private var jankCount = 0
    private var severeCount = 0
    private var firstMs = -1L
    private var lastMs = -1L

    private var budgetNs = 1_000_000_000L / 60
    private var jankNs = JANK_FLOOR_NS
    private var severeNs = SEVERE_FLOOR_NS
    private var strongP95Ns = STRONG_P95_FLOOR_NS

    private val metricsListener = object : Window.OnFrameMetricsAvailableListener {
        override fun onFrameMetricsAvailable(
            window: Window,
            metrics: FrameMetrics,
            droppedReport: Int
        ) {
            if (!running) return
            // 首帧是特殊帧（含窗口创建），不参与统计
            if (metrics.getMetric(FrameMetrics.FIRST_DRAW_FRAME) == 1L) return
            // 系统丢过回调，说明这一段样本不连续，整窗作废更安全
            if (droppedReport > 0) return
            val total = metrics.getMetric(FrameMetrics.TOTAL_DURATION)
            // 回调与统计都在这个 HandlerThread 上，不需要额外加锁
            onFrame(total, SystemClock.elapsedRealtime())
        }
    }

    fun start(resume: Boolean) {
        val activity = activityRef.get() ?: return
        val now = SystemClock.elapsedRealtime()
        warmupUntilMs = now + if (resume) WARMUP_AFTER_RESUME_MS else WARMUP_AFTER_COLD_START_MS
        // 触摸冷却从这个时刻起算：刚启动时用户还没碰屏幕，不该立刻开始判定
        lastInteractionMs = now
        readRefreshRate(activity)
        resetWindow()
        running = true
        runCatching {
            activity.window.addOnFrameMetricsAvailableListener(metricsListener, handler)
        }
    }

    fun stop() {
        running = false
        val activity = activityRef.get() ?: return
        runCatching { activity.window.removeOnFrameMetricsAvailableListener(metricsListener) }
    }

    fun shutdown() {
        stop()
        runCatching { thread.quitSafely() }
    }

    fun notifyInteraction() {
        lastInteractionMs = SystemClock.elapsedRealtime()
    }

    private fun readRefreshRate(activity: Activity) {
        val hz = runCatching {
            if (Build.VERSION.SDK_INT >= 30) activity.display?.refreshRate
            else @Suppress("DEPRECATION") activity.windowManager.defaultDisplay.refreshRate
        }.getOrNull() ?: 60f
        val safe = if (hz in 30f..240f) hz else 60f
        budgetNs = (1_000_000_000f / safe).toLong()
        jankNs = maxOf((budgetNs * JANK_MULTIPLIER).toLong(), JANK_FLOOR_NS)
        severeNs = maxOf((budgetNs * SEVERE_MULTIPLIER).toLong(), SEVERE_FLOOR_NS)
        strongP95Ns = maxOf((budgetNs * STRONG_P95_MULTIPLIER).toLong(), STRONG_P95_FLOOR_NS)
    }

    private fun resetWindow() {
        head = 0
        size = 0
        jankCount = 0
        severeCount = 0
        firstMs = -1L
        lastMs = -1L
    }

    private fun onFrame(totalNs: Long, nowMs: Long) {
        // 预热期 / 非交互期的帧直接丢
        if (totalNs <= 0L || nowMs < warmupUntilMs) return
        if (nowMs - lastInteractionMs > ACTIVE_INTERACTION_COOLDOWN_MS) return

        if (size == BUFFER_CAPACITY) {
            // 环形覆盖：减去被挤掉那一帧的计数，保证计数与窗口内样本一致
            val old = durations[head]
            if (old >= severeNs) severeCount-- else if (old >= jankNs) jankCount--
        } else {
            size++
        }
        durations[head] = totalNs
        head = (head + 1) % BUFFER_CAPACITY
        if (totalNs >= severeNs) severeCount++
        else if (totalNs >= jankNs) jankCount++

        if (firstMs < 0L) firstMs = nowMs
        lastMs = nowMs

        if (size >= MIN_ACTIVE_FRAMES && lastMs - firstMs >= MIN_ACTIVE_SPAN_MS) {
            val outcome = evaluate()
            resetWindow()
            // State 只能在主线程改
            main.post { onOutcome(outcome) }
        }
    }

    private fun evaluate(): PerfOutcome {
        val n = size
        if (n < MIN_ACTIVE_FRAMES) return PerfOutcome.INSUFFICIENT
        if (lastMs - firstMs < MIN_ACTIVE_SPAN_MS) return PerfOutcome.INSUFFICIENT

        val jankRate = jankCount.toFloat() / n
        val severeRate = severeCount.toFloat() / n

        // 百分位要对窗口内样本排序（8 秒一次，最多 4096 个 long，在子线程上做）
        val samples = LongArray(n)
        for (i in 0 until n) samples[i] = durations[i]
        samples.sort()
        val p95 = samples[percentileIndex(95, n)]

        // 3) 强证据：一窗即降
        val strong = jankRate >= STRONG_JANK_RATE ||
            severeRate >= STRONG_SEVERE_RATE ||
            severeRate >= STRONG_SEVERE_ONLY_RATE ||
            p95 >= strongP95Ns
        if (strong) return PerfOutcome.STRONG

        // 4) 中度掉帧：连续 2 窗才降
        if (jankRate >= MODERATE_JANK_RATE || severeRate >= MODERATE_SEVERE_RATE) {
            return PerfOutcome.MODERATE
        }

        // 5) p95 差但掉帧率不高：偶发长帧，打断连续计数
        if (p95 >= (budgetNs * NORMAL_P95_MULTIPLIER).toLong()) return PerfOutcome.NEUTRAL

        // 6) 流畅
        return PerfOutcome.NORMAL
    }

    /** 上取整分位：`clamp(ceil(p * n), 1, n) - 1`，与 07 §5.2 的公式一致 */
    private fun percentileIndex(p: Int, n: Int): Int {
        val idx = ceil(p / 100.0 * n).toInt().coerceIn(1, n)
        return idx - 1
    }
}

/** 全局单例：AppRoot 负责 start/stop，MainActivity.onUserInteraction 负责喂触摸时间 */
private object GlassPerfHost {
    private var monitor: GlassFrameMonitor? = null
    private var lastStartedMs = 0L

    fun attach(activity: Activity, state: GlassPerfState) {
        if (!state.observing) return
        detach()
        val m = GlassFrameMonitor(activity) { outcome -> state.onOutcome(outcome) }
        monitor = m
        // 距上次 attach 很近 = 轮屏 / 短暂的 onStop→onStart，按「回前台」算预热
        val resume = lastStartedMs != 0L &&
            SystemClock.elapsedRealtime() - lastStartedMs < 60_000L
        lastStartedMs = SystemClock.elapsedRealtime()
        m.start(resume)
    }

    fun detach() {
        monitor?.shutdown()
        monitor = null
    }

    fun notifyInteraction() {
        monitor?.notifyInteraction()
    }
}

/** MainActivity 在 `onUserInteraction()` 里调一次，监控据此判断「用户是不是真的在操作」 */
fun notifyGlassUserInteraction() = GlassPerfHost.notifyInteraction()

/**
 * 把帧监控挂到当前 Activity 上。挂在 AppRoot 一次即可。
 *
 * 降到底（[GlassPerf.Fake]）之后不再挂——监听器本身有极小开销，没必要留着。
 */
@Composable
fun GlassPerfWatcher(state: GlassPerfState) {
    if (!state.observing) return
    val activity = LocalContext.current.findActivity() ?: return
    DisposableEffect(activity, state) {
        GlassPerfHost.attach(activity, state)
        onDispose { GlassPerfHost.detach() }
    }
}

private fun Context.findActivity(): Activity? {
    var ctx: Context? = this
    while (ctx is ContextWrapper) {
        if (ctx is Activity) return ctx
        ctx = ctx.baseContext
    }
    return null
}
