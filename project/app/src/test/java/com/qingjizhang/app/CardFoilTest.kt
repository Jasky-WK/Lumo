package com.qingjizhang.app

import com.qingjizhang.app.ui.theme.CARD_FOIL_AGSL
import com.qingjizhang.app.ui.theme.CARD_FOIL_UNIFORMS
import com.qingjizhang.app.ui.theme.cardFoilShaderOrNull
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 卡面箔光 AGSL（v3.0.1-beta5）。
 *
 * 这段 shader 只能在真机上编译（RuntimeShader 是延迟编译的），JVM 测不了它画得对不对。
 * 但有一类错**是可以在 JVM 上抓住的**：
 * `setFloatUniform("x", …)` 里的名字与源码 `uniform … x;` 对不上 ——
 * 那是运行时直接抛异常，而且只在装机后才发现。
 */
class CardFoilTest {

    @Test
    fun `源码声明了全部要设置的 uniform`() {
        CARD_FOIL_UNIFORMS.forEach { name ->
            assertTrue(
                "AGSL 里找不到 uniform $name —— setFloatUniform 会在运行时抛异常",
                CARD_FOIL_AGSL.contains("uniform") && CARD_FOIL_AGSL.contains(name)
            )
        }
    }

    @Test
    fun `声明与设置列表一一对应`() {
        // 源码里每个 uniform 都必须出现在列表里（反之亦然），防止只改了一边
        val declared = Regex("""uniform\s+\w+\s+(\w+)\s*;""")
            .findAll(CARD_FOIL_AGSL)
            .map { it.groupValues[1] }
            .toList()
        assertEquals(
            "源码声明与 CARD_FOIL_UNIFORMS 不一致：$declared",
            declared.sorted(),
            CARD_FOIL_UNIFORMS.sorted()
        )
    }

    @Test
    fun `只用 AGSL 规范的类型名`() {
        // SkSL 对 GLSL 别名（vec2/vec3/vec4）的支持依版本而异，canonical 写法没有歧义
        assertTrue("不该出现 vec2", !CARD_FOIL_AGSL.contains("vec2"))
        assertTrue("不该出现 vec3", !CARD_FOIL_AGSL.contains("vec3"))
        assertTrue("不该出现 vec4", !CARD_FOIL_AGSL.contains("vec4"))
        assertTrue("入口必须是 half4 main(float2)", CARD_FOIL_AGSL.contains("half4 main(float2"))
    }

    @Test
    fun `JVM 上拿不到 shader（没有 Android 图形栈）`() {
        // 单测跑在 JVM 上，SDK_INT < 33 的判断会先命中，所以必须是 null 而不是抛异常。
        // 这条同时保证调用方的「null → 退回七段 Canvas」分支是可达的
        assertNull(cardFoilShaderOrNull())
    }
}
