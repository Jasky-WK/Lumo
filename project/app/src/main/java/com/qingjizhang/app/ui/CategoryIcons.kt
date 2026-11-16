package com.qingjizhang.app.ui

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.ui.graphics.vector.ImageVector

/**
 * 分类图标体系（v2.23.0）。
 *
 * 之前只有 [categoryIconOptions] 里那 17 个手挑图标，用户建「奶茶」「话费」「房租」
 * 这类分类时经常挑不到合适的，只能落到「其他」。
 *
 * 现在按 **场景分组 + 支持搜索**，共 179 个（`material-icons-extended` 里现有 2084 个
 * rounded 图标的一小部分，全部离线、无网络请求）。v2.44.0 补了 11 个记账高频缺口：
 * 房租 / 房贷 / 物业 / 停车 / 维修 / 快递 / 利息 / 报销 / 税费 / 会员 / 红包。
 *
 * 三条约束：
 * 1. **key 只增不改**。key 落库在 `category.icon_key`，改一个 key 等于把老用户的分类图标清空。
 *    历史 key（food / bus / home / shop / fun / medical / gift / salary / invest / work /
 *    pet / edu / phone / sport / travel / other / none）全部保持原样、指向原图标。
 * 2. **新 key 不带分组前缀**，靠 `iconByKey` 全局唯一保证正确性；重名的用语义区分
 *    （如手表 `watch` 在购物组，智能手表用 `smartwatch`）。
 * 3. 自动分配（[autoIconKeyFor]）只从**经典 16 个**里挑，不从 179 个里随机——
 *    否则新建分类会随机冒出「划船」「疫苗」这种莫名其妙的图标。
 */
data class CatIcon(
    /** 落库的 key */
    val key: String,
    val icon: ImageVector,
    /** 选择器里显示的名字 */
    val label: String,
    /** 搜索用的别名（拼音首字母 / 口语叫法） */
    val tags: String = ""
)

/** 一个场景分组 */
data class CatIconGroup(val title: String, val icons: List<CatIcon>)

// ---------------- 分组目录 ----------------

