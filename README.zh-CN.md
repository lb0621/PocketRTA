<p align="center"><a href="README.md">English</a> | <b>简体中文</b></p>

![Pocket RTA](docs/screenshots/hero.png)

<p>
  <img alt="version" src="https://img.shields.io/badge/version-1.0-22c1e0?style=flat-square">
  <img alt="android" src="https://img.shields.io/badge/Android-8.0%2B-3ddc84?style=flat-square&logo=android&logoColor=white">
  <img alt="kotlin" src="https://img.shields.io/badge/Kotlin-native%20SDK-7f52ff?style=flat-square&logo=kotlin&logoColor=white">
  <img alt="tests" src="https://img.shields.io/badge/tests-83%20passed-2ea44f?style=flat-square">
  <img alt="apk" src="https://img.shields.io/badge/APK-750%20KB-2ea6c9?style=flat-square">
</p>

**Pocket RTA** 是一款运行在 Android 手机上的实时音频频谱分析仪（Real-Time Analyzer，RTA），包名 `com.pocketrta.app`，使用原生 Kotlin 与 Android SDK 实现（无 AndroidX、无第三方运行时依赖）。它把手机麦克风变成一台便携的实时频谱 / 声压监测工具：连续采集音频，实时做 FFT 与分数倍频程积分，显示曲线、柱状与伪 3D 瀑布图，并支持类似 TrueRTA 的 Speed Tradeoff、平均方式、峰值保持、参考曲线对比与单点 dB SPL 校准。

