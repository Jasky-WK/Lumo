# 更新日志

Lumo（`com.qingjizhang.app`）· 纯本地记账 · Light up your wealth

> 这份文件与 App 内「设置 → 帮助与反馈 → 更新日志」是同一份内容（数据源：`project/app/src/main/java/com/qingjizhang/app/data/Changelog.kt`），两者需要同步更新。
>
> **只记录大版本（minor）**。逐个小版本的细节请查 git 历史——每次发版都有对应 commit 与 tag。

---

## v3.1.0-beta8 · 2026-12-15（测试版）

> UI 精修收口（T04–T10 中不依赖真机的部分）：所有改动保持“安静账本”与既有记账口径，数据库仍为 v36。

### 玻璃与降级
- 手动选「完整 / 仅模糊 / 纯色」后，长列表和浮层不再按场景策略改写档位；自动档位变化写入 `GlassPerf` 诊断日志，诊断文案改为按设备分级重试。
- AGSL 自检补充降级日志：低 API 直接判定不可用并缓存，探测异常只回落不崩溃。

### 无障碍与排版
- 底栏与分段页签补齐页签角色与选中语义；底栏图标不再重复朗读文字标签。
- 新增深色 + 320dp 窄屏 + 1.5x 字号渲染冒烟：蓝 / 绿 / 白三主题下分段条与四档动效可绘制、页签语义完整。
- 真机 TalkBack 主路径（记账、总览、撤销/删除）与全页深色/大字截图仍待真机采集。

### 动效与令牌
- 账户排序、模板排序松手落位与主题色点光晕改走 `AppMotion.quick`，关闭档瞬时完成；首页模块卡与总览日历卡圆角改用 `Radius.chip` / `ContShapes.card()`（同值）。
- 新增设计令牌/动效清单与守卫测试，登记卡片实验页、气泡呼吸、锚点菜单等保留例外。

### 验证与工具
- 新增 `project/tools/ui_probe.ps1`：截图几何/差异/区域探针/QA 矩阵校验脚本（不依赖 APK、不改业务代码），附使用说明与真实渲染样图试跑。
- 新增 T07/T08/T09 单测与守卫：`GlassShaderGuardTest`、`UiAccessibilityRenderTest`、`DesignTokenGuardTest`，并扩充 `GlassPerfStateTest` / `PerfPolicyTest`。
- versionCode 230，数据库仍为 v36。`:app:testDebugUnitTest` 89 个测试类、848 项测试全部通过（0 失败 / 0 错误 / 0 跳过），Release 构建通过；APK SHA-256 `35e436a274977cf8a114b849aa01fe762e7d7a746fca7c8e425dc5a224880608`，无 `INTERNET` 权限、v2 签名通过。完整结果与未验证项见 `文档/发布/Lumo-v3.1.0-beta8验收记录.md`；真机视觉/动效/TalkBack 仍待验收（T02 按用户要求跳过，`设计/qa/` 仍为 0/35）。

---

## v3.1.0-beta7 · 2026-12-14（测试版）

- 总览支出、收入、结余恢复数字滚动。标准和完整档使用原版 1000ms 回弹曲线，精简档 320ms，关闭档直接显示最终值。
- 首次进入从零开始，快速切换区间从当前帧继续，最终值使用原始整数分。负结余显示负号。
- versionCode 229，数据库仍为 v36。真机动效待验收。

---

## v3.1.0-beta6 · 2026-12-14（测试版）

- 年度柱状图可用读屏逐月打开明细，历史年份不再标记未完月份，图表切换跟随动效设置。
- 日历按账本和月份加载，不足一元的收支显示为小于一元，读屏可听到准确金额。
- versionCode 228，数据库仍为 v36。真机视觉验收待完成。

---

## v3.1.0-beta5 · 2026-12-14（测试版）

- 新增或编辑单笔账单时只提示变化的行，其他记录保持可见。
- 空账本可直接记第一笔，批量勾选跟随动效设置并支持读屏识别。
- versionCode 227，数据库仍为 v36。真机视觉验收待完成。

---

## v3.1.0-beta4 · 2026-12-14（测试版）

- 总览直接显示准确到分的金额，支出变化时轻轻滑入。
- 保存和再记共用防连点保护，互转、借出和借入各有对应的提示。
- versionCode 226，数据库仍为 v36。真机视觉验收待完成。

---

## v3.1.0-beta3 · 2026-12-14（测试版）

- 记账面板切换分类时，图标底色、图标和分类名称平滑过渡，选中状态更清晰。
- 切换账户后轻提示，账户选择器优先保留余额或禁用原因。属性按钮用底色反馈设置状态，减少左右挤动。
- 分类反馈跟随全局动效设置；数据库仍为 v36。
- versionCode 225；真机视觉验收待完成。

---

## v3.1.0-beta2 · 2026-12-14（测试版）

- 首页月结摘要恢复为一行文字，保留结余、收支和预算信息，减少首屏纵向占用。
- 点按摘要打开本月总览，长按打开小票。
- versionCode 224；数据库仍为 v36。

---

## v3.1.0-beta1 · 2026-12-14（测试版）

- 首页分开展示本月结余、收入和支出，点数字查明细，长按结余打开小票；预算超出时直接显示差额。
- 总览翻月不再影响首页和预算中心，首页收支也会跟随退款统计设置。
- 搜索支持商家、转入账户和带人民币符号的金额，先筛选再显示最近 400 笔。互转和借贷不再混进收支差额。
- 随手记增加防连点与账本校验，取消更换账户卡面不再丢失原图，卡面最近流水包含转入。
- versionCode 223；数据库仍为 v36。

---

## v3.0.3-beta2 · 2026-12-14（测试版）

> 在 beta1 的卡面实验基础上做一次性能与边界收口。

### 卡面性能与空状态
- 卡堆收起时只为最上方完整可见的卡面加载自定义图片；抽出后只保留当前卡面图片，避免多账户同时解码完整图片造成额外内存占用。
- 空账户卡面页使用明确的顶栏避让空间，空状态不会被固定顶栏遮住。
- versionCode 222；versionName `3.0.3-beta2`；数据库仍为 v36，不新增网络权限。
- 发布验证：798 项单元测试全部通过（79 个测试类，0 失败/错误/跳过）；Release 构建、R8、APK v2 签名校验通过；APK 未申请 `INTERNET` 权限。
- 交付物：`历史版本/测试版/v3.0.x/Lumo-v3.0.3-beta2.apk` 与 `归档/mapping/mapping-3.0.3-beta2.txt` 已归档；APK SHA-256 为 `E018A26A0EC397CCA37C3FE92EB8954E2067FA590CDD738B41A89024F48B823C`。

---

## v3.0.3-beta1 · 2026-12-12（测试版）

> 将已确认的独立 HTML 卡面预览移植到原生卡面实验页；账户主屏不变。

### 卡面实验
- 移除左上角圆圈与模拟徽标，直接显示账户名称、类型、尾号、余额、状态及账单信息；保留用户的卡面配色和自定义图片。
- 初始为完整卡片依次遮挡铺开。点击卡片后向上抽出，其他卡片形成共用圆角轮廓的紧密卡堆；点击当前卡、「收回卡片」或返回键恢复铺开，「明细」仍进入原账户详情。
- 卡片从头到尾保持完整宽高与稳定账户键，不使用压矮卡头或缩放卡面制造抽卡；仅对位置、边缘遮挡和整体可见范围插值。
- 卡片不在结束帧更换父容器或修改裁切值。切卡、回铺、容器高度由同一进度驱动，中途点击从当前插值帧重定向；动效精简/关闭设置继续生效。
- 卡面材质改为静态渐变与缓存高光，不为所有卡片运行重型箔光或扫光；自定义图片后台按屏幕宽度采样加载，不随抽卡重新解码。
- 补充 12 项卡堆几何与插值测试，覆盖窄屏、所有选卡组合、回铺末帧、连点中断、账户增删和空/单/双账户。
- versionCode 221；versionName `3.0.3-beta1`；数据库仍为 v36，不新增网络权限。
- 发布验证：798 项单元测试全部通过（79 个测试类，0 失败/错误/跳过），Release 构建和 APK 签名校验通过；签名与 v3.0.2 一致，安装包无 INTERNET 权限。APK 已交付至 `历史版本/测试版/v3.0.x/Lumo-v3.0.3-beta1.apk`，R8 mapping 已归档至 `归档/mapping/mapping-3.0.3-beta1.txt`。
- 构建仍有 R8 解析 Kotlin 元数据的兼容性警告，未阻断构建；本轮未升级工具链。
- 真机视觉流畅度仍需安装 beta 验收，单元测试不替代设备上的帧率确认。

---

## v3.0.2 · 2026-12-12（正式版）

> 账户页恢复 beta9 的分组列表；大卡与卡堆继续作为实验功能，从「设置 → 关于 → 卡面（实验）」进入。

### 账户页与回归走查
- 撤回 beta10 在账户主屏展示大卡与卡堆的布局，恢复按账户类型分组的列表，账户新增、排序、隐藏和管理入口保持原有位置。
- 保留设置「关于」中的卡面实验入口，不将实验设计强制放到账户主屏。
- versionCode 220；versionName `3.0.2`；数据库仍为 v36。

---
## v3.0.1-beta10 · 2026-12-12（测试版）

> 账户主屏从分组清单调整为可交互的钱包卡堆；原分组列表保留为可展开的完整视图。

### 账户卡堆（`ui/AccountsScreen.kt`）
- 首页账户页显示当前大卡与其余卡头；点击卡头切换选中账户，点击大卡仍进入原账户详情。
- 原有按账户类型分组的管理列表折叠在「全部账户与分组」下，新增、排序、隐藏、删除及类型管理能力继续保留。
- 继续复用现有 `AccountCard` / `AccountDeck`，不改账务模型与统计口径。

### 验证
- versionCode 219；versionName `3.0.1-beta10`。

---

## v3.0.1-beta9 · 2026-12-11（测试版）

> 全面走查后又清了一轮：5 处「用起来不对但不算崩」的问题。核心是背景图的**首帧闪烁**和卡面的**甩动死区**。

### 背景图（`theme/PageBackground.kt`）
| 问题 | 根因 | 修法 |
|---|---|---|
| **每进一个页面都白闪一下**（beta8 埋的） | `produceState(initialValue = null)` 每个页面各建一份，首帧必为 null → 先不画图 | 解码结果提到**全局 `mutableStateOf`**，`PageBackgroundLayer` 改成读全局位图；`LaunchedEffect(ver)` + `loadedVersion` 只在「没图」或「刚换图」时重解。只有进程内第一次要等，之后所有页面首帧直接出图 |
| **换图会泄漏 URI 权限** | 只 `take` 不 `release`，每次换图多占一个配额，满 128 后 `take` 静默失败 → 用户以为选图没生效 | `save()` 里对比新旧 URI，`releasePersistableUriPermission` 掉旧的 |
| **深色模式下背景图几乎全黑** | `VEIL = 0.72` 一刀切，深色主题本身底就深，再压 72% 图就没了 | 改成 `veil(dark)`：深色 0.55 / 浅色 0.72 |

### 卡面甩动（`AccountMonthlyScreen.kt`）
- **正常甩动触发不了多转**：`vEnd = pressVel * 20_000f`。按 60fps、一帧滑 20px 估算，`pressVel` 稳态约 0.11，
  旧增益算出 **2200 —— 刚好卡在 2400 的死区下面**。所以只有「甩得特别快」才生效，正常速度像没反应。
  增益改 `30_000f`，稳态约 3300，越过死区。

### 动效（`AppMotion.kt` / `GlassOverlay.kt`）
- **弹窗出场慢半拍**：`menuIn()` 用的是 `MotionTracks.MenuOpen`，450ms 是厘米**全屏菜单**的时长，
  居中对话框套同一条曲线读起来偏拖。`menuIn(durationMs)` 加时长覆盖参数，`GlassOverlay` 传 320ms ——
  曲线不变，只压总时长；`Lite` 档仍是 180ms tween，`Off` 仍 `snap()`。

### 验证
- 单测 794 例全绿（79 个测试类，0 失败）。
- versionCode 218；versionName `3.0.1-beta9`；aapt 查无 INTERNET（仅 `WRITE_EXTERNAL_STORAGE` maxSdk 28 + `POST_NOTIFICATIONS`）。
- APK `18821f1c404ceafa035081b00d9ea94d`，3.1MB。

---

## v3.0.1-beta8 · 2026-12-11（测试版）

> beta7 的自定义背景有 6 处问题，这一版全修；顺手修了玻璃档位和箔光的两处隐患。

### 背景图（`theme/PageBackground.kt` 重做）
| 问题 | 修法 |
|---|---|
| **无法移除**（用户报） | `save(ctx, null)` 清缓存 + 设置页给「移除背景」入口 |
| **换图不刷新**，要杀进程 | 加可观察的 `version`（保存时 +1），`PageBackgroundLayer` 拿它当 `produceState` 的 key |
| **每页各解一张**（3 页 30MB） | 解码结果进程内单例缓存，按 URI 命中 |
| **顶栏断层**（顶栏纯色、下面有图） | `PageBackgroundLayer` 从外层挪进 `pageBackdropLayer` 里 —— 顶栏玻璃采的就是这一层的录制结果 |
| 设置页文案不即时更新 | 文案读 `version`，`remember(bgVersion)` 重算 |

### 其他
- **`GlassPerfState.choose(Auto)` / `redetect()` 写死 `Full`**（beta4 漏的）：低端机点「重新检测」会被拉回完整档再卡一遍。改成从 `deviceTier.startPerf()` 起步。
- **箔光 shader 全局共享**（beta5 埋的）：`setFloatUniform` 改的是对象状态，RenderNode 可能延后执行 draw op，同帧多卡会共用最后一次 uniform → 串色。改成 `rememberCardFoilShader()`，**每张卡一个实例**。
- **左滑拉伸值不衰减**：按住不动时没有 pointer 事件，`dragVel` 一直保持 → 红块一直拉伸。加 `LaunchedEffect(dragging)` 每 50ms ×0.85 衰减。

### 没做的
- **首页底图**：`HomeScreen` 的采样层是 `LazyColumn` 本身，底图塞进去会跟着滚、塞外面又采不到 ——
  要做得改首页结构（把背景提到列表外面并重接 backdrop），单独一版更稳。目前只有走
  `GlassPageScaffold` 的页面（账户、账单、搜索、回收站、设置…）有底图。

### 验证
- 单测 794 例全绿；versionCode 217；aapt 查无 INTERNET。
- 背景图相关仍无单测（依赖系统相册），但「移除 / 换图刷新 / 单例缓存」都是纯状态逻辑，靠装机验。

---

## v3.0.1-beta7 · 2026-12-11（测试版）

> 自定义页面底图 + 长列表页的玻璃分档。

### 自定义背景（`theme/PageBackground.kt` 新）
- 设置 → 外观 → 自定义背景：`OpenDocument` 选图 → `takePersistableUriPermission` 拿长期读权限 →
  **只存 URI，不复制文件**。好处是不占双份空间、换图不留垃圾；代价是用户删了原图就加载不出来，
  此时返回 null、页面退回纯色底，不报错。
- 解码**必须降采样**：相册随手一张 4000×3000 解全尺寸就是 48MB。按长边 1600 以内二分降采样。
- 底图上盖 `VEIL = 0.72` 的同色层：不压暗的话浅色图上白字看不清、深色图上玻璃采不到"有颜色的底"。
- 没设图时 `PageBackgroundLayer` 直接 return，连一层透明 View 都不加 —— 不开这个功能的用户零开销。

### 长列表侧接 `PerfPolicy`（`GlassPageScaffold(perfScene = …)`）
- 新增 `perfScene` 参数（默认 `Detail`），只作用于 **chrome 层**的玻璃 —— 内容层本来就没有玻璃。
- 已接：全部账单（`TxnListScreen`）、搜索（`SearchScreen`）、回收站（`RecycleBinScreen`）。
- 效果：这三页顶栏玻璃只做模糊、不做折射（`LensOff`），滚动时省一次全屏采样。

### 验证
- 单测 794 例全绿（本轮无新增用例：背景图依赖系统图片选择器，单测覆盖不到；
  `PerfPolicy` 的逻辑在 beta6 已覆盖）。
- versionCode 216；aapt 查无 INTERNET。

---

## v3.0.1-beta6 · 2026-12-11（测试版）

> 三条一起：甩着翻卡、左滑删除区有弹性、浮层玻璃按场景分档。

### 卡面惯性甩动（`ui/components/CardSpin.kt` 新）
- 原来是布尔开关（点一下 180°），现在是**累积角度**：点一下走 `nextFlipTarget`，快速甩动走 `flingFlipTarget`。
- 甩动规则照 04 §6.8：死区 **2400 px/s**、速度 × **0.07**、**最多多转一圈**、结果对齐到 180° 的整数倍。
- `isCardBack` 用归一化后判断 90~270 —— 转一圈半（540°）之后仍然认得出是背面，不会显示镜像文字。
- ⚠️ 与档案的差异：它用 `startAngle` 算「手势已转过多少」（它那套是手势直接带着卡转）；
  我们是「按压只倾斜、松手才决定翻不翻」，没有连续累积，所以省掉了 `startAngle`。目标一致、公式简化。

### 左滑删除区惯性拉伸（`SwipeRow`）
- 复用 `barStretchAxes`，速度低通 0.7/0.3，横向位移 / 按钮宽 × 0.6。
- **只拉那块纯色红底，不拉行内容**：`SwipeRow` 自己写着「列表行一缩就看出破绽」，行里有文字，缩放会糊。
- 拉伸原点在右边缘（`TransformOrigin(1f, 0.5f)`），所以是「从右边长出来」而不是整体放大。

### 按场景分档（`theme/PerfPolicy.kt` 新）
- `LongList`：全局是完整档时先砍折射（省一次全屏采样，观感几乎无损）。
- `Overlay`：只要用户没关玻璃，就给满折射 —— 浮层面积小、时间短，折射是它「是块玻璃」的唯一证据。
- `Fake` 一律纯色：用户关掉玻璃之后，任何页面都不该偷偷开回来。
- 接入方式：`liquidGlass(perfOverride = …)`，先只在 `GlassOverlay` 用；长列表侧还没接（要逐页判断哪些算长列表，留给下一版）。

### 验证
- 单测 **+11 例**（`CardSpinTest` 7 + `PerfPolicyTest` 4）。
- versionCode 215；aapt 查无 INTERNET。

---

## v3.0.1-beta5 · 2026-12-11（测试版）

> 卡面箔光从「七段色带」换成「连续光谱」。

### `theme/CardFoil.kt`（新）
- 原来那道彩虹是 `drawCardSpectrum`：七个 `Brush` 叠出来的**固定色带**，位置跟着高光点平移。
  静止看很像，一转就露馅 —— 七段之间是硬过渡，而真实箔光的颜色是连续的。
- 现在用一条 AGSL：把色相当作「沿光谱方向的投影」，`hue2rgb` 连续取色，
  所以任意角度、任意高光点下都是平滑彩虹，不需要拼接。
- 光谱方向垂直于高光方向（光从哪边来，彩虹就从哪边斜过去）；离高光越远越淡，
  `smoothstep(0.85, 0.05)` 收边，边缘不硬切。
- 深色模式自动压一档（`mix(0.85, 0.55, …)`），暗底上不会发白。
- 强度 `0.30 × shimmer`（0.135~0.285），与七段那版同一档厚度。

### 安全
- 挂之前先过 `GlassShaderGuard` 的 1×1 试画；编译不过就返回 null，
  调用方把 `drawCardFaceLayers(foil = false)` 恢复成七段 Canvas —— **不会崩，只是退回旧观感**。
- 只有**卡面正面**走 shader；卡堆色带（12dp）不画，省一次全屏采样。

### 与厘米的差异（必须记）
- 厘米 `AccountHoloFoil` 的 AGSL 源码**没有导出**（在 `defpackage.c2` 的字符串常量里），
  档案只能确认 4 个 uniform 名与调用方式。所以这一条**不是照抄，是按同样的输入参数自己写的光谱公式**。
  观感目标是「转动时颜色连续、带子随高光滑动」，**不保证逐像素一致**。

### 顺带核清的一条
- 台账里「色散只有一刀切开/关」是**错的**：`GlassSpec` 早就按档位分开
  （Thin / Regular 关、Thick 开），与厘米「只给小面积控件开」同构。
  **卡面不加色散** —— 厘米的色散在玻璃上，不在卡上，照搬属于自创。

### 验证
- 单测 **+4 例**（`CardFoilTest`：uniform 声明齐全 / 声明与设置列表一一对应 / 只用 AGSL 规范类型 / JVM 上取不到 shader）。
- versionCode 214；aapt 查无 INTERNET。
- ⚠️ **效果本身仍要装机看**：AGSL 运行时编译，JVM 只能验「名字对得上、类型合法」。

---

## v3.0.1-beta4 · 2026-12-10（测试版）

> 性能治理的「事前」两件补齐：冷启动就知道该给几档，不再先跑满再降。

### 设备静态分级（`theme/DeviceTier.kt`）
- 三档 `Low / Mid / High` → 初始玻璃档 `Fake / LensOff / Full`。
- 判据只挑稳的：`isLowRamDevice`（系统自己判的，命中直接最低档）、总内存、CPU 核心数。
- **阈值取 3200 / 6500，不是 4000 / 6000**：Android 报的是可用总内存，4GB 机报 3.6~3.8GB、
  6GB 机报 5.5~5.9GB、8GB 机报 7.5GB 以上 —— 按标称值设阈值会把 6GB 机误判成高端。
- **刻意不读 GPU 型号 / 厂商白名单**：那张表永远过期，而且误判代价不对称 ——
  把旗舰机锁在纯色上，用户会以为玻璃坏了。读不到信息一律按 `High`。

### 首帧标定（`GlassPerfState.calibrate` + `MainActivity`）
- 首帧真正画出后喂一次 TTID（`SystemClock.elapsedRealtime() - Process.getStartElapsedRealtime()`）。
- `> 1200ms` 再降一档：说明「分级看着够、实际跑不动」。**只降不升** ——
  设备分级已经给了上限，首帧快也不往上提。
- 手动选了三档的用户完全不受影响（`isAuto` 为假直接返回）；一次运行只跑一次。

### 可见变化
- 设置 → 外观 → 玻璃质感：「当前 · 完整」→「当前 · **中端** · 仅模糊」。
  反馈时一眼能看出这台被当成什么机器。

### 验证
- 单测 **+10 例**（`DeviceTierTest`：低内存 / 3GB / 四核 / 6GB / 八核 / 读不到 / 首帧快慢 / 阈值边界 1199↔1200 / 只降不升）。
- versionCode 213；aapt 查无 INTERNET。
- 你这台机器大概会显示「高端 · 完整」，**看不出差别是对的** —— 这条是给低端机的。

---

## v3.0.1-beta3 · 2026-12-10（测试版）

> 浮层出场从「弹簧」换成「手工关键帧轨道」——这是我们第一次有**非弹簧曲线**。

### `theme/MotionTrack.kt`（新）
- 采样：Catmull-Rom 式三次 Hermite，切线用中心差分 `(v[i+1]-v[i-1])/(t[i+1]-t[i-1])`，
  **首尾切线固定为 0**（起步不冲、收尾不急）。越界按首尾取值，不会外插。
- 适配层：`MotionTrack.asEasing()` → Compose `Easing`，于是 `tween(duration, easing)` 就能用，
  **不用自己写 `VectorizedAnimationSpec`**，也就不会跟 Compose 的打断 / 生命周期打架。

### `MotionTracks.MenuOpen` / `MenuClose`
- ⚠️ **不是完整 27 点**：档案 02 §6.3 只导出了锚点（0 / 16.67 / 33.33 / 200 / 250 / 450），
  中间在反编译里是 `...`。这里按锚点重建：**16.67ms 回抽 -0.49%**（anticipation）、
  **200ms 1.0147 / 250ms 1.0294**（过冲约 3%）、**450ms 收在 1.0**。
  形状对得上，但不是逐帧一致；以后拿到完整数据直接换数组，调用方不用动。
- 退场轨道 400ms，250ms 就落到 0，余下 150ms 是留给调用方撤遮罩的余量。

### 接线：`GlassOverlay` 浮层入场
- `enter.animateTo(1f, motion.sheet(300))` → `motion.menuIn()`。
- 分工：`sheet()` 继续管**高度/尺寸**（按收敛时长反解刚度的弹簧），`menuIn()` 管**浮层出场**（缩放 + 透明度）。
- 档位：关闭 → `snap()`；精简 → 180ms 普通 tween（不演剧本）；标准/完整 → 450ms 轨道。

### 没做到的
- **速度继承**：Compose 的 `tween` 打断只保留**当前值**、不带当前速度。厘米是「轨道 + 起始偏差的
  Hermite 衰减」，打断时连速度一起接上。要补这一层得自己实现 `VectorizedAnimationSpec`，
  这一版没做，已记在 08 台账 §2。

### 验证
- 单测 **+10 例**（`MotionTrackTest`：端点 / 回抽 / 过冲 / 尾部速度 0 / 单调段 / 越界 / Easing 适配 / 退场 / 两个构造校验）。
- versionCode 212；aapt 查无 INTERNET。

---

## v3.0.1-beta2 · 2026-12-10（测试版）

> 两件「手感」的活：倾斜不再缺角、拖动有惯性。外加把卡面页的入口挪进设置。

### 投影自适应接到卡面本体（`CardFace.kt` + `AccountMonthlyScreen`）
- 查档案时发现 `cardProjectionFit`（厘米 04 §6.4 的 `accountCardProjectionFit`）**早就移植过来了**，
  但它只喂给金属边（`projectCardPoint`），卡片本体照样按 1.0 缩放旋转 —— 所以倾斜到 ±14° 时四角还是会转出容器。
- 这次：`private` → `internal`，并在账户详情页的 `graphicsLayer` 里乘进 `scaleX/scaleY`。
- `coerceIn(0.6f, 1f)` **只缩不放**：90° 侧对时公式算出来 >1，放大没有意义。
- 数值（手算核对）：pitch 14° → 0.974；yaw 14° → 0.958；双向 14/14 → 更小。
- 单测：`CardProjectionFitTest` 6 例（平放=1 / 14° 区间 / 双向更小 / 正负对称 / 单调不增 / 全角度有限且为正）。

### 惯性拉伸扩到卡面（`AccountMonthlyScreen`）
- 复用底栏那套 `barStretchAxes`（`scaleX/(1-0.75v)`、`scaleY·(1-0.25v)`），速度用一阶低通 0.7/0.3 累积，
  横向位移 / 卡宽再 ×6 放大到可见量级。
- 卡面给到 ±0.12 封顶（底栏是 ±0.2）—— 卡片比底栏大得多，同样系数会像橡皮筋。
- 松手归零，由 `animateFloatAsState` 弹回。
- ⚠️ 气泡图没有拖动手势（摊平布局），所以「扩到气泡」这条**不成立**，已在台账里划掉。

### 卡面页入口挪进设置（`SettingsScreen` + `AppRoot`）
- 新增「设置 → 关于 → 卡面（实验）」一行，`onOpenCards` 默认空实现，只在 `section` 那个调用点接线。
- 放在「关于」而不是「外观」：它还没定型，进主路径等于承诺它是成品。

### 验证
- 单测 **759 例全绿**（+6）；versionCode 211；aapt 查无 INTERNET。
- 本轮不涉及 shader，装机风险低；但「缩多少才够」仍要真机看。

---

## v3.0.1-beta1 · 2026-12-10（测试版）

> 两件事：周期账单能看出变价；账户页那颗一直做不好的「卡面」按钮撤掉。

### 周期账单变价（`data/RecurringPrice.kt`）
- 厘米用 `subscription_price_history` 独立表记历史（05 §7.4）。我们**不建表**：
  `Txn.ruleId` 早就记着「这笔账是哪条规则生成的」，历史本来就在流水里 —— 把某条规则生成的流水按时间排一遍，
  相邻两笔金额不一样的地方就是一次变价。
- 三个好处：①不新增表 → 不用迁移（DB 仍 v36）→ 不用改 `BackupManager`；②记的是**实际扣了多少**，
  改完规则但还没到账时不会提前说涨价；③删掉那笔流水，变价记录跟着消失，不会留一条指向空气的历史。
- 口径：按 `Repository.effectiveCents`（退款 / 折扣 / 手续费都算进去）、软删的不参与、变两次只报最近一次。
- UI：周期页每条规则的金额下多一行「11-01 起 ¥68 → ¥78」，**涨红降绿**（中文习惯）。
- 单测：`RecurringPriceTest` 9 例（没变价 / 只有一笔 / 变一次 / 变两次 / 软删 / 降价 / 实计口径 / ruleId=0 / 整本分组）。

### 账户页撤掉「卡面」入口
- 顶栏第四颗按钮删除（`AccountsScreen` + `AppRoot` 调用点一并去掉，不留死参数）。
- 理由：那一页做了三版（v2.90 叠卡 → v2.99 抽卡 → v3.0.1 大卡+卡堆）都没做满意，用户 2026-12-10 决定撤掉。
- ⚠️ 页面 `AccountCardsScreen` 与路由 `Routes.ACCOUNT_CARDS` **保留**，想接回来只需加回一颗按钮。

### 环形图保底角度：查过，不改
- 08 台账原判「我们没有最小角挤出」是**错的**：`donutSweepAngles`（`Charts.kt`）早就有迭代钉死 + 角度守恒 + 尾差补偿。
- 唯一差别是保底角：我们 **6°**、厘米 **20°**。20° 更易读但会让小分类明显失真，暂不改（改常量即可）。

### 验证
- 单测 **753 例全绿**（+9）；versionCode 210；aapt 查无 INTERNET。
- 仍无设备：本轮改动不涉及 shader，装机风险低。

---

## v3.0.1 · 2026-12-10（测试版）

> 这一版的核心是**给 v3.0.0 那四条「只在编译期验证过」的东西上保险**，外加卡面页形态改回存根的两层。
> 没有设备可连，所以装机验证这一环仍是空的 —— 但最坏情况从「闪退」变成了「退回旧效果」。

### 自研 AGSL 上线前自检（`theme/GlassShaderGuard.kt`）
- 起因：`RuntimeShader` 的编译是**延迟**的，`RuntimeShader(src)` 只是存源码，真正编译发生在第一次被画。
  v3.0.0 的玻璃放大与水面两条 AGSL 若写错，编译期零告警、**装机一进页面就崩**，而效果链在库内部，外面没有 try/catch 兜得住。
- 做法：第一次用到时做一次「1×1 试画」—— 建 shader → 绑子 shader（`uniform shader content` 传 `setInputShader`）→ 画进 1×1 bitmap。
  抛异常就记住「这条不能用」，调用方退回降级路径。每条 shader 一辈子只试一次（`verdict` 缓存），代价是 1 张 1×1 bitmap。
- 落点：`LiquidGlass` 挂 `magnify()` 之前问一句；`WaterCaustics` 的 shader 改成可空，为空就走 v2.95 的三条正弦回落。

### 水面 shader 按 AGSL 规范重写
- `vec2` / `vec3` 全部改成 `float2` / `float3`。SkSL 对 GLSL 别名的支持依版本而异，canonical 写法没有歧义。
- 顺带把 `remember { RuntimeShader(...) }` 包进 `runCatching`：自检过了也再兜一层。

### 卡面页改成「大卡 + 卡堆」两层（09 台账 §2 的 ⬜）
- 10 篇 §4 实测：存根滚到顶时**当前卡单独完整展示**，下面才是卡堆（各露 76）。v2.99 做的「原地抽出一张、其余压成 12dp 色带」不是这个形态。
- 现在：顶部一张 `AccountCardMode.Full` 常驻（余额 / 状态 / 下一笔 / 最近一笔 / 明细入口），下面一叠 `Head`（每张露 76、不读卡面图、不跑扫光），点哪个卡头哪个换上来。
- **顺带解决卡面页卡顿最后一条**：整页从「19 张整卡全量驻留」降到「1 张 Full + N 张 Head」，不需要再改 `LazyColumn`（09 台账 §2 的 A/B 二选一作废）。
- 大卡仍是 228（1.586），**不是存根的 313**：那 85dp 是它独立的信息区，我们的 228 卡面里 v2.99 就把余额 / 状态 / 下一笔并进去了，再拉一条等于同一份信息写两遍。

### 弹簧参数收进一处（`theme/Spring1D.kt`）
- 存根全站一条 `_kDefaultSpring`；我们之前卡堆 / 日牌堆 / 左滑 / 按压各自写字面量，改手感要翻六个文件。
- `Spring1D` 收成具名档位（`DECK` / `DECK_SOFT` / `PRESS` / `SETTLE`）+ `spec()` + `settleMillis()` + `overshoot()`。
- **数值与原实现完全一致**，这不是调手感的一版。新增 `Spring1DTest`（6 例）把「ζ0.85 / K420」「展卡 250ms 临界阻尼」钉住。

### 验证
- 单测：新增 `Spring1DTest` 6 例，全量绿。
- ⚠️ **仍是「无设备」状态**：玻璃放大、水面、主题色扩散、日牌堆背面小字四条只有装机才能确认；
  自检把「崩」降级成「退回」，但**看不出效果对不对**。

---

## v3.0.0 · 2026-12-09

### 卡堆 / 卡面：按 12-09 录屏逐帧重定（存根钱包页 1:1）
- 用户给了两段录屏（`1000003088` = 存根钱包页、`1000003087` = Lumo 抽卡页），要求「1:1 复刻」。四条岔路全部选了推荐项：**只复刻卡堆、留在独立「卡面」页**；**保留 1.586 / 卡高 228**（v2.93 试过存根的 1.752，被否）；**撕膜与品牌 logo 都不做**；玻璃放大走自研 AGSL
- 几何按 640×1422 录屏实测（1.63 px/dp）重定，全部钉进 `AccountDeckGeometryTest`：
  - `Deck.PileGap 0 → 12`（抽出卡与色带摞之间 12dp 空隙）
  - `Deck.PileInset 10 → 17`（色带摞左右内缩且四角圆）
  - `Deck.Corner 20 → 24`、`Deck.PileCorner 0 → 12`（只有整摞最上 / 最下一条圆）
  - **堆底露头那张不内缩** —— 新增 `DeckGeometry.headIndex(count, sel)`，`inset` 签名带上 `head`
- 展卡弹簧从 `spring(.82/360)`（07 篇的推测值）改成 **0.25s 临界阻尼** `stiffnessFor(250)`：录屏里前 2 帧走完 88%、后 3 帧收尾，几乎无过冲
- **卡面页专用材质** `drawWalletCardLayers`（不动详情页的 `drawCardFaceLayers`）：135° 渐变 + 左下→右上斜向高光带（宽 40% 卡宽、白 12%）+ 细竖向拉丝 + 顶边 1dp 白 35% 接光
- `AccountCard` 重写：徽标 = 白圆内嵌品牌图形；卡头右侧改「类型 · 尾号」（不再放余额）；新增状态胶囊（余额正常 / 余额不足 / 超出额度）；右边缘三根竖线握把；底条改白 10→16%
- 「下一笔 xx」= `RecurringEngine.nextRun` 算每账户最早一条周期账单（`AccountCardsScreen` 收集 `vm.rules`）

### pitch 视差（补齐 #3）
- 手势从「只跟横向」改成**方向锁定的 `awaitEachGesture`**：横向占优才 `consume`，接管之后 x / y 都跟 → `yawRaw` / `pitchRaw` 双向 ±7°，松手回正
- 原来不做 pitch 的理由（水平手势拿不到纵向分量）用「方向锁定」解决了，不再跟页面滚动打架

### 玻璃放大：自研 AGSL 透镜（09 台账「改不了 shader」作废）
- 库 `BackdropEffectScope` 暴露 `runtimeShaderEffect(key, shaderString, uniformShaderName) { RuntimeShader.() -> Unit }` —— **不用 fork 库**就能往效果链插自己的 AGSL
- 坐标同构已核对：库的 lens 是 `centeredCoord = (coord + offset) - halfSize`（`offset = padding`），存根是 `p = frag - (uRect.xy + halfSize)` —— 同一个坐标系
- 新增 `theme/GlassMagnify.kt`：`MAGNIFY_AGSL` 照存根原式 `mag = (p / max(magnify, 0.01)) - p`，串在库 `lens()` **之后**；`GlassSpec` 新增 `magnify`，Thin / Regular / Thick = 0.94 / 0.93 / 0.90
- `refractionAmount` 同步回落 26/25/27 → **22/22/24**，避免「放大镜里的放大镜」
- ⚠️ AGSL 到装机才编译，**尚未实机验证**

### 水面背景：真 shader（顶掉三条正弦近似）
- 新增 `theme/WaterCaustics.kt`：`WATER_AGSL` = 四条方向波（方向 / 波长 / 速度 / 振幅照存根实参）+ 两层 3×3 Voronoi `causticLayer`
- **无纹理版**：存根要采背景纹理，日历卡拿不到，所以只输出预乘 alpha 的近白焦散
- 降级三档：`GlassPerf.Fake` 直接 return；API < 33 回落三条正弦（16 秒一周）；时间用 `withFrameNanos` 写进 `mutableFloatStateOf` 并**只在 draw 阶段读**（避免每帧重组）

### 主题色整页圆形扩散（#9 收尾）
- 新增 `theme/ThemeReveal.kt`：`PixelCopy` 抓**整窗旧主题快照** → 才真的换肤 → 快照盖在最上面，用 `clipPath(circle, ClipOp.Difference)` 挖一个从色点中心长出来的圆洞
- **「先抓帧、后换肤」必须分在两帧**：点击只发请求（`ThemeRevealController.request`），抓到快照才调 `apply()` —— 否则抓到的一定是新主题，动画就没了
- 抓的是屏幕上已经合成好的那一帧（玻璃折射、模糊、状态栏、底栏全在），比 `View.draw(Canvas)` 靠谱（后者在硬件加速下会漏掉 RenderNode 内容）
- 降级：动效档 = 关闭 / 拿不到 Activity / 窗口没尺寸 / `PixelCopy` 失败 → 直接换肤，不留半截遮罩；扩散期间吞掉所有触摸
- 宿主挂在 AppRoot **根 Box 最后**（要盖住底栏 + 玻璃浮层 + 通知）；`AppMotion.themeReveal()` 按档位给 380 / 560ms
- 色点自己的局部脉冲保留 —— 抓帧要一两帧，那一下是「点到了」的即时反馈

### 日牌堆背面小字回归
- v2.98 删掉的背面日期 / 星期加回来，钉在**外侧窄边**（v2.89 放内侧被切成半截「8E」）：`DeckCardBack(date, hasRecords, outerEnd, alpha)`

### 余额推演：做过又删了（同版内撤回）
- 一度做出了 `data/BalanceForecast.kt` + `ui/BalanceForecastScreen.kt` + `RecurringEngine.upcomingDates`（起点 = 当前净资产、横轴到今天→月末、虚线阈值、橙线预测、拐点标注、19 例单测）
- 用户看过之后决定**不做这个功能**，本版一并删除：三个文件删掉、`upcomingDates` 从 `RecurringEngine` 撤回、账户页顶部那行入口与 `Routes.FORECAST` 路由撤掉
- 为什么不再留着：推演的价值全在「预测准不准」，而「按近 90 天手动记账的日均净支出直线外推」在真实账本里误差很大（大额一次性支出、季节性、收入不定期都会把它带偏）。给不出可信数字的功能，比没有这个功能更糟 —— 与其留一条会失准的曲线，不如先不提供

