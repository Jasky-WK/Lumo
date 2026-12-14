# jj2.md —— Lumo 第二轮交接

> 写于 2026-12-11 21:40，基线 `v3.0.1-beta9` / versionCode **218**。
> 前一轮在同一个仓库里交接过的 `jj1.md` 仍在根目录，两份不冲突：jj1 是"项目怎么用"，
> **jj2 只回答你问的两件事——这段时间做了什么、瓶颈到底在哪**。
> 本文所有数字都是当场用命令数出来的，命令附在 §1，可自行复验。

---

## 1. 事实快照

| 项 | 值 | 怎么验的 |
|---|---|---|
| 版本 | 3.0.1-beta9 / code **218** | `project/app/build.gradle.kts:30-31` |
| 主源码 | **204 个 .kt / 73,568 行** | `os.walk` 统计 |
| 测试 | **77 个类 / 795 处 `@Test` / 14,494 行** | `grep -rho "@Test" test \| wc -l` |
| DB | Room **v36**（只升不清） | — |
| 产物 | `历史版本/当前/Lumo-v3.0.1-beta9.apk` 3,254,996 B | `ls -l` |
| 构建 | `:app:testDebugUnitTest :app:assembleRelease --offline`，前次实测 **5′25″** | — |
| 工作区 | 源码干净；`jj1.md` 未跟踪；`.workbuddy-ai/memory/2026-12-10.md` 有未提交改动 | `git status` |

```bash
export JAVA_HOME=/d/linshi/jdk-17 ANDROID_HOME=/d/linshi/android-sdk
cd D:/linshi/traecost/project && ./gradlew :app:testDebugUnitTest :app:assembleRelease --offline
/d/linshi/android-sdk/build-tools/36.1.0/aapt2.exe dump permissions <apk>   # 必须无 INTERNET
```

**文档已经落后于代码**（接手第一件顺手事，成本 10 分钟）：

- `文档/产品/PRD.md` 头部写 `v3.0.1（versionCode 209）`，实际 218。
- `文档/规划/寸根逆向/09-对标待办台账.md` 最后更新停在 `v3.0.1`，**beta1~beta9 九版没回填**。
- `历史版本/当前/` 里堆了 **12 个 APK（38 MB）**，规矩是"留 2 版"。
- `设计/`、`文档/规划/` 全在 `.gitignore` 里 → 36 份设计稿和两套逆向档案**不随仓库走**，换机器就丢。

---

## 2. 这段时间做了什么（v2.87 → beta9）

**4 天 25 个提交**：12-08 五个、12-09 十个、12-10 四个、12-11 六个。节奏是"一版一件事"。

