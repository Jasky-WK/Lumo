package com.qingjizhang.app

import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import android.view.View.MeasureSpec
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import com.qingjizhang.app.data.Category
import com.qingjizhang.app.data.CategoryType
import com.qingjizhang.app.ui.CategoryGrid
import com.qingjizhang.app.ui.theme.*
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.Duration

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w360dp-h800dp-xhdpi")
class EntrySelectionRenderTest {
    @Test fun lightStandard() = compare(ThemeMode.LIGHT, AppMotionLevel.Standard, 1f)
    @Test fun darkOffLargeText() = compare(ThemeMode.DARK, AppMotionLevel.Off, 1.5f)
    @Test fun darkLite() = compare(ThemeMode.DARK, AppMotionLevel.Lite, 1f)
    @Test fun lightFullLargeText() = compare(ThemeMode.LIGHT, AppMotionLevel.Full, 1.5f)

    private fun compare(mode: ThemeMode, level: AppMotionLevel, fontScale: Float) {
        val controller = Robolectric.buildActivity(ComponentActivity::class.java).setup()
        try {
            val items = listOf("餐饮", "交通", "购物", "居家").mapIndexed { index, name ->
                Category(index + 1L, 1L, name, CategoryType.EXPENSE, sortOrder = index)
            }
            fun capture(selected: Long): Bitmap {
                val view = ComposeView(controller.get())
                controller.get().setContentView(view)
                view.setContent {
                    BookkeepingTheme(themeMode = mode) {
                        CompositionLocalProvider(
                            LocalAppMotion provides AppMotion(level),
                            LocalDensity provides Density(LocalDensity.current.density, fontScale)
                        ) {
                            Box(Modifier.background(CardWhite)) {
                                CategoryGrid(items, selected, pressShape = RoundedCornerShape(Radius.md)) {}
                            }
                        }
                    }
                }
                shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(500))
                view.measure(MeasureSpec.makeMeasureSpec(576, MeasureSpec.EXACTLY), MeasureSpec.UNSPECIFIED)
                view.layout(0, 0, view.measuredWidth, view.measuredHeight)
                val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
                view.draw(Canvas(bitmap))
                val output = File("build/reports/category-$level-$selected.png")
                output.parentFile?.mkdirs()
                output.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
                return bitmap
            }
            val before = capture(1L)
            val after = capture(3L)
            assertEquals(before.height, after.height)
            assertFalse(before.sameAs(after))
            assertEquals(before.getPixel(72, 20), after.getPixel(360, 20))
            assertEquals(before.getPixel(360, 20), after.getPixel(72, 20))
        } finally {
            controller.pause().stop().destroy()
        }
    }
}
