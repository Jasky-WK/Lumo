# traecost —— Lumo 记账 App 项目总目录

> 最后一次整理：2026-10-18。整理记录与回滚方法见 `归档/整理记录-20261018.txt`。
> 整理前完整备份：`C:\Users\jasky\Desktop\traecost-backup-20261018`（确认无问题后可删除）。

## 目录说明

| 目录 | 放什么 |
|---|---|
| `project/` | **项目源文件**（Kotlin + Compose + Room）。活动工程，v2.9.0。⚠️ 必须是 ASCII 路径——AGP 不允许项目目录含中文，所以叫 `project` 而不是「项目源文件」 |
| `bug区/` | 你反馈 bug 的地方：崩溃日志、录屏、截图、示例文件 |
| `历史版本/` | 历史 APK（v1.6.0 ~ v2.9.0，共 45 个），文件名带版本号 |
| `开源/` | 开源快照（v2.2.11，含 README / MIT LICENSE / 完整工程） |
| `文档/` | PRD.md、CHANGELOG.md、备忘录.txt、交接文档、规划（v2.9.0 规划 + ROADMAP）、酷安发布帖、参考资料 |
| `预览/` | HTML 交互原型（v3~v16 + 一句话记账原型），浏览器直接打开 |
| `归档/` | 旧工程 v2.3.5、R8 mapping 文件、构建产物、构建日志、旧版文档 |
| `.workbuddy/` | 项目记忆与工作记录（**不要删、不要移动**） |

## 常用命令

```bash
# 构建 Release（路径必须是 ASCII）
export JAVA_HOME="D:\linshi\jdk-17" && export ANDROID_HOME="D:\linshi\android-sdk"
"D:\linshi\gradle-8.7\bin\gradle.bat" -p "C:\Users\jasky\Desktop\traecost\project" :app:testDebugUnitTest :app:assembleRelease

# 产物：project/app/build/outputs/apk/release/app-release.apk
# 交付：复制到 历史版本/记账App-vX.Y.Z.apk，mapping 复制到 归档/mapping/
```

## 约定

- 发版必须同步三处：`project/app/src/main/java/com/qingjizhang/app/data/Changelog.kt`、`文档/CHANGELOG.md`、`文档/PRD.md` 版本行
- 无 INTERNET 权限是红线；数据库只升不清（当前 v17）
- 构建日志、mapping 不放在工程目录里（移到 `归档/`）
