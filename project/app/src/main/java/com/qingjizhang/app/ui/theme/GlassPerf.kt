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
import android.util.Log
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
 * 玻璃生效档位（v2.22.0 引入，**v2.25.0 重做判定**）。
 *
 * - [Full]：blur + 折射 + 色散，全能力。
 * - [LensOff]：只留 blur，关掉折射与色散。RuntimeShader 每帧全屏采样，是最贵的一环。
 * - [Fake]：玻璃整体退回实心卡片（等同于「减弱视觉效果」）。
 */
enum class GlassPerf(val label: String) {
    Full("完整（折射 + 模糊）"),
    LensOff("仅模糊（折射已关闭）"),
    Fake("纯色（玻璃已关闭）");

    /** 本次运行内是否还允许对背后内容做折射采样 */
    val allowLens: Boolean get() = this == Full

    /** 设置页「当前 · xxx」用的短标签 */
    val shortLabel: String
        get() = when (this) {
            Full -> "完整（折射 + 模糊）"
            LensOff -> "仅模糊"
            Fake -> "纯色"
        }
}

/**
 * 用户偏好（落盘，v2.25.0 新增）。
 *
 * v2.24.0 之前只有一个「自动」：降档就写盘、只降不升、且判定依据是**整帧耗时**——
 * 那是把「列表滚动 / 页面切换 / 键盘弹出」的卡顿全算在玻璃头上。实测结果就是
 * 旗舰机滑两下就被永久降到「仅模糊」，次旗舰直接「纯色」，重启也回不来。
 *
 * 现在拆成「用户选什么」和「自动判成什么」两件事：
 * - 手动三档（Full / LensOff / Fake）**完全锁定**，自动判定不再运行；
 * - [Auto] 也必须连续 3 个严重窗口（≈24 秒持续掉帧）才降，且**不写盘**，重启从完整重试。
 */
enum class GlassQuality(val label: String) {
    Auto("自动"),
    Full("完整"),
    LensOff("仅模糊"),
    Fake("纯色")
}

val LocalGlassPerf = staticCompositionLocalOf { GlassPerf.Full }

/**
 * 用户手动锁定了玻璃档位（设置里选了完整 / 仅模糊 / 纯色）。
 *
 * 为 true 时 [PerfPolicy] 不得再按页面场景改写档位：手动「完整」在长列表仍是完整，
 * 手动「仅模糊」在浮层仍保持仅模糊。自动档位（false）才交给场景策略。
 */
val LocalGlassLocked = staticCompositionLocalOf { false }

private const val GLASS_PERF_LOG_TAG = "GlassPerf"

/** 日志只做诊断，任何环境（含纯 JVM 单测）都不能因 Log 不可用影响档位判定 */
private fun perfLog(msg: String) {
    runCatching { Log.i(GLASS_PERF_LOG_TAG, msg) }
}

/**
 * 一个统计窗口的评估结论。
 *
 * ```
 * 1) 帧数 < 200 / 窗口 < 8s  -> INSUFFICIENT
 * 2) 严重掉帧                -> STRONG      （连续 3 窗才降）
 * 3) 中度掉帧                -> MODERATE    （连续 4 窗才降）
 * 4) p95 偏高但掉帧率不高     -> NEUTRAL     （偶发长帧：GC / IO，打断连续计数）
 * 5) 其余                    -> NORMAL      （累计 8 窗回升一级）
 * ```
 */
internal enum class PerfOutcome { INSUFFICIENT, STRONG, MODERATE, NEUTRAL, NORMAL }

/** 用户偏好：Auto / Full / LensOff / Fake */
private const val PREF_QUALITY = "glass_quality"

/** 上一次运行自动判定的落点，**只给诊断日志看**，不参与启动 */
private const val PREF_LAST_AUTO = "glass_perf_last_auto"

// ---------------- 阈值（v2.25.0 重定：只抓「持续真卡」） ----------------

/** jank 判定线：60Hz 下 max(2×16.67, 18) = 33.3ms */
private const val JANK_FLOOR_NS = 18_000_000L
private const val JANK_MULTIPLIER = 2.0f

/** severe 判定线：60Hz 下 max(4×16.67, 36) = 66.7ms */
private const val SEVERE_FLOOR_NS = 36_000_000L
private const val SEVERE_MULTIPLIER = 4.0f

