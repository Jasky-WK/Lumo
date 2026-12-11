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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 自定义页面底图（v3.0.1-beta7 建，**beta8 重做**）。
 *
 * ## 存的是 URI，不复制文件
 * `OpenDocument` 选图后 `takePersistableUriPermission` 拿长期读权限，只把 URI 写进
 * SharedPreferences。好处是不占双份空间、换图不留垃圾；代价是用户删了原图就加载不出来，
 * 此时返回 null、页面退回纯色底，不报错。
 *
 * ## beta8 修掉的三件事
 * 1. **换图不刷新**：加 [version]，保存时 +1；`PageBackgroundLayer` 拿它当 `produceState` 的 key，
 *    换完图返回立刻重解，不用杀进程。
 * 2. **每个页面各解一张位图**（3 个页面 = 30MB）：解码结果做成**进程内单例缓存**，
 *    按 URI 命中，页面只读引用。
 * 3. **无法移除**：`save(ctx, null)` 会把缓存一起清掉，设置页也给了「移除」入口。
 */
object PageBackground {

    private const val PREF = "page_background"
    private const val KEY_URI = "uri"

    /** 底图上盖的那层底色不透明度 */
    const val VEIL = 0.72f

    /**
     * 版本号：每次 [save] +1。
     *
     * 它是**可观察状态** —— Compose 里读它的地方会在换图后自动重组，
     * 这是「换完图立刻生效」的全部机制（不用广播、不用重启）。
     */
    var version by mutableIntStateOf(0)
        private set

    /** 单例缓存：同一张图只解一次 */
    private var cached: ImageBitmap? = null
    private var cachedKey: String? = null

    fun uri(context: Context): String? =
        runCatching { context.getSharedPreferences(PREF, Context.MODE_PRIVATE).getString(KEY_URI, null) }
            .getOrNull()

    fun save(context: Context, uri: String?) {
        context.getSharedPreferences(PREF, Context.MODE_PRIVATE).edit()
            .putString(KEY_URI, uri)
            .apply()
        // 缓存失效 + 通知所有读 version 的地方重组
        cached = null
        cachedKey = null
        version++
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
     * 读成位图（带缓存）。**必须降采样**：相册里随手一张就是 4000×3000（48MB），
     * 全尺寸解进内存会直接把首页挤爆。
     */
    suspend fun load(context: Context): ImageBitmap? = withContext(Dispatchers.IO) {
        val path = uri(context) ?: return@withContext null
        if (cachedKey == path) return@withContext cached
        val decoded = runCatching {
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
        cached = decoded
        cachedKey = path
        decoded
    }

    /** 仅供测试：清掉缓存与版本号 */
    internal fun resetForTest() {
        cached = null
        cachedKey = null
        version = 0
    }
}

/**
 * 铺底图 + 压暗层。
 *
 * ⚠️ **必须放在 `pageBackdropLayer` 里面**（内容层），不能放外层：
 * 顶栏玻璃采样的是那一层的录制结果，底图放外层的话，顶栏区域采不到图，
 * 页面往下拉时会看到「顶栏一条纯色、下面有图」的断层。
 *
 * 没有设图时什么都不画（连一层透明 View 都不加），所以不开这个功能的用户零开销。
 */
@Composable
fun PageBackgroundLayer(veilColor: Color) {
    val ctx = LocalContext.current
    // 读 version：换图后这一行会让本 composable 重组，produceState 的 key 变化 → 重新解码
    val ver = PageBackground.version
    val img by produceState<ImageBitmap?>(null, ver) {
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
