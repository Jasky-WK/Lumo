package com.qingjizhang.app.ui.theme

import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 自定义页面底图（v3.0.1-beta7 · 厘米 07 §9 的 `homeLightBackgroundUri` 一类）。
 *
 * ## 存的是 URI，不复制文件
 * 用 `OpenDocument` 选图后 `takePersistableUriPermission` 拿到长期读权限，
 * 只把 URI 字符串写进 SharedPreferences。好处是不占双份空间、用户换图不会留垃圾；
 * 代价是用户若在系统相册里删了那张图，这里就加载不出来 —— 此时 [load] 返回 null，
 * 页面退回纯色底，不报错。
 *
 * ## 必须压暗
 * 底图上是全站内容 + 玻璃。不压暗的话：浅色图上白字看不清、深色图上玻璃采不到"有颜色的底"。
 * [VEIL] 取 0.72，等于「图还在、但只当氛围」。
 */
object PageBackground {

    private const val PREF = "page_background"
    private const val KEY_URI = "uri"

    /** 底图上盖的那层底色不透明度 */
    const val VEIL = 0.72f

    fun uri(context: Context): String? =
        runCatching { context.getSharedPreferences(PREF, Context.MODE_PRIVATE).getString(KEY_URI, null) }
            .getOrNull()

    fun save(context: Context, uri: String?) {
        context.getSharedPreferences(PREF, Context.MODE_PRIVATE).edit()
            .putString(KEY_URI, uri)
            .apply()
    }

    /** 记住系统给的长期读权限；失败不影响本次使用 */
    fun takePermission(context: Context, uri: Uri) {
        runCatching {
            context.contentResolver.takePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION
            )
        }
    }

    /**
     * 读成位图。**必须降采样**：相册里随手一张就是 4000×3000（48MB），
     * 全尺寸解进内存会直接把首页挤爆。
     */
    suspend fun load(context: Context): ImageBitmap? = withContext(Dispatchers.IO) {
        val path = uri(context) ?: return@withContext null
        runCatching {
            val u = Uri.parse(path)
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(u)?.use {
                BitmapFactory.decodeStream(it, null, bounds)
            }
            // 长边压到 1600 以内，够铺满 1080p 屏
            var sample = 1
            val longest = maxOf(bounds.outWidth, bounds.outHeight)
            while (longest / sample > 1600) sample *= 2

            val opts = BitmapFactory.Options().apply { inSampleSize = sample }
            context.contentResolver.openInputStream(u)?.use {
                BitmapFactory.decodeStream(it, null, opts)?.asImageBitmap()
            }
        }.getOrNull()
    }
}

/**
 * 铺底图 + 压暗层。放在 `GlassPageScaffold` 的最外层 Box 里、内容层之前。
 *
 * 没有设图时**什么都不画**（连一层透明 View 都不加），所以不开这个功能的用户零开销。
 */
@Composable
fun PageBackgroundLayer(veilColor: Color) {
    val ctx = LocalContext.current
    val img by produceState<ImageBitmap?>(null) {
        value = PageBackground.load(ctx)
    }
    val bitmap = img ?: return
    Image(
        bitmap = bitmap,
        contentDescription = null,
        contentScale = ContentScale.Crop,
        modifier = Modifier.fillMaxSize()
    )
    Box(Modifier.fillMaxSize().background(veilColor.copy(alpha = PageBackground.VEIL)))
}
