package com.qingjizhang.app.data

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/** 账目类型 */
enum class TxnType { EXPENSE, INCOME, TRANSFER, LEND_BORROW }

/** 借贷方向：借出 / 借入 */
enum class Direction { NONE, LEND, BORROW }

/**
 * 账户类型（N19：用户自定义分组）。
 * 类型名按账本独立保存在 `account_types` 表里，账户的 type 直接存类型名称字符串，
 * 所以这里只保留「预设类型名称」常量：新建账本、老库升级时按它播种。
 */
object AccountType {
    const val NETWORK = "网络账户"
    const val BANK_CARD = "银行卡"
    const val CASH = "现金与储值"
    const val LEND = "借贷"
    const val OTHER = "其他"

    /**
     * v2.76.0：投资理财账户（基金 / 股票 / 余额宝这类平台账户）。
     *
     * 它是**账户**，不是新模块：余额照旧由流水算（转账进来就加），
     * 持仓只是「这笔钱分配给了哪些产品」，浮盈浮亏不参与余额与净资产。
     */
    const val INVEST = "投资理财"

    /**
     * 每个账本初始化时的预设类型（顺序即分组展示顺序）。
     * 投资理财追加在末尾（不抢位置），由用户用现有的账户排序自己决定放哪。
     */
    val presets: List<String> = listOf(NETWORK, BANK_CARD, CASH, LEND, OTHER, INVEST)

    /**
     * 是不是投资理财类账户。
     *
     * N19 起类型名用户可改，所以用「包含匹配」——和信用卡（[Account.isCreditCard]）同一套判断。
     * 改成「理财」「投资」都认，改成「基金账户」也认。
     */
    /**
     * v2.76.1：**只认类型名完全等于 [INVEST]**。
     *
     * ⚠️ 别再加 `contains("理财")` / `contains("投资")` 这种模糊匹配。
     * 老用户手里普遍存在「理财」「理财-基金」这类自定义账户类型的账户，
     * 模糊匹配会把它们一并当成本功能账户 —— 点进去是空持仓页，逐月账单一条都看不到，
     * 用户看到的就是「我的账户没了」。类型名是用户起的，不能拿来猜语义。
     */
    fun isInvest(typeName: String): Boolean = typeName.trim() == INVEST
}

/** 分类类型：支出 / 收入 */
enum class CategoryType { EXPENSE, INCOME }

/**
 * 互转子类型（N26）。
 * 与账户类型一样按账本独立存在 `transfer_kinds` 表里，账单只存名称字符串，
 * 所以这里只保留「预设名称」常量：新建账本、老库升级时按它播种。
 */
object TransferKind {
    const val COMMON = "互转"
    const val REPAY = "还款"
    const val INVEST_BUY = "理财买入"
    const val INVEST_SELL = "理财赎回"

    /** 每个账本初始化时的预设互转类型（顺序即胶囊展示顺序） */
    val presets: List<String> = listOf(COMMON, REPAY, INVEST_BUY, INVEST_SELL)
}

/** 自定义预算的统计口径（N30） */
object BudgetDirection {
    /** 支出口径（默认） */
    const val EXPENSE = 0

    /** 收入口径 */
    const val INCOME = 1
}

/**
 * 自定义预算（N30）：自定义事项 + 自定义时间段。
 *
 * - 时间段含首尾两天，即 [startMillis 当天 0 点, endMillis 当天 24 点)；
 * - [categoryId] / [accountId] = 0 表示不限制；[keyword] 为空表示不限制（匹配备注或对方）；
 * - [enabled] = false 表示暂停：定义与历史统计都保留，只是不再提示进度；
 * - 删除预算定义不影响任何历史账单与收支统计。
 */
@Entity(tableName = "budgets")
data class Budget(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val ledgerId: Long,
    /** 事项名，如「旅游基金」「学习支出」 */
    val name: String,
    /** 起始日期当天 0 点 */
    val startMillis: Long,
    /** 结束日期当天 0 点（含当天） */
    val endMillis: Long,
    /** 预算上限，单位：分 */
    val amountCents: Long,
    /** 0 = 支出，1 = 收入 */
    val direction: Int = BudgetDirection.EXPENSE,
    /** 绑定的分类 id；0 = 不限 */
    val categoryId: Long = 0L,
    /** 绑定的账户 id（账单主账户）；0 = 不限 */
    val accountId: Long = 0L,
    /** 关键词（匹配备注或对方，忽略大小写）；空 = 不限 */
    val keyword: String = "",
    /** 启用状态；false = 已暂停 */
    val enabled: Boolean = true,
    /**
     * v24（v2.41.0 · §8.2）：自动续期节奏。0 = 不循环（用 start/end），1 = 每月，2 = 每周，3 = 每年。
     *
     * 循环预算的 `startMillis` / `endMillis` 存的是**首次**区间，展示时按今天的日期
     * 往前/往后推到「当前这一期」，不用每天写库。有效期不落库，是为了避免
     * 「开一次 App 跑一次迁移式更新」这种副作用。
     */
    val recurKind: Int = 0,
    /**
     * v24：上月剩余自动滚入本期（只在 [recurKind] != 0 时有意义）。
     * 结转只影响「还可用多少」的显示，不改 [amountCents] 本身 —— 改额度会让历史对比失真。
     */
    val carryOver: Boolean = false,
    /**
     * v24：上级预算 id，0 = 顶层。
     *
     * 层级只用于展示与汇总（「本月总预算 ¥5000，其中旅游 2000、学习 800」），
     * **不做强制约束**：子预算之和超过父预算时只提示，不阻止保存 ——
     * 这类硬校验在记账 App 里只会让用户放弃使用预算功能。
     */
    val parentId: Long = 0L,
    val createdAt: Long = System.currentTimeMillis()
)