val categoryIconGroups: List<CatIconGroup> = listOf(
    CatIconGroup(
        "餐饮美食", listOf(
            CatIcon("food", Icons.Rounded.Restaurant, "餐饮", "canting 吃饭 餐厅"),
            CatIcon("cafe", Icons.Rounded.LocalCafe, "咖啡", "kafei 奶茶 咖啡厅"),
            CatIcon("fastfood", Icons.Rounded.Fastfood, "快餐", "kuaican 汉堡 麦当劳"),
            CatIcon("pizza", Icons.Rounded.LocalPizza, "披萨", "pisa"),
            CatIcon("dessert", Icons.Rounded.Icecream, "甜品", "tianpin 冰淇淋 雪糕"),
            CatIcon("cake", Icons.Rounded.Cake, "蛋糕", "dangao 生日"),
            CatIcon("drink", Icons.Rounded.LocalDrink, "饮料", "yinliao 可乐 果汁"),
            CatIcon("bar", Icons.Rounded.LocalBar, "酒吧", "jiuba"),
            CatIcon("liquor", Icons.Rounded.Liquor, "酒水", "jiu 白酒"),
            CatIcon("bakery", Icons.Rounded.BakeryDining, "烘焙", "hongbei 面包"),
            CatIcon("lunch", Icons.Rounded.LunchDining, "午餐", "wucan 便当"),
            CatIcon("breakfast", Icons.Rounded.BreakfastDining, "早餐", "zaocan"),
            CatIcon("takeout", Icons.Rounded.TakeoutDining, "外卖", "waimai 打包"),
            CatIcon("dining", Icons.Rounded.LocalDining, "用餐", "yongcan"),
            CatIcon("ramen", Icons.Rounded.RamenDining, "面食", "mianshi 拉面 面条"),
            CatIcon("egg", Icons.Rounded.Egg, "鸡蛋", "jidan 食材"),
            CatIcon("kitchen", Icons.Rounded.Kitchen, "下厨", "xiache 做饭 食材"),
            CatIcon("menu", Icons.Rounded.RestaurantMenu, "菜单", "caidan")
        )
    ),
    CatIconGroup(
        "交通出行", listOf(
            CatIcon("bus", Icons.Rounded.DirectionsBus, "公交", "gongjiao 巴士"),
            CatIcon("car", Icons.Rounded.DirectionsCar, "汽车", "qiche 自驾 打车"),
            CatIcon("subway", Icons.Rounded.DirectionsSubway, "地铁", "ditie"),
            CatIcon("bike", Icons.Rounded.DirectionsBike, "自行车", "zixingche 单车"),
            CatIcon("walk", Icons.Rounded.DirectionsWalk, "步行", "buxing"),
            CatIcon("train", Icons.Rounded.Train, "火车", "huoche 高铁"),
            CatIcon("taxi", Icons.Rounded.LocalTaxi, "出租车", "chuzuche 滴滴"),
            CatIcon("moto", Icons.Rounded.TwoWheeler, "摩托", "motuo 电动车"),
            CatIcon("boat", Icons.Rounded.DirectionsBoat, "船", "chuan 轮渡"),
            CatIcon("ev", Icons.Rounded.EvStation, "充电", "chongdian 充电桩"),
            CatIcon("fuel", Icons.Rounded.LocalGasStation, "加油", "jiayou 油费"),
            CatIcon("toll", Icons.Rounded.Toll, "过路费", "guolufei 高速"),
            CatIcon("commute", Icons.Rounded.Commute, "通勤", "tongqin"),
            CatIcon("pedal", Icons.Rounded.PedalBike, "骑行", "qixing"),
            CatIcon("shuttle", Icons.Rounded.AirportShuttle, "摆渡", "baidu 机场"),
            CatIcon("tram", Icons.Rounded.Tram, "轻轨", "qinggui 有轨"),
            CatIcon("ecar", Icons.Rounded.ElectricCar, "电动车", "diandongche 新能源")
        )
    ),
    CatIconGroup(
        "居家生活", listOf(
            CatIcon("home", Icons.Rounded.Home, "居家", "jujia 家用 房子"),
            CatIcon("chair", Icons.Rounded.Chair, "家具", "jiaju 沙发"),
            CatIcon("bed", Icons.Rounded.Bed, "卧室", "woshi 床"),
            CatIcon("lamp", Icons.Rounded.Lightbulb, "照明", "zhaoming 灯泡"),
            CatIcon("water", Icons.Rounded.WaterDrop, "水费", "shuifei 水"),
            CatIcon("power", Icons.Rounded.Bolt, "电费", "dianfei 电 闪充"),
            CatIcon("clean", Icons.Rounded.CleaningServices, "保洁", "baojie 打扫 家政"),
            CatIcon("laundry", Icons.Rounded.LocalLaundryService, "洗衣", "xiyi 干洗"),
            CatIcon("counter", Icons.Rounded.Countertops, "厨房", "chufang 台面"),
            CatIcon("window", Icons.Rounded.Window, "窗户", "chuanghu"),
            CatIcon("door", Icons.Rounded.DoorFront, "门", "men 入户"),
            CatIcon("tv", Icons.Rounded.Tv, "电视", "dianshi"),
            CatIcon("wifi", Icons.Rounded.Wifi, "宽带", "kuandai 网络 wifi"),
            CatIcon("soap", Icons.Rounded.Soap, "洗护", "xihu 日用品 沐浴"),
            CatIcon("iron", Icons.Rounded.Iron, "熨烫", "yuntang 电熨斗"),
            CatIcon("ac", Icons.Rounded.AcUnit, "空调", "kongtiao 制冷"),
            CatIcon("yard", Icons.Rounded.Yard, "庭院", "tingyuan 阳台 绿植"),
            CatIcon("deck", Icons.Rounded.Deck, "露台", "lutai"),
            CatIcon("chairalt", Icons.Rounded.ChairAlt, "座椅", "zuoyi"),
            // v2.44.0：记账里最高频的几类居住支出原来一个都没有 ——
            // 用户建「房租」「物业」只能落回「其他」，而这几个每月都要记一次
            CatIcon("rent", Icons.Rounded.House, "房租", "fangzu 租金 租房"),
            CatIcon("mortgage", Icons.Rounded.RealEstateAgent, "房贷", "fangdai 按揭 还贷"),
            CatIcon("property", Icons.Rounded.Apartment, "物业", "wuye 物业费 小区"),
            CatIcon("parking", Icons.Rounded.LocalParking, "停车", "tingche 车位 停车费"),
            CatIcon("repair", Icons.Rounded.Build, "维修", "weixiu 修理 报修"),
            CatIcon("express", Icons.Rounded.LocalShipping, "快递", "kuaidi 物流 寄件")
        )
    ),
    CatIconGroup(
        "购物消费", listOf(
            CatIcon("shop", Icons.Rounded.ShoppingBag, "购物", "gouwu 买东西"),
            CatIcon("cart", Icons.Rounded.ShoppingCart, "超市", "chaoshi 购物车"),
            CatIcon("mall", Icons.Rounded.LocalMall, "商场", "shangchang"),
            CatIcon("store", Icons.Rounded.Storefront, "门店", "mendian 小店"),
            CatIcon("offer", Icons.Rounded.LocalOffer, "优惠", "youhui 折扣 券"),
            CatIcon("redeem", Icons.Rounded.Redeem, "兑换", "duihuan 礼券"),
            CatIcon("gift", Icons.Rounded.CardGiftcard, "礼品", "lipin 礼物"),
            CatIcon("clothes", Icons.Rounded.Checkroom, "服饰", "fushi 衣服 鞋"),
            CatIcon("jewelry", Icons.Rounded.Diamond, "珠宝", "zhubao 首饰"),
            CatIcon("watch", Icons.Rounded.Watch, "手表", "shoubiao"),
            CatIcon("basket", Icons.Rounded.ShoppingBasket, "篮子", "lanzi 生鲜"),
            CatIcon("flower", Icons.Rounded.LocalFlorist, "鲜花", "xianhua 花"),
            CatIcon("brush", Icons.Rounded.Brush, "美妆", "meizhuang 化妆"),
            CatIcon("palette", Icons.Rounded.Palette, "彩妆", "caizhuang 颜料")
        )
    ),
    CatIconGroup(
        "休闲娱乐", listOf(
            CatIcon("fun", Icons.Rounded.SportsEsports, "游戏", "youxi 电竞"),
            CatIcon("movie", Icons.Rounded.Movie, "电影", "dianying 影院"),
            CatIcon("music", Icons.Rounded.MusicNote, "音乐", "yinyue 会员"),
            CatIcon("theater", Icons.Rounded.Theaters, "演出", "yanchu 话剧 剧场"),
            CatIcon("basketball", Icons.Rounded.SportsBasketball, "篮球", "lanqiu"),
            CatIcon("soccer", Icons.Rounded.SportsSoccer, "足球", "zuqiu"),
            CatIcon("casino", Icons.Rounded.Casino, "博彩", "bocai 麻将"),
            CatIcon("party", Icons.Rounded.Celebration, "聚会", "juhui 庆祝 派对"),
            CatIcon("night", Icons.Rounded.Nightlife, "夜生活", "yeshenghuo KTV"),
            CatIcon("headphone", Icons.Rounded.Headphones, "耳机", "erji 听歌"),
            CatIcon("gamepad", Icons.Rounded.VideogameAsset, "手柄", "shoubing 主机"),
            CatIcon("pool", Icons.Rounded.Pool, "游泳", "youyong"),
            CatIcon("hike", Icons.Rounded.Hiking, "徒步", "tubu 爬山"),
            CatIcon("tennis", Icons.Rounded.SportsTennis, "网球", "wangqiu 羽毛球")
        )
    ),
    CatIconGroup(
        "医疗健康", listOf(
            CatIcon("medical", Icons.Rounded.MedicalServices, "医疗", "yiliao 看病"),
            CatIcon("hospital", Icons.Rounded.LocalHospital, "医院", "yiyuan 挂号"),
            CatIcon("medicine", Icons.Rounded.Medication, "药品", "yaopin 买药"),
            CatIcon("vaccine", Icons.Rounded.Vaccines, "疫苗", "yimiao 打针"),
            CatIcon("heal", Icons.Rounded.Healing, "康复", "kangfu 理疗"),
            CatIcon("heart", Icons.Rounded.MonitorHeart, "心率", "xinlv 心率监测"),
            CatIcon("blood", Icons.Rounded.Bloodtype, "血液", "xueye 献血"),
            CatIcon("safety", Icons.Rounded.HealthAndSafety, "健康保障", "jiankang 保险"),
            CatIcon("psych", Icons.Rounded.Psychology, "心理", "xinli 咨询"),
            CatIcon("spa", Icons.Rounded.Spa, "养生", "yangsheng 按摩 美容"),
            CatIcon("bio", Icons.Rounded.Biotech, "体检", "tijian 化验")
        )
    ),
    CatIconGroup(
        "人情往来", listOf(
            CatIcon("charity", Icons.Rounded.VolunteerActivism, "公益", "gongyi 捐款"),
            CatIcon("handshake", Icons.Rounded.Handshake, "合作", "hezuo 商务"),
            CatIcon("group", Icons.Rounded.Groups, "群体", "qunti 朋友 同事"),
            CatIcon("medal", Icons.Rounded.EmojiEvents, "奖励", "jiangli 奖金 奖杯"),
            CatIcon("diversity", Icons.Rounded.Diversity3, "社交", "shejiao 人际"),
            CatIcon("fav", Icons.Rounded.Favorite, "爱心", "aixin 关爱"),
            // v2.44.0：红包是我国记账里独立的一类收支，之前只有「奖励 / 公益」能勉强顶上
            CatIcon("redpacket", Icons.Rounded.Mail, "红包", "hongbao 压岁钱 礼金")
        )
    ),
    CatIconGroup(
        "学习教育", listOf(
            CatIcon("edu", Icons.Rounded.School, "学费", "xuefei 学校 教育"),
            CatIcon("book", Icons.Rounded.MenuBook, "书籍", "shuji 买书"),
            CatIcon("stories", Icons.Rounded.AutoStories, "阅读", "yuedu 课外书"),
            CatIcon("pc", Icons.Rounded.Computer, "网课", "wangke 电脑"),
            CatIcon("science", Icons.Rounded.Science, "科研", "keyan 实验"),
            CatIcon("calc", Icons.Rounded.Calculate, "计算", "jisuan 算术"),
            CatIcon("translate", Icons.Rounded.Translate, "外语", "waiyu 翻译 英语"),
            CatIcon("library", Icons.Rounded.LibraryBooks, "图书馆", "tushuguan"),
            CatIcon("history", Icons.Rounded.HistoryEdu, "文史", "wenshi 历史"),
            CatIcon("draw", Icons.Rounded.Draw, "美术", "meishu 画画")
        )
    ),
    CatIconGroup(
        "工作办公", listOf(
            CatIcon("work", Icons.Rounded.WorkOutline, "工作", "gongzuo 兼职"),
            CatIcon("business", Icons.Rounded.BusinessCenter, "商务", "shangwu 公文包"),
            CatIcon("badge", Icons.Rounded.Badge, "工牌", "gongpai 证件"),
            CatIcon("task", Icons.Rounded.Assignment, "任务", "renwu 待办"),
            CatIcon("doc", Icons.Rounded.Description, "文档", "wendang 文件"),
            CatIcon("print", Icons.Rounded.Print, "打印", "dayin 复印"),
            CatIcon("engineer", Icons.Rounded.Engineering, "工程", "gongcheng 技术"),
            CatIcon("build", Icons.Rounded.Construction, "施工", "shigong 维修 工具"),
            CatIcon("insight", Icons.Rounded.Insights, "分析", "fenxi 数据"),
            CatIcon("design", Icons.Rounded.DesignServices, "设计", "sheji 制图")
        )
    ),
    CatIconGroup(
        "理财收入", listOf(
            CatIcon("salary", Icons.Rounded.Payments, "工资", "gongzi 薪水 发薪"),
            CatIcon("invest", Icons.Rounded.TrendingUp, "理财", "licai 收益 上涨"),
            CatIcon("savings", Icons.Rounded.Savings, "储蓄", "chuxu 存钱 存折"),
            CatIcon("bank", Icons.Rounded.AccountBalance, "银行", "yinhang 机构"),
            CatIcon("wallet", Icons.Rounded.AccountBalanceWallet, "钱包", "qianbao 余额"),
            CatIcon("paid", Icons.Rounded.Paid, "收入", "shouru 到账"),
            CatIcon("dollar", Icons.Rounded.AttachMoney, "美元", "meiyuan 外汇"),
            CatIcon("yen", Icons.Rounded.CurrencyYen, "日元", "riyuan 外币"),
            CatIcon("chart", Icons.Rounded.ShowChart, "行情", "hangqing 股票 基金"),
            CatIcon("money", Icons.Rounded.MonetizationOn, "现金", "xianjin 钱"),
            CatIcon("card", Icons.Rounded.CreditCard, "信用卡", "xinyongka 刷卡"),
            CatIcon("receipt", Icons.Rounded.Receipt, "账单", "zhangdan 小票"),
            CatIcon("quote", Icons.Rounded.RequestQuote, "报价", "baojia 发票"),
            // v2.44.0：财务类高频缺口
            CatIcon("interest", Icons.Rounded.Percent, "利息", "lixi 利率 手续费"),
            CatIcon("reimburse", Icons.Rounded.FactCheck, "报销", "baoxiao 核销 对账"),
            CatIcon("tax", Icons.Rounded.Gavel, "税费", "shuifei 税 缴纳"),
            CatIcon("member", Icons.Rounded.CardMembership, "会员", "huiyuan 订阅 年费")
        )
    ),
    CatIconGroup(
        "出行旅游", listOf(
            CatIcon("travel", Icons.Rounded.Flight, "机票", "jipiao 飞机 旅行"),
            CatIcon("hotel", Icons.Rounded.Hotel, "住宿", "zhusu 酒店"),
            CatIcon("luggage", Icons.Rounded.Luggage, "行李", "xingli 箱子"),
            CatIcon("map", Icons.Rounded.Map, "地图", "ditu 导航"),
            CatIcon("explore", Icons.Rounded.Explore, "探索", "tansuo 景点"),
            CatIcon("beach", Icons.Rounded.BeachAccess, "海边", "haibian 度假"),
            CatIcon("camera", Icons.Rounded.CameraAlt, "相机", "xiangji 拍照"),
            CatIcon("trip", Icons.Rounded.TravelExplore, "出游", "chuyou 旅游"),
            CatIcon("photo", Icons.Rounded.PhotoCamera, "摄影", "sheying"),
            CatIcon("tour", Icons.Rounded.Tour, "跟团", "gentuan 导游")
        )
    ),
    CatIconGroup(
        "数码电器", listOf(
            CatIcon("phone", Icons.Rounded.Smartphone, "手机", "shouji 话费 流量"),
            CatIcon("devices", Icons.Rounded.Devices, "多设备", "duoshebei 平板"),
            CatIcon("keyboard", Icons.Rounded.Keyboard, "键鼠", "jianshu 外设"),
            CatIcon("mouse", Icons.Rounded.Mouse, "鼠标", "shubiao"),
            CatIcon("speaker", Icons.Rounded.Speaker, "音箱", "yinxiang 音响"),
            CatIcon("router", Icons.Rounded.Router, "路由器", "luyouqi"),
            CatIcon("memory", Icons.Rounded.Memory, "存储", "cunchu 硬盘 内存"),
            CatIcon("smartwatch", Icons.Rounded.Watch, "智能手表", "zhinengshoubiao 穿戴")
        )
    ),
    CatIconGroup(
        "宠物", listOf(
            CatIcon("pet", Icons.Rounded.Pets, "宠物", "chongwu 猫 狗"),
            CatIcon("cruelty", Icons.Rounded.CrueltyFree, "动物保护", "dongwubaohu 领养")
        )
    ),
    CatIconGroup(
        "运动健身", listOf(
            CatIcon("sport", Icons.Rounded.FitnessCenter, "健身", "jianshen 哑铃"),
            CatIcon("run", Icons.Rounded.DirectionsRun, "跑步", "paobu"),
            CatIcon("yoga", Icons.Rounded.SelfImprovement, "瑜伽", "yujia 冥想"),
            CatIcon("gym", Icons.Rounded.SportsGymnastics, "体操", "ticao"),
            CatIcon("ski", Icons.Rounded.DownhillSkiing, "滑雪", "huaxue"),
            CatIcon("row", Icons.Rounded.Rowing, "划船", "huachuan 赛艇"),
            CatIcon("martial", Icons.Rounded.SportsMartialArts, "搏击", "boji 武术")
        )
    ),
    CatIconGroup(
        "其他", listOf(
            CatIcon("other", Icons.Rounded.MoreHoriz, "其他", "qita 省略"),
            CatIcon("star", Icons.Rounded.Star, "收藏", "shoucang 星标"),
            CatIcon("bookmark", Icons.Rounded.Bookmark, "标记", "biaoji 书签"),
            CatIcon("label", Icons.Rounded.Label, "标签", "biaoqian"),
            CatIcon("flag", Icons.Rounded.Flag, "旗帜", "qizhi 目标"),
            CatIcon("notify", Icons.Rounded.Notifications, "提醒", "tixing 通知"),
            CatIcon("lock", Icons.Rounded.Lock, "保险", "baoxian 锁"),
            CatIcon("cloud", Icons.Rounded.Cloud, "云端", "yunduan"),
            CatIcon("category", Icons.Rounded.Category, "分类", "fenlei")
        )
    )
)

