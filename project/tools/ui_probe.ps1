<#
.SYNOPSIS
  Lumo UI 判据脚本：读取约定命名的截图，输出几何/差异报告；超过阈值返回非零退出码。

.DESCRIPTION
  不依赖 APK 运行时、不改业务代码，仅用 Windows PowerShell 5.1 + System.Drawing 读取 PNG。
  支持：
  - 单张 / 整个目录的截图对比（按文件名一一配对）
  - 几何量测：尺寸、前景内容包围盒、四边边距、覆盖率
  - 差异量测：变化像素比例、最大通道差、变化区域包围盒、几何位移差（px）
  - 分区探针（-RegionsFile）：例如卡面 cardFace、记账面板 entryPanel 的区域几何与差异
  - QA 基线矩阵校验（-RequireQaMatrix）：按 设计/qa/README.md 的 35 张固定命名检查完整性
  - 阈值超限退出码 1；参数/输入错误退出码 2；通过退出码 0

.PARAMETER Baseline
  基线 PNG 文件或目录。

.PARAMETER Candidate
  候选 PNG 文件或目录（与 -Baseline 一一配对）。-GeometryOnly 时可不传。

.PARAMETER Report
  可选：Markdown 报告输出路径；不传则只打印到控制台。

.PARAMETER MaxDiffRatio
  允许的最大变化像素比例，默认 0.002（0.2%）。

.PARAMETER MaxGeometryDeltaPx
  允许的最大内容框/边距/区域几何变化（像素），默认 2。

.PARAMETER DiffPixelThreshold
  单像素任一通道差超过该值才算变化像素，默认 16。

.PARAMETER BackgroundTolerance
  与边缘主色的通道差超过该值才算前景内容，默认 18。

.PARAMETER MinMarginPx
  要求内容四边距不小于该值；默认 -1 关闭。命中内容贴边/疑似截断时建议传 2。

.PARAMETER RegionsFile
  可选分区 JSON：{ "blue-light-home.png": [ { "name": "cardFace", "x": 0.04, "y": 0.16, "w": 0.92, "h": 0.42 } ] }
  坐标为相对整图的比例（0~1）。

.PARAMETER RequireQaMatrix
  按 设计/qa/README.md 校验 35 张命名矩阵（30 基础 + 5 大字号）。

.PARAMETER GeometryOnly
  只输出基线几何报告，不做差异对比。

.EXAMPLE
  powershell -ExecutionPolicy Bypass -File project/tools/ui_probe.ps1 `
    -Baseline 设计/qa -Candidate D:\shots\beta8 -RequireQaMatrix `
    -Report project/build/ui-probe/report.md
#>
param(
    [Parameter(Mandatory = $true)][string]$Baseline,
    [string]$Candidate = "",
    [string]$Report = "",
    [double]$MaxDiffRatio = 0.002,
    [int]$MaxGeometryDeltaPx = 2,
    [int]$DiffPixelThreshold = 16,
    [int]$BackgroundTolerance = 18,
    [int]$MinMarginPx = -1,
    [string]$RegionsFile = "",
    [switch]$RequireQaMatrix,
    [switch]$GeometryOnly
)

$ErrorActionPreference = "Stop"
try { [Console]::OutputEncoding = New-Object System.Text.UTF8Encoding($false) } catch { }

$inv = [System.Globalization.CultureInfo]::InvariantCulture

function Fail-Usage([string]$msg) {
    Write-Host "[参数错误] $msg" -ForegroundColor Red
    exit 2
}

function Fmt-Num([double]$v, [int]$digits = 2) {
    return $v.ToString("F$digits", $inv)
}

function Fmt-Pct([double]$v) {
    return $v.ToString("P3", $inv)
}

function Format-BoxLtrb($stats) {
    if ($null -eq $stats -or -not $stats.HasContent) { return "-" }
    return ("{0},{1},{2},{3}" -f $stats.MarginLeft, $stats.MarginTop, $stats.MarginRight, $stats.MarginBottom)
}

function Format-BoxXy($left, $top, $right, $bottom) {
    return ("{0},{1}→{2},{3}" -f $left, $top, $right, $bottom)
}

# ---------------- 内嵌 C# 像素引擎（仅 System.Drawing，无第三方依赖） ----------------
$engineSource = @'
using System;
using System.Collections.Generic;
using System.Drawing;
using System.Drawing.Imaging;
using System.Globalization;
using System.Runtime.InteropServices;

public class UiProbeImage
{
    public int W, H, Stride;
    public byte[] Px;
}