/** 周期频率 */
enum class Freq { DAILY, WEEKLY, MONTHLY, YEARLY }

/** 周期结束方式 */
enum class EndMode { NEVER, UNTIL, COUNT }

@Entity(tableName = "ledger")
data class Ledger(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String,
    val isDefault: Boolean = false,
    /** 月度预算，单位：分。0 表示未设置 */
    val monthlyBudgetCents: Long = 0L,
    /**
     * 删除时间。0 = 正常；>0 = 已进回收站，30 天后彻底删除。
     * N59：删除账本改为软删除——账本下的账单 / 账户 / 分类等数据原样保留，
     * 还原账本时一切照旧；彻底删除（回收站里操作）才级联清空。
     */
    val deletedAt: Long = 0L
)

@Entity(
    tableName = "account",
    indices = [Index(value = ["ledgerId", "deletedAt"])]
)
data class Account(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    /** 创建时所属账本 */
    val ledgerId: Long,
    val name: String,
    /** 账户类型名称：取值来自本账本的 account_types；N19 起用户可自定义（老数据存的是枚举名，迁移时已转成类型名） */
    val type: String = AccountType.OTHER,
    /** 初始余额，单位：分。只在内部参与余额计算，界面上不再展示 */
    val initialBalanceCents: Long = 0L,
    val sortOrder: Int = 0,
    /** 适用账本 id（逗号分隔）。空表示只用 ledgerId；多个账本可共用同一个账户 */
    val ledgerIdsCsv: String = "",
    /**
     * v18：账户卡面样式（0 = 自动分配，其余见 `ui.components.CardStyle`）。
     *
     * 只在账户详情页顶部的卡面上用，列表页不展示——列表每行放卡面会把信息密度拉太低。
     */
    val cardStyle: Int = 0,
    /**
     * v19：自定义卡面色（ARGB）。0 表示不用自定义色，走 [cardStyle] 的预设样式。
     *
     * 存 ARGB 而不是色板下标：用户可以用十六进制填任意颜色，色板只是快捷方式。
     */
    val cardColorArgb: Long = 0,
    /**
     * v20：卡号（用户自己填，可空）。
     *
     * 卡面上只显示后 4 位、前面打码——这样截图分享时不会把完整卡号暴露出去。
     */
    val cardNumber: String = "",
    /**
     * v21：卡面图片（相对路径，存在 App 私有目录下）。空 = 用「自己搭配」的渐变样式。
     *
     * 存相对路径而不是绝对路径：App 私有目录在重装/换机后路径会变。
     * 图片不进备份（否则一份备份从几百 KB 变成几十 MB），恢复后需要重新选。
     */
    val cardImagePath: String = "",
    /**
     * v22：卡面纹理。-1 = 跟随卡面样式自动，0 = 无，1 = 斜纹，2 = 网格，3 = 波纹。
     */
    val cardTexture: Int = -1,
    /** 是否计入净资产与总资产 */
    val countInNetWorth: Boolean = true,
    /** 隐藏账户：账户页默认不显示，长按总览卡可临时显示 */
    val hidden: Boolean = false,
    /** 账户备注，以浅灰小字显示在账户名后面 */
    val note: String = "",
    /**
     * N52 信用卡每月还款日：1~31，0 = 未设置。
     * 只对「信用卡」类型的账户有意义；遇到当月没有该日（如 31 号 / 2 月）取当月最后一天。
     */
    val creditDueDay: Int = 0,
    /** N52 信用卡还款日前一天提醒开关，默认关闭 */
    val creditRemind: Boolean = false,
    /**
     * v24（v2.41.0）：信用卡额度，单位：分。0 = 未设置。
     *
     * 只用来算「可用额度 = 额度 − 当前应还」，不参与净资产 —— 额度是银行的授信，
     * 不是自己的钱，计入资产会凭空多出一大笔。
     */
    val creditLimitCents: Long = 0L,
    /**
     * v24（v2.41.0）：账单日 1~28，0 = 未设置。
     *
     * 与 [creditDueDay]（还款日）是两件事：账单日决定「哪一段消费算本期」，
     * 还款日决定「什么时候要还」。上限取 28 是为了避开 2 月缺日，
     * 银行账单日也确实只给到 28。
     */
    val creditStatementDay: Int = 0,
    /** 删除时间。0 = 正常；>0 = 已进回收站，30 天后彻底删除 */
    val deletedAt: Long = 0L
) {
    /** N52：是不是信用卡账户（按账户类型名判断，N19 起类型名可自定义，所以用包含匹配） */
    val isCreditCard: Boolean
        get() = type.contains("信用")

    /** v2.76.0：是不是投资理财账户 —— 决定详情页走持仓视图还是逐月流水 */
    val isInvest: Boolean
        get() = AccountType.isInvest(type)
    /** 这个账户适用的账本 id 列表 */
    val ledgerIds: List<Long>
        get() = (if (ledgerIdsCsv.isBlank()) ledgerId.toString() else ledgerIdsCsv)
            .split(',')
            .mapNotNull { it.trim().toLongOrNull() }

    fun appliesTo(ledgerId: Long): Boolean = ledgerIds.contains(ledgerId)
}