| 版本 | 做了什么 | 落点 |
|---|---|---|
| v2.87 | 胶囊 11 处收编成 `AppChip`；票根账单行；圆角 8 档 | `AppChip.kt` `TicketRow.kt`（票根后来拆了） |
| v2.88 | 首页重排：日牌堆 + 刻度尺取代蓝色 hero 卡；模块挪最末 | `HomeDeck.kt` `DayRuler.kt` |
| v2.89 | 首页四修（牌堆背面、最近五笔按日分组、底栏点不动改 `popBackStack`） | `HomeScreen.kt` `AppRoot.kt` |
| v2.90 | 账户页一叠卡（组内抽出），复用 `CardFace` 引擎 | `AccountDeck.kt` `AccountCard.kt` |
| v2.91 | **推翻 v2.90**：账户页退回简洁，卡面独立成页 | `AccountCardsScreen.kt` |
| v2.92 | 卡面页去卡顿（色带只画 8dp / 动画走绘制层 / 不读图）+ 抽卡手感 | 同上 |
| v2.93 | 卡面比例统一到 **1.752** | `CardFace.kt` |
| v2.94 | **1.752 被否**，回 **1.586**；卡堆按录屏实测重定；净资产条吸顶；yaw 视差 | `CardFace.kt` `AccountsScreen.kt` |
| v2.95 | 玻璃内发光/背光次高光、组件族、本机自然语言查询、动效九项 | `LiquidGlass.kt` `LedgerQuery.kt` |
| v2.96 | 卡面**五条根因**修正（混蓝锚/全圆角露缝/色带胶囊化/同色/常驻彩虹） | `CardFace.kt` |
| v2.97 | 随手记与记账模板合并（DB v36 `sortOrder`）；顶部玻璃提示 | `TemplateScreen.kt` `GlassToast.kt` |
| v2.98 | 通知挪到月结条一行；全站通知统一 `AppToast`；随手记三处统一 | `AppToast.kt` `QuickEntryVisuals.kt` |
| v3.0.0 | 卡堆/卡面按录屏 1:1 + pitch；自研 AGSL 玻璃放大；水面真 shader；主题整页扩散；**余额推演做完又删** | `GlassMagnify.kt` `WaterCaustics.kt` `ThemeReveal.kt` |
| v3.0.1 | 卡面页改「大卡 + 卡堆」两层；AGSL 上线前自检；弹簧收进 `Spring1D` | `AccountCardsScreen.kt` `GlassShaderGuard.kt` |
| beta1 | 周期账单变价（从 `Txn.ruleId` 反推，不建表）；**账户页卡面入口撤掉** | `RecurringPrice.kt` |
| beta2 | 投影自适应接到卡面本体；惯性拉伸；入口挪进设置 | `CardFace.kt` |
| beta3 | 手工关键帧轨道 `MotionTrack`（Catmull-Rom + asEasing） | `MotionTrack.kt` |
| beta4 | 设备静态分级 + 首帧标定（冷启动即定档，只降不升） | `DeviceTier.kt` |
| beta5 | 卡面箔光换自写 AGSL 连续光谱 | `CardFoil.kt` |
| beta6 | 卡面惯性甩动；左滑删除区拉伸；按场景玻璃分档 | `CardSpin.kt` `PerfPolicy.kt` |
| beta7 | 自定义页面底图（只存 URI + 降采样 1600） | `PageBackground.kt` |
| beta8 | 背景图 6 处问题 + 箔光串色（每卡一实例） | 同上 |
| beta9 | 背景图首帧不闪、释放旧 URI 权限、深色压暗降档、**甩动增益越死区**、弹窗 450→320ms | 同上 |

三条主线：**① 视觉复刻（占大头）② 玻璃/性能分档 ③ 数据小功能**。
新增 8 个纯函数测试类 56 例（`Spring1D / RecurringPrice / CardProjectionFit / MotionTrack / DeviceTier / CardFoil / CardSpin / PerfPolicy`）。

---

## 3. 瓶颈在哪（本文核心）

一句话：

> **瓶颈不是写不出代码，是没有"算不算对"的判据。**
> 没有判据的视觉复刻，迭代次数没有上界——**换更强的模型只提升单轮质量，不会让它在第 3 轮收敛。**

### 3.1 卡面的账：25 个提交里 16 个在卡面

```
git log --oneline db2f6b4^..HEAD | grep -ci "卡面|卡堆|叠卡|抽卡|箔光|甩"   → 16 / 25 = 64%
```

结构改了 **4 版**，比例来回 **2 次**，入口最后撤掉：

| 版本 | 结构方案 | 为什么被换 |
|---|---|---|
| v2.88 | 账户页点金额 → 行撑开露最近一笔 | 用户：本质仍是表 |
| v2.90 | 账户页一叠卡，点某组从组内抽出 | 层次太复杂，日常态挤 |
| v2.91 | 退回 v2.87 简洁 + 卡面独立成页 | 用户：抽卡放账户页太复杂 |
| v2.99 | 卡面页整页叠卡 + 抽卡 + pitch | 手感做不出"重量"，比例反复调 |
| v3.0.1 | 顶部 1 张 Full 大卡 + 下面 N 张 Head 卡堆 | 卡顿解决了，但"像不像"仍不满意 |
| beta1 | 入口撤进「设置 → 关于 → 卡面（实验）」 | 用户：做不好先藏起来 |