public class UiProbeStats
{
    public bool HasContent;
    public int Left, Top, Right, Bottom;
    public int MarginLeft, MarginTop, MarginRight, MarginBottom;
    public int ContentWidth, ContentHeight;
    public double Coverage;
    public int BgA, BgR, BgG, BgB;
}

public class UiProbeRegion
{
    public string Name;
    public int X, Y, W, H;
    public UiProbeStats BaseStats;
    public UiProbeStats CandStats;
    public double DiffRatio;
    public int MaxDelta;
    public int GeometryDelta;
    public bool GeometryComparable;
}

public class UiProbeResult
{
    public int BaseW, BaseH, CandW, CandH;
    public bool SizeMatch;
    public UiProbeStats BaseStats;
    public UiProbeStats CandStats;
    public double DiffRatio;
    public int ChangedPixels;
    public int MaxDelta;
    public bool HasDiffBox;
    public int DiffLeft, DiffTop, DiffRight, DiffBottom;
    public int GeometryDelta;
    public bool GeometryComparable;
    public List<UiProbeRegion> Regions = new List<UiProbeRegion>();
}

public static class UiProbeEngine
{
    public static UiProbeImage Load(string path)
    {
        UiProbeImage im = new UiProbeImage();
        using (Bitmap src = new Bitmap(path))
        {
            im.W = src.Width;
            im.H = src.Height;
            using (Bitmap bmp = new Bitmap(im.W, im.H, PixelFormat.Format32bppArgb))
            {
                using (Graphics g = Graphics.FromImage(bmp))
                {
                    g.CompositingMode = System.Drawing.Drawing2D.CompositingMode.SourceCopy;
                    g.DrawImageUnscaled(src, 0, 0);
                }
                BitmapData data = bmp.LockBits(new Rectangle(0, 0, im.W, im.H), ImageLockMode.ReadOnly, PixelFormat.Format32bppArgb);
                im.Stride = data.Stride;
                im.Px = new byte[data.Stride * im.H];
                Marshal.Copy(data.Scan0, im.Px, 0, im.Px.Length);
                bmp.UnlockBits(data);
            }
        }
        return im;
    }

    private static int Clamp(int v, int lo, int hi)
    {
        if (v < lo) return lo;
        if (v > hi) return hi;
        return v;
    }

    private static void AddPixel(UiProbeImage im, int x, int y, List<byte> bs, List<byte> gs, List<byte> rs, List<byte> as_)
    {
        int i = y * im.Stride + x * 4;
        bs.Add(im.Px[i]);
        gs.Add(im.Px[i + 1]);
        rs.Add(im.Px[i + 2]);
        as_.Add(im.Px[i + 3]);
    }

    private static int Median(List<byte> values)
    {
        values.Sort();
        return values[values.Count / 2];
    }

    private static void EstimateBg(UiProbeImage im, int x0, int y0, int x1, int y1, out int bgB, out int bgG, out int bgR, out int bgA)
    {
        List<byte> bs = new List<byte>();
        List<byte> gs = new List<byte>();
        List<byte> rs = new List<byte>();
        List<byte> as_ = new List<byte>();
        int w = x1 - x0;
        int h = y1 - y0;
        int stepX = Math.Max(1, w / 256);
        int stepY = Math.Max(1, h / 256);
        for (int x = x0; x < x1; x += stepX)
        {
            AddPixel(im, x, y0, bs, gs, rs, as_);
            if (y1 - 1 != y0) AddPixel(im, x, y1 - 1, bs, gs, rs, as_);
        }
        for (int y = y0 + stepY; y < y1 - 1; y += stepY)
        {
            AddPixel(im, x0, y, bs, gs, rs, as_);
            if (x1 - 1 != x0) AddPixel(im, x1 - 1, y, bs, gs, rs, as_);
        }
        if (bs.Count == 0)
        {
            bs.Add(0); gs.Add(0); rs.Add(0); as_.Add(0);
        }
        bgB = Median(bs);
        bgG = Median(gs);
        bgR = Median(rs);
        bgA = Median(as_);
    }

    private static bool IsForeground(UiProbeImage im, int x, int y, int bgB, int bgG, int bgR, int bgA, int tol)
    {
        int i = y * im.Stride + x * 4;
        int b = im.Px[i];
        int g = im.Px[i + 1];
        int r = im.Px[i + 2];
        int a = im.Px[i + 3];
        if (bgA < 32)
        {
            return a >= 32;
        }
        if (Math.Abs(a - bgA) > 48) return true;
        return Math.Abs(b - bgB) > tol || Math.Abs(g - bgG) > tol || Math.Abs(r - bgR) > tol;
    }