/** 窗口最少帧数 / 最少时长 */
private const val MIN_ACTIVE_FRAMES = 200
private const val MIN_ACTIVE_SPAN_MS = 8_000L

/**
 * 窗口门槛。
 *
 * 旧值是「jank≥12% 或 severe≥3% 或 p95≥41.7ms 就一窗降级」，滑一次列表就能触发，
 * 而惩罚是永久的 —— 这才是「旗舰机也只能开模糊」的根因。
 * 新值只在**真的持续卡**时才认：60Hz 下 jank 33ms 的帧占三成，或 67ms 的帧占一成，
 * 或 p95 都到 73ms 了。
 */
private const val STRONG_JANK_RATE = 0.30f
private const val STRONG_SEVERE_RATE = 0.10f
private const val STRONG_P95_JANK_X = 2.2f

private const val MODERATE_JANK_RATE = 0.15f
private const val MODERATE_SEVERE_RATE = 0.04f
private const val NEUTRAL_P95_JANK_X = 1.4f

/** 连续多少个严重窗口才降档（≈24s 交互时间） */
private const val STRONG_WINDOWS_TO_DOWNGRADE = 3

/** 连续多少个中度窗口才降档（≈32s） */
private const val MODERATE_WINDOWS_TO_DOWNGRADE = 4

/** 连续多少个流畅窗口才回升一级（≈64s 稳定流畅） */
private const val CALM_WINDOWS_TO_UPGRADE = 8

/** 冷启动后丢弃的时长：开屏、迁移、首屏布局的数据没有参考价值 */
private const val WARMUP_AFTER_COLD_START_MS = 5_000L

/** 回前台丢弃时长（轮屏、切回来都要重新稳一下） */
private const val WARMUP_AFTER_RESUME_MS = 2_000L

/**
 * 交互冷却：距最后一次触摸超过这个时长的帧**不计入**。
 *
 * 用户不动屏幕时 App 本来就没帧要画，此时的「帧耗时」既测不到真实负载，
 * 又会把偶发的一次 GC 放大成降级证据。
 */
private const val ACTIVE_INTERACTION_COOLDOWN_MS = 1_000L

/** 缓冲容量：8s @ 120Hz = 960 帧，4096 足够，且只占 32KB */
private const val BUFFER_CAPACITY = 4096

