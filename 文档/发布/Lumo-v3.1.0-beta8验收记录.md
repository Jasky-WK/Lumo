# Lumo v3.1.0-beta8 验收记录（待真机采集）

> 建立日期：2026-12-15
> 版本：v3.1.0-beta8（versionCode 230，数据库 v36）
> 状态：**代码、单测、Release 构建与交付物已核对；真机视觉 / 动效 / TalkBack 验收未完成。** 2026-12-15 检查 ADB 无已连接设备、无可用模拟器，`设计/qa/` 仍为 0 张 PNG。T02 按用户要求跳过，本记录不把 Robolectric 渲染或脚本试跑当作真机验收通过。

## 1. 已核对的交付物

| 项 | 结果 |
|---|---|
| APK | `历史版本/当前/Lumo-v3.1.0-beta8.apk`（3,271,380 字节，约 3.12 MB） |
| SHA-256 | `35e436a274977cf8a114b849aa01fe762e7d7a746fca7c8e425dc5a224880608` |
| MD5 | `6bbb9d5723e6bfaba816956164a30620` |
| Manifest（aapt2） | package `com.qingjizhang.app`，versionCode 230，versionName `3.1.0-beta8`，minSdk 26，targetSdk 34，compileSdk 37，application-label `Lumo` |
| 权限（aapt2） | 仅 `WRITE_EXTERNAL_STORAGE`（maxSdk 28）、`POST_NOTIFICATIONS`、`DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION`；无 `INTERNET` |
| 签名（apksigner） | v2 校验通过（v1 / v3 / v3.1 / v4 未启用）；证书 SHA-256 `1a8d4e3d6d019494ae4ade49da8eb9bb0f54686c7c5f639007f763578b6f97fc` |
| 自动化 | `build_release.ps1 -Version 3.1.0-beta8` 执行 `:app:testDebugUnitTest :app:assembleRelease`：89 个测试类、848 项测试，0 失败 / 0 错误 / 0 跳过（测试耗时 28.9s）；Release 构建产出并于 17:33:22 复制为当前 APK |
| Mapping | `归档/mapping/mapping-3.1.0-beta8.txt`（86,730,243 字节） |
| 归档 | `历史版本/当前/` 仅保留 beta8、beta7；beta6 已移入 `历史版本/测试版/v3.1.0/` |

## 2. T07–T11 完成项与证据

| 任务 | 已落地内容 | 代码/测试证据 | 未完成 / 限制 |
|---|---|---|---|
| T07 玻璃与降级一致性 | `PerfPolicy.levelFor` 增加 `lockedByUser`，手动锁定档位不再被 LongList / Overlay 场景改写；`AppRoot` 通过 `LocalGlassLocked` 下发，`GlassPage` / `GlassOverlay` 读取；`GlassPerf` 自动降级/升级、校准、重探测写入诊断日志，文案改为“本次启动按设备分级重新尝试”；`GlassShaderGuard` 的日志调用加 `runCatching`，API < 33 直接判否并缓存，探测异常只回落不崩溃 | `GlassPerfStateTest` 20 项、`PerfPolicyTest`（`CardSpinTest`）7 项、`GlassShaderGuardTest` 2 项全部通过 | 真机 API 33+ 滚动 / 记账 / 切页无误降级、手动「完整 / 仅模糊 / 纯色」稳定性、日志与截图均未采集；低端机与 API < 33 真机未验证 |
| T08 读屏与无障碍 | 底栏 `BottomBar` 与 `GlassSegBar` 改用 `selectable(selected, role = Role.Tab)`，底栏图标 `contentDescription = null` 避免与可见文字重复朗读 | `UiAccessibilityRenderTest` 3 项通过：深色 + 320dp 窄屏 + 1.5x 字号、蓝/绿/白三主题下 `GlassSegBar` 可绘制、6 个页签暴露 `Selected` / `Role.Tab` / 文本、四档动效均可渲染；`ContrastTest` 10 项仍通过；BottomBar 有源码守卫 | `BottomBar` 因 capsule 库类文件版本 65 在 JDK 17 Robolectric 下报 `UnsupportedClassVersionError`，未做渲染态语义验证；真机 TalkBack 记账 / 总览 / 撤销删除主路径与全页深色/大字截图未采集 |
| T09 令牌与动效去漂移 | 账户排序、模板排序落位、设置页主题色点光晕改走 `LocalAppMotion` / `motion.quick`；首页模块卡圆角改 `Radius.chip`、总览日历卡改 `ContShapes.card()`（同值）；新增 `文档/发布/Lumo-v3.1.0-beta8设计令牌与动效清单.md` 登记动效、圆角、字号、颜色现状与保留例外 | `DesignTokenGuardTest` 3 项通过：字面量 `tween/spring/keyframes` 仅允许 `AccountCardsScreen` / `AccountDeck` / `GravityBubbleChart` / `MenuMotion`；字面量 `fontSize = N.sp` 仅允许 `HomeMonthSummary`；裸 `RoundedCornerShape(` 仅允许 `AnchorMenu` / `OverviewTabs` / `UnassignedAccountScreen` | 令牌收敛不改变视觉数值；真机渲染对照未做 |
| T10 UI 判据脚本 | 新增 `project/tools/ui_probe.ps1`（PowerShell 5.1 + System.Drawing）：几何量测、差异比对、区域探针、35 张 QA 矩阵校验、Markdown 报告，退出码 0/1/2；附 `ui_probe_regions.example.json` 与 `project/tools/README.md` | 试跑：现有 10 张真实渲染样图自比全部 PASS（退出码 0，差异 0%，几何差 0px，`project/build/ui-probe/trial-same.md`）；反例差异 19.073%、几何差 30px 超阈值 FAIL（退出码 1，`trial-fail.md`）；区域 JSON 试跑输出 `entryPanel` 行（`trial-region.md`） | 示例区域坐标未在真机校准；真实 QA 基线为 0/35，`-RequireQaMatrix` 尚未在真机图上验证 |
| T11 文档与发版 | `Changelog.kt`、`CHANGELOG.md`、`PRD.md`、`设计/qa/README.md` 同步 beta8；版本号升至 230；APK 归档、mapping 留存、本验收记录建立 | 三处发版文档校验通过；APK 元信息 / 权限 / 签名 / 哈希已独立复核 | 真机验收门槛未达成；T02 维持跳过 |

