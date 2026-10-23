package com.qingjizhang.app.data

import android.app.NotificationManager
import android.content.ContentValues
import android.content.Context
import android.os.Build
import android.os.Environment
import android.os.PowerManager
import android.provider.MediaStore
import androidx.core.app.NotificationManagerCompat
import com.qingjizhang.app.BuildConfig
import com.qingjizhang.app.util.BootLog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * v2.9.1v1：诊断日志导出。
 *
 * 目的：论坛反馈问题时，用户能在手机上导出一份「够定位、又不泄露账目」的说明，
 * 不用靠口头描述或连电脑抓 logcat。
 *
 * 包含：App/设备信息、通知与电池优化状态、提醒开关与待入账数、数据量统计
 * （只有条数，不含金额 / 备注 / 账户名）、本次会话打点、最近 7 天崩溃报告。
 * 全程本地读写，不联网。
 */
object Diagnostics {

    const val FOLDER = "Lumo日志"
    private const val CRASH_DAYS = 7L
    private const val MAX_CRASH_FILES = 5
    private const val MAX_CRASH_CHARS = 40_000

    private val stamp = SimpleDateFormat("yyyyMMdd-HHmm", Locale.CHINA)

    /**
     * 生成并保存诊断包。
     * @return 保存位置的可读路径（「下载/Lumo日志/xxx.txt」），失败返回 null
     */
    suspend fun export(context: Context): String? = withContext(Dispatchers.IO) {
        val body = buildReport(context)
        val name = "Lumo诊断-" + stamp.format(Date()) + ".txt"
        // 1) 优先写「下载/Lumo日志」，用户能直接在文件管理器里拿到
        val inDownloads = runCatching { writeDownloads(context, name, body) }.getOrDefault(false)
        // 2) 无论成功与否都留一份在应用外部私有目录（兜底，也方便分享）
        runCatching {
            val dir = File(context.getExternalFilesDir(null), FOLDER)
            if (!dir.exists()) dir.mkdirs()
            File(dir, name).writeText(body)
        }
        if (inDownloads) "下载/$FOLDER/$name" else "应用目录/$FOLDER/$name"
    }

    /** 组装诊断正文 */
    suspend fun buildReport(context: Context): String = withContext(Dispatchers.IO) {
        val sb = StringBuilder()
        sb.appendLine("==== Lumo 诊断包 ====")
        sb.appendLine("生成时间：" + SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.CHINA).format(Date()))
        sb.appendLine("版本：" + BuildConfig.VERSION_NAME + "（versionCode " + BuildConfig.VERSION_CODE + "）")
        sb.appendLine("包名：" + context.packageName)
        sb.appendLine(
            "设备：" + Build.MANUFACTURER + " " + Build.MODEL +
                " · Android " + Build.VERSION.RELEASE + "（API " + Build.VERSION.SDK_INT + "）"
        )
        sb.appendLine("ABI：" + Build.SUPPORTED_ABIS.joinToString(","))
        sb.appendLine()
        sb.appendLine("---- 提醒相关 ----")

        // 通知总开关
        val notificationsOn = NotificationManagerCompat.from(context).areNotificationsEnabled()
        sb.appendLine("通知权限：" + if (notificationsOn) "已允许" else "已关闭（所有提醒都不会显示）")