- 当前版本：**1.0**（versionCode 2，2026-12-23 发布）
- 最低系统：Android 8.0（API 26），targetSdk 34
- 发行包：`release/PocketRTA-1.0.apk`（767,281 字节 ≈ 750 KB，纯本地运行，无网络权限）
- 下载方式：扫描下方二维码，通过百度网盘下载 `PocketRTA-1.0.apk`
- 快速安装：`adb install -r release/PocketRTA-1.0.apk`，或把 APK 传到手机点击安装；鸿蒙 5 及以上用户请看 [下载与安装（安卓与鸿蒙）](#下载与安装安卓与鸿蒙)
- 发布说明：[release/RELEASE_NOTES-1.0.md](release/RELEASE_NOTES-1.0.md)
- GitHub 仓库：<https://github.com/lb0621/PocketRTA> · 版本发布：[Releases v1.0](https://github.com/lb0621/PocketRTA/releases/tag/v1.0)

<p align="center">
  <img src="docs/qrcode.png" width="190" alt="扫码下载 PocketRTA-1.0.apk（百度网盘）"><br>
  <sub><b>扫码下载（百度网盘）</b> · 手机扫码打开分享页，下载 PocketRTA-1.0.apk</sub>
</p>

## 目录

- [界面预览](#界面预览)
- [三步上手](#三步上手)
- [功能特性](#功能特性)
- [核心原理](#核心原理)
- [项目结构](#项目结构)
- [构建与运行](#构建与运行)
- [下载与安装（安卓与鸿蒙）](#下载与安装安卓与鸿蒙)
- [测试](#测试)
- [版本与发布](#版本与发布)
- [发布说明（v1.0）](release/RELEASE_NOTES-1.0.md)
- [已知限制与使用说明](#已知限制与使用说明)
- [作者与联系](#作者与联系)

---

## 界面预览

<table>
  <tr>
    <td align="center" width="33%"><img src="docs/screenshots/01-curve.png" width="250" alt="实时曲线"><br><sub><b>实时曲线</b> · 1/24 倍频程 · 20 Hz–20 kHz · dB SPL（估算）</sub></td>
    <td align="center" width="33%"><img src="docs/screenshots/02-waterfall.png" width="250" alt="伪 3D 瀑布"><br><sub><b>伪 3D 瀑布</b> · 最近 10 s · 近端 = 最新（现在）</sub></td>
    <td align="center" width="33%"><img src="docs/screenshots/06-bars.png" width="250" alt="实时柱状图"><br><sub><b>柱状视图</b> · 1/24 倍频程 · 20 Hz–20 kHz</sub></td>
  </tr>
  <tr>
    <td align="center"><img src="docs/screenshots/08-curve-ref.png" width="250" alt="参考曲线叠加"><br><sub><b>参考曲线叠加</b> · 粉噪参考线（水平）+ 实时曲线</sub></td>
    <td align="center"><img src="docs/screenshots/09-focus.png" width="250" alt="专注模式"><br><sub><b>专注模式</b> · 双击图表全屏，保留暂停 / 快照 / 退出</sub></td>
    <td align="center"><img src="docs/screenshots/02b-waterfall-live.png" width="250" alt="测量中的伪 3D 瀑布"><br><sub><b>测量中的瀑布</b> · 亮蓝→青→绿→黄→红高对比配色</sub></td>
  </tr>
  <tr>
    <td align="center"><img src="docs/screenshots/07-ref-dialog.png" width="250" alt="推荐参考曲线"><br><sub><b>推荐参考曲线</b> · 粉噪 / 白噪 / 哈曼 / 影院 X / 车载风格</sub></td>
    <td align="center"><img src="docs/screenshots/10-calibration.png" width="250" alt="校准与显示单位"><br><sub><b>校准与显示单位</b> · dBFS 或估算 dB SPL（94 dB SPL 单点校准）</sub></td>
    <td align="center"><img src="docs/screenshots/04-settings-average.png" width="250" alt="测量平均与峰值保持设置"><br><sub><b>测量平均与峰值保持</b> · 指数 / 线性 / 关闭 + Speed Tradeoff</sub></td>
  </tr>
  <tr>
    <td align="center"><img src="docs/screenshots/03-settings-display.png" width="250" alt="显示与测量设置"><br><sub><b>显示与测量设置</b> · 频率轴尺度、频率与幅度范围</sub></td>
    <td align="center" colspan="2" valign="middle"><sub>真实设备截图（HBN-AL00 · 48 kHz · 1/24 倍频程 · 截图对应 v1.0 正式版）<br>全部图片均为应用实际运行画面，未做界面合成或美化。</sub></td>
  </tr>
</table>

<p align="center">
  <img src="docs/screenshots/05-settings-waterfall-landscape.png" width="640" alt="横屏设置面板：瀑布时间窗与平滑"><br>
  <sub>横屏下的设置面板：Speed Tradeoff 说明、瀑布时间窗（5–120 s，步进 5 s）与瀑布平滑档位</sub>
</p>

---

## 三步上手

| 步骤 | 做什么 | 提示 |
|---|---|---|
| 1 | 扫码下载并安装 `PocketRTA-1.0.apk` | 首次安装需允许“安装未知应用”；鸿蒙 5+ 需通过卓易通，见下文 |
| 2 | 点底部“开始测量”，允许麦克风权限 | 顶部状态栏会显示实际输入设备、录制流、声道与采样率 |
| 3 | 按需切换视图与设置 | 想要更平稳：1/3 倍频程 + 平滑 1 s（或线性 2 s）；对比目标曲线：左下“参考曲线”；校准：更多 → 校准与显示单位 |

---

## 功能特性

### 采集与输入
- `AudioRecord` 实时采集，按“系统支持则 UNPROCESSED → DEFAULT → MIC”的顺序选择录制流，优先使用未处理、固定增益的链路。
- 自动关闭系统自带的 AEC（回声消除）、AGC（自动增益）与 NS（降噪）音效，避免频谱被处理修改。
- 可选输入设备、录制流（AudioSource）、单声道 / 立体声、显示声道（1/2）与左右声道交换。
- 状态区显示实际使用的设备、录制流、声道数、采样率与编码格式。

### 频谱分析
- 倍频程分辨率：1/1、1/3、1/6、1/12、1/24，频带按 IEC 61260 标称中心频率（20 Hz – 20 kHz）划分。
- 实时 FFT（Hann 窗、87.5% 重叠、单边功率谱），各频带对 FFT 频点功率积分得到带总电平。
- **Speed Tradeoff**（参考 TrueRTA）：在“更新速度”与“频率/时间分辨率”之间取舍。
  - 自动（按倍频程）：1/1–1/3 用 32768 点，1/6–1/12 用 65536 点，1/24 用 131072 点；
  - 20 Hz（精细 / 慢）：固定 131072 点，48 kHz 约 0.34 s/帧；
  - 40 Hz（均衡）：固定 65536 点，约 0.17 s/帧；
  - 80 Hz（快速）：固定 32768 点，约 0.085 s/帧。
- **测量平均**（参考 TrueRTA Average，均在功率域计算）：
  - 指数平均：时间常数 35 ms（Impulse）/ 125 ms（Fast）/ 500 ms / 1 s（Slow，默认）/ 3 s / 5 s；
  - 线性平均：最近 1 / 2 / 4 / 8 秒内所有帧等权平均（帧数由时间窗与帧间隔自动换算）；
  - 关闭：逐帧显示原始值。
- **峰值保持（Peak Hold）**：独立开关，默认关闭；开启后每个频带与总级保留本次测量中的最大平均读数，读数只增不减。
- 顶部“平滑”快捷按钮：指数平均下循环切换时间常数；其它平均模式下点击会打开“显示与测量设置”。

### 显示与坐标
- 三种视图：**曲线**、**柱状**、**瀑布（伪 3D）**。
- 频率轴默认 20 Hz – 20 kHz；支持**对数**（倍频程等距）与**线性**（Hz 等距）切换，主图与瀑布图同步。
- 对数轴参考 TrueRTA 粗网格：100 Hz / 1 kHz / 10 kHz 加粗并高亮；中间按 1–2–5 对数刻度插入细分（放大后自动加密）；线性轴采用 1 / 2 / 2.5 / 5 的规整步进。
- 精确设置频率与幅度上下限，避免只能靠双指捏合难对准的问题。
- 坐标轴手势：在底部频率轴带双指捏合只缩放频率，在左侧 dB 轴带双指捏合只缩放幅度；绘图区内两指拖动平移；点按显示十字光标与读数。
- **专注模式**：双击绘图区或瀑布区进入，隐藏状态栏、顶栏、底栏与参考曲线条，仅保留悬浮的“开始/暂停、保存快照、退出”；再次双击退出。
- 顶栏与按钮会按横屏 / 竖屏自适应排布。

### 瀑布图（伪 3D）
- 参考 REW 视角的伪 3D 水面：底面为平行四边形网格，每条时间片有渐变填充与脊线，**高度与颜色同时表示幅度**。
- 靠近屏幕一侧的最前缘是**最新（现在）**，历史时间片依次向右上方后退；时间轴用“现在 / 2.5s前 / …”标注。
- 默认显示最近 **10 秒**，可在设置中调节 5–120 秒；最多 56 个时间片、每片 64 个频率采样。
- 瀑布平滑档位：关 / 轻（3 段）/ 中（5 段，默认）/ 重（7 段），在功率域做对称移动平均。
- 高对比配色：亮蓝 → 蓝 → 天蓝 → 青 → 绿 → 黄绿 → 黄 → 橙 → 红；颜色归一化带 `norm^0.72` 拉伸，低电平数据在深色背景上也能分出层次；越旧的时间片略微压暗。

### 参考曲线与快照
- 内置 7 条推荐参考曲线（均为 1 kHz 归一为 0 dB 的相对形态）：
  - 噪声分布：粉噪分布、白噪分布；
  - 房间 / 影院：哈曼风格房间曲线、影院 X 曲线；
  - 车载风格（社区常见走向示意，非厂商官方曲线）：柏林之声风格、宝华韦健风格、BOSE 风格。
- 每条推荐曲线可单独显示 / 隐藏；可开启“按 1 kHz 自动对齐实时曲线”，也可在曲线区按住上下拖动调整位置。
- 可冻结保存最多 **24 条**参考快照；点击标签显示 / 隐藏，长按改名或删除。
- 快照保存当时的频带 dBFS 电平与设置元数据（倍频程、平滑时间、采样率、设备/声道），不会随参考曲线的拖动而改变。

### 校准与单位
- 未校准：显示 **dBFS**（满幅正弦 = 0 dBFS）。
- 估算 SPL：以 94 dB SPL、1 kHz 的单点校准得到偏移量，显示 **dB SPL(估)**。
- 校准档案按“设备 + 录制流 + 实际声道数 + 采样率 + 声道交换 + 显示声道”的链路键隔离保存。

### 数据导入导出
- 导出 / 导入工程文件（`.rta.json`）：保存全部快照、校准档案、显示单位；导入会替换当前快照与校准档案。
- 导出 CSV（`.csv`，UTF-8 带 BOM，Excel 直接打开）：每条曲线两列 `Frequency_Hz`、`Level_dBFS`，多曲线并排。
- 应用私有目录自动保存当前快照、校准档案、显示设置与推荐曲线状态。

---

## 核心原理

### 1. 采集与分析链路

```
AudioRecord (UNPROCESSED 优先, 关闭 AEC/AGC/NS)
  └─ 每声道一个 FIFO 队列 + 独立分析线程
       └─ RtaCore
            ├─ 环形缓冲收集最新 FFT 长度的样本（Hann 窗）
            ├─ 实数 FFT（基 2，原地）→ 单边功率谱
            ├─ 按倍频程频带对频点功率求积分 → 各频带功率 + 20 Hz–20 kHz 总功率
            ├─ 功率域时间平均（关闭 / 指数 / 线性）
            ├─ 可选峰值保持（逐频带 / 总级取历史最大）
            ├─ 写瀑布历史（记录平均结果，不含峰值保持）
            └─ 转 dBFS 输出 BandFrame → 主线程刷新曲线 / 读数 / 瀑布
```

- 采样数据通过 `AudioRecord` 读取（优先 float，否则 PCM 16-bit），按声道拆分后送入分析线程。
- 分析线程设置 `THREAD_PRIORITY_AUDIO`，降低被系统调度打断导致的丢帧。
- 界面帧回调统一投递到主线程；切到后台自动暂停并在返回时恢复。

### 2. FFT 与频带积分

- 窗函数：Hann 窗 `w[n] = 0.5 − 0.5·cos(2πn/N)`；窗能量 `Σw²` 参与归一化，保证满幅正弦在对应频带读数约为 0 dBFS。
- 帧长与帧移：`hop = FFT 长度 / 8`，相邻帧重叠 87.5%，在更新速度与频率分辨率之间折中。

| 倍频程 | 自动 FFT 长度 | 帧间间隔（48 kHz） | 备注 |
|---|---|---|---|
| 1/1、1/3 | 32768（0.68 s 窗） | 85.3 ms | 自动档默认 |
| 1/6、1/12 | 65536（1.37 s 窗） | 170.7 ms | 自动档默认 |
| 1/24 | 131072（2.73 s 窗） | 341.3 ms | 自动档默认 |
| 任意 | 131072（Speed 20 Hz） | 341.3 ms | 低频最精细、最慢 |
| 任意 | 65536（Speed 40 Hz） | 170.7 ms | 均衡 |
| 任意 | 32768（Speed 80 Hz） | 85.3 ms | 最快，低频窄带精度下降 |

- 频带：1/1 与 1/3 采用 IEC 61260 标称中心频率表；1/6、1/12、1/24 使用 `1000·2^(k/n)` 精确生成并附加 20 Hz、20 kHz 端点（1 kHz 始终为整数中心）。频带上下界取相邻中心频率的几何平均。
- 频带能量：把落在 `[lower, upper]` 内所有 FFT 频点的单边功率求和（前缀和在帧内一次完成，各频带 O(1) 取差）。
- 总级（Overall）：对 20 Hz – 20 kHz 内（且不超过奈奎斯特频率 0.499 倍采样率）的所有频点功率求和。

### 3. dBFS 定义

单边功率谱按“满幅正弦 = 0 dBFS”归一化：功率 `P`（线性相对值）转换为

```
dBFS = 10 · log10(2 · P)
```

静音或功率为 0 时钳制到 −150 dBFS 的下限。校准偏移、图表纵轴与瀑布颜色都在这个 dBFS 基础上叠加显示偏移。

### 4. 时间平均（Average）与峰值保持（Peak Hold）

所有平均都在**线性功率域**进行（先平均功率再转 dB，避免在 dB 域平均带来的偏差），对每个频带和总级分别计算。设当前帧原始功率为 `x[n]`，帧间隔 `Δt = hop / 采样率`：

- **关闭**：直接显示 `x[n]`，响应最快，帧间抖动也最大。
- **指数平均**（类似声级计 Fast / Slow、TrueRTA 的指数平均）：

  ```
  s[n] = a · x[n] + (1 − a) · s[n−1]，  a = 1 − exp(−Δt / τ)
  ```

  `τ` 为时间常数（35 ms / 125 ms / 500 ms / 1 s / 3 s / 5 s）。首帧直接取原始功率；之后瞬时冲击被按 `τ` 指数衰减，`τ` 越大曲线越稳、跟随越慢。由于 `Δt` 随倍频程与 Speed Tradeoff 变化，同一 `τ` 在不同设置下的平滑力度不同（例如 1/24 + 自动档 `Δt = 0.34 s` 时，125 ms 档的 `a ≈ 0.94`，几乎不平滑；1 s 档 `a ≈ 0.29`，等效约 6 帧）。
- **线性平均**：

  ```
  s[n] = (1 / N) · Σ x[k]，  k = n−N+1 … n，  N = round(时间窗 / Δt)
  ```

  `N` 按当前帧间隔自动换算（上限 256 帧），窗口未填满时用已有帧平均。它对随机噪声的抑制更明显，但阶跃响应是“平台 + 滑出窗口后回落”，跟随比指数平均更滞后。切换时间窗会重置窗口。
- **峰值保持**：独立于平均方式，默认关闭。开启后对平均后的功率逐频带取历史最大值：

  ```
  peak[n] = max(peak[n−1], s_avg[n])
  ```

  曲线与读数显示 `peak`，因此只增不减，会抬高读数、不代表当前真实电平；重新开始测量、切换倍频程 / Speed Tradeoff、关闭峰值保持或修改平均方式 / 时间窗时复位。**瀑布图始终写入平均后、未做峰值保持的结果**，避免历史被“只增不减”污染。

### 5. 估算 dB SPL 与校准

- 校准档案记录“在 94 dB SPL、1 kHz 下，该链路的 dBFS 读数”，例如 −37 dBFS → 偏移 +131.0 dB。
- `SPL = dBFS + 偏移`，只在相同设备、录制流、声道、采样率与交换设置下有效；更换链路会自动切换到对应档案。
- 这是**单点估算**：不包含麦克风频率响应修正，不等同于经过校准的声级计。系统强制 AGC / 降噪 / 波束成形或设备自带音效时会失真。

### 6. 倍频程带电平与功率谱密度（PSD）

图表显示的是每个分数倍频程频带的**带总电平**，不是每 Hz 的功率谱密度：

```
PSD ≈ 带电平 − 10·log10(带宽 Hz)
```

例如 1/3 倍频程 1 kHz 带宽约 231 Hz，0 dBFS 带电平约等于 −23.6 dBFS/Hz。粉噪每 Hz 功率 ∝ 1/f（−3.01 dB/倍频程），但倍频程带宽同时翻倍，二者抵消，因此粉噪的带电平近似水平；白噪每 Hz 功率恒定，带功率 ∝ 带宽 ∝ f，带电平每倍频程 +3.01 dB。安静房间底噪常因空调、交通、结构振动、50 Hz 工频与麦克风低频自噪而呈现“低频高、高频低”，与粉噪水平线不同是正常现象。

### 7. 频率轴映射与刻度

- 归一化坐标 `u ∈ [0, 1]` 覆盖 20 Hz – 20 kHz：
  - 对数：`u = ln(f / 20) / ln(1000)`；
  - 线性：`u = (f − 20) / 19980`。
- 显示范围 `[freqMin, freqMax]` 映射到绘图区宽度，缩放 / 平移都在归一化域内计算，最大放大 16 倍，且不会超出设置的显示范围。
- 刻度由 `AxisTicks.frequencyTicks()` 按当前可见范围动态生成：对数轴根据跨越的十倍频程数量选择步长（1/10 倍频 1..9、0.5、0.25、0.10、0.05 等），100 Hz / 1 kHz / 10 kHz 标记为主刻度并强制保留标签；线性轴取 1 / 2 / 2.5 / 5 序列，标签按最小屏幕间距自动取舍，避免重叠。

### 8. 瀑布图渲染

- 历史缓存：`WaterfallBuffer` 保留最近 120 秒的帧（时间戳 + 各频带 dBFS），随时可用当前时间窗切片。
- 分片与平滑（`WaterfallMath.buildSlices`）：
  1. 取时间窗内的行，按时间均分为至多 56 组（组内先在功率域平均，时间取组末）；
  2. 按“瀑布平滑”档位（1 / 3 / 5 / 7 段）对相邻组做对称功率域移动平均；
  3. 计算 `ageFrac = (最新时间 − 切片时间) / 时间窗`，输出按最旧 → 最新排列（画家算法：先画后面、再画前面）。
- 重采样（`WaterfallMath.resample`）：按当前频率尺度（对数或线性）把各频带电平线性插值到 64 个等屏距列，保证两种尺度下网格均匀。
- 高度与颜色：电平先按设置的幅度范围归一化到 0..1（`normLevel`），高度直接映射；颜色先做 `t^0.72` 拉伸再查 256 级色带（亮蓝 → 青 → 绿 → 黄 → 橙 → 红）。时间片越旧填充越压暗（最多 30%）、脊线略暗（10%），前缘最新脊线加粗提亮。
- 伪 3D 几何：底面为平行四边形，前缘为频率轴，右后方为时间轴（标注“现在 / 2.5s前 …”），左侧为 dB 轴；从后向前逐片绘制渐变填充与脊线，实现自然遮挡。

### 9. 参考曲线

- 各曲线以“相对 1 kHz 的 dB 形态”定义，采样到当前倍频程中心频率上；渲染时支持：
  - 1 kHz 自动对齐：让曲线在 1 kHz 处与实时测量值重合；
  - 手工上下拖动：在曲线区上下滑动修改垂直偏移（自动关闭自动对齐）。
- 粉噪 / 白噪是理论分布，哈曼 / X 曲线是目标曲线，车载三款为社区常见走向的示意，均不是安静房间底噪模型。

### 10. 手势与视口

- `RtaViewport` 统一管理频率 / 幅度缩放与平移；`ChartGestures` 根据触摸起点所在的轴带（底部频率带 / 左侧 dB 带）决定缩放对象，绘图区内不响应捏合，只允许双击进入专注模式与两指平移。
- 点按绘图区显示十字光标，读数取当前光标频率、所在频带与幅度。

---

## 项目结构

```
PocketRTA/
├─ README.md                         # 英文说明（默认显示）
├─ README.zh-CN.md                   # 中文说明（本文件）
├─ .gitignore                        # 忽略构建目录等
├─ docs/
│  ├─ qrcode.png                     # 百度网盘下载二维码
│  └─ screenshots/                   # 本文档使用的真实设备截图与头图
├─ release/
│  ├─ PocketRTA-1.0.apk              # 1.0 发行 APK（sha256 0b256f8e…19b4）
│  └─ RELEASE_NOTES-1.0.md           # 1.0 发布说明
├─ dist/
│  └─ PocketRTA-1.0-debug.apk        # 1.0 debug 构建
├─ app/
│  ├─ build.gradle.kts               # 版本 1.0（versionCode 2）
│  └─ src/
│     ├─ main/
│     │  ├─ AndroidManifest.xml
│     │  ├─ res/                     # 图标、主题
│     │  └─ java/com/pocketrta/app/
│     │     ├─ MainActivity.kt       # 界面、设置对话框、文件导入导出、参考曲线状态
│     │     ├─ audio/
│     │     │  ├─ AudioEngine.kt     # AudioRecord 采集、设备/录制流选择、分析线程
│     │     │  └─ AudioDevices.kt    # 输入设备枚举与名称
│     │     ├─ data/
│     │     │  ├─ Models.kt          # Trace / CalibrationProfile / SessionData
│     │     │  ├─ PlotSettings.kt    # FreqScale / SpeedTradeoff / AxisConfig / 频率映射
│     │     │  ├─ AverageConfig.kt   # 平均方式、时间常数、峰值保持配置
│     │     │  ├─ AxisTicks.kt       # 频率轴刻度生成
│     │     │  ├─ ReferenceCurves.kt # 7 条推荐参考曲线与 1 kHz 对齐数学
│     │     │  └─ ProjectStore.kt    # JSON / CSV 序列化与本地会话存储
│     │     ├─ dsp/
│     │     │  ├─ Fft.kt             # 基 2 原地 FFT
│     │     │  ├─ OctaveBands.kt     # IEC 61260 分数倍频程频带
│     │     │  ├─ FrameAverager.kt   # 功率域指数 / 线性平均
│     │     │  ├─ RtaCore.kt         # 单声道分析核心（FFT→频带→平均→峰值保持→瀑布）
│     │     │  └─ WaterfallBuffer.kt # 瀑布历史缓存
│     │     └─ ui/
│     │        ├─ UiKit.kt           # 颜色、字体、圆角背景、对话框与控件工具
│     │        ├─ RtaViewport.kt     # 坐标缩放 / 平移 / 映射
│     │        ├─ ChartGestures.kt   # 手势区域判定
│     │        ├─ RtaChartView.kt    # 曲线 / 柱状图绘制
│     │        ├─ WaterfallMath.kt   # 瀑布分片、平滑、重采样与配色
│     │        └─ WaterfallView.kt   # 伪 3D 瀑布绘制
│     └─ test/java/com/pocketrta/app/
│        ├─ data/AverageConfigTest.kt、AxisTicksTest.kt、PlotSettingsTest.kt、ReferenceCurvesTest.kt
│        ├─ dsp/DspTest.kt、FrameAveragerTest.kt
│        └─ ui/ChartGesturesTest.kt、RtaViewportTest.kt、WaterfallMathTest.kt
└─ build.gradle.kts / settings.gradle.kts / gradle.properties
```

---

## 构建与运行

环境要求：
- JDK 17
- Android SDK（compileSdk 35、build-tools 35）
- Gradle 8.10.2（或兼容版本）

示例（路径按本机调整）：

```bash
export JAVA_HOME="C:/path/to/jdk-17"
export GRADLE_USER_HOME="C:/path/to/gradle-home"
export ANDROID_HOME="C:/Users/<user>/AppData/Local/Android/Sdk"

# 单元测试 + 构建 debug / release
gradle -p PocketRTA --console=plain testDebugUnitTest assembleDebug assembleRelease
```

产物位置：
- debug：`app/build/outputs/apk/debug/app-debug.apk`
- release：`app/build/outputs/apk/release/app-release.apk`

`assembleRelease` 使用本地配置生成正式包；未配置时输出未签名 APK（`app-release-unsigned.apk`）。debug 包适合开发调试。

安装与启动：

```bash
adb install -r release/PocketRTA-1.0.apk
adb shell am start -n com.pocketrta.app/.MainActivity
```

首次点击“开始测量”时需要授予麦克风权限。

---

## 下载与安装（安卓与鸿蒙）

### 扫码下载（百度网盘）

<p align="center">
  <img src="docs/qrcode.png" width="260" alt="扫码下载 PocketRTA-1.0.apk（百度网盘）"><br>
  <sub>手机扫码（相机 / 微信 / 浏览器均可）打开百度网盘分享页，下载 <code>PocketRTA-1.0.apk</code></sub>
</p>

- 扫码进入百度网盘分享页后，下载 `PocketRTA-1.0.apk` 并点击安装；
- 微信内如无法直接下载：点右上角「··· → 在浏览器打开」，或在百度网盘 App 中保存后从「我的文件」下载；
- 如果收到的是聊天软件转发的 `PocketRTA-1.0.apk.1`：打开“文件管理 → 最近”（或 `Download/WeiXin`）→ 长按重命名 → 删掉末尾的 `.1` 改回 `PocketRTA-1.0.apk` → 点击安装；
- 文件信息（下载后可在电脑上用 PowerShell `Get-FileHash .\PocketRTA-1.0.apk -Algorithm SHA256` 核对）：

```text
PocketRTA-1.0.apk
大小：767,281 字节（约 750 KB）
SHA-256：0b256f8e549a45a7e22d28718b429d9d69c95ceba625772b8c6ef86891b819b4
```

### 鸿蒙手机（HarmonyOS）怎么装？

先确认系统版本：**设置 → 关于手机 → 版本号**。

**情况 A：HarmonyOS 4.x 及以下（仍兼容安卓 APK）**

1. 扫描上方二维码或在百度网盘 App 内下载 `PocketRTA-1.0.apk`，传到手机后点击安装；
2. 若提示“纯净模式 / 外部来源应用”，按弹窗允许从该来源安装；被拦截时进入 设置 → 系统和更新 → 纯净模式，临时关闭“增强防护”后重试；
3. 安装完成后可重新打开纯净模式，不影响已安装的应用。

**情况 B：HarmonyOS 5 / NEXT（纯血鸿蒙，系统不再直接运行 APK）**

1. 打开华为应用市场，搜索并安装 **卓易通**（官方安卓兼容容器），首次启动时按提示下载安卓运行环境；
2. 把 `PocketRTA-1.0.apk` 保存到手机本地（如“文件管理 → 下载”）；
3. 打开卓易通，使用“本地安装 / 文件”入口选择该 APK；或者在系统文件管理中点击 APK，在“打开方式”里选择 **卓易通**；
4. 若点安装无反应：到 设置 → 隐私和安全 → 应用内安装其他应用，给卓易通（及“搜应用”组件）放行；并确认已退出“隐私空间”/“坚盾守护模式”（卓易通官方提示这两者可能导致无法使用或功能受限）；
5. 首次启动时授予麦克风权限；若没有弹窗，到 系统设置 → 应用 → 卓易通 → 权限 → 麦克风 中手动允许。

> 说明：华为官方文档明确指出“通过互联网下载的安装包是否支持安装，以卓易通实际支持为准”。Pocket RTA 只依赖标准 Android SDK、单权限 `RECORD_AUDIO`、无 Google 服务、无原生 so 库，兼容性风险较低；但**作者尚未在 HarmonyOS 5 及以上真机实测**，以下问题来自兼容层常见限制，供排查参考。

### 在卓易通中使用可能遇到的问题

| 现象 | 可能原因 | 处理建议 |
|---|---|---|
| 没声音、曲线贴在 −150 dBFS | 卓易通或应用未拿到麦克风权限；被“兼容应用管控中心”限制了敏感权限 | 系统设置 → 应用 → 卓易通 → 权限 → 麦克风 设为允许；再到 设置 → 隐私和安全 → 高级 → 兼容应用管控中心，对本应用解除管控或放开麦克风 |
| 读数噪声大、底噪偏高或与预期差很多 | 兼容层音频链路可能不是 `UNPROCESSED`，或做了重采样 / AGC / 降噪；顶部状态会显示实际使用的录制流 | 用“更多 → 校准与显示单位”做 1 kHz 单点校准修正绝对读数；相对频谱形态仍可参考；有条件时与其他安卓机交叉对比 |
| 切到后台或锁屏后停止刷新 | 卓易通容器后台策略更严；本应用本身也在切后台时自动暂停测量 | 保持屏幕常亮、应用留在前台测量；到 设置 → 应用 → 应用管理 → 卓易通 → 耗电管理 允许后台活动 |
| 导出 CSV / JSON 时文件选择器异常或保存位置受限 | 兼容容器对系统文件选择器（SAF）支持可能不完整 | 优先保存到“下载 / 文档”；若失败，先用“保存快照”留在应用内，之后导出工程 JSON 备份 |
| 提示“应用未安装 / 包解析失败” | 下载文件不完整，或手机里已有不同来源的同名旧版本 | 核对文件大小与 SHA-256；先在旧版“导出工程（.rta.json）”备份，卸载旧版后再安装新版 |
| 卸载卓易通后应用消失 | 卓易通内的应用与数据保存在容器沙箱中 | 需要使用就不要卸载卓易通；升级 / 重置前先在应用内导出备份 |
| 提示“暂不支持此应用 / 安装失败” | 当前卓易通版本未适配该包或未放行本地安装 | 核对 APK 完整性与 SHA-256；将卓易通更新到最新版重试；仍不行可在卓易通“我的 → 问题反馈”提交，或先用 HarmonyOS 4.x / 普通安卓设备 |

---

## 测试

单元测试使用 JUnit 4，纯 JVM 运行，不依赖设备：

```bash
gradle -p PocketRTA --console=plain testDebugUnitTest
```

当前共 **83 项**测试全部通过：

| 测试类 | 数量 | 覆盖内容 |
|---|---|---|
| `AverageConfigTest` | 3 | 平均默认值、范围归一化、模式 id 往返 |
| `FrameAveragerTest` | 7 | 关闭透传、指数递推与 1τ 响应、线性窗口与预热、窗口 / 模式切换重置、帧数钳制 |
| `DspTest` | 10 | FFT 与朴素 DFT 对照、频带定义、1 kHz 校准、1/24 长 FFT、静音底噪、Speed Tradeoff、白噪总级、峰值保持与瀑布分离、指数 / 线性平均的阶跃响应 |
| `AxisTicksTest` | 7 | 默认对数粗网格、标签序列、缩放加密、线性刻度、空 / 倒置范围 |
| `PlotSettingsTest` | 6 | 轴配置默认值与校验、频率映射往返、Speed Tradeoff 的 FFT 映射 |
| `ReferenceCurvesTest` | 10 | 参考曲线形态、1 kHz 归一化、偏移钳制与分组 |
| `ChartGesturesTest` | 14 | 轴带缩放判定、双击区域限制、平移 |
| `RtaViewportTest` | 16 | 缩放 / 平移 / 钳制、对数与线性映射、PinchTracker |
| `WaterfallMathTest` | 10 | 分片数与排序、时间窗、功率域平滑、重采样、配色亮度 / 色相与归一化 |

---

## 版本与发布

### v1.0（当前）
- 频率轴默认 20 Hz – 20 kHz，TrueRTA 风格 100 / 1k / 10k 粗网格与对数细分；支持对数 / 线性切换。
- 新增“显示与测量设置”面板：频率与幅度上下限、频率轴尺度、测量平均、峰值保持、Speed Tradeoff、瀑布时间窗与瀑布平滑。
- 新增 **测量平均**：关闭 / 指数（35 ms – 5 s）/ 线性（1 / 2 / 4 / 8 s 时间窗），默认指数 1 s。
- 新增 **峰值保持**（默认关闭，独立于平均，不影响瀑布历史）。
- 瀑布图改为 REW 风格伪 3D，最新时间在最前缘；默认 10 秒时间窗，可调 5–120 秒；高对比配色与低电平拉伸。
- 默认平滑由 125 ms 调整为 1 s（仅影响新安装；已有设置保留）。
- 修复横屏下对话框底部按钮被挤出屏幕的问题。
- 版本号更新为 1.0（versionCode 2）。
- 正式发行包输出到 `release/`，下载二维码见 [扫码下载（百度网盘）](#扫码下载百度网盘)；补齐柱状视图、参考曲线、专注模式、校准对话框的真实设备截图。
- 发布说明与校验值见 [release/RELEASE_NOTES-1.0.md](release/RELEASE_NOTES-1.0.md)。

### v0.1.0
- 原型版本：实时 RTA、曲线 / 柱状 / 瀑布视图、参考曲线与快照、校准、JSON / CSV 导入导出。

---

## 已知限制与使用说明

- **估算 SPL 不是校准声级计**：仅单点（94 dB SPL、1 kHz）偏移，不含麦克风频响修正；未校准时只有 dBFS，用于相对比较。
- **FFT 法倍频程与滤波法不同**：本应用对 FFT 频点功率积分得到带电平，未实现 IEC 61260 时域滤波倍频程，低频窄带（尤其 1/24 在 80 Hz 以下）频点很少，读数方差较大，适合作为工程参考而非认证测量。
- **Speed Tradeoff 80 Hz 档**最快，但 32768 点窗在低频段分辨率有限，窄带 1/24 时低频精度下降明显。
- **1/24 倍频程点数最多**（241 个频带），曲线看起来更“毛刺”；需要接近 TrueRTA 的平顺观感时可选择 1/3 倍频程并配合 1 s 指数或 2 s 线性平均。
- **峰值保持会抬高读数**：它显示的是历史最大值，不代表当前电平；需要真实读数时请关闭。
- 需要麦克风权限并保持应用在前台测量（切后台会自动暂停，返回后恢复）；系统回收、通话抢占或拔插设备可能中断采集。
- 自动录制流按“UNPROCESSED → DEFAULT → MIC”尝试，不会自动选择 VOICE_RECOGNITION；手动选择带处理风险的流时请自行判断结果是否可用。
- 最多支持 2 声道（单声道或立体声）；蓝牙输入可能带系统处理与延迟，不适合精确测量。
- 车载风格参考曲线为社区常见走向示意，非厂商官方目标曲线。
- **鸿蒙兼容**：HarmonyOS 5 及以上需通过卓易通等兼容容器运行，未在真机验证；兼容层可能影响录制流选择、后台保活与文件导出（详见 [下载与安装（安卓与鸿蒙）](#下载与安装安卓与鸿蒙)）。

---

## 作者与联系

- 作者：Li Bin（lb0621）
- GitHub：<https://github.com/lb0621>
- 邮箱：<lb0621@qq.com>
- 项目：Pocket RTA · Android 实时声学测量

如果这个项目对你有帮助，欢迎点个 Star、提 Issue 或把使用体验发邮件告诉我；转载请注明作者与项目地址。

本项目为作者个人项目，未声明开源许可证；如需使用、分发或二次开发，请先与作者联系。
