package com.qingjizhang.app.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * 自动记账的「待确认」队列（v2.13.0）。
 *
 * 通知/剪贴板识别到一笔之后不直接入账，先放这里，等用户在通知栏或首页确认。
 * 队列持久化在 SharedPreferences（JSON），进程被杀也不会丢。
 *
 * 设计取舍：
 * - 最多留 [MAX_PENDING] 条，超了丢最旧的（自动识别不该攒成一堆待办）
 * - 同金额 + 同分钟视为重复（微信有时会连发两条一样的）
 */
object CaptureCenter {

    private const val PREFS = "auto_capture_pending"
    private const val KEY = "pending"
    private const val MAX_PENDING = 5

    private val _pending = MutableStateFlow<List<AutoCapture.Draft>>(emptyList())
    val pending: StateFlow<List<AutoCapture.Draft>> = _pending

    /** 最新一条（首页提示条用） */
    fun latest(): AutoCapture.Draft? = _pending.value.lastOrNull()

    fun load(context: Context) {
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, null)
        _pending.value = runCatching { decode(raw) }.getOrDefault(emptyList())
    }

    /**
     * 收到一条新的识别结果：去重 → 入队 → 落盘 → 发通知栏提示。
     * 返回 true 表示真的入了队（重复的会被静默丢弃）。
     */
    fun offer(context: Context, draft: AutoCapture.Draft): Boolean {
        val list = _pending.value.toMutableList()
        val minute = draft.happenedAt / 60_000
        val duplicated = list.any {
            it.amountCents == draft.amountCents && it.happenedAt / 60_000 == minute
        }
        if (duplicated) return false
        list += draft
        while (list.size > MAX_PENDING) list.removeAt(0)
        _pending.value = list
        save(context, list)
        CaptureNotifier.show(context, draft)
        return true
    }

    /** 取走并移除一条（用户点了确认 → 打开记一笔面板） */
    fun consume(context: Context, draft: AutoCapture.Draft) {
        val list = _pending.value.toMutableList().apply { remove(draft) }
        _pending.value = list
        save(context, list)
        CaptureNotifier.cancel(context)
        if (list.isNotEmpty()) CaptureNotifier.show(context, list.last())
    }

    /** 清空（关掉开关或用户手动忽略） */
    fun clear(context: Context) {
        _pending.value = emptyList()
        save(context, emptyList())
        CaptureNotifier.cancel(context)
    }

    // ---------------- 持久化 ----------------

    private fun save(context: Context, list: List<AutoCapture.Draft>) {
        val arr = JSONArray()
        list.forEach { d ->
            arr.put(
                JSONObject().apply {
                    put("amount", d.amountCents)
                    put("expense", d.isExpense)
                    put("merchant", d.merchant)
                    put("note", d.note)
                    put("at", d.happenedAt)
                    put("conf", d.confidence)
                    put("source", d.source.name)
                    put("raw", d.rawText)
                }
            )
        }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString(KEY, arr.toString()).apply()
    }

    private fun decode(raw: String?): List<AutoCapture.Draft> {
        if (raw.isNullOrBlank()) return emptyList()
        val arr = JSONArray(raw)
        return (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            AutoCapture.Draft(
                amountCents = o.optLong("amount"),
                isExpense = o.optBoolean("expense", true),
                merchant = o.optString("merchant"),
                note = o.optString("note"),
                happenedAt = o.optLong("at"),
                confidence = o.optInt("conf"),
                source = runCatching {
                    AutoCapture.Source.valueOf(o.optString("source"))
                }.getOrDefault(AutoCapture.Source.NOTIFICATION),
                rawText = o.optString("raw")
            )
        }
    }
}