    public static UiProbeStats Measure(UiProbeImage im, int x0, int y0, int x1, int y1, int tol)
    {
        x0 = Clamp(x0, 0, im.W - 1);
        x1 = Clamp(x1, x0 + 1, im.W);
        y0 = Clamp(y0, 0, im.H - 1);
        y1 = Clamp(y1, y0 + 1, im.H);
        int bgB, bgG, bgR, bgA;
        EstimateBg(im, x0, y0, x1, y1, out bgB, out bgG, out bgR, out bgA);
        UiProbeStats s = new UiProbeStats();
        s.BgB = bgB; s.BgG = bgG; s.BgR = bgR; s.BgA = bgA;
        int minX = Int32.MaxValue, minY = Int32.MaxValue, maxX = -1, maxY = -1;
        long fg = 0;
        for (int y = y0; y < y1; y++)
        {
            for (int x = x0; x < x1; x++)
            {
                if (IsForeground(im, x, y, bgB, bgG, bgR, bgA, tol))
                {
                    fg++;
                    if (x < minX) minX = x;
                    if (x > maxX) maxX = x;
                    if (y < minY) minY = y;
                    if (y > maxY) maxY = y;
                }
            }
        }
        int cw = x1 - x0;
        int ch = y1 - y0;
        s.Coverage = (double)fg / (double)((long)cw * ch);
        if (fg > 0)
        {
            s.HasContent = true;
            s.Left = minX - x0;
            s.Top = minY - y0;
            s.Right = x1 - 1 - maxX;
            s.Bottom = y1 - 1 - maxY;
            s.MarginLeft = s.Left;
            s.MarginTop = s.Top;
            s.MarginRight = s.Right;
            s.MarginBottom = s.Bottom;
            s.ContentWidth = maxX - minX + 1;
            s.ContentHeight = maxY - minY + 1;
        }
        return s;
    }

    private static int GeometryDelta(UiProbeStats a, UiProbeStats b)
    {
        if (a.HasContent != b.HasContent) return 999999;
        if (!a.HasContent) return 0;
        int d = 0;
        d = Math.Max(d, Math.Abs(a.MarginLeft - b.MarginLeft));
        d = Math.Max(d, Math.Abs(a.MarginTop - b.MarginTop));
        d = Math.Max(d, Math.Abs(a.MarginRight - b.MarginRight));
        d = Math.Max(d, Math.Abs(a.MarginBottom - b.MarginBottom));
        d = Math.Max(d, Math.Abs(a.ContentWidth - b.ContentWidth));
        d = Math.Max(d, Math.Abs(a.ContentHeight - b.ContentHeight));
        return d;
    }

    private static void PixelDiff(UiProbeImage a, UiProbeImage b, int x0, int y0, int x1, int y1, int threshold,
        out int changed, out double ratio, out int maxDelta, out bool hasBox, out int bx0, out int by0, out int bx1, out int by1)
    {
        changed = 0;
        maxDelta = 0;
        bx0 = Int32.MaxValue; by0 = Int32.MaxValue; bx1 = -1; by1 = -1;
        for (int y = y0; y < y1; y++)
        {
            for (int x = x0; x < x1; x++)
            {
                int ia = y * a.Stride + x * 4;
                int ib = y * b.Stride + x * 4;
                int d = 0;
                for (int ch = 0; ch < 4; ch++)
                {
                    int dd = Math.Abs(a.Px[ia + ch] - b.Px[ib + ch]);
                    if (dd > d) d = dd;
                }
                if (d > maxDelta) maxDelta = d;
                if (d > threshold)
                {
                    changed++;
                    if (x < bx0) bx0 = x;
                    if (x > bx1) bx1 = x;
                    if (y < by0) by0 = y;
                    if (y > by1) by1 = y;
                }
            }
        }
        long total = (long)(x1 - x0) * (long)(y1 - y0);
        ratio = total > 0 ? (double)changed / (double)total : 0.0;
        hasBox = changed > 0;
        if (!hasBox) { bx0 = -1; by0 = -1; bx1 = -1; by1 = -1; }
    }

    private static int PercentToPx(double p, int size)
    {
        return Clamp((int)Math.Round(p * size), 0, size);
    }