### 验证
- 单测：`AccountDeckGeometryTest` 按新几何重写；推演相关的 `BalanceForecastTest` 已随功能一起删除；全量绿
- ⚠️ **本版有四处只在编译期验证过，装机才能确认**：玻璃放大与水面两条 AGSL（运行时编译）、主题色整页扩散（`PixelCopy` 抓帧）、日牌堆背面小字是否仍被切

---

## v2.98.0 · 2026-12-09

### 顶部玻璃通知：挪位置 + 全站统一
- **位置**：从「压在标题上」挪到「月结条那一行」。v2.97 压在标题上会和右上角设置 / 通知 / 搜索三颗玻璃按钮打架（12-09 用户截图反馈）
- 位置不写死：首页用 `onGloballyPositioned` 上报月结条的**垂直中线**（`HomeScreen.onToastAnchor`），AppRoot 按胶囊高度上下居中压上去。顶栏 = 状态栏 + TopBar + 渐隐带，三段都会随系统 / 字号变，写死常量过两个月就压回标题
- 只在列表停在顶部时上报（滚走之后那一行不在屏幕上，通知不该跟着内容跑）；上报带 0.5dp 去抖，避免布局回调里写状态来回抖
- **全站统一成一条通道**（`vm/AppToast.kt`）：v2.97 之前有三条互不相干的通道（`_snack` 一句字符串 / `_undoEvent` 删除撤销 / `_savedEntry` 刚记完一笔），差别只有「带不带动作」和「语气」，却逼着 UI 写三个 collector。现在只有 `AppToast` = 一句话 + 一个语气 + 一个可选动作
  - 兼容层：`MutableSharedFlow<AppToast>.emit(String)` 扩展 —— 两百多处 `_snack.emit("一句文案")` 一行不改就全接进来
  - 语气按文案自动推断（`toastToneOf`）：「失败 / 错误 / 异常」→ 红叉，「请… / 没有 / 不能 / 无法 / 不对」→ 橙叹，「反馈 / 请到 / 手动打开」→ 蓝 i，其余 → 绿勾
  - 动作两种：`ToastAction.UndoDelete(ids)`（v2.40 的删除撤销）、`ToastAction.UndoQuickAdd(txnId)`（v2.97 的随手记撤销）
  - 放哪儿弹由 UI 决定：首页 = 顶部液态玻璃胶囊，其它页 = 底部提示条。底部那条改成独立协程弹 + 先 `dismiss()` 上一条，连着删三笔不再排队慢半拍
- 胶囊带动作的多停一秒（4s vs 3s）—— 用户得有时间把手指移过去；点了动作立刻收，不会挂着一条「撤销」按钮
- 组件从 `SavedEntryToast.kt` 改名 `GlassToast.kt`（`AppNotice` / `NoticeAction` 这两个名字被通知中心占了）

### 随手记三处入口长相统一（`ui/QuickEntryVisuals.kt`）
- 抽一层共用视觉：徽标 `QuickBadge`（分类自己的图标 + 分类色）、金额 `quickAmountText`（没设金额写「未设金额」而不是 ¥0.00）、说明行 `quickMetaLine`（收入补「收入」，被删的写「未选分类 / 未选账户」）
- 首页小卡 / 管理页行统一 60dp 高、18dp 圆角（`Radius.chip`）；管理页原来 62dp / `Radius.row`
- 记一笔面板顶部的模板横条：原来是一颗通用书签图标，现在带**分类色徽标**（`AppChip` 新增 `leading` 槽位 —— 胶囊自己的高度 / 内边距 / 字号不变，不会因为塞了徽标就比邻居高半头）
- 文案统一：面板里的「存为模板 / 存为记账模板」改叫「存为随手记」，「只改模板」改「只改随手记」

### 日牌堆卡面
- 背面的牌**不再画任何文字**：扇形绕底边中点转，前面那张正好盖住内侧，露出来的只有外侧 30dp 左右的窄边，v2.89 试过「只画上半部分」，实测还是会切成半截（「8E」这种）
- 整叠牌共用一条**票头色带**：正面 5dp 最实，越远越淡；**有账的那天用主色，没账的那天用灰** —— 30dp 宽也读得出哪天记过
- 压暗从 `ad × 0.04` 降到 `ad × 0.022`：叠四层之后整条边会发闷发脏，层次交给色带和阴影，纸面保持干净
- 正面卡内容整体下移 6dp，别让日期贴着色带

### 验证
- 单测：新增 `AppToastTest`（语气推断 / 动作 / id 唯一，12 例），全量 736 例绿

---

## v2.97.0 · 2026-12-09

### 随手记（记账模板与首页合并）
- 首页日牌堆下方、最近五笔上方新增 `ui/QuickEntryStrip.kt`：标题「随手记 · 点一下就记一笔」+ 右侧「编辑 ›」，下面横滑小卡（18dp 圆角 = `Radius.chip`，图标底 40dp/`Radius.cell`）。数据就是 `bill_template`，**没有新表**
- 点一下**直接落库**（`vm/AppViewModelTemplate.kt: quickAddFromTemplate`）：金额 / 分类 / 账户 / 备注 / 商家 / 标签 / 口径开关 / 退款手续费优惠照抄，时间是现在，不打开面板
- 不能一键记的**退回面板**而不是瞎记一笔：`BillTemplate.quickEntryOrNull` 要求金额 > 0、分类与账户都还在，缺一返回 null，首页改走 `AddSheetRequest(initialTemplateId = …)` 打开记一笔面板（`TemplateDraftTest` 新增 5 例）
- 管理页（`ui/TemplateScreen.kt`）照存根截图重做：标题「随手记」、右上角「＋」新建（id = 0 的草稿，面板据此走插入）、说明文字、每行「图标 · 名称 / 分类 · 账户 · 金额 · 拖拽把手」；左滑露出修改 / 删除（`SwipeRow`），点一行编辑
- 排序从「置顶 → 用得多的 → 新建的」改成**可拖拽**：`bill_template` 新增 `sortOrder`（DB v35 → v36，默认 0）。全是 0 时排序与 v35 完全一致，老用户升级后顺序不变；拖过一次后全部写 0..n-1，新建追加到末尾。`MigrationTest` 新增 v35→v36
- 设置里的「记账模板」改名「随手记」，仍是同一入口

### 记完一笔的顶部液态玻璃提示
- 新增 `ui/components/SavedEntryToast.kt`，画在 `AppRoot` 里 NavHost **之后**（和底栏 / 玻璃浮层同层），复用底栏那块 `backdrop` 做真折射 —— 画进页面里就是「自己采自己」= native 崩
- **只在首页弹**（用户 12-09 指定）：其它页面退回底部 snackbar，文案不丢
- 文案照存根两条实测：完整记一笔 `已记一笔 · 支出 ¥99.00`（无撤销）；随手记 `已记 矿泉水 ¥2.00 · 支付宝` + 蓝色「撤销」
- 「撤销」只给随手记：静默把刚记那笔送进回收站（`undoQuickAdd`），不再弹「已删除」避免两个撤销互相打架
- 动效：上方 -14dp 落下 + 淡入，停 3 秒，淡出后交回；连续记账按 `txnId` 换 key 重建，计时重来、不叠两条。走 `AppMotionLevel`，无字面量
- VM 新增 `SavedEntryEvent` 单一出口（`writeTxnId` 返回新 id），`saveTxn` / `saveTxnAwait` 不再弹底部「已记一笔」；`saveTxnAndContinue`（再记）保持原样

### 验证
- 单测：`TemplateDraftTest` +5、`MigrationTest` +1，全量绿
- aapt：无 INTERNET 权限
- 205 / 2.97.0

---

## v2.96.0 · 2026-12-09

### 卡面（截图反馈「丑得发毛」后的定位与修正）
- **根因 1 · 卡面被灌进一层蓝青紫**：`baseBrushOf` 第 1/2/3 段原本分别混 `#8A9AFF` / `#3D8EFF` / `#9BE7FF`（厘米那张蓝卡的结构），套到任何卡上都发灰发土（储值金 `#DDB255` 混 40% 青 → 灰绿）。改为**全部从账户主色派生**：左上提亮 16% → 主色 → 过渡 → 右下压深
- **根因 2 · 相邻两卡各挖两个月牙**：四角全圆的卡上下紧贴时，圆角相对处露出页面底色，看起来就是「卡间有 8dp 缝」。新增 `ContShapes.ofStacked(radius, top, bottom)`，`AccountCard` 加 `cornerTop/cornerBottom`；一叠只在最上沿、最下沿圆，中间接缝走直角
- **根因 3 · 色带是一条条独立小胶囊**：`PileInset` 22→10、`PileCorner` 6→0、色带渐变跨度收到 45%、顶部亮线 30%→14%，一摞才读得出「压扁的卡」
- **根因 4 · 一屏同色**：`CardStyle.resolve` 改成品牌色固定（微信/支付宝）+ 其余**按池全部轮换**（原来只有 `id % 3 == 0` 才换，7 张储值卡有 5 张同是土黄）；`STORED` 换成香槟金 `#E0C179 → #6B4E1C`
- **根因 5 · 常驻彩虹**：`drawCardSpectrum` alpha 0.6→0.30（`shimmer` 最低 0.45，静止卡上也常驻 27% 彩虹）、`drawCardStripes` 0.10→0.06 且间距 3→4.5 设计单位
- 展开卡余额块改垂直居中（原来贴着卡头，下半张空着）
- ⚠️ 比例仍是 **1.586**（v2.93 试 1.752 被否决，v2.94 回退，本次不动）

### 洞察 / 问一句
- 入口从 `TxnListScreen` 顶栏 ✨ 搬到洞察页：`ui/AskCard.kt`（`QuerySheet.kt` 删除），位置在概览卡之后；输入即结果，没有「查」按钮
- 新增自由搜索 `LedgerQuery.freeSearch`：规则认不出（打了商户名 / 备注里的字）就整句剥壳取关键词，搜备注 / 对方 / 分类名；显式说了时间才收窄区间，否则搜全部历史
- `LedgerQueryTest` 15 例（新增 4 例自由搜索）；`InsightScreen` 加 `onOpenTxn` 参数

---

## v2.95.0 · 2026-12-09

### 账户页
- 净资产条：删掉顶栏底部与条底的两条分隔线（顶栏 `tailFade=false`，条的雾 0.58 与顶栏一致），高度加高、净资产数字升到 `display`(28sp)
- 删除整行说明文字（隐藏账户数量 / 长按提示 / 未计入净资产），读屏提示改挂到眼睛图标
- 档位收敛：账户名 `body→title`、分组小计 `title→body`（内容层 display/title/body/caption 四档）

### 玻璃（三项近似）
- 放大：`refractionAmount` Thin 22→26 / Regular 22→25 / Thick 24→27（公式在库内，只能靠位移逼近）
- 内发光 + 背光次高光：`LiquidGlass.drawGlassEdgeLight` 在 `onDrawSurface` 里 clip 圆角路径后画 blurred 内描边 + 右下偏心径向光；仅 Full 档、非圆形、非 clear 时开
- 未做：overscroll 形变（与 LazyColumn 冲突）、水面 shader（常驻耗电，日历用三条正弦近似）

### 组件
- 预算卡双块：`HomeModuleStrip.BudgetDualBar`，左实色按真实比例、右 45° 斜纹（静态），共用外层圆角、中间直切
- 玻璃日历：`CalendarWater` 三条正弦慢漂 + 190sp 幽灵月份数字（装饰层，不占正文档位）；保留热力底色语义
- 日期格金额补千位档：`4400 → 4.4k`
- 近 6 月柱图：幽灵全高轨 + 当月斜纹预估（`MonthBars.forecastIndex`）
- 「周期账单要扣」改一行混排（`TipBanner.richText` + `showIcon=false`）

### 数据 / 智能
- 本机自然语言查询：`data/LedgerQuery.kt`（纯规则解析 + 回答）+ `ui/QuerySheet.kt`，入口在账单页顶栏；11 例单测
- 重复订阅提示：`vm/RecurringHint.kt`，周期页顶部 TipBanner（同分类 ≥2 条月度支出）
- 自启动引导页：`ui/AutostartGuideScreen.kt` + 设置「关于」组入口 + `Routes.AUTOSTART`

### 动效
- #9 主题色圆形扩散（色点局部脉冲，`Animatable` 420ms）
- #11 批量错峰打勾：勾选图标 spring(ζ=0.5) 弹一下
- #13 文本展开：洞察 `advice` 超 60 字才给展开，箭头 180°
- #16 曲线增删：`TrendChart` 按零线生长 420ms（小组件/导出传 `animate=false`）
- #7 预测性返回：manifest `enableOnBackInvokedCallback=true`
- 已有（本轮确认无需改）：#5 底栏玻璃珠追手、#10 排序页拖拽 + 自动滚、#15 液态玻璃关闭时子项整项消失、#6 `ReceiptViewerDialog` 全屏缩放

### 验证
- 单测：`LedgerQueryTest` 11 例 + 既有全绿
- aapt：无 INTERNET 权限
- 203 / 2.95.0

---

## v2.94.0 · 2026-12-09

**卡面比例回到 1.586，卡堆按存根实测重做，净资产条吸顶。**

- 卡面比例 `CARD_ASPECT` 1.752 → **1.586**（ISO 银行卡）。v2.93 的 1.752 是存根实测值，但我们的卡面排版比存根满，压到 1.752 后卡号/余额挤在一起 —— 装机判定「丑得发毛」，回退
- 文字纵向坐标回到 239.6 坐标系：名字 40 / 类型 38 / 芯片 72 / 卡号 151 / 标签 195 / 数字 216；`Deck.CardH` 206 → **228**
- 卡堆按存根逐帧实测重设：`Step` 46 → **76**、`Pile` 8 → **12**、`PileGap` 24 → **0**、`Corner` 26 → **20**、`PileCorner` 8 → **6**
- 抽卡改成存根的形态：**选中卡顶边钉在 0、底边从 76 长到 228**，其余卡紧贴其下沿压成 12dp 色带（`AccountDeck` 在 measure 阶段给每张卡下发固定高度；`progress.value` 从 composition 移到 measure，动画期间不再重组整叠卡）
- 新增卡堆视差：展开卡水平拖动 ±7° 的 yaw，纵向分量给 pitch，松手弹回（`AccountCard.tiltYaw/tiltPitch` → `graphicsLayer.rotationX/Y` + 卡面光谱跟随）
- 账户页净资产：162dp 渐变卡 → chrome 层的**吸顶玻璃条**。一行「净资产 ¥x / 总资产 / 总负债」，与顶栏共用同一段 `topBarBlur` 与同一档雾（滚动后才起雾），滚动时固定不动；长按条仍切换隐藏账户

**没做**：撕膜、指针光斑、风险行、品牌 logo（用户 12-09 明确不做）；两层（大卡 + 卡堆）结构未动。

---

## v2.93.0 · 2026-12-09

**卡面比例统一到 1.752:1（存根实测）。**

- 新增唯一比例常量 `CardFace.kt: CARD_ASPECT = 1.752f`；设计坐标系从 `380 × 239.6`（1.586）改为 `380 × 216.9`
- 详情页整卡 `fullH = maxWidth / CARD_ASPECT`（原 `/ 1.586f`）
- 卡面页 `Deck.CardH` 180 → **206**、左右 padding 14 → 16（卡宽 361），与详情页同尺寸
- 卡面文字纵向坐标按 216.9 重排：名字 36 / 类型 34 / 芯片 65 / 卡号 137 / 标签 176 / 数字 195（旧坐标 151/195/216 会掉到卡外被裁）
- 卡面图裁剪框（`CardImageCropDialog`、`AccountEditScreen` 预览）同步 1.586 → `CARD_ASPECT`
- `AccountDeckGeometryTest` 期望值随卡高 206 更新

**为什么统一**：`drawCardFaceLayers` 按卡宽缩放，卡高只决定裁掉多少。详情页 228 / 卡面页 180 差 48dp，同一张卡在两地内容量不同，看着像两套卡面。

---

## v2.92.0 · 2026-12-09

**卡面页性能与手感**

- 色带态只画露出的那 8dp（原来每张卡都按 180dp 全卡绘制再压住，19 个账户 = 19 次全卡渐变）
- 内缩改由绘制层 `scaleX` 表达，测量宽度不再随动画变化 → 展开动画期间**不再每帧重新测量所有子项**（原来 19 次/帧）
- 色带态不再读取卡面图 bitmap；色板/纹理按账户 `remember`；持仓改为一次 `groupBy`（原来每张卡各 filter 一遍）
- 抽卡弹簧换成 `spring(ζ0.82, K360)`（`AppMotion.deckExpand()`），比原来的临界阻尼 `drawer()` 多一点点回冲，手感更像抽实体卡
- 新增进页面错峰扫光（每张卡 +70ms，只扫一次不循环，只给首屏 8 张）
- 新增按压缩放 `0.97`（`motion.pressScale`，纯绘制层）
- 账户页净资产卡内边距按参考稿调到 左右 20 / 上 18 / 下 20

**未做（已进 `寸根逆向/09-对标待办台账.md`）**：卡面页 `LazyColumn` 化（需先定「叠卡 or 原地长高」）、指针光斑、玻璃内发光与背光次高光（公式在 `kyant/backdrop` 库内，改不了）。

---

## v2.91.0 · 2026-12-09

**账户页回到简洁，卡面单独开一页。**

- 账户页退回「一行一个账户」：名称、类型、余额，两秒看完。v2.88 的「点金额撑高看最近一笔」和 v2.90 的「整组一叠卡」都不在账户页上了。
- 右上角从三颗按钮变四颗，第四颗进「卡面」页：这个账本所有的卡一叠摆在一起，卡片就是账户自己的卡面颜色，平时一张压一张、只露出头。
- 卡面页整页一叠、不分组。点哪张就把哪张抽出来：大号余额、最近一笔、共几笔，其余卡压成细条；再点收回，点底部「明细」进账户详情。
- 卡面材质沿用账户详情页那张卡：预设色板、斜纹方格波纹、抽出那张有金属拉丝和一层光；设过卡面图的账户照原样铺图。

**为什么拆开**：叠卡好看但要占掉一屏，账户页的职责是「一眼看清偿付能力」，两件事不该压在同一页。

---

## v2.90.0 · 2026-12-08

**账户页从「一行行账户」变成「一叠卡」，抽卡只在组内生效，卡面直接接账户详情页那套材质。**

> 出处：`文档/设计/v2.90-改造清单.md` §B（叠卡）+ §B5.5（卡面复用）；设计稿 `v2.90-账户页叠卡.html`。

### 1. 一叠卡（`ui/components/AccountDeck.kt`，新增）

存根的真实模型只有一句话：**卡一直是 180dp 高，从来没有「变高」这回事**。

| 态 | 位置 | 看到什么 |
|---|---|---|
| 收起 | 每张 `top += 46` | 只露卡头（徽标 + 名称/类型 + 右侧余额） |
| 抽出（被选） | 组顶，z 最高 | 完整 180dp：余额 28sp + 状态 + 最近一笔 + 「明细 ›」 |
| 抽出（同组其余） | 从「180 + 24」起每 8dp 一张 | 只剩渐变，堆底那张留 46dp 的头 |
| **其他分组** | **完全不动** | 仍是每张露 46 |

**必须自定义 Layout**：Compose 没有「子项重叠但只占 46dp」的容器 ——
`offset` 不改变占位、`Column` 会按 180 累加。这里统一 measure 成 `(宽, 180dp)` 再逐个 `place`，
后放置的天然压在上面。

几何抽成 `DeckGeometry`（纯函数）并钉了 7 例单测（`AccountDeckGeometryTest`）——
卡重叠成一坨、或中间空一大块，只有上手机才看得出来，太晚。

⚠️ 位置和高度由**同一个 progress** 插值（起点是上一次稳定的选中项），
否则会出现「容器在长、卡在瞬移」。

### 2. 抽卡只在组内（用户原话：「我需要的是只在一个分类里操作」）

点网络账户里的支付宝 → 只有网络账户这一组的其余卡压成色带；
银行卡 / 借贷 / 储值卡三组照旧每张露 46，组标签也不淡出。

⚠️ `SwipeRow` 的圆角改成参数（`cardShape` / `cardBg`）：卡堆的卡是 26，
色带要降到 8 —— 26dp 圆角配 8dp 露出，每条只会露出一个弧顶，一叠色带看起来是「彩色波浪」。

### 3. 卡面复用（`CardFace.kt` 抽 `drawCardFaceLayers`）

原清单写的「只调 `AccountCardFace` 入参」是错的：

- `AccountCardFace` 的 `aspectRatio(380/239.6)` 写死 1.586，卡堆是 180dp 固定高；
- 它的排版是「芯片 + 卡号 + CNY」，列表卡要的是「名称 + 余额 + 最近一笔」；
- 绘制内核 `baseBrushOf / drawCardTexture / drawCardSpectrum / drawCardStripes / drawCardTopLight`
  **全是 private**，外部只有 `cardPaintOf`。

所以复用材质、不复用排版：抽 `internal fun DrawScope.drawCardFaceLayers(...)`（内核一行没改），
详情页和卡堆共用。46dp 卡头 `foil = false` —— 一屏八九张各跑一次全卡光谱会叠成彩虹绸带，
账户色反而被盖掉，而且那是 8 次全卡 gradient。

`cardImagePath` 非空时先铺图（15% 黑遮罩），否则设过卡面图的账户在列表里会「变回程序卡面」。

### 4. 交互语义变化

| 动作 | 现在 | 以前 |
|---|---|---|
| 点卡片 | 抽出 / 收回 | 进账户详情 |
| 「明细 ›」（抽出后底部条） | 进账户详情 | — |
| 左滑 | 修改 / 删除（不变） | 同 |
| 滚动 | 收回抽出态（高度会变，留着像列表在跳） | 同 |

---

## v2.89.0 · 2026-12-08

**v2.88.0 装机验证后的四条反馈：牌堆背面补内容、最近五笔回归按日分组、删说明文字、修底栏。**

> 出处：`文档/设计/v2.90-改造清单.md` 的 A 节（清单里的 B 节是账户页叠卡，本版未动）。

### 1. 牌堆背面（`ui/HomeDeck.kt`）

`contentAlpha = (1 - ad*2)` 意味着只要离指针超过半张牌就完全透明 —— 一叠牌只有最前面那张有字，
其余是纯白纸，扇形一铺开像一叠空白卡片。

现在分两层：

| 层 | 做法 |
|---|---|
| 纸纹 | 每张牌加一层 `Brush.verticalGradient(透明 → Ink 2.2%)`，主题无关，深色下也成立 |
| 内容 | 非焦点牌画**上半部分**：日期（`M月d日`）+ 当日支出，`alpha` 从 0.66 随距离衰减到下限 0.34 |

⚠️ **只画上半**：扇形绕底边中点旋转，远处那张露出来的是它的上沿外侧；
画满整张会在露出边缘透出半截字 —— v2.88 正是为了躲这个才整张留白。
新增 `DeckCardBack`，焦点牌仍走 `DeckCardFace`。

### 2. 最近五笔按日分组（`ui/HomeScreen.kt`）

删掉「最近五笔 ｜ 按时间倒序 · 跨日」整行标题，恢复 `DayHeader` 组头。

```
原来：五笔长得一模一样，日期塞在每笔副标题里
现在：12月8日 周一   3 笔      ← 组头（DayHeader）
      餐饮 · 老乡鸡   −¥32.00
      交通 · 地铁      −¥6.00
```

⚠️ 两个坑：

1. **是「最近 5 笔再分组」，不是「最近 5 天」**。一天记 20 笔时，前者只有一个组头，
   后者会拉出 5 个空组。
2. `DayHeader` 新增 `showSummary: Boolean = true`，首页传 **false**。
   这里的 list 只是最近 5 笔、不是当天全量，右侧「收 / 支」汇出来的数会比那天真实收支小 ——
   写上去就是错的。改成显示「N 笔」。

### 3. 全部账单副标题（`AllBillsCard`）

`共 1,284 笔 · 可切类型与排序` → `共 1,284 笔`。后半句是给新手的说明书，挂在首页像提示条。

### 4. 底栏点不动（`ui/AppRoot.kt`）

**现象**：首页点「结余一行」进总览，底栏三个 Tab 都在，但点「首页 / 账户」毫无反应，只能按返回键。

**根因**：两条路径在栈里留下的形状不一样。首页箭头进总览走的是裸 `navigate(OVERVIEW)`
（栈 `[HOME, OVERVIEW]`），底栏回首页走的是
`navigate(HOME) { popUpTo(HOME){saveState}; restoreState }` —— 先弹掉总览、再 push 一个首页。
只要这条链上有一步的锚点不在栈上（从通知 / 小组件 / 二级页直接落到总览就会），
导航就**静默失败**：没有崩溃、没有日志，表现就是「点了没反应」。

**修法**：抽 `navToMainTab(target)`，底栏与首页箭头共用，改成
「**栈里已经有这一页就直接回退**（复用 entry，滚动位置和页面状态都在），没有才新建」：

```kotlin
val exists = runCatching { nav.getBackStackEntry(target) }.isSuccess
if (exists) nav.popBackStack(target, inclusive = false)
else nav.navigate(target) { launchSingleTop = true }
```

`popBackStack` 找不到会返回 false，不必靠异常判断。

### 5. 不动

数据库、统计口径、CSV 列、备份格式一律不动。账户页仍是 v2.88 那套「点金额抽卡」，
叠卡改造（`文档/设计/v2.90-账户页叠卡.html`）留到下一版。

---

## v2.88.0 · 2026-12-08

**首页重排：日牌堆 + 刻度尺；账户页可以「抽卡」。同时撤掉 v2.87.0 的票根账单行。数据库不动、统计口径不动。**

> 出处：`文档/设计/v2.88-首页日牌堆.html`（设计稿第二版）+ `文档/设计/v2.88-改造说明.md`。
> 设计稿里的账户页（v2.89 · 分类抽屉 × 票根）只取**「抽卡」**这一件，
> 票根形态（撕口 / 锯齿 / 存根）整块否掉。

### 1. 首页顺序改成四段

| v2.87（改前） | v2.88（改后） |
|---|---|
| 本月结余 · 蓝 hero 大卡 | **删掉**（压成一行） |
| 我的模块 · 六张滑带 | 日牌堆 + 刻度尺 |
| 最近五笔（按日分组） | 最近五笔（跨日，扁平） |
| 全部账单（居中灰字） | 全部账单（58dp 白卡） |
| — | 我的模块（挪到最末） |

挪动的理由：流水是首页的主体，而「预算 / 攒钱 / 周期」是每周看一次的东西，
原来它占第二屏，把真正的账推到了第三屏。

### 2. 月度一行（替代 hero 卡）

删的是**卡**，不是信息。`11月结余 −¥4.00 · 收 +0.00 · 支 −4.00 · 预算剩 3,000`
一行写完，右侧箭头进总览，长按仍进小票模式（`ReceiptSheet`）。

为什么不再用渐变 hero：一屏里同时出现「蓝色渐变卡」和「白色扇形牌堆」，
视线会先被渐变色抓走，而真正要看的「今天花了多少」在下面。

### 3. 日牌堆（`ui/HomeDeck.kt`）

- 9 张牌（锚点 ±4），`transformOrigin = (0.5f, 1f)`（**底边中点**）——
  是「一叠牌摊在桌上」，不是绕中心旋转。
- 每远一层 `rotationZ += 8.6°`、`scale −3%`、`Ink` 叠 4% 使色调更深一档（最多 16%）。
- `|d| > 4.8` 直接不组合；`|d| > 3` 开始降到 0.4 透明度。
- **只给最前那张画内容**（`alpha = (1 - |d|·2).coerceIn(0,1)`）——
  露出的窄边里塞半截字最难看。
- 卡 176×240dp、圆角 24（`Radius.card`），阴影 10dp（焦点 16dp）。
- 点卡面 → `TxnListSpecs.day()` 进那天的账单。
- 牌堆不再驱动「最近五笔」：牌管某天，五笔管全账本最近 5 笔。

### 4. 刻度尺（`ui/DayRuler.kt`）

- 1 天 = 38dp，每天 5 小格（每格 7.6dp）；长刻度 12dp、短刻度 5dp、宽 1dp。
- 数字 11sp（选中 17sp Bold）—— 正好是 `TypeScale.caption / title`，不新增字号。
- 有账的日子在数字下方点一个 3dp 圆点（`Primary` 55%）。
- **指针不动，动的是尺子**：这一天固定在屏幕中央。指针 3dp × 38dp，
  从卡内 12dp 穿到数字上沿（不与数字重叠）。
- 每月 1 号在数字下方带一行「11月」，跨月拖动不会把两个月的 1 号看混。
- 只画可见区间（约 12 天）的刻度，不画满 56 天（280 根）。

### 5. 手势（唯一容易翻车的地方）

- 牌堆和尺子**共用同一个浮点索引** `DeckScrubState.float`，互为镜像。
- 判定：`|dx| > |dy| × 1.2` 才接管，且要先超过 `touchSlop` —— 否则首页竖滚会被吃掉。
- ⚠️ **起点必须快照**：`acc` 是整个手势的累积位移，如果每帧拿「实时的 float」去减，
  已经减掉的部分会再减一次 —— 拖一格跳三格。牌堆和尺子各修过一次。
- 松手吸附 `motion.deck()` = ζ0.85 / K420（`AppMotion` 新增，允许轻微过冲）。
- 关闭动效档 → `snap()`，直接落位。

### 6. 账户页「抽卡」（`ui/AccountsScreen.kt`）

设计稿原案是「分类抽屉 × 票根抽取」：撕口分主区与存根，点存根把票抽出来。
**票根形态否掉，但「抽出」这个动作留下了** —— 一叠卡的感觉来自「同一时刻只有一张离开槽位」，
撕口只是它的包装。

| 项 | 规格 |
|---|---|
| 触发 | 行尾金额下方「最近 ∨」，点按区 ≥ 36dp；**主区点击仍进详情** |
| 位移 | `translationX` 0 → **−9dp**（左边距 14→5、右边空出 23 —— 抽出来一截，不是整行跑偏） |
| 高度 | 59 → **约 105dp**（`AnimatedVisibility` + `expandVertically(motion.expand())`） |
| 阴影 | 自绘 4 层圆角矩形（α 0.02 递增），**不用 `Modifier.shadow`** —— squircle + shadow 在 minSdk 26 会丢 |
| 新露出的一层 | 底色 `FieldBgAlt`（冷一档）+ 顶部 1dp `Line`；整层可点进详情 |
| 内容 | `最近一笔 · 分类名` + 实计金额 / `时间 · 共 N 笔` / `明细 ›` |
| 互斥 | 全局只抽一张；点别的卡、滚动、折叠分组、左滑都会塞回 |

取数：`vm.txns`（全账本，SQL 已 `ORDER BY dateMillis DESC, id DESC`）**一次遍历**得到
`Map<accountId, 最近一笔>` 与 `Map<accountId, 笔数>`。19 个账户各查一次库就是 19 次全表扫。

为什么不做「点存根抽出」：那需要撕口把行分成两块，而撕口已经被否。现在让**金额区**承担同样的分工
—— 点数字看「这个账户最近怎么动的」，点名字进账户详情。

⚠️ 无障碍：行的 `semantics(mergeDescendants)` 从整行收窄到**主区**，右侧金额变成独立节点
（`role = Button`，描述「展开 / 收起最近一笔」）。合成一句话会把两个动作并成一个。

### 7. 票根下线（撤销 v2.87.0）

| 撤掉 | 说明 |
|---|---|
| `ui/components/TicketRow.kt` | 整个文件删除（含 `TicketShape` / 锯齿路径 / `Ticket` 常量） |
| `SwipeRow(shape, contentBackground)` | 两个参数删除，底座回到 `ContShapes.of(Radius.lg)` + `CardWhite` |
| `TxnSelectableRow(ticket)` | 参数删除，`shape` 分支删除 |
| `TxnRowContent(ticket)` | 参数与整个票根分支删除（约 80 行） |
| `TxnListScreen` | 两处 `ticket = true` 删除 |

为什么撤：一屏十几行全是锯齿缺口，读金额的视线被反复打断；深色主题下存根色
（`FieldBgAlt`）和主区几乎分不出来，「可以撕下来」的隐喻没有兑现成质感。
代价也不只是那 180 行 —— `SwipeRow` 为它多出两个参数，「行」的底座不再是一处定义。

守卫测试同步收窄：`ChipTicketGuardTest` 删掉 3 条票根用例，新增 1 条
**「票根不许再引入」**（扫全 `ui/` 的 `TicketRow` / `TicketShape` / `Ticket.shape`）。

### 8. 数据（`vm/HomeDeckDays.kt`）

- `DeckDay{outCents, inCents, count, samples}`，按天聚合。
- 窗口 = 今天 −45 天 ~ +10 天，`observeByLedgerBetween` **一次订阅**（56 天，几百行）：
  拖动只改 UI 层的 float，不每跨一天查一次库。
- 口径走 `Repository.inStatsAccountScope` + `effectiveCents`（和总览、明细表头一致）。
- **笔数不含互转**：互转在两个账户间搬钱，算进「N 笔 · 收 X」会自相矛盾。

### 9. 明确不动

数据库结构、统计口径（`StatsCaliber` / `buildStatsBundle`）、备份与导出（CSV 19 列）、
模块的顺序 / 显隐 / 排序面板（只搬了位置）、全站 `selectable` 语义。

---

## v2.87.0 · 2026-12-08

**造型改版：胶囊收编 + 票根账单行。功能一行没动，数据库不动。**

> 出处：对标存根（cungen 0.8.1）的 UI 解剖（`文档/规划/寸根逆向/06~08`）与
> 18 式交互（`文档/规划/交互动效/00`）。这一版只取「投入小、全站生效」的两件。

### 1. 胶囊收编（11 处 → 1 份实现）

`ui/components/AppChip.kt`。之前全站有 11 处各自实现的胶囊：

| 旧函数 | 位置 | 圆角 | 选中态 |
|---|---|---|---|
| `AttrChip` | AddEntrySheet | lg | 主色淡底 |
| `TemplateChip` | AddEntrySheet | pill | 主色淡底 + 换图标 |
| `ActionChip` | CategoryScreen | sm | 淡红 / 白底 |
| `BarChip` | BatchTxn | md | 无 |
| `SmallChip` | CsvImportScreen | lg | 无 |
| `ModeChip` | HoldingDetailScreen | md | 主色 12% |
| `GroupChip` | InvestAccountScreen | pill | 主色 12% |
| `KindChip` | InvestAccountScreen | md | 主色 12% |
| `SubChip` | SimpleEntryScreen | pill | **主色实底** |
| `TxnSortChip` | TxnSort | sm | 无（这次才数出来） |
| `DateChip` | ReimburseScreen | md | 保留（是日期选择行，不是胶囊） |

现在统一为 `ChipTone{Field, Solid, Accent, Plain, Danger}` × `ChipSize{Small, Normal, Large}`。
各处的私有函数保留**名字**但缩成一行委托，70 个调用点零改动。

### 2. 「挤开」（18 式 #18）

选中时横向 padding **真的 +2dp**，由 `animateContentSize` 走 `motion.expand()`，
`FlowRow` / `Row` 把邻居真实推开；同时 `graphicsLayer.scale = 1.035`。
两处动画都取 `LocalAppMotion`，关闭档拿到 `snap()`，不会出现「关掉动画还在动」。
缩放只走绘制层，不参与测量 —— 否则每帧重新测量会抖。

### 3. 票根账单行

`ui/components/TicketRow.kt` + `TicketShape`。明细页每行变成「主区 + 存根」：

- 主区 `CardWhite`、存根 `FieldBgAlt`（冷一档），中间锯齿折线（3.5dp 齿高 / 7dp 齿距）
- 上下各一个 r=8dp 半圆缺口，圆心压在边线上
- 圆角 22dp（`Radius.row`），存根宽 100dp
- **缺口用 `PathFillType.EvenOdd` 真挖穿**，不是拿背景色盖圆 —— 盖圆的办法遇到玻璃、深色主题、照片就露馅

配套改了 `SwipeRow`：新增 `shape` 与 `contentBackground` 参数。
形状必须由**底座**持有，因为内容层在左滑按钮之上，内容自己 clip 出来的缺口里会透出按钮的灰底。

### 4. 圆角语义档

`Radius` 增加 8 档（`cell 12 / field 14 / chip 18 / row 22 / card 24 / hero 26 / sheet 28 / panel 36`），
数值来自存根实测（容器越大圆角越大）。这一版**只就位、不全站铺开**：
`GlassShapes.Sheet` / `Bar` 改成语义名（同值，零视觉变化），
其余容器逐页验收后再换 —— 一次全换会让紧凑卡片显得软塌。
`Radius.hero` 故意没抬到 `panel`(36)：面板内层卡片还是 16，外层突然 36 会显得内圆角「陷进去」。

### 守卫

新增 `ChipTicketGuardTest`（6 例，源码级）：

1. 除 `AppChip.kt` 外任何 `*Chip` 都不许自己画底和圆角（必须一行委托）
2. `AppChip` 的挤开四要素（+2dp、1.035、`animateContentSize`、`LocalAppMotion`）不许删
3. 票根圆角与 `Radius.row` 不漂移
4. 票根必须 `EvenOdd` + `addOval`，禁止 `dashPathEffect`（虚线会被读成输入框）
5. 明细页「底座 shape」与「内容 ticket 标记」必须同时传
6. 圆角语义档必须正好 8 个且数值固定

---

## v2.86.1 · 2026-12-07

**全量走查后的一次「补漏」版：11 处潜在 bug 一次修完（数据库结构不变）。**

> 这一版没有新功能，全部是「以前会算错 / 点不动 / 会丢」的地方。
> 每一条都对应一个能复现的现象，写在这里是为了以后改到相关代码时知道为什么这么写。

### A 组 · 分类

1. **删一级分类留下孤儿账单**
   - 以前 `deleteCategory` 只 `deleteChildren` + `detachTransactions(一级 id)`：二级分类被删了，
     但它们名下的账单 `categoryId` 还指着已经不存在的行。列表里显示「未分类」（`CategoryTree` 兜底），
     统计里落进 0 号桶，用户在分类里永远找不到它们。
   - 现在一级删除时把**所有子分类的账单一起解绑**，单事务；删的是占位「无」时，
     账单直接归到它的一级分类（「无」的语义就是「这个大类没细分」，不该变成未分类）。

2. **未分类下钻是空的 / 是全部**
   - 排行「未分类」行的 id 是 0，而 `matchesSpec` 把 `categoryId == 0` 当成「没带分类条件」，
     名字兜底又拿「未分类」去比真实分类名 —— 结果要么全放行、要么全不匹配。
   - `TxnListSpec` 新增 `categoryScope`（`TxnCategoryScope.TREE / UNREFINED / UNCATEGORIZED`），
     未分类按「`categoryId == 0` 或分类已删」过滤，并且不再参与名字兜底。
   - 新增 `TxnListSpecs.uncategorized`；排行（大类 / 明细）、气泡图、图例、洞察证据、未分类 slice 全部改走它。