/**
 * 账户类型（N19）：每个账本一份自定义分组列表。
 * 用独立表而不是枚举，是为了让用户能新建 / 改名 / 删除类型，并且按账本各自独立。
 */
@Entity(tableName = "account_types")
data class AccountTypeEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val ledgerId: Long,
    val name: String,
    val sortOrder: Int = 0
)

/**
 * 互转类型（N26）：每个账本一份自定义互转胶囊列表。
 * 与账户类型同构，用独立表让用户能新建 / 改名 / 删除，并且按账本各自独立。
 */
@Entity(tableName = "transfer_kinds")
data class TransferKindEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val ledgerId: Long,
    val name: String,
    val sortOrder: Int = 0
)

/**
 * 标签（N38）：每个账本一份自定义标签列表。
 * 与账户类型 / 互转类型同构，按账本隔离；账单与标签是多对多关系，关联表见 [TxnTagEntity]。
 */
/**
 * 记账模板（v2.42.0 · 总清单 §8.6）。
 *
 * 解决的问题很具体：每月固定那几笔（房租、话费、通勤卡充值、给家里的钱）每次都要
 * 重选分类、账户、再敲一遍备注。模板把这些字段存下来，面板顶部点一下就填好，只剩金额要确认。
 *
 * **只做收入 / 支出两类**：互转与借贷要两个账户（转出 + 转入），「填一半」反而比重新记更慢，
 * 而且模板里存两个账户很容易填错方向 —— 这是有意不做，不是漏了。
 *
 * 字段刻意与 [Txn] 同名同义，套用模板时是**逐字段拷贝**，不在这里算任何口径：
 * 模板只是「上一次怎么记」，不参与统计、不影响余额、不进回收站，删了也不影响历史账单。
 */
@Entity(tableName = "bill_template", indices = [Index("ledgerId")])
data class BillTemplate(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val ledgerId: Long,
    /** 模板名（面板横条上显示的字，如「房租」） */
    val name: String,
    /** 收入 / 支出；见类注释，不做互转与借贷 */
    val type: TxnType = TxnType.EXPENSE,
    /** 默认金额（分），0 = 不预填金额 */
    val amountCents: Long = 0L,
    val categoryId: Long = 0L,
    val accountId: Long = 0L,
    val note: String = "",
    val merchant: String = "",
    /** 标签 id，逗号分隔；标签被删了也不会出错（套用时按现存标签过滤） */
    val tagIdsCsv: String = "",
    /**
     * v2.50.0：口径开关也存进模板。
     *
     * 起因很具体：房租、给家里的钱、公司报销这些账，用户每次都要在面板上重新拨一遍
     * 「不计入收支 / 不计入预算」，模板只记住金额分类等于只记了一半。
     * 这两个开关是「这笔账怎么算」而不是「这笔账多少钱」，恰恰是最不该每次重填的部分。
     */
    val excludeFromStats: Boolean = false,
    val excludeFromBudget: Boolean = false,
    /** 退款 / 手续费 / 优惠（分）。与 [Txn] 同名同义，0 = 没有 */
    val refundCents: Long = 0L,
    val feeCents: Long = 0L,
    val discountCents: Long = 0L,
    /** 置顶：横条里永远排在最前，不受使用次数影响 */
    val pinned: Boolean = false,
    /** 用过几次。横条排序的次要键，用得多的更靠前 */
    val useCount: Int = 0,
    /**
     * v2.97.0：随手记的**手动顺序**（存根式拖拽把手）。
     *
     * 0 = 从没拖过，排序继续落到「置顶 → 用得多的 → 新建的」那套老规则里，
     * 老用户升级后顺序一点不变；一旦在随手记页拖过一次，全部写 0..n-1，
     * 之后以手动顺序为准（新增的模板写 max+1，追加到末尾）。
     */
    val sortOrder: Int = 0,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "tags")
data class TagEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val ledgerId: Long,
    val name: String,
    val sortOrder: Int = 0,
    val createdAt: Long = System.currentTimeMillis(),
    /**
     * v2.43.0：标签颜色，0~7 索引（见 ui/CatStyle.kt 的 `TagPalette`）。
     *
     * 只影响展示（徽标底色 / 色点），不参与任何统计口径；
     * 默认 0 就是升级前统一的青色，老标签不会因为迁移突然变色。
     */
    val colorIndex: Int = 0
)

/**
 * 账单-标签关联（N38）：一笔账单可以带多个标签，一个标签也可以用在多笔账单上。
 * 复合主键 (txnId, tagId) 天然去重；按本工程惯例不建外键，
 * 删除标签 / 账单时的关联行清理交给 Repository（见 Repository.deleteTag / purgeTxn）。
 */
@Entity(tableName = "txn_tags", primaryKeys = ["txnId", "tagId"])
data class TxnTagEntity(
    val txnId: Long,
    val tagId: Long
)

/** 列表展示用的投影：某个账单命中的标签名（N38，配合 TagDao.observeTagNamesByLedger 使用） */
data class TxnTagName(
    val txnId: Long,
    val name: String
)

/** v2.40.0 · §8.1：标签筛选要按 id 判，不是按名字（改名后已保存的智能账单仍然有效） */
data class TxnTagId(
    val txnId: Long,
    val tagId: Long
)

