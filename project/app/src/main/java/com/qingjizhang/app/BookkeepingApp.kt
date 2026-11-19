package com.qingjizhang.app

import android.app.Application
import android.os.StrictMode
import androidx.room.withTransaction
import com.qingjizhang.app.data.AccountLedgerSync
import com.qingjizhang.app.data.AppDatabase
import com.qingjizhang.app.data.DbGuard
import com.qingjizhang.app.data.Diagnostics
import com.qingjizhang.app.data.RecurringEngine
import com.qingjizhang.app.data.Seed
import com.qingjizhang.app.util.BootLog
import com.qingjizhang.app.widget.WidgetScheduler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * 应用入口：纯本地记账，不联网、无账号、无网络权限。
 *
 * 启动时做三件事（顺序不变，全部在后台线程）：
 * 1. 打开数据库后先做一次完整性自检（N25）：发现问题把现场留档到「下载/Lumo日志」，
 *    但**不阻塞、不崩溃**，照常继续启动
 * 2. 首次运行写入默认账本 / 分类 / 账户
 * 3. 周期记账补齐（上次打开到现在所有该生成的账单）
 */
class BookkeepingApp : Application() {

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        // P0-2：Debug 包开 StrictMode。启动链上任何「主线程读盘 / 写盘 / 连网」都会在
        // logcat 里打出 StrictMode 告警，防止以后优化被悄悄改回去。
        // Release 不装（有运行时开销），所以这里用 BuildConfig.DEBUG 门禁。
        installStrictModeIfDebug()
        BootLog.init(this)
        BootLog.installCrashHandler(this)
        BootLog.log(this, "Application.onCreate 开始")
        super.onCreate()
        BootLog.log(this, "Application.onCreate 完成（super 已调用）")
        appScope.launch {
            runCatching {
                BootLog.log(this@BookkeepingApp, "开始打开数据库")
                val db = AppDatabase.get(this@BookkeepingApp)
                BootLog.log(this@BookkeepingApp, "数据库已打开")
                // N25：启动自检（异步、不拖慢首帧；自检失败也只留档 + 打点，继续跑）
                val check = DbGuard.checkOnStartup(this@BookkeepingApp, db)
                BootLog.log(this@BookkeepingApp, "数据库自检：" + check.summary)
                // P2-2：把 account.ledgerIdsCsv 幂等同步进 account_ledgers 关系表
                // （老库升级 / 从旧备份恢复后，关系表都能在这里补齐）
                // v2.9.1v2：放在事务里，避免账户页在「删完还没插」的空窗期查到空列表
                val accountLinksFixed = db.withTransaction {
                    AccountLedgerSync.sync(db.openHelper.writableDatabase)
                }
                // v2.14.0：兜底是静默的——补了几个必须留档，否则真出问题时无从判断
                if (accountLinksFixed > 0) {
                    BootLog.log(
                        this@BookkeepingApp,
                        "账户关联表兜底修复 $accountLinksFixed 条（说明曾有账户失去账本关联）"
                    )
                }
                Seed.initIfEmpty(db)
                BootLog.log(this@BookkeepingApp, "预设数据已确保")
                // v2.24：抓一份环境快照（版本 / 库结构版本 / 数据量 / 玻璃档位），
                // 崩溃报告会原样带上。放在这里是因为此时库已打开、预设已补齐，计数才是准的。
                runCatching {
                    BootLog.setEnvSnapshot(Diagnostics.envSnapshot(this@BookkeepingApp, db))
                }
                RecurringEngine.catchUp(db)
                BootLog.log(this@BookkeepingApp, "周期记账补齐完成")
                // v2.73.0：重排小组件跨天刷新（重启手机后 AlarmManager 里的闹钟会丢）
                runCatching { WidgetScheduler.schedule(this@BookkeepingApp) }
            }.onFailure {
                BootLog.log(this@BookkeepingApp, "后台初始化失败：" + it.javaClass.name + " / " + it.message)
                // 连数据库都打不开（文件损坏等）：同样把现场留档，App 不静默崩溃
                runCatching { DbGuard.dumpFiles(this@BookkeepingApp, "数据库异常") }
            }
        }
    }

    /**
     * P0-2：只在 Debug 装 StrictMode。
     *
     * 关注的是「启动链不许碰主线程 IO」这条纪律：数据库开库、迁移、备份目录扫描
     * 都已经挪到 IO 线程（S1/S2），这里负责在以后有人改回去时立刻报警。
     * 只 penaltyLog，不崩溃——Debug 下的系统库调用（SharedPreferences 首次读等）
     * 偶尔也会命中，不能让开发流程被卡住。
     */
    private fun installStrictModeIfDebug() {
        if (!BuildConfig.DEBUG) return
        StrictMode.setThreadPolicy(
            StrictMode.ThreadPolicy.Builder()
                .detectDiskReads()
                .detectDiskWrites()
                .detectNetwork()
                .penaltyLog()
                .build()
        )
        StrictMode.setVmPolicy(
            StrictMode.VmPolicy.Builder()
                .detectLeakedClosableObjects()
                .detectLeakedRegistrationObjects()
                .penaltyLog()
                .build()
        )
    }
}
