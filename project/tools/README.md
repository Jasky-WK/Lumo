# UI 判据工具（T10）

`ui_probe.ps1` 用 Windows PowerShell 5.1 + `.NET System.Drawing` 读取固定命名的 PNG 截图，输出几何与改前/改后差异的 Markdown 报告。它不依赖 APK 运行时、不引入第三方包、不改业务代码。

## 能做什么

- **几何量测**：尺寸、前景内容包围盒、四边边距、覆盖率（先取裁剪区域边缘像素的中位数作为背景色，再按通道差找前景）。
- **差异量测**：变化像素比例、最大通道差、变化区域包围盒、内容框/边距几何位移（px）。
- **区域探针**：按截图文件名配置相对坐标区域（例如卡面 `cardFace`、记账面板 `entryPanel`），单独报告区域边距、覆盖率、差异比与几何差。
- **QA 基线矩阵**：`-RequireQaMatrix` 按 `设计/qa/README.md` 校验 35 张固定命名（30 基础 + 5 张 `-x15`）。
- **退出码**：`0` 通过；`1` 有超过阈值/缺文件/矩阵不全的失败项；`2` 参数或输入错误。

## 使用说明

完整 QA 基线对比（需先生成 `设计/qa/` 约定截图）：

```powershell
powershell -ExecutionPolicy Bypass -File project/tools/ui_probe.ps1 `
  -Baseline 设计/qa -Candidate D:\shots\beta8 -RequireQaMatrix `
  -RegionsFile project/tools/ui_probe_regions.example.json `
  -MinMarginPx 2 -MaxDiffRatio 0.002 -MaxGeometryDeltaPx 2 `
  -Report project/build/ui-probe/report.md
```

只量测一套截图的几何：

```powershell
powershell -ExecutionPolicy Bypass -File project/tools/ui_probe.ps1 `
  -Baseline D:\shots\beta8 -GeometryOnly -MinMarginPx 2 `
  -Report project/build/ui-probe/geometry.md
```

单张对比：

```powershell
powershell -ExecutionPolicy Bypass -File project/tools/ui_probe.ps1 `
  -Baseline old.png -Candidate new.png -MaxDiffRatio 0.001
```

### 区域配置

`ui_probe_regions.example.json` 给出 `cardFace` / `entryPanel` 的配置格式：

```json
{
  "blue-light-home.png": [
    { "name": "cardFace", "x": 0.04, "y": 0.16, "w": 0.92, "h": 0.42 }
  ]
}
```

坐标为相对整图的比例（`0~1`），**示例值仅演示结构，需按实际真机截图校准**。区域未检测到前景内容会直接判失败。

### 常用参数

| 参数 | 默认 | 说明 |
|---|---:|---|
| `-MaxDiffRatio` | `0.002` | 允许的变化像素比例（0.2%） |
| `-MaxGeometryDeltaPx` | `2` | 允许的内容框/边距/区域几何变化（px） |
| `-DiffPixelThreshold` | `16` | 单像素任一通道差超过该值才算变化像素 |
| `-BackgroundTolerance` | `18` | 与边缘主色通道差超过该值才算前景 |
| `-MinMarginPx` | `-1`（关闭） | 要求内容四边距下限，建议真机截图用 `2` |
| `-RequireQaMatrix` | 关 | 校验 35 张 QA 命名矩阵 |
| `-RegionsFile` | 空 | 分区 JSON 配置 |
| `-GeometryOnly` | 关 | 只输出几何报告，不比对候选 |

## 当前基线状态与试跑记录

- `设计/qa/` 目前仍是 **0 / 35 张 PNG**（ADB 无设备，真机 Release 截图未采集），因此暂不能用 `-RequireQaMatrix` 跑通完整真机基线。
- 2026-12-15 用现有真实渲染样图（`历史版本/附件/样图/v3.1.0-beta6/`，10 张 Robolectric 原生渲染图）做了基线试跑：
  - 同目录自比：10 张图全部 PASS，退出码 0（差异比 0.000%，几何差 0px），报告样张为 `project/build/ui-probe/trial-same.md`。
  - 反例（`category-standard-slot1-selected.png` 对 `category-Standard-3.png`）：差异像素比 19.073%、几何变化 30px，超过默认阈值，退出码 1，报告为 `project/build/ui-probe/trial-fail.md`。
- 这些渲染样图只用于验证脚本本身可重复工作，**不计入** `设计/qa/` 真机基线，也不能替代真机视觉验收。
