package com.qingjizhang.app

import com.qingjizhang.app.ui.components.MenuMotion
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * v2.44.0：菜单两体物理的参数约束。
 *
 * 这两个数字看起像「审美」，其实是有明确边界的 —— 越界就会从「有物理」变成
 * 「像卡了」或者「在晃」。把它们钉在测试里，避免以后调参调过头。
 */
class MenuMotionTest {

    @Test
    fun `背板必须比内容快`() {
        // 两体的全部意义就在这个关系上：背板先到位、内容追上来。
        // 反过来（内容更快）会变成「文字先浮出来、框还在长」，是明显的视觉错误
        assertTrue(
            "背板刚度 ${MenuMotion.BACK_STIFFNESS} 必须大于内容 ${MenuMotion.CONTENT_STIFFNESS}",
            MenuMotion.BACK_STIFFNESS > MenuMotion.CONTENT_STIFFNESS
        )
        // 但差距不能太大：低于 40% 会错开整整一帧，读成掉帧而不是物理
        val ratio = MenuMotion.CONTENT_STIFFNESS / MenuMotion.BACK_STIFFNESS
        assertTrue("刚度比 $ratio 应在 0.4~0.8 之间", ratio in 0.4f..0.8f)
    }

    @Test
    fun `阻尼比都在不过冲与不拖沓之间`() {
        listOf(
            "背板" to MenuMotion.BACK_DAMPING,
            "内容" to MenuMotion.CONTENT_DAMPING
        ).forEach { (name, zeta) ->
            assertTrue("$name 阻尼 $zeta 小于 0.5 会明显弹跳", zeta >= 0.5f)
            assertTrue("$name 阻尼 $zeta 大于 1 是过阻尼，会拖沓", zeta <= 1.0f)
        }
    }

    @Test
    fun `内容比背板更稳`() {
        // 内容是文字和图标，任何过冲都会被读成「字在跳」，所以阻尼必须更高
        assertTrue(
            "内容阻尼应不低于背板",
            MenuMotion.CONTENT_DAMPING >= MenuMotion.BACK_DAMPING
        )
    }
}
