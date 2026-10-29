# 性能基准模块（S4）

这个模块**不参与 App 打包**，只在开发者本机跑性能基准、生成 Baseline Profile 时用到。
构建 APK 不需要设备；只有下面两条命令需要真机（或模拟器）。

## 当前状态（v2.16.0）

| 项 | 状态 |
|---|---|
| 模块与插件接线 | ✅ 已就绪（`:benchmark` + `androidx.baselineprofile` + `profileinstaller`） |
| 启动链代码优化 | ✅ 已就绪（开库在 IO、启动屏等库就绪、非首屏 Flow 用 `WhileSubscribed`） |
| **App 自己的 baseline profile** | ❌ **尚未生成**——需要接一台设备跑一次，profile 才会进 APK |
| 启动耗时数字 | ⚠️ 暂无正式基线；日常可用 App 内「帮助 → 导出诊断日志」看三个点 |

**为什么重要**：APK 里现在只有库自带的 profile，App 自身的 Compose 组合、Room 生成代码路径没有被 AOT。
跑一次生成器，冷启动通常能降 15%~25%，这是单点收益最大的一项，而且只需要做一次。

## 不接电脑也能看启动耗时

v2.16.0 起，App 自己记录三个点（`util/StartupTrace.kt`），写进诊断日志：

| 记录 | 含义 |
|---|---|
| `启动：首帧 xxxms` | 进程启动到第一帧画出来（TTID 近似） |
| `启动：数据库就绪 xxxms` | 含升级首启的整条迁移链 |
| `启动：首屏可交互 xxxms` | 首帧 + 库就绪，同时调用 `reportFullyDrawn()`（TTFD 近似） |

路径：设置 → 帮助与反馈 → 导出诊断日志 → 打开 txt 搜「启动：」。
三个数字里，**数据库就绪**和**首屏可交互**的差值最能说明问题：差值大 = 首屏在等数据。

## 前置条件

- 一台开启「开发者选项 → USB 调试」的设备，或一个已启动的模拟器（API 28+）
- 设备上关闭动画缩放（开发者选项里三项缩放都调成「关闭」），否则帧率数据不准

## 一、测启动与滚动基线（先测，再优化）

```bash
# Windows（Git Bash / CMD 都行）
set JAVA_HOME=D:\linshi\jdk-17
set ANDROID_HOME=D:\linshi\android-sdk
D:\linshi\gradle-8.7\bin\gradle :benchmark:connectedBenchmarkAndroidTest
```

关注的数字（结果在 `benchmark/build/outputs/androidTest-results/connected/`）：

| 指标 | 含义 | 目标 |
|---|---|---|
| `timeToInitialDisplayMs` | 冷启动到首帧（TTID） | 越低越好，记录为优化基线 |
| `timeToFullDisplayMs` | 冷启动到界面可用（TTFD） | 与 TTID 差值越小越好 |
| `frameDurationCpuMs` P90/P95 | 滚动时单帧耗时 | P95 < 16.6ms（液态玻璃改造后用它守门） |

## 二、生成 Baseline Profile（提升冷启动）

```bash
D:\linshi\gradle-8.7\bin\gradle :benchmark:connectedBenchmarkAndroidTest --tests "*BaselineProfileGenerator*"
```

跑完后：
- profile 由 `androidx.baselineprofile` 插件自动放进 `app/src/main/generated/baselineProfiles/`
- 之后正常 `:app:assembleRelease`，profile 会被打进 APK（不需要其他操作）
- **建议跑完再测一次启动**，对比 TTID 前后差异
- 确认 profile 真的进了 APK：

```bash
unzip -l app/build/outputs/apk/release/app-release.apk | grep baseline.prof
# 应能看到 assets/dexopt/baseline.prof 与 baseline.prof-*
# 只有库的 profile、没有 app 自己的方法时，说明生成器没跑成功
```

## 三、模拟器（无真机时）

```bash
# 需要先 sdkmanager 下载对应系统镜像（约 1GB）
gradlew :benchmark:connectedBenchmarkAndroidTest
```
或使用 Gradle 托管设备（`benchmark/build.gradle.kts` 里加 `managedDevices`，本项目未预置）。

## 说明

- 基准只在 `benchmark` 变体上跑（已关调试、不混淆），贴近真实性能
- `BaselineProfileGenerator` 只覆盖稳定主路径（启动 → 列表滚动 → 三个 Tab），
  不依赖具体文案，避免改 UI 文案就失效
- 想加路径：在 `BaselineProfileGenerator.generate()` 的 `collect` 块里补交互即可
