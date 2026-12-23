<p align="center"><b>English</b> | <a href="README.zh-CN.md">简体中文</a></p>

![Pocket RTA](docs/screenshots/hero.png)

<p>
  <img alt="version" src="https://img.shields.io/badge/version-1.0-22c1e0?style=flat-square">
  <img alt="android" src="https://img.shields.io/badge/Android-8.0%2B-3ddc84?style=flat-square&logo=android&logoColor=white">
  <img alt="kotlin" src="https://img.shields.io/badge/Kotlin-native%20SDK-7f52ff?style=flat-square&logo=kotlin&logoColor=white">
  <img alt="tests" src="https://img.shields.io/badge/tests-83%20passed-2ea44f?style=flat-square">
  <img alt="apk" src="https://img.shields.io/badge/APK-750%20KB-2ea6c9?style=flat-square">
</p>

**Pocket RTA** is a real-time audio spectrum analyzer (RTA) for Android phones (package `com.pocketrta.app`), built with native Kotlin and the Android SDK (no AndroidX, no third-party runtime dependencies). It turns your phone microphone into a portable real-time spectrum / sound-pressure monitoring tool: continuous audio capture, real-time FFT and fractional-octave integration, curve, bar and pseudo-3D waterfall views, plus TrueRTA-style Speed Tradeoff, averaging modes, peak hold, reference-curve comparison and single-point dB SPL calibration.

