package com.qingjizhang.app

import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import android.view.View.MeasureSpec
import androidx.activity.ComponentActivity
import androidx.compose.ui.platform.ComposeView
import com.qingjizhang.app.ui.HomeMonthSummary
import com.qingjizhang.app.ui.theme.BookkeepingTheme
import com.qingjizhang.app.ui.theme.ThemeMode
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w360dp-h800dp-xhdpi")
class HomeMonthRenderTest {
    @Test fun renderMonthlySummary() = render(332, ThemeMode.LIGHT, 1280000, 435650, "home-month")

    @Test fun renderNarrowOverBudget() = render(292, ThemeMode.DARK, 265000, 1280540, "home-month-dark")

    private fun render(widthDp: Int, mode: ThemeMode, income: Long, expense: Long, fileName: String) {
        val controller = Robolectric.buildActivity(ComponentActivity::class.java).setup()
        try {
            val activity = controller.get()
            val card = ComposeView(activity)
            activity.setContentView(card)
            card.setContent {
                BookkeepingTheme(themeMode = mode) {
                    HomeMonthSummary(12, income, expense, 600000, expense, {}, {})
                }
            }
            shadowOf(Looper.getMainLooper()).idle()
            val width = (widthDp * activity.resources.displayMetrics.density).toInt()
            card.measure(MeasureSpec.makeMeasureSpec(width, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED))
            card.layout(0, 0, width, card.measuredHeight)
            assertTrue(card.height in 1..width)
            assertTrue(card.height <= (72 * activity.resources.displayMetrics.density).toInt())
            val image = Bitmap.createBitmap(width, card.height, Bitmap.Config.ARGB_8888)
            card.draw(Canvas(image))
            val preview = File("build/reports/$fileName.png")
            preview.parentFile?.mkdirs()
            preview.outputStream().use { image.compress(Bitmap.CompressFormat.PNG, 100, it) }
            var hasVisiblePixel = false
            for (y in 0 until image.height) {
                for (x in 0 until image.width) {
                    if (android.graphics.Color.alpha(image.getPixel(x, y)) > 0) {
                        hasVisiblePixel = true
                        break
                    }
                }
                if (hasVisiblePixel) break
            }
            assertTrue(hasVisiblePixel)
        } finally {
            controller.pause().stop().destroy()
        }
    }
}
