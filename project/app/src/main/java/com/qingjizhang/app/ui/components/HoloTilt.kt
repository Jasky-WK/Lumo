package com.qingjizhang.app.ui.components

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.view.Surface
import android.view.WindowManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.qingjizhang.app.ui.theme.LocalReduceEffects
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.sqrt

/**
 * 卡片姿态（全息卡用）。
 *
 * [x] 左右倾斜、[y] 上下倾斜，取值 -1..1；[available] 表示这台设备有没有可用的传感器。
 * 没有传感器（模拟器 / 部分平板）时 [available] 为 false，调用方应退回原来的固定高光。
 */
@Stable
class HoloTilt internal constructor() {
    var x by mutableFloatStateOf(0f)
        internal set
    var y by mutableFloatStateOf(0f)
        internal set
    var available by mutableStateOf(false)
        internal set
}

// ---- 采样参数：与档案 04 §6.5 一致 ----

/** 32ms 节流 ≈ 31Hz。传感器原始频率是 50~200Hz，不节流会让重组吃掉整帧预算 */
private const val THROTTLE_NS = 32_000_000L

/** 一阶低通系数。越小越稳但越迟钝，0.2 是档案里调过的值 */
private const val LOW_PASS = 0.2f

/** 死区：低于这个变化不写状态，避免「手没动但一直重组」 */
private const val DEAD_ZONE = 0.001f

/** 归一化时的放大系数（轻微倾斜也要有明显反馈） */
private const val GAIN = 1.15f

/**
 * 订阅设备倾斜。
 *
 * 优先 `TYPE_ROTATION_VECTOR`（不受线性加速度影响），没有则退 `TYPE_ACCELEROMETER`。
 * 仅在 compose 期间注册，离开页面立刻注销 —— 别让传感器在后台白耗电。
 *
 * @param enabled 传 false 可整体关掉（「减弱视觉效果」时用）
 */
@Composable
fun rememberHoloTilt(enabled: Boolean = true): HoloTilt {
    val context = LocalContext.current
    val reduceEffects = LocalReduceEffects.current
    val tilt = remember { HoloTilt() }

    DisposableEffect(enabled, reduceEffects) {
        if (!enabled || reduceEffects) {
            tilt.available = false
            return@DisposableEffect onDispose { }
        }
        val sm = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        val sensor = sm?.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
            ?: sm?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        if (sm == null || sensor == null) {
            tilt.available = false
            return@DisposableEffect onDispose { }
        }

        val wm = context.getSystemService(Context.WINDOW_SERVICE) as? WindowManager
        @Suppress("DEPRECATION")
        val rotation = runCatching { wm?.defaultDisplay?.rotation ?: Surface.ROTATION_0 }
            .getOrDefault(Surface.ROTATION_0)

        var lastTs = 0L
        var hasPrev = false
        var px = 0f
        var py = 0f

        val listener = object : SensorEventListener {
            override fun onSensorChanged(e: SensorEvent) {
                if (e.timestamp - lastTs < THROTTLE_NS) return
                lastTs = e.timestamp

                val raw = gravityTilt(e.values[0], e.values[1], e.values[2], rotation) ?: return
                // 低通：新值只占 20%，旧值占 80%
                val nx = if (hasPrev) px + (raw.first - px) * LOW_PASS else raw.first
                val ny = if (hasPrev) py + (raw.second - py) * LOW_PASS else raw.second
                hasPrev = true
                px = nx
                py = ny

                if (max(abs(tilt.x - nx), abs(tilt.y - ny)) < DEAD_ZONE) return
                tilt.x = nx
                tilt.y = ny
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }

        sm.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_GAME)
        // 有传感器就标可用（即使手机放着不动）——否则「平放时完全没高光」会被当成坏了
        tilt.available = true
        onDispose {
            sm.unregisterListener(listener)
            tilt.available = false
            tilt.x = 0f
            tilt.y = 0f
        }
    }

    return tilt
}

/**
 * 把重力/旋转矢量映射成屏幕坐标下的 2D 倾斜（-1..1）。
 *
 * 屏幕旋转要一起考虑：横屏时设备坐标系的 x/y 跟屏幕的左右上下不是一回事，
 * 不校正会出现「往右倾、高光往上跑」。
 */
private fun gravityTilt(x: Float, y: Float, z: Float, rotation: Int): Pair<Float, Float>? {
    val len = sqrt(x * x + y * y + z * z)
    // 自由落体保护：长度为 0 说明传感器没数据，别拿它算角度
    if (len < 0.01f) return null
    val (rx, ry) = when (rotation) {
        Surface.ROTATION_90 -> -y to x
        Surface.ROTATION_180 -> -x to -y
        Surface.ROTATION_270 -> y to -x
        else -> x to y
    }
    val nx = (rx / len * GAIN).coerceIn(-1f, 1f)
    val ny = (ry / len * GAIN).coerceIn(-1f, 1f)
    return nx to ny
}