/**
 * 当月收入 / 支出合计（N60：SQL 聚合投影，配合 TxnDao.observeMonthIncomeExpense）。
 * 口径与 Repository.countsInStats / effectiveCents 一致，见 DAO 上的注释。
 */
data class MonthSum(
    val incomeCents: Long = 0L,
    val expenseCents: Long = 0L
)

/**
 * 备注记忆的一行（v2.26.0：SQL 聚合投影，配合 TxnDao.observeNoteHistory）。
 *
 * 以前是在已加载的全量账单列表上 `groupBy`，每记一笔就要把整本账扫一遍（O(n)）；
 * 改成 `GROUP BY note` 之后由 SQLite 走索引，且账单 Flow 再怎么变也不会带着备注列表重算。
 */
data class NoteStat(
    val note: String,
    /** 最近一次使用的时间戳，用于排序 */
    val lastAt: Long,
    /** 用过几次，同时间戳时按次数排 */
    val useCount: Int
)

/**
 * 分类使用次数（v2.73.0）。
 *
 * 桌面小组件要按「用得多不多」挑 4 个常用分类，原来是 `byLedger()` 拉全表再内存 groupBy，
 * 账攒到几千笔时每次刷新都在扫全表。改成 SQL `GROUP BY` 后只回几十行。
 */
data class CategoryUseCount(
    val categoryId: Long,
    val useCount: Int
)

/**
 * 商家记忆的一行（v2.37.0：SQL 聚合投影，配合 TxnDao.observeMerchantHistory）。
 *
 * 与 [NoteStat] 同构，但单独一个类：两者语义不同（一个是备注、一个是店铺），
 * 混用会让「商家候选」的代码看起来像在读备注历史。
 */
data class MerchantStat(
    val merchant: String,
    /** 最近一次使用的时间戳，用于排序 */
    val lastAt: Long,
    /** 用过几次，同时间戳时按次数排 */
    val useCount: Int
)

@Entity(tableName = "category")
data class Category(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val ledgerId: Long,
    val name: String,
    val type: CategoryType,
    val isPreset: Boolean = false,
    val sortOrder: Int = 0,
    /** 0 = 一级分类，否则为所属一级分类的 id */
    val parentId: Long = 0L,
    /** 一级分类图标 key（空 = 自动：按名称匹配，匹配不到就按顺序分配预设图标；"none" = 不显示图标） */
    val iconKey: String = "",
    /** 隐藏的分类（N27）：记一笔与统计里不出现，历史账单保留，可随时取消隐藏 */
    val hidden: Boolean = false
)

@Entity(
    tableName = "txn",
    indices = [
        Index(value = ["ledgerId", "dateMillis"]),
        Index(value = ["ledgerId", "deletedAt"]),
        Index(value = ["ruleId"])
    ]
)
data class Txn(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val ledgerId: Long,
    val accountId: Long,
    /** 互转时的转入账户 */
    val transferToAccountId: Long = 0L,
    /**
     * v2.43.0：互转时「实际到账金额」（分）。0 = 与 [amountCents] 相同（老账单全是这个语义）。
     *
     * 跨行转账会两边不等额：转出 1000、到账 998，差的 2 块是手续费 / 汇损。
     * 这个差额**只影响账户余额**（转出账户按 amountCents 扣、转入账户按本字段加），
     * 不进收支统计、也不进 [Repository.effectiveCents]——互转本来就不计收支，
     * 硬把它算成支出会让「总资产变化」对不上（见 Repository.transferInCents）。
     */
    val toAmountCents: Long = 0L,
    val categoryId: Long = 0L,
    val type: TxnType,
    val direction: Direction = Direction.NONE,
    /** 金额，单位：分，恒为正数，方向由 type/direction 表达 */
    val amountCents: Long,
    val counterparty: String = "",
    val note: String = "",
    val dateMillis: Long,
    val createdAt: Long = System.currentTimeMillis(),
    /** 由哪条周期规则生成；0 表示手动记账 */
    val ruleId: Long = 0L,
    /** 不计入收支：不影响收入/支出统计，但仍然改变账户余额 */
    val excludeFromStats: Boolean = false,
    /** 不计入预算：当月预算的「已用 / 剩余 / 超支提醒」不算它 */
    val excludeFromBudget: Boolean = false,
    /**
     * 报销 / 退款金额（分）。实计金额 = amountCents - refundCents，
     * 账户余额变动与收支统计都按实计金额算，原价与退款额都保留可查。
     */
    val refundCents: Long = 0L,
    /**
     * 手续费（N40），单位：分。如转账 / 交易手续费，实际支出要加上它。
     */
    val feeCents: Long = 0L,
    /**
     * 优惠（N40），单位：分。如满减 / 折扣，实际支出要减去它。
     * 实计金额 = amountCents - refundCents - discountCents + feeCents（见 Repository.effectiveCents）。
     */
    val discountCents: Long = 0L,
    /**
     * 报销管理（v2.69.0）累计已报销金额（分）。
     *
     * 与 [refundCents] 是两条互不相干的路：
     * - [refundCents] 是「这一笔当场就冲减」，实计金额直接变小，不产生任何流水；
     * - 本字段是「事后把几笔账单一起交上去报销」，**不改原支出**，只记已报多少，
     *   真正到账的钱由报销单生成的那笔收入流水表达（支出扣全额 + 收入加回来 = 净支出正确）。
     *
     * 可报额度 = [Repository.effectiveCents] − 本字段（见 `reimburseableCents`）。
     */
    val reimbursedCents: Long = 0L,
    /**
     * 报销管理（v2.71.0）**待报销**标记。
     *
     * 记一笔时在商家 / 标签那行后面按一下就能打上，报销中心会把带标记的账单排在最前面。
     * 它只是「先放这儿，回头一起交」的一个记号：
     * - 不参与任何金额口径（不影响余额、统计、预算）；
     * - 报销成功后由 `createReimbursement` 自动清掉，撤销报销单时再置回 true（回到待报销）。
     *
     * 为什么不复用 [reimbursedCents]：已报金额是**结果**，标记是**意图**（哪怕还剩额度，
     * 用户也可能不想再报了）。
     */
    val reimburseMarked: Boolean = false,
    /**
     * 借贷还款流水（N7）：这笔借贷是「收回 / 还出」时，指向被偿还的那笔借贷账单 id。
     * 0 = 普通账单（含原始借贷）。
     */
    val settledTxnId: Long = 0L,
    /** 删除时间。0 = 正常；>0 = 已进回收站，30 天后彻底删除 */
    val deletedAt: Long = 0L,
    /** 互转子类型（N26）：互转 / 还款 / 理财买入 / 理财赎回，或用户自定义的名称；非互转类型恒为 [TransferKind.COMMON] */
    val transferKind: String = TransferKind.COMMON,
    /**
     * 商家 / 店铺名（N61，v2.37.0，DB v23）。
     *
     * 与 [counterparty] 的区别：counterparty 是「借贷 / 应收应付」的对方是谁（人），
     * merchant 是「这笔钱花在哪家店」（地点）。两者可以同时有：在张三的店里借了他的钱。
     * 空串 = 没填。只做维度统计与搜索命中，不参与金额口径。
     */
    val merchant: String = "",
    /**
     * 这条账单是某条持仓流水（`holding_log`）生成的（v2.79.0，DB v34）。
     *
     * 加仓 / 定投 / 分红 / 卖出都会顺手写账单，改或删那条流水时必须能把对应的账单一起找到
     * 删掉重写，否则账实对不上。0 = 普通账单。
     */
    val holdingLogId: Long = 0L
)

