package com.qingjizhang.app

import com.qingjizhang.app.ui.theme.GlassLevel
import com.qingjizhang.app.ui.theme.toneRecipeOf
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * v2.85.0 · 亮度重映射配方的守卫。
 *
 * shader 本身没法在单测里跑（AGSL 要真 GPU），但**参数写飞**是这类改动最容易犯的错：
 * 有人把 intensity 调到 1.5、或者把深色的曲线控制点写成比 1 还大，
 * 真机上就是「玻璃变成一块纯色板」，而且看不出是哪一行代码干的。
 *
 * 这里只锁三件事：
 * 1. 贝塞尔控制点必须在 [0,1] 内（超出就是过曝/死黑）
 * 2. 混合强度在 [0,1] 内
 * 3. **方向正确**：浅色主题要把中间调往上拉，深色主题要往下压 ——
 *    写反了视觉上是「浅色玻璃发闷、深色玻璃发白」，一眼能看出不对但很难归因
 */
class ToneRecipeTest {

    private val levels = GlassLevel.entries.toList()

    @Test
    fun `控制点与混合强度都在合法区间`() {
        for (level in levels) {
            for (dark in listOf(true, false)) {
                val r = toneRecipeOf(level, dark)
                val tag = "$level dark=$dark"
                for ((name, v) in listOf("c0" to r.c0, "c1" to r.c1, "c2" to r.c2, "c3" to r.c3)) {
                    assertTrue("$tag 的 $name=$v 越界（应在 0..1）", v in 0f..1f)
                }
                assertTrue("$tag 的 intensity=${r.intensity} 越界（应在 0..1）", r.intensity in 0f..1f)
                // 亮度偏移必须为 0：加性亮度是色带头号来源，靠曲线就够
                assertTrue("$tag 的 brightness 必须为 0，实际 ${r.brightness}", r.brightness == 0f)
            }
        }
    }

    @Test
    fun `浅色抬升中间调 深色压低中间调`() {
        /** 与 AGSL 里 bezierMap 同一式子（x 均匀参数化的三次贝塞尔） */
        fun map(r: Float, p0: Float, p1: Float, p2: Float, p3: Float): Float {
            val inv = 1f - r
            return inv * inv * inv * p0 +
                3f * inv * inv * r * p1 +
                3f * inv * r * r * p2 +
                r * r * r * p3
        }

        for (level in levels) {
            val light = toneRecipeOf(level, dark = false)
            val dark = toneRecipeOf(level, dark = true)
            val midLight = map(0.5f, light.c0, light.c1, light.c2, light.c3)
            val midDark = map(0.5f, dark.c0, dark.c1, dark.c2, dark.c3)
            assertTrue(
                "$level 浅色配方应把中间调(0.5)抬到 0.6 以上，实际 $midLight",
                midLight > 0.6f
            )
            assertTrue(
                "$level 深色配方应把中间调(0.5)压到 0.35 以下，实际 $midDark",
                midDark < 0.35f
            )
        }
    }

    @Test
    fun `大浮层比小控件更实`() {
        // Thin（大浮层）的映射最强，Thick（小控件）最轻 —— 这是当初分档的理由，
        // 反过来的话大面板会显得比 FAB 还薄
        assertTrue(
            "Thin 的 intensity 必须 > Thick",
            toneRecipeOf(GlassLevel.Thin, false).intensity >
                toneRecipeOf(GlassLevel.Thick, false).intensity
        )
    }
}
