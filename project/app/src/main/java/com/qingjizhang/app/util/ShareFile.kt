package com.qingjizhang.app.util

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import java.io.File

/**
 * v2.10.0：把「下载」目录里的文件分享出去（Excel / CSV / 图片通用）。
 *
 * FileProvider 只暴露了 `cache/share/`（见 res/xml/file_paths.xml），
 * 所以这里先复制一份到 cache 再分享——只授权这一个文件，不把整个下载目录暴露给接收方。
 *
 * 失败由调用方 catch（比如没有文件、没有可分享的应用），不做静默吞异常。
 */
fun shareFile(context: Context, file: File, mime: String, title: String) {
    require(file.exists()) { "文件不存在" }
    val dir = File(context.cacheDir, "share").apply { mkdirs() }
    val copy = File(dir, file.name)
    file.copyTo(copy, overwrite = true)
    val uri = FileProvider.getUriForFile(context, context.packageName + ".fileprovider", copy)
    val send = Intent(Intent.ACTION_SEND).apply {
        type = mime
        putExtra(Intent.EXTRA_STREAM, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(Intent.createChooser(send, title))
}
