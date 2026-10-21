# traecost —— Lumo 记账 App 项目总目录

> 最后一次整理：2026-10-21。迁移记录见 `归档/整理记录-20261021.txt`。
> 整理前完整备份：`C:\Users\jasky\Desktop\traecost-backup-20261021`（1.27 GB，确认无问题后可删）。
> 当前版本：**v2.10.0（versionCode 55，数据库 v17）**

## 目录说明

| 目录 | 放什么 |
|---|---|
| `project/` | **项目源文件**（Kotlin + Compose + Room）。活动工程。⚠️ 必须是 ASCII 路径——AGP 不允许项目目录含中文 |
| `历史版本/` | 51 个 APK，按大版本分组：`当前/`（最近三版）、`基线/`（2.9.0-基线 / 2.9.1 / 2.10.0）、`v1.x/`、`v2.0-v2.5/`、`v2.6-v2.9/` |
| `文档/产品/` | PRD.md、CHANGELOG.md、备忘录.txt |
| `文档/规划/` | ROADMAP、v2.9.0 打磨规划、UI 与代码审查、液态玻璃 UI 方案、目录整理方案 |
| `文档/发布/` | 酷安发布帖（发版前更新到最新版本） |
| `文档/归档/` | 过期规划、合并说明、v1.1.0 交接文档、示例表格 |
| `设计/原型/` | 最新 HTML 交互原型（v16 + 一句话记账 + 图标预览）；旧版在 `设计/原型/归档/` |
| `反馈/` | 你反馈 bug 的地方：崩溃日志、录屏、截图，按年月分组 |
| `开源/` | `latest/`（当前开源包）+ `v2.2.11/`（历史快照） |
| `归档/` | `mapping/`（最近两版 + `older-mappings.zip`）、`原工程-v2.3.5/`（源码，无 build）、`旧文档/`、`构建日志/`、整理记录 |
| `.workbuddy/` | 项目记忆与工作记录（**不要删、不要移动**） |

## 常用命令

```bash
# 构建（路径必须是 ASCII；测试 + Release 一次跑完）
export JAVA_HOME="D:\linshi\jdk-17" && export ANDROID_HOME="D:\linshi\android-sdk"
"D:\linshi\gradle-8.7\bin\gradle.bat" -p "C:\Users\jasky\Desktop\traecost\project" :app:testDebugUnitTest :app:assembleRelease

# 产物
#   project/app/build/outputs/apk/release/app-release.apk
#   project/app/build/outputs/mapping/release/mapping.txt
```

## 发版五步（固定动作）

1. `project/app/build.gradle.kts`：versionCode +1、versionName 改新版本
2. 三处文档同步：`data/Changelog.kt`、`文档/产品/CHANGELOG.md`、`文档/产品/PRD.md` 版本行
3. 跑测试 + 构建（命令同上），确认 0 失败
4. 校验 APK：versionCode / label=Lumo / 无 INTERNET / 签名有效
5. 复制交付 + 留映射：
   - APK → `历史版本/当前/记账App-vX.Y.Z.apk`
   - mapping → `归档/mapping/mapping-X.Y.Z.txt`（只留最近两版，更早的进 `older-mappings.zip`）

## 约定

- **无 INTERNET 权限是红线**；数据库只升不清（当前 v17，禁清库升级）
- 构建产物（`app/build`）随时可删，每次构建自动重建；不要把它当备份
- R8 mapping 只对同版本崩溃堆栈有用：留最近两版即可
- UI 一律用 `ui/theme/Tokens.kt`（圆角 5 档 / 字号 6 档），不要写裸 dp/sp
- 玻璃材质只用于控件层（底栏 / 顶栏 / FAB / 浮层），内容卡保持实心
