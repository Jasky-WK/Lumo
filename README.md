# Lumo

一个纯本地的 Android 记账 App：**安装包里没有网络权限**，没有账号、没有广告、没有内购，2.3MB。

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
完整备份（单文件包含所有账本与设置）、导入前预览与差异对比、CSV 导入导出、
回收站 30 天、每月自动备份、数据自检、崩溃日志与诊断导出。

**其他**
搜索组合筛选、桌面小组件 ×4、深色模式、3 套主题色、读屏支持。

## 设计上的几个取舍

- **不自动入账**：任何自动识别都只生成"待确认"，因为记错一笔比漏记更糟
- **不做"看起来很智能"的功能**：试过 10 套主题色、通知自动记账、一句话记账，最后都删了——准确率不到 95% 的自动化是负资产
- **余额不落库**：余额 = 初始余额 + 流水净影响，实时聚合，避免两处对不上
- **不清库升级**：21 段数据库迁移，从 v1 到 v22 全部 `addMigrations`

## 构建

```bash
# 需要 JDK 17、Android SDK 34、Gradle 8.7
export JAVA_HOME=/path/to/jdk-17
export ANDROID_HOME=/path/to/android-sdk
gradle :app:testDebugUnitTest :app:assembleRelease
```

`local.properties` 需自行创建，写入 `sdk.dir=/path/to/android-sdk`；
签名需要自己的 keystore，改 `app/build.gradle.kts` 里的 `signingConfigs`。

## 项目结构

```
app/src/main/java/com/qingjizhang/app/
├── data/      Room 实体 / DAO / Repository、备份、周期引擎、洞察、数据自检
├── ui/        各页面与组件（Jetpack Compose + Material 3）
├── vm/        ViewModel（单一 VM，StateFlow）
├── widget/    桌面小组件
└── util/      金额、日期、日志、导出
```

技术栈：Kotlin 2.0.21 · Jetpack Compose（BOM 2024.09）· Room 2.6.1（KSP）· 单 Activity + Navigation Compose · 243 个单元测试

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

MIT