@Entity(tableName = "recurring_rule")
data class RecurringRule(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val ledgerId: Long,
    val name: String,
    val type: TxnType = TxnType.EXPENSE,
    val amountCents: Long,
    val accountId: Long,
    val transferToAccountId: Long = 0L,
    val categoryId: Long = 0L,
    val counterparty: String = "",
    val note: String = "",
    val freq: Freq = Freq.MONTHLY,
    /** 每 N 个周期执行一次 */
    val interval: Int = 1,
    val startMillis: Long,
    val endMode: EndMode = EndMode.NEVER,
    val endMillis: Long = 0L,
    val endCount: Int = 0,
    val enabled: Boolean = true,
    /** 提前几天提醒，0 表示不提醒 */
    val notifyAheadDays: Int = 1,
    /** 已经生成到的时间点（不含），下次从这之后开始补齐 */
    val lastGeneratedMillis: Long = 0L,
    /** 已生成的期数 */
    val generatedCount: Int = 0
)

/** 应收应付方向（N44）：应收款 / 应付款 */
enum class ArApDirection { RECEIVABLE, PAYABLE }

/** 应收应付状态（N44）：待收 / 待付 → 已收 / 已付 */
enum class ArApStatus { PENDING, SETTLED }

/**
 * 应收应付（N44）。
 *
 * 记录一笔「还没真正发生」的钱：应收款（别人欠我）与应付款（我欠别人）。
 * - **不计入余额、不进主页账单流**：余额只统计 [Txn]，本表的记录天然不参与；
 * - 字段与「记一笔」对齐：记录时间 [dateMillis]、金额、分类、对方、备注；
 * - 结清（收款 / 付款）时在同一事务里生成一笔真实账单，并把这条记录**删除**（N45 修正 3），
 *   所以列表里只会剩下未结清（或分批结算后仍有剩余）的记录，[status] 恒为 PENDING；
 * - 支持分批收款 / 付款：只结清一部分时保留本行，用 [settledCents] 累计已收 / 已付金额，
 *   [settledAt] / [settledTxnId] 记录最近一次结算的时间与生成的账单，便于追溯。
 */
@Entity(tableName = "receivables")
data class ArAp(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    /** 所属账本；从记一笔 / 应收应付页保存时由 ViewModel 统一填入当前账本 id */
    val ledgerId: Long = 0L,
    val direction: ArApDirection,
    val status: ArApStatus = ArApStatus.PENDING,
    /** 金额，单位：分，恒为正 */
    val amountCents: Long,
    /** 记一笔里选的分类；0 = 未分类 */
    val categoryId: Long = 0L,
    /** 记一笔里选的账户；0 = 未指定（结算前不影响任何账户余额） */
    val accountId: Long = 0L,
    val counterparty: String = "",
    val note: String = "",
    /** 记录时间 */
    val dateMillis: Long,
    /** 最近一次结清（收款 / 付款）时间；0 = 还没结算过 */
    val settledAt: Long = 0L,
    /** 最近一次结算生成的真实账单 id；0 = 还没结算过 */
    val settledTxnId: Long = 0L,
    /** 已收 / 已付的金额（分）：分批收款 / 付款时小于 [amountCents]，剩余部分仍待收 / 待付 */
    val settledCents: Long = 0L,
    val createdAt: Long = System.currentTimeMillis()
)

