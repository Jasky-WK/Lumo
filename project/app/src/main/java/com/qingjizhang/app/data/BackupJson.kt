package com.qingjizhang.app.data

import android.annotation.SuppressLint
import android.content.Context
import android.util.Base64
import androidx.sqlite.db.SupportSQLiteDatabase
import com.qingjizhang.app.BuildConfig
import com.qingjizhang.app.util.DateFmt
import org.json.JSONArray
import org.json.JSONObject

/**
 * v2.10.0：完整备份的「导出侧」（从 BackupManager 拆出）。
 *
 * 只负责把当前数据库与设置序列化成一份 JSON：整表导出（含回收站）、列类型、设置项。
 * 导入 / 预览 / 回滚仍在 BackupManager —— 导出与导入是两条独立路径，分开后各自好改。
 *
 * 格式常量（FULL_KIND / FULL_FORMAT_VERSION / PREFS_NAME / BLOB_PREFIX）与 Kind / kindOf
 * 留在 BackupManager，因为导入侧也在用，避免两边各存一份口径。
 */
internal object BackupJson {

    @SuppressLint("RestrictedApi")
    fun fullJson(context: Context): String {
        // 走 Room 自己的连接读，看到的一定是当前最新数据（含还在 WAL 里的那些）
        val raw = AppDatabase.get(context.applicationContext).openHelper.writableDatabase
        val root = JSONObject()
        root.put("app", "qingjizhang")
        root.put("kind", BackupManager.FULL_KIND)
        root.put("formatVersion", BackupManager.FULL_FORMAT_VERSION)
        root.put("createdAt", System.currentTimeMillis())
        root.put("createdAtText", DateFmt.isoDateTime(System.currentTimeMillis()))
        root.put("appVersionName", BuildConfig.VERSION_NAME)
        // Room 的 user_version：导入时用来告诉用户备份来自哪个库结构版本
        root.put("schemaVersion", raw.version)
        root.put("prefs", dumpPrefs(context))
        val tables = JSONObject()
        DbSql.userTables(raw).forEach { name -> tables.put(name, dumpTable(raw, name)) }
        root.put("tables", tables)
        return root.toString()
    }

    /** 整表导出（含回收站里 deletedAt>0 的行）：列名、列类型、全部行 */
    private fun dumpTable(raw: SupportSQLiteDatabase, table: String): JSONObject {
        val typeOf = DbSql.tableInfo(raw, table).associate { it.name to it.type }
        val obj = JSONObject()
        val cols = JSONArray()
        val types = JSONObject()
        val rows = JSONArray()
        raw.query("SELECT * FROM `$table`").use { c ->
            // 列名直接用游标给的（与每一行的下标严格对齐），类型按列名取
            val names = c.columnNames
            val kinds = names.map { BackupManager.kindOf(typeOf[it] ?: "") }
            names.forEach { n ->
                cols.put(n)
                types.put(n, typeOf[n] ?: "")
            }
            while (c.moveToNext()) {
                val row = JSONArray()
                for (i in names.indices) {
                    // 一律按字符串存（类型写在 types 里），避免 JSON 数字精度问题
                    val v: Any = when {
                        c.isNull(i) -> JSONObject.NULL
                        kinds[i] == BackupManager.Kind.BLOB ->
                            BackupManager.BLOB_PREFIX + Base64.encodeToString(c.getBlob(i), Base64.NO_WRAP)
                        else -> c.getString(i) ?: ""
                    }
                    row.put(v)
                }
                rows.put(row)
            }
        }
        obj.put("columns", cols)
        obj.put("types", types)
        obj.put("rows", rows)
        return obj
    }

    /** 设置项全量导出（不逐 key 硬编码，以后加设置项也不用改）：key -> {t:类型, v:值} */
    private fun dumpPrefs(context: Context): JSONObject {
        val values = JSONObject()
        context.getSharedPreferences(BackupManager.PREFS_NAME, Context.MODE_PRIVATE).all.forEach { (k, v) ->
            val entry = JSONObject()
            when (v) {
                is Boolean -> { entry.put("t", "bool"); entry.put("v", v.toString()) }
                is Int -> { entry.put("t", "int"); entry.put("v", v.toString()) }
                is Long -> { entry.put("t", "long"); entry.put("v", v.toString()) }
                is Float -> { entry.put("t", "float"); entry.put("v", v.toString()) }
                is String -> { entry.put("t", "string"); entry.put("v", v) }
                is Set<*> -> {
                    entry.put("t", "set")
                    val arr = JSONArray()
                    v.forEach { s -> arr.put(s?.toString() ?: "") }
                    entry.put("v", arr)
                }
                else -> return@forEach
            }
            values.put(k, entry)
        }
        val files = JSONObject()
        files.put(BackupManager.PREFS_NAME, values)
        val root = JSONObject()
        root.put("files", files)
        return root
    }
}