    public static UiProbeResult Compare(UiProbeImage a, UiProbeImage b, int tol, int diffThreshold, string regionSpec)
    {
        UiProbeResult r = new UiProbeResult();
        r.BaseW = a.W; r.BaseH = a.H; r.CandW = b.W; r.CandH = b.H;
        r.SizeMatch = (a.W == b.W && a.H == b.H);
        r.BaseStats = Measure(a, 0, 0, a.W, a.H, tol);
        r.CandStats = Measure(b, 0, 0, b.W, b.H, tol);
        r.GeometryComparable = r.SizeMatch && (r.BaseStats.HasContent == r.CandStats.HasContent);
        r.GeometryDelta = r.SizeMatch ? GeometryDelta(r.BaseStats, r.CandStats) : 999999;
        if (r.SizeMatch)
        {
            int changed, maxDelta, bx0, by0, bx1, by1;
            double ratio;
            bool hasBox;
            PixelDiff(a, b, 0, 0, a.W, a.H, diffThreshold, out changed, out ratio, out maxDelta, out hasBox, out bx0, out by0, out bx1, out by1);
            r.ChangedPixels = changed;
            r.DiffRatio = ratio;
            r.MaxDelta = maxDelta;
            r.HasDiffBox = hasBox;
            r.DiffLeft = bx0; r.DiffTop = by0; r.DiffRight = bx1; r.DiffBottom = by1;
        }
        if (regionSpec != null && regionSpec.Length > 0)
        {
            string[] parts = regionSpec.Split(new char[] { ';' }, StringSplitOptions.RemoveEmptyEntries);
            foreach (string part in parts)
            {
                string[] kv = part.Split(new char[] { ':' }, 2);
                if (kv.Length != 2) continue;
                string[] nums = kv[1].Split(',');
                if (nums.Length != 4) continue;
                double nx = Double.Parse(nums[0].Trim(), CultureInfo.InvariantCulture);
                double ny = Double.Parse(nums[1].Trim(), CultureInfo.InvariantCulture);
                double nw = Double.Parse(nums[2].Trim(), CultureInfo.InvariantCulture);
                double nh = Double.Parse(nums[3].Trim(), CultureInfo.InvariantCulture);
                UiProbeRegion reg = new UiProbeRegion();
                reg.Name = kv[0].Trim();
                int x0 = PercentToPx(nx, a.W);
                int y0 = PercentToPx(ny, a.H);
                int x1 = PercentToPx(nx + nw, a.W);
                int y1 = PercentToPx(ny + nh, a.H);
                if (x1 <= x0) x1 = Math.Min(a.W, x0 + 1);
                if (y1 <= y0) y1 = Math.Min(a.H, y0 + 1);
                reg.X = x0; reg.Y = y0; reg.W = x1 - x0; reg.H = y1 - y0;
                reg.BaseStats = Measure(a, x0, y0, x1, y1, tol);
                reg.CandStats = Measure(b, x0, y0, x1, y1, tol);
                reg.GeometryComparable = r.SizeMatch && (reg.BaseStats.HasContent == reg.CandStats.HasContent);
                reg.GeometryDelta = r.SizeMatch ? GeometryDelta(reg.BaseStats, reg.CandStats) : 999999;
                if (r.SizeMatch)
                {
                    int c2, md2, rx0, ry0, rx1, ry1;
                    double rr2;
                    bool hb2;
                    PixelDiff(a, b, x0, y0, x1, y1, diffThreshold, out c2, out rr2, out md2, out hb2, out rx0, out ry0, out rx1, out ry1);
                    reg.DiffRatio = rr2;
                    reg.MaxDelta = md2;
                }
                r.Regions.Add(reg);
            }
        }
        return r;
    }
}
'@

try {
    Add-Type -TypeDefinition $engineSource -ReferencedAssemblies "System.Drawing.dll" -Language CSharp -ErrorAction Stop
} catch {
    Write-Host "[环境错误] 无法加载内嵌量测引擎：$($_.Exception.Message)" -ForegroundColor Red
    exit 2
}

# ---------------- 输入与约定校验 ----------------
if (-not (Test-Path -LiteralPath $Baseline)) { Fail-Usage "找不到基线：$Baseline" }
$baseItem = Get-Item -LiteralPath $Baseline
$baseIsDir = $baseItem.PSIsContainer

if ($GeometryOnly) {
    if ($Candidate -ne "") { Write-Host "[提示] -GeometryOnly 下忽略 -Candidate" -ForegroundColor DarkYellow }
} else {
    if ($Candidate -eq "") { Fail-Usage "需要 -Candidate；只测几何请加 -GeometryOnly" }
    if (-not (Test-Path -LiteralPath $Candidate)) { Fail-Usage "找不到候选：$Candidate" }
    $candItem = Get-Item -LiteralPath $Candidate
    if ($candItem.PSIsContainer -ne $baseIsDir) { Fail-Usage "基线与候选必须同为目录或同为文件" }
}