3. **「未细分」下钻金额偏大**
   - 明细档里「未细分」那一行带的是**一级分类 id**，走默认范围就会它的所有二级一起算。
   - `TxnListSpecs.category(..., unrefined = true)` → `scope = UNREFINED`，
     判定与排行同源（`CategoryTree.subId(账单分类) == 一级 id`），只含「一级直挂 + 占位无」。
   - 这一档不再显示二级小计（它本身就是一个桶）。

4. **Excel 实计金额不跟退款口径**
   - `XlsxExporter.build` 以前写死 `Repository.effectiveCents`（退款冲减支出）。
     用户切到「退款计入收入」后 App 的支出 = 金额 − 优惠 + 手续费，Excel 还是减了退款，两个数。
   - 现在传入 `effectiveCents` 函数，`exportExcel` 传 `StatsCaliber(refundAsIncome).cents`。
   - 追加一列 **不计净资产**：App 的统计还排除「不计入净资产」账户的流水，不标出来对账永远差一点。

5. **删 / 合并 / 降格分类不清引用**
   - `budgets` / `bill_template` / `recurring_rule` / `receivables` / `saving_plan` 里还挂着已删分类的 id：
     分类预算永远 0 已用、周期规则补出来的账没有分类、攒钱计划里出现不认识的 id。
   - 新增 DAO 批量方法：预算 **整条删除**（清 0 会变成「不限分类的时段预算」），
     其余清成 0（0 = 未选，语义正确）；攒钱计划是多选 CSV，只摘掉消失的 id。
   - 合并时把指向 `from` 的引用改指到 `to`；`from` 的子分类是整体挂过去的（id 没变），**不能动它们的引用**
     —— 否则「餐饮 → 咖啡」的预算会被改成绑「餐饮」大类，已用当场变大。
   - 降格时被并入的子分类会被删除，它们身上的引用一起清。

### B 组 · 写入与账户口径

6. **删账户保留账单会重新计入统计**
   - `statsExcludedAccountIds` 以前读 `accounts`（只含活着的账户）。一个「不计入净资产」的账户
     被「删除但保留账单」之后，活账户集合里读不到它的 `countInNetWorth`，它名下的账**重新回到统计**。
   - 改读 `accountsWithDeleted`：删除只改变「账户在不在列表里」，不该改变账单口径。
     普通账户删了但保留账单，账仍然计入（这是原本的设计）。

7. **账单与标签不在同一事务**
   - 以前 `addTxn` 提交一次、`setTxnTags` 再提交一次。中间失败就留下一笔没标签的账，而面板已经关了，
     用户会以为没保存，再记一次 → 重复记账。
   - 新增 `Repository.addTxnWithTags` / `updateTxnWithTags`（单事务），`writeTxn` 与 CSV 导入都改走它们。

### C 组 · 显示与校验

8. **跨天不刷新**
   - `_anchor` 是 App 启动那一刻的日期，后台过夜后回到前台还是昨天。「今日支出」、总览区间、
     预算剩余天数全部停在昨天。
   - 新增 `_today` + `AppViewModel.onAppResumed()`：`AppRoot` 在 `ON_RESUME` 调它，
     只有在用户**还停留在跟着今天走的视图**（日 / 月 / 年，且 anchor 就是旧今天）时才推进；
     自定义区间和手动翻到的历史月份不动。月结提醒也改为依赖 `_today`。

9. **退款 + 优惠之和超过金额**
   - 两项各自 `coerceIn(0, 金额)`，看起来安全，但同时生效：账单 100 / 退款 80 / 优惠 80
     → 实计被夹成 0 元，退款列还写着 80。现在 `EntryValidation.error` 多两个参数，
     超过金额直接拦下并说明原因。

10. **「其他」切片下钻成全部账单**
    - 「其他」和「未分类」以前共用 `id = 0`，`drillSlice` 见到 0 就跳「整段时间全部账单」。
    - `DonutSlice` 加 `drillable`；「其他」用 `id = -1` 且 `drillable = false`，点了给一句说明；
      `id = 0` 留给「未分类」，点它下钻未分类。

11. **备份引用规则缺两处**
    - `REF_RULES` 补 `holding.groupId → holding_groups`（否则恢复后出现没有名字的分组头）
      与 `receipt_photos.txnId → txn`（照片行一直留在备份里，越滚越多）。

### 守卫测试
- `ScopeSummaryTest` 增：未细分下钻 = 排行行（≠ 整棵树）；未分类下钻只含 0 / 悬空；
  「其他」不可下钻且 id < 0、未分类可下钻。
- `TxnListSpecFilterTest` 增：未分类 / 未细分 / 占位「无」四种谓词分支；默认 scope 行为不变。
- `CategoryReparentTest` 增：删一级不留悬空 + 五张表引用清理；删「无」账单回一级；合并改指预算。
- `EntryValidationTest` 增：退款 + 优惠超金额拦下、正好相等放行。

---

## v2.86.0 · 2026-12-07

**统计口径统一 + 分类一二级互转。四条用户反馈一次修完（数据库不动）。**

### 1. 排行不再出现「无」
- 每个一级分类下都有一个自动占位子分类「无」（表示「这个大类没细分」）。以前二级排行直接按**名字**聚合，
  于是所有一级的「无」被并成一行叫「无」的条目。
- 新增 `data/CategoryTree.kt` 作为分类树取法的**唯一实现**：占位 → 显示父名；大类上卷一级；
  明细桶把「一级直挂」与「占位『无』」合并；`isUnrefined` 供界面标「未细分」。
- 影响面：`StatsBundle`（排行 / 环形图）、`CatStyle.catTitleName`、明细页二级小计、Excel 的「二级分类」列。

### 2. 排行聚合按 id，不再按名字
- `rank` / `rankSub` 以前 `groupBy(名字)`，`id` 只取第一笔 → 同名二级（多处都叫「咖啡」）被并成一行，
  金额是几处之和，点进去只筛一个 id，数字必然不等。
- 现在 `groupBy(id)`，名字只用于显示。环形图的分桶也从「名字 → 金额」改成「id → 金额」，
  「其他（N 类）」用 `id = 0` 标记为不可下钻。

### 3. 面板 / 整页 / 排行三处同一份汇总
- 新增 `vm/TxnScopeSummary.kt:buildScopeSummary`，`TxnPeekBody`（下钻面板）与 `TxnListScreen`（整页）共用。
- 曾经的三处差异：
  - 二级小计用 `amountCents`（原始金额），大卡片用 `effectiveCents` → 小计加起来 ≠ 卡片；
  - 面板不过「不计入净资产」账户的口径，整页过 → 两处不是同一批账单；
  - 笔数一处按全类型、一处按筛选结果。
- 现在的规则：统计维度下钻（分类 / 标签 / 账户 / 商家）只保留 `countsInStats && inStatsAccountScope`，
  金额走 `StatsCaliber`；「全部账单」页列出全量流水，但数字仍只算计入统计的部分
  （所以不会因为一笔「不计收支」让卡片变脏）。
- 补 `scoped` 的 `remember` 漏 `catById` 作 key（改完分类名不会重算过滤）。

### 4. Excel 导出可对账
- `XlsxExporter` 表头独立于 CSV（CSV 仍是导入回环的 19 列，锁死）。
- 新增 **实计金额** 列（`effectiveCents`），「金额」改名「账单金额」；互转 / 借贷的实计金额留空。
- 「二级分类」列对没细分的账单写「未细分」（占位「无」与一级直挂都算）。
- 导出入口拆成两个：**当前区间**（默认）/ **全部时间**。以前一律全量，
  App 里看「今年」、Excel 里还有去年，按时段求和永远多一截。

### 5. 分类一二级互转
- `Repository.promoteCategory`：二级 → 一级，只改 `parentId` 与排序，`iconKey` 清空走自动图标，**账单不动**。
- `Repository.demoteCategory`：一级 → 二级，单事务里把它的所有子分类账单改挂到它自己，
  删掉子分类（不允许三层），再挂到目标父级下；返回被并入的个数。
- 分类页操作区新增「转为一级」（二级）/「移到分类下」（一级），选目标 + 二次确认，
  确认文案写明「N 个二级分类会并入它自己」。占位「无」不提供这两个动作。
- 同名冲突只提示改名，**不自动合并**（合并会删分类，是另一个动作）。

### 守卫测试
- `ScopeSummaryTest`：排行行 = 下钻汇总 = 二级小计合计；「无」不成行；退款口径；全部账单页不脏数字。
- `CategoryReparentTest`：升格不动账单；降格把子类账单并入自己且不留下悬空 `categoryId`。

---

## v2.85.0 · 2026-12-03

**液态玻璃重做：双层叠加 + 亮度重映射 + 全站连续圆角。三项均来自 Cresto/Glasense 的成像思路，参数按我们的底色重调。**

### 1. 双层玻璃（等价于 Cresto 的 SRC_OVER 双分支）

Cresto 的 `multiLayerGlass` 建两条独立 RenderEffect 链 —— `blur 2dp / α1` 与 `blur 16dp / α0.8` —— 再 `createBlendModeEffect(..., SRC_OVER)` 合成，一块玻璃里同时有锐像和雾。

我们没有去拼 RenderEffect（那要自己写 lens 的 AGSL，还要跟库的采样域对齐），改成**串两层 `drawBackdrop`**：上层 α 盖在下层上，与 SRC_OVER 的 `upper·α + lower·(1-α)` 是同一个式子。

| | 糊层 | 锐层 |
|---|---|---|
| blur | 档位基准（3~6dp），按压时退到 15% | `max(基准 × 0.34, 1.5dp)` |
| 折射 | 全量 | 50% |
| 膜 | 档位 tint | 同色 × 0.22（深色 0.16） |
| 高光/光斑 | 有 | 无 |

启用条件：`Full` 档 + 非 `Thick` + 非 `clear` + 非 `round`。降档到 `LensOff`/`Fake` 时锐层与 tone map 一起关。

**收益**：单层玻璃只有「糊的程度」一个旋钮 —— 糊少了像透明塑料，糊多了背后全抹平。锐层让底下的色块边界、滚过的卡片边**隐隐留在玻璃里**，玻璃才有厚度。

### 2. 亮度重映射 + 抖动（新增 `ui/theme/GlassTone.kt`）

原来只有 `colorControls(brightness, saturation)` —— **线性**调整，背景亮一点玻璃就发白、暗一点就发灰，同一块玻璃在首页和账单页是两种颜色。

现在按 Cresto 的思路做 tone mapping：`取 luma → 过三次贝塞尔 → 按 mapIntensity 混回 rgb`，把背景压向中间调；末尾叠交错梯度噪声抖动（`1/255`）压色带。链尾位置（lens 之后），与 Cresto 把 `materialEffect` 放多层合成之后一致。

两处刻意不同于原版：

- **保留原 alpha**（`vec4(rgb, src.a)`）。Cresto 硬写 `a = 1.0` 靠 shape 裁剪兜底，我们不赌 —— 万一哪条路径没裁，整个图层会变成黑方块。
- **saturation 固定 1.0**。`colorControls` 已给 1.12~1.45，再叠会过饱和（品牌蓝发紫）。

配方三档 × 深浅共六组，温和版（提亮约 0.15、intensity 0.38~0.60）。Cresto 浅色是大幅提亮（luma 0.5→0.87，intensity 0.6~0.88），因为他们的底色是纯白、需要玻璃"跳"出来；我们是暖浅灰 + 白卡片，照抄会糊成一片白雾。

守卫：`ToneRecipeTest`（控制点/强度区间、浅色抬升深色压暗的方向、Thin 强度 > Thick）。

### 3. 全站圆角收编到连续曲率

`ContShapes`（Capsule 库 `ContinuousRoundedRectangle`）本来就有，但只有 12 处在用，其余 **337 处**是普通 `RoundedCornerShape`（一段固定半径圆弧，直边接进来时曲率从 0 突然跳到 1/r，看得出拐点）。

这一版把 323 处单参数写法批量收编，覆盖 65 个文件，总计 **340 处**走连续曲率：

- `RoundedCornerShape(12.dp)` → `ContShapes.of(12.dp)`
- `RoundedCornerShape(Radius.md)` → `ContShapes.of(Radius.md)`
- `RoundedCornerShape(50)` → `ContShapes.pill()`
- `RoundedCornerShape(radius)`（`CardBox` 形参）→ `ContShapes.of(radius)`

**保留原样**（动态半径或单边圆角，换成 squircle 会在动画中每帧重建 Path）：

- `AnchorMenu` 的锚点形变面板（半径随动画每帧变）
- `Neumorph.kt` 的拟态层
- `OverviewTabs` / `UnassignedAccountScreen` 的单边圆角
- `GlassShapes.Round`（`percent = 50`，本来就是正圆）

**风险复核**：squircle 的 outline 是 `Outline.Generic`（Path），在 minSdk 26 的旧机上 `Modifier.shadow` 可能不显示。已确认全项目**没有「ContShapes + shadow」的组合** —— 两处非零 `shadowElevation` 的 `Surface` 都没传 shape（默认矩形），`Modifier.shadow` 里只有 2 处与 ContShapes 相邻且是玻璃自身的 `showShadow` 分支（`round` 时跳过）。

### 未做

- Cresto 的 `glow` / `RotatingGlow` 旋转光斑（属它自己的视觉语言，不通用）
- 位图 rim（`glass_top_rim_light` PNG 正反贴）—— 我们已有双层路径 rim，且不想为此新增资源
- 它的 `liteMode` 单开关 —— 我们已有三档 + 帧率自动降档

---

## v2.84.1 · 2026-12-02

**分类管理「点不动」真正的原因：不是弹窗，是「长 Column + 滚动容器」和太薄的底部留白。**

### 决定性线索

用户补充：**默认 10 个一级分类全展开时，第 9、10 个（及其二级）点不动；随手收起前面某个二级分类（整块上移 44dp）就又能点了。**

三个推论：
1. 与弹窗**完全无关** —— 前面四版改窗口（DropdownMenu → 玻璃浮层 → 居中 AppDialog → ModalBottomSheet）方向从一开始就错了；
2. 与屏幕上的 **y 位置强相关**，44dp 就能跨过边界；
3. 这一页是当时全 App **唯一**用 `Column + verticalScroll` 装几十行的页面（账单 / 账户 / 设置全是 `LazyColumn`）：一个两千多 dp 高的 Column 塞在一个七百 dp 的滚动容器里，内容长到一定程度后，落在视口外的那几行**看得见、滚得动，但触摸打不到**。

### 改法

| 项 | 改前 | 改后 |
|---|---|---|
| 列表容器 | `Column(Modifier.fillMaxSize().verticalScroll(...))` | `LazyColumn` + `contentPadding` |
| 结构 | 全部 10 个分类塞一张 `CardBox`，分隔线串起来 | 一个一级分类一张卡（独立 item，`spacedBy(10dp)`） |
| 底部留白 | `navBottom + 26dp` | `max(navBottom, 24dp) + 96dp` |

- 底部留白的原因：手势导航最下面那条（导航条 + 系统边缘触摸区）会先吃掉触摸，列表最后 1~2 行贴在那儿就是「点了没反应」
- 行内操作区（v2.84.0 的就地展开）保持不变
- 守卫 `CategoryTapRegressionTest` 新增：必须 `LazyColumn`、禁止 `Column(verticalScroll)` 当列表容器、底部留白必须含 `bottomPad`

---

## v2.84.0 · 2026-12-02

**分类管理「点不动」第四次修复 —— 操作面板不再交给任何弹窗，改为行内就地展开。**

### 为什么还要再改一次

v2.80.1 / v2.82.0 / v2.83.0 三次修复的共同点是：**把「点完之后要看到的东西」放进了另一个窗口**（Popup → 玻璃浮层 → 居中 AppDialog → 底部 ModalBottomSheet）。用户实测 2.83.0：点行尾 ⋯ 依然不出面板。

窗口的可见性在真机上受太多东西影响：Popup 依赖锚点矩形、Dialog 依赖窗口尺寸、Sheet 依赖宿主与动画。一旦某个环节不出面，用户看到的就是「点了没反应」，而屏幕上没有任何线索可查 —— 这让每次修复都只能靠猜。

### 改法

| 位置 | 动作 |
|---|---|
| 左侧内容区（`weight(1f)`） | 展开 / 收起二级分类 |
| 行尾箭头（44dp） | 同上 |
| 行尾 ⋯（44dp） | **在该行正下方展开 / 收起操作区**（图标转主题色） |
| 二级分类整行 | 在二级行下方展开它自己的操作区 |

操作区是同一个 `Column` 里多出来的一段：`编辑 / 加二级 / 上移 / 下移 / 隐藏 / 合并 / 删除 / 收起`，纯内存状态（`actionFor: Long?`），不建窗口、不建 Popup、不建遮罩。

- **合并**：操作区就地切成「选目标」→「确认合并」，候选列表限高 208dp 内部滚动
- **删除**：操作区就地切成二次确认
- 只有「改名字 / 新建分类」还弹输入框 —— 必须弹键盘，没有替代方案
- 点击区在布局上是**三个并排兄弟**（左侧内容 / 箭头 / ⋯），不再是父子嵌套，出问题时能一眼定位点击落在哪一层
- 同一时刻只展开一个操作区，点另一行的 ⋯ 自动收起上一个

守卫：`CategoryTapRegressionTest` 重写为「分类页禁止出现 `ModalBottomSheet` / `DropdownMenu` / `Popup` / `AlertDialog` / `ConfirmDialog` / `GlassOverlay`」，并检查 ⋯ 的点击必须切换 `actionFor`。

---

## v2.83.0 · 2026-12-01

**分类管理「点不动」第三次修复 —— 这次靠录屏定了案，把窗口从点击链路上彻底摘掉。**

### 定案依据

第三次反馈的录屏里有个决定性细节：**行尾那颗箭头（最右边 44dp）在列表任何位置都点得动，行名 / 图标那片区域点不动。**

全屏遮罩会连箭头一起吃掉 → 「被全屏遮罩盖住」排除。被盖住的是一块**居中矩形**，最右边留了一条缝，尺寸正好是 `AppDialog` 的默认窗口（280dp 宽居中）。

结论：操作面板是个居中弹窗，卡片盖在列表中间，用户点列表时手指落在**上面那层窗口**里，事件根本到不了列表；而且屏幕上完全看不出多了个窗口 —— 所以表现为「下面那片点不动」。

### 改法

| 位置 | 动作 |
|---|---|
| 整行 | **展开 / 收起二级分类**（纯内存状态，不建窗口，点了必有反应） |
| 行尾箭头 | 同上（点歪了结果也一样，不会误触别的） |
| 行尾 ⋯ | **底部操作面板**：编辑 / 加二级 / 上移 / 下移 / 隐藏 / 合并 / 删除 |
| 二级分类整行 | 该二级分类的操作面板 |

- 操作面板、合并目标选择都改成 `ModalBottomSheet`：整宽贴底、带遮罩，出现就是一大块，不存在「弹了看不见 / 看不见还在吃触摸」。
- 删掉 `AppDialog(forceWindow)` 参数（v2.82.0 引入，现已无调用点）。
- 新增 `CategoryTapRegressionTest`：源码级守卫，禁止退回 `DropdownMenu`/`Popup`、禁止用居中弹窗当操作面板、要求整行点击是展开收起。

---

## v2.82.0 · 2026-12-01

**三处用户反馈，全部结构性修掉，不再调参数。**

### 1. 分类管理「滑到下面点不动」（第二次反馈，v2.80.1 没修干净）

用户这次确认了现象：**上面几行点得动，往下滑之后下面的行点不动** —— 说明点击链路本身是通的，是下面那一片被吃掉了。三个原因，逐个封死：

| 原因 | 改法 |
|---|---|
| 操作面板走「页面内玻璃浮层」：遮罩是一层全屏 `clickable` 的 Box，面板本体只要没画出来（alpha 停 0 就是全透明），屏幕中间就留下**看不见但吃所有触摸**的透明板 | 面板改 `AppDialog(forceWindow = true)` → 独立窗口。窗口在必可见，窗口关掉触摸立刻回页面 |
| 面板里套了一层 `verticalScroll`，滚动范围是 0，却仍会抢手指位移 → 抖几像素就把点击判成拖动 | 去掉内层滚动，交给 `AppDialog` 自己的容器 |
| 一行两个点击区紧挨着（整行＝展开/收起，行尾 ⋯＝面板） | **整行只做一件事：打开操作面板**；展开/收起挪到行尾独立 44dp 箭头 |

`AppDialog` 新增 `forceWindow` 参数：无条件跳过浮层那条路。和 `inSheet` 的区别只是语义 —— 那个是「我知道自己在别的窗口里」，这个是「我就是不想走浮层」。

### 2. 记一笔往上滑页面抽搐

`ModalBottomSheet` 自己的 nestedScroll 会把**内层滚动区没吃掉的纵向位移全交给面板**：内容不满一屏（滚动范围 0）时，每一段位移都漏给面板 → 面板跟着手指往下走、松手再弹回，看着就是「抽一下」。

新增 `ui/components/SheetScroll.kt: Modifier.consumeSheetDrag()`：在内层滚动区与面板之间再插一条连接，把吃剩的纵向位移和惯性速度全部吃掉。净效果是**在滚动区里怎么划面板都不动**；收起面板仍可拖顶部标题区 / 拖柄、点遮罩、按返回键（那几处不走 nestedScroll）。

### 3. 首页「更多明细」只有当月

那个入口走的是 `TxnListSpecs.month()`，可旁边写的是「共 N 笔」，而 N 是 `vm.txnCount`（整本账总笔数）—— 数字是全量、列表只有本月，用户以为更早的账单丢了。

新增 `TxnListSpecs.all()`（`monthStart = 0 / monthEnd = Long.MAX_VALUE`），首页入口改走它，文案改成「全部账单（共 N 笔）」。

**验收**：661+ 例单测全绿（新增 `allSpec_includesOlderThanThisMonth`）；`188 / 2.82.0`；无 INTERNET 权限。

---

## v2.81.0 · 2026-11-27

**修复：分类管理滑到下面就点不动 · 字号从四档改回五档**

### 一、点击无反应（结构性修复）

用户反馈「分类管理往下滑，下面一部分分类无法添加、修改、删除，点击无反应」。排查到两个原因：

- **① 一行里塞了 4 个 44dp 点击区**
  - 一级分类行右侧原有 `＋ / ↑ / ↓ / ⋯` 四个点位，合计 164dp，再叠加行首图标与间距，一行内可点目标挤在一起；外层还有一层 `Row.clickable`（展开/收起）。手指偏一点就落到相邻按钮或整行上 —— 表现出来就是「点了没反应」。
  - 现在行内只留「⋯」，展开/收起改为点整行（末尾加上/下箭头指示）。`＋ 添加二级 / 上移 / 下移 / 编辑 / 隐藏 / 合并 / 删除` 全部收进操作面板。

- **② 行内用的是 `DropdownMenu`（Popup）**
  - 它不是画在页面里的，而是独立窗口，位置靠锚点矩形算；锚点处在 `verticalScroll` 容器中时，滚动后锚点坐标与菜单实际落点会错开，菜单飘到屏幕外就是「点了没反应」。
  - 现在换成页面级 `AppDialog`（走玻璃浮层，画在主窗口、位置固定居中），滚动到任何位置都不受影响。

- **③ 底部补系统导航栏内边距**：以前末尾只有 30dp，滚到底时最后一行正好压在手势条上，那一条系统会先吃掉触摸。

- 顺带：二级分类行整行可点（原来只能点名字那几个字），行高 44dp；「添加」按钮 38dp。

### 二、字号：四档 → 五档

v2.80.0 把字号一刀切到 4 档，暴露出新问题：**4 档里没有「小标题」这一层**。17sp 同时承担页面标题和区块标题，两个层级撞在一起，用户反馈「四个字号太少了，部分标题不明显」。

- **补回 `page` 档（22sp）**：顶栏标题、主页面标题、引导页大字走这一档，700 字重 + `Ink` + 负字距（≤4 字 `-0.3sp`，更长 `-0.6sp`）。
- **17sp 退回小标题**：卡片标题、区块标题、弹窗标题、列表分组头，600 字重。
- **空态标题**（`EmptyState`）从「14sp 灰字」改为「17sp + 600 + `Ink`」——它本来是标题，却长得像一句提示。
- **Material 样式映射**：`headlineLarge/Medium` 指向 `page`，其余不变，防止 Button / Dialog 冒出第六种字号。
- ⚠️ **`large` 别名故意不跟随 `page`**：键盘按键、小票金额、结算键盘等 9 处是按 17 排的版，回到 22 会把键盘撑变形。需要页面级大标题时显式用 `page`。

**规则从「4 档」改为「字号池 5 档、单页最多 4 档」**：首页用 金额/页面标题/正文/辅助，设置页用 页面标题/小标题/正文/辅助。规则已同步到 `PRD.md`（AC5–AC17、G1）与 `TypeScaleTest`。

---

## v2.80.1 · 2026-11-27（内部版，未外发，内容已并入 v2.81.0）

**修复：分类管理滑到下面就点不动**

用户反馈「分类管理往下滑，下面一部分分类无法添加、修改、删除，点击无反应」。排查到两个原因，都是结构性的：

- **① 一行里塞了 4 个 44dp 点击区**
  - 一级分类行右侧原有 `＋ / ↑ / ↓ / ⋯` 四个点位，合计 164dp，再叠加行首的图标与间距，一行内可点目标挤在一起；外层还有一层 `Row.clickable`（展开/收起）。手指偏一点就落到相邻按钮或整行上 —— 表现出来就是「点了没反应」。
  - 现在行内只留「⋯」，展开/收起改为点整行（末尾加了明确的上/下箭头指示）。`＋ 添加二级 / 上移 / 下移 / 编辑 / 隐藏 / 合并 / 删除` 全部收进操作面板。

- **② 行内用的是 `DropdownMenu`（Popup）**
  - 它不是画在页面里的，而是独立窗口，位置靠锚点矩形算；锚点处在 `verticalScroll` 容器中时，滚动后锚点坐标与菜单实际落点会错开，菜单飘到屏幕外就是「点了没反应」。
  - 现在换成页面级 `AppDialog`（走玻璃浮层，画在主窗口、位置固定居中），滚动到任何位置都不受影响。

- **③ 底部补系统导航栏内边距**：以前末尾只有 30dp，滚到底时最后一行正好压在手势条上，那一条系统会先吃掉触摸。

- 顺带：二级分类行整行可点（原来只能点名字那几个字），行高提到 44dp；「添加」按钮提到 38dp。

---

## v2.80.0 · 2026-11-26

**两套新外观 + 全站字号四档 + 拟态光影收敛**

上一版的三套 UI 预览暴露了同一个问题：字号有 9 档、硬编码 sp 50 多处、字重 6 档，
每一块都在抢注意力，读不出主次 —— 用户的原话是「什么都要强调导致什么都没强调」。
这一版把**字号收成四档**，并新增两套配色。

- **① 新增「黑白灰」主题（`ThemeColor.MONO`）**
  - 近无彩：`#1B2029` 墨 → `#5F6875` 中灰 → `#98A0AB` 浅灰，强调色就是深墨本身。
  - 卡片纯白 `#FFFFFF` + 细线 `#E8EAEE` + 极淡投影；底色冷灰 `#F6F7F9`。
  - 结余卡改**白底墨字**（不再是品牌色渐变 + 白字），焦点只落在金额数字上。

- **② 新增「莫兰迪」主题（`ThemeColor.MORANDI`）**
  - 米白暖灰底 `#F4F1EC` + 唯一灰绿强调 `#6B7F70`，所有色相都掺灰。
  - 深色版 `#20241F` 底 + `#9DB69F` 强调；图表 / 热力图一律用这个绿的明度阶梯。
  - 结余卡同样白底墨字。

- **③ 字号四档铁律（`ui/theme/Tokens.kt:TypeScale`）**
  - **标题 28sp**（金额大数字，每屏唯一焦点）/ **小标题 17sp**（页面标题、区块标题、弹窗标题）/
    **正文 14sp**（列表、说明、按钮）/ **辅助 11sp**（时间、标签、脚注）。
  - 旧档位 `sub / section / page / large / hero / amount` 保留为**兼容别名**，值全部收敛到四档，
    700+ 处调用点不必逐个改；新增 `TypeScaleTest` 挡住「再塞第五档」。
  - 57 处硬编码 `fontSize = N.sp` 全部替换为 token；另外清掉 6 处条件字号
    （`if (small) 13.sp else 18.sp`、气泡图 `宽度/字数` 算出的 8.5~13sp、`TextBadge` 的 `0.34×size`），
    气泡图标签改为「正文放不下退辅助档，再放不下截字」，不再产生中间字号。
  - `MaterialTheme.typography` 的 **15 个样式全部映射到四档**（之前只覆盖了 5 个，
    Button 的 labelLarge 14sp、Chip 的 labelMedium 12sp、Dialog 标题 headlineSmall 24sp 都在偷偷用第五档）。
  - `bodyLarge` 从 17sp 改为 14sp：不带 `fontSize` 的 `Text()` 一律按正文渲染。

- **④ 拟态（`ThemeColor.NEUMORPH`）光影收敛**
  - 强调色从雾蓝 `#6E8FD6` 换成蓝灰 `#5A6B82`；底色 `#EEF2F7` → `#EEF1F5`，墨色 `#2C3852` → `#212A36`。
  - `Neumorph.kt`：offset 4→3.5dp、spread 13→10dp，暗面 alpha 0.30→0.21、亮面 0.62→0.44；
    内凹渐变同步压淡。**只在卡片和主要按钮凸起**，列表与图标回归平面。
  - 深色版底色 `#262D3A` → `#222936`，内凹槽 `#212834` → `#1B212C`。

- **⑤ 其它主题（蓝 / 绿 / 黄 / 白）**
  - **颜色一律不动**，只跟随字号四档收敛。结余卡、主色、语义色全部保持原样。

- **⑥ 设置页**
  - 色点从 5 个增到 7 个（间距不变，命中区 40dp → 36dp，触摸目标下限）；
    「黑白灰」展示墨色点、「莫兰迪」展示灰绿点。

- **无障碍 / 对比度**
  - `ContrastTest` 新增 3 组断言：黑白灰、莫兰迪、拟态调色后，正文 ≥ 12:1、次要文字 ≥ 4.5:1、
    主按钮 ≥ 3:1、结余卡墨字 ≥ 7:1。莫兰迪浅色墨色因此从 `#333A35` 压到 `#272D28`（原值在米白底上只有 10.4:1）。

---

## v2.79.0 · 2026-11-23

**流水可改可删 + 基金分组**

上一版把子账户流水做出来了，但只能看不能改：金额记错了、日期选错了，只能删掉整只子账户重来。
这一版把流水当成账单对待 —— 能点开改、能删，而且改完账面自动对齐。同时补上基金分组。

- **① 流水可改（像改账单一样）**
  - 子账户详情页「流水」区块的任意一行都能点开，改**金额 / 净值 / 份额 / 市值 / 日期 / 备注**，
    按类型只显示有意义的那几项（加仓只填金额与净值，份额自己算；改净值只填净值与市值）。
  - 保存后 `Repository.updateHoldingLog` 先删掉这条流水生成的账单，按新数值重写，
    再从**建仓**开始 `replayHolding` 重放整只子账户 —— 份额 / 成本 / 市值全部重算，
    并回填每一条流水的 `unitsAfter` / `valueAfter` / `costAfter` / `gainCents` 快照。
  - 卖出那条改了到账金额，本金回流与落袋收益两笔账单会跟着重写，`costAfter` / `gainCents` 同步。
  - 「编辑持仓信息」如果动了金额，也会补一条「更新净值」流水（否则下次重放会把这次手改冲掉）。

- **② 流水可删**
  - 删一条流水会连带删掉它写的账单，再重放整只子账户。
  - **建仓那条不许删**：删了这只子账户就没有起点了；想清空请直接删子账户。

- **③ 基金分组**（新表 `holding_groups`，数据库 v35）
  - 和账户分类（`account_types`）同构：按账本一份、独立表、`sortOrder` 排序，
    能新建 / 改名 / 上下调序 / 删除。入口在理财账户页顶栏的文件夹图标。
  - `Holding.groupId` 指向分组，`0` = 未分组；持仓编辑面板里有一排分组胶囊（含「＋新建」）。
  - 账户页子账户按分组成段：组头显示「名字 3 只 · 2.8万」，点一下折叠；「未分组」永远排最后。
  - 删分组只把组内子账户的 `groupId` 置 0（`HoldingDao.clearGroup`），**不删持仓、不动金额**。
  - ⚠️ 分组纯展示：不参与余额、市值、盈亏任何计算。

- **④ 数据与兼容**
  - 数据库 v34 → v35：新表 `holding_groups` + `holding.groupId` + `holding_log.costOverride`。
  - `costOverride` 解决「成本是推还是写的」：成本正常由「建仓 + 加仓 − 卖出部分」推出，
    只有用户手动改过成本的那条流水才打标记，重放时用它覆盖 —— 否则改早期流水金额会被后来的
    净值快照把成本改回旧值。
  - 备份：`holding_groups` 补 RefRule（ledger）与表名映射「基金分组」；彻底删账本连带清。
  - 新增 `HoldingEditTest`（7 例：改加仓 / 改卖出 / 改净值 / 改建仓 / 金额为负 / 删加仓 / 建仓不可删 /
    连改带删自洽）、`HoldingGroupTest`（7 例）、`MigrationTest.migrate34To35`；单测 652 例全绿。

---

## v2.78.0 · 2026-11-23

**理财账户 = 一个账户页 + 若干子账户；每个子账户有自己的流水**

v2.77.0 把持仓动作做全了，但用户点进某只产品只看到数字在变，改完净值查不到痕迹；
账户页大字还是「余额」，买满之后显示 0，看着像钱丢了。这一版按用户的心智模型重做：
**投资理财账户就是一整个账户，里面的每只产品都是一个子账户。**

- **① 账户页大字改成总资产**
  - `总资产 = 现金 + 持仓市值`；现金 = 账户余额（初始 + 流水）。
  - 下面一行拆「现金 x · 市值 y」，三格保留持有收益 / 持仓数 / 市值更新时间。
  - 口径收在 `data/InvestLogic.kt`：`cashCents` / `totalCents` / `idleCashCents`。
  - 现金 > 0 时提示「账户里还有 ¥X 是现金，还没买成产品」；账户列表行标改成「N 只 · 闲钱 2.8万」。
  - 买入 / 定投是「现金 → 市值」，卖出是「市值 → 现金」，总资产只是换形态。

- **② 子账户流水**（新表 `holding_log`，数据库 v33）
  - 每只持仓详情页新增「流水」区块，按时间倒序，视觉照账单行：图标 + 类型 + 日期 · 净值 · 份额 + 右侧金额。
  - 七种动作全部留痕：建仓、更新净值、加仓、定投扣款、卖出、现金分红、红利再投。
  - 「更新净值」不动钱，右侧显示更新后的市值（灰色）；加仓 / 定投支出红、卖出 / 分红到账绿。
  - ⚠️ `holding_log` 是**流水不是账单**：不参与余额计算；动钱的那几笔同时写 `txn`，
    账单页照样能看到「投资买入 / 投资收益」。净值更新只写 log，避免账单里出现 ¥0.00。
  - 统一入口 `Repository.logHolding(...)`；删除持仓 / 删账户 / 删账本级联清理。

- **③ 卖出金额口径修正**
  - 旧实现只记「落袋差额 + 一笔互转」，导致卖出后总资产凭空少掉「成本」那一截。
  - 新口径拆两笔到账构成：**本金回流**（`soldCost`，`excludeFromStats`）+ **落袋差额**
    （赚 = 「投资收益」收入计入统计；亏 = 「投资亏损」支出不计统计），合计 = 到账金额。
  - `toAccountId` 传 `0` 或本账户 id = **留在本账户当现金**（默认），否则照旧互转到目标账户。
  - 卖出面板加了「钱去哪儿」两选，默认「留在本账户」。

- **④ 其他**
  - 删除持仓时连带清定投计划与流水（v2.77.0 只删了持仓，定投会成孤儿）。
  - 备份：`holding_log` 补 RefRule（ledger / account / holding）与表名映射。
  - 新增 `HoldingLogTest`（7 例）、`MigrationTest.migrate32To33`、卖出留账户用例。
  - 数据库 v32 → v33；单测 636 例全绿。

---

## v2.77.0 · 2026-11-23

**持仓的五个动作：加仓、定投、更新净值、分红、卖出**

v2.76.x 只能「改市值」，买了、卖了、分红都得自己在账单里绕一圈。这一版把一只持仓能做的事
做成完整一页，每个动作只问一件事，账由 App 记。

- **① 单只持仓详情**（`ui/HoldingDetailScreen.kt`，路由 `holding_detail`）
  - 大字是这只的市值，下面浮动盈亏 + 收益率（红涨绿跌）；三格是持有份额、当前净值、投入成本。
  - 主按钮「更新净值 / 市值」，下面两行「加仓 · 定投」「分红 · 卖出」。
  - 底部是所属账户、代码、品种、上次更新，以及删除入口（二次确认，说明余额不受影响）。
  - 有定投时多一张「定投」卡，显示每期金额、周期、下次扣款；点进去可改 / 暂停 / 终止。

- **② 加仓**（`Repository.addPosition`）
  - 一个事务两件事：写一笔「投资买入」支出（`excludeFromStats = true`）+ 持仓加份额成本。
  - `units += 金额 / 净值`、`costCents += 金额`、`valueCents += 金额`：按买入价计入市值，
    加仓本身不产生浮盈浮亏。
  - ⚠️ 这笔支出会**真的减少账户余额**（账实相符），但不进支出曲线、预算与报表。
  - **允许透支**默认开：不校验余额，扣完可以是负数，未分配额度同步变负。

- **③ 定投**（新表 `auto_invest`，数据库 v32）
  - 结构按主流 App 那套：每期金额 + 周期（每周 / 每两周 / 每月）+ 扣款日（周投选周一到周五，
    月投 1/5/10/15/20/25 号）+ 下次扣款自动算 + 允许透支开关。智能定投、A/C 类一概不做。
  - 扣款方式固定是**本账户的未分配款**（不跨账户、不绑卡）——这与「理财就是账户」的模型一致。
  - ⚠️ **首次扣款从下一个周期开始**：当天正好是扣款日也顺延，避免刚点开启就扣一笔。
  - 纯本地记账不常驻后台：App 启动时由 `Repository.runDueAutoInvest()` 补跑漏掉的期数
    （单次最多 24 期，超出直接跳到未来），和周期账单补记同一时机。
  - 关掉透支且余额不足时**跳过这一期但照常推进**到下次，不会卡死；持仓被删则计划自动停用。
  - 日期推算是纯函数（`data/AutoInvestLogic.kt`）：`firstDate` / `advance` / `label`，单独可测。

- **④ 分红与卖出**（v2.76.2 已落，本版正式发布）
  - 分红：现金 → 记「投资收益」收入、钱进余额、市值不动；再投 → 只加份额（`金额 / 净值`），
    不动钱与成本。
  - 卖出：落袋差额记收益（赚 = 「投资收益」收入计入统计；亏 = 「投资亏损」支出且
    `excludeFromStats`）+ 到账互转 + 持仓按 `到账 / 市值` 等比缩水，全卖即删行。
    余额净减「卖出部分的成本」，本金离场、浮盈才算落袋。