/**
 * 账户 ↔ 账本关系（P2-2）。
 *
 * 替代 account.ledgerIdsCsv 逗号字符串的查询路径：CSV 列**保留不动**
 * （备份文件兼容 + 回填数据源），新查询走这张表；由 [AccountLedgerSync]
 * 把 CSV 幂等同步进来（启动时 / 账户写入后 / 恢复备份后）。
 * 按本工程惯例不建外键，清理交给 Repository。
 */
@Entity(tableName = "account_ledgers", primaryKeys = ["accountId", "ledgerId"])
data class AccountLedger(
    val accountId: Long,
    val ledgerId: Long
)

/**
 * 攒钱计划（v2.64.0）。
 *
 * ## 它是「归类」而不是「搬钱」
 * 一个计划 = **一组来源规则** + 一个目标金额。来源命中的进账累计起来就是「攒了多少」。
 * 不动账户余额、不生成任何流水 —— 攒钱计划只是把已经发生的进账按用途归拢起来看进度。
 * 真想搬钱，用户自己去记一笔互转，那笔互转自然会被「转入指定账户」这条规则命中。
 *
 * ## 规则（来源之间是 **或**）
 * - `includeIncome` + `categoryIdsCsv`：这些**收入分类**（绑一级含其二级）的进账；
 * - `includeTransfer` + `toAccountIdsCsv`：转入这些账户的互转。
 * 两条都空 = 命中不了任何账单，保存时界面会拦住。
 *
 * ## 两个时间不是一回事
 * - `startMillis..endMillis`：**统计时段**，决定算哪段时间的进账；
 * - `targetDateMillis`：**目标日期**，只是倒计时与「还剩几天」的提示，不参与筛选。
 *   0 = 不设目标日期。
 */
@Entity(tableName = "saving_plan", indices = [Index("ledgerId")])
data class SavingPlan(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val ledgerId: Long,
    /** 计划名，如「换新手机」「年度旅行」 */
    val name: String,
    /** 目标金额（分） */
    val targetCents: Long,
    /** 统计时段起点（当天 0 点） */
    val startMillis: Long,
    /** 统计时段终点（当天 0 点，含当天） */
    val endMillis: Long,
    /** 目标日期（当天 0 点）；0 = 不设 */
    val targetDateMillis: Long = 0L,
    /** 收入分类 id，逗号分隔；绑一级分类时含其下所有二级 */
    val categoryIdsCsv: String = "",
    /** 互转的转入账户 id，逗号分隔 */
    val toAccountIdsCsv: String = "",
    /** 来源含收入账单 */
    val includeIncome: Boolean = true,
    /** 来源含互转转入 */
    val includeTransfer: Boolean = true,
    val note: String = "",
    /** 手动勾选已完成（进度到了也不自动勾，由用户确认） */
    val done: Boolean = false,
    val doneAtMillis: Long = 0L,
    val sortOrder: Int = 0,
    val createdAt: Long = System.currentTimeMillis()
)

/**
 * 报销单（v2.69.0）。
 *
 * ## 它是「归集 + 一笔收入」，不是「改原账单」
 * 用户把若干条支出勾在一起交上去报销，到账后：
 * - 原支出**一分不改**（金额、退款、统计口径全都不动）；
 * - 生成**一笔收入**（[txnId]），金额 = [amountCents]，记到 [accountId] 这个账户上，
 *   分类用「报销款」（没有就现建）。
 * 于是「支出 100 + 收入 80」在账上表现为净支出 20，跟直觉一致，历史账也不用回填。
 *
 * ## 部分报销
 * 一条账单可以只报一部分：`reimburse_item.amountCents` 记本次报了多少，
 * 账单自己的 `txn.reimbursedCents` 累加已报总额，剩余额度可以下次再报。
 */
@Entity(tableName = "reimburse", indices = [Index(value = ["ledgerId", "dateMillis"])])
data class Reimburse(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val ledgerId: Long,
    /** 报销事由（如「3 月差旅」「医保报销」），可空 */
    val title: String = "",
    /** 收款账户（默认取选中账单的原账户，可改） */
    val accountId: Long,
    /** 本次报销到账金额（分）= 成员明细金额之和 */
    val amountCents: Long,
    /** 报销日期（生成的收入流水用同一天） */
    val dateMillis: Long,
    /** 生成的那笔收入流水 id */
    val txnId: Long = 0L,
    val createdAt: Long = System.currentTimeMillis()
)

/**
 * 报销单成员（v2.69.0）：报销单里的一条账单报了多少。
 *
 * [sourceCents] 存「加入这一单时它的可报额度」快照，只用于详情里显示 `报了 80 / 100`。
 * 账单后续被编辑过也不影响这张单的金额 —— 报销单是已经发生的事实，不回写。
 */
@Entity(
    tableName = "reimburse_item",
    indices = [Index(value = ["reimburseId"]), Index(value = ["txnId"])]
)
data class ReimburseItem(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val reimburseId: Long,
    val txnId: Long,
    /** 这一条本次报了多少（分） */
    val amountCents: Long,
    /** 加入时的可报额度快照（分） */
    val sourceCents: Long = 0L
)