比例：`1.586 → v2.93 改 1.752 → v2.94 被否回 1.586`。

**注意这不是"越改越差"**：v2.96 五条根因、v2.99 卡面页专用材质、beta5 连续光谱，都是真实的进步。
问题是**每一轮都能再找出"还差一点"，而没有任何东西能判定"够了"**。

### 3.2 "判据"的四种来源，我们一种都没有

| 本可以用的判据 | 实际状态 |
|---|---|
| 基准截图 + 逐像素 diff | `设计/qa/` 只有 README，**0 张图**（制度建了、图没留，且整个 `设计/` 被 gitignore） |
| 竞品源码对照 | 厘米是 Compose 可反编译，但**箔光 AGSL 未导出**（只知 4 个 uniform 名）；存根是 Flutter AOT 快照，`libapp.so` 无 debug_info，**函数体读不到** |
| 真机自动截图回归 | 本机没有能跑 App 的设备，只能**用户装机后拍截图/录屏**给你们看 |
| 录屏逐帧量化 | 有，且是唯一可靠的：`ffmpeg -f rawvideo -pix_fmt rgb24` → numpy 逐像素扫（探针 `D:/linshi/cungen/ref/g1.py`）。**只能量几何，量不了"好看"** |

结论：几何可以说清（已钉进 `AccountDeckGeometryTest` 7 例），**观感永远只能"我觉得"**。
而用户给反馈的方式是结论式的（"丑得发毛"），不给坐标 → 下一轮只能猜 → 无限迭代。

### 3.3 上下文带宽：一轮卡面改动的固定开销约 3.4k 行

| 文件 | 行 | 为什么必须读 |
|---|---|---|
| `ui/components/CardFace.kt` | 965 | 卡面本体，全部数学 |
| `ui/AccountMonthlyScreen.kt` | 678 | 账户详情宿主（抽屉/翻面/甩动/投影） |
| `ui/theme/GlassPerf.kt` | 567 | 玻璃三档，卡面页性能受它控 |
| `ui/components/AccountCard.kt` | 571 | 卡面页卡体 |
| `ui/AccountCardsScreen.kt` | 292 | 大卡 + 卡堆 |
| `ui/components/AccountDeck.kt` | 187 | 卡堆布局（自定义 MeasurePolicy） |
| `ui/theme/CardFoil.kt` + `CardSpin.kt` | 195 | 箔光 AGSL / 甩动目标角 |
| **合计** | **3,455** | 还没算 09/08 台账、CHANGELOG、逆向 04 §6 |

一轮 ≈ 6~7 万 token 装载。**改两轮就 compact，compact 会丢掉"哪些方案被否过"** →
下一轮重开旧方案（v2.88 票根、v2.89 柜面各被否两次，都是这么来的）。

**这就是"性能不够"的真实形态**：不是算力，是 ① 判据缺失 ② 上下文带宽 ③ 构建+装机反馈延迟（每轮 6~8 分钟）三者叠加。
**带 1M 上下文的模型能缓解 ②，缓解不了 ①③。**

### 3.4 阈值/量纲 bug 反复出现（单测抓不到）

| 现象 | 真因 | 差值 |
|---|---|---|
| 卡面甩不动 | `pressVel × 20000` 稳态 2200，死区 2400 | 差 200 |
| 4GB 机被判低端 | 阈值 4000，Android 报**可用内存** 3.6~3.8GB | 差 200MB |
| 换图静默失效 | `takePersistableUriPermission` 上限 **128**，只 take 不 release | 配额耗尽 |

这类 bug 的共同点：**功能在，数值差一点点**。测试断言的是函数返回值，不是"稳态数值能不能越过阈值"。
接手后凡是带死区/阈值/配额的逻辑，都补一条"**输入典型值 → 输出必须越过阈值**"的断言。