- **⑤ 数据与备份**
  - `AppDatabase` v32 + `MIGRATION_31_32`（只建表 + 两索引，老数据一条不动）。
  - 备份 `RefRule` 补 `auto_invest → ledger / holding`，`laterTables` 补「定投计划」。
  - `purgeAccount` / `purgeLedger` 连带清理定投计划。
  - 单测：`InvestAddTest`（加仓 / 透支 / 补跑 / 跳过 / 持仓删除）、`AutoInvestLogicTest`
    （日期推算 8 例）、`MigrationTest.migrate31To32`。

---

## v2.76.1 · 2026-11-23

**口径修正：余额只认账单，持仓只表示「这笔钱分配给了哪些产品」**

v2.76.0 把「账户余额 = 持仓市值合计」当成了唯一口径，实机一用就暴露两个问题：
旧账户点不进去（账单消失）、从别的账户转进来的钱在余额里不见了。这一版把两者拆开。

- **① 类型判定收紧**（`AccountType.isInvest`）
  - 原因：原来用 `contains("理财") / contains("投资")` 模糊匹配，用户手里那些自定义类型
    「理财」「理财-基金」（7.8w 在基金里）全被当成本功能账户 —— 点进去是空持仓页，
    逐月账单一条都看不到，用户看到的就是「我的账户没了、账单也显示不出来」。
  - 改法：只认类型名**完全等于** `投资理财`（`trim()` 后比较）。类型名是用户自己起的，
    不能拿来猜语义。旧账户因此自动回到普通账户视图，什么都不用做。
  - 兜底：持仓页顶栏加了「账单」图标，任何账户都能一键跳到逐月流水（`account_monthly`）。

- **② 余额不再被持仓覆盖**（删除 `Repository.applyHoldingValues` 与
  `balancesOf(accounts, txns, holdings)` 重载）
  - 原因：`combine(accounts, txns, holdings)` 会让理财账户的余额 = Σ 市值。从银行卡
    「理财买入」转 5w 进来，转账账单生成了、余额却只显示持仓市值 → 钱看起来丢了；
    老账户原来有余额的，也会被持仓抹平。
  - 改法：`balances` 回到 `combine(accounts, txns)`，**所有账户**（含理财）余额
    = 初始余额 + 流水净影响。转账、买入、赎回都照旧在账单里走。
  - 于是净资产也只跟着余额走：浮动盈亏天然不进余额、不进净资产（等价于用户要的
    「卖出那一刻才作数」），`countInNetWorth` 开关仍然有效。

- **③ 新增「未分配额度」**（`data/InvestLogic.kt`）
  - `已分配 = Σ 持仓市值`；`未分配 = 账户余额 − 已分配`。
  - 详情页顶部卡：大字是**账户余额**，下面一行 `已分配 ¥50,000 · 未分配 ¥28,000`；
    `未分配 > 0` 时出一条提示条「还有 ¥28,000 没分配…去分配」，点一下直接开添加面板。
  - 账户页列表：理财账户行的标记从「N 只持仓」改为优先显示「未分配 2.8万」。
  - `未分配 < 0`（市值涨过账户里的钱）不催分配，显示为「市值高于余额」，并说明那是浮盈。
  - **不做**减仓 / 加仓 / 分红 / 手续费等功能：卖出就是把钱转出去（转账或收入）+ 改持仓市值。

- **④ 余额重新可编辑**：账户编辑页的「改为实际余额」对理财账户解除禁用 ——
  余额是账户里实际的钱，跟持仓市值无关，两者互不覆盖。

- 单测：`HoldingTest` 重写（严格类型判定 + 旧自定义类型不被吞 + 转账到账 + 持仓不动余额 +
  未分配/提醒/分组口径），`testDebugUnitTest` 合计 603 例。

---


**投资理财账户（数据库 v30 → v31）**

理财本质上是账户，不是一个新模块。这一版把它做成账户类型里的第 6 类 `投资理财`，
入口就是账户页现成的分组列表，详情按账户类型分叉（普通账户仍走逐月流水）。

- **账户类型**：`AccountType.INVEST = "投资理财"`，追加在 `presets` 末尾（不抢分组位置）；
  判断用包含匹配（`理财` / `投资`），用户改名也认。老库迁移给每个账本补一条 `sortOrder = 99`，
  已有同名类型的账本跳过，不会多出重复分组。
- **持仓表 `holding`（v31）**：`accountId / ledgerId / name / code / kind / units / costCents /
  netValue / valueCents / note / sortOrder / updatedAt / createdAt`，索引在 `accountId`、`ledgerId`。
- **唯一口径：账户余额 = Σ 该账户持仓的 `valueCents`**（`Repository.applyHoldingValues`，
  `balancesOf(accounts, txns, holdings)` 重载）。只有投资理财账户、且真的有持仓时才覆盖；
  空持仓退回归属算法（初始 + 流水），其它类型即使有脏持仓行也不动。
  于是「改市值 = 改余额 = 改净资产」，**不需要写任何调整流水**。
- **浮亏浮盈与净资产**：账户的 `countInNetWorth` 开关（N20 已有）直接用来表达用户要的
  「不计入净资产，卖出那一刻才作数」。关掉后市值照常记、页面照常看，只是净资产不算它。
- **净资产不被统计污染**：统计口径仍只看 `txn`，持仓市值不进收支、不进预算、不进报表。
- **账户页**：往来款卡下线（借贷已有账户分组、应收应付已有首页模块）；投资理财账户行补「N 只持仓」标记；
  分组顺序照旧由 `account_types.sortOrder` 与账户排序决定，空分组自动隐藏（原有逻辑）。
- **详情页分叉**：`Routes.INVEST_ACCOUNT` → `InvestAccountScreen`
  （总市值 / 浮动盈亏 / 收益率 / 成本 / 持仓列表 / 添加与编辑面板 / 删除确认）；
  `AppRoot` 在 `onOpenAccount` 里按 `AccountType.isInvest(acc.type)` 选路由。
- **账户编辑**：投资理财账户的「设置账户余额」输入框禁用，改为提示「余额 = 持仓市值合计」。
- **备份**：`BackupManager` 的 `RefRule` 与 `laterTables` 补 `holding`（缺表时恢复会明确提示）。
- **清理**：彻底删除账户 / 账本时连带删持仓（`purgeAccount`、`purgeLedger`）。
- 单测 +9：`HoldingTest`（类型判定 / 余额覆盖 / 空持仓回落 / 脏数据隔离 / 零市值 / 盈亏与收益率）
  与 `MigrationTest.migrate30To31`（建表可写、类型只补一次）。合计 601 例。

---

## v2.75.1 · 2026-11-23

**三处修复：拟态净资产卡可读性、环比恒空、累计曲线台阶感**

- **① 拟态主题下账户页净资产卡看不清**（`ui/AccountsScreen.kt`）
  - 原因：这张卡的文字色是**写死的 `Color.White`**（`净资产` / 金额 / 总资产 / 总负债 / 图标 / 分隔线），
    而 `v2.75.0` 给新拟态把 `hero` 改成了「同底色浅渐变」，白字压浅底 = 隐形。
    首页结余卡当时已改用 `OnHero`，账户页这张漏了 —— 同一个语义色在两处写法不一致。
  - 改法：全部换成 `OnHero`（拟态/明黄 → 墨色，其余主题仍是白），分隔线浓度按主题取 0.26 / 0.14；
    拟态下再补一层 `neuRaised(Radius.pill)`，否则同色系卡面会糊进底色、边界看不出来。
  - 教训：**凡是压在 `HeroGradient` 上的前景色只能读 `OnHero`**，不要再写 `Color.White`。

- **② 总览 → 趋势 → 环比恒显示「上月同期无数据」**（`vm/StatsBundle.kt`）
  - 原因：`prevSameExpense/prevSameIncome` 是从 `counted` 里切「上月同期」区间的，
    而 `counted` 已经被裁成**本期**（`inRange.filter`）→ 与上月区间的交集恒为空 → 永远算不出环比。
    上一期（`prevExpenseCents`）用的是 `list`，所以只有「同期」这一路是坏的。
  - 改法：改从 `list`（`fetchRange` 已含上一期）里切，并单独过一遍 `countsInStats`；
    顺手补上与 `prevIncome` 一致的退款计入收入口径（`caliber.refundAsIncome`）。
  - 测试：`StatsBundleTest` 新增「环比 上月同期能查到数据」（今天 11-15 → 上月同期 10/1~10/15 圈住 10/12 那笔 6000）。

- **③ 本月累计两条线「不够缓和」**（`ui/components/Charts.kt`）
  - 原因：累计序列天生是「一段平台 + 一次跳升」，原来用 `lineTo` 直连，跳点就是两个直角，
    看起来像台阶而不是曲线。
  - 改法：新增 `monotonePath()`（Fritsch–Carlson 单调三次插值）替换两条线的直线连接。
    **不能用趋势图那套 Catmull-Rom** —— 它会在拐点过冲，累计值往回弯是错的；
    F-C 对每段斜率做限制（`a²+b² > 9` 时按比例收回），平台保持平、跳升自然圆顺、绝不回落。
    预算超支那段加粗描红改用同一条平滑路径 + `clipRect` 裁后半段，避免与曲线错开。
  - 说明：曲线只在「跳升那一天的相邻两段」里做圆顺，不会把单日大额摊成假的缓坡，读数是准的。

---

## v2.75 · 2026-11-23

**新拟态（Neumorphism）主题（`ThemeColor.NEUMORPH` / `ui/theme/Neumorph.kt`）**

- **入口**：设置 → 外观 → 主题色，第五个色点。走的是既有 `theme_color` 通道（存枚举序数），
  `NEUMORPH` **追加在枚举末尾**，老用户的 0~3 不会位移。
- **色板**（`Theme.kt` 的 `neumorphColors`）：和另外四套的本质差别是 `bg == card`，
  卡片不靠白底分离，层级交给光影。配套把 `line` 压到 `#E4EAF2`、`field` 压深到 `#E7ECF4`（承担内凹槽）、
  `hero` 从品牌深渐变改为同底色浅渐变 —— 因此 `onHero` **必须**同时换成墨色，否则白字压浅底不可读。
  深色版是炭灰底（`#262D3A`），亮边浓度降到浅色的 1/6。
- **为什么不用 `Modifier.shadow`**：elevation 阴影只支持「一个方向 + 一种颜色」（光从正上方来），
  做不出新拟态要的「右下暗、左上亮」。用它只能得到普通投影，和另外四套没有区别。
- **为什么不用 `Paint.setShadowLayer`**：硬件加速下它对 `drawRoundRect` 的支持看 API 等级
  （28 以下直接忽略）。一旦被忽略，卡片没有阴影、颜色又和底色一样，整页会糊成一片 ——
  属于「静默失败」，只能实机才发现，不可接受。
- **实际做法**（`Neumorph.kt`）：画 10 层尺寸递增、位置按比例外扩的圆角矩形，每层 alpha 很小
  （暗 0.030 / 亮 0.062）。重叠区按 `1-(1-a)^n` 累积，中心浓、边缘淡，偏移逐层累加于是右下比左上浓。
  纯几何绘制，任何 API / ROM 都不会打折。每张卡 2×10 次 `drawRoundRect`，硬件加速的基础图元，实测不掉帧。
- **内凹**（`Modifier.neuSunken`）：两条对角 `linearGradient`（左上暗、右下亮）+ 先 `clip` 到圆角，
  用在分段条槽、键盘底。
- **落地范围**：
  - `CardBox`（全站 22 处卡片）→ `neuRaised`，同时去掉 elevation 阴影；
  - `GlassSegBar` → 新拟态下**跳过 `barGlass`**，槽改 `neuSunken(FieldBg)`，珠子填 `#F6F9FC`
    （玻璃白膜压在同色底上只剩一层灰，珠子会直接消失）；
  - `KeyButton`（记一笔键盘）→ 键底从 `CardWhite` 换成 `#F6F9FC` + `neuRaised`，否则键整体消失；
  - `HomeModuleStrip` 的 `CardFace` → 卡面从六套彩色渐变改为同底色，文字从白改墨色，
    识别色只留在进度条与 BETA 徽标（彩色渐变在这一套材质里很突兀）；
  - `AppRoot`：新拟态下**强制关闭卡片玻璃**（`LocalGlassCard` 与 `!IsNeumorph` 取与），
    底栏玻璃不受影响 —— 它是悬浮胶囊，本身就有凸起语义。
- **未做**：输入框只换了颜色（`FieldBg`），没有逐个套 `neuSunken`；`Surface` 直用 `CardWhite`
  的 86 处容器保持平面块。后续要更彻底，从这两处入手。

---

## v2.74.1 · 2026-11-19

**预算超支提醒不再读整本账（`data/BudgetReminder.kt`）**

- **问题**：`overspentOf` 每次保存支出都会被调用（`AppViewModelTxn.writeTxn` 的尾部），原来第一行就是
  `db.txnDao().byLedger(ledgerId)` —— 把当前账本**全部**账单读进内存再 filter。账攒到几千笔，每记一笔账都在尾巴上挂一次全表扫描。
- **改法**（两路，都只碰需要的行）：
  1. **月度预算** → `TxnDao.budgetUsedCentsBetween()`，一句 `SUM` 只回一个数字。
     SQL 提到文件级常量 `SQL_BUDGET_USED`，与首页 / 预算页的 `observeBudgetUsedCents` **共用同一句**，避免两套口径漂移
     （`observeBudgetUsedCents` 的 SQL 原来直接内联在注解里，现在两处引用同一个常量）。
  2. **自定义预算** → 每条预算的区间由 `BudgetPeriod.rangeOf(budget, today)` 现算（每月 / 每周 / 每年 / 任意跨度各不相同），
     取所有**启用项区间的并集**做一次 `byLedgerBetween(ledgerId, minStart, maxEnd)`。
     匹配条件仍走 `Repository.budgetUsedCents` —— 分类（含二级）、账户、关键词、口径、排除账户的判定**只有那一份**，不另写 SQL。
- **顺手修的口径偏差**：旧实现的月度 `used` 只用了 `countsInBudget`，**漏了 `inStatsAccountScope`**（函数注释写着要排除「不计入净资产」账户）。
  于是同一笔账，提醒可能比预算页更早判超支。现在两边是同一句 SQL。
- **两处短路**：
  - `monthBudget <= 0 && 没有启用的自定义预算` → 直接返回，连 `SUM` 都不跑（没设预算的用户占多数）。
  - `shouldCompute(context)`：80% 与 100% 两档**各自每月只发一次**，两档都发过的月份直接跳过整个计算（`writeTxn` 里前置判断）。
- **测试**：新增 `BudgetReminderTest`（Robolectric + in-memory Room）2 例 ——
  一批贴边界的账单（二级分类、跨月不循环预算、不计入预算、排除账户、去年的旧账、已暂停预算）
  与「读全表 + Repository 口径」的参考实现对拍，月份已用与超支名单逐项相等。
- **仍未下沉**：`AppViewModel.budgetProgress` 仍用全表 `txns` Flow 算每条自定义预算的进度（预算页实时显示，需随账变重算）。
  那是一份已存在的全表 Flow，不额外产生读取，只影响重算成本；要下沉得给 `Budget` 加一条带条件的聚合 SQL，另开一版。

---

## v2.74 · 2026-11-19

**无障碍收口（触摸目标 / 图表语义 / 大字号兜底）**

- **触摸目标**：把点按区域小于 36dp 的图标按钮逐个撑大，**视觉尺寸一律不变**，只加外围透明命中区。
  | 位置 | 原来 | 现在 |
  |---|---|---|
  | `IconAction`（41 处，顶栏 / 卡片右上） | 38dp | 44dp |
  | `OverviewScreen` 区间条 + 左右翻页箭头 | 32 / 26dp | 36 / 36dp |
  | `OverviewScreen.ChartIcon`（环形 / 气泡 / 表格切换） | 30dp | 36dp |
  | `SavingScreen` 完成勾 | 20dp | 36dp |
  | `SearchScreen` 删已存搜索 | 26dp | 36dp |
  | `SettingsScreen` 主题色圆点（4 个） | 26dp | 40dp |
  | `AccountEditScreen` 卡面调色盘 / 自定义取色 | 28dp | 36dp |
  | `GravityBubbleChart` 形态切换 | 28dp | 40dp |
  | `TextInputSheet` 齿轮 | 30dp | 40dp |
  - 48dp 是 Android 的规范值，但顶栏一排放三颗、总览区间条要和 32dp 的玻璃条同高，硬撑到 48 会把标题压窄 / 破坏层级。
    这些位置取容器能接受的上限（36~44），并给所有点击补 `onClickLabel`（读屏念动作名）。
  - `SavingScreen` / `SearchScreen` 的图标原来是「`Icon` 上挂 `clickable` + `padding`」，改为外层 `Box` 撑尺寸、内层图标按原尺寸居中。
- **图表语义**（`ui/components/GravityBubbleChart.kt` / `HeatmapChart.kt`）
  - 两处自绘区域原来没有任何 semantics，读屏走过去是空白。各挂一句总览：气泡「共 N 项 + 前三名及金额」、热力图「X 天有记录，共 N 笔，合计 ¥Y」。
  - 气泡图**不做** `mergeDescendants` —— 合并会把每颗球的点击并成一个节点，就没法单独点了。
- **大字号兜底**（`ui/theme/Theme.kt`）
  - `MaxAppFontScale = 1.35f`：`BookkeepingTheme` 里统一钳 `LocalDensity.fontScale` 上限。系统字体开 2.0× 时全站封在 1.35×（sp 只在组合期换算，dp 尺寸 / 间距 / 点击区完全不变）。
  - `MaxBarFontScale = 1.12f` + `ClampedFontScale { }`：给**高度写死**的容器再压一档 —— 底栏（50~56dp）、`GlassSegBar`（32~44dp）里的文字。这些容器没有跟随内容长高的余地，只能限制字号。
  - 没有把固定高度改成 `heightIn`：底栏珠子、分段条珠子、键盘格都靠固定高度算几何，改成自适应要重写三处测量，收益不如限制字号。

**这一版没做**：全站 `selectable` 语义（用户决定不修）。`GlassSegBar`、底栏 Tab、各类 chips 仍只有 `clickable`，读屏听不出「当前选的是哪个」。

---

## v2.73 · 2026-11-19

**小组件改一轮（跨天刷新 / 查询下沉 / 2×2 新形态 / 材质）+ 记一笔上次值记忆 + 技术债**

- **跨天刷新**（`widget/WidgetScheduler.kt` 新增）
  - `updatePeriodMillis` 的系统下限是 30 分钟且时刻随机，过了 0 点桌面会挂着昨天的「今日支出」。
    新增 `WidgetMidnightReceiver` + 每日 0:05 的 `setAndAllowWhileIdle`（**不需要** `SCHEDULE_EXACT_ALARM`）。
    同时接 `DATE_CHANGED` / `TIME_SET` / `TIMEZONE_CHANGED`，手动改时间与跨时区也能立刻纠正。
  - `nextTickAt(now, zone)` 用 `LocalDate.plusDays(1)` 而不是 +86400000（夏令时不跑偏）；相等时排明天，
    否则闹钟立刻触发形成刷新死循环。`WidgetSchedulerTest` 6 例钉住这几条。
  - 排闹钟的位置：`BookkeepingApp` 后台初始化（重启后重排）+ `BaseSnapshotWidget.onUpdate`（组件刚被添加）。
- **查询下沉**（`data/Daos.kt`）
  - 新增 `TxnDao.byLedgerBetween(ledgerId, start, end)`（suspend 版，原来只有 Flow 版）。
    `WidgetData.load` / `BudgetData.load` 从「`byLedger()` 拉全表再内存 filter」改成只取今日 / 本月。
  - 新增 `TxnDao.expenseCategoryUsage(ledgerId)` → `CategoryUseCount`（`GROUP BY categoryId`），
    `TemplateData.load` 的频次统计不再把整本账读进内存。二级归一级的换算仍在 Kotlin 侧。
- **刷新去抖**（`vm/AppViewModel.kt`）：`txns.collect` 每次变化原来连发 4 个 AppWidget 更新广播，
  连续记账会重复跑 N 遍三组查询。改成 300ms 去抖（`widgetRefreshJob` 取消重排）。
- **新形态 2×2**：`WidgetsSquare.kt` + `layout/widget_square.xml` + `xml/widget_square_info.xml`
  （110dp × 110dp，`resizeMode=none`）。上半今日支出大字 + 收入/笔数，下半本月预算进度条。
  三个点击区：金额 → 本月明细、预算区 → 总览（未设预算则去设置）、空白 → 首页。
  `WidgetRefresh` 的列表加了一个。
- **材质与排版**（`drawable/widget_bg.xml` / `values(-night)/colors.xml` / 4 个布局）
  - 底改 `layer-list`：94% 不透明底 + 顶部 34dp 由白 10% 淡出的高光 + 8% 描边（原来 `#EDF1F8` 实色线）。
    **桌面做不出 App 里那种真玻璃**：RemoteViews 拿不到宿主 backdrop、也不支持 `RenderEffect` 模糊，
    换 Glance 也一样（后端仍是 RemoteViews），所以只做仿制路径。
  - 字号收成两档：金额 17 → 18sp，辅助文字 9.5 / 10.5 / 10 → 统一 11sp。
  - 五个组件加了 `android:label`（本轮新增 `strings_widgets.xml` 里的 name），
    之前在选择器里全叫「Lumo」。
- **记一笔上次值记忆**（`vm/AppViewModelSettings.kt` / `ui/AddEntrySheet.kt` / `vm/AppViewModelTxn.kt`）
  - `lastEntryAccountId()` / `lastEntryCategoryId(ledgerId, type)` / `rememberEntryDefaults(txn)`。
    分类按「账本 + 收支类型」分开存，收入与支出不串。`writeTxn` 里只在 `isNew` 时刷新。
  - 账户：初始化兜底值（三种外部指定都没有时）。选了分类后仍会被既有的「分类 → 账户」搭配覆盖，那是更精确的一层。
  - 分类：`LaunchedEffect(categories, type, ledgerId)`，三种情况不动 —— 编辑已有账单、被外部指定
    （一句话 / 模板 / 小组件）、用户已自己点过（`catTouched`）。记忆的分类被删则清空，不会停在上一类型的分类上。
- **技术债**
  - 删掉 `components.SegSmall`（v2.72 起零调用）与 `BudgetEditSheet` 的残留 import。
  - 空态 4 处手写改 `InlineEmpty`：账单列表筛选无结果、明细预览面板、热力图无数据、
    总览气泡区。**有表头的表格空态保持一行字**（表格形态与 Excel 一致，塞 34dp 徽标反而怪）。
  - `CustomBudgetOverview` 与预算中心经核查都用 `CardBox`、内部无玻璃控件，不存在 `slot` 缺失；
    全站 `GlassSegBar` 白卡调用点已全部带 `slot = FieldBg`（`RecurringScreen` 早已带上）。
- **测试**：`WidgetSchedulerTest` 6 例。

---

## v2.72 · 2026-11-18

**待报销标记 + 报销进导出/备份 + 六处旧分段条收口（DB v29 → v30）**

- **数据**（`data/Entities.kt` / `AppDatabase.kt` / `Daos.kt`）
  - `txn.reimburseMarked`（Boolean，默认 false）。`MIGRATION_29_30` 纯增量一条 ALTER。
    **不要把 `reimbursedCents > 0` 反推成已标记** —— 结果与意图语义相反，升级后所有历史报过的账
    会挤进待报销列表。`MigrationTest.migrate29To30_*` 钉住「老账单恒 0 + 已报金额不被迁移动」。
  - `TxnDao.setReimburseMarked(id, marked)`：只改这一列，不重写整行。
- **记一笔**（`ui/AddEntrySheet.kt`）：属性胶囊行里商家后面加一颗「无报销 / 待报销」，只有支出显示。
  状态 `reimburseMarked` 编辑时从 `request.editing` 回显，落库时 `type == EXPENSE && reimburseMarked`。
- **报销中心**（`ui/ReimburseScreen.kt`）
  - 待报销分两组：`markedPending`（带绿标「待报销」）在前、`otherPending` 在后，组标题只在组非空时出现。
    抽出 `PendingCard` 让两组共用，`PendingTxnRow` 加 `marked` 参数。
  - 事务联动：`createReimbursement` 逐条 `setReimburseMarked(false)`；
    `deleteReimbursement` 逐条 `setReimburseMarked(true)`（撤销 = 还没报成）。
- **导出 / 导入 / 备份**
  - CSV / Excel 末尾追加第 19 列「报销状态」，文案 `CsvManager.reimburseText`：
    `待报销` / `已报 ¥x` / `待报销（已报 ¥x）` / 空。`buildTemplate` 示例行补到 19 列。
  - 导入只认 `contains("待报销")`，**不导入已报金额**；只有支出能带标记。
  - 备份按列动态枚举，新列自动带上（`reimburse` / `reimburse_item` 自 v2.69 已在清单里）。
- **修 v2.69 的隐性重复报销**（`data/Repository.kt`）：`updateTxn` 前先读库里那行，
  面板带来的 `reimbursedCents == 0` 而库里有值时保留库里的值。以前编辑一笔已报一半的账会把它清零。
- **六处旧分段条统一为 `GlassSegBar`**：账单列表筛选、傻瓜模式顶部支出/收入、攒钱计划统计时段、
  周期记账频率、预算编辑（节奏 + 收支口径）、账户编辑（卡面 + 纹理）、日历热力图金额/笔数。
  白卡 / 白面板里的都传 `slot = FieldBg`。
- **测试**：`MigrationTest` +1（29→30），`CsvRoundTripTest` +1（报销状态三种写法 + 老文件映射）。
  583 例 0 失败。CSV/Excel 列数断言 18 → 19。

---

## v2.71 · 2026-11-18

**分段切换继续收口：记一笔 / 钱包详情 / 总览两处切换条全部换成底栏材质（数据库不动）**

- **`GlassSegBar` 加 `slot`**（`ui/components/GlassSegBar.kt` / `BarGlass.kt`）
  - 白卡、白色弹窗里玻璃白膜（0.58）会把背景一起刷白，整条和卡片差不到 4 个色阶 —— 读成「什么都没有」。
    传 `slot = FieldBg` 后先铺一层浅色槽，并把仿制路径的白膜压到 0.30（`barGlass(fallbackAlpha = …)`），
    槽的灰透出来，描边与跟手光斑保留。
  - 槽画在 `graphicsLayer` **之后**：和玻璃一起被惯性拉伸缩放，不会出现「珠子在动、槽不动」。
- **选中珠可辨识度**：加 0.6dp 细边（浅色黑 5% / 深色白 10%）+ 内缩 1dp 软影（只在浅色主题）。
  页面内没有可采样的 backdrop，珠子只能靠边和影表达「浮起来」；底栏那颗靠的是真折射。
- **替换范围**
  - `ui/AddEntrySheet.kt`：顶部「支出 / 收入 / 互转 / 借贷」原来是文字 + 3dp 下划线，切换是瞬间跳变；
    现在 38dp 玻璃条 + 珠子滑行（`slot = FieldBg`）。
  - `ui/AccountMonthlyScreen.kt` 的 `AccountFilterBar`：原来是 `FieldBg` 槽 + `CardWhite` 色块的手写 Row，
    整条换成 36dp `GlassSegBar`。
  - `ui/OverviewPanes.kt`（总览 · 资金去向）：支出/收入（148dp）+ 大类/小类（weight）32dp 玻璃条。
  - `ui/OverviewTabs.kt`（总览 · 类别 · 资金来源分布）：支出/收入 + 大类/明细，同上；
    `SegSmall` 的 import 换掉，两条中间补 8dp 间距（原来靠 fillMaxWidth 顶满）。

---

## v2.70 · 2026-11-18

**报销页不再卡 + 时间段可自选 + 分段切换统一成底栏手感（数据库不动）**

- **卡顿根因**（`ui/ReimburseScreen.kt`）
  - 「待报销」以前是**一个 `item {}` + `forEach`**：LazyColumn 只对 `items()` 生效，
    同一个 item 里的几百行会在首次组合时一次画完 —— 进页面直接卡住。
    现在逐行 `items(pending, key = { it.first.id })`，滑到哪组合到哪。
  - 行样式改**一行一张卡**（`padding(horizontal = 14.dp, bottom = 5.dp)`），与账单列表同构；
    原来「一张大卡装所有行」的写法天生和懒加载冲突。
  - 底部合计 `draft.sumOf { id -> txns.firstOrNull { ... } }`（每帧 O(draft × txns)）→ 预建 `txnById`。

- **时间段**（v2.69 只有 本月/上月/近三月/全部）
  - 加「**自选**」：起止两个日期，`android.app.DatePickerDialog`，口径 `[from, to)` ——
    上界取**结束日次日 0 点**，否则「11-01 至 11-18」会把 18 号整天切掉。
    两头取 `min/max`：用户可能先点后面的日期。
  - 「报销记录」也吃同一条时间段（按**报销日期**筛，不是原账单日期）；汇总卡仍是全量口径。
  - `rangeBounds` 提成 `internal` + `ReimburseRangeTest` 7 例（本月/上月/近三月/全部/跨日/单日/反序）。

- **`GlassSegBar`**（新，`ui/components/GlassSegBar.kt`）—— 把底栏的手感抽成通用分段条
  - 选中珠：`Animatable` 管位置；拖动时**直接写实时位置**（零延迟跟手），松手 `spring(ζ=0.78)`
    吸附，点击走 `tween(260)`；拖动中珠子 `scaleX = 1.03`。
  - 惯性拉伸：横向速度 0.7/0.3 低通 → `barStretchAxes`（X 除法、Y 乘法，幅度 3:1）→
    `graphicsLayer` 缩放整条，原点取**中心**（底栏取底边，因为它贴着屏幕下沿）。
  - 材质：`barGlass(height, CircleShape, pointer = touch)` —— 和顶栏/底栏同一族令牌，
    跟手高光直接用 `rememberInteractiveGlass`。
  - 手势只接管 `|dx| > |dy| × 1.2` 的横向位移，其余交给列表滚动 —— 否则报销页、
    应收应付这类放在 `LazyColumn` 里的条会把上下滑吃掉。
  - 珠子是浅色玻璃片（白 92% + 6% 品牌色 + 上亮下暗），**不采 backdrop**：页面内控件采样自己所在
    图层会让 RenderThread 递归崩（v2.22 的教训）。

- **替换范围**：`components.SegTabs`（报销 / 应收应付 / 周期 / 分类 / 全额-部分）、
  总览六页签（原 `ui.SegTabs`，已删）、报销时间段那排小胶囊。
  两处旧实现保留签名，内部全部委托 `GlassSegBar`。

---

## v2.69 · 2026-11-18

**报销管理：多选账单一起报，到账记一笔收入（DB v28 → v29）**

- **数据**（`data/Entities.kt` / `data/AppDatabase.kt` / `data/Daos.kt`）
  - 新表 `reimburse`（报销单）与 `reimburse_item`（成员明细：这条报了多少 + 加入时的额度快照）。
  - `txn` 加 `reimbursedCents`（累计已报）。`MIGRATION_28_29` 纯增量：建两表 + 三索引 + 一列。
  - 「报销款」收入分类**懒创建**（`Repository.ensureReimburseCategory`），不写进迁移与 `Seed`：
    从不报销的人不该平白多一个分类。
  - 备份：`reimburse` / `reimburse_item` 进 `laterTables` + `RefRule`；顺手补上 v2.64 漏登记的 `saving_plan`。
    `purgeLedger` 也补了攒钱计划与报销单的级联清理。

- **口径**（`Repository.reimburseableCents`，唯一入口）
  - `可报额度 = effectiveCents − reimbursedCents`，下限 0，只有支出算。
    记一笔里填过的「报销 / 退款」已在 `effectiveCents` 里扣掉，所以**不会重复报销**。
  - **原支出不动**：不写 `refundCents`、不改金额、不动统计。到账靠一笔收入表达（支出 100 + 收入 80 = 净支出 20）。
    这是整个设计的地基 —— 一旦回写原账单，撤销、编辑、历史口径三处都要跟着打补丁。
  - 部分报销后剩余额度继续留在列表，`reimbursedCents` 逐次累加。

- **事务**（`Repository.createReimbursement` / `deleteReimbursement`）
  - 创建：校验并封顶额度 → 写收入流水 → 写报销单 → 写明细 → 逐条累加已报，全程一个 `withTransaction`。
    入参金额是界面算好的，这里再 coerce 一次 —— 账单在确认页停留期间被改过金额也不会报超。
  - 撤销：删明细 + 删单 + 回滚已报 + **硬删**那笔收入（`purgeById`）。自动生成的流水进回收站只会让人困惑。

- **分摊**（`data/ReimburseLogic.kt`，纯函数 + 10 例单测）
  - `allocate(total, rooms)`：按额度比例向下取整，余数按「余量最大」逐分补齐，余量相同按原序 → 结果确定；
    总额超过额度之和时封顶到额度之和，**绝不超额**。比例取整的余数恒小于条数，循环最多 n−1 次。

- **界面**
  - `ui/ReimburseScreen.kt`：汇总卡（本月 / 累计 / 单数）+ 分段（待报销 / 报销记录）+ 时间 chips
    （本月 / 上月 / 近三月 / 全部）+ 搜索（备注 / 商家 / 对方 / 分类 / 账户 / 金额，空格分词全命中）+
    勾选 + 吸底「已选 N 笔 · ¥X」。报过一部分的行副标带「已报 ¥x」。明细弹窗可点进原账单、可撤销。
  - `ui/ReimburseConfirmScreen.kt`：全额 / 部分两个分段；部分模式逐条改金额（默认满额）+ 顶部分摊输入；
    事由、到账账户（`AccountPickerDialog`，默认取原账户）、到账日期；吸底确认条。
  - 草稿 `_reimburseDraft` 存 VM（跨页传参），进中心页只清一次（`rememberSaveable clearedOnce`），
    从确认页返回不会丢勾选；提交成功后 `_reimburseDone` 让中心页自动落到「报销记录」。
  - 首页报销卡从 Beta 占位转正（本月已报 + 单数）；设置 → 预算与攒钱 → 报销管理。

---

## v2.68 · 2026-11-18

**预算卡恢复卡内翻页（点按）+ 首页模块可折叠 + 排序改面板**

- **预算卡内嵌翻页**（`ui/HomeModuleStrip.kt` / `ui/HomeScreen.kt`）
  - 页序：本月总额 → 每个启用且未结束的分类预算 → 每个时段预算，**全翻不合并**。每页自带
    `progress/over`，翻页时卡面按「够用 / 快超 / 超了」换色（旧半宽卡就是这个行为）。
  - **手势只给外层**：`HorizontalPager(userScrollEnabled = false)`。同轴向嵌套必然抢手势，
    而 Compose 是子节点先吃 —— v2.61~v2.66 的「想滑下一张卡、结果只翻了预算页」就是这么来的。
    翻页只认卡右上角 `‹ 1/4 ›` 点按控件，翻页动画仍走 `animateScrollToPage`。
  - 当前页提到 `HomeScreen` 用 `rememberSaveable` 存：`LazyRow` 会销毁滑出屏幕的 item，
    pager 自己记的话滑回来会跳回第 1 页；页数变少时 `coerceIn` 夹回 `lastIndex`。
  - 标题行右侧预留 70dp 给页码，长分类名省略号收尾，不压到 `‹ ›` 底下。
  - 没有预算时仍是那张「未设置」浅卡，不进翻页（`pages = null`）。

- **模块带折叠**（`vm/AppViewModelHome.kt` 的 `setHomeModulesOpen`）
  - 状态 `_homeModulesOpen` 单一真相 + `home_modules_open`，默认展开；**不在这里 remember**
    （v2.66 账户折叠就是 remember + prefs 两份写坏的）。
  - 点标题行折叠，折叠态留一行 42dp 摘要：模块色点（按用户顺序）+ 排第一那张的名字与数字 + 向下箭头。
  - `animateContentSize(motion.expand())` 挂在**常驻的 Column** 上，写在 `if` 里会直接跳变。

- **排序改面板**（新 `ui/HomeModuleSheet.kt`，替代长按拖动）
  - 卡片只有 160dp 宽，长按后还要精确横移、与外层滚动抢手势；一屏两张，排第 5 的模块得先滑过去才拖得到。
  - 改成竖排列表 + 上下箭头（同「账户类型管理」）：行高 52dp、`IconAction` 38dp 热区，一屏看全六项。
  - ⚠️ 面板只列「功能开着」的模块，但持久化 order 里还躺着关掉功能的 id。
    `nudgeHomeModule(id, delta, among)` 朝方向找**第一个也在面板里**的项再换，否则
    `[arap, budget, saving]` 里 budget 上移只是和看不见的 arap 换位，面板看毫无变化。`canNudge` 同理（2 例单测）。

---

## v2.67 · 2026-11-18

**首页六模块合并成一条横滑带（可排序 / 可隐藏）+ 顶栏与状态栏连成一块**

- **顶栏接缝：这次不是调参数，是把「交界」去掉**（`ui/AppRoot.kt` / `ui/components/Common.kt` / `ui/components/BarGlass.kt` / `ui/components/GlassPage.kt`）
  - 根因：`Scaffold` 默认吃 `systemBars` 顶部内边距，页面从状态栏下沿（32dp）才起笔 ——
    那 32dp 是纯底色，顶栏那一段是「模糊 + 雾」。两块即使同色值，模糊与透明度的差别也会在
    32dp 那一行留一条线。v2.66 一直在调雾的浓度和上沿渐入，方向就错了：**只要那里存在一个交界，
    就永远能调出一条线**（用户连着三版反馈「依旧没解决」）。
  - 现在 `contentWindowInsets = WindowInsets.systemBars.only(WindowInsetsSides.Bottom)`：
    页面从屏幕第一行开始画，状态栏区域也由页面自己绘制。`TopBar` / `BackTopBar` 内部
    读 `WindowInsets.statusBars` 自己让出高度，**雾与模糊从 y=0 一铺到底**；标题行只是往下挪。
  - `TopChromeRamp` 置 0：模糊层顶边被屏幕裁掉后，渐入反而会在材质内部造出「越往下越糊」的分界。
  - `chromeHeight` 的初始值改成 `statusTop + 76`（原来写死 76），否则第一帧内容会少让 32dp、再被 `onSizeChanged` 修正，冷启动抖一下。
  - 底部 inset 保留：悬浮底栏 / FAB 仍坐在导航栏上方。

- **首页六模块带**（新 `ui/HomeModuleStrip.kt`，状态在 `vm/AppViewModelHome.kt`）
  - 一张带子装六张卡：**本月预算 / 攒钱计划 / 周期记账 / 应收应付 / 借贷 / 报销管理**。
    160×114，一屏两张 + 第三张探边，横向滑动。
  - 数据全部接现有来源：预算 `ledger.monthlyBudgetCents + budgetUsedCents`、攒钱 `savingProgress`、
    周期 `rules + RecurringEngine.nextRun`、应收应付 `arAps`（仅 `advArAp` 开）、借贷 `lendSummary`（仅 `advLend` 开）。
    **报销管理是 Beta**：只占位，点击给一句提示。
  - 顺序 / 显隐存 `home_module_order` / `home_module_hidden`（CSV + `commit`），
    `normalizeModuleOrder()` 兜住「未知 id / 重复 id / 老数据缺新模块」三种脏数据（6 例单测）。
  - 编辑态：长按卡片拖动（松手才落位，拖动过程不写盘）+ 右下角圆钮切显示 / 隐藏；
    隐藏的卡在编辑态以 42% 透明度摆着，所以永远拿得回来。
  - **预算卡不再内嵌 `HorizontalPager`**：带子里再套一层横向翻页会和横滑抢手势。
    分类 / 时段预算的进度回预算中心看；`HomeBudgetCards.kt` 只剩共享令牌（`amountText` 与三档色）。