/**
 * 投资理财账户下的单只持仓（v2.76.0）。
 *
 * 基金 / 股票 / 货币基金 / 黄金 / 保险 / 其他，一个资产账户（天天基金、同花顺、支付宝…）下面挂多条。
 *
 * ## 与账户余额的关系（唯一口径，v2.76.1 定稿）
 * **账户余额只认「初始余额 + 流水」**，持仓一分钱都不参与（见 `InvestLogic` 顶部注释）。
 * 持仓只表示「这笔钱分配给了哪些产品」：Σ [valueCents] = 已分配，余额 − 已分配 = 未分配。
 * ⚠️ 曾用持仓覆盖余额（v2.76.0），结果是转账进来的钱在余额里消失，不要再加回来。
 *
 * ## 浮亏浮盈与净资产
 * 市值变了，账户余额跟着变，净资产也就跟着变 —— 这是「计入净资产」的账户。
 * 若账户自己关掉 `countInNetWorth`，浮亏浮盈都不进净资产，只有卖出落袋那一刻
 * 由用户记一笔收入 / 互转才算数。这两件事分得很开，不要混。
 *
 * 金额单位一律「分」；份额 [units] 与净值 [netValue] 用 Double（基金份额天生是小数，
 * 净值 4 位小数）。市值是唯一的真值，份额 × 净值只用于回填和展示，不反向算市值。
 */
@Entity(
    tableName = "holding",
    indices = [Index("accountId"), Index("ledgerId")]
)
data class Holding(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val ledgerId: Long,
    /** 所属资产账户（应当是一张 type = 投资理财 的账户） */
    val accountId: Long,
    val name: String,
    /** 代码（基金 / 股票代码，可空） */
    val code: String = "",
    /** 品种名称，取值见 [kinds] */
    val kind: String = KIND_FUND,
    /** 持有份额；货币基金 / 余额宝这类可以填 0，直接按市值 */
    val units: Double = 0.0,
    /** 投入成本（分） */
    val costCents: Long = 0L,
    /** 当前净值 / 单价；0 = 不用净值，市值直接填 */
    val netValue: Double = 0.0,
    /** 当前市值（分）——唯一真值。只用来算「已分配多少」，**不参与**账户余额（v2.76.1） */
    val valueCents: Long = 0L,
    val note: String = "",
    /**
     * 所属基金分组（v2.79.0，表 `holding_groups`）；0 = 未分组。
     *
     * 用户要的是「和账户分类一样」：能自己新建 / 改名 / 排序 / 删除，
     * 分组只是展示用的篮子，**不影响任何金额口径**。
     */
    val groupId: Long = 0L,
    val sortOrder: Int = 0,
    /** 市值最后更新时间（毫秒） */
    val updatedAt: Long = 0L,
    val createdAt: Long = System.currentTimeMillis()
) {
    /** 浮动盈亏（分）= 市值 − 成本。正数浮盈，负数浮亏 */
    val profitCents: Long get() = valueCents - costCents

    /** 收益率（成本为 0 时返回 0，不除零） */
    val profitRatio: Float
        get() = if (costCents <= 0L) 0f else profitCents.toFloat() / costCents

    companion object {
        const val KIND_FUND = "基金"
        const val KIND_STOCK = "股票"
        const val KIND_CASH_FUND = "货币基金"
        const val KIND_GOLD = "黄金"
        const val KIND_INSURANCE = "保险"
        const val KIND_OTHER = "其他"

        val kinds = listOf(KIND_FUND, KIND_STOCK, KIND_CASH_FUND, KIND_GOLD, KIND_INSURANCE, KIND_OTHER)
    }
}

/**
 * 定投计划（v2.77.0）。
 *
 * 一条计划 = 某只持仓 + 每期金额 + 周期 + 扣款日。到日子自动「加仓一次」：
 * 按当时持仓的净值折算份额，钱从账户余额里扣（记一笔不计入统计的「投资买入」）。
 *
 * ## 为什么不做后台服务
 * 本项目纯本地、无 INTERNET、不发通知，没必要上 WorkManager 常驻。
 * 打开 App 时由 `Repository.runDueAutoInvest` 把漏掉的期数一次补上（有上限），
 * 关掉 App 的那几天不会丢，只是晚几天落账 —— 与「本地记账」的定位一致。
 *
 * ## 允许透支
 * [allowOverdraft] 默认 true：余额不够也照扣，未分配额度变成负数。
 * 这是用户明确要的（基金定投本来就不该因为账上没钱而失败）。
 */
@Entity(
    tableName = "auto_invest",
    indices = [Index("holdingId"), Index("ledgerId")]
)
data class AutoInvest(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val ledgerId: Long,
    /** 挂在哪只持仓上；持仓被删时连带删计划 */
    val holdingId: Long,
    /** 每期金额（分） */
    val amountCents: Long,
    /** 周期，取值见 [periods] */
    val period: String = PERIOD_MONTHLY,
    /** 每周几（1=周一 … 7=周日）或每月几号（1~28）；按 [period] 解释 */
    val dayOfPeriod: Int = 1,
    /** 余额不够也照扣 */
    val allowOverdraft: Boolean = true,
    val enabled: Boolean = true,
    /** 下次扣款日（毫秒，当天 9:00）；到期后由 runDueAutoInvest 推进 */
    val nextAt: Long = 0L,
    /** 最后一次真正扣款的日期（毫秒），仅用于展示 */
    val lastRunAt: Long = 0L,
    val createdAt: Long = System.currentTimeMillis()
) {
    /** 「每月 15 日」这类人话 */
    val label: String get() = AutoInvestLogic.label(period, dayOfPeriod)

    companion object {
        const val PERIOD_WEEKLY = "WEEKLY"
        const val PERIOD_BIWEEKLY = "BIWEEKLY"
        const val PERIOD_MONTHLY = "MONTHLY"

        val periods = listOf(PERIOD_WEEKLY, PERIOD_BIWEEKLY, PERIOD_MONTHLY)

        fun periodName(period: String): String = when (period) {
            PERIOD_WEEKLY -> "每周"
            PERIOD_BIWEEKLY -> "每两周"
            else -> "每月"
        }
    }
}