if ($RequireQaMatrix -and -not $baseIsDir) {
    Fail-Usage "-RequireQaMatrix 需要基线是目录"
}

$regionsMap = @{}
if ($RegionsFile -ne "") {
    if (-not (Test-Path -LiteralPath $RegionsFile -PathType Leaf)) { Fail-Usage "找不到分区配置：$RegionsFile" }
    try {
        $json = Get-Content -LiteralPath $RegionsFile -Raw -Encoding UTF8 | ConvertFrom-Json
        foreach ($prop in $json.PSObject.Properties) {
            $specs = @()
            foreach ($reg in @($prop.Value)) {
                $specs += ("{0}:{1},{2},{3},{4}" -f $reg.name,
                    ([double]$reg.x).ToString("0.######", $inv),
                    ([double]$reg.y).ToString("0.######", $inv),
                    ([double]$reg.w).ToString("0.######", $inv),
                    ([double]$reg.h).ToString("0.######", $inv))
            }
            $regionsMap[$prop.Name] = ($specs -join ';')
        }
    } catch {
        Fail-Usage "分区配置 JSON 解析失败：$($_.Exception.Message)"
    }
}

$failures = New-Object System.Collections.Generic.List[string]
$rows = New-Object System.Collections.Generic.List[object]
$regionRows = New-Object System.Collections.Generic.List[object]
$matrixNote = "未启用（-RequireQaMatrix）"

# 收集文件对
$pairs = @()
$candNames = @{}
$candDir = ""
if ($baseIsDir) {
    $baseFiles = @(Get-ChildItem -LiteralPath $baseItem.FullName -Filter *.png -File | Sort-Object Name)
    if ($baseFiles.Count -eq 0) { Fail-Usage "基线目录里没有 PNG：$($baseItem.FullName)" }
    $baseNames = @($baseFiles | ForEach-Object { $_.Name })
    if (-not $GeometryOnly) {
        $candDir = (Get-Item -LiteralPath $Candidate).FullName
        $candFiles = @(Get-ChildItem -LiteralPath $candDir -Filter *.png -File)
        if ($candFiles.Count -eq 0) { Fail-Usage "候选目录里没有 PNG：$candDir" }
        foreach ($cf in $candFiles) { $candNames[$cf.Name] = $cf.FullName }
    }

    if ($RequireQaMatrix) {
        $expected = @()
        foreach ($t in @("blue", "green", "white")) {
            foreach ($m in @("light", "dark")) {
                foreach ($p in @("home", "addentry", "overview", "reports", "backup")) {
                    $expected += "$t-$m-$p.png"
                }
            }
        }
        foreach ($p in @("home", "addentry", "overview", "reports", "backup")) {
            $expected += "blue-light-$p-x15.png"
        }
        $missingBase = @($expected | Where-Object { $baseNames -notcontains $_ })
        $extraBase = @($baseNames | Where-Object { $expected -notcontains $_ })
        $hit = $expected.Count - $missingBase.Count
        $matrixNote = ("约定命名矩阵 {0}/{1}；基线缺 {2} 张；基线额外 {3} 张" -f $hit, $expected.Count, $missingBase.Count, $extraBase.Count)
        if ($missingBase.Count -gt 0) {
            $failures.Add("QA 基线矩阵缺少：" + ($missingBase -join ", "))
        }
        if (-not $GeometryOnly) {
            $missingCand = @($expected | Where-Object { -not $candNames.ContainsKey($_) })
            $extraCand = @($candNames.Keys | Where-Object { $expected -notcontains $_ } | Sort-Object)
            $matrixNote += ("；候选缺 {0} 张；候选额外 {1} 张" -f $missingCand.Count, $extraCand.Count)
            if ($missingCand.Count -gt 0) {
                $failures.Add("QA 候选矩阵缺少：" + ($missingCand -join ", "))
            }
            if ($extraCand.Count -gt 0) {
                $failures.Add("QA 候选出现矩阵外命名：" + ($extraCand -join ", "))
            }
        }
    }

    foreach ($bf in $baseFiles) {
        if ($GeometryOnly) {
            $pairs += @{ Name = $bf.Name; Base = $bf.FullName; Cand = $null }
        } else {
            if ($candNames.ContainsKey($bf.Name)) {
                $pairs += @{ Name = $bf.Name; Base = $bf.FullName; Cand = $candNames[$bf.Name] }
            } else {
                $rows.Add(@{
                    File = $bf.Name; SizeText = "-"; BaseBox = "-"; CandBox = "-";
                    CoverageText = "-"; DiffText = "缺少候选"; MaxDelta = "-"; DiffBox = "-";
                    GeomDelta = "-"; Status = "FAIL"; Regions = @()
                })
                $failures.Add("缺少候选文件：$($bf.Name)")
            }
        }
    }
    if (-not $GeometryOnly) {
        $extraCand = @($candNames.Keys | Where-Object { $baseNames -notcontains $_ } | Sort-Object)
        if ($extraCand.Count -gt 0 -and -not $RequireQaMatrix) {
            $matrixNote += ("；候选额外忽略 {0} 张" -f $extraCand.Count)
        }
    }
} else {
    if (-not $GeometryOnly -and ([System.IO.Path]::GetExtension($Candidate).ToLowerInvariant() -ne ".png")) {
        Fail-Usage "单文件模式只支持 PNG"
    }
    $pairs += @{ Name = $baseItem.Name; Base = $baseItem.FullName; Cand = $(if ($GeometryOnly) { $null } else { (Get-Item -LiteralPath $Candidate).FullName }) }
}

