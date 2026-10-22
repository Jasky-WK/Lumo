package com.qingjizhang.app.data

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import com.qingjizhang.app.MainActivity
import com.qingjizhang.app.R
import com.qingjizhang.app.util.Money

/**
 * v2.13.0：自动记账的「识别到一笔」提醒。
 *
 * 识别成功只发一条通知，点进去就是预填好的记一笔面板——**不自动入账**。
 * 纯本地通知，不联网；通知内容只有金额与商户，不展示原始通知全文。
 */
object CaptureNotifier {

    private const val CHANNEL_ID = "auto_capture"
    private const val CHANNEL_NAME = "自动记账"
    private const val NOTIFY_ID = 4301
    private const val REQUEST_CODE = 4301

    fun show(context: Context, draft: AutoCapture.Draft) {
        if (Build.VERSION.SDK_INT >= 33 &&
            context.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        ensureChannel(context)

        val tap = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra("open", "capture")
        }
        var flags = PendingIntent.FLAG_UPDATE_CURRENT
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) flags = flags or PendingIntent.FLAG_IMMUTABLE
        val pi = PendingIntent.getActivity(context, REQUEST_CODE, tap, flags)

        val action = if (draft.isExpense) "支出" else "收入"
        val merchant = draft.merchant.ifBlank { "（未识别商户）" }
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_backup)
            .setContentTitle("识别到一笔$action ¥" + Money.text(draft.amountCents))
            .setContentText("$merchant · 点一下确认")
            .setStyle(NotificationCompat.BigTextStyle().bigText("$merchant · 点一下确认后就可以直接入账"))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(pi)
            .build()

        runCatching {
            (context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager)
                .notify(NOTIFY_ID, notification)
        }
    }

    fun cancel(context: Context) {
        runCatching {
            (context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager)
                .cancel(NOTIFY_ID)
        }
    }

    private fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val mgr = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (mgr.getNotificationChannel(CHANNEL_ID) != null) return
        mgr.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, CHANNEL_NAME, NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = "识别到支付通知时提醒你确认入账"
            }
        )
    }
}
