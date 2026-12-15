package com.qingjizhang.app

import com.qingjizhang.app.ui.theme.GlassShaderGuard
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * T07：AGSL 上线前自检的降级路径（无真机时守住低 API 与编译失败不崩溃）。
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class GlassShaderGuardTest {

    @Test
    @Config(sdk = [32])
    fun `低 API 直接返回不可用并缓存`() {
        GlassShaderGuard.resetForTest()
        assertFalse(GlassShaderGuard.ok("t07-low-api", "uniform shader content; half4 main(float2 p) { return content.eval(p); }", "content"))
        // 第二次走缓存，结果一致且不抛异常
        assertFalse(GlassShaderGuard.ok("t07-low-api", "uniform shader content; half4 main(float2 p) { return content.eval(p); }", "content"))
    }

    @Test
    fun `无法编译的 shader 返回 false 且不抛异常`() {
        GlassShaderGuard.resetForTest()
        val first = runCatching { GlassShaderGuard.ok("t07-bad", "this is not agsl") }
        assertTrue("探测失败不能把异常抛给调用方", first.isSuccess)
        assertFalse("坏 shader 必须走降级路径", first.getOrThrow())
        // 结论缓存：重复调用结果稳定
        assertFalse(GlassShaderGuard.ok("t07-bad", "this is not agsl"))
    }
}