# ---------------- 逐张量测 ----------------
foreach ($pair in $pairs) {
    $name = [string]$pair.Name
    $regionSpec = ""
    if ($regionsMap.ContainsKey($name)) { $regionSpec = [string]$regionsMap[$name] }
    try {
        $baseImg = [UiProbeEngine]::Load([string]$pair.Base)
        if ($GeometryOnly) {
            $stats = [UiProbeEngine]::Measure($baseImg, 0, 0, $baseImg.W, $baseImg.H, $BackgroundTolerance)
            $reasons = @()
            if ($MinMarginPx -ge 0) {
                if (-not $stats.HasContent) {
                    $reasons += "未检测到前景内容"
                } elseif (($stats.MarginLeft -lt $MinMarginPx) -or ($stats.MarginTop -lt $MinMarginPx) -or
                          ($stats.MarginRight -lt $MinMarginPx) -or ($stats.MarginBottom -lt $MinMarginPx)) {
                    $reasons += ("内容边距 {0} 小于 {1}px" -f (Format-BoxLtrb $stats), $MinMarginPx)
                }
            }
            $status = if ($reasons.Count -eq 0) { "PASS" } else { "FAIL" }
            if ($reasons.Count -gt 0) { $failures.Add(("{0}：{1}" -f $name, ($reasons -join "；"))) }
            $rows.Add(@{
                File = $name
                SizeText = ("{0}x{1}" -f $baseImg.W, $baseImg.H)
                BaseBox = (Format-BoxLtrb $stats)
                CandBox = "-"
                CoverageText = (Fmt-Pct $stats.Coverage)
                DiffText = "仅几何"
                MaxDelta = "-"
                DiffBox = "-"
                GeomDelta = "-"
                Status = $status
                Regions = @()
            })
        } else {
            $candImg = [UiProbeEngine]::Load([string]$pair.Cand)
            $res = [UiProbeEngine]::Compare($baseImg, $candImg, $BackgroundTolerance, $DiffPixelThreshold, $regionSpec)
            $reasons = @()
            if (-not $res.SizeMatch) {
                $reasons += ("尺寸不一致：{0}x{1} → {2}x{3}" -f $res.BaseW, $res.BaseH, $res.CandW, $res.CandH)
            }
            if ($res.DiffRatio -gt $MaxDiffRatio) {
                $reasons += ("差异像素比 {0} 超过阈值 {1}" -f (Fmt-Pct $res.DiffRatio), (Fmt-Pct $MaxDiffRatio))
            }
            if ($res.SizeMatch) {
                if ($res.GeometryComparable) {
                    if ($res.GeometryDelta -gt $MaxGeometryDeltaPx) {
                        $reasons += ("几何变化 {0}px 超过阈值 {1}px" -f $res.GeometryDelta, $MaxGeometryDeltaPx)
                    }
                } else {
                    $reasons += "只有一侧检测到前景内容，无法比较几何"
                }
            }
            if ($MinMarginPx -ge 0) {
                if (-not $res.CandStats.HasContent) {
                    $reasons += "候选未检测到前景内容"
                } elseif (($res.CandStats.MarginLeft -lt $MinMarginPx) -or ($res.CandStats.MarginTop -lt $MinMarginPx) -or
                          ($res.CandStats.MarginRight -lt $MinMarginPx) -or ($res.CandStats.MarginBottom -lt $MinMarginPx)) {
                    $reasons += ("候选内容边距 {0} 小于 {1}px" -f (Format-BoxLtrb $res.CandStats), $MinMarginPx)
                }
            }
            $rowRegions = @()
            foreach ($reg in $res.Regions) {
                $rReasons = @()
                if (-not $reg.BaseStats.HasContent) { $rReasons += "基线区域内未检测到内容" }
                if (-not $reg.CandStats.HasContent) { $rReasons += "候选区域内未检测到内容" }
                if ($res.SizeMatch -and $reg.GeometryComparable -and $reg.GeometryDelta -gt $MaxGeometryDeltaPx) {
                    $rReasons += ("区域几何变化 {0}px 超过阈值 {1}px" -f $reg.GeometryDelta, $MaxGeometryDeltaPx)
                }
                if ($res.SizeMatch -and $reg.DiffRatio -gt $MaxDiffRatio) {
                    $rReasons += ("区域差异比 {0} 超过阈值 {1}" -f (Fmt-Pct $reg.DiffRatio), (Fmt-Pct $MaxDiffRatio))
                }
                if ($MinMarginPx -ge 0 -and $reg.CandStats.HasContent) {
                    if (($reg.CandStats.MarginLeft -lt $MinMarginPx) -or ($reg.CandStats.MarginTop -lt $MinMarginPx) -or
                        ($reg.CandStats.MarginRight -lt $MinMarginPx) -or ($reg.CandStats.MarginBottom -lt $MinMarginPx)) {
                        $rReasons += ("区域候选边距 {0} 小于 {1}px" -f (Format-BoxLtrb $reg.CandStats), $MinMarginPx)
                    }
                }
                $rStatus = if ($rReasons.Count -eq 0) { "PASS" } else { "FAIL" }
                if ($rReasons.Count -gt 0) {
                    $failures.Add(("{0} [{1}]：{2}" -f $name, $reg.Name, ($rReasons -join "；")))
                }
                $rowRegions += @{
                    Name = $reg.Name
                    Rect = ("{0},{1} {2}x{3}" -f $reg.X, $reg.Y, $reg.W, $reg.H)
                    BaseMargins = (Format-BoxLtrb $reg.BaseStats)
                    CandMargins = (Format-BoxLtrb $reg.CandStats)
                    CoverageText = ("{0} / {1}" -f (Fmt-Pct $reg.BaseStats.Coverage), (Fmt-Pct $reg.CandStats.Coverage))
                    DiffText = (Fmt-Pct $reg.DiffRatio)
                    MaxDelta = $reg.MaxDelta.ToString()
                    GeomDelta = $(if ($reg.GeometryComparable) { $reg.GeometryDelta.ToString() } else { "不可比" })
                    Status = $rStatus
                }
            }
            $status = if ($reasons.Count -eq 0) { "PASS" } else { "FAIL" }
            if ($reasons.Count -gt 0) { $failures.Add(("{0}：{1}" -f $name, ($reasons -join "；"))) }
            $coverageText = ("{0} / {1}" -f (Fmt-Pct $res.BaseStats.Coverage), (Fmt-Pct $res.CandStats.Coverage))
            $rows.Add(@{
                File = $name
                SizeText = ("{0}x{1}" -f $res.BaseW, $res.BaseH) + $(if ($res.SizeMatch) { "" } else { (" → {0}x{1}" -f $res.CandW, $res.CandH) })
                BaseBox = (Format-BoxLtrb $res.BaseStats)
                CandBox = (Format-BoxLtrb $res.CandStats)
                CoverageText = $coverageText
                DiffText = $(if ($res.SizeMatch) { Fmt-Pct $res.DiffRatio } else { "尺寸不同" })
                MaxDelta = $(if ($res.SizeMatch) { $res.MaxDelta.ToString() } else { "-" })
                DiffBox = $(if ($res.SizeMatch -and $res.HasDiffBox) { Format-BoxXy $res.DiffLeft $res.DiffTop $res.DiffRight $res.DiffBottom } else { "-" })
                GeomDelta = $(if ($res.SizeMatch -and $res.GeometryComparable) { $res.GeometryDelta.ToString() } elseif ($res.SizeMatch) { "不可比" } else { "-" })
                Status = $status
                Regions = $rowRegions
            })
            foreach ($rr in $rowRegions) { $regionRows.Add(@{ File = $name; Region = $rr }) }
        }
    } catch {
        $failures.Add(("{0}：读取或量测失败（{1}）" -f $name, $_.Exception.Message))
        $rows.Add(@{
            File = $name; SizeText = "-"; BaseBox = "-"; CandBox = "-"; CoverageText = "-";
            DiffText = "读取失败"; MaxDelta = "-"; DiffBox = "-"; GeomDelta = "-"; Status = "FAIL"; Regions = @()
        })
    }
}