---

## v2.66 · 2026-11-18

**账户折叠记忆修好 + 设置页按「一组一件事」重排 + 顶栏两条横线**

- **账户分组折叠：改成单一真相**（`vm/AppViewModel.kt` / `vm/AppViewModelSettings.kt` / `ui/AccountsScreen.kt`）
  - 旧实现是「组合期 `prefs.getStringSet(...)` 现读 + 页面里再存一份 `mutableStateMapOf` 当前值 +
    点击闭包里 `isOpen` 取反」，两套值一起参与 `?:` 判断。点击写回的是**闭包捕获的那份旧值**，
    所以出现「银行卡 / 不常用储值卡永远收起、其它永远展开」——写了，但写回去的是原样。
  - 现在唯一真相是 `_accountGroupsOpen: MutableStateFlow<Map<String, Boolean>>`：UI 只读它，
    点击只改它，落盘（`acct_groups_open`，JSON 字符串 + `commit()`）是副产物。
    老键 `acct_groups_collapsed`（StringSet）在首次读取时反向后兼容迁移。
  - 往来款卡同样处理：`_lendCardOpen` + `setLendCardOpen`，`LendCard` 不再内部 `remember`，
    改成纯展示 + 上报（`expanded` / `onExpandedChange`），卡内两份值打架的问题一并消除。
- **设置页重排**（`ui/SettingsScreen.kt`）：5 组 → 7 组，规则「一组 = 一件事」。
  - 新增「预算与攒钱」：预算中心、预算预警线、预算超支提醒、攒钱计划（原来全挤在「记账偏好」的开关堆里）；
  - 「账本与分类」收结构性入口：账本 / 分类与标签 / 周期与模板（周期提醒归到「周期与模板」）；
  - 「记账偏好」只留记一笔会变的行为：统计口径 / 输入手感（含分类选择样式）/ 键盘反馈；
  - 色弱配色挪进「外观 → 主题」；分类图样式归「外观 → 界面细节」；
  - 「高级功能」改名「**功能开关**」（它做的就是关掉整块功能），key 仍是 `adv`，路由不变；
  - `SettingsSection` 新增 `subs: List<String>`：既定义段标题，也定义段顺序。
    设置项在源文件里按历史堆积，和用户想看的顺序无关 —— 以前靠「挨着写」保证相邻，
    改一个顺序就要搬三十行代码；现在由 `subs` 排序（`sortedBy` 稳定，段内仍是源顺序）。
  - 首页那句「分成 5 组」改成按 `SETTINGS_SECTIONS.size` 现算。
- **顶栏两条横线**（`components/BarGlass.kt` / `components/Common.kt` / `components/GlassPage.kt`）
  - 上面那条在状态栏下沿：模糊是有溢出的（13dp 半径把下方 30~40dp 的色块抬上来），
    带子上沿第一行就比上面亮 2~3 个色阶 → 一整条直线。新增 `TopChromeRamp = 16.dp`，
    模糊层顶部再用一次 `DstIn` 做 0→1 渐入，上沿两侧都「没有模糊」，接缝不存在。
  - 下面那条在渐隐带末端：雾在带子的最后一行才归零，而内容层正从同一行开始画，
    归零行残留的 1~2% 雾与下一行的 0 之间就是 1px 暗线。渐隐改为 0.78 处归零
    （`BarGlassTailEnd`），最后 22% 纯透明。首页 / 账户 / 总览走 `Common.TopBar`，二级页走 `GlassPageScaffold`，两处同时改。
- 单测 555 例（本版无逻辑改动，均为状态持有者与绘制参数调整）；APK 2.66.0（code 168），数据库仍为 v28。
- 另有**未进本版**的设计稿：`设计稿/首页模块预览.html`（首页四模块 β：周期记账 / 报销管理 / 应收应付 / 借贷账户，
  照厘米「电子账户」的横向卡片带 + 可收纳）。

---

## v2.65 · 2026-11-18

**界面一致性第二批：空状态统一 + 二级页顶栏玻璃铺满 + 预算入口去重**

- **新增 `components/Common.kt` 的 `InlineEmpty`**：卡内 / 面板内的紧凑空态（34dp 徽标 + 标题 + 说明 +
  可选操作），与整页的 `EmptyState`（46dp、48dp 留白）分工。以前「这一小段还没内容」全是手写：
  一行灰字（回收站、标签选择）、左对齐两行（模板、账户排序、攒钱）、自制徽标行（预算中心 HintCard）。
  替换 12 处：
  - 卡片内：回收站（账单 / 账本）、记账模板、账户排序、攒钱（进行中）、备份（完整 / 自动 / 快照）、
    预算中心（分类 / 时段，`HintCard` 整个删掉改由它渲染）；
  - 面板内：标签 / 互转类型 / 账户类型三个管理面板、账户选择器、分类管理。
- **二级页顶栏玻璃铺开**：`GlassPageScaffold` 从 4 个页面扩到 **18 个**。
  本批新接入：搜索、回收站、记账模板、分类管理、周期记账（列表 + 编辑）、数据备份、帮助与反馈、洞察、
  账户顺序、CSV 导入（空态页 + 预览页）、账单详情、账户月度、账户编辑、往来款详情、往来结算、账本管理。
  - 列表页统一从「`BackTopBar` 当 LazyColumn 第一项」改成 `contentPadding(top = chromeTop)`；
  - 表单页统一 `padding(top = chromeTop)`，滚动容器不变；
  - `AccountMonthlyScreen` 原来的 `scrim = true` 同色渐隐被真模糊 + 雾取代；
  - 只有「应收应付」主页仍是普通顶栏 —— 它下面是一个固定表头 + 独立列表，内容永远不穿过顶栏，
    加模糊采不到东西，属于有意保留。
- **预算入口去重**：设置页「记账偏好」后面原来还内嵌一整块 `CustomBudgetSection`（列表 + 新建 + 编辑 +
  暂停 + 删除），与预算中心完全重复，且视觉是另一套。整块删除（`BudgetScreen.kt` 里随之删掉
  `CustomBudgetSection` / `AddBudgetRow`）。预算只留一个管理入口：设置 →「预算中心」→ 时段预算段。
  总览页那个开关改名「总览显示自定义预算」，说明改成「关掉后总览页不再列自定义预算的进度；预算本身照常统计」。
- **细节统一**：预算中心里用字符 `›` 当箭头的两处改成 `Icons.Rounded.ChevronRight`（字符箭头随系统字体
  缩放漂移）；`CustomBudgetOverview` 的标题右侧从「在设置里管理 ›」改成「共 N 项」（那条路径已经没有设置入口了）。
- 单测 555 例（本批纯 UI，无逻辑改动，用例数不变）；APK 2.65.0（code 167），数据库仍为 v28。

---

## v2.64 · 2026-11-18

**攒钱计划 + 分类预算漏算二级分类的修复 + 二级页顶栏统一**

- **修复：分类预算一直显示 0**。`Repository.matchesBudget` 用精确 id 匹配分类，而分类预算只能挂
  **一级**分类、实际账单多记在二级（午餐 / 外卖）上 → 一条都命中不了。
  现在绑一级分类时把**它下面所有二级**一起算（`categoryParents` 由 `Repository.categoryParents(categories)` 提供）。
  - 同一套判定被抽成 `matchesBudgetFilters`（不含区间），`BudgetPeriod.carryOverCents` 改用它 ——
    以前那里照抄了一份，两边改一处忘一处就会出现「本期已用 A 口径、结转按 B 口径」的错账。
  - 调用点（`AppViewModel.budgetProgress` / `BudgetReminder.overspentOf`）都把分类树喂进去了，
    否则提醒也会跟着永远不触发。
  - `CrossCheckTest` 那条钉住旧行为的断言（「只算挂一级的」=12000）改成按子树合计并断言 `> 12000`。
- **攒钱计划（新功能，DB v28）**：`saving_plan` 表 + `SavingPlanDao`，纯新增表、`MIGRATION_27_28` 只建表。
  - **口径**（`data/SavingPlanLogic.kt`）：来源之间是**或** —— 收入账单（分类集合，绑一级含二级；
    集合为空 = 所有收入分类）/ 互转转入（转入账户集合，**集合为空 = 不命中**）。
    时段含首尾两天；排除「不计入净资产」账户；金额走 `effectiveCents`；目标日期只做倒计时，不参与筛选。
  - **不动余额、不生成流水**：计划是对已有进账的归类视图，删计划不影响任何账单。
  - **界面**：`Routes.SAVING` + `ui/SavingScreen.kt`（合计卡 / 进行中 / 已完成 / 新建按钮）；
    `SavingPlanSheet` 里是名称、目标金额、目标日期、统计时段（本月/近三月/今年/不限/自定义）、
    两条来源开关 + 多选胶囊、备注。**手动勾选完成**，达标不自动勾。
  - 首页绿卡从「BETA 说明弹窗」改成真进度（所有进行中计划的合计），空态仍是入口；设置里加一个入口。
- **UI 走查第一批**：
  - 新增 `components/GlassPage.kt` 的 `GlassPageScaffold`：**钉住的玻璃顶栏 + 内容从下面穿过**
    （模糊带 + 同色雾 0.84/0.76/0.58 + `TopChromeFade` 透明渐隐）。接到四个二级页：
    设置、预算中心、攒钱计划、账单列表 —— 之前设置页顶栏会跟着内容滚走，账单列表把它当 LazyColumn 第一项。
  - **小标题样式补两处**：账单列表「全部账单」、热力图「近一年记账热力图」改用 `SubtitleTitle`，
    设置里选的四套样式终于在这两处也生效（右侧控件走 `trailing` 槽位）。
  - 账户排序页内容边距 16 → 14，与其他页面一致（16 是面板/弹窗的边距，14 才是页面）。
- 单测 555 例（新增 `SavingPlanTest` 10 例）；APK 2.64.0（code 166），数据库 **v27 → v28**（表 `saving_plan`）。

---

## v2.63 · 2026-11-18

**分类预算是月度总额的拆分**

- **口径修正**：v2.62 把「总预算 / 分类预算 / 时段预算」摆在一页上，读起来像三个互不相干的预算。
  实际上分类预算**不是第二套预算**，而是从月度总额里划出去的份额：
  `总额 3,000 = 餐饮 1,000 + 交通 500 + 购物 800 + 未分配 700`。
  只有「未分配」回答「还能不能再加一个类目」，所以它必须显式出现。
- **`vm/BudgetAllocation.kt`（新）**：`budgetAllocation(monthlyBudget, categoryBudgets)` 纯函数。
  - 只累加**启用**的分类预算（暂停的不占额度，与它进度条「已暂停、进度清零」一致）；
  - 用 `totalCents`（含上期结转）而不是 `amountCents`，否则 Σ分类会凭空少一块；
  - 未分配 = `max(0, 总额 − 已分配)`，没设总额时恒 0（不能出「未分配 −2,300」）；
  - 超额 = `max(0, 已分配 − 总额)`，**不拦保存只标红** —— 用户常常先拆类目再回头调总额；
  - `Budget.isCategoryBudget()`（`categoryId != 0 && recurKind == 每月`）收在一处，
    预算中心与首页预算卡共用，避免两边判定漂移。
- **总预算色卡**：主进度条下面单开一条 3dp「分配条」（已分配/总额），再一行
  `已分配 2,300 · 未分配 700`；超额写 `已分配 2,500 · 超出总额 200`。
  没在主管上打刻度，是因为已分配可能小于已用，刻度会落在白色填充里看不见。
- **分类预算段**：顶部新增 `AllocationSummary` 汇总行，超额时前置红色「超额」标；
  空态按有无总额分流（有 → 添加分类预算；没 → 设置本月总预算）。
- **`CategoryBudgetDialog`**：额度框下常驻「本月还剩 X 可分配（总额 Y）」，实时算超出额；
  没设总额时写「这条先作为独立上限，设了总额会自动纳入分配」。**超出照样能存**。
- **首页预算卡**：分类页标题 `餐饮 · 占月度预算`、底部 `本月总额 3,000`；
  时段页 `独立预算，不占月度总额`；总额页写分配情况。卡片 104 → 114dp 容纳这行，
  标题加 `weight(1f)` 防长分类名顶出卡边。
- **不变**：总预算「已用」仍是本月全部支出（`budgetUsedCents`，已排除「不计入预算」账单），
  分类只回答钱花在哪块；同一笔账单同时计入总额与所属分类，这是有意的。
  时段预算（自定义起止 / 每周 / 每年 / 不限分类）不占月度总额。
- 单测 545 例（新增 `BudgetAllocationTest` 6 例）；APK 2.63.0（code 165），数据库仍 v27。

---

## v2.62 · 2026-11-18

**预算中心独立成页 + 折叠点击修复**

- **新增「预算中心」页**（`ui/BudgetCenterScreen.kt`，路由 `budget`）：整宽总预算色卡 →
  分类预算 → 时段预算 → 提醒入口。首页预算卡、设置「记账偏好 → 预算中心」两个入口都进这里。
- **分类预算的落库方式**：复用 `Budget` 表，条件 `categoryId != 0 && recurKind == 每月`。
  自动按月滚动，进度复用 `BudgetProgress`；与「时段预算」同一张表，靠一个条件分流 ——
  用户把分类预算改成「只限这两个月」时就地变成时段预算，不用删了重建。
- **添加分类预算**：独立对话框（`CategoryBudgetDialog`，`keyboard = true`），
  只选一级支出分类 + 填月度上限；已设过预算的分类不再出现在可选列表。
- **设置「月度预算」改为「预算中心」入口**：不再原地弹输入框。原 `showBudget` 弹窗逻辑删除。
- **修：账户分组点了没反应**（v2.61 引入）。点击时把**当前状态**写回去了
  （`collapsed[group] = isOpen`），等于点一下状态不变。改成 `!isOpen`。
- **「往来款」标题改用 `SubtitleTitle`**：和「网络账户」「银行卡」同一套小标题写法，
  箭头方向也统一成展开朝上（180°）、收起朝下（0°）。
- 单测 539 例（新增 `BudgetCenterTreeTest` 5 例）；APK 2.62.0（code 164），数据库仍 v27。

---

## v2.61 · 2026-11-18

**账户页折叠记忆 + 小标题四套 + 首页预算色卡**

- **账户分组 / 往来款的展开状态存进偏好**：`acct_groups_collapsed`（字符串集合，存分组名）与
  `lend_card_expanded`。以前是 `mutableStateMapOf` / `rememberSaveable`，退出页面就忘。
  分组名改名后记录自然失效、落回默认展开，不会串到别的分组。
- **分组箭头方向改过来**：展开朝上（180°）、收起朝下（0°）。原来是展开朝下、收起朝右，
  和「点标题展开」的直觉反着。
- **小标题四套**（`SubtitleStyle`：LINE / TAG / SERIF / CHIP）：`SubtitleTitle` 统一渲染，
  `SectionTitle`（48 处调用）、账户页分组标题、设置页 `SettingsGroupTitle`（dense 档）全部接入。
  设置 → 外观 → 小标题可切换，默认 LINE。持久化键 `subtitle_style`。
- **首页预算卡**：整宽白卡 → 半宽色卡（`ui/HomeBudgetCards.kt`），状态色三档
  （蓝 #3D74E8 / 琥珀 #D08F1E / 红 #D3543F），金额一万以内只到元，避免 `¥1,890.00` 顶到卡边。
  多预算时 `HorizontalPager` 左右翻页，右下角页码点；只翻「启用且未结束」的自定义预算。
- **预算卡常驻**：没设预算时显示「设置本月预算」，不再整张消失（以前首页连预算入口都没有）。
- **hero 撤掉「预算」列**：预算卡减半后挪到下方，hero 只留收入 / 支出两个总额。
- **攒钱计划 BETA 入口**：半宽绿卡，点开是说明弹窗，不记录任何数据；功能待定口径后再做。
- 单测 534 例（无新增，纯渲染与偏好改动）；APK 版本 2.61.0（code 163），数据库仍 v27。

---

## v2.60 · 2026-11-18

### 2.60.0 · 玻璃材质收成一套规矩 + 三处白做的绘制

没有新功能，也没有改观感。这一版是还债：顶栏族三块玻璃的材质参数从「三个人各调各的」
收成一张表，顺手把几处每帧都在白做的绘制砍掉。

#### 一、材质令牌：`barGlassToken(height)`

以前三个调用点各写一套数：

| 控件 | 高度 | 仿制膜 | 折射带 | 跟手光斑 |
|---|---|---|---|---|
| 总览页签条 `OverviewTabs` | 44dp | 0.52 | 13dp（手写） | 0.22 |
| 右上角图标胶囊 `GlassPillGroup` | 40dp | 0.55（默认值） | `height * 0.30` | 0.28 |
| 区间胶囊 `OverviewScreen` | 32dp | 0.58 | 10dp | 没传 |

三组数值其实是有关系的，但散在三个文件里谁也看不出来；下次加一条 48dp 的控件只能靠猜。
现在收成两条规律写进 `ui/theme/GlassBarTokens.kt`：

1. **折射带 = 短边 30%** —— 直接算，不进表。硬约束是 `refractionHeight ≤ 圆角半径`
   （吃满圆角就整块变形，像放大镜），stadium 的圆角半径就是短边的一半，30% 留 20% 余量。
2. **越矮越实** —— 膜浓度随高度单调递减。小面积玻璃占的视野少，需要更不透明才立得住；
   大片玻璃反而要更透，才看得见背后在动。跟手光斑反着来：小控件上是紧的一小团，可以亮；
   360dp 长的页签条给亮值会糊成一整条白雾。

`Modifier.barGlass(height)` 现在**只收一个高度**，其余全部推导，调用点从三行参数变成一行。
三档实测值（0.58/0.55/0.52、10/12/13dp）与原来手调的一字不差 —— 这版不改观感，
所以有 `GlassBarTokenTest` 钉着，谁也不许偷偷动。

⚠️ 这张表只影响**仿制路径**（API<31、没拿到采样源、弹窗里的玻璃）。
真折射路径的膜色由 `RegularSpec` 统一给（0.46 白），所有高度一样 —— 那才是「同一块材料」：
差别应该来自背后的东西，不是来自控件有多高。

#### 二、玻璃关闭后还在白付一层全屏图层

首页 / 账户 / 总览都把滚动内容录成一层（`layerBackdrop`），顶栏的玻璃才有东西可采。
代价是一张**全屏离屏图层**。这段代价以前是无条件付的 —— 用户把「液态玻璃」关了、
或者性能自动降级到 `GlassPerf.Fake` 之后，玻璃已经退化成实心色块、一次采样都不做，
那层图层却还在一帧一帧地录、一帧一帧地贴。弱机型上正好是最不该多花这笔钱的时候。

`rememberPageGlassBackdrop(bg)` 把判断收到一处（总开关 + 底栏开关 + 降档），不满足就返回 null；
`pageBackdropLayer(bd)` 在 null 时原样返回 —— 不贴就不录，这笔开销直接没了。
`rememberLayerBackdrop` 仍然无条件调用（Composable 规则），只是不贴。

#### 三、每帧重建的边缘光路径

`liquidGlass` 的内圈（v2.56 那层 1.4dp 外圈 + 2.4dp 内圈的「厚度」）原来在 `drawWithContent`
里每帧 `new Path` + `createOutline` + `Matrix.transform`。按压时（press 动画 + 跟手光斑）
每帧重算，一屏四块玻璃就是每帧四次路径分配加四次 4×4 变换 —— 全是只跟尺寸和形状有关的活。

挪进 `drawWithCache`：只在尺寸/形状变化时算一次。颜色仍写在 `onDrawWithContent` 里，
深浅色切换照样即时生效。

#### 四、顶栏雾的 Brush

两条渐变（栏内 0.84/0.76/0.58、栏外渐隐 0.58/0.22/0）以前每帧新建。改成 `drawWithCache`
按尺寸缓存，浓度动画走 `drawRect(alpha =)` —— 颜色不进缓存，`glassAlpha` 变化仍然逐帧生效。

---

## v2.59 · 2026-11-17

### 2.59.0 · 顶栏模糊的上下两条硬边

用户发来截图：状态栏和标题栏之间、标题栏和正文之间，各有一条能看见的横线。

两条线是两个不同的原因，都不在「雾」上，都在那层模糊带身上。

#### 一、上边那条：`brightness = +0.02`

`colorControls(brightness = 0.02)` 把整条模糊带抬了 2% 亮度 —— 243 → 248。
模糊带的上沿正好压在状态栏下边缘，而状态栏那一条是纯 `Bg`（没有内容可以糊，
模糊对纯色是恒等变换），于是**同一条背景被画成了两种明度**，交界就是一条 5 个色阶的横线。

改法是 `brightness = 0f`，饱和度 1.18 → 1.12（抬饱和度对纯底色的影响只有不到 1 个色阶）。
顶栏想要的那点「提亮感」交给雾去做，模糊层只负责糊。

#### 二、下边那条：模糊带没有厚度收尾

模糊带原来就是 56dp 一整块，下沿直接切断：上一行是糊的、下一行是清晰的，
中间没有任何过渡。首屏第一张卡正好卡在这个高度上，于是卡片的虚影在带内、实体在带外，
看着就是一条硬边。

改成厘米记账的做法（`LedgerTopBarFadeHeight = 28`）：

- chrome 层末尾多一段 `TopChromeFade = 20.dp` 的**透明留白**；
- 模糊与雾在这 20dp 里线性淡到 0；
- 内容层的 `padding top` 用 `chromeHeight`（已含这 20dp），首屏因此永远不糊。

模糊层要能「半透明地盖在清晰内容上」才有渐变，所以加了一层 `CompositingStrategy.Offscreen`，
再用 `BlendMode.DstIn` 的竖向 alpha 渐变把它擦淡：

```kotlin
this.graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
    .drawWithContent {
        drawContent()
        drawRect(
            brush = Brush.verticalGradient(
                0f to Color.Black, 1f to Color.Transparent,
                startY = size.height - fadePx, endY = size.height
            ),
            blendMode = BlendMode.DstIn
        )
    }
    .drawBackdrop(...)   // 必须放最后 = 最内层，先被画、再被擦
```

⚠️ 离屏层是**必须**的。少了它，`DstIn` 作用到同一块画布上已经画好的页面内容，
会把那一段内容一起擦掉（露出更下面的一层）。

#### 三、顺手：模糊带改成盖整条 chrome

原来模糊只盖顶栏那 56dp。总览页的 chrome 是「顶栏 56 + 页签条 48」，
所以页签条后面那 48dp 内容一直是清晰的，滚起来会有一行字从胶囊缝里穿过去。

现在模糊带挂在 chrome 的 `Box(matchParentSize())` 上，顶栏自己不再画模糊：
`总览` 的起点从 104dp 变成 124dp，首页 / 账户从 56dp 变成 76dp（都含渐隐带）。

三条退化路径照旧（没有采样源 / API<31 / 关玻璃或降档到 Fake）：
返回原 Modifier，雾仍然生效。

---

## v2.58 · 2026-11-17

### 2.58.0 · 顶栏真模糊 + 标题字体四选一

#### 一、顶栏那条模糊带

用户的原话是「往下滑的时候背景没有模糊，导致左上角的标题和底下的内容混在一起很混乱」。

根因很小，但影响很大：顶栏**从头到尾没有做过任何模糊**。它只有一层 `drawBehind` 画的同色纵向渐变
（白雾 0.72 / 0.58 / 0.22）—— 白雾是把内容**刷白**，不是把它**弄糊**。字形轮廓还在，
所以内容滚到标题旁边时，两层笔画直接叠在一起。

v2.55 已经把「真折射」的采样源打通了（内容层 + chrome 层并列，`LocalBarGlassBackdrop` 只下发给顶栏子树），
所以这里只是补上真正的使用：

```
Box(顶栏高度) {
    Box(matchParentSize().topBarBlur())      // ① 真 blur 13dp（drawBackdrop）
    Box(matchParentSize().drawBehind { 雾 })  // ② 同色渐变雾
    Row { 标题 + 按钮 }                       // ③ 文字
}
```

三件事必须同时成立：

1. **顺序**：雾画在模糊**之上**。反过来的话 84% 的白膜会被模糊层再糊一次，整条顶栏发灰。
2. **雾浓度上调**（0.72/0.58/0.22 → 0.84/0.76/0.58）：模糊把内容打散之后，底色本身变「花」，
   72% 压不住，透出来的杂色比不糊还累眼。
3. **底部不再降到 0**：模糊层到 56dp 结束，那里如果雾是 0，会出现一条「模糊突然变清晰」的接缝。

`topBarBlur()` 不画折射、不铺色膜、不描边 —— 顶栏要的只是「把背后的东西弄糊」，
多余的材质会把它读成一块大玻璃板。三条退化路径（没有采样源的二级页 / API < 31 / 关掉玻璃或性能降档）
都直接返回原 Modifier，雾照样生效，不会出现「清晰复制」的背景。

#### 二、四套标题字体

约束先定死：**不打包字体文件**。APK 现在 2.9MB，一个只含常用汉字的中文字体子集也要几百 KB 到 2MB，
为六个字背这笔开销不划算。所以四套全部是「系统字体 + 字重 / 字距 / 着色 / 装饰」：

| 样式 | 做法 | 出处 |
|---|---|---|
| **经典** | 21sp / Bold / 字距 −0.2 | 老样子，兜底 |
| **墨阶** | `FontWeight.Black` + 字距 −0.9（多字 −1.1）+ 下方 2dp 品牌色短横 + 右上圆点 | 自绘 |
| **流光** | 四色斜向渐变灌进字里 + 1dp 错位的底色垫字 | 自绘 |
| **书刊** | `FontFamily.Serif` + 字距 3.2（多字 2.2）+ 左侧 3dp 竖线 | 自绘 |

几处不能省的细节：

- **字距按字数分档**。两个字时放开很透气，四个字（首页显示的是账本名，不是「首页」二字）还放开就会把顶栏右侧挤满。
- **装饰尺寸按字号算**（短横 0.72×字号、圆点 0.24×字号、竖线 0.9×字号），
  所以设置页那个 19sp 的小样品和顶栏 21sp 的真标题比例一致。
- **圆点内嵌，不挑出去**。挑出 Box 外侧 3dp 会和紧跟的 ∨ 箭头（首页标题带 caret）叠在一起，看着像箭头旁边一个脏点。
  现在是给文字右侧留 `dotD` 的 padding，圆点落在留白里。
- **流光的色标按主题分两套**。深色底上用浅蓝渐变的对比度只有 2 点几，字会「陷进去」，所以深色模式整组换成高明度版本。
- **流光不做流动动画**。`background-position` 在 Compose 里等于每帧重建 Brush + 文字离屏重绘，
  顶栏是常驻的，这个代价换不来多少观感。

入口在「设置 → 外观 → 顶栏标题」，四行样品用 `PageTitle` 渲染真实标题（不是截图），点一下立刻生效。

`TitleStyle.of(index)` 带越界兜底：偏好是持久化的整数，用户从新版本退回旧版本时索引可能超界，
直接 `values()[i]` 会闪退且只在他一个人身上复现。

---

## v2.57 · 2026-11-17

### 2.57.0 · 修分类挂错大类 + 记账时新建分类

#### 一、「└ 午餐」跑到「交通出行」下面

用户截图里的现象：批量改分类的弹窗中，「餐饮美食」的子分类列表里混进了别的类，
「午餐」显示在「交通出行」之后，看着像交通出行的午餐 —— 点下去写进去的却是餐饮美食的。

根因不在弹窗，在**数据顺序**：

```sql
-- CategoryDao.observeByLedger
SELECT * FROM category WHERE ledgerId = :id
ORDER BY type ASC, sortOrder ASC, id ASC
```

`sortOrder` 是一条**全局自增流水号**，而分类管理页里一级和二级是**各自独立编号**的
（一级按 0/1/2…，某组二级再按 0/1/2…）。于是真实数据里父子是交错的：

```
序 0  餐饮美食   ← 一级
序 1  房租物业   ← 二级（餐饮美食的）
序 2  交通出行   ← 一级
序 3  午餐       ← 二级（餐饮美食的）
序 4  打车       ← 二级（交通出行的）
```

弹窗直接按这个顺序平铺 + 加「└」前缀，就变成了「餐饮美食 / 房租物业 / 交通出行 / └ 午餐 / └ 打车」。
**「└」只说“我是二级”，不说是谁的二级** —— 用户没有任何办法分辨。

修法：新增 `util/CatOrder.orderedCategories()`，把扁平列表重排成「一级 → 它的孩子们 → 下一个一级」。
它**完全信任输入顺序**，只做归组，不重新算 sortOrder —— 既有的 `type, sortOrder` 已经表达了
同级先后，我们唯一缺的是「父子相邻」。

两条兜底：
- 父级不在列表里（被删 / 跨账本）→ 当成一级处理，否则它会从界面上消失；
- 环状坏数据 → 归组会漏掉，最后整段按原顺序补回，宁可顺序丑也不能丢分类。

光归组还不够：用户的账本里**同时存在**一个叫「午餐」的一级分类，和「餐饮美食」下的二级「午餐」。
两个「午餐」在同一个列表里长得几乎一样，点错无法避免。所以二级分类的显示名改成**带父级路径**
（`　└ 餐饮美食 / 午餐`），一级分类保持裸名字。

应用点：批量改分类（`BatchTxn`）、预算绑定分类（`BudgetEditSheet`）。
其它地方（记一笔、分类管理、周期账、报表）本来就是「先取一级、再取它的 children」，不受影响。

#### 二、记账时直接新建分类

以前加分类必须退出记账 → 设置 → 分类管理 → 回来重开面板。而「这个月多了一类开销」
恰恰是最想当场加分类的时刻。

现在分类区末尾多一颗入口，三种样式各按自己的形状做：

| 样式 | 位置 | 长什么样 |
|---|---|---|
| 圆形网格（默认） | 一级分类网格最后一行 | 虚线边框空心圆 + 加号 + 「新建」，与分类圆同尺寸 |
| 一级胶囊 | 胶囊行末尾 | `＋ 新建` 胶囊，同 FieldBg / 同圆角 / 同字号 |
| 二级（胶囊或面板） | 二级列表末尾 | 同上 |

点开是一个轻量对话框（`QuickAddCategoryDialog`）：

- 输入名称；
- **位置切换**：`加到「餐饮美食」下` / `建为一级分类`（已选着一级分类时默认选前者，
  因为绝大多数新增都是「再细分一类」）；
- 建一级时出现图标选择；建二级不需要 —— 列表里显示的是父级图标。

建完**自动选中**：为此新增了 `addCategoryAwait(...)`（suspend，返回新 id）。
旧的 fire-and-forget 版本拿不到 id，只能等 Flow 回来之后猜「哪个是新的」——
同名分类存在时会猜错。

---

## v2.56 · 2026-11-17

### 2.56.0 · 按压手感统一 / 玻璃双层边 / 环形图分片

这一版全是「把手感从各处零散的字面量，收回到一套参数里」。
判据照厘米记账：**同一个标量驱动全部视觉，同一个常数反解全部时长**。

#### 一、按压：一条曲线管所有「按下去」

以前按压缩放各写各的：圆形玻璃按钮 `spring(0.6, 1100)`、玻璃按钮 `spring(0.6, 1100)`、
滑块 `spring(0.55, 900)`、玻璃自身的按压进度 `spring(1.0, 1200)`、点击光斑 `tween(120)`。
同一个屏幕上按下去，有五种节奏 —— 单个看都还行，连着按就是「这个 App 有点散」。

现在统一到两个令牌（`AppMotion`）：

| 令牌 | 参数 | 管什么 | 出处 |
|---|---|---|---|
| `pressProgress()` | `spring(ζ=1.0, K=1000)` | 按压**进度**（光斑半径、亮度、模糊、折射） | 厘米 `pressProgressAnimationSpec` |
| `press()` | `spring(ζ=0.6, K=250)` | 按压**缩放**（尺寸回弹） | 厘米 `scaleXAnimationSpec` |

进度必须临界阻尼（不抖），缩放可以有回弹 —— 这两条在厘米里本来就是两个通道，不能合并。

#### 二、按住玻璃会变清澈

`blur` 的按压系数从 0.6 提到 **0.85**，也就是按到底几乎完全不糊。

原来是「按下稍微清楚一点」，和静置差别不大，等于白做。厘米的公式是 `blur = (1-p) × 基准`，
手指压着的那块表面是**贴脸清晰**的，抬起来才恢复磨砂 —— 这是这套玻璃语言里最出彩的一条。

#### 三、玻璃边从一根线变成两层

厘米的玻璃边是两个函数叠出来的：外圈 1.4px 硬边 + 内圈 0.8px 指数衰减。
单层描边读起来是「一条白线」（像贴纸），两层才有厚度。

实现上没有硬编码圆角半径：把 `shape` 的轮廓路径**等比缩放** 2.2dp 后描一条极淡的线，
所以 stadium / 圆形 / 圆角矩形都能贴着边画一圈。

#### 四、按压光斑改成平滑跟随

光斑中心以前直接写手指坐标 —— 手抖一下光斑就跳一下，高光像贴纸贴在指腹上。
现在过一层 `spring(ζ=0.5, K=300)`（厘米同款），光斑会微微滞后、抬手时略微过冲。

按下那一刻仍然**立刻**落位（`snapTo`），只有拖动过程才平滑。

#### 五、底栏惯性拉伸改非对称

以前两条轴都是线性 `1±s`，读起来只是「整体放大了一点」，方向感出不来。
厘米的写法是 X 走**除法** `1/(1-0.75v)`、Y 走**乘法** `1-0.25v`，幅度 3:1：

- X 越接近极限放得越猛 —— 甩出去的方向感；
- Y 反向收一点 —— 体积守恒的错觉；
- 无论往哪边甩，都不会「炸开」（限幅 ±0.2，scale 恒为正）。

#### 六、弹层时长改成「反解刚度」

厘米 `AppModalSheetKt` 的写法：`K = (4.744 / t)²`、`ζ = 1`。
`4.744` 是临界阻尼下 99% 沉降时间常数（`t ≈ 4.744/ω`，`ω = √K`）。

好处是「我要它 300ms 收完」这句话可以直接写进代码，不用反复试 spring。
现在浮层进场用 `motion.sheet(300)`，时长定义在 AppMotion 里，四个档位自动换算。

#### 七、环形图：分片与截断

- **片间加 4° 间隙**（厘米 `reportDonutSegments(gap = 4f)`）：两个同色系的相邻分类
  以前会连成一片，边界只能靠颜色差分辨。单分类的月份特判独占整圈，不留缺口。
- **截断从 Top5 改成 Top7**（上限 8 段，厘米同值）：以前第 6、7 名会被糊进「其他」里，
  而那往往正是「想看看有没有异常」的那几类。调色板正好 8 色，不会相邻同色。

---

## v2.55 · 2026-11-17

### 2.55.0 · 气泡图三种形态 + 顶栏玻璃接上真折射 + 净消费曲线不再断

#### 一、分类气泡：三种形态（照厘米 `layout_mode` 0/1/2）

厘米 `ReportCategoryBubblesKt` 里气泡有**三套布局**，用 `SharedPreferences("layout_mode")`
记着，同一份数据可以换三种看法：

| 形态 | 厘米对应 | 落点算法 | 看什么 |
|---|---|---|---|
| **堆叠** PACKED | `layout_mode = 0` | 底部对齐的 skyline 圆打包（按金额降序，候选 x 取贴壁 / 居中 / 与已放圆相切，取最低可行高度） | 谁占大头 |
| **散开** SPACED | `layout_mode = 1` | 黄金角（137.5°）螺旋初值 + 28 轮两两斥力松弛，再夹回画布 | 分布均不均 |
| **漂浮** GRAVITY | `layout_mode = 2`（厘米注释「随重力，手动拖拽已禁用」） | sin-hash 确定性散落，球更小，允许互相穿插 | 最松弛的形态 |

- 三种都**不引入物理模拟**：落点只由「占比 + 画布尺寸」决定，同一份数据永远长一个样。
  厘米散开态是 `spacedBubbles`（螺旋/圆周）与 `packed` 之间按动画进度插值，
  我们不做插值，直接换布局 —— 因为切换是用户主动点的，跳一下反而干脆。
- 切换入口放在气泡图**右上角 28dp 小圆**（图标就是当前形态，点一下循环），
  形态存在 `rememberSaveable` 里，旋屏 / 回退不丢。
- 半径统一 `r ∝ √占比`（面积正比），否则 33% 的球看起来会比 2% 的大十倍。

#### 二、气泡本身重画

照厘米 `ReportCategoryBubbleCard$paint` 的三层：

1. **径向渐变底**：0% / 30% / 62% / 86% 四处 stop，白 → 主色逐步加深，
   最浓处不在正中心而在右下（光源在左上）；
2. **左上 45° 反光面**：线性渐变 52% 白 → 透明 → 12% 主色（深色下白压到 30%）；
3. **底部内反光**：竖直渐变 透明 → 20% 白 → 34% 主色，光在球底积水、边缘一圈亮起来。

文字仍三行居中（分类名 / 金额 / 占比），字号按圆半径自适应；深色模式文字转白。
阴影从「蓝灰」改成**球本身主色**，光晕才和球是一个色系。

#### 三、顶栏玻璃接上真折射（v2.54 只做到仿制）

v2.54 的顶栏玻璃走的是仿制路径（半透白膜 + 手画高光），底栏走的是真折射（blur + lens），
放在一起就是「两种材料」。**根因不是参数，是没有采样源**：

- 底栏画在 NavHost 那块 `layerBackdrop` **外面**，能采整页内容；
- 顶栏控件画在那块图层**内部**，一旦拿它采样就是「图层里的东西采包含自己的图层」，
  RenderThread 在 native 层递归崩（v2.22.0，无 Java 堆栈）。

改法（首页 / 账户 / 总览三页）：

```
Box {
    Column(Modifier.layerBackdrop(pageBackdrop).verticalScroll(...).padding(top = chromeH)) { 内容 }
    CompositionLocalProvider(LocalBarGlassBackdrop provides pageBackdrop) {   // 只包顶栏那一层
        Column(Modifier.zIndex(1f).onSizeChanged { chromeH = ... }) { TopBar(); SegTabs() }
    }
}
```

两件事必须同时成立，否则「真折射」看不出来：

1. **采样源不含自己** —— 用 `CompositionLocalProvider` 只往顶栏子树下发，内容层拿不到；
2. **内容从玻璃下面穿过** —— 首屏靠 `padding(top = chromeH)` 让位，滚动之后内容画进那块留白。
   以前顶栏占位在 Column 第一行，背后永远是纯页面色，折射与仿制看不出差别。

配套：顶栏那层淡雾从 `0.99 / 0.93 / 0.55` 降到 `0.72 / 0.58 / 0.22`。
99% 的雾会把顶栏压成纯底色，而旁边玻璃采的是**没被雾遮住**的内容 —— 一个清楚一个死白，立刻穿帮。

#### 四、每日净消费不再断线

`TrendChart` 原来按 `v / max * usableH` 算 y，**假设所有值非负**。
「每日净消费 = 支出 − 收入」有收入的日子是负数，直接落到画布外面被裁 ——
折线冲出去再从底下钻回来，就是用户说的「断层」。

