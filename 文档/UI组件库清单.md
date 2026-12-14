# UI 组件库清单（外部参考）

> 收集日期：2026-12-14
> 用途：以后想找交互 / 动效灵感时回翻。起点是 `easyui.site` 和 `leibox.pantoria.cn` 这两个站。
>
> **结论先行：这些站全是 React / Tailwind / Web 技术栈，Lumo 是 Kotlin + Jetpack Compose，App 代码一个都不能直接抄。**
> 价值只有两处：① 看效果与交互思路；② 确认某个东西该不该自研（下面已有清单能省掉重复造轮子）。

---

## 一、站点清单

### A 类：像 easyui.site —— React + Tailwind + 动效，可预览、可复制源码

| 站点 | 规模 / 许可 | 特点 |
|---|---|---|
| [reactbits.dev](https://reactbits.dev) | 200+，JS/TS 双版；**MIT + Commons Clause（禁转售）** | 最全，动画 / 背景 / 微交互分类清楚 |
| [magicui.design](https://magicui.design) | 150+，免费 MIT；shadcn CLI `@magicui` | 营销页动效最强，有 Number Ticker |
| [motion-primitives.com](https://motion-primitives.com) | 32 个，MIT | 产品内「克制动效」，最接近 easyui 的小而精 |
| [sonaui.com](https://sonaui.com) / [cult-ui.com](https://www.cult-ui.com) / [smoothui.dev](https://smoothui.dev) | MIT，TS + Tailwind + Motion | 偏界面控件（按钮 / 卡片 / 导航） |
| [animata.design](https://animata.design) / [kokonutui.com](https://kokonutui.com) | 181 / 100+ | 后者带 AI 界面组件 |

### B 类：像 LeiBox —— 中文、真实演示、多框架、面向 AI

| 站点 | 规模 | 特点 |
|---|---|---|
| [motionlab.uanx.online](https://motionlab.uanx.online) | 160 效果 | **CSS 变量可调参**、零依赖，附 `SKILL.md` 给 Agent 直接调参 |
| [kittenjam-motion-library.vercel.app](https://kittenjam-motion-library.vercel.app) | 327 效果 | 按 CSS / GSAP / Canvas 分，一键复制 AI 提示词 |
| [effectatlas.com/zh/](https://effectatlas.com/zh/) | 43 个 | 纯原生 JS，**注释是写给 AI 看的** |
| [hatlas.site](https://hatlas.site) | 166 交互演示 | 带 SKILL 装备库 |
| [guanmo-ai/ui-moments](https://github.com/guanmo-ai/ui-moments) | 884 示例 | 每个示例带精确源文件路径 |
| [webberui.com](https://webberui.com) | 533 组件 / 114 模板 | 繁中文档，**非开源许可** |

### C 类：导航与多框架

- **LeiBox**（`leibox.pantoria.cn`）是目前唯一「每个组件同时给 React / Vue / Svelte / Solid / Preact / 原生 TS 六版」的站；其余基本只有 React 系。
- 找更多站的导航索引：[componenthunt.dev](https://componenthunt.dev)、[lands]、[PickUI]。
- LeiBox 有 Skill 可装：`npx skills add https://leibox.pantoria.cn --skill leibox`。注意这是「让 AI 按效果搜组件」的**工作流**，不是 App 代码。

> 站点数据和组件数量是 2026-12-14 查到的，会变动，准确数字以官网为准。

---

## 二、按需求速查（回翻时先看这张表）

| 想找的效果 | 去哪个站看 | Lumo 里什么状态 |
|---|---|---|
| 数字滚动 / 计数动画 | magicui `number-ticker`、reactbits `CountUp` | **缺**，见第三节 |
| 玻璃拟态 / 液态玻璃 | 各站 glass 类 | **已有且更强**：`LiquidGlass` / `GlassSegBar` / AGSL |
| 卡片箔光 / 反光 | reactbits、magicui | **已有**：`CardFace` + `CardFoil`（自研 AGSL） |
| Toast / 浮层 | 各站 toast 类 | **已有**：`GlassToast` |
| 滑动删除 | 各站 swipe 类 | **已有**：`SwipeRow`（beta6 加了拉伸） |
| 拖拽排序 | 各站 drag 类 | **已有**：`AccountSortScreen` |
| 图表 / 热力 | 各站 chart 类 | **已有**：`Charts` / `HeatmapChart` / `GravityBubbleChart` |
| 逐月折叠 / 手风琴 | 各站 accordion 类 | **已有**：`AccountMonthlyScreen` |
| 关键帧运动曲线 | motion-primitives、Motion Lab | **已有**：`MotionTrack`（逐帧量存根得到，比 CSS 近似更准） |
| 列表首屏错峰入场 | reactbits / Motion Lab | 部分有：`BatchTxn` 批量打勾错峰；列表首屏**没有** |
| 共享元素转场（行→详情） | Motion Primitives | 没有；**不建议做**，见第三节 |

---

## 三、对 Lumo 的适配结论

### 唯一值得做的：数字滚动（Number Ticker）

- 全项目 grep `ticker` / `CountUp` / `animatedNumber` 等关键字 **0 处**。
- 落点：净资产条、本月支出、预算剩余金额。
- 做法：Compose 自写 `Animatable<Long>`，按「分」格式化（项目金额口径统一用分），挂 `AppMotionLevel` 做降级。
- 别直接抄 Web 代码：Web 版是 DOM 文本节点 + rAF，Compose 要用重组 / `derivedStateOf`，写法完全不同。

### 可选：列表首屏错峰入场

- `LazyColumn` 首屏 stagger 要实测掉帧，尤其低档机；先在有 `PerfPolicy` 的降级路径上试。

### 不建议：共享元素转场

- 项目有 `popBackStack` 导航修复史，再叠 NavHost + 玻璃层容易复发。收益低于风险。

### 已经有、别重复做

`GlassSegBar` / `LiquidGlass`、`CardFace` / `CardFoil`、`GlassToast`、`SwipeRow`、`AccountSortScreen`、`Charts` / `HeatmapChart` / `GravityBubbleChart`、`AccountMonthlyScreen`、`MotionTrack`、`BatchTxn` 错峰。

---

## 四、注意事项

1. **技术栈不通**：以上都 Web，Compose 只能「看效果、想思路、自己实现」。
2. **许可**：reactbits 是 MIT + Commons Clause，禁止转售；webberui 非开源。用前看清许可。
3. **别为了抄而抄**：Lumo 的玻璃与卡面是自研 AGSL，比这些站的 CSS `backdrop-filter` 近似更细，反向搬过来是降级。
4. 视觉类改动仍受项目约定约束：必须附「改前 / 改后」真机截图；同一组件连续 3 个版本出问题就回退简单方案（见 `项目目录说明.md`）。

---

## 更新记录

- 2026-12-14：初版，收录 17 个站点，附 Lumo 适配结论。