@Stable
class GlassPerfState internal constructor(
    private val prefs: SharedPreferences,
    /** v3.0.1-beta4：设备静态分级结论，冷启动的初始档由它决定 */
    val deviceTier: DeviceTier = DeviceTier.High
) {

    /** 用户选的档：落盘。默认「自动」 */
    var quality by mutableStateOf(
        runCatching {
            GlassQuality.entries[prefs.getInt(PREF_QUALITY, 0)
                .coerceIn(0, GlassQuality.entries.size - 1)]
        }.getOrDefault(GlassQuality.Auto)
    )
        private set

    /**
     * 自动判定的结果。**只在内存里**——重启从设备分级的结论重新试，
     * 这样一次误判不会跟着用户一辈子（旧版写盘造成的正是这个问题）。
     *
     * v3.0.1-beta4：起点不再一律 `Full`，而是 [deviceTier] 给的档 ——
     * 低端机开机就是纯色，不用先卡两秒再降。
     */
    var autoLevel by mutableStateOf(deviceTier.startPerf())
        private set

    /** 实际生效档 */
    val level: GlassPerf
        get() = when (quality) {
            GlassQuality.Auto -> autoLevel
            GlassQuality.Full -> GlassPerf.Full
            GlassQuality.LensOff -> GlassPerf.LensOff
            GlassQuality.Fake -> GlassPerf.Fake
        }

    val isAuto: Boolean get() = quality == GlassQuality.Auto

    /** 只有「自动 + 还没降到底」才需要采样 */
    val observing: Boolean get() = isAuto && autoLevel != GlassPerf.Fake

    private var strongStrikes = 0
    private var moderateStrikes = 0
    private var calmWindows = 0

    /** 已经回升过的档位（ordinal）：同一档在一次运行内只回升一次，防临界横跳 */
    private val upgradedOnce = HashSet<Int>()

    init {
        perfLog("init quality=${quality.name} autoLevel=${autoLevel.name} tier=${deviceTier.name}")
    }

    /** 把评估结论喂进来（必须主线程调用，会改 State） */
    internal fun onOutcome(outcome: PerfOutcome) {
        if (!observing) return
        when (outcome) {
            // 样本不足什么都不做，别打断连续计数
            PerfOutcome.INSUFFICIENT -> Unit

            PerfOutcome.STRONG -> {
                moderateStrikes = 0
                strongStrikes++
                if (strongStrikes >= STRONG_WINDOWS_TO_DOWNGRADE) downgrade(outcome)
            }

            PerfOutcome.MODERATE -> {
                strongStrikes = 0
                moderateStrikes++
                if (moderateStrikes >= MODERATE_WINDOWS_TO_DOWNGRADE) downgrade(outcome)
            }

            // 偶发长帧（GC / IO）：打断一切连续计数，但不降也不升
            PerfOutcome.NEUTRAL -> resetStrikes()

            PerfOutcome.NORMAL -> {
                resetStrikes()
                calm()
            }
        }
    }

    private fun resetStrikes() {
        strongStrikes = 0
        moderateStrikes = 0
    }

    private fun downgrade(cause: PerfOutcome) {
        resetStrikes()
        calmWindows = 0
        val before = autoLevel
        val next = when (before) {
            GlassPerf.Full -> GlassPerf.LensOff
            GlassPerf.LensOff -> GlassPerf.Fake
            GlassPerf.Fake -> GlassPerf.Fake
        }
        autoLevel = next
        perfLog("auto downgrade cause=$cause: ${before.name} -> ${next.name} (tier=${deviceTier.name})")
        // 只落「上一次跑到哪」给诊断看，启动时不读它
        prefs.edit().putInt(PREF_LAST_AUTO, next.ordinal).apply()
    }

    private fun calm() {
        calmWindows++
        if (calmWindows < CALM_WINDOWS_TO_UPGRADE) return
        calmWindows = 0
        val cur = autoLevel.ordinal
        if (cur <= 0 || cur in upgradedOnce) return
        val before = autoLevel
        autoLevel = GlassPerf.entries[cur - 1]
        upgradedOnce += cur
        perfLog("auto upgrade calm=$CALM_WINDOWS_TO_UPGRADE: ${before.name} -> ${autoLevel.name}")
        prefs.edit().putInt(PREF_LAST_AUTO, autoLevel.ordinal).apply()
    }

    /** 首帧标定是否已经跑过（一次运行只跑一次） */
    private var calibrated = false

    /**
     * 首帧标定（v3.0.1-beta4 · 厘米 07 §6 `InitialCalibrationEvaluator`）。
     *
     * 冷启动首帧画出来之后由 `MainActivity` 喂进来一次。
     * **只降不升**：设备分级已经给了这台机器的上限，首帧快也不再往上提。
     * 手动选了三档的用户不受影响（`isAuto` 为假直接返回）。
     */
    internal fun calibrate(firstFrameMs: Long) {
        if (calibrated) return
        calibrated = true
        if (!isAuto) return
        val target = DeviceTierRules.calibrate(deviceTier, firstFrameMs)
        perfLog("calibrate firstFrame=${firstFrameMs}ms tier=${deviceTier.name} target=${target.name} current=${autoLevel.name}")
        if (target.ordinal > autoLevel.ordinal) {
            val before = autoLevel
            autoLevel = target
            perfLog("calibrate downgrade: ${before.name} -> ${target.name}")
            prefs.edit().putInt(PREF_LAST_AUTO, target.ordinal).apply()
        }
    }

    /** 设置页切换档位（不能叫 setQuality：和 `quality` 属性的 JVM setter 撞名） */
    fun choose(q: GlassQuality) {
        if (quality == q && q != GlassQuality.Auto) return
        quality = q
        resetStrikes()
        calmWindows = 0
        prefs.edit().putInt(PREF_QUALITY, q.ordinal).apply()
        // 回到自动就重新从**设备分级的结论**开始试，并允许再回升
        // v3.0.1-beta8：原来这里写死 Full —— 低端机点一下「自动」会被拉回完整档再卡一遍
        if (q == GlassQuality.Auto) {
            autoLevel = deviceTier.startPerf()
            upgradedOnce.clear()
        }
        perfLog("choose quality=${q.name} level=${level.name} autoLevel=${autoLevel.name} tier=${deviceTier.name}")
    }

    /** 设置页「重新检测」：清掉自动结论，回到设备分级起点重试 */
    fun redetect() {
        resetStrikes()
        calmWindows = 0
        upgradedOnce.clear()
        // v3.0.1-beta8：重新检测的起点也必须是设备分级，不能是 Full
        autoLevel = deviceTier.startPerf()
        if (quality != GlassQuality.Auto) choose(GlassQuality.Auto)
        perfLog("redetect tier=${deviceTier.name} autoLevel=${autoLevel.name}")
        prefs.edit().putInt(PREF_LAST_AUTO, autoLevel.ordinal).apply()
    }
}

