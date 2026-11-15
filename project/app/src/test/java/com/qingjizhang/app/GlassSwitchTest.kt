package com.qingjizhang.app

import android.content.Context
import android.content.SharedPreferences
import androidx.test.core.app.ApplicationProvider
import com.qingjizhang.app.vm.resolveGlassBar
import com.qingjizhang.app.vm.resolveGlassCard
import com.qingjizhang.app.vm.resolveGlassEnabled
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * 「液态玻璃」总开关的取值与迁移（v2.27.0）。
 *
 * 守住的核心是一条：**老用户开过「减弱视觉效果」的，升级后不能突然变回玻璃**。
 *
 * 背景：v2.27.0 之前 `reduce_effects` 一个开关同时管玻璃和动效，设置页叫「减弱视觉效果」。
 * 拆成 `ui_glass`（材质）+ `reduce_effects`（动效）之后，必须按旧值反推一次并落盘，
 * 否则那批用户会觉得「我明明关了玻璃，升个级又回来了」。
 */
@RunWith(RobolectricTestRunner::class)
class GlassSwitchTest {

    private fun prefs(name: String = "glass_switch_" + System.nanoTime()): SharedPreferences =
        ApplicationProvider.getApplicationContext<Context>()
            .getSharedPreferences(name, Context.MODE_PRIVATE)

    @Test
    fun 全新安装默认开玻璃() {
        assertTrue(resolveGlassEnabled(prefs()))
    }

    @Test
    fun 老用户开过减弱视觉效果则玻璃关闭() {
        val p = prefs()
        p.edit().putBoolean("reduce_effects", true).commit()
        assertFalse(resolveGlassEnabled(p))
    }

    @Test
    fun 老用户没开过减弱视觉效果则玻璃开启() {
        val p = prefs()
        p.edit().putBoolean("reduce_effects", false).commit()
        assertTrue(resolveGlassEnabled(p))
    }

    @Test
    fun 迁移结果会落盘且此后不再看旧开关() {
        val p = prefs()
        p.edit().putBoolean("reduce_effects", true).commit()
        assertFalse(resolveGlassEnabled(p))
        // 迁移把 ui_glass 写成了 false
        assertTrue(p.contains("ui_glass"))
        assertFalse(p.getBoolean("ui_glass", true))

        // 用户后来关掉「减少动效」，玻璃开关不应该被带着一起打开
        p.edit().putBoolean("reduce_effects", false).commit()
        assertFalse(resolveGlassEnabled(p))
    }

    @Test
    fun 显式设置的玻璃开关优先于旧值() {
        val p = prefs()
        p.edit().putBoolean("reduce_effects", true).commit()
        p.edit().putBoolean("ui_glass", true).commit()
        assertTrue(resolveGlassEnabled(p))
    }

    // ---------------- v2.28.0：底栏 / 卡片两格独立 ----------------

    @Test
    fun 底栏与卡片默认都开() {
        val p = prefs()
        assertTrue(resolveGlassBar(p))
        assertTrue(resolveGlassCard(p))
    }

    @Test
    fun 关掉底栏玻璃不影响卡片() {
        val p = prefs()
        p.edit().putBoolean("ui_glass_bar", false).commit()
        assertFalse(resolveGlassBar(p))
        // 卡片那格没被写过，必须还是 true —— 这正是「两个面分开」的意义
        assertTrue(resolveGlassCard(p))
    }

    @Test
    fun 关掉卡片玻璃不影响底栏() {
        val p = prefs()
        p.edit().putBoolean("ui_glass_card", false).commit()
        assertFalse(resolveGlassCard(p))
        assertTrue(resolveGlassBar(p))
    }

    @Test
    fun 分开关不复述总开关的值() {
        // 总开关关掉时，两个分开关自己还是各自的勾选状态（设置页要显示这个）
        val p = prefs()
        p.edit().putBoolean("ui_glass", false).commit()
        assertTrue(resolveGlassBar(p))
        assertTrue(resolveGlassCard(p))
        // 合成（总开关 && 分开关）在 AppRoot 下发 local 时做，这里不重复
    }
}