/**
 * 基金分组（v2.79.0 / DB v35）：和账户分类（[AccountTypeEntity]）同构。
 *
 * 每个账本一份，理财账户页的子账户按它分段展示（「指数基金」「债基」「黄金」…）。
 * 用独立表而不是 `Holding` 上的字符串，是为了能排序、能改名、能删了把持仓退回未分组。
 * ⚠️ 纯展示用：不参与余额、市值、盈亏任何计算。
 */
@Entity(
    tableName = "holding_groups",
    indices = [Index("ledgerId")]
)
data class HoldingGroup(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val ledgerId: Long,
    val name: String,
    val sortOrder: Int = 0
)

/**
 * 单只持仓（子账户）的操作流水（v2.78.0 / DB v33）。
 *
 * 用户的心智模型：**投资理财账户是一整个账户页，每只持仓就是里面的一个子账户**，
 * 点进子账户要能看到它自己的一份流水 —— 和账单一样，买入 / 定投 / 卖出 / 分红 /
 * 净值更新全都留在里面，而不是只改个数字就没了痕迹。
 *
 * ⚠️ 这是**流水**不是**账单**：本表不参与账户余额计算（余额只认 `txn`），
 * 它只是把「这只产品发生过什么」按时间排出来。真正动钱的那几笔同时也写进了 `txn`，
 * 所以账单页照样能看到「投资买入 / 投资收益」；`quote` 这种不动钱的动作只有这里记，
 * 否则账单里会冒出 ¥0.00 的怪东西。
 */
@Entity(
    tableName = "holding_log",
    indices = [Index("holdingId"), Index("ledgerId"), Index("accountId")]
)
data class HoldingLog(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val ledgerId: Long,
    val accountId: Long,
    val holdingId: Long,
    /** 动作类型，取值见 [types] */
    val type: String,
    /** 动钱金额（分）：加仓 / 定投 = 扣款额，卖出 = 到账额，分红 = 分红额；改净值时为 0 */
    val amountCents: Long = 0L,
    /** 份额变化（+ 买入、− 卖出）；改净值时为 0 */
    val unitsDelta: Double = 0.0,
    /** 动作发生时的净值（0 = 这次没填净值） */
    val netValue: Double = 0.0,
    /** 动作之后的市值（分），供列表右侧展示 */
    val valueAfter: Long = 0L,
    /** 动作之后的成本（分） */
    val costAfter: Long = 0L,
    /** 卖出落袋差额（分）：正 = 赚，负 = 亏 */
    val gainCents: Long = 0L,
    /** 这个动作之后的**总份额**（v2.79.0）：改流水后重放要用它当锚点 */
    val unitsAfter: Double = 0.0,
    /** 卖出：钱转到哪个账户；0 或本账户 = 留在本账户当现金（重放用） */
    val toAccountId: Long = 0L,
    /** 卖出：是否全部卖出（重放用，避免按比例误判） */
    val allOut: Boolean = false,
    /**
     * 这条记录**改写了成本**（v2.79.0）。
     *
     * 成本正常是推出来的（建仓 + 加仓 − 卖出部分），只有用户手动改「投入成本」时才需要
     * 一个覆盖点。重放时只有带这个标记的记录才会用它的 `costAfter` 覆盖成本，
     * 否则改早期流水的金额会被后来的净值快照把成本又改回去。
     */
    val costOverride: Boolean = false,
    val note: String = "",
    /** 业务日期（用户选的那天，账单同款口径） */
    val dateMillis: Long,
    val createdAt: Long = System.currentTimeMillis()
) {
    companion object {
        /** 建仓（第一次填这只产品） */
        const val TYPE_CREATE = "create"
        /** 更新净值 / 市值 */
        const val TYPE_QUOTE = "quote"
        /** 加仓 */
        const val TYPE_ADD = "add"
        /** 定投扣款（自动补跑） */
        const val TYPE_AUTO = "auto"
        /** 卖出 */
        const val TYPE_SELL = "sell"
        /** 现金分红 */
        const val TYPE_DIVIDEND = "dividend"
        /** 红利再投 */
        const val TYPE_REINVEST = "reinvest"

        val types = listOf(TYPE_CREATE, TYPE_QUOTE, TYPE_ADD, TYPE_AUTO, TYPE_SELL, TYPE_DIVIDEND, TYPE_REINVEST)

        fun typeName(type: String): String = when (type) {
            TYPE_CREATE -> "建仓"
            TYPE_QUOTE -> "更新净值"
            TYPE_ADD -> "加仓"
            TYPE_AUTO -> "定投扣款"
            TYPE_SELL -> "卖出"
            TYPE_DIVIDEND -> "分红"
            TYPE_REINVEST -> "红利再投"
            else -> "操作"
        }
    }
}