### 3.5 误判率（前一轮已记录的 4 次，对你也成立）

"GlassPerf 三档会横跳"（错，有防抖）、"环形图没有最小角挤出"（错，`donutSweepAngles` 早就有）、
"折扣是缺口"（错，`Txn.discountCents` 有）、"投影自适应没做"（错，`cardProjectionFit` 早就存在，只是没接线）。

**73k 行代码里，记忆一定不如 `grep` 可靠。任何"我们没有 X"的判断，先 grep 再说。**

### 3.6 决策在没有判据时会摇摆（成本最高的部分）

比例、结构、入口三处摇摆过，每次都等于"重写 + 重测 + 重发版"。
接手后如果用户再说"还是丑"，**别直接改**，先问一句"这次以什么为准"——他手里有没有参照图/参照机，比参数更值钱。

---

## 4. 已经做过、别再走一遍

| 方案 | 结论 | 理由 |
|---|---|---|
| 票根账单行（EvenOdd 挖缺口） | ⛔ v2.87 做、v2.88 拆 | 用户："真是太丑了" |
| 抽屉柜面 + 手牌两层 | ⛔ 撤 | 存根没有这一层，加了像报表 |
| 卡面行 44dp（每张完整可见） | ⛔ 别和卡堆混 | 44/46dp 量的是**另一处的浅色小卡列表**，钱包页是真卡堆（见逆向 `10` 篇） |
| 比例 1.752 | ⛔ 试过被否 | 装机判定"卡面丑得发毛"，已回 1.586 / 卡高 228 |
| 余额推演（日均外推） | ⛔ 做完又删 | 真实账本误差太大；要做只能"已登记周期账单 + 手动预留" |
| 撕膜 / 品牌 logo / 风险行 / 快捷四宫格 / 三列数字 | ⛔ 用户 12-09 明确不做 | — |
| 卡面页改 `LazyColumn` | ⛔ 作废 | v3.0.1 改「1 Full + N Head」后常驻量已降，方案 A/B 都不必再选 |
| fork `kyant0:backdrop` 改透镜 | ⛔ 不必 | 库暴露 `runtimeShaderEffect`，已用自研 AGSL 插进效果链 |
| overscroll 形变 / 水面纹理采样 | ⛔ | 与 `LazyColumn` 冲突 / 日历卡拿不到背景纹理 |

---

## 5. 代码地图（只列接手必动）

| 文件 | 行 | 职责 / 陷阱 |
|---|---|---|
| `ui/components/CardFace.kt` | 965 | 卡面本体：`CardStyle` + 四段底色 + 光谱 + 拉丝 + 投影。**设计坐标 380×239.6**，文字是**基线** |
| `ui/components/AccountCard.kt` | 571 | 卡面页卡体，`drawnHeight()` 三态：Strip 8 / Head 46 / Full 228 |
| `ui/AccountCardsScreen.kt` | 292 | 1 张 Full + N 张 Head。**Full 卡只能有 1 张**（AGSL + 投影，多张必掉帧） |
| `ui/AccountMonthlyScreen.kt` | 678 | 账户详情：卡抽屉 + 逐月折叠 + 翻面/甩动 |
| `ui/theme/GlassPerf.kt` | 567 | 三档 + 自动降档。**有防抖（strongStrikes/upgradedOnce / 想加逻辑先读）**；`GlassPerfState` 是单例，改构造要清缓存 |
| `ui/theme/GlassShaderGuard.kt` | 78 | AGSL **1×1 试画**。所有新 shader 必须过它，否则装机才崩 |
| `ui/theme/Spring1D.kt` / `CardSpin.kt` | 76 / 56 | 弹簧四档；甩动目标角（死区 2400，增益 ×30000） |
| `ui/theme/PageBackground.kt` | 182 | 底图：只存 URI + 降采样 1600 + 全局单例位图 + `veil(dark)` |
| `data/Changelog.kt` | 1246 | App 内更新日志，**给用户看的白话，一版 2~4 条** |

