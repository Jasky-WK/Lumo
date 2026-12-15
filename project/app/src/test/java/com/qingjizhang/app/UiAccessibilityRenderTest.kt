package com.qingjizhang.app

import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import android.view.View.MeasureSpec
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.unit.Density
import com.qingjizhang.app.ui.components.GlassSegBar
import com.qingjizhang.app.ui.theme.AppMotion
import com.qingjizhang.app.ui.theme.AppMotionLevel
import com.qingjizhang.app.ui.theme.BookkeepingTheme
import com.qingjizhang.app.ui.theme.LocalAppMotion
import com.qingjizhang.app.ui.theme.ThemeColor
import com.qingjizhang.app.ui.theme.ThemeMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.Duration

/**
 * T08：窄屏 + 深色 + 1.5x 字号下的读屏语义与渲染冒烟。
 *
 * 不替代真机 TalkBack / 截图走查：这里只锁住代码层能证明的两件事——
 * 1. 页签暴露「选中态 + Tab 角色」，文字标签只朗读一次；
 * 2. 三套主题色（蓝 / 绿 / 白）深色 + 320dp 宽 + 1.5x 字号能正常排版绘制，高度不越界。
 *
 * 说明：底栏 BottomBar 依赖 `GlassShapes` → capsule 库（class 文件版本 65），
 * 本机 JDK 17 的 Robolectric 类加载器无法加载该库，故底栏语义用源码守卫覆盖，
 * 分段页签用同款 `.selectable` 做真实语义树断言。
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w320dp-h640dp-xhdpi")
class UiAccessibilityRenderTest {

    private class Rendered(
        val activity: ComponentActivity,
        val bitmap: Bitmap,
        val root: SemanticsNode
    ) {
        fun close() {
            activity.finish()
        }
    }

    private fun render(
        color: ThemeColor,
        fontScale: Float = 1.5f,
        level: AppMotionLevel = AppMotionLevel.Standard,
        content: @Composable () -> Unit
    ): Rendered {
        val controller = Robolectric.buildActivity(ComponentActivity::class.java).setup()
        val activity = controller.get()
        val composeView = ComposeView(activity)
        activity.setContentView(composeView)
        composeView.setContent {
            BookkeepingTheme(themeMode = ThemeMode.DARK, themeColor = color) {
                val density = LocalDensity.current
                CompositionLocalProvider(
                    LocalDensity provides Density(density.density, fontScale),
                    LocalAppMotion provides AppMotion(level)
                ) {
                    Box(Modifier.fillMaxWidth()) { content() }
                }
            }
        }
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(500))
        val widthPx = (320 * activity.resources.displayMetrics.density).toInt()
        composeView.measure(MeasureSpec.makeMeasureSpec(widthPx, MeasureSpec.EXACTLY), MeasureSpec.UNSPECIFIED)
        composeView.layout(0, 0, composeView.measuredWidth, composeView.measuredHeight)
        shadowOf(Looper.getMainLooper()).idle()
        val bitmap = Bitmap.createBitmap(composeView.width, composeView.height, Bitmap.Config.ARGB_8888)
        composeView.draw(Canvas(bitmap))
        val composeRoot = composeView.getChildAt(0)
        val owner = composeRoot.javaClass.getMethod("getSemanticsOwner").invoke(composeRoot)
        val rootNode = owner.javaClass.getMethod("getRootSemanticsNode").invoke(owner) as SemanticsNode
        return Rendered(activity, bitmap, rootNode)
    }

    private fun SemanticsNode.flatten(): List<SemanticsNode> {
        val out = ArrayList<SemanticsNode>()
        fun visit(node: SemanticsNode) {
            out += node
            node.children.forEach(::visit)
        }
        visit(this)
        return out
    }

    private fun SemanticsNode.tabNodes(): List<SemanticsNode> =
        flatten().filter { it.config.contains(SemanticsProperties.Selected) }

    private fun SemanticsNode.label(): String =
        config.getOrElse(SemanticsProperties.Text) { emptyList() }.joinToString("") { it.text }

    private fun Bitmap.hasVisibleTextPixels(): Boolean {
        val colors = HashSet<Int>()
        var y = 0
        while (y < height) {
            var x = 0
            while (x < width) {
                colors += getPixel(x, y)
                if (colors.size > 16) return true
                x += 2
            }
            y += 2
        }
        return false
    }

    @Test
    fun `分段页签在深色大字窄屏下暴露选中语义且不越界`() {
        val items = listOf("总览", "趋势", "类别", "商家", "账户", "标签")
        ThemeColor.displayOrder.take(3).forEach { color ->
            val rendered = render(color) {
                GlassSegBar(items = items, selected = 2, onSelect = {})
            }
            try {
                val tabs = rendered.root.tabNodes()
                assertEquals("分段条应识别出 6 个页签（$color）", 6, tabs.size)
                assertEquals(items, tabs.map { it.label() })
                assertEquals(
                    List(6) { it == 2 },
                    tabs.map { it.config[SemanticsProperties.Selected] }
                )
                tabs.forEach { node ->
                    assertEquals(Role.Tab, node.config[SemanticsProperties.Role])
                }
                val density = rendered.activity.resources.displayMetrics.density
                assertTrue(
                    "分段条高度应保持在 44dp 附近：${rendered.bitmap.height}px",
                    rendered.bitmap.height in 1..(45 * density).toInt()
                )
                assertTrue(rendered.bitmap.hasVisibleTextPixels())
            } finally {
                rendered.close()
            }
        }
    }

    @Test
    fun `分段条四档动效下都可渲染`() {
        AppMotionLevel.entries.forEach { level ->
            val seg = render(ThemeColor.BLUE, level = level) {
                GlassSegBar(items = listOf("总览", "趋势"), selected = 0, onSelect = {})
            }
            try {
                assertTrue(seg.bitmap.hasVisibleTextPixels())
                assertFalse(seg.root.tabNodes().isEmpty())
            } finally {
                seg.close()
            }
        }
    }

    @Test
    fun `底栏源码保留页签选中语义且图标不重复朗读`() {
        val mainRoot = listOf(
            File("src/main/java/com/qingjizhang/app"),
            File("app/src/main/java/com/qingjizhang/app")
        ).firstOrNull { it.isDirectory } ?: error("找不到 main 源码目录，CWD = ${File("").absolutePath}")
        val source = File(mainRoot, "ui/AppRoot.kt").readText()
        val bottomBar = source
            .substringAfter("internal fun BottomBar(")
            .substringBefore("internal fun barStretchAxes")
        assertTrue(bottomBar.contains(".selectable("))
        assertTrue(bottomBar.contains("selected = on"))
        assertTrue(bottomBar.contains("role = Role.Tab"))
        assertTrue(bottomBar.contains("contentDescription = null"))
        assertFalse("图标不再用 label 作为 contentDescription，避免和文字重复朗读", bottomBar.contains("contentDescription = label"))
    }
}