现在按 `[min, max]` 真实区间线性映射：

- 全正 → 区间 `[0, max]`，行为与以前完全一致（零线贴底）；
- 有负 → 区间 `[min, max]`，零线画一条淡基准线，面积填到**零线**（填到画布底会把负区间涂成一片）。

比例保持线性，不做「按最大值压扁其它点」的处理 —— 一个月里哪天花得多要能一眼比出来。

---

## v2.54 · 2026-11-17

### 2.54.0 · 顶栏换成液态玻璃（页签条 / 时间胶囊 / 右上角图标胶囊）

一屏里现在有四块玻璃，**用高度分主次**：页签条 44dp > 图标胶囊 40dp > 时间胶囊 32dp
（底栏约 58dp，最大）。不是随手给的数字 —— 一屏出现四种浮起材料，没有尺寸梯次就会互相打架。

#### 一、页签条：实心白条 → 浮起来的玻璃胶囊

- 之前是照厘米做的「白色容器 + 浅色胶囊」（`#FFFFFF` 实心底 + 12dp 圆角）。
  我们的页面底色本身就是浅色，一条实心白条贴上去读成「给页签画了个框」，
  和底栏那颗浮起来的胶囊完全是两种东西。
- 现在换成同一族的玻璃：**一颗 44dp 的 stadium 胶囊浮在页面上**，选中项是里面一颗
  `Primary 16%` 的圆角珠，文字跟着主色走。
- 从滚动区里**提出来钉在顶栏下面**。玻璃胶囊只有常驻才读得出「浮在页面上」，
  跟着内容滚走就退回成一行普通按钮。
- 按压时亮斑落在手指下面（`rememberInteractiveGlass`，和底栏同一套跟手高光）。

#### 二、时间胶囊 / 右上角图标胶囊

- 总览顶栏的 `‹ 2026年11月 ▾ ›` 从 `CardWhite` 实心改成玻璃，32dp。
- 首页 / 账户 / 总览右上角的 `GlassPillGroup` 从 `GlassArea.Card` 改成 `GlassArea.Bar`，
  跟着「底栏玻璃」那个开关走，材质参数与底栏一致。

#### 三、关键实现：`liquidGlass` 新增 `fallbackTint`

底栏能拿到真折射源（它画在 NavHost 内容层**外面**），顶栏控件画在页面里 ——
采样自己所在的图层会让 RenderThread 递归崩掉（v2.22.0 的教训），只能走仿制路径。
而仿制路径的兜底色是 **90% 白**，那是给「背后有清晰内容」准备的；顶栏背后只有页面渐变，
90% 白会把胶囊读成一块实心白片 —— 这就是「顶栏那块和底栏那块不像」的根因。

所以给 `Modifier.liquidGlass` 加了 `fallbackTint`（**只作用于仿制路径**，真折射路径不受影响），
并抽出 `Modifier.barGlass()` 统一这一族：Regular 档 + `GlassArea.Bar` + 兜底色压到 52~58%
（深色下是 62% 的 `#161C24`），不画阴影（胶囊 outline 离散化会砸出灰边）。

---

## v2.53 · 2026-11-17

### 2.53.0 · 总览六页签 + 已删除账户可辨认 + 备份可信度

三件事：**把总览页按厘米记账的报表页重排**、**修掉「已删除账户」认不出是谁**、**备份恢复前后能看清内容**。
数据库不动（仍 v27）。

#### 一、总览页改成六个页签

v2.48 把「构成 / 日历 / 排行 / 趋势」四个视图摊成了一条纵向长页，用两个版本后确认这个方向错了：
**一条长页 = 九个区块 + 三层控件**，而厘米任何一页都不超过两块内容、两层控件，那才是「不乱」的原因。

现在照厘米的报表页排：一条区间 + 六个页签，每页 2~4 块。

| 页签 | 内容 |
|---|---|
| 总览 | 支出 hero（保留）· 资金去向 · 每日净消费 · 分类/大类支出/大类收入/商家 四段排行 · 收支日历（折叠） |
| 类别 | 三张彩卡 · 资金去向气泡（大类/明细）· 分类排行 |
| 商家 | 三张彩卡 · 商家 TOP6 竖柱图 · 全部商家排行 |
| 账户 | 三张彩卡（总流入/总流出/净变化）· 账户明细与流水 |
| 标签 | 三张彩卡（已标记/活跃标签/未标记）· 标签 TOP6 竖柱图 · 全部标签排行 |
| 趋势 | 环比 · 区间折线 · 本月累计 · 月度柱 · 分类逐月（原有五块整体搬入） |

配套改动：

- **区间选择收进顶栏**：`‹ 2026年11月 ▾ ›` 点文字弹「最近 7 天 / 按周 / 按月 / 按年 / 自定义」，
  页签上方那条 `SegSmall` 删掉。一个月只改一两次的设置不配常驻一行。
- **右上角统一成椭圆胶囊**：`GlassPillGroup`（✨ 洞察 + 导出），与首页、账户页同一款式；
  洞察从页内一整卡收进这颗按钮，点开仍是原来的全文页。
- **新增四个组件**：`SegTabs`（6 等分胶囊页签）、`StatCardRow`（三彩卡，白卡与强调色 12% 相调，
  不写死浅色，深色模式与四种主题色都不脏）、`VBarChart`（柱顶数值 + 3 条网格线）、
  统一 `RankRow`（图标 30dp 徽标 · 名称 · 金额(占比) · 进度条 · `N 笔 · 均 ¥X`）。
  四种维度以前各写一遍行样式，字号和条高都不一样，那也是「乱」的一部分。
- **数据侧补两项**：`netTrendValues`（每日净消费 = 支出 − 收入，与折线用同一个 `buildTrend` 分桶，
  两条线必然对齐）、`expenseSubCats` / `incomeSubCats`（二级分类排行）。
- **彩卡配色照厘米**：绿 `#10B981` / 玫 `#E11D48` / 琥珀 `#F59E0B`。
- 资金去向卡的维度从「大类/小类/账户」收成「大类/小类」—— 账户有独立页签了，老偏好 `catMode = 2` 自动回收成「大类」。

#### 二、已删除账户（用户：「根本分不清有没有这个账户」）

账户删除是**软删**（`deletedAt`），名字一直在库里，导出的备份里也是全的 ——
只是所有常规查询都带 `deletedAt = 0`，查不到就吐一句「已删除账户」。

- 新增 `accountsWithDeleted`（live + 回收站）与 `accountById`，全 App 的账户名解析统一走它；
- `accountLabel` 命中软删账户时渲染成「工资卡（已删除）」，只有 id 真的悬空才落回「已删除账户」；
  覆盖首页 / 明细 / 搜索 / 回收站 / 下钻浮层 / 账户详情；
- 统计的账户维度以前用 `?: "未知账户"`，几个已删账户会被 `groupBy` 并成同一个桶；现在带真名各自成行；
- CSV / Excel 导出同样带「（已删除）」标注，**导入侧 `ensureAccount` 自动摘掉后缀**，
  不会凭空多出一个叫「工资卡（已删除）」的账户。

#### 三、备份可信度

- 恢复预览新增：账本名、账户名清单、「已删除账户」单独一行（并说明恢复后仍处于删除状态）；
- 恢复成功回执第一行给出「N 个账本 · M 个账户 · K 个分类 · J 笔账单」，不用用户自己去对数。

---

## v2.52 · 2026-11-17

### 2.52.1 · 卡面黑角与箔光硬切

v2.52.0 的卡面复刻上线后暴露两个观感问题，都是「数学对、画法错」：

**卡面四角的黑角**

`drawCardMetalEdge` 把卡片的「背面」画成了一条**方角四边形**，而正面是 `clip(20dp 圆角)` 裁的——
四个圆角被裁掉之后，露出的就是那块压暗的背板，看上去就是四角发黑。

- 轮廓改成**和正面同一个 `Radius.pill` 半径的采样路径**（每角 5 段），背面按圆角投影；
- 侧边从「4 条直边」改成**沿轮廓逐段挤出**，圆角处不再有豁口，也顺手删掉了法线剔除
  （朝背面的侧边本来就会被正面盖住，不用挑）。

**箔光左右硬切**

旧实现用 `dirX = sign(tiltX) × …` 决定光谱方向：倾斜跨过 0 的那一帧，整条彩虹带
左右对调。手机稍微晃一下就是「左一下、右一下」的跳变。

厘米的做法（档案 04 §6.5）输出的是**一枚连续移动的高光点**：
`x = (yaw/14)·0.3 + 0.5 → 0.2~0.8`，`y = 0.35 − (pitch/14)·0.3 → 0.05~0.65`。
照这个改：

- 彩虹带的**中心钉在高光点上**，随倾斜滑过卡面；轴角只跟着轻轻转 ±8°，从根上没有翻转；
- 传感器是 32ms 节流 + 0.2 低通的**采样点**，直接喂画布就是 31Hz 的台阶；
  新增 `AppMotion.tilt()`（线性 48ms）在帧间补一次，倾斜才是连续滑动。

---

### 2.52.0 · 左滑手感重写 + 卡面按厘米重绘 + 收起顿感修复

三条体验修复，数据库不动。**左滑手势重写** + **账户卡面按厘米记账重绘** + **胶囊收起顿感二次修复**。

#### 左滑手势（用户：「滑一半还会卡住」，和厘米差距大）
- **病根一：跟手走协程**。旧实现 `onHorizontalDrag` 里每个手势事件都
  `scope.launch { Animatable.snapTo(...) }` —— Animatable 内部有 MutatorMutex，
  并发 snap 被串行化，且 AndroidUiDispatcher 的 dispatch 要等帧边界；快速拖动时
  事件积压，offset 滞后手指一到两帧，就是「滑一半卡住」。现在手势里只写普通
  state（`mutableFloatStateOf`），**零协程零锁，当帧生效**。
- **病根二：松手没有速度判定**。只认位置阈值，少了大甩开的区分；落位还是
  `tween(140)` 线性刹停。现在甩速优先（±600 px/s），落位用新增的动效令牌
  `AppMotion.settle()`（近临界阻尼弹簧，约 200ms 定住不回弹）。
- 改用 `draggable(orientation = Horizontal)`：它的 `onDragStopped` 给甩速，
  `detectHorizontalDragGestures` 的 `onDragEnd` 不给。纵向滚动不受影响
  （draggable 要过水平 slop 才接管）。
- 点「修改 / 删除」先收起行再动作，不再留着张开的按钮。

#### 账户卡面重绘（用户：「太丑了，完全抄袭厘米记账的卡面就好」）
按逆向档案 04 §6 的全部数学落地：
- **设计坐标系 380 × 239.6**（ISO/IEC 7810 银行卡比例 1.586），§6.9 的排版坐标
  逐条复刻：左上账户名（17 粗体）/ 右上类型（11 半透明）/ 芯片（44×34 r7 +
  两根触点线）/ 打码卡号（20 等宽 + 白色投影压印）/ 底部「余额」对 + 设了
  信用额度才有右对 / 右下币种。文字超宽**等比缩字**（不是截断）。
- **箔光四件套**（§6.6）：四段底色 + 七色光谱带（alpha = 0.6 × shimmer）+
    拉丝条纹（每 3 设计单位一条、tanθ = 0.466，301 条线合成一个 Path 一次画完）+
    顶部高光。shimmer 永远有 0.45 底噪，不会完全消失。
- **金属厚边换成投影侧边**（§6.3/§6.9）：焦距 1100 针孔相机、厚度 ±0.8 设计单位，
  四条朝相机的侧边按档案公式逐段算亮度（顶亮底暗的近白银色），投影自适应
  `accountCardProjectionFit` 保证倾侧不出界；平放时自然隐身。
  取代 v2.49/v2.51 的「叠暗卡片」近似。
- **卡号**（§6.7）：正面末块明文其余打码；背面翻开的逐字符解析动画——
  块间错峰 90ms、单块 520ms、乱码公式 `((t/32) + i×7 + c×3) % 10`（照档案，
  确定性不引 Random）。反面布局照 §6.9：卡号 + 两行说明，删掉了自己加的磁条。
- 与厘米唯一差异：四段底色色相锚在账户主色上派生，「换卡面」功能保留；
  纹理从「默认就有」变成可选叠加（透明度降到 7%）。

#### 胶囊收起顿感二次修复（用户：「收回去的路上还是会顿一下」）
v2.51.1 只解决了「面板摘掉后胶囊才从 0 淡入」的空帧；尾段还有第二个接缝：
面板缩回胶囊矩形后玻璃壳仍是满格的，提前亮回来的胶囊隔着真折射玻璃是
「重影」，面板一摘重影 snap 成锐利胶囊。现在尾段（prog < 0.30）玻璃壳
透明度跟着 prog 走，与胶囊的 90ms 淡入交叉过渡，摘掉时无视觉变化。
**只作用于收起**——进场第一帧面板仍必须满格盖住胶囊。

---

## v2.51 · 2026-11-16

两处观感修正：顶栏胶囊展开面板改成**同一块材料连续变形**（不再是「图标消失、面板出现」），
账户卡面金属厚边收细。数据库不动。

### 胶囊长成面板

v2.47 把面板的展开曲线对齐了厘米（宽 `2q²−q³`、高 `q²`、圆角鼓包），v2.48 又把展开起点钉到图标矩形——
但用户看到的仍然是两个动作：**图标（胶囊）先消失，面板再出现**。病根不在退场曲线，在于
胶囊和面板是两个各走各的独立物体：面板的 q=0 起点是**单颗图标**（`iconRect`/`bellRect`），
而胶囊整颗（三图标 + 药丸底）比图标大一圈，两者对不上；胶囊自己还要做「缩到 0.72 + 下沉」
的第二种退场动作，把「一次变形」拆回了「一次消失 + 一次出现」。

三处改动接成一块材料：

1. **锚点从单颗图标改成整颗胶囊**（`pillRect = GlassPillGroup` 的 `boundsInRoot`）。
   q=0 时面板与胶囊在**位置、尺寸、20dp stadium 圆角**上完全重合——面板就是从胶囊里长出来的。
2. **胶囊只做 90ms 快淡让位**，删掉缩放/下沉退场。胶囊不再有第二种动作，视觉上只有一个变形。
3. **`AnchorPanel` 删掉 `if (p <= 0.002f) return` 早退**。早退会让进场第一帧什么都不画，
   而胶囊此刻已经淡出——中间空一帧，「变形」就断成「消失→出现」。
   去掉后：进场首帧面板正好画在胶囊矩形上，接缝不可见；收起时面板一路缩回 p=0（胶囊矩形）
   才被摘掉，宿主随即放回胶囊，同一矩形交接无空窗。

展开曲线体系不动（宽 `2q²−q³` / 高 `q²` / 位移 `q²` / 圆角 `20dp + min(w,h)·0.42·sin(πq)`，
锚边 `AnchorSide.End` 钉右缘朝左长）。设置菜单与通知面板共用同一套 morph，两处一起变连续。

**发版后补修（v2.51.1）：收起卡顿一帧。** v2.51.0 的交接写法有个时序漏洞：`close()`
是**先跑完收起弹簧、再回调 `onDismiss`**，而 `pillAlpha` 要等 `panelOpen` 翻 false 才开始
90ms 淡入 —— 面板摘掉那一帧胶囊还停在 alpha≈0，空一帧再从 0 淡进来，用户看到的就是
「收回去卡顿一帧」。修成展开的镜像：

1. **收起尾段提前交还**：`AnchorPanel.close()` 在背板进度 `p < 0.3`（面板快贴回胶囊）时
   回调新增的 `onClosing`，HomeScreen 把胶囊的 90ms 淡入**压在最后这程收缩上** ——
   胶囊在玻璃底下渐渐显形，面板摘掉那刻它已经是亮的。
2. **瞬时路径用 `snap()` 兜底**：菜单项点击、通知操作、离开首页这些不走收起动画的路径，
   胶囊**立即**亮回（绝不淡入）；`close()` 里另留「尾段没来得及通知就先等 90ms 再摘」的兜底，
   任何交接都不空帧。
3. 顺手修掉一个潜伏 bug：换 key 顶掉旧浮层（面板开着时点另一颗图标）时旧浮层的
   `onDismiss` 从没被调用，「显示中」状态永远挂在 true，胶囊就永远回不来 ——
   `show`/`showPanel` 在换 key 时现在会替旧浮层把 `onDismiss` 交掉。

### 卡面黑边收细

v2.49 的金属厚边是 6 片错位暗色卡片叠出厚度，错位 **7dp**、底边常驻 **1.6dp**——
倾侧卡片时叠出来的是**粗黑框**而不是「一张有厚度的卡」。错位降到 **3dp**、底边 **0.7dp**，
倾侧时只隐约看到一线侧边。实现顺序不变：`drawBehind` 必须在 `clip` 之前，偏移跟倾斜走。

---

## v2.50 · 2026-11-16

模板从「只能改名改金额」变成**可完整编辑**，并把口径开关与退款 / 手续费 / 优惠一起记住；
两个观感 bug（翻面露出色板、胶囊闪没）。**数据库 v26 → v27**（`bill_template` 加五列，纯增量）。

### 模板可编辑

v2.42 当时的判断是「分类 / 账户是『这个模板之所以是它』的部分，要换就重存一个」。
真用起来站不住：换张卡付房租、把「不计入预算」补上、给模板加个标签，每一件都只能删了重存，
而重存又要求把那笔账先记一遍。模板于是变成了易耗品。

现在点管理页的一行直接进**记一笔面板**（`AddSheetRequest(editingTemplate = t)`）——
分类树、账户余额、标签多选、口径开关、退款手续费优惠那里本来就齐，另写一套编辑表单只会两边都难用。
模板编辑态与记账态的四处差异，都在 `AddEntrySheet` 里显式判断：

| | 记账 | 编辑模板 |
|---|---|---|
| 校验 | `EntryValidation`（金额 > 0） | 不校验（0 = 套用时让用户自己输） |
| 保存 | `saveTxnAwait` 写 `txn` | `saveTemplate(isNew = false)` 写 `bill_template` |
| 顶部横条 | 账本 + 模板胶囊 + 「存为模板」 | 「模板名 ✎ ＋ 只改模板，不影响已记的账」 |
| 键盘 | 「再记」+「保存」 | 「再记」不画，保存键写「存模板」 |

`applyTemplate(..., countUse = false)`：改模板不 +1 使用次数，否则在管理页改两下，
这条模板就在横条里莫名排到最前面。

### 模板记住口径

`bill_template` 加五列：`excludeFromStats` / `excludeFromBudget` / `refundCents` / `feeCents` / `discountCents`。

v2.42 只存了金额分类账户商家标签——等于只记了一半。房租、给家里的钱、公司报销这类账，
每次真正要拨的是「不计入收支 / 预算」那几个开关，而它们恰恰每次都要重来一遍。
「存为模板」时取**原始输入**（不是被 `coerceIn(0, cents)` 夹过的值，否则金额还没填时退款会被清成 0）；
套用时 `draftOf` 把负数归零，其余原样回填。

管理页副标题现在也写出「不计收支 / 不计预算」，否则用户在列表里看不到，还是会去面板重拨一遍。

### 翻面时背后那块颜色

卡槽有一层恒定的渐变底（v2.49 为了「收起时露出的必须是这张卡的颜色」加的）。
平时它被卡面整个盖住看不见，但**翻面翻到 90° 时卡片侧对成一条线，这层底就整块露出来**——
用户看到的是「卡片背后有一块色板」，翻卡变成了「一张色板在转」。

改成 `drawBehind` + `alpha = 1 - expand`：只服务收起那 48dp，抽出即消失。
翻面中间透出页面底色，和真实卡片翻转一样（侧对时本来就该几乎看不见）。

### 胶囊退场

v2.49 是 `alpha 1→0 + scale 0.9，130ms 线性`——三颗图标同时均匀变淡，
光靠透明度消失看着像被打了个补丁盖住。现在：

- **下沉**：缩放原点钉在底边（`TransformOrigin(0.5f, 1f)`），scaleY → 0.72、scaleX 少缩一半 ——
  形状是「变矮下沉」而不是「等比变小」，而面板正是从胶囊下沿 6dp 处开始长的，两个动作在空间上接得上；
- **缓出**：透明度用 `FastOutLinearInEasing`（前段几乎不动、后段迅速退干净），
  不再开头 50ms 就变半透明跟面板抢注意力。

单测 485 例（新增 `TemplateDraftTest` 4 例、`MigrationTest` 1 例）。

---

## v2.49 · 2026-11-16

四个 bug 修复 + A/B/C 三组补齐（全息卡收尾、渐进遮罩、无障碍/性能/通知）。**数据库不动**（仍 v26）。

### bug 1：面板展开时，右上角三颗不该露着

厘米记账是「菜单一开，触发它的图标就没了」——图标被吸进长出来的面板里。我们之前三颗一直在原地，
面板还正好压在它们上面，看着像菜单浮在按钮上方。现在 `showNotices || showSettingsMenu` 期间
胶囊 `alpha → 0`、`scale → 0.9`（130ms），关掉面板淡回。透明度不影响布局，锚点矩形不漂。

### bug 2：卡槽收起时应该看到余额

原来收起后卡上只写「抽出银行卡」，把那半截卡面的账户名也一起盖住了 —— 收起来等于白占 48dp。
现在卡槽是一行摘要：左账户名、右**余额**、右侧向下箭头；「抽出银行卡」这句提示下面那行开关已经有了。
实现上是**交叉淡入淡出**：`expand = (drawerH - 48dp) / (fullH - 48dp)`，卡面 `alpha = expand`、
摘要 `alpha = 1 - expand`，卡槽底色补一层该卡自己的渐变（否则淡出瞬间会露出页面底色）。

### bug 3：账户详情滑下去标题就没了

返回栏以前是 `LazyColumn` 的第一个 `item`，一滑就滚走 —— 翻到半年前的月份（整屏都是数字）时，
完全看不出自己在哪个账户里。现在把它移到滚动区外，并给 `BackTopBar` 加 `scrim = true`：
栏内一层「页底色 → 透明」的纵向渐隐，下面的账单是被渐渐吃掉，不会从标题上穿过去。

### 总览：区间条搬到标题右边

「换时间」是这个页面最高频的动作，但它长在内容第一行，往下看排行 / 账户 / 日历的时候就滑没了。
`TopBar` 新增 `titleTrailing` 插槽，胶囊「‹ 2026-11 ›」与「总览」同排；「回到今天/本月」跟着上去；
`widthIn(max = 132dp)` + 省略号兜住自定义区间的长标签，不会把导出按钮挤出屏幕。
滚动区里那条 38dp 横条删掉，首屏多出半张卡的高度。

### A 组 · 全息卡收尾

- **金属厚边**：`drawBehind` 里画 6 层错位暗色圆角矩形（档案 04 的 `z = ±0.8` 思路），
  越远越暗越透明，露出来的那条边就是厚度；偏移跟 `HoloTilt` 的 x/y 走，倾哪边露哪边。
  ⚠️ 必须写在 `clip` **之前**，写在后面就被裁进卡片里，永远看不到。
- **卡号滚动解锁**：背面卡号每 4 位一块、块间错峰 120ms，块内逐字符从 `((t*34) + i*7 + c*3) % 10`
  落定，末四位始终明文；确定性公式，不引 `Random`。
- **长名字等比缩字号**：按字数 12.5 / 11.5 / 10 / 9sp 四档，不再一律省略号。

### B 组 · 渐进遮罩

`TopBar` 的 `drawBehind` 在栏底之外再画 18dp 渐隐（`drawBehind` 不自动裁剪到布局边界）。
以前栏底是一条硬边界，内容滚到那里像「被切一刀」；现在是渐渐消失。

### C 组 · 无障碍 / 性能 / 通知

- **色弱友好配色**：`ui/theme/Theme.kt` 新增 `ColorAccessibility` 全局标记，`Expense` / `Income`
  改成**取值时**决定颜色（默认珊瑚红/松绿，开启后 Okabe-Ito 朱橙 `#D55E00` / 深蓝 `#0072B2`）。
  — 为什么这么做：收支色贯穿 140 多处，逐个传参改不完也守不住；读即生效，切开关全站跟着重组。
  开关在「设置 → 记账偏好 → 色弱友好配色」，prefs `color_blind`，启动时在 `init` 里回灌（避免冷启先闪红绿）。
- **首页性能**：`TxnDao.observeRecent(limit)` + `observeCount()`，首页不再为显示 5 笔而订阅整本账；
  「更多明细（共 N 笔）」改读 `COUNT(*)`。
- **通知补三条**（`vm/Notice.kt`）：
  - 往来款挂账 ≥ **30 天**未结清 → 提醒，点「看往来款」进应收应付（表里没有约定到期字段，用账龄）；
  - 数据体检异常（`DataIntegrity.check(...).healthy == false`）→ 待办，去设置页；
  - 还没设任何预算 → 待办，只在真没有时出现一次。
  `combine` 到 8 路之后引入 `NoticeExtras` 收口，新增 `NoticeArApTest` 8 例（边界 30 天、部分结清、应收应付分列）。

---

## v2.48 · 2026-11-16

标题分档 + 账户卡抽屉 + 总览重构 + 展开起点修正。**数据库不动**（仍 v26）。

### 标题：三档字号，把「标题」和「正文」分开

病根不是「标题小了 1sp」，是**同一档字号兼了两种用途**：14sp 既是正文也是卡片与分组标题，
16sp 既是列表项也是弹窗标题、还是页面名。于是任何一页扫过去都是平的。

`TypeScale` 拆成：

| 档 | 值 | 用途 | 之前 |
|---|---|---|---|
| `page` | 21sp | 顶栏页面名 | 16sp（v2.47 临时写死 21sp） |
| `title` | 17sp | 弹窗标题、卡片主标题 | 16sp |
| `section` | 15sp | 区块小标题（`SectionTitle`、卡内小标题） | 14sp（和正文同字号） |

`BackTopBar` 二级页标题 16 → **19sp**；`SectionTitle` 上下间距 18/8 → 16/7（字号变大但占位不变）。
全项目 28 处「用正文加粗当标题」逐处过了一遍，只提真标题（分组名、卡片名、表单小节），
不动金额数字与开关标签。设置页那种 11sp 大写小标签**不跟着放大** —— 它是标签，不是标题。

### 账户详情：全息卡抽屉化 + 统计卡默认收起

照反编译的 `AccountCardDrawerKt`：折叠高度 **48dp**、展开高度 = 宽度 / 1.586 + 12dp、
`spring(dampingRatio = 1.0f, stiffness = 340f)`（临界阻尼 + 刚度 340）。

- 卡面**始终按整卡高布局**，只是外层容器裁掉下半截 → 抽出来是「同一张卡」，不是换一张；
- 只在收起 / 动画途中裁剪：整卡时不裁，否则跟手倾斜的四角会被切掉；
- 卡槽里压一层 30% 墨 + 「抽出银行卡」；卡下方一行「抽出 / 收起银行卡」是明确入口（不能只靠点卡面猜）；
- **收起态点卡面 = 抽出**，展开态点卡面才是翻面 —— 不然收着的时候点一下只会翻个看不见的背面。

「这个账户」统计卡改为**默认收起**，收起时一行：本月支出 + 本月比上月 ±X% + 箭头。

### 总览：从「一页四屏」改成「一条纵向叙事」

原来的「构成 / 日历 / 排行 / 趋势」视图段全部删除。它是我们自己的信息架构 ——
进统计页先做一道选择题，而人真正想看的是「一路往下」：

```
金额（支出为主角） → 资金去向/来源 → 趋势 → 分类排行 → 账户流入流出 → 收支日历（默认收起）
```

- **金额卡**：支出 hero 27sp，收入与结余降为脚注；三处仍可点进明细。数字滚动改
  1000ms + `CubicBezier(0.34, 1.56, 0.64, 1.0)`（末段冲过目标再落回）；
- **资金去向 / 资金来源**：合并原来的「统计口径」卡与「支出分类」卡 ——
  「支出 / 收入」是这张图的条件，不是独立功能。标题跟口径变（厘米的原词）；
- **分类排行**：前 6 名横条（按第一名归一，不按总额，否则整排都是短须），
  底部「完整排行」才展开分类 / 标签 / 账户 / 商家四维表格；
- **账户流入流出**：`bundle.accountCats` + `accountIncomeCats` 按 id 合并，合计必然等于顶部数字；
- **收支日历**：收成一行入口，展开是原来的月历（按年仍是热力图）。

### 展开起点：从按钮本身，不是从按钮下面

`AnchorPanel` 之前把面板顶端一开始就钉在 `belowY`（图标下沿 + 6dp），而起始尺寸是图标那么大 ——
前几帧于是是「一个按钮大小的小方块，浮在按钮下面」。现在起点就是图标矩形本身
（`q = 0` 时与图标完全重合），随 `q²` 滑到图标下方 6dp，总共只走 46dp。
设置菜单也从左对齐改**右对齐**：齿轮在胶囊最左边，左对齐会让 200dp 面板朝右顶出屏幕、
被 clamp 后凭空往左跳一段。

### 动效令牌：`AppMotion` 补齐厘米那三组参数

| 令牌 | 参数 | 用在哪 |
|---|---|---|
| `roll()` | 1000ms + `CubicBezier(0.34,1.56,0.64,1)` | 金额滚动 |
| `drawer()` | `spring(1.0, 340)` | 卡抽屉、折叠卡 |
| `rotate()` | `spring(0.7, 520)` | 折叠箭头 |

顺手修 bug：账户页「往来款」的 `animateContentSize` 写在了 `if (expanded)` **里面** ——
展开那一刻容器才被创建，没有「变化前的尺寸」可比，于是收放一直是瞬间跳变。容器已提到 `if` 外。

单测 **472 例全绿**。

---

## v2.47 · 2026-11-16

顶栏形态收口 + 展开动画照厘米记账复刻 + 更新日志改短。**数据库不动**。

### 顶栏：三颗按钮 → 一颗椭圆胶囊

首页：设置从左上角搬回右上角，与通知、搜索装进**同一颗胶囊**（126×40dp）。
账户页的添加 / 类型 / 排序同样合并。左上角不再放按钮。

v2.45 把齿轮放左上角是为了解决「删掉 ☰ 之后左上角发空」，但那只是拿一个按钮去填洞。
真正的病根是**标题不像标题** —— 16sp 是「列表项标题」的字号，放在页面最上方读起来像一行说明。
所以这版两头都改：

- 标题 **16sp → 21sp**，`letterSpacing = -0.2sp`（大字号不散），无 `leading` 时左边距 6dp → 14dp；
- 按钮全收进右上角，左上角那点空白就成了留白。

`GlassPillGroup` / `GlassPillItem` 本身没改（v2.46 建的），只是从 2 颗扩到 3 颗，并让
首页 / 账户页共用同一套。锚点矩形仍取**单个 item** 的 `boundsInRoot`，不是整颗胶囊 ——
面板要从「铃铛那一格」长出来，不能从整颗胶囊长。

### 展开曲线：照反编译的厘米记账重写

反编译里这件事是 `TwoBodyGlassMenuKt.menuSizeAxes` 加 `br0.java` 的 SDF，**不是一条进度缩放宽高**：

| 通道 | 曲线 | 作用 |
|---|---|---|
| 宽 | `2x² − x³` | 前段慢、中后段快 → 先横向拉出「脖子」 |
| 高 | `x²` | 更晚起来 → 再纵向「鼓肚子」 |
| 圆角 | `20dp + bulge·sin(πx)` | 中段鼓成圆/椭圆（对应 SDF 的 `belly`），末段迅速定形 |

- `bulge = min(w,h) × 0.42`，再夹到 `min(w,h)/2`。所以面板中途会真的**变成一个圆**：
  比如通知面板在 q≈0.5 时是 161×160、圆角夹到 80dp，正好是圆。
- **圆角改成动态**：v2.44 的注释写「插值圆角会让 shape 每帧变，等于每帧重建裁剪层，会掉帧」——
  这个判断是错的。尺寸本来每帧在变，outline 本来就要重建，圆角只是多一个参数，**没有额外开销**。
- **锚边钉死**（这条比曲线更影响观感）：右对齐就钉右边缘 `x = anchorRight − w`，左对齐钉左边缘；
  竖直方向向下展开时顶端钉在图标下沿，翻到上方时改成底边钉住。整个展开只有一条边在动。
  早先的实现把 `x/y` 一起插值，面板「一边变大一边漂走」，看着像另开一张卡片滑进来 ——
  这才是之前和厘米差距最大的地方。

还没做的：厘米边缘是真 SDF，除了 `belly` 还有 `waist`（腰部横向收窄 19%，高斯）与 `shoulder`，
中间态边缘有「橡皮筋」的弯曲和收腰。我们受限于玻璃库只吃 `CornerBasedShape`
（换自定义 `Path` 会丢掉 lens 折射），只能做到「圆角鼓包 + 三条曲线」。

### 更新日志

`data/Changelog.kt` 的最近五版（2.43~2.47）压成每版 2~4 条短句，并在文件头写死写法约定：
**这是给用户看的** —— 一条只讲「用起来有什么不同」，不写变量名 / modifier / 库；技术细节留在本文件。

---

## v2.46 · 2026-11-16

顶栏形态对齐厘米 + 面板玻璃换成**真折射**。**数据库不动**。

### 面板玻璃：从「仿制白膜」改成「和删除账单同一种玻璃」

问题不在参数，在**宿主**。`AnchorPanel` 原来画在页面根 Box 里，而页面内的
`LocalGlassBackdrop` 被故意锁死为 `null`（v2.22.1 的教训：页面控件采样包含自己的图层
→ 采样递归 → RenderThread native 崩）。没有采样源，`liquidGlass` 只能走仿制路径：
一层半透明白膜 + 上沿高光，**背后不会被模糊、也不会被吸进边缘**。
和「删除账单」那个 `GlassOverlay` 真折射弹窗并排看，一眼就能看出偏薄、偏透。

改法：把面板搬到**浮层**上画（`GlassOverlayHost`，NavHost 那块 layer 外面），
于是它能拿到同一个 `backdrop`，用与 `GlassOverlay` **完全相同的参数**：

| | 之前（页面内） | 现在（浮层） |
|---|---|---|
| 档位 | `Regular` | **`Thin`**（与删除账单一致） |
| backdrop | `null` → 仿制路径 | **真 backdrop** → 真模糊 + 折射 |
| 遮罩 | 0.14 黑 | **0.22 深墨**（与 `GlassOverlay` 一致） |

- `GlassOverlayController` 新增 `showPanel(key, spec, onDismiss, render)` /
  `updatePanel(...)`，`GlassOverlayContent` 多一个 `panel: GlassPanelSpec?` 字段；
  `GlassOverlayHost` 按这个字段分流：有值画 `AnchorPanel`，没值画居中 `GlassOverlay`。
- `GlassPanelSpec(anchor, width, height, side)`：锚点坐标直接是 **`boundsInRoot`**（主 Window 坐标），
  v2.45 那套「图标矩形 − 页面根 Box 矩形」的 `rel()` 已删。
- `AnchorPanel` 不再接 `expanded`，改成**自己管进出场**：进场 0 → 1，
  收起时**先缩回图标大小再回调 `onDismiss`** —— 直接摘掉会让「缩回去」这一半完全没有，看起来是闪一下消失。
- `AnchorMenu` 拆成 `AnchorMenuItems(items)`（只留列表内容），壳由浮层负责。
- `HomeScreen` 用 `LaunchedEffect(showNotices/…, spec)` 挂载与摘除，`SideEffect` 推最新内容
  （通知列表、角标是状态，不推会一直显示第一次那份），`DisposableEffect` 在离开首页时收掉
  —— 浮层归 `AppRoot` 管，页面走了它不会自己消失。

### 右上角：两颗圆钮 → 一颗椭圆胶囊

对齐厘米记账的做法（它把「搜索」和「更多」装在同一颗胶囊里）。新建 `GlassPillGroup` +
`GlassPillItem`（`ui/components/GlassCircleButton.kt`）：

- 高 40dp，每颗图标占 42dp 宽 → 两颗粒子就是 84×40，`CircleShape` 在长方形上按短边算半径 =
  标准 stadium 胶囊。
- **`round` 必须留 `false`**：`round = true` 是给正圆用的径向高光，套到长胶囊上会变成中间一坨亮斑；
  胶囊要的是上沿高光 + 底边反射 + 直线厚度边。
- 按下时**只有被按的那颗图标**缩到 0.88，胶囊本身不动；跟手高光落在胶囊上（同一块玻璃，光要连续）。
- 角标相对「图标那个 30dp 小盒」定位，因此贴着图标右上角，不会跑到整颗胶囊的角上。
- `pointerInput` 全程不消费事件，点击仍归每颗图标自己的 `clickable`。

---

## v2.45 · 2026-11-16

**底栏 bug 修复** + 顶栏玻璃化 + 通知面板 morph + 往来款折叠。**数据库不动**。

### 修 bug：底栏「消失」

`BottomBar` 里新加的 `barStretch`（惯性拉伸）起初命名成 `stretch`，被 `BoxWithConstraints`
内层同名的 `stretch`（珠子横向拉长，静止值 **1.0**）遮蔽。结果 `graphicsLayer` 里算出
`scaleX = 1 + 1 = 2`、`scaleY = 1 − 1 × 0.7 = 0.3` —— 整条胶囊横向放大两倍、纵向压到三成，
视觉上就是「底栏没了，只剩底部一条灰线」。

- 改名为 `barStretch`，并在声明处写明「**这个名字不能叫 stretch**」；
- 教训：`BoxWithConstraints` / 大函数里的内层同名局部变量会静默遮蔽外层，Kotlin 不报警。

### 顶栏玻璃化（`ui/components/GlassCircleButton.kt` 新建）

- 40dp 玻璃圆钮：`liquidGlass(level = Regular, shape = CircleShape, round = true, showShadow = false)`。
  **走仿制路径**——页面内 `LocalGlassBackdrop` 恒为 null（v2.22.1 递归采样崩 RenderThread），
  真折射只有画到 `GlassOverlay` 上才拿得到，而顶栏按钮常驻、每帧采样代价太高。
  仿制路径给的是「淡色膜 + 上沿高光 + 底边反射 + 内光亮线」，和底栏胶囊同一套参数来源。
- 圆形**不做 `Modifier.shadow`**：部分机型把圆形 outline 离散成多边形，会在按钮外砸出一圈灰黑投影（v2.11.3）。
- 按下 `scale 0.94` + `pointer` 跟手高光；`pointerInput` **不消费事件**，点击仍归 `clickable`。
- 角标抽成 `BoxScope.CountBadge(count)`：`>9` 显示 `9+`，位置与旧 `IconAction` 一致。
- `TopBar` 新增 `leading` 插槽；首页把设置齿轮放回左上角（原来是 `Spacer(6.dp)`），
  账户页 / 总览页顶栏按钮同步换玻璃钮。

### 通知面板改成 AnchorPanel morph（`AnchorMenu.kt` 重构）

- `AnchorMenu.kt` 拆成 `AnchorPanel`（通用：任意目标尺寸 + 任意内容 + `AnchorSide` 左/右对齐）
  与 `AnchorMenu`（短菜单：定宽、按行高自动出高）。两者共用 `MenuMotion` 两体弹簧。
- **圆角定死 20dp 而不做插值**：起点是 40dp 圆钮，40dp 方块 + 20dp 圆角恰好是正圆，
  所以第一帧天然是圆的；反过来插值圆角会让 `liquidGlass` 的 `shape` 每帧变，
  等于每帧重建裁剪层，通知面板内容多会掉帧。
