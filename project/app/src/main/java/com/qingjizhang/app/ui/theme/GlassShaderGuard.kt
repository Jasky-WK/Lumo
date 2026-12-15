package com.qingjizhang.app.ui.theme

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.os.Build
import android.util.Log

private const val SHADER_GUARD_LOG_TAG = "GlassShaderGuard"

/** 纯 JVM 单测里 android.util.Log 未 mock，日志绝不能成为降级路径的异常来源 */
private fun shaderLogInfo(msg: String) {
    runCatching { Log.i(SHADER_GUARD_LOG_TAG, msg) }
}

private fun shaderLogWarn(msg: String) {
    runCatching { Log.w(SHADER_GUARD_LOG_TAG, msg) }
}

/**
 * v3.0.1 · 自研 AGSL 的**上线前自检**。
 *
 * ## 为什么需要这个
 * `RuntimeShader` 的编译是**延迟**的：`RuntimeShader(src)` 只是把源码存下来，
 * 真正的 SkSL 编译发生在第一次被画的时候。也就是说 v3.0.0 那两条自研 shader
 * （玻璃放大 `MAGNIFY_AGSL`、水面 `WATER_AGSL`）如果写错了，
 * **编译期一点事都没有，装机一进页面就崩**。
 *
 * 没有设备的情况下这是最大的风险，所以这里在第一次用到时做一次「1×1 试画」：
 * 建 shader → 绑上子 shader（如果有 `uniform shader`）→ 画进一张 1×1 的 bitmap。
 * 画得过去说明编译通过；抛异常就记住「这条不能用」，调用方退回降级路径。
 *
 * ## 代价与纪律
 * - 每条 shader 一辈子只试一次（[verdict] 缓存），一次 1×1 绘制 + 一张 1×1 bitmap；
 * - **不吞异常之外的任何东西**：失败只降级，不上报（无网络权限，红线）；
 * - API < 33 直接 false，调用方本来就有回落路径。
 */
internal object GlassShaderGuard {

    /** key → 能不能用。只在第一次计算，之后纯查表 */
    private val verdict = HashMap<String, Boolean>()

    /**
     * 这条 shader 能不能在本机跑。
     *
     * @param key 缓存键（同一段源码用同一个 key）
     * @param source AGSL 源码
     * @param contentUniform 若源码里声明了 `uniform shader xxx`，这里传那个名字 ——
     *        试画时必须绑一个真 shader 上去，否则 `eval()` 无源可采
     */
    @Synchronized
    fun ok(key: String, source: String, contentUniform: String? = null): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            if (verdict[key] == null) {
                verdict[key] = false
                shaderLogInfo(
                    "shader $key disabled: API ${Build.VERSION.SDK_INT} < 33, using fallback"
                )
            }
            return false
        }
        verdict[key]?.let { return it }
        val outcome = runCatching { probe(source, contentUniform) }
        val usable = outcome.getOrDefault(false)
        outcome.exceptionOrNull()?.let { err ->
            shaderLogWarn(
                "shader $key probe failed, using fallback: ${err.javaClass.simpleName}: ${err.message}"
            )
        }
        if (outcome.isSuccess) {
            if (usable) shaderLogInfo("shader $key probe passed")
            else shaderLogWarn("shader $key probe failed, using fallback")
        }
        verdict[key] = usable
        return usable
    }

    /** 仅供测试：清掉缓存，让下一次重新探测 */
    @Synchronized
    internal fun resetForTest() = verdict.clear()

    private fun probe(source: String, contentUniform: String?): Boolean {
        val shader = RuntimeShader(source)
        if (contentUniform != null) {
            // 一个最普通的渐变当「上游图像」，只要能 eval 就行
            shader.setInputShader(
                contentUniform,
                LinearGradient(
                    0f, 0f, 1f, 1f,
                    0xFFFFFFFF.toInt(), 0xFF000000.toInt(),
                    Shader.TileMode.CLAMP
                )
            )
        }
        val paint = Paint().apply { this.shader = shader }
        val bmp = Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888)
        return try {
            // ⚠️ 必须真的画一次：只 new RuntimeShader 不会触发编译
            Canvas(bmp).drawRect(0f, 0f, 1f, 1f, paint)
            true
        } finally {
            bmp.recycle()
        }
    }
}
