# Lumo

一个纯本地的 Android 记账 App：**安装包没有 `INTERNET` 权限**，没有账号、广告或内购。

> 不是"承诺不上传"，是它根本连不上网。

## 为什么做这个

试过十几个记账 App，每一个都要求先注册、先同意隐私协议、先连网同步，然后才让我记第一笔账。

我就想记个账。

## 现在有什么

**记账**
支出 / 收入 / 互转 / 借贷四类，二级分类、标签、备注记忆、计算器键盘、小票拍照、批量管理；
自动补记周期账单（可撤销）、信用卡还款日提醒。

**账户**
自定义账户类型与排序、多账本、跨账本共享账户、不计净资产、隐藏账户、余额调整（可选生成账单）。

**统计**
日 / 月 / 年 / 自定义区间；收支趋势、分类构成、累计曲线、同比环比；导出 Excel 与图片；图表可下钻。

**洞察**（规则驱动，不是 AI）
周期识别（"每月 15 号有一笔 ¥800，要设成周期记账吗"）、月度对比、预算超支预测。

**数据安全**
数据库完整备份（单文件包含所有账本数据与设置）、导入前预览与差异对比、CSV 导入导出、
回收站 30 天、每月自动备份、数据自检、崩溃日志与诊断导出。

> 小票和卡面图片保存在应用私有目录，当前不包含在备份文件中；重装或迁移后需要重新添加。

**其他**
搜索组合筛选、桌面小组件 ×4、深色模式、3 套主题色、读屏支持。

## 设计上的几个取舍

- **不自动入账**：任何自动识别都只生成"待确认"，因为记错一笔比漏记更糟
- **不做"看起来很智能"的功能**：试过 10 套主题色、通知自动记账、一句话记账，最后都删了——准确率不到 95% 的自动化是负资产
- **余额不落库**：余额 = 初始余额 + 流水净影响，实时聚合，避免两处对不上
- **不清库升级**：保留历史 Room 数据库迁移，当前 schema 为 v36

## 构建

```bash
# 需要 JDK 17、Android SDK Platform 37
# 在 project/ 目录运行；Windows PowerShell
.\gradlew.bat :app:testDebugUnitTest :app:assembleRelease
```

首次构建前，在 `project/local.properties` 写入 `sdk.dir=<Android SDK 路径>`。
Gradle Wrapper 指向官方分发地址（Gradle 9.3.1），首次构建需联网下载；离线环境可自行改指向本地 zip。
Release 签名优先读 `project/app/keystore.properties`（本机型示例），其次环境变量 `KEYSTORE_PASSWORD` / `KEYSTORE_ALIAS`；
两者都缺或 `project/app/bookkeeping.jks` 不存在时回退到 debug 签名，回退包仅用于本机验证，不应用于正式发布。
签名文件与密码均不入库。

## 项目结构

```
app/src/main/java/com/qingjizhang/app/
├── data/      Room 实体 / DAO / Repository、备份、周期引擎、洞察、数据自检
├── ui/        各页面与组件（Jetpack Compose + Material 3）
├── vm/        ViewModel（单一 VM，StateFlow）
├── widget/    桌面小组件
└── util/      金额、日期、日志、导出
```

技术栈：JDK 17 · AGP 8.13.1 · Kotlin 2.3.20 · Jetpack Compose（BOM 2026.04.01）· Room 2.8.5（KSP）· 单 Activity + Navigation Compose。
JVM 测试覆盖账务逻辑、Robolectric 数据库迁移及月度卡片渲染，测试数量以本次 Gradle 报告为准。

## 文档

- [PRD](文档/产品/PRD.md) —— 需求与实现口径
- [CHANGELOG](文档/产品/CHANGELOG.md) —— 每一版改了什么
- [ROADMAP](文档/规划/ROADMAP.md) —— 之后做什么、明确不做什么
- [视觉验收基线](设计/qa/README.md) —— 截图矩阵与视觉改动的硬规则
- [技术复盘](文档/发布/技术复盘-被五个bug教做人.md) —— 踩过的坑

## 隐私

- Manifest 里没有 `INTERNET` 权限
- 没有统计 SDK、没有崩溃上报服务
- 数据在本机 SQLite，卸载即删除（记得备份）
- 诊断日志只含版本、机型、崩溃堆栈与数据计数，不含金额、备注、账户名

## License

Lumo（记账）Copyright (C) 2026 悲伤的乔治，以 **GNU Affero General Public License v3.0（AGPL-3.0）** 发布。
完整许可条款见 [LICENSE](LICENSE)，版权声明与二次开发须知见 [COPYRIGHT.md](COPYRIGHT.md)。

本项目不提供任何担保；衍生作品对外分发须同样以 AGPL-3.0 开源并保留署名。