- 终点还会**自动翻转**：图标下方放不下（`belowY + tH > 屏高 − 8dp`）就翻到图标上方。
- 通知面板：`targetWidth = min(360dp, 屏宽 − 32dp)`、`targetHeight = min(520dp, 屏高 × 0.58)`
  （再高会盖住底栏，也不像「从按钮里长出来」而像整页弹窗），内容 `verticalScroll`。
- **通知不再走 `GlassOverlay`**：那条路能真折射，但没法从铃铛位置长大；现在统一为页面内 morph，
  玻璃退成仿制档。`HomeScreen` 里那套 `glassOverlay.show("notices")` + `DisposableEffect`
  全部删除，`noticesNow` / `badgeNow` 两个 `rememberUpdatedState` 也一并删除（不再有「浮层 lambda
  只创建一次」的问题）。
- `BackHandler(enabled = expanded)` 放在早退**之前**：否则动画第一帧（`p = 0`）返回键会落到首页
  的「再按一次退出」。

### 往来款可折叠（`AccountsScreen.kt`）

- 标题行整行可点（只让箭头可点命中区太小），`KeyboardArrowDown` 按 `−90°` 旋转表示收起。
- 收起时右侧显示摘要「待收 ¥X · 待还 ¥Y」（全 0 时显示「暂无」），展开时显示「点任意一格看明细 ›」。
- 状态用 `rememberSaveable`，切页回来保持；默认展开（新用户得先知道这里有东西）。
- 内容用 `Column(animateContentSize())` 包一层，收起/展开高度平滑过渡。

---

## v2.44 · 2026-11-16

**信息架构重整**（§2.3）+ 十项交互打磨。**数据库不动**，覆盖安装数据零变化。

### 信息架构（这一版的重点）

- **删掉了左侧抽屉**：抽屉 6 项里 5 项在别处都有入口（点标题切账本、顶栏 🔍 搜索、设置里的备份与帮助），只剩「设置」独有 —— 而设置正是抽屉的出口。新层级为：**底栏 3 Tab → 顶栏 3 按钮（🔔 / 🔍 / ⚙）→ 设置页（唯一总目录）**。`AppRoot.kt` 一次性删掉 `ModalNavigationDrawer` / `DrawerContent` / `DrawerSection` / `DrawerItem` / `drawerState` / `go()` 共 157 行；`TopBar` 的 `onMenu` 入参一并移除（死代码）。
- **齿轮锚点菜单**：点顶栏齿轮不直接跳设置，先 morph 成一张三项目录（设置 / 数据备份与恢复 / 帮助与反馈），补上抽屉删掉后最常用的两条捷径。
- **往来款并入账户页**：借贷（待收回 / 待归还）与应收应付（应收款 / 应付款）原先挂在总览页，但它们是**时点数据** —— 总览切区间时不会变。搬到账户页净资产卡正下方的「往来款」卡，四格可点。总览页从此**只放随区间变的数据**。
- **「概览」改名「构成」**：与页面名「总览」同义反复。四视图现在是 `构成 · 日历 · 排行 · 趋势`。
- **洞察收成一行**：`OverviewPanes.kt` 从「3 条摘要 + 分隔线 + 生成完整洞察」压成「1 条 + 查看全部洞察（N 条 · 共四组）」。总览上半屏终于还给图表。
- **顺带清死代码**：`OverviewPanes.kt` 删掉 `ArApTableRow` / `LendCell`（57 行，随往来款搬走后无人调用）。
- **IA 两条硬规矩**（写进 `OverviewScreen.kt` 顶部注释）：① 总览页只放会随区间变的数据，时点数据一律去账户页；② 第一个视图叫「构成」不叫「概览」。

### 交互与视觉

- **环形图最小角挤出**（`ui/components/Charts.kt`）：新增 `donutSweepAngles(values, totalDeg, minDeg = 6f)`。约束型比例分配 —— 不足 6° 的片钉死在 6°，剩余角度在未钉死的片里按比例重分，循环到没有新的片被钉死；浮点尾差补到最大片，保证总和精确 360°。0.5% 的分类从 1.8°（118dp 环上约 1.5px）变成可见的 6°，大项几乎不受影响。`LegendList` 每行同时包上 `PressLens`。
- **点按涟漪透镜**（`ui/components/PressLens.kt`，新建）：中心径向渐变三层（0.34 / 0.16 / 透明）+ 双环高光（0.28 @ 0.94r、0.12 @ r），按下 120ms 展开、松手 220ms 收回。**KDoc 里写明这不是真折射**：页面内 `LocalGlassBackdrop` 恒为 null（v2.22.1 递归采样会崩 RenderThread），只能走仿制路径。`AppMotionLevel.Off` 或 `LocalReduceEffects` → 整段跳动画；`Lite` → 不画双环。
- **手势必须手写**：`PressLens` **不能**用 `detectTapGestures` —— 它按下即 `down.consume()`，会把同区域上层「长按结余卡看小票」的 `pointerInput` 吃掉，外观正常但长按悄悄失效。改为 `awaitEachGesture` + `awaitFirstDown(requireUnconsumed = false)`，全程不消费，自己按 `viewConfiguration.touchSlop` 判断是否算点击。需要的 `positionChange()` 是 `androidx.compose.ui.input.pointer` 的扩展函数，**必须显式 import**（漏了报「Expression 'positionChange' of type 'Boolean' cannot be invoked as a function」）。
- **账本切换过渡**（`ui/HomeScreen.kt`）：`Animatable` 从 0 → 1，`tween(340, FastOutSlowInEasing)`，作用在 `alpha = 0.35 + 0.65t` 与 `scale = 0.985 + 0.015t`。用 `lastLedgerKey` 闸门跳过首启的 `0 → 真实 id`，否则每次冷启都白播一次。
- **底栏惯性拉伸**（`ui/AppRoot.kt` 的 `BottomBar`）：拖动时算 `vel = vel*0.7 + (dx/dt)*0.3`（0.3 低通），`stretchRaw = (vel * 0.055).coerceIn(-0.07, 0.07)`，通过 `animateFloatAsState` + `spring(dampingRatio = 0.72)` 松手归零。视觉是 `scaleX = 1 + s` / `scaleY = 1 - s*0.7` + `TransformOrigin(0.5f, 1f)` —— 底边不动，只往上长。**先算速度再更新 lastX**，顺序反了永远是 0。
- **全息卡箔光**（`ui/components/CardFace.kt`）：`drawHoloPointer` 之后调 `drawHoloFoil(tx, ty)`。四色（紫 / 青 / 金 / 粉）五段 `linearGradient` 主虹彩 + 一道镜面亮带，`mag < 0.03` 时直接 return。用 `hypot(tx, ty)` 而不是 `cos⁴` —— 箔光在**倾斜时最明显**，`cos⁴` 会反过来把正面做成高亮。
- **热力图立体柱**（`ui/components/HeatmapChart.kt`）：Canvas 高度 `+ HeatLiftDp(4dp)`；格子画成「柱身（`face.copy(alpha = 0.55f)`，宽 `cell*0.64`，圆角 `cell*0.16`）→ 顶面 → 顶面高光（`cell*0.68 × cell*0.16`）→ 今天描边」，`lift = liftPx * (level / 4f)`。柱身用 `face` 降透明而不是 lerp 到黑 —— 后者在深色主题下会变成一排黑柱。分档仍是 P95 阈值，不受柱高影响。
- **锚点菜单 morph**（`ui/components/AnchorMenu.kt`，新建）：`AnchorMenu(expanded, anchor: Rect, items, onDismiss, panelWidthDp = 200)`。起点是图标矩形（圆），终点右对齐屏幕、在图标下方 6dp。`moveT = prog/0.65`、`sizeT = (prog-0.15)/0.85`，宽用 `sizeT`、高用 smoothstep，圆角从 `startW/2` 插值到 18dp；内容 alpha 走自己的弹簧。遮罩 `0.10 * prog`，点外面 dismiss。**KDoc 诚实标注**：厘米记账是真 AGSL morph，这里是矩形 + 圆角插值，中间 30% 是直边。
- **菜单物理**（`ui/components/MenuMotion.kt`，新建）：两体模型 = 两套不同刚度的 spring（背板 `420f/0.78`、内容 `240f/0.92`）。**不手写积分器** —— 掉帧会发散，而 Compose `Animatable` 被取消时会保留当前值与速度，打断后能免费续上。
- **图标扩到 179 个**（`ui/CategoryIcons.kt`）：居家生活 +6（租 / 房贷 / 物业 / 停车 / 维修 / 快递）、理财收入 +4（利息 / 报销 / 税费 / 会员）、人情往来 +1（红包）。
- **`IconAction` 加 `modifier` 参数**（`ui/components/Common.kt`）：锚点菜单要挂 `onGloballyPositioned` 拿图标矩形。

### 测试

- `DonutAngleTest.kt`（9 例）：比例分配、单片保底、多碎片、**连锁抬升**（刻意构造 `97694 + 1806 + 5×100`，5 片抬到 6° 后中块掉到 5.99°，必须再迭代一轮）、零金额、100 片退化平分、单片 360°、空列表、全零不 NaN。
- `MenuMotionTest.kt`（3 例）：背板刚度 > 内容刚度且比值落在 0.4~0.8、阻尼 0.5~1.0、内容阻尼 ≥ 背板（内容要更「黏」，先到后停）。

---

## v2.43 · 2026-11-16

**标签颜色**（§3.3）+ **优惠双模式**（§3.3）+ **互转实际到账**（§3.3）+ **月末结账提醒**（§8.10）+ 无障碍 / 大字号。数据库升到 **v26**。

- **新增**：**标签颜色** —— `tags.colorIndex`（0~7），配色表在 `ui/CatStyle.kt` 的 `TagPalette`，**下标即持久化值**（换序等于把老用户的颜色全打乱，定下就别动）。0 号必须是青色：升级前所有标签徽标都是这个青，默认值落 0 才能「老数据视觉不变」。新标签自动取 `tags.size % 8`，用户不配色也能一眼区分。
- **新增**：**标签调色板弹窗** —— 放在标签管理行的调色板按钮上，**不**塞进行内：标签行整体是可点区域（点它 = 看该标签的账单），行内再放 8 个色点会变成「点哪都跳转」。弹窗写在 `ModalBottomSheet { }` 之外，必须显式 `inSheet = true`（弹窗宿主铁律）。
- **新增**：**优惠双模式** —— 「按优惠额」/「按原价」两个胶囊，落库永远是 `discountCents`（口径、统计、导出、备份都不用改）。两个口径互为补数（原价 + 优惠 = 金额），所以切换时换算是同一个式子 `cents - cur`，用户不用自己拿计算器减。`TextInputSheet` 为此新增 `header` 插槽（把 `draft` + `setDraft` 交给调用方，才能做到「切模式顺手换算框里的数字」）。
- **新增**：**互转实际到账金额** —— `txn.toAmountCents`（0 = 与转出相同，老账单全是这个语义）。`Repository.transferInCents()` 只在 `accountDeltas` / `deltaFor` 里用；**`effectiveCents` 不用**：互转本来就不计收支，把差额算成支出会让「总资产变化」与两个账户的净变化对不上。差额只体现在「两个账户余额变化之和 = −差额」，这正是手续费该有的样子。
- **新增**：**月末结账提醒** —— `data/MonthClose.kt` 纯函数：只在**本月最后 3 天**、**本月已记过 3 天以上**、且**已过日期里缺 5 天以上**才提醒；不在次月追着提上个月（那时用户看的是新月份，点进去也跳不到正确区间）。通知中心放在「提醒」级而非「待办」——空档那几天可能真没花钱，不该像「N 笔没选账户」那样硬性计入待办。
- **改进**：**无障碍** —— `ICON_LABELS` 补齐 DeleteOutline / FileDownload / Menu / NotificationsNone / Palette / Sort / ContentCopy / RestoreFromTrash / DeleteForever / DriveFileMove / SwapVert，未登记时 `iconLabelOf` 会退回「操作」，TalkBack 读出来是一排「操作、操作」。
- **改进**：**大字号** —— 傻瓜模式顶部的收支切换与日期胶囊从固定 `height(30/32dp)` + `width(56dp)` 改成 `heightIn / widthIn(min) + padding`，系统字号 1.3× 以上不再裁掉半行文字。
- **数据库**：**升到 v26**，两列纯增量（`tags.colorIndex`、`txn.toAmountCents`，均 `NOT NULL DEFAULT 0`）。老标签仍是青色、老互转仍是等额到账，金额与统计一分不变。

---

## v2.42 · 2026-11-16

**记账模板**（§8.6）+ **面板内切账本**。数据库升到 **v25**。

- **新增**：**`bill_template` 表** —— `ledgerId / name / type / amountCents / categoryId / accountId / note / merchant / tagIdsCsv / pinned / useCount / createdAt`。**不做互转与借贷模板**：那两类要两个账户，「填一半」比重新记更慢，且方向极易填错。
- **新增**：**面板顶部模板横条** —— 固定在类型 Tab 下（不放滚动区，滚下去才看见就失去意义），最多 8 个；末尾「＋存为模板」把当前这笔存下来。排序在 SQL 里做完：`pinned DESC, useCount DESC, createdAt DESC`，面板与管理页共用同一顺序。
- **新增**：**套用清洗**（`BillTemplateDraft.kt` 纯函数，14 例单测）—— 分类 / 账户被删 → 清成 0（带悬空 id 会写出「查不到名字的分类黑洞」）；标签只丢掉已删的；金额 ≤ 0 视为不预填（显示 0 元会让保存键变灰，用户以为坏了）；`TRANSFER` / `LEND_BORROW` 脏数据兜底成支出。
- **新增**：**模板管理页**（设置 → 账本与分类 → 记账模板）—— 改名、置顶、改默认金额、删除。**不提供新建**：模板内容就是一笔账，空白表单里从零填等于重记一遍，新建只从「存为模板」来。
- **改进**：**桌面「模板记账」小组件改用真模板** —— 以前按分类使用频次猜四个常用分类，点进去还得自己填金额。现在有模板就显示模板名并带 `extra_template_id`，进面板后整条填好；模板不足 4 个用常用分类补齐，同名跳过（否则两个格子看起来一样）。
- **新增**：**面板内切账本** —— 多账本时顶部多一颗账本胶囊。切换后已敲的金额 / 备注 / 日期保留，**清掉属于旧账本的分类 / 账户 / 标签**（否则保存会写进悬空 id）。
- **数据库**：**升到 v25**，纯新增表（`CREATE TABLE` + `ledgerId` 索引），既有表一列未动；备份导出走 `userTables` 全表遍历，模板自动进备份，`REF_RULES` 补三条引用校验。

---

## v2.41 · 2026-11-16

**信用卡额度与账单日** + **单账户统计** + **预算循环 / 结转 / 层级**（总清单 §4.2 + §8.2）。

- **新增**：**信用额度 + 每月账单日** —— `account` 加 `creditLimitCents` / `creditStatementDay`。账单日只给到 28 号（29~31 在短月份不存在，银行也只给到 28），决定「哪一段消费算本期」。**额度不进净资产**——那是银行授信，不是你的钱。
- **新增**：**信用卡摘要卡** —— 本期账单（带已出账区间起止）、可用额度、未出账、距还款日。核心是 `data/CreditCard.kt` 的纯函数：`lastStatementDay` 必须处理「账单日 5 号、今天 3 号 → 最近账单日是上月 5 号」这种跨月；`nextDueDay` 把 31 号夹取到 2 月 28/29。13 条固定日期的单测钉住。
- **新增**：**单账户统计** —— 近 14 天支出柱 + 本月比上月（上月无数据写「上月无支出」，不算 +100%）+ 近半年余额折线（按 `[min, max]` 归一，负余额不出画布）。余额序列 = 当前余额 − 该月末之后的所有净变化，走 `Repository.accountDeltas`，不另起口径。
- **新增**：**预算自动循环** —— `budgets` 加 `recurKind`（0 不循环 / 1 每月 / 2 每周 / 3 每年）。**区间现算不落库**：落库就要有「谁负责往前推」，要么开 App 改表、要么靠闹钟，两条都有副作用。`data/BudgetPeriod.kt` 一个纯函数解决，19 条单测钉住边界（跨年、周日、周一切周）。
- **新增**：**上月结转** —— `carryOver` 开启后，上期剩余加到本期可用；**超支按 0**（`coerceAtLeast(0)`），不把负数压到下期。`BudgetProgress.totalCents = amountCents + carriedCents`，`amountCents` 本身不动——改额度会让历史对比失真。
- **新增**：**预算层级** —— `parentId`，只做展示汇总：子预算缩进、父预算写「含 N 项子预算」。编辑面板的上级候选**只列顶层且排除自己**（避免自环导致缩进死循环）；列表 `flattenBudgets` 带兜底——上级被删后子预算不能从列表里消失。
- **改进**：循环预算的卡片副标题写「11 月」「11/16 那周」「2026 年」；`daysLeft` 改用 `BudgetPeriod` 现算的期末，不再读库里的 `endMillis`。
- **数据库**：**升到 v24**。五个 `ALTER TABLE ... ADD COLUMN`（account×2、budgets×3），全部 `NOT NULL DEFAULT 0`。迁移测试额外钉住「老预算必须是 `recurKind = 0`」——否则升级后一条已结束的老预算会突然变成「每月循环」。

---

## v2.40 · 2026-11-16

**按周视图** + **下钻浮层** + **删除撤销** + **批量改标签** + **搜索多维度**。

- **新增**：**按周看账** —— 总览范围段从 4 项变 5 项（最近 7 天 / 按周 / 按月 / 按年 / 自定义）。`StatsPeriod.WEEK` 其实 v2.31 就有（趋势图一直能画近 4 周），只是区间条上没有入口。周一到周日为一周，与收支日历格子同一口径；日历视图里按周的 ‹ › 一次挪一个月。
- **改进**：**下钻减重（§5.4）** —— 点分类图例 / 排行表格 / 洞察条目不再整页跳走，改为当前页弹 `GlassOverlay` 浮层：合计 + 前 20 笔 + 「查看全部 N 笔」。浮层内容与明细页共用同一个 `matchesSpec` 谓词，所以「面板里看到的就是整页里看到的」。拿不到浮层宿主时退回整页，行为不变。
- **新增**：**删除撤销** —— 删除后提示条带「撤销」动作（`SnackbarResult.ActionPerformed` → `restoreTxnsByIds`）。只覆盖余额跟着回滚的普通删除；「余额保持不变」那条路径会补一笔余额调整单，撤销反而让数字更乱，故不给入口。
- **新增**：**批量改标签** —— 多选操作栏加「修改标签」，语义是**覆盖**不是追加（覆盖空列表即清空）。
- **改进**：**批量操作先说影响范围** —— 删除 / 改分类 / 改账户 / 改标签 / 移动账本的弹窗都显示「影响 N 笔 · 支出 ¥X / 收入 ¥Y」。
- **新增**：**搜索筛选扩成 9 维度（§8.1）** —— 账户 / 分类 / 类型 / 标签全部多选；时间加**自定义区间**（`timeKind = 5`）；新增**排除关键词**（空格分隔，备注 / 对方 / 商家命中即剔除）。`SearchFilter` 从 5 个字段扩到 10 个，`badgeCount` 跟着扩。
- **新增**：**智能账单** —— 筛选组合存 prefs（`saved_searches`，JSON，不建表），抽屉「更多」直达。标签按 **id** 存，标签改名后已保存的条件依然有效（新增 `TxnTagId` 投影 + `observeTagIdsByLedger`）。
- **数据库**：**未变**，仍是 v23。新增的只有一条查询投影，不动表结构。

> **口径铁律（写进 PRD）**：新增任何统计视图，一律从 `StatsBundle` 多读字段，不许自己扫一遍账单。四个排行的合计能对上顶部数字，靠的就是这条。

---

## v2.39 · 2026-11-15

**排行四维度** + **口径透明化** + **通知中心** + **洞察 2.0**。

- **新增**：**排行补上三个维度** —— 总览 → 排行顶部在「分类 / 标签 / 账户 / 商家」之间切换。标签维度是这版最有用的一个：数据一直在库里，以前只能靠搜索按标签翻，现在能直接看到「报销花了多少」「孩子花了多少」。四个维度全部从同一个 `StatsBundle` 出数，合计与顶部数字对齐（标签一对多，一笔挂两个标签会分别计入，页面有说明）。
- **新增**：**口径透明化** —— 数字带下方一行小字 `含 退款冲减 ¥X · 优惠 ¥Y · 手续费 ¥Z`，点开是完整公式弹窗（`CaliberDetailDialog`）。「数字比预期少」这件事从此有据可查。
- **新增**：**退款口径开关** —— 设置 → 记账偏好。默认「冲减支出」，可切「计入收入」。两种口径**结余恒等**，只改收入 / 支出的分解；只影响统计，不影响账户余额（余额永远按真实现金流）。实现是 `StatsCaliber` 贯穿整个 bundle，含趋势 / 日历 / 月度桶 / 环比，不新增第二套口径。
- **新增**：**通知中心**（§9）—— 首页右上角铃铛 + 角标，`GlassOverlay` 浮层面板。原来首屏的三块全宽卡片（周期补记 / 未选账户 / 异常账单）全部收纳，分「待办 / 提醒 / 发现」三级；**发现类不计角标**，避免角标常年红着被无视；支持「全部已读」（prefs 记 key，条目仍保留，因为待办还得做）。不建表，全部派生。
- **新增**：**洞察 2.0**（§10）—— `vm/Insight.kt` 规则引擎，四组（结构 / 对比 / 节奏 / 行动）约 15 条规则，每条带 `reason`（数字依据）与 `InsightEvidence`（可下钻）。概览摘要卡 3 条 + 「生成完整洞察」；独立页 `InsightScreen` 五段式全文，可复制、可分享。
- **改进**：洞察跟着**页面所选区间**走（老版写死「本月」），且空区间也给说明，不再整块消失。
- **数据库**：**未变**，仍是 v23。

> **口径铁律（写进 PRD）**：新增任何统计视图，一律从 `StatsBundle` 多读字段，不许自己扫一遍账单。四个排行的合计能对上顶部数字，靠的就是这条。

---

## v2.38 · 2026-11-15

**商家字段** + **补账户 / 三处删除确认的弹窗修复**。

- **新增**：**商家** —— 记一笔属性胶囊里的「商家」，记录这笔钱花在哪家店。带历史记忆（输入时按以前填过的商家给候选，与备注同一套聚合），首页列表显示成「时间 · 商家 · 备注」，账单详情单独一行。
- **新增**：商家进统计链路 —— 搜索按商家命中（原因标「商家」）；CSV 导出多一列「商家」，**追加在第 17 列**，老 16 列文件照旧正确导入（`autoMap` 里 fallback=16 越界即 -1）；Excel 导出、完整备份（整表 dump）、导入模板同步。
- **修复**：**补账户页面点「选账户」弹窗看得见点不到** —— 那个「选择账户」弹窗写成 `Dialog { }` 的**兄弟节点**，组合上仍在主窗口 → `inMainWindow()` 判定为「主窗口」→ 走玻璃浮层 → 被本页那个全屏对话框窗口盖住。现在挪进对话框内容里。
- **修复**：**账户类型 / 标签 / 互转类型管理里的 `ConfirmDialog`**（类型下没有账户时的删除确认）同样写在 `ModalBottomSheet` 外面，被面板窗口盖住。`ConfirmDialog` 新增 `inSheet` 参数并在这三处显式传 `true`。
- **数据库**：`txn` 升到 v23（`ALTER TABLE txn ADD COLUMN merchant TEXT NOT NULL DEFAULT ''`），只加列不清库。

> **一条经验（写进 PRD 铁律）**：v2.37 的自动判定只覆盖「组合在独立窗口内部」的弹窗。弹窗如果写成那个窗口的**兄弟节点**，组合上仍算主窗口，自动判定会误判为「可以走浮层」——这类必须靠 `inSheet = true` 显式声明。

---

## v2.37 · 2026-11-15

**弹窗宿主改为自动判定**：独立窗口里的弹窗不再被主界面盖住。

- **修复**：卡片液态玻璃打开后，一大片界面的弹窗又看不见、点不到了 —— 账户类型管理 / 标签管理 / 互转类型管理里的删除确认、小票与报表里的确认框、帮助页的提醒排查弹窗，全部同款。原因和 v2.35/2.36 那个「胶囊点不动」完全一样：弹窗画在**主界面**那层玻璃浮层上，而它自己住在一个**独立窗口**（底部面板 / 独立对话框）里，层级天然低一层，被完整盖住。只要卡片玻璃是关的，这些弹窗就走系统 Dialog，所以以前看不出来。
- **修复**：**改成自动判定宿主窗口** —— 弹窗挂载时比较自己的 `rootView` 和主窗口的 `rootView`，不一致就说明在独立窗口里，一律走系统 Dialog。不再依赖「每个调用点记得写一行 `inSheet = true`」，那正是上一版漏掉的地方。
- **改进**：以后新增面板 / 弹窗不用手动标记，漏写也不会重踩。

---

## v2.36 · 2026-11-15

### 2.36.0：胶囊还是点不动 —— v2.35 的修复被一对花括号截断了

**上一版修错了位置**，所以现象一模一样：口径、标签点下去没反应，而且一眼就能看出弹窗还是「带折射的玻璃」——说明它压根没换宿主，仍旧画在主界面那层浮层上，被面板压着。

真因在 `AddEntrySheet.kt`：v2.35 把 `LocalGlassOverlay provides null` 写在面板内容的开头，但那段 `CompositionLocalProvider` 的**右花括号提前收在了面板主体结束处**。于是开关只罩住了面板本身，下面那一堆弹窗（口径 / 标签 / 备注设置 / 时间）全落在开关外面，照旧走折射浮层。

**时间选不了也是同一个病**：日期用的是 Material3 `DatePickerDialog`（系统窗口，天然在上层），时间用的是应用内 `AppDialog`（走浮层），所以出现「日期能选、时间点了没反应」。

**改法（两层，互相兜底）**

- 把 `CompositionLocalProvider` 的收口挪到面板内容最末尾，整块面板（含所有弹窗）都在开关范围内。
- 更关键的一层：口径 / 标签 / 时间 / 备注设置这四个弹窗**显式**传 `inSheet = true`，不再依赖「作用域」这种看不见的约定 —— 谁在面板里被调用，谁自己声明。以后新增弹窗忘传也还有第一层兜底。

代价：面板内的弹窗是系统窗口模糊 + 半透明，没有真折射（独立窗口采不到宿主画面）。面板外的弹窗仍是真折射玻璃。

---

## v2.35 · 2026-11-15

### 2.35.0：两颗胶囊点不动（真因是弹窗被面板盖住）+ 高度回退

**先说结论**：不是点击没接上，是弹窗弹出来了但你看不见。

记一笔面板是 `ModalBottomSheet`，也就是一个**独立窗口**。而「统计口径」和「选择标签」这两个弹窗走的是玻璃浮层通道 —— 那层浮层画在**主界面**的 Window 里，层级比面板低一层，于是被面板完整盖住。点下去确实有反应，只是结果藏在面板背后。

日期和时间没这个毛病，因为它们本来就是系统 Dialog（独立窗口，天然在最上层）。这也解释了为什么只有这两颗胶囊「坏」。

**改法**

- 面板内部关掉玻璃浮层通道，里面的弹窗一律走系统 Dialog（独立窗口，层级正确）。
- 顺带修掉同一毛病的另外三处：**账户类型删除时的「迁移到哪个类型」**、**互转类型删除时的同款确认**、**自定义预算的选项列表** —— 这三个以前同样是点了看不见。

代价：这几个弹窗没有真折射玻璃了（独立窗口采不到宿主画面，物理限制）。

**高度回退**

上一版把面板高度改成跟随内容（`heightIn(max = 屏高 × 0.90)` + `weight(1f, fill = false)`），真机上换来两个坏处：弹出明显变慢（要先量一遍内容才知道多高）、高度在入场动画中途跳一下。现在回到固定 `fillMaxHeight(0.93f)`，备注到键盘之间那段空隙先留着。

---

## v2.34 · 2026-11-15

### 2.34.0：记一笔顺手修正（键盘重排 + 胶囊按频率排序 + 面板自适应高度）

**键盘重排**

```
+  1  2  3 │ C
−  4  5  6 │ ⌫      ← 长按清空
×  7  8  9 │ 再记
÷  .  0  = │ 保存
```

- 四个运算符竖排在最左**窄列**（只占 0.62 份宽），`C` 让位收进右边工具列。
- 数字键和「保存」都比上一版**宽约 15%**（62dp → 71dp）。
- 上一版把 `÷` 单独放到右列、`C` 留在左上角，拇指要跨整个键盘去够 —— 这次回归一列到底。

**胶囊按频率排序**

| 位置 | 胶囊 |
|---|---|
| 前排（一进来就可见） | 日期 · 时间 · 口径 · 标签 · 应收应付 |
| 末位（需右滑） | 退款 / 手续费 / 优惠（仅收入类型） |

上一版把退款三颗排在口径和标签前面，一屏只放得下四颗 → 「不计收支预算」和「标签」被推到屏幕外，看起来像点不动。

高频胶囊文案也压短了：`今天 周日` → `今天`、`计入收支和预算` → `计入`、`应收 / 应付` → `应收应付`。

**面板高度自适应**

`fillMaxHeight(0.93f)` 改成 `heightIn(max = 屏高 × 0.90)`，内容区 `weight(1f, fill = false)`。
内容不够高时面板整体收短，备注下面到键盘之间不再留一段空白；内容多时照旧滚动。

**金额回归右侧**

算式上线后金额 `Column` 误用了 `weight(1f, fill = false)`，只取内容宽 → 金额贴到分类名右边。改回 `weight(1f)`。

---

## v2.33 · 2026-11-15

### 2.33.0：记一笔手感（运算符常驻 + 胶囊钉底）

**键盘换了**

```
C  1  2  3 │ ÷
+  4  5  6 │ ⌫      ← 长按清空
−  7  8  9 │ 再记
×  .  0  = │ 保存
```

- **运算符常驻**：不再需要点「计算器」整块换布局。任何时刻按 `+ − × ÷` 都会把当前金额接进算式，之后按的数字进算式。
- **金额行直接显示算式**（`12.5+3×2`），下面一行小字 `= ¥18.50`。按 `=` 或直接保存都按求值结果入账。
- **求值仍带优先级**：`2+3×4 = 14`。厘米记账是左到右得 20，这点刻意不抄。
- 键盘状态（金额 / 算式 / 编辑旧账时的「首键整体替换」标记）收进纯函数 `keypadPress`（`ui/EntryKeyboard.kt`），19 例单测钉住按键序列。

**胶囊钉底**

日期 / 时间 / 退款 / 手续费 / 优惠 / 口径 / 标签 / 应收应付从滚动区搬到键盘正上方，横向滚动单行。以前展开分类网格后，这几颗胶囊要往上滚两屏才点得到。

**标签直显名字**

`标签 · 3` → `聚餐、报销 +1`（最多两个名字 + 「+N」）。

---

## v2.32 · 2026-11-15

### 2.32.0：三合一落地（一页四视图）

抽屉里的「报表」「收支日历」两个入口消失了，它们和总览合成一页：

```
总览（底栏 Tab3，名字不变）
├─ 区间条   ‹ 11月9日 ~ 11月15日 ›        ← 四个视图共用，切视图不重置
├─ 视图段   概览 · 日历 · 排行 · 趋势
├─ 范围     最近 7 天 / 按月 / 按年 / 自定义
├─ 概览     收支结余 + 预算 · 分类环形/气泡 · 洞察 · 资产借贷 · 应收应付
├─ 日历     月历格子（点天看明细）；范围=按年时变成近一年热力图
├─ 排行     分类表格（笔数/金额/占比），点行进明细
└─ 趋势     区间折线 · 本月累计 · 环比 · 月度柱 · 分类逐月
```

**为什么合并**

三页本来就是同一件事——「给定区间 → 聚合成几种视图 → 点任意一块下钻」——被切成三份。
每份各写一套时间选择器、各算一遍聚合（v2.31 之前甚至连数字都不一致）。
用户想看「这个月花了多少」，先要决定从哪个门进。

顺带说清了两件事：**热力图就是日历的另一种密度**（一天一格，一个有数、一个只有颜色深浅），
所以它归进了日历视图的「按年」形态；**导出不属于任何视图**（它永远跟随当前区间），
所以提到了顶栏常驻。

**修掉一个真回归**

v2.31 抽 `StatsPeriod` 时把「按日」写成了 **1 天**（决策 D3 是「最近 7 天」）。
于是趋势图有 7 个点、上面的合计只算当天，两个数字互相矛盾。
现在 `DAY` 的起点是 `anchor - 6 天`，合计 / 分类 / 环比 / 日均全部按 7 天算，
区间条文案也改成写日期段（翻到过去不再冒充「最近 7 天」）。

**改了什么**

- 新建 `ui/OverviewPanes.kt`（概览 / 排行 / 趋势）、`ui/OverviewCalendarPane.kt`（日历 + 热力图）、
  `ui/OverviewExport.kt`（导出弹窗）；`OverviewScreen.kt` 退化成容器（顶栏 + 区间条 + 两个切换器）。
- 删除 `ReportsScreen.kt`、`CalendarScreen.kt`，删除 `Routes.REPORTS` / `Routes.CALENDAR`，
  抽屉去掉「报表」「收支日历」两项。
- 日历不再有自己的 `_calAnchor`：月份跟着统一的区间锚点走，`shiftCalMonth` / `resetCalMonth` 一并删除。
  日历视图里翻页一次翻一个月（按日模式下 7 天的箭头在月历上看不出变化）。
- 新增 `AppViewModel.overviewView`（内存态，冷启动回概览）。

**验收**

单测 **339 → 341**（`StatsPeriodTest` 改 2 例为 7 天语义、`StatsBundleTest` 加 1 例
「按日合计是最近七天而不是当天」）。

---

## v2.31 · 2026-11-15

### 2.31.0：统计口径统一（三页对账）

这一版界面一行没改，但修掉了五个「数字对不上」的真问题，并把三页的统计口径收成一处。
它是「总览 / 报表 / 日历 三合一」的第一块地基（重构文档 §2.5 Step 1）。

**为什么三页会对不上**

同一段时间，总览页（`buildStats`）、报表页（`buildReport`）、日历页（`calDays`）
各扫一遍账单、各写一套区间判断，其中三处算错：

| 现象 | 原因 |
|---|---|
| 总览环形图里有块假的「未分类」 | 一级分类的 `parentId` 是 0，大类口径把它当成「未分类」；报表用的 `parentName` 是对的 |
| 点一级分类图例显示全部账单 | 切片 id 取到了 0，而 0 是「其他」合并桶「不可下钻」的标记 |
| 分类逐月趋势一半月份是空的 | 取数窗口只按趋势开（按日 7 天 / 按月 6 个月），而这张图要回看 12 个月 |
| 自定义区间的环比永远是 0 | 上一期的账单不在取数窗口里（`endMs - span` 那段从来没被载入） |
| 日历「本月合计」与总览差几千块 | 日历拿**全表**自己算，且没过「不计入净资产」账户的口径；笔数还把互转 / 借贷算进去 |

**做了什么**

- 新增 `data/StatsPeriod.kt`：区间的唯一真相（起点 / 终点 / 文案 / 翻页 / 图表回看窗口）。
  顺带把「按周」写进模型（`kind = 4`，周一为首日），等区间条重排时直接用。
- 新增 `vm/StatsBundle.kt`：一次扫描算出全部聚合（三个数字、分类切片与排行、趋势、
  月度柱、月内累计、环比、极值 / 活跃天数、预算占用、近 12 个月分类趋势、每日格子）。
  总览与报表变成它的两个投影（`toPeriodStats()` / `toReportStats()`），日历的每日格子同源。
- 取数窗口改为 `fetchRange = min(本期, 上一期, 趋势起点, 12 个月分类趋势起点) .. 本期结束`。
  以前「窗口只够画趋势」，环比和分类趋势去查了根本不存在的账单。
- 日历改为查「自己那一月」的窗口（不再全表），并走统一的 `buildDayStats`。
- 下钻区间（`TxnListSpecs`）改走 `StatsPeriod`，自定义区间参数缺失时按当月处理，
  不再静默退化成整年。

**验收方式**

`StatsBundleTest`（8 例）钉住「三页数字完全一致」：对按日 / 按周 / 按月 / 按年 / 自定义
五种区间，分别断言 `bundle == toPeriodStats() == toReportStats() == days 求和`，
并单独回归「自定义区间能查到上一期」「12 个月分类趋势都在窗口内」。
`StatsPeriodTest`（14 例）钉住区间边界、翻页、取数窗口覆盖关系。
单测总数 317 → 339。

---

## v2.30 · 2026-11-15

### 2.30.0：动画体系（按压反馈 / 展开收起 / 四档动效）

这一版没有新功能，全部是「手感」——把此前散落在各处的动画收成一套基础设施。

**统一按压反馈**

记账键盘、设置行、账单列表行、主次分段切换，按下时轻微缩小并压暗 7%，抬手弹回（`Modifier.pressable`）。
以前这些地方只有 Material 水波纹——那是「点中了」的确认，不是「按下去了」的手感。
键盘每天按上百次，这是收益最大的一处。

**展开 / 收起过渡**

记一笔的分类网格、账户页的账户分组，此前是 `if (expanded) { ... }` 的硬跳（全项目
`animateContentSize` 使用次数为 0）。现在高度走弹簧（`spring(0.85, 500)`），
箭头从「在两枚图标之间瞬切」改成「一枚箭头转 180°」。

**动效四档**

设置 → 外观 → 动效：关闭 / 精简 / 标准 / 完整。

| 档位 | 页面转场 | 按压 | 展开 |
|---|---|---|---|
| 关闭 | 0ms | 不缩放 | 瞬时 |
| 精简 | 140 / 90ms | tween 90ms | tween 140ms |
| 标准 | 180 / 110ms | spring(0.6, 250) | spring(0.85, 500) |
| 完整 | 220 / 130ms | spring(0.48, 220) | spring(0.72, 380) |

旧的「减少动效」布尔只管全息卡倾斜，名不副实。现在它并进四档：老用户开过它的，
首次启动迁移成「关闭」档（`resolveMotionLevel`，12 例单测钉住）。
弹窗浮层的入场、页面转场也都改成读这个档位。

---

## v2.29 · 2026-11-15

### 2.29.0：记一笔与账户页的缺陷修复（第一批）

这一版不做新功能，全是「用起来硌手」的地方。来源是对照厘米记账做的逐屏差距分析，
挑出 9 项不需要改数据库的缺陷先修掉。

#### 一、应收 / 应付填不了「对方」（真 bug）

`buildArAp` 里 `counterparty` 写死成 `src?.counterparty ?: ""`（新建时就是空串），
而「对方」输入行只存在于借贷分支 —— 于是新建的应收应付永远是空对方，
「谁欠我」这个最核心的信息只能写在备注里，`ArApDetailScreen` 的「对方」一栏也永远不显示。

现在：选「应收 / 应付」胶囊后，「备注」上方会出现「对方（选填）」输入行，
跟着模式动态出现（没选胶囊时不占地方），编辑已有应收应付也会带出原值。

#### 二、保存失败时面板不再提前关闭