/**
 * 进程内单例。
 *
 * AppRoot 拿它下发 `LocalGlassPerf`，设置页拿它做档位切换 —— 两处各自 remember
 * 会得到两个互不相干的对象，设置页改档位 AppRoot 不知道，玻璃不会跟着变。
 */
private var perfSingleton: GlassPerfState? = null

/**
 * 首帧标定入口（v3.0.1-beta4）：`MainActivity` 在首帧绘制完成后调一次。
 *
 * 如果状态还没建（理论上不会 —— 首帧必然晚于组合），这里静默跳过：
 * 宁可少降一档，也不要在启动路径上抛异常。
 */
fun calibrateGlassPerfOnFirstFrame(firstFrameMs: Long) {
    perfSingleton?.calibrate(firstFrameMs)
}

/**
 * 只读当前玻璃档位描述（不建监听器、不做任何采样），给诊断日志用。
 *
 * 注意：「自动」的实际落点是**运行时状态**，冷启动按设备分级从对应档位开始
 * （高端完整 / 中端仅模糊 / 低端纯色）。这里读的是「上一次运行最后停在哪」，
 * 仅供反馈时对照，不代表本次会话一定会降到那里。
 */
fun readGlassPerfLevel(context: Context): String = runCatching {
    val prefs = context.applicationContext
        .getSharedPreferences("glass_perf", Context.MODE_PRIVATE)
    val q = GlassQuality.entries[prefs.getInt(PREF_QUALITY, 0)
        .coerceIn(0, GlassQuality.entries.size - 1)]
    if (q != GlassQuality.Auto) {
        "手动 · " + q.label
    } else {
        val last = GlassPerf.entries[prefs.getInt(PREF_LAST_AUTO, 0)
            .coerceIn(0, GlassPerf.entries.size - 1)]
        "自动 · 上次运行曾停在「" + last.label + "」，本次启动按设备分级重新尝试"
    }
}.getOrDefault("未知")

@Composable
fun rememberGlassPerfState(): GlassPerfState {
    val context = LocalContext.current
    return remember {
        perfSingleton ?: GlassPerfState(
            context.applicationContext.getSharedPreferences("glass_perf", Context.MODE_PRIVATE),
            // v3.0.1-beta4：冷启动的初始档由设备分级决定，不再一律 Full
            DeviceTierRules.detect(context)
        ).also { perfSingleton = it }
    }
}

/**
 * 帧监控。
 *
 * **用 `Window.addOnFrameMetricsAvailableListener`，不用 `Choreographer` / `withFrameNanos`。**
 * v2.22.0 的第一版用的是 `withFrameNanos` 循环，那是个错误：它会**每帧主动请求下一帧**，
 * 让 App 永远进不了 idle —— 既费电，又等于「为了监控性能而自己制造负载」。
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

    // 环形缓冲 + 增量计数：O(1) 维护，只排序时 O(n log n)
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

        // 严重：持续真卡才认
        if (jankRate >= STRONG_JANK_RATE ||
            severeRate >= STRONG_SEVERE_RATE ||
            p95 >= (jankNs * STRONG_P95_JANK_X).toLong()
        ) return PerfOutcome.STRONG

        // 中度
        if (jankRate >= MODERATE_JANK_RATE || severeRate >= MODERATE_SEVERE_RATE) {
            return PerfOutcome.MODERATE
        }

        // p95 偏高但掉帧率不高：偶发长帧，打断连续计数
        if (p95 >= (jankNs * NEUTRAL_P95_JANK_X).toLong()) return PerfOutcome.NEUTRAL

        return PerfOutcome.NORMAL
    }

    /** 上取整分位：`clamp(ceil(p * n), 1, n) - 1` */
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
 * 手动锁档（[GlassQuality.Full] 等）时 `observing == false`，这里直接返回，完全不采样。
 */
@Composable
fun GlassPerfWatcher(state: GlassPerfState) {
    if (!state.observing) return
    val activity = LocalContext.current.findActivity() ?: return
    DisposableEffect(activity, state.quality) {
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
