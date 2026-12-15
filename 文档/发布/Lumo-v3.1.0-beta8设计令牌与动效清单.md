# Lumo v3.1.0-beta8 设计令牌与动效清单（T09）

> 盘点日期：2026-12-15（beta8 编码完成后复核）
> 范围：`project/app/src/main/java/com/qingjizhang/app/ui/` 下的圆角、字号、颜色字面量与动效规格。
> 原则：只做局部收敛与清单化，不做全站重设计；数值不变的令牌替换不改变 Standard / Full 档视觉。

## 一、动效规格

### 1.1 本轮收敛（字面量 → AppMotion）

| 位置 | 现状（改前） | 处理 | 保留理由 / 说明 |
|---|---|---|---|
| `AccountSortScreen.kt` `endDrag()` | `animate(leftover, 0f, animationSpec = tween(110))` | 改为 `motion.quick(110)`（`LocalAppMotion.current`） | 账户排序松手落位；Standard / Full 保持 110ms，Lite ≤160ms，Off 瞬时 |
| `TemplateScreen.kt` `onDragEnd` | `animate(leftover, 0f, animationSpec = tween(110))` | 改为 `motion.quick(110)` | 随手记模板排序松手落位，与账户排序同规则 |
| `SettingsScreen.kt` 主题色点脉冲 | `pulseP.animateTo(1f, tween(420, easing = FastOutSlowInEasing))` | 改为 `motion.quick(420, easing = FastOutSlowInEasing)` | 主题色点按下光晕；Standard / Full 420ms，Lite 压到 160ms，Off 不绘制残留光晕 |

### 1.2 明确保留的例外（均由 `AppMotion` 契约或专属参数管理）

| 位置 | 现状 | 处理 | 保留理由 |
|---|---|---|---|
| `theme/AppMotion.kt`、`theme/Motion.kt`、`theme/MotionTrack.kt`、`theme/Spring1D.kt` | 四档参数、页面转场、关键帧轨道、弹簧生成器 | 保留 | 动效参数唯一来源；调用点禁止直接写字面量，已有守卫测试 |
| `components/MenuMotion.kt:40,43` | `spring(BACK...)` / `spring(CONTENT...)` | 保留 | 仅提供两体弹簧参数，实际经 `AppMotion.menuBody()` 按档位降级 |
| `components/GravityBubbleChart.kt:171` | `spring<Float>(0.55f, StiffnessLow)` | 保留 | 作为 `motion.menuBody(..., liteMillis = 160)` 的 Standard / Full 参数 |
| `components/GravityBubbleChart.kt:188` | `infiniteRepeatable(tween(3600, LinearEasing))` | 保留 | 呼吸动画只在 Standard / Full 进入，Lite / Off 不创建无限动画 |
| `AccountCardsScreen.kt:107`、`components/AccountDeck.kt:76-77` | 显示/抽卡用 760ms 自定义贝塞尔，Lite 200ms，Off `snap()` | 保留 | 卡面（实验）专属整卡抽出节奏，已显式按四档分支；后续如需统一可抽 `AppMotion` 新规格 |
| 其余 `animate*AsState` 调用 | 共扫描到 47 处调用（20+ 文件） | 本轮不改 | 高风险一次性替换会改变页面级视觉；已迁移的高频组件（底栏、分段条、玻璃按压、金额滚动、设置色点等）均显式使用 `AppMotion` |

## 二、圆角与形状

| 位置 | 现状 | 处理 | 保留理由 |
|---|---|---|---|
| 全站 `Radius.*` 语义/数值档 | 共 336 处引用；`ContShapes.of/card/topRounded` 共 345 处调用 | 保留并作为默认路径 | v2.17.0 起圆角统一走连续曲率与 `Radius` 令牌 |
| `HomeModuleStrip.kt:366-367` | `neuRaised(18.dp)` / `ContShapes.of(18.dp)` | 改为 `Radius.chip`（18dp，数值不变） | 首页模块卡高频组件收敛到语义档 |
| `OverviewCalendarPane.kt:133` | `ContShapes.card(16.dp)` | 改为 `ContShapes.card()`（默认 `Radius.lg` = 16dp，数值不变） | 总览日历卡高频组件收敛 |
| `components/AnchorMenu.kt:264` | `RoundedCornerShape(with(density) { rPx.toDp() })` | 保留 | 锚点菜单展开时动态半径，无法用固定档位 |
| `OverviewTabs.kt:198` | `RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp)` | 保留 | 总览页签下沿单边小圆角指示器，非容器圆角 |
| `UnassignedAccountScreen.kt:90` | `RoundedCornerShape(topStart = Radius.lg, topEnd = Radius.lg)` | 保留 | 仅上两角圆，面板贴底结构 |
| `theme/ContShapes.kt`、`theme/Glass.kt`、`theme/Neumorph.kt` | 形状实现内部 | 保留 | 令牌与材质实现的底层定义 |

## 三、字号

| 位置 | 现状 | 处理 | 保留理由 |
|---|---|---|---|
| `theme/Tokens.kt` `TypeScale` | 五档：display 28 / page 22 / title 17 / body 14 / caption 11sp | 保留 | 全站页面与组件统一引用 |
| `HomeMonthSummary.kt:78` | `TextStyle(fontSize = 10.sp, ...)` | 保留（唯一字面量字号例外） | 月结摘要单行显示，292dp 窄屏下必须压住高度；改回 11sp 会破坏单行约束 |
| 其余 UI 源码 | 无 `fontSize = 数字.sp` 字面量 | 守卫测试覆盖 | 新代码必须走 `TypeScale` |

## 四、颜色

| 位置 / 分类 | 现状 | 处理 | 保留理由 |
|---|---|---|---|
| `theme/Theme.kt` 等主题文件 | 194 处 `Color(0x...)` | 保留 | 主题色板、深浅模式、语义色（Expense / Income 等）的唯一来源 |
| 业务 UI 源码 | 48 处 `Color(0x...)`，分布在 16 个文件 | 本轮不改，登记保留 | 主要是卡面材质配色（`CardFace.kt` 16 处）、图表/渐变强调色（`GravityBubbleChart`、`Charts`、`HomeModuleStrip`、`HomeBudgetCards` 等）、局部遮罩/高光（`Common`、`PageTitle`、`GlassSegBar` 等）。这些是语义色/品牌色/实验卡面素材色，需要单独产品评审后再抽令牌，禁止无差别替换 |
| `theme/Theme.kt` 之外新增颜色 | 不新增 | 收口 | 本轮只做令牌清单与动效/圆角收敛，不改任何颜色数值 |

## 五、自动化守卫与验证

- 新增 `DesignTokenGuardTest`：
  - 字面量 `tween/spring/keyframes` 只允许清单中的 4 个例外文件；
  - 字面量字号只允许 `HomeMonthSummary.kt` 的 10.sp；
  - 裸 `RoundedCornerShape` 只允许清单中的 3 个单边/动态半径例外。
- 四档回归：`AppMotionTest`、`UiAccessibilityRenderTest`（分段条 Off / Lite / Standard / Full 均渲染且语义存在）通过。
- 预期截图差异：本轮动效/圆角替换在 Standard / Full 档保持原时长/原数值（110ms、420ms、18dp、16dp），预期**无视觉差异**；Off / Lite 档的降级行为属于四档契约本身。真机改前/改后截图因 ADB 无设备尚未采集，待 T08/T11 真机采集时补证。
