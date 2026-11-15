package com.qingjizhang.app

import android.content.Context
import android.content.SharedPreferences
import androidx.test.core.app.ApplicationProvider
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
}