# ---------------- 报告输出 ----------------
$overall = if ($failures.Count -eq 0) { "PASS" } else { "FAIL" }
$lines = New-Object System.Collections.Generic.List[string]
$lines.Add("# Lumo UI 判据报告")
$lines.Add("")
$lines.Add(("- 生成时间：{0}" -f (Get-Date -Format "yyyy-MM-dd HH:mm:ss")))
$lines.Add(("- 基线：``{0}``" -f $Baseline))
if (-not $GeometryOnly) { $lines.Add(("- 候选：``{0}``" -f $Candidate)) }
$lines.Add(("- 模式：{0}" -f $(if ($GeometryOnly) { "仅几何" } else { "几何 + 差异" })))
$lines.Add(("- 阈值：MaxDiffRatio={0}，MaxGeometryDeltaPx={1}px，DiffPixelThreshold={2}，BackgroundTolerance={3}，MinMarginPx={4}" -f (Fmt-Pct $MaxDiffRatio), $MaxGeometryDeltaPx, $DiffPixelThreshold, $BackgroundTolerance, $MinMarginPx))
$lines.Add(("- 矩阵校验：{0}" -f $matrixNote))
$lines.Add(("- 结论：**{0}**（{1} 张图，{2} 条失败）" -f $overall, $rows.Count, $failures.Count))
$lines.Add("")
$lines.Add("## 截图几何与差异")
$lines.Add("")
if ($GeometryOnly) {
    $lines.Add("| 文件 | 尺寸 | 内容边距 L,T,R,B | 覆盖率 | 判定 |")
    $lines.Add("|---|---|---|---|---|")
    foreach ($row in $rows) {
        $lines.Add(("| {0} | {1} | {2} | {3} | {4} |" -f $row.File, $row.SizeText, $row.BaseBox, $row.CoverageText, $row.Status))
    }
} else {
    $lines.Add("| 文件 | 尺寸 | 基线边距 L,T,R,B | 候选边距 L,T,R,B | 覆盖率 基/候 | 变化像素比 | 最大通道差 | 变化区域框 | 几何差(px) | 判定 |")
    $lines.Add("|---|---|---|---|---|---|---|---|---|---|")
    foreach ($row in $rows) {
        $lines.Add(("| {0} | {1} | {2} | {3} | {4} | {5} | {6} | {7} | {8} | {9} |" -f $row.File, $row.SizeText, $row.BaseBox, $row.CandBox, $row.CoverageText, $row.DiffText, $row.MaxDelta, $row.DiffBox, $row.GeomDelta, $row.Status))
    }
}
$lines.Add("")
if ($regionRows.Count -gt 0) {
    $lines.Add("## 区域探针")
    $lines.Add("")
    $lines.Add("| 文件 | 区域 | 区域坐标 | 基线边距 | 候选边距 | 覆盖率 基/候 | 区域差异比 | 最大差 | 几何差(px) | 判定 |")
    $lines.Add("|---|---|---|---|---|---|---|---|---|---|")
    foreach ($x in $regionRows) {
        $r = $x.Region
        $lines.Add(("| {0} | {1} | {2} | {3} | {4} | {5} | {6} | {7} | {8} | {9} |" -f $x.File, $r.Name, $r.Rect, $r.BaseMargins, $r.CandMargins, $r.CoverageText, $r.DiffText, $r.MaxDelta, $r.GeomDelta, $r.Status))
    }
    $lines.Add("")
}
if ($failures.Count -gt 0) {
    $lines.Add("## 失败项")
    $lines.Add("")
    foreach ($f in $failures) { $lines.Add(("- " + $f)) }
    $lines.Add("")
} else {
    $lines.Add("未发现超过阈值的几何或差异问题。")
    $lines.Add("")
}
$reportText = ($lines -join [Environment]::NewLine)

if ($Report -ne "") {
    $reportDir = Split-Path -Parent $Report
    if ($reportDir -ne "" -and -not (Test-Path -LiteralPath $reportDir)) {
        New-Item -ItemType Directory -Force -Path $reportDir | Out-Null
    }
    $utf8 = New-Object System.Text.UTF8Encoding($false)
    [System.IO.File]::WriteAllText($Report, $reportText, $utf8)
    Write-Host ("[报告] {0}" -f $Report)
    Write-Host ("[结论] {0}（{1} 张图，{2} 条失败）" -f $overall, $rows.Count, $failures.Count)
    if ($failures.Count -gt 0) {
        foreach ($f in $failures) { Write-Host ("  - {0}" -f $f) -ForegroundColor Yellow }
    }
} else {
    Write-Host $reportText
}

if ($failures.Count -gt 0) { exit 1 }
exit 0
