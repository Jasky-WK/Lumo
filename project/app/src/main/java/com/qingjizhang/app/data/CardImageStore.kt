package com.qingjizhang.app.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

/**
 * 卡面图片的存取（v2.15.16）。
 *
 * 设计要点：
 * - 图片存在 App 私有目录 `filesDir/cards/`，卸载即删，不进相册；
 * - 数据库只存**相对文件名**，不存绝对路径（重装/换机后绝对路径会变）；
 * - 保存时统一压到 1080px 宽、JPEG 82%，一张卡面约 100~200KB；
 * - **不进备份**：一份备份本来几百 KB，塞几张图就变几十 MB，传微信都费劲。
 */
object CardImageStore {

    private const val DIR = "cards"

    /** 卡面显示宽度约 360dp，按 3x 屏算 1080px 已经够锐利 */
    private const val TARGET_WIDTH = 1080
    private const val JPEG_QUALITY = 82

    fun dir(ctx: Context): File {
        val d = File(ctx.filesDir, DIR)
        if (!d.exists()) d.mkdirs()
        return d
    }

    fun fileOf(ctx: Context, name: String): File = File(dir(ctx), name)

    /**
     * 从相册 Uri 读入并保存。
     *
     * 先用 `inJustDecodeBounds` 量出尺寸，算出采样率再解码——
     * 直接 decode 一张 4000×3000 的相机会吃掉 48MB 内存。
     */
    fun importFromUri(ctx: Context, uri: Uri): String? {
        return try {
            val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            ctx.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, opts)
            }
            if (opts.outWidth <= 0) return null

            val sample = calcSample(opts.outWidth, TARGET_WIDTH)
            val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sample }
            val src = ctx.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, decodeOpts)
            } ?: return null

            val scaled = if (src.width > TARGET_WIDTH) {
                val h = (src.height.toFloat() * TARGET_WIDTH / src.width).toInt().coerceAtLeast(1)
                Bitmap.createScaledBitmap(src, TARGET_WIDTH, h, true).also {
                    if (it != src) src.recycle()
                }
            } else {
                src
            }
            saveBitmap(ctx, scaled)
        } catch (e: Exception) {
            null
        }
    }

    /** 保存一张已经裁好的 Bitmap，返回文件名 */
    fun saveBitmap(ctx: Context, bmp: Bitmap): String? {
        return try {
            val name = "card_" + UUID.randomUUID().toString().take(12) + ".jpg"
            val f = File(dir(ctx), name)
            FileOutputStream(f).use { out ->
                bmp.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, out)
            }
            name
        } catch (e: Exception) {
            null
        }
    }

    /**
     * 读取卡面图。`reqWidthPx` 是屏幕上实际显示的像素宽，用来算采样率，
     * 避免为了一个 360dp 的卡面加载 1080px 的全图。
     */
    fun load(ctx: Context, name: String, reqWidthPx: Int = 1080): Bitmap? {
        if (name.isBlank()) return null
        return try {
            val f = File(dir(ctx), name)
            if (!f.exists()) return null
            val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(f.absolutePath, opts)
            val sample = calcSample(opts.outWidth, reqWidthPx.coerceAtLeast(200))
            BitmapFactory.decodeFile(
                f.absolutePath,
                BitmapFactory.Options().apply { inSampleSize = sample }
            )
        } catch (e: Exception) {
            null
        }
    }

    fun delete(ctx: Context, name: String) {
        if (name.isBlank()) return
        try {
            val f = File(dir(ctx), name)
            if (f.exists()) f.delete()
        } catch (_: Exception) {
        }
    }

    /** 清理没有被任何账户引用的图片（换卡面 / 删账户后留下的孤儿文件） */
    fun cleanOrphans(ctx: Context, referenced: Set<String>) {
        try {
            dir(ctx).listFiles()?.forEach { f ->
                if (f.name !in referenced) f.delete()
            }
        } catch (_: Exception) {
        }
    }

    private fun calcSample(srcWidth: Int, reqWidth: Int): Int {
        var sample = 1
        while (srcWidth / (sample * 2) >= reqWidth) sample *= 2
        return sample
    }

    /**
     * 解码一张用于裁剪的原图。限制最长边 2000px——
     * 没必要为了裁一张 1080px 的卡面去解 4000px 的相机原图。
     */
    fun decodeForCrop(ctx: Context, uri: Uri, maxSide: Int = 2000): Bitmap? {
        return try {
            val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            ctx.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, opts)
            }
            if (opts.outWidth <= 0) return null
            val longest = maxOf(opts.outWidth, opts.outHeight)
            val sample = calcSample(longest, maxSide)
            ctx.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
            }
        } catch (e: Exception) {
            null
        }
    }
}
