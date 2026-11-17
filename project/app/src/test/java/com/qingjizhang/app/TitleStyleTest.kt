package com.qingjizhang.app

import com.qingjizhang.app.ui.theme.TitleStyle
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 顶栏标题样式（v2.58.0）。
 *
 * 这套东西只有一个真正的 bug 面：偏好是**持久化**的整数，
 * 用户升到新版本、又退回旧版本时，存下的 ordinal 可能超界。
 * 直接 `values()[i]` 会 `ArrayIndexOutOfBoundsException` —— 一进首页就闪退，且只有他一个人闪。
 */
class TitleStyleTest {

    @Test
    fun `越界索引一律退回墨阶`() {
        assertEquals(TitleStyle.INK, TitleStyle.of(-1))
        assertEquals(TitleStyle.INK, TitleStyle.of(-999))
        assertEquals(TitleStyle.INK, TitleStyle.of(TitleStyle.values().size))
        assertEquals(TitleStyle.INK, TitleStyle.of(99))
    }

    @Test
    fun `合法索引按存储顺序还原`() {
        TitleStyle.values().forEach { s ->
            assertEquals(s, TitleStyle.of(s.ordinal))
        }
    }

    @Test
    fun `四套全部有文案 不会出现空标题`() {
        assertEquals(4, TitleStyle.values().size)
        TitleStyle.values().forEach {
            assert(it.label.isNotBlank()) { "label 不能为空" }
            assert(it.desc.isNotBlank()) { "desc 不能为空" }
        }
    }

    @Test
    fun `ordinal 顺序锁死 老用户偏好不会错位`() {
        // 这四个数写进了 SharedPreferences（title_style）。谁重排枚举顺序，
        // 老用户的标题样式就会集体串位 —— 这条测试就是那道闸。
        assertEquals(0, TitleStyle.CLASSIC.ordinal)
        assertEquals(1, TitleStyle.INK.ordinal)
        assertEquals(2, TitleStyle.FLOW.ordinal)
        assertEquals(3, TitleStyle.SERIF.ordinal)
    }
}
