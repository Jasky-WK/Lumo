package com.qingjizhang.app.service

import android.app.Notification
import android.content.Context
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.qingjizhang.app.data.AutoCapture
import com.qingjizhang.app.data.CaptureCenter

/**
 * v2.13.0：自动记账的通知监听。
 *
 * 用户在系统设置里授予「通知使用权」后，系统会把通知投递到这里。
 * 我们只做一件事：把微信 / 支付宝 / 银行 / 短信的通知文本交给 [AutoCapture] 解析，
 * 命中就丢进 [CaptureCenter] 待确认队列（**不直接入账**）。
 *
 * 隐私边界：
 * - 只处理白名单包名，其余通知直接忽略、不留任何副本；
 * - 解析全在本机完成，不联网、不上传；
 * - 队列里只存解析出的金额 / 商户 / 时间与原文（原文用于让用户核对），最多 5 条。
 */
class CaptureListenerService : NotificationListenerService() {

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        val notification = sbn ?: return
        if (notification.packageName !in WATCHED) return
        if (!isEnabled(this)) return

        val extras = notification.notification?.extras ?: return
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
        val body = buildString {
            extras.getCharSequence(Notification.EXTRA_TEXT)?.let { append(it) }
            extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.let {
                val big = it.toString()
                // 很多通知的 bigText 就是 text 的重复，避免重复拼接
                if (big.isNotBlank() && !contains(big)) {
                    if (isNotEmpty()) append(' ')
                    append(big)
                }
            }
        }
        if (body.isBlank() && title.isBlank()) return

        val draft = AutoCapture.parse(
            AutoCapture.Input(
                title = title,
                text = body,
                source = AutoCapture.Source.NOTIFICATION,
                happenedAt = notification.postTime
            )
        ) ?: return

        CaptureCenter.offer(this, draft)
    }

    companion object {
        /** 开关存在同一个 prefs 里，服务侧直接读，不依赖 VM */
        private const val PREFS = "bookkeeping_prefs"
        private const val KEY_ENABLED = "adv_auto_capture"

        fun isEnabled(context: Context): Boolean =
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .getBoolean(KEY_ENABLED, false)

        /**
         * 只监听这些包：微信、支付宝、云闪付、常见银行、短信。
         * 不做全量监听——聊天记录、系统通知不该进我们的解析器。
         */
        val WATCHED = setOf(
            "com.tencent.mm",                     // 微信
            "com.eg.android.AlipayGphone",        // 支付宝
            "com.unionpay",                       // 云闪付
            "com.icbc",                           // 工商银行
            "com.chinamworld.main",               // 建设银行
            "com.chinamworld.bocmbci",            // 中国银行
            "com.android.bankabc",                // 农业银行
            "cmb.pb",                             // 招商银行
            "com.cmbchina.ccd.pluto.cmbActivity", // 招商银行掌上生活
            "com.bankcomm.Bankcomm",              // 交通银行
            "com.pingan.paces.ccms",              // 平安口袋银行
            "com.yitong.mbank.psbc",              // 邮储银行
            "com.ecitic.bank.mobile",             // 中信银行
            "com.android.mms",                    // 系统短信
            "com.google.android.apps.messaging",  // 信息
            "com.samsung.android.messaging",      // 三星信息
            "com.miui.smsextra"                   // MIUI 短信增强
        )
    }
}
