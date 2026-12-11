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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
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

    /**
     * 当前解码好的底图（**全局唯一一份**）。
     *
     * v3.0.1-beta9：从 `produceState` 提到这里。原来每个页面各建一个 produceState、
     * 首帧都是 null，导致**每进一个页面图都会跳一下**。现在只有进程内第一次要等解码，
     * 之后所有页面首帧就能直接画。
     */
    var bitmap by mutableStateOf<ImageBitmap?>(null)
        private set

    /** 底图上盖的那层底色不透明度。深色主题本身底就深，再压 0.72 图就看不见了 */
    fun veil(dark: Boolean): Float = if (dark) 0.55f else 0.72f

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
        // v3.0.1-beta9：换图/移除时**释放旧 URI 的长期读权限**。
        // 不释放的话，每次换图都多占一个配额，Android 上限 128 —— 满了之后
        // takePersistableUriPermission 会静默失败（被 runCatching 吞掉），用户以为选图没生效
        val old = this.uri(context)
        if (old != null && old != uri) {
            runCatching {
                context.contentResolver.releasePersistableUriPermission(
                    Uri.parse(old),
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
        }
        context.getSharedPreferences(PREF, Context.MODE_PRIVATE).edit()
            .putString(KEY_URI, uri)
            .apply()
        // 缓存失效 + 通知所有读 version 的地方重组
        cached = null
        cachedKey = null
        bitmap = null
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
        // 同步到全局状态：其他页面下一次组合就能直接拿到，不用再等一帧
        bitmap = decoded
        decoded
    }

    /** 仅供测试：清掉缓存与版本号 */
    internal fun resetForTest() {
        cached = null
        cachedKey = null
        bitmap = null
        version = 0
    }
}

/** 上一次成功解码对应的 version，避免每次重组都重新解码 */
private var loadedVersion = -1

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
    val dark = LocalAppColors.current.isDark
    // 读 version：换图后这一行会让本 composable 重组
    val ver = PageBackground.version
    // 只在「还没图」或「刚换过图」时才解码；已有全局位图时首帧直接画，不闪
    LaunchedEffect(ver) {
        if (PageBackground.bitmap == null || loadedVersion != ver) {
            PageBackground.load(ctx)
            loadedVersion = ver
        }
    }
    val bitmap = PageBackground.bitmap ?: return
    Image(
        bitmap = bitmap,
        contentDescription = null,
        contentScale = ContentScale.Crop,
        modifier = Modifier.fillMaxSize()
    )
    Box(Modifier.fillMaxSize().background(veilColor.copy(alpha = PageBackground.veil(dark))))
}