/** 「不显示图标」单独一项（不进分组，选择器里放最前面） */
val noIconOption: Pair<String, ImageVector> = "none" to Icons.Rounded.Remove

/** 扁平化的全部可选图标（key 全局唯一） */
val categoryIconOptions: List<Pair<String, ImageVector>> =
    categoryIconGroups.flatMap { g -> g.icons.map { it.key to it.icon } } + noIconOption

private val iconByKey: Map<String, ImageVector> = categoryIconOptions.toMap()

/** 全部图标的 key（含 none） */
val allIconKeys: List<String> = categoryIconOptions.map { it.first }

/**
 * 自动分配用的「经典 16 个」。
 *
 * 刻意不从 179 个里随机挑：用户没选图标时，应该落到「餐饮 / 交通 / 居家」这种
 * 一眼就懂的通用图标，而不是随机冒出「划船」「疫苗」。
 */
val autoIconKeys: List<String> = listOf(
    "food", "bus", "home", "shop", "fun", "medical", "gift", "salary",
    "invest", "work", "pet", "edu", "phone", "sport", "travel", "other"
)

/** 新建一级分类且没指定图标时，按现有数量自动挑一个经典图标 */
fun autoIconKeyFor(count: Int): String =
    autoIconKeys[Math.floorMod(count, autoIconKeys.size)]

/** 按 key 找图标；找不到返回 null */
fun iconFor(key: String): ImageVector? = iconByKey[key]

/**
 * 搜索：空查询返回全部分组；非空时按「名称 / key / 别名」模糊匹配。
 * 返回的分组保留原顺序，组内只留命中的图标。
 */
fun searchCategoryIcons(query: String): List<CatIconGroup> {
    val q = query.trim()
    if (q.isEmpty()) return categoryIconGroups
    val lower = q.lowercase()
    return categoryIconGroups.mapNotNull { g ->
        val hit = g.icons.filter {
            it.label.contains(q) ||
                it.key.contains(lower) ||
                it.tags.lowercase().contains(lower)
        }
        if (hit.isEmpty()) null else g.copy(icons = hit)
    }
}

/** 命中总数（搜索框下方显示「共 N 个」） */
fun countIcons(groups: List<CatIconGroup>): Int = groups.sumOf { it.icons.size }