红线没变：无 INTERNET / 金额 `Long` 分 / 统计只走 `StatsCaliber` / UI 只用 `Tokens.kt` 的圆角与字号档 / 玻璃只给控件层。

---

## 6. 接手后前 3 小时（建议照做，别先改卡面）

**Step 1（40 分钟）把数字对齐，不写业务代码**
跑一次 `git status` + 单测，确认 795 例基线；把 PRD 头版本、09 台账 beta1~9、`历史版本/当前/` 清到 2 版一次性补齐。

**Step 2（60 分钟）建"半张判据"——不需要真机的那一半**
已有录屏帧在 `D:/linshi/cungen/ref/`，探针脚本在 `g1.py|g1b.py|g2.py`。
写一个 `tools/card_probe.py`，从任意截图里输出：卡宽 / 卡高 / 圆角 / 露头高度 / 文字基线 / 四角色值，
和 `AccountDeckGeometryTest` 的期望值对拍。**这一步做完，"几何对不对"就再也不用问人了。**

**Step 3（30 分钟）补 3 条阈值断言**
`flingFlipTarget(typicalVel) > DEAD_ZONE`、`DeviceTier.of(3.6GB) == Mid`、`PageBackground.save()` 必须 release 旧 URI。

**Step 4（按需）只挑一件动手**
优先级：**分期**（唯一"用户会主动问"的功能缺口，要动 `Txn` 字段 + Migration，一次性把原币/对账/报销/凭证/锁定 5~8 个字段一起补，别分两次迁移）> 账单列表窗口化 > 设置页拆分（1,616 行）。
**卡面放在最后**，原因见 §3。

---

## 7. 未验证 / 需要用户拍板

**只在编译期验证过、必须装机确认的 4 处**：

1. `GlassMagnify.kt` 玻璃放大 AGSL（运行时才编译，靠 `GlassShaderGuard` 兜底）
2. `WaterCaustics.kt` 日历水面 shader
3. `ThemeReveal.kt` 主题色整页扩散的 `PixelCopy` 抓帧（"先抓帧后换肤"必须分两帧）
4. `HomeDeck.kt` 牌堆背面小字是否仍被切成半截

**要用户回答的 3 个问题**：

1. 卡面怎么办：A 保持现状藏在设置（推荐）／ B 继续调但必须先给参照图或参照机 ／ C 砍掉卡面页只留详情卡。
2. `设计/` 与 `文档/规划/` 要不要打 zip 单独交付（现在都不进 git，换机器全丢）。
3. 分期做不做（3~4 天，台账 `厘米记账逆向/08` §10 第 8 条）。

---

## 8. 收尾检查（每版打勾，数字已更新）

- [ ] 单测 0 失败（基线 **795 例 / 77 类**）
- [ ] `assembleRelease` 成功（约 5.5 分钟，别用 120s 默认超时）
- [ ] `aapt2 dump badging/permissions`：versionCode 正确 / `label=Lumo` / **无 INTERNET**
- [ ] APK → `历史版本/当前/`（**只留 2 版**），mapping → `归档/mapping/`
- [ ] 三处文档：`data/Changelog.kt`（白话 2~4 条）/ `CHANGELOG.md`（可写根因）/ `PRD.md`（**顺手改头部版本**）
- [ ] `09-对标待办台账.md` 状态回填（beta1~9 目前欠 9 版）
- [ ] `git commit`，message = "版本号 + 做了什么"
- [ ] 视觉类改动**附改前/改后截图**——这条一直没做到，正是卡面失控的起点

---

## 9. 一句话

> 功能层已经收尾，剩下的全是"像不像"；
> 而"像不像"在这个项目里**没有判据**，所以它吃了 25 个提交里的 16 个。
>
> 你接手后第一件事不是写更好的卡面，是**把判据补上**：先让"几何对不对"变成脚本能回答的问题，
> 再决定"观感"要不要继续投入。没有这一步，换谁来都是第 N 次重画同一张卡。