`saveTxn` 是 fire-and-forget（内部自己 launch），面板调用完立刻 `onDismiss()`。
写库失败时面板已经关了，用户只看到一个一闪而过的提示 —— 心理上是
「我按了保存，面板关了，但账没记上，也没人告诉我」。

新增 `saveTxnAwait`（挂起、返回成功与否）：**写库成功才关面板**，失败留在原地。
记一笔面板与傻瓜模式记账页都改走它。

#### 三、金额长了不再撑破这一行

金额用 `TypeScale.hero`（27sp）单行显示，7 位以上会把整行撑开，
分类名被挤成省略号、金额自己溢出屏幕。现在按字符数降档：≤9 字 27sp、≤12 字 22sp、再长 16sp，另加省略号兜底。

#### 四、校验提示拆成具体的一句话

以前一律「请先填写金额并选择账户」，只差账户时会让人反复回去改金额。
判定逻辑抽成 `data/EntryValidation.kt`（纯函数，有 12 例单测），六种情况各有说法：

| 情况 | 提示 |
|---|---|
| 没填金额 | 请先填写金额 |
| 没选账户 | 请选择账户 |
| 互转没选转入 | 请选择转入账户 |
| 互转转出=转入 | 转出和转入不能是同一个账户 |
| 借贷没选借贷账户 | 请选择借贷账户 |
| 借贷两账户相同 | 资金账户和借贷账户不能是同一个 |

#### 五、其余五项

- **长按退格清空**：金额模式清金额、计算器模式清算式。输错一位不用连点好几下
- **「再记」后滚回顶部**：刚才为了选分类滚到下面，下一笔的金额区在顶上却看不到刚清空的金额
- **三颗 chip 文案统一**：「+退款 / +手续费 / +优惠」，有金额时「退款 ¥X」。以前同一排里是「无退款 / 手续费 / 优惠」三种写法
- **账户页去掉死按钮**：顶栏「历史」图标传的是空 lambda，点了什么都不发生；账户没有独立的「历史」概念（逐月流水在详情里、回收站在设置里），直接去掉
- **账户页去掉「调色板」图标**：它切的是「卡面颜色是否同步到列表」，设置 → 外观里已有同一项，图标本身也看不出这层意思。顶栏从 5 个图标减到 3 个

---

## v2.28 · 2026-11-15

### 2.28.0：底栏 / 卡片玻璃分开开关 + 热力图口径文案

#### 一、玻璃拆成两个面独立开关

设置 → 外观 → 液态玻璃，总开关下面多了两格：

| 开关 | 管哪些控件 | 关掉之后 |
|---|---|---|
| 底栏玻璃 | 底栏胶囊、悬浮加号、底栏选中珠 | 底栏变实心卡片，选中项是主题色胶囊；加号实心 |
| 卡片玻璃 | 弹窗 / 浮层、玻璃按钮、滑块、分段轨道 | 全部实心卡片；弹窗退回系统 Dialog |

为什么要拆：底栏是**常驻**控件，每帧都在采样背景；卡片只在你点开的那几秒存在。
性能代价差一个量级，但以前只能一起开或一起关。

实现上是两条新的 CompositionLocal：`LocalGlassBar` / `LocalGlassCard`，
由 `AppRoot` 下发「总开关 && 分开关」的合成值；`Modifier.liquidGlass` 新增
`area: GlassArea`（默认 `Card`），底栏那三个调用点显式传 `GlassArea.Bar`。
分开关关掉时走的是和总开关同一条实心回退分支，不做任何采样。

底栏玻璃关掉后 `pillBackdrop` 直接置空，选中珠退回「主题色胶囊」那条老路
（不再去采样一块实心底板）。

#### 二、热力图文案

「全年支出 / 全年 N 笔」→「近一年支出 / 近一年 N 笔」。
格子铺的是今天往前 365 天，不是自然年，写「全年」会让人对着 1 月的数字莫名其妙。

---

## v2.27 · 2026-11-15

### 2.27.0：液态玻璃总开关 + 外观页重排 + 确认类弹窗全部玻璃化

#### 一、液态玻璃总开关

设置 → 外观 → 液态玻璃，一个开关。

- 开（默认）：底栏、FAB、浮层、玻璃按钮、玻璃滑块、弹窗全部走玻璃材质。
- 关：全部退成「实心卡片 + 描边」，就是普通界面。**只影响外观，不碰数据。**

关掉时走的是 `Modifier.liquidGlass` 里那条既有的实心回退分支（和性能降级到 Fake 同一条），
所以是「真关」而不是把透明度调到看不见 —— 关掉之后连折射的采样工作都不做。

**和「减少动效」的分工**（这次拆开的）：

| 开关 | 管什么 |
|---|---|
| 液态玻璃 | 材质：有没有玻璃 |
| 减少动效 | 动效：全息卡的随手机倾斜 |

以前这是一个开关（叫「减弱视觉效果」），开了玻璃和动效一起关。现在分开，
「要玻璃但不想晃」也能表达。

**迁移**：v2.27 之前开过「减弱视觉效果」的用户，升级后 `ui_glass` 按旧值反推一次并立刻落盘
—— 他们当初的意思就是不想看玻璃，不能升级后突然变回去。落盘之后两个开关彻底独立。

#### 二、外观页重排

原来 9 项挤在一张卡片里，顺序是：主题色 / 卡面颜色 / 深浅模式 / 分类图样式 / 分类选择样式 /
底栏选中效果 / 减弱视觉效果 / 玻璃效果 / 当前外观。混着放，还语义重叠。

现在按 `sub` 切成四段（`SettingItem` 新增可选字段，同一段的连续项装进同一张卡片）：

| 段 | 项 |
|---|---|
| 主题 | 主题色、深浅模式 |
| 液态玻璃 | 液态玻璃（开关）、玻璃质感、底栏选中效果 |
| 动效 | 减少动效 |
| 界面细节 | 卡面颜色同步到列表、分类图样式、分类选择样式 |

- **「当前外观」整项删掉**：它只是把上面几项复述一遍（「蓝色 · 浅色 · 减弱效果」），不提供任何操作。
- **「减弱视觉效果」→「减少动效」**，描述改成「关掉全息卡的随手机倾斜晃动。和玻璃无关，想关玻璃请看上面」。
- **「玻璃效果」→「玻璃质感」**，说明改成「自动：卡了就自己降一档，不卡就保持完整。手动选了就一直按你选的来」。
- **玻璃关掉时，「玻璃质感」和「底栏选中效果」整项不出现**。留一个点了没用的下拉只会让人更困惑。
  为此 `settingsItems` 从 `listOf(...)` 改成 `listOfNotNull(...)`，条件项用 `if (...) SettingItem(...) else null`。

#### 三、确认类弹窗全部玻璃化

v2.26 只迁了三个（删除确认 / 导入结果 / 收不到提醒），因为要一个个手写 `GlassOverlay`。
这次把改造下沉到 `AppDialog` 本身：**调用点一行没改**，30 处自动变玻璃。

`AppDialog` 现在有两条渲染路径：

1. **真玻璃浮层**：拿到 `LocalGlassOverlay` 就走这条。浮层画在 NavHost 那块 layer **外面**，
   能做真折射（玻璃边缘把背后内容吸进去）。
2. **系统 Dialog**：保留窗口背景模糊 + 半透明白。

走浮层的条件：`overlay != null && 液态玻璃开着 && !keyboard && 底色是默认或卡片白`。
下面三种情况继续留在系统 Dialog：

- **`keyboard = true`**：内容里有输入框。浮层会被输入法顶飞，这是硬约束。
  已标记 3 处：`InputDialog`（内部实现）、`CategoryDialog`（分类名）、`BatchTxn` 的金额输入。
- 用户关掉了液态玻璃：他要普通界面，没必要换宿主。
- 调用方传了自定义底色（不是卡片白）：说明它要一块特殊颜色的实心面板。

**两个必须写对的地方**（都在代码注释里）：

- `SideEffect { overlay.update(key) { ... } }` 不能省。`title` / `text` 是参数，
  父级重组会传新的 lambda；不推的话浮层会一直显示第一次那份内容。
- `update` 内部**校验 key**，被别的弹窗接管时不回抢。否则页面上两个 `if (x) AppDialog(...)`
  同时挂载时会「A 写 → 重组 → B 写 → 重组 → A 写」无限抖动。

**为什么不能图省事在页面里直接画浮层**：页面画在 NavHost 那块 layer 内部，
浮层去采样它就是「采包含自己的图层」→ 采样递归 → RenderThread 在 native 层崩，
Java 层抓不到堆栈（v2.22.0 切页闪退就是这个）。所以必须「页面说、图层外画」。

#### 四、气泡图标签

`fitLabel` 原来从 `take(3)` 开始逐字递减，于是 4 字分类名必然被切成 3 字：
「餐饮美食 → 餐饮美」「交通出行 → 交通出」。这个长度正好断在词中间，读起来像错字。

现在候选顺序是 **完整名 → 前两字 → 首字**，刻意跳过三字。中文分类名以 2 字和 4 字为主，
前两字几乎总是完整的词（餐饮 / 交通 / 购物 / 人情）。超过 4 字的自定义名先封到 4 字。

#### 测试

- 新增 `GlassSwitchTest` 5 例：全新安装默认开 / 老用户迁移 / 迁移落盘后不再看旧开关 / 显式值优先。
- 全量单测见打包输出。

---

## v2.26 · 2026-11-14

### 2.26.0：玻璃补齐（按钮 / 滑块 / 弹窗）+ 搜索与备注提速

#### 一、弹窗终于能做真折射了

以前所有弹窗都是系统 `Dialog`，**独立 Window 采不到宿主画面**，只能靠 `Window.setBackgroundBlurRadius` 补一层窗口模糊，再叠半透明白 —— 看着像 vibrancy，但玻璃边缘不会把背景吸进去。

现在多了一条路：把浮层画在 **NavHost 那块 layer 外面**（和底栏、FAB 同一层），就能用同一套 `drawBackdrop` 做真折射。

- 新增 `GlassOverlay`（绘制端）+ `GlassOverlayController`（跨页面通道，`LocalGlassOverlay`）。
  页面只能「说要弹什么」，真正绘制发生在 `AppRoot` 的 `Box` 里。
- **为什么必须绕这一圈**：浮层若画在 NavHost 内部，就变成「图层里的东西采样包含自己的图层」→ 采样递归 → RenderThread 在 native 层崩，Java 层抓不到堆栈。v2.22.0 的切页闪退就是踩的这个，不能再犯一次。
- 首批迁移三个高频浮层：**删除账单确认**（覆盖全站所有删除入口）、**导入结果**、**收不到提醒**。
- `AppDialog` 保持原样，**所有带输入框的弹窗继续用它** —— 浮层会被输入法顶飞，这条分工写进了两个文件的顶部注释。

#### 二、玻璃按钮 / 玻璃滑块

- `GlassButton`：按下缩到 96.5% 再弹回（弹簧），手指按住时玻璃表面亮一团跟手的光，玻璃本身在按住时模糊退 40%、折射带加宽 25%。
- `GlassSlider`：项目原先**一个 Slider 都没有**。轨道 6dp 胶囊、两端各内缩半个拇指（否则球滑到最左时轨道会从球里穿出来），拇指是 26dp 玻璃球。
- **预算预警线**从「弹窗里选 80 / 90 / 不预警」改成直接拖（50%~100%，步进 5%）。三个固定档位本来就别扭 —— 想设 75% 只能凑到 80。
- 滑块**抬手才提交**：预算预警线的回调会弹提示条，每帧回调就是一路刷屏。

#### 三、搜索与备注提速

- **搜索加 400 条上限**（SQL `LIMIT` + 内存筛选之后都封）。搜索页是 `Column + verticalScroll`，不窗口化 —— 搜「支出」「100」这种词会命中全表，几千行一次性建出来，输入框直接卡死。超限时结果卡片显示「前 400 笔 · 加关键词缩小范围」。
- **备注记忆改成 SQL 聚合**（`GROUP BY note`）。原来是「在已加载的全量账单上 `groupBy`」，每保存一笔都要 O(n) 扫一遍才换来几十条候选。排序语义不变（最近使用 → 使用次数）。
- **首页列表去掉一次全量排序**。`txns` 的 SQL 本身就是 `ORDER BY dateMillis DESC, id DESC`，再 `sortedByDescending` 一次是纯浪费。

#### 四、大字号适配

- 批量补了 **27 处** `maxLines = 1` 缺少的 `overflow = TextOverflow.Ellipsis`。这些地方之前是默认 `Clip` —— 账户名、备注一长就被硬切掉半个字，系统字号放大后更明显。
- 清理了设置页「预算预警线」的旧弹窗代码。

#### 没做的（说明一下）

- **设置页没有拆文件**。`ROADMAP` 里的前提（995 行、30+ 项、滚动后分组标题消失）已经不成立 —— v2.5.0 之后设置页就是「菜单 + 二级页」结构，每组单独一页，不存在长列表滚动丢标题。41 个设置项的 lambda 捕获了大量外部状态，硬拆要一路传参，风险大于收益。
- **账单列表的「窗口化」早就在 v2.21.1 做完了**（`TxnListScreen` / `HomeScreen` 都是 `LazyColumn`）。这次真正缺的是**查询侧**没封顶，已在上面补掉。

#### 测试

- `SqlPushdownTest` 新增 2 例：备注聚合的排序语义（含空备注 / 已删除排除）、搜索 `LIMIT` 的截断与顺序。
- 全量 **284 例 0 失败**。

---

## v2.25 · 2026-11-14

### 2.25.0：玻璃效果不再被误降级

**问题**。v2.22.0 引入的「运行时自动降级」实测是灾难级的：旗舰机滑十几秒就从「折射 + 模糊」掉成「仅模糊」，次旗舰直接掉成纯色，而且**写盘、只降不升**，重启也回不来。

根因有两处，都不是阈值松紧的问题：

- **判定对象错了**。`FrameMetrics.TOTAL_DURATION` 测的是**整帧**耗时，测不出「这一帧是玻璃贵还是列表贵」。滚动列表、页面切换、键盘弹出引起的掉帧，全被算在玻璃头上。
- **惩罚不可逆**。一次窗口掉帧就永久降档并写盘，误判成本是这个用户再也看不到玻璃。

厘米记账的原始实现里，`strong` 那个变量的判定条件写反了（`jankRate < 0.12 || severeRate < 0.03` 才判 STRONG，即「越流畅越降级」），我们照「工程意图」改成超阈值才算，结果变成「任何一次卡顿就一窗降级」——比原版更激进。这次不走那条路。

**现在的做法**

| 项 | v2.24 之前 | v2.25 |
|---|---|---|
| 严重判定 | jank ≥ 12% 或 severe ≥ 3% 或 p95 ≥ 41.7ms | jank ≥ 30% 或 severe ≥ 10% 或 p95 ≥ 2.2×jank 阈值（60Hz 下 73ms） |
| 降档条件 | 1 个严重窗口 | **连续 3 个**严重窗口（≈24 秒持续掉帧） |
| 中度降档 | 连续 2 个 | 连续 4 个 |
| 是否写盘 | 写，永久 | **不写**，每次冷启动从完整档重试 |
| 能否回升 | 不能 | 连续 8 个流畅窗口（≈1 分钟）回升一档，同档每次运行只回升一次 |
| 用户控制 | 只能「重新检测」 | 设置 → 外观 → 玻璃效果，四档任选，手动档完全锁死 |

**设置页新增「玻璃效果」**

- 四档：自动 / 完整 / 仅模糊 / 纯色，标题右侧实时显示当前生效档
- 手动选了就不再采样、不再自动判断
- 真的被自动降过档时，多出一个「强制恢复完整效果」入口
- Android 13 以下直接写明「本系统不支持玻璃折射，『完整』档实际只有模糊」

判定逻辑（`GlassPerfState`）新增 15 条单测，覆盖「两个严重窗口不降 / 三个才降 / 连击被打断 / 自动档不写盘重启回完整 / 手动档不被自动改动 / 回升只一次」等场景。

---

## v2.24 · 2026-11-14

### 2.24.0：热力图与气泡图重做 + 导入导出补全

**热力图（新）**。报表页新增「记账热力图」：最近一年铺成 52 列 × 7 行，横向滚动，默认停在今天。

- 颜色按 **P95 繁忙阈值** 分 5 档，不按最高的一天。用最大值做分母的话，一笔房租就能把整年压成近白，看着像没记账；P95 让「日常水平」占满色阶。
- 「金额 / 笔数」切换是**逐格颜色插值**，不重建网格（重建会闪一下白）。
- 月份标记只保留换月那一列，前两个挨太近就丢掉第一个，避免标签叠字。
- 点有记录的格子 → 跳那天账单。今天那格描一圈品牌色，不填色（填色会盖掉档位）。

**收支日历热力**同步换成同一套分档：基准从「本月最高单日」改为「本月非零日 P95」，与报表一年热力图口径一致。

**气泡图（重写布局）**。原来那套是「球从上面掉 + 重力 + 冲量碰撞」，落点由物理过程决定：同一份数据每次进页面位置都不一样，小分类常被挤到角落，静止前还要跑几十帧。

现在照厘米记账 `ReportCategoryBubblesKt` 的做法改成**确定性底部对齐圆打包**：

- 按金额降序依次落位，候选 x = 贴左 / 贴右 / 居中 / 与已放圆的左右切点
- 每个候选取「不压在任何已放圆上方」的最低高度，同高度优先靠中线
- 纯几何、无随机、O(n²)（n ≤ 8）：同一份数据永远长一个样，且一定不重叠
- 入场保留「从上方落下」的观感，改成错开弹簧；静止后只有一层极小的呼吸抖动（振幅 = 画布宽 × 8e-4）
- 动画全部走 `graphicsLayer` 的 lambda，读状态只触发绘制阶段，不重组；也不再跑物理循环，静止后不耗电

**CSV / Excel 导入导出补全（8 个字段）**

导出列从 8 列扩到 16 列，**前 8 列顺序不动**，老导出文件照旧能导入：

| 新增列 | 说明 |
|---|---|
| 对方 | `counterparty` |
| 手续费 / 优惠 / 退款 | 附加金额；留空 = 0，负号按 0 处理（这三项语义恒为正） |
| 互转类型 | 只在互转时导出，其余类型留空 |
| 标签 | 逗号分隔；导入时按名字匹配，没有就自动建 |
| 不计收支 / 不计预算 | 「是」= 勾选 |

以前这些字段导出去就丢，导出再导入等于把它们清空。导入侧同样支持：退款 + 优惠大于金额的行会标红提示，但仍可手动勾回来。

**完整备份**

- 引用校验从 6 张表补到 11 张：新增 `tags` / `txn_tags` / `budgets` / `receivables` / `transfer_kinds`，孤立的标签关联不再悄悄导入。
- 恢复预览新增「其他数据」行（标签 / 自定义预算 / 应收应付 / 互转类型条数），旧版本备份缺表时明确警告「恢复后这些数据会是空的」。

**诊断与自检**

- 诊断包新增：玻璃性能档位、数据库结构版本、完整备份与旧版快照的份数/最近时间、标签 / 预算 / 应收应付 / 周期规则 / 互转类型 / 回收站的数据量。
- 数据自检新增四条悬空引用检查：账单标签关联、自定义预算、应收应付、标签的账本。账单分类悬空单独提示（删一级分类的正常历史遗留，不计入「异常」）。
- **闪退报告带「启动快照」**：版本 / versionCode / 数据库结构版本 / 各类数据条数 / 玻璃性能档位。快照在启动后台线程抓一次存内存，崩溃时只贴字符串不再查库 —— 崩溃当下再碰数据库很容易二次异常，把真正的堆栈冲掉。

---

## v2.23 · 2026-11-14

### 2.23.0：分类图标体系（17 → 168）+ 全息卡

**图标体系**。之前分类图标只有 17 个手挑的（`CatStyle.categoryIconOptions`），用户建「奶茶」「话费」「房租」这类分类时经常挑不到，只能全部落进「其他」。现在：

- 168 个图标，按 15 个场景分组（餐饮 / 交通 / 居家 / 购物 / 娱乐 / 医疗 / 人情 / 教育 / 工作 / 理财 / 出游 / 数码 / 宠物 / 运动 / 其他）
- 选择器带搜索，支持中文名和拼音（`咖啡`、`kafei`、`奶茶` 都能搜到同一个）
- **key 只增不改**：历史 17 个 key（food / bus / home …）原样保留并指向原图标，老用户的分类图标不会丢
- 自动分配仍只从「经典 16 个」里挑，不会让新建分类随机冒出一个「划船」或「疫苗」

数据全部来自已依赖的 `material-icons-extended`，离线、无网络请求。实现见 `ui/CategoryIcons.kt`（目录 + 分组 + 搜索）与 `ui/CategoryDialog.kt`（选择器 UI）。

**全息卡**。账户详情页的卡面以前只有「进页面扫一道光」的固定动画（1500ms 一次性）。现在加真实的跟手反光，算法照档案 04 §6.5：

- 传感器：优先 `TYPE_ROTATION_VECTOR`，没有则退 `TYPE_ACCELEROMETER`；拿不到就整体关闭，退回原扫光
- 采样：32ms 节流（≈31Hz）、一阶低通 0.2、死区 0.001、屏幕旋转校正
- 姿态：左右倾 → `rotationY`、上下倾 → `rotationX`，各 ±14°
- **翻面时权重 `cos⁴(angle)`**：转到 90° 侧面时倾斜权重趋近于 0，避免和翻转动画叠在一起抖
- 高光：两个径向光斑（大 0.62 宽做明暗转移、小 0.16 宽做镜面点），中心按 tilt 偏移 0.3
- 反面因为外层多转了 180°，左右要反向补偿（`mirrorTiltX`）

实现见 `ui/components/HoloTilt.kt`（传感器订阅）与 `ui/components/CardFace.kt`（`drawHoloPointer`）。

---

## v2.22 · 2026-11-14

### 2.22.2：玻璃性能监控重做（按厘米记账 07 篇口径）

v2.22.0 的性能降级有一个根本性错误：**用 `withFrameNanos` 循环采样**。那个 API 每帧都会主动请求下一帧，等于为了监控性能而让 App 永远不停下——既费电，测出来的数据也被自己制造的负载污染了。

现在改成 `Window.OnFrameMetricsAvailableListener`：系统画完每一帧之后回调我们，零主动开销。判定口径也全部换成档案里的原值：

| | v2.22.0（旧） | v2.22.2（档案口径） |
|---|---|---|
| 卡顿阈值 | 单帧 > 19ms | 单帧 > 33ms（max(2×budget, 18ms)） |
| 大卡顿 | 无 | 单帧 > 67ms（max(4×budget, 36ms)） |
| 统计窗口 | 60 帧 ≈ 1 秒 | 200 帧 + 8 秒跨度 |
| 降级条件 | 慢帧 > 20% | 强证据一窗即降；中度掉帧连续 2 窗 |
| 采样时机 | 一直采 | 只在触摸后 1 秒内采 |

「只在触摸后 1 秒内采样」这条是整套监控成立的前提：用户不动屏幕时 App 本来就没帧要画，那时候的帧耗时既测不到真实负载，又会把一次偶发 GC 放大成"该降级了"的证据。

另外补了个出口：**设置 → 外观 → 玻璃性能**。档位是「只降不升」的终态，以前降下去就再也回不来，只能清数据。现在会显示当前档位，降过档的话点一下可以重新检测。

### 2.22.1：修复切换页面闪退

v2.22.0 里，页面内的分段控件（支出/收入/互转）会去采集"自己所在的那块画面"做折射——采样递归，渲染线程在 native 层崩溃。这类崩溃不经过 Java 的异常处理，所以系统层面看不到任何堆栈，表现就是"切页闪退、没日志"。

现在页面内控件一律不做真折射（它们背后本来就是页面底色，采回来还是同一个颜色，纯负收益），只有图层**外面**的浮层——底栏、FAB、抽屉——才采样。分段控件的玻璃受光渐变与边光保留，观感不变。

### 2.22.0：液态玻璃重做（真透镜比例 + 按住变清澈 + 性能自动降级）

> 版本号：versionCode 120 / versionName 2.22.0（数据库仍 v22）

这一版只做一件事：**把液态玻璃从「毛玻璃」改回「透镜」**。

起因是拿厘米记账的 AGSL 抠出来对比，发现两边折射用的是同一个公式
（`circleMap(x) = 1 - √(1-x²)`，我们这边在 Backdrop 的 `effects/LensKt` 里，他们那边在
`br0.java`）。差的不是算法，是三个参数的比例：

| | 改前 | 改后 | 厘米记账 |
|---|---|---|---|
| 背景模糊 blur | 22~24 dp | **3~6 dp** | 3 dp |
| 折射带宽度 H | 8 dp | **18 dp** | 20 dp |
| 折射位移 amount | 14~16 dp | **22~24 dp** | 24 dp |

旧参数的效果是「隔着一层糊看东西」，新参数是「能看见背景被玻璃边缘吸进去」。

- **按住变清澈**：手指按在玻璃上，模糊退到 40%、折射带加宽 25%，像把玻璃按薄了一点；抬手回落
- **分段切换**（支出/收入/互转）的底轨换成玻璃，选中块仍是实心品牌色浮在上面
- **开关**补了受光渐变（顶亮底暗）和圆钮落影，纯绘制层，零采样成本
- **弹窗 / 输入面板**：独立 Window 采不到宿主画面，做不了真折射，改用系统的
  `Window.setBackgroundBlurRadius`（API 31+）把背后糊掉，再叠 0.80 的半透明白；
  顺带把遮罩从 0.32 压到 0.22，否则背后全黑、糊了也看不出

**性能降级**（`ui/theme/GlassPerf.kt`），三档**只降不升**：

- `Full` → `LensOff`（关折射，只留模糊）→ `Fake`（退成实心卡片）
- 60 帧一个统计窗口，慢帧（>19ms）占比超 20% 记一次；**连续两个窗口**才降档
- 启动后先跳过 90 帧（冷启动/首屏布局的数据不作数）
- 结果写进 SharedPreferences，下次启动直接从这个档开始，不重新试探

三个数字和三条规则都是照厘米记账 07 §2 的思路来的，理由是他们踩过：单窗口偶发超阈值
可能是后台同步，必须连续命中；降档后如果允许回升，会在临界值上反复横跳，用户看到的是
「玻璃一会儿有一会儿没有」，比一直卡更糟。

---

## v2.21 · 2026-11-14

> 版本号：versionCode 118 / versionName 2.21.0（数据库仍 v22）

底栏选中效果给了三档，放在**设置 → 外观**。有人不喜欢「阴影变成珠子」那套动画，现在可以关掉。

- **互变**（默认）：点一下浮起玻璃珠 → 滑到目标栏 → 落回淡阴影
- **玻璃珠**：选中块一直是玻璃质感，点另一栏只滑过去，不落回
- **淡阴影**：选中块永远是那块淡影，点击只滑动换页，不出现玻璃
- 切换立即生效，不用重启；选常驻档不会先播一次「从阴影长出来」的过渡

实现上是把 `lit`（选中块亮不亮）从纯手势驱动改成「手势结果 + 用户档位」：

```kotlin
val lit = when (beadMode) {
    1 -> true                       // 常驻玻璃珠
    2 -> false                      // 常驻淡阴影
    else -> pressedIdx >= 0 || dragging || sliding
}
```

档位存在 `SharedPreferences`（`bottom_bead_mode`，0/1/2）。

### 2.21.1：报表气泡图 + 账单列表窗口化

> 版本号：versionCode 119 / versionName 2.21.1（数据库仍 v22）

- **报表页支持气泡图**：支出分类 / 收入分类标题右侧加了「表格 / 气泡」切换，气泡点一下照样能下钻进该分类明细。默认仍是表格——笔数、金额、占比这些数字只有表格能读，气泡图只表达「谁大谁小」，所以不抢默认位。开关和总览页的分开存（`report_cat_style`），改一边不影响另一边。
- **账单列表窗口化**：`TxnListScreen` 从「整页一个 `Column` + `verticalScroll`」改成 `LazyColumn`。以前进列表会把当前条件下**所有**账单一次性 compose 出来，几千笔时首屏明显卡、内存随滚动增长；现在只挂屏幕上看得见的那几行。
- 排序与按天分组移到懒加载作用域之外用 `remember` 算一次——行会随滚动反复进出组合，不能每行重排一遍。
- 底部仍给多选操作栏留出 190dp 空隙（`item` 形式），左滑行「滚动即收起」照旧（`listState.isScrollInProgress` 替代原来的 `scrollState`）。

---

## v2.20 · 2026-11-14

> 版本号：versionCode 117 / versionName 2.20.1（数据库仍 v22）

底栏选中态定稿。**只换材质，不做变形。**

- 选中块的尺寸、圆角、位置全程不动，动画只做两件事：材质（淡灰阴影 ⇄ 透明玻璃）和横向滑动
- 取消「鼓起 / 缩回」的全部形变——实机看是「珠子在变大变小」，跟周围不协调
- 静止态阴影改中性色（浅色淡黑 / 深色淡白），不再用主题色；落回没有色相跳变
- 去掉描边，边界交给阴影本身
- 阴影与玻璃的透明度严格互补（一条 smoothstep、一条反向），交接处浓度恒定；鼓起 160ms、落回 190ms
- API 33 以下退回主题色胶囊，同样按透明度淡入

### 为什么放弃形变

玻璃控件做形变会撞上两条死路：改布局尺寸，`drawBackdrop` 的采样层每帧重建（明显卡顿）；用 `graphicsLayer` 缩放，22dp 正圆角被压成椭圆角（就是那个「方 / 大胖子」）。

所以最终选了一条不用付这个代价的路——**尺寸一动不动，让同一块区域换材质来承担全部表达**。阴影和玻璃严格同尺寸、同圆角、同位置，透明度一进一出，任何时刻「阴影浓度 + 玻璃浓度」恒定，交接处既不会变浓也不会空一段。

---

## v2.19 · 2026-11-14

> 版本号：versionCode 114 / versionName 2.19.5（数据库仍 v22）

液态玻璃底栏。选中块在「阴影 ⇄ 玻璃珠」之间连续变换。

- **静止态**：一条极淡的品牌色阴影，浅浅凹在玻璃里（浅色 14% / 深色 22%，跟着蓝绿白黄四个主题走）
- **点击另一栏**：阴影鼓起成玻璃珠 → 鼓到比底栏略高（上下各 1dp）→ 滑到目标栏 → 缩回阴影。整段约 370ms
- **珠子是纯透明玻璃**：不铺色膜、不描白边，只有背景被挤压放大 + 一圈边缘光
- **底栏可拖动换页**：珠子跟手、松手吸附；按住时图标与珠子一起放大，玻璃表面有跟随手指的高光
- **兼容**：API 33+ 完整折射；31/32 仅模糊；更低版本退回纯色胶囊，拖动切换照常可用

### 这一版的三个关键修复

**① 落回不再「到站后愣 300ms」**

2.19.4 之前，`sliding` 是被一个 `delay(PILL_SLIDE_MS + 40)` 的协程按固定时长释放的：
位置早在 230ms 到位了，珠子还得再顶 300ms 才肯收。现在的顺序是

```
pillX.animateTo(target, tween(230))   // 位置真正停下
sliding = false                       // ↓ 立刻允许落回
lift.animateTo(0f, tween(120, FallEase))
```

时长也一起压了：滑动 260→**230**、落回 150→**120**、抬起后的等待 30ms→**0**
（点击回调里就把 `sliding` 顶上了，抬手瞬间不会再闪一次 false）。

**② FallEase 从「先慢后快」改成「一开始就动」**

原来是 `CubicBezierEasing(0.45, 0, 0.25, 1)`——前 40% 的时间几乎不动，
视觉上就是「珠子亮着杵在那儿，然后突然没了」。改成 `(0.25, 0, 0.3, 1)`。

**③ 珠子形变只走图层，不改布局**

带 `drawBackdrop` 的控件，采样图层是按节点尺寸分配的，**尺寸一变就整块重建**。
所以珠子尺寸恒定 = 鼓起后的大小，`lift` 只驱动 `graphicsLayer` 的 `alpha` 与等比 `scale`：

```
s = restScale + (1 - restScale) * smoothstep(l)   // restScale = 44/58 ≈ 0.759
```

等比缩放 → 圆角半径同比变化 → 仍是正圆弧，不会「方」，也不会「胖」。

---

## v2.18 · 2026-11-13

真折射玻璃 + 拖动切换。

- 底栏与「记一笔」加号接入 GPU 真折射：着色 → 模糊 → 边缘向内挤压；加号额外开色散，边缘带一圈极细彩虹
- 选中指示改成独立的「玻璃珠」层，折射的是**已经模糊过一遍的底栏**，两层玻璃叠起来才有厚度
- 底栏支持左右拖动换页
- 修掉两个底栏 bug：点 tab 珠子滑过去但页面不切（`pointerInput` 闭包捕获了首次组合的 route）；拖动跟手严重滞后（每帧重启动画）
- 移除 Haze，统一走一套玻璃实现

---

## v2.17 · 2026-11-13

液态玻璃第一、二步 + 明黄主题 + 傻瓜模式重做。

- 卡片、弹窗、底栏换成连续圆角（G2 曲率）
- 新增明黄主题（第 4 个主题色）。黄色亮度 0.63，白字只有 1.7:1 → 主题层统一判断亮度，浅色下按钮与选中文字自动换深墨色
- 傻瓜模式重做：顶栏只留关闭 / 收支分段 / 日期胶囊；分类改圆角卡片；键盘圆角化；底部接上二级分类（默认「无」）
- compileSdk 升到 37（真折射库的硬门槛），targetSdk 不变

---

## v2.16 · 2026-11-07

记一笔分类改版 + 傻瓜模式（Beta）+ 底座升级。

- 记一笔的分类选择改版
- 傻瓜模式（Beta）：只填金额、选分类就能记
- 底座升级到 Kotlin 2.3 / Compose 1.11 / Room 2.8；数据库与存档格式完全兼容

---

## v2.15 · 2026-10-27

界面大改：账户卡面、气泡图、全局动效。

- 账户卡面：11 种配色 + 纹理 + 金色芯片 + 翻面看完整卡号；可用自己的银行卡照片当卡面（只存本机、不进备份）
- 分类图可在「环形 / 气泡」之间切换，气泡是真实物理模拟
- 数字滚动、环形图生长、列表首屏逐条淡入；按住卡面会缩一下并跟着手指倾斜
- 日历热力图、账户详情页收支筛选、报表资金去向气泡图
- 全 App 弹窗样式、行高、图标尺寸、圆角与字号收敛成一套档位
- 期间试过几版液态玻璃，因读不到背景图层整块发黑，先回退，等底座升级后重做

---

## v2.14 · 2026-09

稳定版：把「出过的问题」变成「能被检查出来的问题」。

- 数据自检（账户数 / 失联账户 / 指向已删账本的残留，只有计数）
- 启动时自动修复账户关联会留痕，诊断日志里能看到
- 设置 → 帮助新增「意见反馈」，一键复制带版本号与机型的模板
- 修掉账户保存后消失、余额填了不生效、大字号裁字、图表读屏

---

## v2.13 · 2026-09

自动记账（Beta），随后整体撤掉。

- 读微信 / 支付宝 / 云闪付 / 银行通知识别支付，通知栏提醒确认，选分类即入账——不直接记账
- 原则：宁可漏、不可错；不申请网络权限，解析全在本机
- 识别不够可靠、入口易误触，2.13.1 把自动记账与一句话记账整体删除（代码真正移除）
- 这一轮补的无障碍与字号适配修复全部保留

---

## v2.12 · 2026-09

主题色扩到 10 个，因观感不协调随后回滚。

- 主题色从 3 个扩到 10 个，按钮文字按主色亮度自动选深字或白字
- 10 色 × 深浅两种模式全部进自动对比度测试
- 整体不协调，2.12.1 回滚到蓝 / 绿 / 白；对比度测试保留

---

## v2.11 · 2026-08

液态玻璃材质重做。

- 玻璃从「一层白 + 一条描边」改成薄 / 标准 / 厚三档，每档五层：视差阴影、环境色、顶部高光、底部反射、厚度边
- 底栏滚动收缩、选中胶囊滑过去、图标选中放大；顶栏滚动时浮出玻璃
- 确认弹窗、搜索框、记一笔面板改回不透明——半透明会把背后的金额文字透上来
- 新增「减弱视觉效果」开关，一键全实心

---

## v2.10 · 2026-08

搜索筛选、报表下钻与预算提示。

- 搜索新增组合筛选：时间、账户、一级分类（连子类）、金额区间，可与关键词叠加
- 月度收支图点柱子下钻，分类趋势看近 12 个月，导出 Excel 并直接分享
- 预算卡多一行「日均可用 · 还剩几天」
- 周期自动补记后可一键撤销
- CSV 预览标出疑似重复行；备份页显示「上次校验备份」时间

---

## v2.9 · 2026-07

自动备份、首启引导与报表三图。

- 每月自动备份，最多保留 3 份（第 4 次前提醒，不自动删）
- 首启三屏引导、一键生成示例账本
- 报表三张图：累计收支曲线（带预算线）、环比、分类近 12 个月趋势
- 错误提示不再给用户看异常原文，统一翻成人话 + 下一步建议；恢复备份前告诉你会丢多少
- 圆角 12 种并成 5 档、字号 14 种并成 6 档
- 新增跨页数字一致性对拍与大数据量性能守卫

---

## v2.5 ~ 2.8 · 2026-06

预算预警、记账建议、悬浮底栏与信息架构重组。

- 预算预警线（默认 80%）、记账建议（关键词 + 时段 + 金额档）、月度报告卡、异常账单检测
- 底栏改成悬浮胶囊 + 毛玻璃；抽屉从 12 项精简到 7 项，设置拆成 5 组并支持搜索
- 高级功能开关（6 个）：关掉只隐藏入口，数据一条不删
- 一句话记账（Beta）：输入「午饭 25 支付宝 · 昨天」自动拆字段，纯本地规则
- 账户排序重做、设置页与报表页重构、首页只显示最近 5 笔
- 应用名由「轻记账」改为 Lumo
- 数据库开库移出主线程、非首屏数据「有人看才算」；新增性能基准与 Baseline Profile

---

## v2.0 ~ 2.4 · 2026-05

功能补全与性能重构。

- 借贷收回、周期到期提醒、报表页、四个桌面小组件
- 标签、小票拍照附件、预算超支提醒、Excel 导出、信用卡还款日提醒
- 应收应付：单独记录、不计入余额、不进账单流，结算时才生成正式账单
- 深色模式全链路、自定义预算、完整备份与恢复（.bak，导入前预览、失败回滚）
- 查询索引、统计与搜索下推 SQL、ViewModel 拆分、账户↔账本改关系表
- 新增数据库迁移测试，从真实旧库逐级升到最新

---

## v1.x · 2026-03

从立项到首个可用版。

- **1.4** 首个完整可用版：三 Tab + 抽屉 + 记一笔（内置计算器）、账户、总览、搜索、多账本、周期记账、备份与 CSV
- **1.5** 收支日历；修正借贷双账户（借出不再凭空多钱）
- **1.6** 「不计入收支 / 不计入预算」开关、回收站（30 天可还原）、CSV 导入容错
- **1.7** 包名迁移到 `com.qingjizhang.app`；自定义时间跨度；报销 / 退款
- **1.9** 深色模式 + 三套主题色；小票模式；CSV 导入改「先预览再导入」