        // 各渠道状态
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            listOf(
                "recurring_reminder" to "周期记账",
                "credit_reminder" to "信用卡还款",
                "budget_reminder" to "预算超支",
                "auto_backup" to "自动备份"
            ).forEach { (id, label) ->
                val ch = nm?.getNotificationChannel(id)
                val state = when {
                    ch == null -> "未创建（还没触发过）"
                    ch.importance == NotificationManager.IMPORTANCE_NONE -> "已关闭"
                    else -> "正常"
                }
                sb.appendLine("通知渠道·$label：$state")
            }
        }

        // 电池优化（国产 ROM 清理后台时会把本地闹钟一起清掉）
        val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
        val exempt = pm?.isIgnoringBatteryOptimizations(context.packageName) ?: false
        sb.appendLine("电池优化：" + if (exempt) "已豁免" else "未豁免（系统可能清后台、清闹钟）")

        // 提醒开关
        sb.appendLine("周期记账提醒开关：" + if (RecurringReminder.isEnabled(context)) "开" else "关")
        sb.appendLine("预算超支提醒开关：" + if (BudgetReminder.isEnabled(context)) "开" else "关")

        // 数据量与待入账（只统计条数，不涉及任何金额与备注）
        runCatching {
            val db = AppDatabase.get(context)
            val ledgers = db.ledgerDao().all().filter { it.deletedAt == 0L }
            val accounts = db.accountDao().all()
            var txns = 0
            var cats = 0
            ledgers.forEach { l ->
                txns += db.txnDao().countLive(l.id)
                cats += db.categoryDao().count(l.id)
            }
            val rules = db.ruleDao().enabledRulesOfLiveLedgers()
            val now = System.currentTimeMillis()
            val pending = rules.sumOf { RecurringEngine.pendingCount(it, now) }
            sb.appendLine("信用卡还款提醒账户数：" + accounts.count { it.creditRemind })
            sb.appendLine("待入账周期账单：" + pending + " 笔")
            sb.appendLine(
                "数据量：账本 " + ledgers.size + " · 账户 " + accounts.size +
                    " · 账单 " + txns + " · 分类 " + cats + "（不含金额与备注）"
            )
        }.onFailure {
            sb.appendLine("数据量：读取失败（" + (it.message ?: it.javaClass.simpleName) + "）")
        }

        // v2.14.0：数据自检——账户与账本的关联是否完整、有没有悬空数据。
        // 全是 COUNT 查询，不涉及金额/备注/账户名。
        sb.appendLine()
        sb.appendLine("---- 数据自检 ----")
        runCatching {
            sb.appendLine(DataIntegrity.describe(DataIntegrity.check(AppDatabase.get(context))))
        }.onFailure {
            sb.appendLine("自检失败（" + (it.message ?: it.javaClass.simpleName) + "）")
        }

        // 本次会话打点
        sb.appendLine()
        sb.appendLine("---- 本次会话打点（最近 200 条）----")
        val lines = BootLog.recentLines()
        if (lines.isEmpty()) {
            sb.appendLine("（无）")
        } else {
            lines.forEach { sb.appendLine(it) }
        }

        // 最近 7 天崩溃报告
        sb.appendLine()
        sb.appendLine("---- 最近 7 天崩溃报告 ----")
        val since = System.currentTimeMillis() - CRASH_DAYS * 24 * 60 * 60 * 1000
        val crashes = BootLog.crashFiles(context)
            .filter { it.lastModified() >= since }
            .take(MAX_CRASH_FILES)
        if (crashes.isEmpty()) {
            sb.appendLine("（没有崩溃记录）")
        } else {
            var budget = MAX_CRASH_CHARS
            crashes.forEachIndexed { i, f ->
                if (budget <= 0) return@forEachIndexed
                val text = runCatching { f.readText() }.getOrDefault("（读取失败）").take(budget)
                budget -= text.length
                sb.appendLine()
                sb.appendLine("### " + (i + 1) + " · " + f.name)
                sb.appendLine(text)
            }
        }

        sb.appendLine()
        sb.appendLine("---- 说明 ----")
        sb.appendLine("这份日志不包含金额、备注、账户名与任何账单内容；只用于定位闪退 / 提醒不响 / 数据量异常。")
        sb.appendLine("分享前可以自己打开确认一遍。")
        sb.toString()
    }

    /** 写「下载/Lumo日志」（Q+ 走 MediaStore，低版本写公共 Downloads） */
    private fun writeDownloads(context: Context, name: String, body: String): Boolean {
        val bytes = body.toByteArray()
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, name)
                put(MediaStore.Downloads.MIME_TYPE, "text/plain")
                put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/" + FOLDER)
            }
            val uri = context.contentResolver.insert(
                MediaStore.Downloads.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY),
                values
            ) ?: return false
            runCatching {
                context.contentResolver.openOutputStream(uri)?.use { it.write(bytes) }
            }.isSuccess
        } else {
            runCatching {
                @Suppress("DEPRECATION")
                val dir = File(
                    Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
                    FOLDER
                )
                if (!dir.exists()) dir.mkdirs()
                File(dir, name).writeBytes(bytes)
                true
            }.getOrDefault(false)
        }
    }
}