- Current version: **1.0** (versionCode 2, released 2026-12-23)
- Minimum OS: Android 8.0 (API 26), targetSdk 34
- Package: `release/PocketRTA-1.0.apk` (767,281 bytes ≈ 750 KB; runs fully on-device with no network permission)
- Download: scan the QR code below to download `PocketRTA-1.0.apk` via Baidu Netdisk
- Quick install: `adb install -r release/PocketRTA-1.0.apk`, or copy the APK to your phone and tap to install. HarmonyOS 5+ users see [Download & Installation (Android & HarmonyOS)](#download--installation-android--harmonyos)
- Release notes (Chinese): [release/RELEASE_NOTES-1.0.md](release/RELEASE_NOTES-1.0.md)
- GitHub repository: <https://github.com/lb0621/PocketRTA> · Releases: [v1.0](https://github.com/lb0621/PocketRTA/releases/tag/v1.0)

<p align="center">
  <img src="docs/qrcode.png" width="190" alt="Scan to download PocketRTA-1.0.apk (Baidu Netdisk)"><br>
  <sub><b>Scan to download (Baidu Netdisk)</b> · Scan with your phone to open the share page and download PocketRTA-1.0.apk</sub>
</p>

## Table of Contents

- [Screenshots](#screenshots)
- [Quick Start (3 Steps)](#quick-start-3-steps)
- [Features](#features)
- [How It Works](#how-it-works)
- [Project Structure](#project-structure)
- [Build & Run](#build--run)
- [Download & Installation (Android & HarmonyOS)](#download--installation-android--harmonyos)
- [Tests](#tests)
- [Version & Releases](#version--releases)
- [Release Notes (v1.0)](release/RELEASE_NOTES-1.0.md)
- [Known Limitations & Usage Notes](#known-limitations--usage-notes)
- [Author & Contact](#author--contact)

---

## Screenshots

<table>
  <tr>
    <td align="center" width="33%"><img src="docs/screenshots/01-curve.png" width="250" alt="Live curve"><br><sub><b>Live Curve</b> · 1/24 octave · 20 Hz–20 kHz · dB SPL (est.)</sub></td>
    <td align="center" width="33%"><img src="docs/screenshots/02-waterfall.png" width="250" alt="Pseudo-3D waterfall"><br><sub><b>Pseudo-3D Waterfall</b> · last 10 s · front edge = newest (now)</sub></td>
    <td align="center" width="33%"><img src="docs/screenshots/06-bars.png" width="250" alt="Live bars"><br><sub><b>Bar View</b> · 1/24 octave · 20 Hz–20 kHz</sub></td>
  </tr>
  <tr>
    <td align="center"><img src="docs/screenshots/08-curve-ref.png" width="250" alt="Reference curve overlay"><br><sub><b>Reference Curve Overlay</b> · pink-noise reference (horizontal) + live curve</sub></td>
    <td align="center"><img src="docs/screenshots/09-focus.png" width="250" alt="Focus mode"><br><sub><b>Focus Mode</b> · double-tap chart for full screen; keeps Pause / Snapshot / Exit</sub></td>
    <td align="center"><img src="docs/screenshots/02b-waterfall-live.png" width="250" alt="Live pseudo-3D waterfall"><br><sub><b>Waterfall During Measurement</b> · bright blue → cyan → green → yellow → red high-contrast palette</sub></td>
  </tr>
  <tr>
    <td align="center"><img src="docs/screenshots/07-ref-dialog.png" width="250" alt="Reference curves picker"><br><sub><b>Reference Curve Picker</b> · pink / white noise / Harman / Cinema X / car-audio styles</sub></td>
    <td align="center"><img src="docs/screenshots/10-calibration.png" width="250" alt="Calibration and display units"><br><sub><b>Calibration &amp; Display Units</b> · dBFS or estimated dB SPL (94 dB SPL single-point calibration)</sub></td>
    <td align="center"><img src="docs/screenshots/04-settings-average.png" width="250" alt="Averaging and peak hold settings"><br><sub><b>Averaging &amp; Peak Hold</b> · Exponential / Linear / Off + Speed Tradeoff</sub></td>
  </tr>
  <tr>
    <td align="center"><img src="docs/screenshots/03-settings-display.png" width="250" alt="Display and measurement settings"><br><sub><b>Display &amp; Measurement Settings</b> · frequency-axis scale, frequency and magnitude ranges</sub></td>
    <td align="center" colspan="2" valign="middle"><sub>Real-device screenshots (HBN-AL00 · 48 kHz · 1/24 octave · taken from the v1.0 release)<br>All images are actual running-app screens; no interface compositing or retouching.</sub></td>
  </tr>
</table>

<p align="center">
  <img src="docs/screenshots/05-settings-waterfall-landscape.png" width="640" alt="Landscape settings panel: waterfall time window and smoothing"><br>
  <sub>Settings panel in landscape: Speed Tradeoff description, waterfall time window (5–120 s, 5 s steps) and waterfall smoothing levels</sub>
</p>

---

## Quick Start (3 Steps)

| Step | What to do | Tips |
|---|---|---|
| 1 | Scan the QR code to download and install `PocketRTA-1.0.apk` | Allow "Install unknown apps" on first install; HarmonyOS 5+ requires Zhuoyitong — see below |
| 2 | Tap "Start Measuring" at the bottom and allow microphone permission | The top status bar shows the actual input device, audio source, channels and sample rate |
| 3 | Switch views and adjust settings as needed | For a steadier curve: 1/3 octave + 1 s smoothing (or 2 s linear averaging); to compare target curves: "Reference Curves" at bottom-left; calibration: More → Calibration & Display Units |

---

## Features

### Capture & Input
- Real-time capture via `AudioRecord`; selects the audio source in the order "UNPROCESSED → DEFAULT → MIC when supported", preferring unprocessed, fixed-gain paths.
- Automatically disables the system's AEC (echo cancellation), AGC (automatic gain control) and NS (noise suppression) effects so the spectrum is not altered by processing.
- Selectable input device, audio source, mono / stereo, display channel (1/2) and left/right channel swap.
- The status area shows the actual device, audio source, channel count, sample rate and encoding in use.

### Spectrum Analysis
- Octave resolutions: 1/1, 1/3, 1/6, 1/12, 1/24; bands follow IEC 61260 nominal center frequencies (20 Hz – 20 kHz).
- Real-time FFT (Hann window, 87.5% overlap, one-sided power spectrum); each band integrates FFT bin power to obtain band total level.
- **Speed Tradeoff** (inspired by TrueRTA): trades off update speed against frequency/time resolution.
  - Auto (per octave): 32768 points for 1/1–1/3, 65536 for 1/6–1/12, 131072 for 1/24;
  - 20 Hz (fine / slow): fixed 131072 points, ~0.34 s/frame at 48 kHz;
  - 40 Hz (balanced): fixed 65536 points, ~0.17 s/frame;
  - 80 Hz (fast): fixed 32768 points, ~0.085 s/frame.
- **Measurement Averaging** (inspired by TrueRTA Average, all computed in the power domain):
  - Exponential averaging: time constants 35 ms (Impulse) / 125 ms (Fast) / 500 ms / 1 s (Slow, default) / 3 s / 5 s;
  - Linear averaging: equal-weight average of all frames in the most recent 1 / 2 / 4 / 8 seconds (frame count derived from window length and frame interval);
  - Off: show raw per-frame values.
- **Peak Hold**: independent toggle, off by default; when enabled, each band and the overall level keep the maximum averaged reading of the current measurement — readings only rise, never fall.
- Top "Smoothing" shortcut button: cycles the time constant in exponential mode; tapping it in other averaging modes opens "Display & Measurement Settings".

### Display & Axes
- Three views: **Curve**, **Bars**, **Waterfall (pseudo-3D)**.
- Frequency axis defaults to 20 Hz – 20 kHz; switchable between **log** (equal octave spacing) and **linear** (equal Hz spacing), synchronized across the main chart and waterfall.
- Log axis follows TrueRTA's coarse grid: 100 Hz / 1 kHz / 10 kHz are bold and highlighted; intermediate subdivisions follow 1–2–5 log ticks (automatically densified when zoomed in); linear axis uses neat 1 / 2 / 2.5 / 5 steps.
- Set exact frequency and magnitude limits, avoiding the imprecision of pinch gestures.
- Axis gestures: pinch on the bottom frequency-axis strip zooms frequency only; pinch on the left dB-axis strip zooms magnitude only; two-finger drag in the plot area pans; tap to show a crosshair and readings.
- **Focus Mode**: double-tap the plot or waterfall area to enter; hides the status bar, top bar, bottom bar and reference-curve strip, leaving only floating "Start/Pause, Save Snapshot, Exit"; double-tap again to exit.
- Top bar and buttons adapt to landscape / portrait orientation.

### Waterfall (Pseudo-3D)
- REW-style pseudo-3D surface: a parallelogram grid base where each time slice has a gradient fill and a ridge line, with **both height and color representing level**.
- The front edge nearest the screen is the **newest (now)**; older slices recede toward the upper right; time-axis labels read "Now / 2.5s ago / …".
- Shows the most recent **10 seconds** by default, adjustable from 5–120 seconds in settings; up to 56 time slices, 64 frequency samples per slice.
- Waterfall smoothing levels: Off / Light (3 sections) / Medium (5 sections, default) / Heavy (7 sections), using a symmetric moving average in the power domain.
- High-contrast palette: bright blue → blue → sky blue → cyan → green → yellow-green → yellow → orange → red; color normalization stretches with `norm^0.72`, so low-level data still separates on a dark background; older slices are slightly dimmed.

### Reference Curves & Snapshots
- 7 built-in reference curves (all relative shapes normalized to 0 dB at 1 kHz):
  - Noise distributions: pink noise distribution, white noise distribution;
  - Room / cinema: Harman-style room curve, Cinema X curve;
  - Car-audio styles (illustrations of common community trends, not official manufacturer curves): Burmester-style, Bowers & Wilkins-style, BOSE-style.
- Each reference curve can be shown / hidden individually; optional "auto-align live curve at 1 kHz"; you can also press and drag up or down in the curve area to adjust its vertical position.
- Freeze and save up to **24** reference snapshots; tap a label to show / hide, long-press to rename or delete.
- A snapshot stores the band dBFS levels and setting metadata at save time (octave, smoothing time, sample rate, device/channel) and does not change when reference curves are dragged.

### Calibration & Units
- Uncalibrated: displays **dBFS** (full-scale sine = 0 dBFS).
- Estimated SPL: a single-point calibration at 94 dB SPL, 1 kHz yields an offset; displays **dB SPL (est.)**.
- Calibration profiles are isolated per signal-chain key: "device + audio source + actual channel count + sample rate + channel swap + display channel".

### Data Import & Export
- Export / import project files (`.rta.json`): saves all snapshots, calibration profiles and display units; importing replaces the current snapshots and calibration profiles.
- Export CSV (`.csv`, UTF-8 with BOM, opens directly in Excel): two columns per curve, `Frequency_Hz` and `Level_dBFS`, with multiple curves side by side.
- The app's private storage automatically keeps the current snapshot, calibration profiles, display settings and reference-curve state.

---

## How It Works

### 1. Capture and Analysis Pipeline

```
AudioRecord (prefers UNPROCESSED, disables AEC/AGC/NS)
  └─ one FIFO queue per channel + dedicated analysis thread
       └─ RtaCore
            ├─ ring buffer collects the latest FFT-length samples (Hann window)
            ├─ real FFT (radix-2, in-place) → one-sided power spectrum
            ├─ integrate bin power across octave bands → band power + 20 Hz–20 kHz overall power
            ├─ power-domain time averaging (Off / Exponential / Linear)
            ├─ optional peak hold (historical max per band / overall)
            ├─ append to waterfall history (averaged result, without peak hold)
            └─ convert to dBFS and emit BandFrame → main thread refreshes curve / readings / waterfall
```

- Audio samples are read via `AudioRecord` (float preferred, otherwise 16-bit PCM), split by channel, and handed to the analysis thread.
- The analysis thread uses `THREAD_PRIORITY_AUDIO` to reduce dropped frames caused by scheduler interruptions.
- UI frame callbacks are posted to the main thread; measurement pauses automatically in the background and resumes on return.

### 2. FFT and Band Integration

- Window: Hann window `w[n] = 0.5 − 0.5·cos(2πn/N)`; window energy `Σw²` is included in normalization so a full-scale sine reads about 0 dBFS in its band.
- Frame length and hop: `hop = FFT length / 8`, giving 87.5% overlap between adjacent frames and balancing update speed against frequency resolution.

| Octave | Auto FFT length | Frame interval (48 kHz) | Notes |
|---|---|---|---|
| 1/1, 1/3 | 32768 (0.68 s window) | 85.3 ms | Auto default |
| 1/6, 1/12 | 65536 (1.37 s window) | 170.7 ms | Auto default |
| 1/24 | 131072 (2.73 s window) | 341.3 ms | Auto default |
| Any | 131072 (Speed 20 Hz) | 341.3 ms | Finest low-frequency detail, slowest |
| Any | 65536 (Speed 40 Hz) | 170.7 ms | Balanced |
| Any | 32768 (Speed 80 Hz) | 85.3 ms | Fastest; narrow low-frequency bands lose accuracy |

- Bands: 1/1 and 1/3 use the IEC 61260 nominal center-frequency table; 1/6, 1/12 and 1/24 are generated exactly with `1000·2^(k/n)` plus 20 Hz and 20 kHz endpoints (1 kHz is always an integer center). Band edges are the geometric mean of adjacent center frequencies.
- Band energy: sum of one-sided power for all FFT bins inside `[lower, upper]` (prefix sums make this O(1) per band).
- Overall: sum of power for all bins within 20 Hz – 20 kHz (and below the 0.499× sample rate Nyquist limit).

### 3. dBFS Definition

The one-sided power spectrum is normalized so that "full-scale sine = 0 dBFS": power `P` (linear relative value) converts as

```
dBFS = 10 · log10(2 · P)
```

Silence or zero power is clamped to the −150 dBFS floor. Calibration offset, chart vertical axis and waterfall colors all add the display offset on top of this dBFS value.

### 4. Time Averaging (Average) and Peak Hold

All averaging is performed in the **linear power domain** (average power before converting to dB, avoiding bias from averaging in dB), separately per band and for the overall level. Let the raw power of the current frame be `x[n]` and the frame interval be `Δt = hop / sample rate`:

- **Off**: display `x[n]` directly — fastest response, largest frame-to-frame jitter.
- **Exponential averaging** (similar to sound-level-meter Fast / Slow and TrueRTA's exponential averaging):

  ```
  s[n] = a · x[n] + (1 − a) · s[n−1],  a = 1 − exp(−Δt / τ)
  ```

  `τ` is the time constant (35 ms / 125 ms / 500 ms / 1 s / 3 s / 5 s). The first frame takes the raw power; afterwards transients decay exponentially with `τ` — a larger `τ` gives a steadier curve and slower tracking. Because `Δt` varies with octave and Speed Tradeoff, the same `τ` gives different smoothing under different settings (e.g. with 1/24 + Auto, `Δt = 0.34 s`: 125 ms gives `a ≈ 0.94`, barely smoothing; 1 s gives `a ≈ 0.29`, roughly 6 frames of equivalent smoothing).
- **Linear averaging**:

  ```
  s[n] = (1 / N) · Σ x[k],  k = n−N+1 … n,  N = round(window / Δt)
  ```

  `N` is derived automatically from the current frame interval (capped at 256 frames); before the window fills, available frames are averaged. It suppresses random noise more strongly, but its step response is "plateau + fall after sliding out of the window", lagging more than exponential averaging. Changing the time window resets the buffer.
- **Peak Hold**: independent of averaging mode, off by default. When enabled, takes the historical maximum of averaged power per band:

  ```
  peak[n] = max(peak[n−1], s_avg[n])
  ```

  Curves and readouts show `peak`, so they only rise and no longer represent the current true level; it resets when restarting measurement, changing octave / Speed Tradeoff, turning Peak Hold off, or changing averaging mode / time window. **The waterfall always records the averaged result before peak hold**, preventing history from being polluted by "rise-only" values.

### 5. Estimated dB SPL and Calibration

- A calibration profile records "the dBFS reading of this chain at 94 dB SPL, 1 kHz", e.g. −37 dBFS → offset +131.0 dB.
- `SPL = dBFS + offset`, valid only for the same device, audio source, channels, sample rate and swap settings; changing the chain automatically switches to the corresponding profile.
- This is a **single-point estimate**: it does not include microphone frequency-response correction and is not equivalent to a calibrated sound level meter. Results are distorted when the system forces AGC / noise suppression / beamforming or when device-specific audio effects are active.

### 6. Octave-Band Level vs. Power Spectral Density (PSD)

The chart shows the **total band level** of each fractional-octave band, not power spectral density per Hz:

```
PSD ≈ band level − 10·log10(bandwidth Hz)
```

For example, a 1/3-octave band at 1 kHz has ~231 Hz bandwidth, so 0 dBFS band level ≈ −23.6 dBFS/Hz. For pink noise, power per Hz ∝ 1/f (−3.01 dB/octave), but octave bandwidth doubles at the same time, cancelling out — so pink noise band level is nearly flat. For white noise, power per Hz is constant, band power ∝ bandwidth ∝ f, so band level rises +3.01 dB per octave. Quiet-room noise floors often appear "high at low frequencies, low at high frequencies" due to HVAC, traffic, structural vibration, 50 Hz mains hum and microphone low-frequency self-noise; differing from the flat pink-noise line is normal.

### 7. Frequency-Axis Mapping and Ticks

- Normalized coordinate `u ∈ [0, 1]` covers 20 Hz – 20 kHz:
  - Log: `u = ln(f / 20) / ln(1000)`;
  - Linear: `u = (f − 20) / 19980`.
- Display range `[freqMin, freqMax]` maps to the plot width; zoom / pan are computed in normalized space, up to 16× zoom, never exceeding the configured display range.
- Ticks are generated dynamically by `AxisTicks.frequencyTicks()` for the visible range: on the log axis, the step size is chosen by the number of decades spanned (1/10-decade steps 1..9, 0.5, 0.25, 0.10, 0.05, etc.); 100 Hz / 1 kHz / 10 kHz are major ticks whose labels are always kept; the linear axis uses the 1 / 2 / 2.5 / 5 sequence, and labels are dropped automatically according to minimum screen spacing to avoid overlap.

### 8. Waterfall Rendering

- History buffer: `WaterfallBuffer` keeps the latest 120 seconds of frames (timestamp + per-band dBFS), ready to slice for any time window.
- Slicing and smoothing (`WaterfallMath.buildSlices`):
  1. Take rows within the time window and split them evenly by time into at most 56 groups (each group is first averaged in the power domain; timestamp is taken from the group end);
  2. Apply a symmetric power-domain moving average across neighboring groups according to the "Waterfall smoothing" setting (1 / 3 / 5 / 7 sections);
  3. Compute `ageFrac = (newest time − slice time) / time window`, and output ordered oldest → newest (painter's algorithm: draw back to front).
- Resampling (`WaterfallMath.resample`): linearly interpolate band levels onto 64 equally spaced screen columns under the current frequency scale (log or linear), keeping grid spacing uniform in both modes.
- Height and color: normalize level to 0..1 within the configured magnitude range (`normLevel`) and map directly to height; for color, first apply a `t^0.72` stretch, then look up a 256-entry palette (bright blue → cyan → green → yellow → orange → red). Older slices are dimmed (up to 30%) with slightly darker ridge lines (10%); the newest front ridge is thicker and brighter.
- Pseudo-3D geometry: parallelogram base, frequency axis at the front edge, time axis receding toward the upper right (labeled "Now / 2.5s ago …"), dB axis on the left; slices are drawn back to front with gradient fill and ridge lines for natural occlusion.

### 9. Reference Curves

- Each curve is defined as a "dB shape relative to 1 kHz" and sampled at the current octave's center frequencies; rendering supports:
  - 1 kHz auto-align: makes the curve coincide with the live measurement at 1 kHz;
  - Manual vertical drag: swipe up / down in the curve area to change the vertical offset (turns auto-align off automatically).
- Pink / white noise are theoretical distributions, Harman / X curves are target curves, and the three car-audio curves are illustrations of common community trends — none are quiet-room noise-floor models.

### 10. Gestures and Viewport

- `RtaViewport` manages frequency / magnitude zoom and pan; `ChartGestures` decides the zoom target from where the touch starts (bottom frequency strip / left dB strip). Pinch is ignored inside the plot area, which only allows double-tap to enter Focus Mode and two-finger panning.
- Tapping the plot area shows a crosshair; readings use the crosshair frequency, its band and magnitude.

---

## Project Structure

```
PocketRTA/
├─ README.md                         # English README (default)
├─ README.zh-CN.md                   # Chinese README
├─ .gitignore                        # ignores build dirs, etc.
├─ docs/
│  ├─ qrcode.png                     # Baidu Netdisk download QR code
│  └─ screenshots/                   # real-device screenshots and hero image used in this doc
├─ release/
│  ├─ PocketRTA-1.0.apk              # 1.0 release APK (sha256 0b256f8e…19b4)
│  └─ RELEASE_NOTES-1.0.md           # 1.0 release notes
├─ dist/
│  └─ PocketRTA-1.0-debug.apk        # 1.0 debug build
├─ app/
│  ├─ build.gradle.kts               # version 1.0 (versionCode 2)
│  └─ src/
│     ├─ main/
│     │  ├─ AndroidManifest.xml
│     │  ├─ res/                     # icons, themes
│     │  └─ java/com/pocketrta/app/
│     │     ├─ MainActivity.kt       # UI, settings dialogs, file import/export, reference-curve state
│     │     ├─ audio/
│     │     │  ├─ AudioEngine.kt     # AudioRecord capture, device/source selection, analysis thread
│     │     │  └─ AudioDevices.kt    # input device enumeration and names
│     │     ├─ data/
│     │     │  ├─ Models.kt          # Trace / CalibrationProfile / SessionData
│     │     │  ├─ PlotSettings.kt    # FreqScale / SpeedTradeoff / AxisConfig / frequency mapping
│     │     │  ├─ AverageConfig.kt   # averaging mode, time constant, peak-hold config
│     │     │  ├─ AxisTicks.kt       # frequency-axis tick generation
│     │     │  ├─ ReferenceCurves.kt # 7 reference curves and 1 kHz alignment math
│     │     │  └─ ProjectStore.kt    # JSON / CSV serialization and local session storage
│     │     ├─ dsp/
│     │     │  ├─ Fft.kt             # radix-2 in-place FFT
│     │     │  ├─ OctaveBands.kt     # IEC 61260 fractional-octave bands
│     │     │  ├─ FrameAverager.kt   # power-domain exponential / linear averaging
│     │     │  ├─ RtaCore.kt         # mono analysis core (FFT→bands→averaging→peak hold→waterfall)
│     │     │  └─ WaterfallBuffer.kt # waterfall history buffer
│     │     └─ ui/
│     │        ├─ UiKit.kt           # colors, fonts, rounded backgrounds, dialog and widget helpers
│     │        ├─ RtaViewport.kt     # coordinate zoom / pan / mapping
│     │        ├─ ChartGestures.kt   # gesture region detection
│     │        ├─ RtaChartView.kt    # curve / bar chart drawing
│     │        ├─ WaterfallMath.kt   # waterfall slicing, smoothing, resampling and palette
│     │        └─ WaterfallView.kt   # pseudo-3D waterfall drawing
│     └─ test/java/com/pocketrta/app/
│        ├─ data/AverageConfigTest.kt, AxisTicksTest.kt, PlotSettingsTest.kt, ReferenceCurvesTest.kt
│        ├─ dsp/DspTest.kt, FrameAveragerTest.kt
│        └─ ui/ChartGesturesTest.kt, RtaViewportTest.kt, WaterfallMathTest.kt
└─ build.gradle.kts / settings.gradle.kts / gradle.properties
```

---

## Build & Run

Requirements:
- JDK 17
- Android SDK (compileSdk 35, build-tools 35)
- Gradle 8.10.2 (or a compatible version)

Example (adjust paths for your machine):

```bash
export JAVA_HOME="C:/path/to/jdk-17"
export GRADLE_USER_HOME="C:/path/to/gradle-home"
export ANDROID_HOME="C:/Users/<user>/AppData/Local/Android/Sdk"

# Unit tests + debug / release builds
gradle -p PocketRTA --console=plain testDebugUnitTest assembleDebug assembleRelease
```

Outputs:
- debug: `app/build/outputs/apk/debug/app-debug.apk`
- release: `app/build/outputs/apk/release/app-release.apk`

`assembleRelease` uses the local signing configuration to build the release package; if none is configured, it outputs an unsigned APK (`app-release-unsigned.apk`). Debug builds are intended for development and debugging.

Install and launch:

```bash
adb install -r release/PocketRTA-1.0.apk
adb shell am start -n com.pocketrta.app/.MainActivity
```

Tap "Start Measuring" for the first time to grant microphone permission.

---

## Download & Installation (Android & HarmonyOS)

### Scan to Download (Baidu Netdisk)

<p align="center">
  <img src="docs/qrcode.png" width="260" alt="Scan to download PocketRTA-1.0.apk (Baidu Netdisk)"><br>
  <sub>Scan with your phone (camera / WeChat / browser) to open the Baidu Netdisk share page and download <code>PocketRTA-1.0.apk</code></sub>
</p>

- Scan the code, open the Baidu Netdisk share page, then download `PocketRTA-1.0.apk` and tap to install;
- If WeChat cannot download directly: tap "··· → Open in browser" at the top right, or save it in the Baidu Netdisk app and download from "My Files";
- If you receive `PocketRTA-1.0.apk.1` forwarded by a chat app: open "Files → Recent" (or `Download/WeiXin`) → long-press to rename → remove the trailing `.1` so it becomes `PocketRTA-1.0.apk` → tap to install;
- File details (verify on a PC with PowerShell `Get-FileHash .\PocketRTA-1.0.apk -Algorithm SHA256` after downloading):

```text
PocketRTA-1.0.apk
Size:    767,281 bytes (~750 KB)
SHA-256: 0b256f8e549a45a7e22d28718b429d9d69c95ceba625772b8c6ef86891b819b4
```

### Installing on HarmonyOS Phones

First check the OS version: **Settings → About phone → Version**.

**Case A: HarmonyOS 4.x and below (still supports Android APKs)**

1. Scan the QR code above or download `PocketRTA-1.0.apk` in the Baidu Netdisk app, then tap to install;
2. If "Pure Mode / External source app" appears, allow installation from that source as prompted; if blocked, go to Settings → System & updates → Pure Mode, temporarily turn off "Enhanced protection" and retry;
3. You can re-enable Pure Mode after installation; installed apps are unaffected.

**Case B: HarmonyOS 5 / NEXT (no longer runs APKs natively)**

1. Open Huawei AppGallery, search for and install **Zhuoyitong** (the official Android compatibility container); on first launch, download the Android runtime as prompted;
2. Save `PocketRTA-1.0.apk` to local storage on the phone (e.g. "Files → Download");
3. Open Zhuoyitong and choose the APK via its "Local install / File" entry; alternatively tap the APK in the system file manager and select **Zhuoyitong** under "Open with";
4. If tapping Install does nothing: go to Settings → Privacy & security → Install unknown apps and allow Zhuoyitong (and the "AppSearch" component); also make sure you have exited PrivateSpace / "Enhanced Guard mode" (Zhuoyitong's official notes say these may prevent use or limit functionality);
5. Grant microphone permission on first launch; if no prompt appears, go to System Settings → Apps → Zhuoyitong → Permissions → Microphone and allow it manually.

> Note: Huawei's official documentation states that whether an installer downloaded from the internet is supported "is subject to Zhuoyitong's actual support". Pocket RTA relies only on the standard Android SDK, requests a single permission `RECORD_AUDIO`, uses no Google services and ships no native `.so` libraries, so compatibility risk is low; however, **the author has not tested on a real HarmonyOS 5+ device**, and the issues below reflect common compatibility-layer limitations for troubleshooting.

### Troubleshooting in Zhuoyitong

| Symptom | Possible cause | What to do |
|---|---|---|
| No sound, curve stuck at −150 dBFS | Zhuoyitong or the app did not get microphone permission; sensitive permissions restricted by "Compatible App Control Center" | System Settings → Apps → Zhuoyitong → Permissions → Microphone → Allow; then Settings → Privacy & security → Advanced → Compatible App Control Center, lift restrictions / allow microphone for this app |
| Noisy readings, elevated noise floor or large deviation from expectations | Compatibility-layer audio path may not be `UNPROCESSED`, or may resample / apply AGC / noise suppression; the top status shows the actual audio source in use | Use "More → Calibration & Display Units" to perform a 1 kHz single-point calibration to correct absolute readings; relative spectrum shape is still usable; cross-check with another Android phone when possible |
| Stops refreshing after backgrounding or screen lock | Zhuoyitong container has a stricter background policy; the app itself also pauses measurement in the background | Keep the screen on and the app in the foreground; in Settings → Apps → App management → Zhuoyitong → Power consumption management, allow background activity |
| File picker misbehaves or save location is restricted when exporting CSV / JSON | Compatibility container may have incomplete SAF (Storage Access Framework) support | Prefer saving to "Download / Documents"; if that fails, use "Save Snapshot" in-app first, then export the project JSON later |
| "App not installed / package parse error" | Incomplete download, or an older same-name app from another source is installed | Verify file size and SHA-256; back up first with "Export project (.rta.json)" in the old version, uninstall it, then install the new version |
| App disappears after uninstalling Zhuoyitong | Apps and data inside Zhuoyitong live in the container sandbox | Do not uninstall Zhuoyitong if you need the app; export a backup in-app before upgrades / resets |
| "This app is not supported / Installation failed" | Current Zhuoyitong version does not support the package or does not allow local install | Verify APK integrity and SHA-256; update Zhuoyitong to the latest version and retry; if it still fails, submit feedback via Zhuoyitong "Me → Feedback", or use a HarmonyOS 4.x / regular Android device |

---

## Tests

Unit tests use JUnit 4 and run on a plain JVM without a device:

```bash
gradle -p PocketRTA --console=plain testDebugUnitTest
```

Currently **83 tests**, all passing:

| Test class | Count | Coverage |
|---|---|---|
| `AverageConfigTest` | 3 | averaging defaults, range normalization, mode id round-trip |
| `FrameAveragerTest` | 7 | off passthrough, exponential recursion and 1τ response, linear window and warm-up, reset on window / mode change, frame-count clamp |
| `DspTest` | 10 | FFT vs. naive DFT, band definitions, 1 kHz calibration, 1/24 long FFT, silence floor, Speed Tradeoff, white-noise overall level, peak hold vs. waterfall separation, step responses of exponential / linear averaging |
| `AxisTicksTest` | 7 | default log coarse grid, label sequence, zoom densification, linear ticks, empty / inverted ranges |
| `PlotSettingsTest` | 6 | axis config defaults and validation, frequency mapping round-trip, Speed Tradeoff FFT mapping |
| `ReferenceCurvesTest` | 10 | reference curve shapes, 1 kHz normalization, offset clamp and grouping |
| `ChartGesturesTest` | 14 | axis-strip zoom detection, double-tap region restriction, panning |
| `RtaViewportTest` | 16 | zoom / pan / clamping, log and linear mapping, PinchTracker |
| `WaterfallMathTest` | 10 | slice count and ordering, time window, power-domain smoothing, resampling, palette luminance / hue and normalization |

---

## Version & Releases

### v1.0 (Current)
- Default frequency axis 20 Hz – 20 kHz, TrueRTA-style 100 / 1k / 10k coarse grid with log subdivisions; log / linear switching.
- New "Display & Measurement Settings" panel: frequency and magnitude limits, frequency scale, measurement averaging, peak hold, Speed Tradeoff, waterfall time window and waterfall smoothing.
- New **Measurement Averaging**: Off / Exponential (35 ms – 5 s) / Linear (1 / 2 / 4 / 8 s windows), default exponential 1 s.
- New **Peak Hold** (off by default, independent of averaging, does not affect waterfall history).
- Waterfall redone as REW-style pseudo-3D with the newest time at the front edge; default 10 s window, adjustable 5–120 s; high-contrast palette and low-level stretch.
- Default smoothing changed from 125 ms to 1 s (only affects fresh installs; existing settings are preserved).
- Fixed dialog bottom buttons being pushed off-screen in landscape.
- Version updated to 1.0 (versionCode 2).
- Release package output to `release/`; download QR code at [Scan to Download (Baidu Netdisk)](#scan-to-download-baidu-netdisk); added real-device screenshots for bars, reference curves, focus mode and the calibration dialog.
- Release notes and checksums: [release/RELEASE_NOTES-1.0.md](release/RELEASE_NOTES-1.0.md).

### v0.1.0
- Prototype: real-time RTA, curve / bars / waterfall views, reference curves and snapshots, calibration, JSON / CSV import and export.

---

## Known Limitations & Usage Notes

- **Estimated SPL is not a calibrated sound level meter**: only a single-point (94 dB SPL, 1 kHz) offset with no microphone frequency-response correction; uncalibrated readings are dBFS only and intended for relative comparison.
- **FFT-based octave analysis differs from filter-based analysis**: band levels come from integrating FFT bin power; IEC 61260 time-domain filter banks are not implemented. Low-frequency narrow bands (especially 1/24 below 80 Hz) contain very few bins and have higher variance, making this suitable for engineering reference rather than certified measurement.
- **Speed Tradeoff 80 Hz** is the fastest, but its 32768-point window has limited low-frequency resolution; accuracy drops noticeably for narrow 1/24 bands at low frequencies.
- **1/24 octave has the most bands** (241), so the curve looks "spikier"; for a smoother TrueRTA-like look, choose 1/3 octave with 1 s exponential or 2 s linear averaging.
- **Peak Hold raises readings**: it shows the historical maximum, not the current level; turn it off when you need true readings.
- Requires microphone permission and the app in the foreground (measurement pauses in the background and resumes on return); system reclamation, incoming calls or device hot-plugging may interrupt capture.
- Auto audio-source selection tries "UNPROCESSED → DEFAULT → MIC" and never auto-selects VOICE_RECOGNITION; if you manually choose a source with processing risk, judge for yourself whether the result is usable.
- Supports up to 2 channels (mono or stereo); Bluetooth input may include system processing and latency and is not suitable for precise measurement.
- Car-audio style reference curves illustrate common community trends, not official manufacturer target curves.
- **HarmonyOS compatibility**: HarmonyOS 5 and above requires a compatibility container such as Zhuoyitong; not verified on a real device. The compatibility layer may affect audio-source selection, background keep-alive and file export (see [Download & Installation (Android & HarmonyOS)](#download--installation-android--harmonyos)).

---

## Author & Contact

- Author: Li Bin (lb0621)
- GitHub: <https://github.com/lb0621>
- Email: <lb0621@qq.com>
- Project: Pocket RTA · Real-time acoustic measurement for Android

If you find this project useful, feel free to star it, open an issue, or email me your experience. Please credit the author and project URL when reposting.

This is a personal project by the author and does not declare an open-source license; please contact the author before use, redistribution, or derivative work.