## 3. 真机采集清单

设备信息（待填）：机型 ______；Android/API ______；分辨率/密度 ______；系统字号 ______；App 版本 v3.1.0-beta8(230)。

固定数据：2~3 笔二级分类支出、1 笔工资收入、1 个月度预算 ¥3,000、1 条周期规则；另加 0.01、12.30、167772.17 三笔，并用支出大于收入的区间验证负结余。使用 Release 包和独立测试账本，不覆盖真实数据。

### 3.1 截图矩阵（按 `设计/qa/README.md`）

- [ ] 基础组 30 张：3 主题（blue / green / white）× 2 明暗 × 5 页面（home / addentry / overview / reports / backup）
- [ ] 大字号组 5 张：blue-light × 5 页面，文件名加 `-x15`
- [ ] 逐张检查无截断、重叠、横向滚动；金额与按钮文字完整；异常记录到第 5 节

当前入口：`home` = 底栏「首页」；`addentry` = 首页右下加号；`overview` = 底栏「总览」→「总览」页签；`reports` = 底栏「总览」→「趋势」页签；`backup` = 设置 → 数据 → 数据备份与恢复。

### 3.2 录屏与真机项

- [ ] 玻璃三档（设置 → 外观 → 玻璃材质）：手动选「完整 / 仅模糊 / 纯色」后滚动长列表、打开浮层、切页与重启，档位不被场景策略改写；自动档位下观察降级/升级日志与画面
- [ ] 记账面板：支出、收入各快速切换分类 5 次；切换账户、属性/标签后取消不误改
- [ ] 保存与再记：连点保存、交替点保存/再记只新增一笔；删除/撤销后列表和汇总一致
- [ ] 总览数字滚动：关闭 / 精简 / 标准 / 完整各录制一段，覆盖 0.01、大金额、负结余与快速切换区间
- [ ] 卡面（实验）：设置 → 关于 → 卡面（实验）展开/收回/切卡，四档动效可用
- [ ] 深色 + 1.5x、窄屏、TalkBack 主路径（底栏与页签朗读选中态；记账、总览、撤销/删除）
- [ ] 低端机 / Android 12 及以下真机：玻璃自动降级与 `GlassShaderGuard` 回落不崩溃

## 4. 回归检查

- [ ] 首页月结摘要保持单行、不增高；点摘要进总览，长按打开小票
- [ ] 总览切区间不影响首页和预算中心；首页收支遵循退款统计设置
- [ ] 日历按账本和月份加载，不足一元显示「< ¥1」；年度柱状图可读屏逐月下钻
- [ ] 空账本可直接记第一笔；批量勾选支持读屏；新增/编辑/删除只提示变化行
- [ ] 玻璃手动三档与自动档在长列表、浮层、切页、重启后保持一致；动效关闭档无动画残留
- [ ] 已知非阻断警告：R8 解析 Kotlin 元数据警告、`SettingsScreen` AutoMirrored 图标弃用警告

## 5. 未通过 / 待验 / 缺陷记录

| 项 | 现象或证据 | 处理状态 |
|---|---|---|
| T02 UI 视觉与动效验收基线 | 用户要求跳过 | 未处理，不计入本版完成项 |
| 真机截图 0 / 35 | 2026-12-15 ADB 无设备，无可用模拟器 | 待连接真机后按第 3.1 节采集 |
| 真机录屏 0 / 5 组 | 同上 | 待连接真机后按第 3.2 节采集 |
| T07 真机玻璃档位 | 仅完成单测与代码核对 | 待 API 33+ 真机、低端机/API < 33 真机验证 |
| T08 TalkBack 与 `BottomBar` 渲染语义 | 仅 `GlassSegBar` 有 Robolectric 渲染测试；BottomBar 仅源码守卫 | 待真机 TalkBack 走查；如需 JVM 渲染验证需升级测试 JDK / 处理 capsule 类版本 |
| T10 真实 QA 矩阵 | `设计/qa/` 为 0 张 PNG，脚本仅在现有渲染样图上试跑 | 待真机截图入库后执行 `-RequireQaMatrix` |
|  |  |  |

## 6. 关联记录

- 基线规范：`设计/qa/README.md`
- 令牌与动效清单：`文档/发布/Lumo-v3.1.0-beta8设计令牌与动效清单.md`
- 判据脚本说明：`project/tools/README.md`
- 上一版验收记录：`文档/发布/Lumo-v3.1.0-beta7验收记录.md`
- 历史静态渲染样图：`历史版本/附件/样图/v3.1.0-beta6/`（非真机，不替代本记录）
