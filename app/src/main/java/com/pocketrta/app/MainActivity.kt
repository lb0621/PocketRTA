package com.pocketrta.app

import android.Manifest
import android.app.Activity
import android.app.Dialog
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.text.Editable
import android.text.InputFilter
import android.text.InputType
import android.text.TextUtils
import android.text.TextWatcher
import android.text.method.LinkMovementMethod
import android.text.util.Linkify
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.RadioButton
import android.widget.RadioGroup
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import com.pocketrta.app.audio.AudioDevices
import com.pocketrta.app.audio.AudioEngine
import com.pocketrta.app.audio.InputDeviceItem
import com.pocketrta.app.data.AverageConfig
import com.pocketrta.app.data.AverageMode
import com.pocketrta.app.data.AxisConfig
import com.pocketrta.app.data.CalibrationProfile
import com.pocketrta.app.data.FreqScale
import com.pocketrta.app.data.ProjectStore
import com.pocketrta.app.data.RefCurveMath
import com.pocketrta.app.data.RefCurveState
import com.pocketrta.app.data.RefGroup
import com.pocketrta.app.data.RefPreset
import com.pocketrta.app.data.SpeedTradeoff
import com.pocketrta.app.data.Trace
import com.pocketrta.app.data.TraceMeta
import com.pocketrta.app.dsp.BandFrame
import com.pocketrta.app.dsp.OctaveBands
import com.pocketrta.app.ui.Ink
import com.pocketrta.app.ui.PanelButton
import com.pocketrta.app.ui.RefCurveOverlay
import com.pocketrta.app.ui.RtaChartView
import com.pocketrta.app.ui.WaterfallMath
import com.pocketrta.app.ui.WaterfallView
import com.pocketrta.app.ui.checkBox
import com.pocketrta.app.ui.dp
import com.pocketrta.app.ui.dpf
import com.pocketrta.app.ui.hintText
import com.pocketrta.app.ui.inputBox
import com.pocketrta.app.ui.pillButton
import com.pocketrta.app.ui.radioButton
import com.pocketrta.app.ui.ripple
import com.pocketrta.app.ui.roundedDrawable
import com.pocketrta.app.ui.sectionLabel
import com.pocketrta.app.ui.showPanelDialog
import com.pocketrta.app.ui.textView
import com.pocketrta.app.ui.withMargins
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import kotlin.math.abs

class MainActivity : Activity() {

    companion object {
        private const val REQ_AUDIO_PERMISSION = 2001
        private const val REQ_IMPORT = 1001
        private const val REQ_EXPORT_JSON = 1002
        private const val REQ_EXPORT_CSV = 1003

        private val OCTAVES = intArrayOf(1, 3, 6, 12, 24)
        private val SMOOTH_PRESETS = intArrayOf(35, 125, 500, 1000, 3000, 5000)
        private const val WF_SPAN_MIN_S = 5
        private const val WF_SPAN_MAX_S = 120
        private const val WF_SPAN_STEP_S = 5
        private val WF_SMOOTH_CHOICES = intArrayOf(1, 3, 5, 7)

        private const val PREFS = "pocket_rta_prefs"
        private const val K_OCTAVE = "octave"
        private const val K_SMOOTH = "smoothing_ms"
        private const val K_AVG_MODE = "average_mode"
        private const val K_LINEAR_WINDOW = "average_linear_window_ms"
        private const val K_PEAK_HOLD = "peak_hold"
        private const val K_VIEW = "view_mode"
        private const val K_DEVICE = "device_key"
        private const val K_SOURCE = "source_pref"
        private const val K_STEREO = "stereo"
        private const val K_SWAP = "swap"
        private const val K_CHANNEL = "selected_channel"
        private const val K_SPL_MODE = "spl_mode"
        private const val K_CHAIN = "last_chain_key"
        private const val K_FREQ_SCALE = "axis_freq_scale"
        private const val K_FREQ_MIN = "axis_freq_min_hz"
        private const val K_FREQ_MAX = "axis_freq_max_hz"
        private const val K_DB_MIN = "axis_db_min_rel"
        private const val K_DB_MAX = "axis_db_max_rel"
        private const val K_SPEED = "speed_tradeoff"
        private const val K_WF_SPAN_S = "waterfall_span_s"
        private const val K_WF_SMOOTH = "waterfall_smooth_rows"
    }

    private lateinit var prefs: SharedPreferences
    private lateinit var engine: AudioEngine

    // Views
    private lateinit var rootLinear: LinearLayout
    private lateinit var chartColumn: LinearLayout
    private lateinit var sidePanel: LinearLayout
    private lateinit var chartContainer: FrameLayout
    private lateinit var topBar: LinearLayout
    private lateinit var topLeftCol: LinearLayout
    private lateinit var levelBlock: LinearLayout
    private lateinit var moreBtn: TextView
    private lateinit var statusTitle: TextView
    private lateinit var statusSub: TextView
    private lateinit var levelValue: TextView
    private lateinit var levelUnit: TextView
    private var landscapeUi = false
    private lateinit var traceArea: LinearLayout
    private lateinit var refBtn: TextView
    private lateinit var traceScroll: HorizontalScrollView
    private lateinit var traceRow: LinearLayout
    private lateinit var traceHint: TextView
    private lateinit var controlDeck: LinearLayout
    private lateinit var octaveBtn: TextView
    private lateinit var smoothBtn: TextView
    private lateinit var modeSeg: LinearLayout
    private lateinit var modeBtns: Array<TextView>
    private lateinit var saveBtn: TextView
    private lateinit var runBtn: TextView
    private lateinit var focusPill: LinearLayout
    private lateinit var focusRunBtn: TextView
    private lateinit var focusSaveBtn: TextView
    private lateinit var focusExitBtn: TextView
    private lateinit var chart: RtaChartView
    private lateinit var waterfall: WaterfallView

    // Measurement state
    private var measuring = false
    private var pendingStart = false
    private var resumeAfterBackground = false
    private var focused = false
    private var inputDirty = false
    private var viewMode = 0 // 0 curve, 1 bars, 2 waterfall
    private var octaveDenom = 3
    private var smoothingMs = 1000
    private var averageMode = AverageMode.EXPONENTIAL
    private var linearWindowMs = 2000
    private var peakHold = false
    // Display & analysis settings
    private var freqScale = FreqScale.LOG
    private var freqMinHz = AxisConfig.DEFAULT.freqMinHz
    private var freqMaxHz = AxisConfig.DEFAULT.freqMaxHz
    private var dbMinRel = AxisConfig.DEFAULT.dbMin
    private var dbMaxRel = AxisConfig.DEFAULT.dbMax
    private var speedTradeoff = SpeedTradeoff.AUTO
    private var wfSpanSec = 10
    private var wfSmoothRows = 5
    private var deviceKey: String? = null
    private var sourcePref = AudioDevices.AUTO
    private var stereoRequested = false
    private var swapChannels = false
    private var selectedChannel = 0

    // Calibration state
    private var splMode = false
    private var currentChainKey: String? = null
    private var currentOffsetDb: Float = Float.NaN
    private var profiles: MutableMap<String, CalibrationProfile> = mutableMapOf()

    // Data
    private var traces: MutableList<Trace> = mutableListOf()
    private var nextTraceNumber = 1
    private var engineStatus = AudioEngine.EngineStatus()
    private var latestFrames: Array<BandFrame?> = arrayOfNulls(2)
    private var dialogLevelUpdater: (() -> Unit)? = null

    // Built-in recommended reference curves
    private val refStates = LinkedHashMap<RefPreset, RefCurveState>()
    private var refDragPreset: RefPreset? = null
    private var refDragBaseOffset = 0f

    private val engineListener = object : AudioEngine.Listener {
        override fun onFrame(frame: BandFrame) {
            if (frame.channel !in latestFrames.indices) return
            latestFrames[frame.channel] = frame
            if (frame.channel == selectedChannel) {
                chart.liveFrame = frame
                if (hasVisibleRefCurves()) chart.refCurves = buildRefOverlays()
                if (viewMode == 2) waterfall.invalidate()
                refreshReadout()
            }
            dialogLevelUpdater?.invoke()
        }

        override fun onStatus(status: AudioEngine.EngineStatus) {
            engineStatus = status
            if (status.running && status.hasRoute) {
                if (selectedChannel >= status.channelCount) selectedChannel = 0
                val key = status.calibrationChainKey(selectedChannel)
                currentChainKey = key
                currentOffsetDb = profiles[key]?.let { 94f - it.refDbfsAt94 } ?: Float.NaN
                prefs.edit().putString(K_CHAIN, key).apply()
                inputDirty = false
            }
            applyVisualSettings()
            refreshTopBar()
            refreshControls()
            refreshReadout()
        }

        override fun onStopped(message: String?) {
            measuring = false
            window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            refreshTopBar()
            refreshControls()
            refreshReadout()
            if (!message.isNullOrBlank()) toast(message)
        }
    }

    // --------------------------------------------------------------------- lifecycle

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = Ink.BG
        window.navigationBarColor = Ink.BG
        loadState()
        engineStatus = AudioEngine.EngineStatus(
            hasRoute = false,
            requestedDeviceKey = deviceKey,
            requestedDeviceLabel = requestedDeviceLabel(),
            stereoRequested = stereoRequested,
            channelCount = if (stereoRequested) 2 else 1,
            swapChannels = swapChannels,
            actualSourceName = ""
        )
        buildUi()
        engine = AudioEngine(this, engineListener)
        refreshTraceStrip()
        applyVisualSettings()
        refreshTopBar()
        refreshControls()
        refreshReadout()
    }

    override fun onStart() {
        super.onStart()
        if (resumeAfterBackground) {
            resumeAfterBackground = false
            if (hasAudioPermission()) startEngine()
        }
    }

    override fun onStop() {
        if (measuring) {
            resumeAfterBackground = true
            pauseMeasurement()
        } else {
            resumeAfterBackground = false
        }
        super.onStop()
    }

    override fun onDestroy() {
        dialogLevelUpdater = null
        if (::engine.isInitialized) engine.stop()
        super.onDestroy()
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode != REQ_AUDIO_PERMISSION) return
        val granted = grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED
        if (granted) {
            if (pendingStart) {
                pendingStart = false
                startEngine()
            }
        } else {
            pendingStart = false
            toast("需要麦克风权限才能测量，请在系统设置中允许本应用录音")
            refreshControls()
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (resultCode != RESULT_OK) return
        val uri = data?.data ?: return
        when (requestCode) {
            REQ_IMPORT -> importProject(uri)
            REQ_EXPORT_JSON -> exportProject(uri)
            REQ_EXPORT_CSV -> exportCsv(uri)
        }
    }

    // --------------------------------------------------------------------- state io

    private fun loadState() {
        prefs = getSharedPreferences(PREFS, MODE_PRIVATE)
        octaveDenom = prefs.getInt(K_OCTAVE, 3).let { if (it in OCTAVES) it else 3 }
        smoothingMs = prefs.getInt(K_SMOOTH, 1000).let { if (it in SMOOTH_PRESETS) it else 1000 }
        averageMode = AverageMode.byId(prefs.getString(K_AVG_MODE, AverageMode.EXPONENTIAL.id))
        linearWindowMs = AverageConfig.normalizeLinear(prefs.getInt(K_LINEAR_WINDOW, 2000))
        peakHold = prefs.getBoolean(K_PEAK_HOLD, false)
        viewMode = prefs.getInt(K_VIEW, 0).coerceIn(0, 2)

        val savedAxis = AxisConfig(
            freqMinHz = prefs.getFloat(K_FREQ_MIN, AxisConfig.DEFAULT.freqMinHz.toFloat()).toDouble(),
            freqMaxHz = prefs.getFloat(K_FREQ_MAX, AxisConfig.DEFAULT.freqMaxHz.toFloat()).toDouble(),
            dbMin = prefs.getFloat(K_DB_MIN, AxisConfig.DEFAULT.dbMin),
            dbMax = prefs.getFloat(K_DB_MAX, AxisConfig.DEFAULT.dbMax),
            freqScale = FreqScale.byId(prefs.getString(K_FREQ_SCALE, FreqScale.LOG.id))
        )
        val axis = if (savedAxis.validationError() == null) savedAxis else AxisConfig.DEFAULT
        freqScale = axis.freqScale
        freqMinHz = axis.freqMinHz
        freqMaxHz = axis.freqMaxHz
        dbMinRel = axis.dbMin
        dbMaxRel = axis.dbMax
        speedTradeoff = SpeedTradeoff.byId(prefs.getString(K_SPEED, SpeedTradeoff.AUTO.id))
        wfSpanSec = prefs.getInt(K_WF_SPAN_S, 10)
            .coerceIn(WF_SPAN_MIN_S, WF_SPAN_MAX_S)
            .let { ((it - WF_SPAN_MIN_S + WF_SPAN_STEP_S / 2) / WF_SPAN_STEP_S) * WF_SPAN_STEP_S + WF_SPAN_MIN_S }
        wfSmoothRows = if (prefs.getInt(K_WF_SMOOTH, 5) in WF_SMOOTH_CHOICES) prefs.getInt(K_WF_SMOOTH, 5) else 5
        deviceKey = prefs.getString(K_DEVICE, "")?.takeIf { it.isNotBlank() }
        sourcePref = prefs.getString(K_SOURCE, AudioDevices.AUTO)?.let { key ->
            if (AudioDevices.SOURCE_OPTIONS.any { it.key == key }) key else AudioDevices.AUTO
        } ?: AudioDevices.AUTO
        stereoRequested = prefs.getBoolean(K_STEREO, false)
        swapChannels = prefs.getBoolean(K_SWAP, false) && stereoRequested
        selectedChannel = if (stereoRequested) prefs.getInt(K_CHANNEL, 0).coerceIn(0, 1) else 0
        splMode = prefs.getBoolean(K_SPL_MODE, false)
        currentChainKey = prefs.getString(K_CHAIN, "")?.takeIf { it.isNotBlank() }

        val session = ProjectStore.loadSession(this)
        traces = session.traces.toMutableList()
        profiles = session.calibrationProfiles.toMutableMap()
        currentOffsetDb = currentChainKey?.let { profiles[it] }?.let { 94f - it.refDbfsAt94 } ?: Float.NaN

        nextTraceNumber = 1
        while (traces.any { it.name == "曲线 $nextTraceNumber" }) nextTraceNumber++

        refStates.clear()
        for (p in RefPreset.values()) {
            val d = RefCurveState(p)
            refStates[p] = RefCurveState(
                preset = p,
                visible = prefs.getBoolean("ref_${p.id}_visible", d.visible),
                auto = prefs.getBoolean("ref_${p.id}_auto", d.auto),
                offsetDb = RefCurveMath.clampOffset(prefs.getFloat("ref_${p.id}_offset", d.offsetDb))
            )
        }
    }

    private fun saveRefPrefs() {
        val e = prefs.edit()
        for ((p, st) in refStates) {
            e.putBoolean("ref_${p.id}_visible", st.visible)
            e.putBoolean("ref_${p.id}_auto", st.auto)
            e.putFloat("ref_${p.id}_offset", st.offsetDb)
        }
        e.apply()
    }

    private fun savePrefs() {
        prefs.edit()
            .putInt(K_OCTAVE, octaveDenom)
            .putInt(K_SMOOTH, smoothingMs)
            .putString(K_AVG_MODE, averageMode.id)
            .putInt(K_LINEAR_WINDOW, linearWindowMs)
            .putBoolean(K_PEAK_HOLD, peakHold)
            .putInt(K_VIEW, viewMode)
            .putString(K_DEVICE, deviceKey ?: "")
            .putString(K_SOURCE, sourcePref)
            .putBoolean(K_STEREO, stereoRequested)
            .putBoolean(K_SWAP, swapChannels)
            .putInt(K_CHANNEL, selectedChannel)
            .putBoolean(K_SPL_MODE, splMode)
            .putString(K_CHAIN, currentChainKey ?: "")
            .putString(K_FREQ_SCALE, freqScale.id)
            .putFloat(K_FREQ_MIN, freqMinHz.toFloat())
            .putFloat(K_FREQ_MAX, freqMaxHz.toFloat())
            .putFloat(K_DB_MIN, dbMinRel)
            .putFloat(K_DB_MAX, dbMaxRel)
            .putString(K_SPEED, speedTradeoff.id)
            .putInt(K_WF_SPAN_S, wfSpanSec)
            .putInt(K_WF_SMOOTH, wfSmoothRows)
            .apply()
    }

    private fun saveSession() {
        ProjectStore.saveSession(this, traces, profiles)
    }

    // --------------------------------------------------------------------- ui build

    private fun buildUi() {
        val root = FrameLayout(this).apply { setBackgroundColor(Ink.BG) }

        // Top status bar (children are arranged by layoutTopBar for portrait / landscape)
        topBar = LinearLayout(this).apply {
            isClickable = true
            isFocusable = true
            setOnClickListener { showInputDialog() }
        }
        topLeftCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_VERTICAL
        }
        statusTitle = textView("尚未开始测量", 13.5f, Ink.TEXT, com.pocketrta.app.ui.Fonts.medium).apply {
            setSingleLine(true)
            ellipsize = TextUtils.TruncateAt.END
        }
        statusSub = textView("", 10.5f, Ink.MUTED, com.pocketrta.app.ui.Fonts.sans).apply {
            setSingleLine(true)
            ellipsize = TextUtils.TruncateAt.END
            setPadding(0, dp(3), 0, 0)
        }
        levelBlock = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(6), dp(4), dp(4), dp(4))
            background = ripple(roundedDrawable(0x00000000, 10f))
            isClickable = true
            isFocusable = true
            setOnClickListener { showCalibrationDialog() }
        }
        levelValue = textView("--.-", 21f, Ink.DIM, com.pocketrta.app.ui.Fonts.monoBold, Gravity.END or Gravity.CENTER_VERTICAL).apply {
            minWidth = dp(80)
            setSingleLine(true)
        }
        levelUnit = textView("dBFS", 9.5f, Ink.DIM, com.pocketrta.app.ui.Fonts.mono, Gravity.START or Gravity.CENTER_VERTICAL).apply {
            setSingleLine(true)
        }
        levelBlock.addView(levelValue)
        levelBlock.addView(levelUnit, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).withMargins(left = dp(3)))

        moreBtn = textView("更多", 11f, Ink.MUTED, com.pocketrta.app.ui.Fonts.medium, Gravity.CENTER).apply {
            background = ripple(roundedDrawable(0x00000000, 10f))
            isClickable = true
            isFocusable = true
            setOnClickListener { showMenuDialog() }
        }

        // Chart container
        chartContainer = FrameLayout(this)
        chart = RtaChartView(this).apply {
            onDoubleTap = { toggleFocus() }
            onRefSlideStart = { id -> startRefSlide(id) }
            onRefSlide = { id, deltaDb -> slideRef(id, deltaDb) }
            onRefSlideEnd = { id -> endRefSlide(id) }
        }
        waterfall = WaterfallView(this).apply {
            visibility = View.GONE
            onDoubleTap = { toggleFocus() }
        }
        chartContainer.addView(chart, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
        chartContainer.addView(waterfall, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))

        // Reference strip: fixed "参考曲线" entry + scrollable saved snapshots / hint
        traceArea = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(8), 0, dp(4), 0)
        }
        refBtn = textView("参考曲线", 11.5f, Ink.TEXT, com.pocketrta.app.ui.Fonts.medium, Gravity.CENTER).apply {
            background = ripple(roundedDrawable(0xFF142231.toInt(), 16f, Ink.STROKE, 1f))
            isClickable = true
            isFocusable = true
            setSingleLine(true)
            setPadding(dp(10), 0, dp(10), 0)
            setOnClickListener { showReferenceDialog() }
        }
        traceArea.addView(
            refBtn,
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, dp(30)).withMargins(right = dp(6))
        )
        val stripWrap = FrameLayout(this)
        traceScroll = HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            overScrollMode = View.OVER_SCROLL_NEVER
            visibility = View.GONE
        }
        traceRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(2), 0, dp(10), 0)
        }
        traceScroll.addView(traceRow, FrameLayout.LayoutParams(FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.MATCH_PARENT))
        traceHint = textView("保存快照后在此显示 · 点击显示/隐藏 · 长按改名或删除", 10.5f, Ink.DIM, com.pocketrta.app.ui.Fonts.sans, Gravity.CENTER_VERTICAL).apply {
            setSingleLine(true)
            ellipsize = TextUtils.TruncateAt.END
            setPadding(dp(2), 0, dp(8), 0)
        }
        stripWrap.addView(traceScroll, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
        stripWrap.addView(traceHint, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
        traceArea.addView(stripWrap, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f))

        // Control deck (rows are arranged by layoutControlDeck for portrait / landscape)
        controlDeck = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        octaveBtn = pillButton("1/3 倍频程", 0xFF121C28.toInt(), Ink.TEXT, Ink.STROKE, radiusDp = 12f, sizeSp = 12f, horizontalPaddingDp = 8, heightDp = 40).apply {
            maxLines = 1
            setOnClickListener { cycleOctave() }
        }
        smoothBtn = pillButton("平滑 125ms", 0xFF121C28.toInt(), Ink.TEXT, Ink.STROKE, radiusDp = 12f, sizeSp = 12f, horizontalPaddingDp = 8, heightDp = 40).apply {
            maxLines = 1
            setOnClickListener { cycleSmoothing() }
        }
        modeSeg = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(2), dp(2), dp(2), dp(2))
            background = roundedDrawable(Ink.PANEL, 12f, Ink.STROKE, 1f)
        }
        val modeLabels = arrayOf("曲线", "柱状", "瀑布")
        modeBtns = Array(3) { i ->
            textView(modeLabels[i], 11.5f, Ink.MUTED, com.pocketrta.app.ui.Fonts.medium, Gravity.CENTER).apply {
                isClickable = true
                isFocusable = true
                setOnClickListener { setViewMode(i) }
            }
        }
        for (b in modeBtns) modeSeg.addView(b, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f))
        saveBtn = pillButton("保存快照", 0xFF111B27.toInt(), Ink.TEXT, Ink.STROKE, radiusDp = 14f, sizeSp = 14f, heightDp = 48).apply {
            setSingleLine(true)
            setOnClickListener { saveSnapshot() }
        }
        runBtn = pillButton("开始测量", Ink.ACCENT, 0xFF03161F.toInt(), null, radiusDp = 14f, sizeSp = 15f, typeface = com.pocketrta.app.ui.Fonts.medium, heightDp = 48).apply {
            setSingleLine(true)
            setOnClickListener { toggleRun() }
        }

        rootLinear = LinearLayout(this)
        chartColumn = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        sidePanel = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        root.addView(rootLinear, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
        applyOrientationLayout()

        // Focus-mode floating controls
        focusPill = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(7), dp(7), dp(7), dp(7))
            background = roundedDrawable(0xEE101923.toInt(), 27f, 0x55FFFFFF, 1f)
            elevation = dpf(8f)
            visibility = View.GONE
        }
        focusRunBtn = pillButton("暂停", Ink.ACCENT, 0xFF03161F.toInt(), null, radiusDp = 20f, sizeSp = 13.5f, horizontalPaddingDp = 18, heightDp = 40).apply {
            setOnClickListener { toggleRun() }
        }
        focusSaveBtn = pillButton("保存快照", 0x22FFFFFF, Ink.TEXT, null, radiusDp = 20f, sizeSp = 13.5f, horizontalPaddingDp = 16, heightDp = 40).apply {
            setOnClickListener { saveSnapshot() }
        }
        focusExitBtn = pillButton("退出", 0x22FFFFFF, Ink.TEXT, null, radiusDp = 20f, sizeSp = 13.5f, horizontalPaddingDp = 16, heightDp = 40).apply {
            setOnClickListener { setFocus(false) }
        }
        focusPill.addView(focusRunBtn)
        focusPill.addView(focusSaveBtn, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, dp(40)).withMargins(left = dp(7)))
        focusPill.addView(focusExitBtn, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, dp(40)).withMargins(left = dp(7)))
        root.addView(focusPill, FrameLayout.LayoutParams(FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL).apply {
            bottomMargin = dp(20)
        })

        setContentView(root)
    }

    private fun isLandscapeUi(): Boolean =
        resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE

    /**
     * High-level arrangement for the current orientation.
     * Portrait: top bar / chart / trace strip / control deck stacked vertically.
     * Landscape: chart (+ trace strip below it) fills the left side, while the
     * status block and all controls move into a narrow panel on the right so the
     * short landscape height is almost entirely available to the plot.
     */
    private fun applyOrientationLayout() {
        val land = isLandscapeUi()
        landscapeUi = land
        rootLinear.removeAllViews()
        chartColumn.removeAllViews()
        sidePanel.removeAllViews()
        topBar.removeAllViews()
        topLeftCol.removeAllViews()
        layoutTopBar(land)
        layoutControlDeck(land)

        val wMatch = LinearLayout.LayoutParams.MATCH_PARENT
        val wWrap = LinearLayout.LayoutParams.WRAP_CONTENT
        if (land) {
            rootLinear.orientation = LinearLayout.HORIZONTAL
            chartColumn.addView(
                chartContainer,
                LinearLayout.LayoutParams(wMatch, 0, 1f).withMargins(left = dp(6), top = dp(6), bottom = dp(4))
            )
            chartColumn.addView(traceArea, LinearLayout.LayoutParams(wMatch, dp(34)))
            rootLinear.addView(chartColumn, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f))

            sidePanel.setPadding(dp(4), dp(6), dp(8), dp(6))
            sidePanel.addView(topBar, LinearLayout.LayoutParams(wMatch, wWrap))
            sidePanel.addView(
                controlDeck,
                LinearLayout.LayoutParams(wMatch, wWrap).withMargins(top = dp(6))
            )
            rootLinear.addView(sidePanel, LinearLayout.LayoutParams(dp(196), LinearLayout.LayoutParams.MATCH_PARENT))
        } else {
            rootLinear.orientation = LinearLayout.VERTICAL
            chartColumn.addView(chartContainer, LinearLayout.LayoutParams(wMatch, 0, 1f))
            rootLinear.addView(topBar, LinearLayout.LayoutParams(wMatch, dp(58)))
            rootLinear.addView(chartColumn, LinearLayout.LayoutParams(wMatch, 0, 1f))
            rootLinear.addView(traceArea, LinearLayout.LayoutParams(wMatch, dp(42)))
            rootLinear.addView(controlDeck, LinearLayout.LayoutParams(wMatch, wWrap))
        }
    }

    private fun detach(v: View) {
        (v.parent as? ViewGroup)?.removeView(v)
    }

    private fun layoutTopBar(land: Boolean) {
        val wMatch = LinearLayout.LayoutParams.MATCH_PARENT
        val wWrap = LinearLayout.LayoutParams.WRAP_CONTENT
        detach(statusTitle)
        detach(statusSub)
        detach(moreBtn)
        detach(levelBlock)
        detach(topLeftCol)
        if (land) {
            topBar.orientation = LinearLayout.VERTICAL
            topBar.gravity = Gravity.NO_GRAVITY
            topBar.setPadding(dp(10), dp(7), dp(6), dp(6))
            topBar.background = roundedDrawable(Ink.PANEL, 13f, Ink.STROKE, 1f)
            val titleRow = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            titleRow.addView(statusTitle, LinearLayout.LayoutParams(0, wWrap, 1f))
            titleRow.addView(moreBtn, LinearLayout.LayoutParams(dp(38), dp(30)))
            topBar.addView(titleRow, LinearLayout.LayoutParams(wMatch, wWrap))
            topBar.addView(statusSub, LinearLayout.LayoutParams(wMatch, wWrap).withMargins(top = dp(1)))
            topBar.addView(levelBlock, LinearLayout.LayoutParams(wMatch, wWrap).withMargins(top = dp(2)))
        } else {
            topBar.orientation = LinearLayout.HORIZONTAL
            topBar.gravity = Gravity.CENTER_VERTICAL
            topBar.setPadding(dp(14), 0, dp(6), 0)
            topBar.background = GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(0xFF0B121B.toInt(), Ink.BG)
            )
            topLeftCol.addView(statusTitle, LinearLayout.LayoutParams(wMatch, wWrap))
            topLeftCol.addView(statusSub, LinearLayout.LayoutParams(wMatch, wWrap))
            topBar.addView(topLeftCol, LinearLayout.LayoutParams(0, wWrap, 1f))
            topBar.addView(levelBlock, LinearLayout.LayoutParams(wWrap, LinearLayout.LayoutParams.MATCH_PARENT))
            topBar.addView(moreBtn, LinearLayout.LayoutParams(dp(40), dp(46)).withMargins(left = dp(2)))
        }
    }

    private fun layoutControlDeck(land: Boolean) {
        val wMatch = LinearLayout.LayoutParams.MATCH_PARENT
        detach(octaveBtn)
        detach(smoothBtn)
        detach(modeSeg)
        detach(saveBtn)
        detach(runBtn)
        controlDeck.removeAllViews()
        controlDeck.orientation = LinearLayout.VERTICAL
        if (land) {
            controlDeck.setPadding(dp(2), 0, dp(2), dp(2))
            saveBtn.textSize = 12.5f
            saveBtn.setPadding(dp(4), 0, dp(4), 0)
            runBtn.textSize = 13.5f
            runBtn.setPadding(dp(4), 0, dp(4), 0)
            val row1 = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            row1.addView(octaveBtn, LinearLayout.LayoutParams(0, dp(34), 1f))
            row1.addView(smoothBtn, LinearLayout.LayoutParams(0, dp(34), 1f).withMargins(left = dp(5)))
            controlDeck.addView(row1, LinearLayout.LayoutParams(wMatch, dp(34)))
            controlDeck.addView(modeSeg, LinearLayout.LayoutParams(wMatch, dp(34)).withMargins(top = dp(6)))
            val row2 = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            row2.addView(saveBtn, LinearLayout.LayoutParams(0, dp(40), 1f))
            row2.addView(runBtn, LinearLayout.LayoutParams(0, dp(40), 1.25f).withMargins(left = dp(5)))
            controlDeck.addView(row2, LinearLayout.LayoutParams(wMatch, dp(40)).withMargins(top = dp(6)))
        } else {
            controlDeck.setPadding(dp(12), dp(4), dp(12), dp(10))
            saveBtn.textSize = 14f
            saveBtn.setPadding(dp(12), 0, dp(12), 0)
            runBtn.textSize = 15f
            runBtn.setPadding(dp(12), 0, dp(12), 0)
            val row1 = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            row1.addView(octaveBtn, LinearLayout.LayoutParams(0, dp(40), 1.18f))
            row1.addView(smoothBtn, LinearLayout.LayoutParams(0, dp(40), 1.12f).withMargins(left = dp(6)))
            row1.addView(modeSeg, LinearLayout.LayoutParams(0, dp(40), 1.0f).withMargins(left = dp(6)))
            controlDeck.addView(row1, LinearLayout.LayoutParams(wMatch, dp(40)))
            val row2 = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            row2.addView(saveBtn, LinearLayout.LayoutParams(0, dp(48), 1f))
            row2.addView(runBtn, LinearLayout.LayoutParams(0, dp(48), 1.45f).withMargins(left = dp(8)))
            controlDeck.addView(row2, LinearLayout.LayoutParams(wMatch, dp(48)).withMargins(top = dp(8)))
        }
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        if (!::rootLinear.isInitialized) return
        applyOrientationLayout()
        refreshTraceStrip()
        refreshTopBar()
        refreshControls()
        refreshReadout()
        if (focused) applyFocusVisibility(true)
        chart.invalidate()
        waterfall.invalidate()
    }

    // --------------------------------------------------------------------- visual state

    private fun splActive(): Boolean = splMode && currentOffsetDb.isFinite()

    private fun effectiveOffset(): Float = if (splActive()) currentOffsetDb else 0f

    private fun currentAxisConfig(): AxisConfig = AxisConfig(
        freqMinHz = freqMinHz,
        freqMaxHz = freqMaxHz,
        dbMin = dbMinRel,
        dbMax = dbMaxRel,
        freqScale = freqScale
    )

    private fun applyVisualSettings() {
        val spl = splActive()
        val off = effectiveOffset()
        val axis = currentAxisConfig()
        chart.axisConfig = axis
        chart.offsetDb = off
        chart.splActive = spl
        chart.traces = traces
        chart.refCurves = buildRefOverlays()
        refreshRefButton()
        chart.mode = if (viewMode == 1) RtaChartView.Mode.BAR else RtaChartView.Mode.CURVE
        val showWaterfall = viewMode == 2
        chart.visibility = if (showWaterfall) View.GONE else View.VISIBLE
        waterfall.visibility = if (showWaterfall) View.VISIBLE else View.GONE
        waterfall.axisConfig = axis
        waterfall.spanMs = wfSpanSec * 1000L
        waterfall.smoothRows = wfSmoothRows
        waterfall.offsetDb = off
        waterfall.splActive = spl
        if (showWaterfall) {
            waterfall.buffer = engine.waterfall(selectedChannel)
        }
        chart.invalidate()
        waterfall.invalidate()
    }

    private fun currentFrame(): BandFrame? = latestFrames.getOrNull(selectedChannel)

    private fun refreshReadout() {
        val f = currentFrame()
        levelValue.text = if (f != null) String.format(Locale.US, "%.1f", f.overallDbfs + effectiveOffset()) else "--.-"
        levelUnit.text = if (splActive()) "dB SPL(估)" else "dBFS"
        levelValue.setTextColor(
            when {
                measuring && f != null -> Ink.ACCENT
                f != null -> 0xFF9BC6D9.toInt()
                else -> Ink.DIM
            }
        )
        levelUnit.setTextColor(
            when {
                f == null -> Ink.DIM
                splActive() -> Ink.AMBER
                else -> Ink.MUTED
            }
        )
        saveBtn.alpha = if (f != null) 1f else 0.45f
        focusSaveBtn.alpha = if (f != null) 1f else 0.45f
    }

    private fun fractionLabel(d: Int): String = "1/$d"

    private fun smoothLabel(ms: Int): String = when (ms) {
        35 -> "35ms"
        125 -> "125ms"
        500 -> "500ms"
        1000 -> "1s"
        3000 -> "3s"
        5000 -> "5s"
        else -> "${ms}ms"
    }

    private fun smoothLabelSpaced(ms: Int): String = when (ms) {
        35 -> "35 ms"
        125 -> "125 ms"
        500 -> "500 ms"
        1000 -> "1 s"
        3000 -> "3 s"
        5000 -> "5 s"
        else -> "$ms ms"
    }

    private fun srLabel(sr: Int): String {
        if (sr <= 0) return ""
        val k = sr / 1000.0
        return if (abs(k - Math.round(k)) < 0.049) "${Math.round(k)} kHz" else String.format(Locale.US, "%.1f kHz", k)
    }

    private fun channelLabel(st: AudioEngine.EngineStatus): String {
        return if (st.channelCount >= 2) {
            "声道 ${selectedChannel + 1}/${st.channelCount}" + if (st.swapChannels) "（已交换）" else ""
        } else "单声道"
    }

    private fun channelLabelForTrace(st: AudioEngine.EngineStatus): String {
        return if (st.channelCount >= 2) {
            "声道 ${selectedChannel + 1}/${st.channelCount}" + if (st.swapChannels) " · L/R 已交换" else ""
        } else "单声道"
    }

    private fun requestedDeviceLabel(): String {
        val key = deviceKey ?: return "自动（系统默认）"
        return AudioDevices.resolve(this, key)?.name ?: "所选设备（当前离线）"
    }

    private fun refreshTopBar() {
        val st = engineStatus
        if (st.hasRoute) {
            val name = st.deviceName.ifBlank { "输入设备" }
            statusTitle.text = if (st.running) name else "$name（已暂停）"
            val src = AudioDevices.sourceShortName(st.actualSourceName.ifBlank { st.requestedSourcePref })
            val parts = ArrayList<String>()
            parts.add(src)
            parts.add(channelLabel(st))
            srLabel(st.sampleRate).takeIf { it.isNotEmpty() }?.let { parts.add(it) }
            if (inputDirty && !st.running) parts.add("新输入待生效")
            statusSub.text = parts.joinToString(" · ")
        } else {
            statusTitle.text = "尚未开始测量"
            val src = if (sourcePref == AudioDevices.AUTO) "AUTO" else AudioDevices.sourceShortName(sourcePref)
            val dev = if (deviceKey == null) "自动设备" else (AudioDevices.resolve(this, deviceKey)?.name ?: "所选设备（离线）")
            statusSub.text = "已选：$dev · $src · ${if (stereoRequested) "立体声" else "单声道"}"
        }
    }

    private fun refreshControls() {
        val hasLive = currentFrame() != null
        val runFill = if (measuring) Ink.AMBER else Ink.ACCENT
        val runInk = if (measuring) 0xFF221500.toInt() else 0xFF03161F.toInt()
        runBtn.text = if (measuring) "暂停测量" else "开始测量"
        runBtn.setTextColor(runInk)
        runBtn.background = ripple(roundedDrawable(runFill, 14f))
        focusRunBtn.text = if (measuring) "暂停" else "开始"
        focusRunBtn.setTextColor(runInk)
        focusRunBtn.background = ripple(roundedDrawable(runFill, 20f))
        saveBtn.alpha = if (hasLive) 1f else 0.45f
        focusSaveBtn.alpha = if (hasLive) 1f else 0.45f
        octaveBtn.text = "${fractionLabel(octaveDenom)} 倍频程"
        smoothBtn.text = averageSummary()
        smoothBtn.setTextColor(if (peakHold) Ink.AMBER else Ink.TEXT)
        for (i in modeBtns.indices) {
            val selected = i == viewMode
            modeBtns[i].setTextColor(if (selected) Ink.ACCENT else Ink.MUTED)
            modeBtns[i].background = ripple(
                roundedDrawable(if (selected) 0xFF173247.toInt() else Color.TRANSPARENT, 9f),
                0x22FFFFFF
            )
        }
        traceArea.visibility = if (focused) View.GONE else View.VISIBLE
    }

    // --------------------------------------------------------------------- action handlers

    private fun hasAudioPermission(): Boolean =
        checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

    private fun toggleRun() {
        if (measuring) pauseMeasurement() else startEngine()
    }

    private fun startEngine() {
        if (!hasAudioPermission()) {
            pendingStart = true
            requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), REQ_AUDIO_PERMISSION)
            return
        }
        latestFrames = arrayOfNulls(2)
        chart.liveFrame = null
        inputDirty = false
        waterfall.buffer = null
        measuring = true
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        engine.start(
            AudioEngine.CaptureConfig(
                deviceKey = deviceKey,
                sourcePref = sourcePref,
                stereoRequested = stereoRequested,
                swapChannels = swapChannels,
                octaveDenominator = octaveDenom,
                smoothingMs = smoothingMs,
                speedTradeoff = speedTradeoff,
                averageMode = averageMode,
                linearWindowMs = linearWindowMs,
                peakHold = peakHold
            )
        )
        refreshTopBar()
        refreshControls()
        refreshReadout()
    }

    private fun pauseMeasurement() {
        measuring = false
        engine.stop()
        window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        refreshTopBar()
        refreshControls()
        refreshReadout()
    }

    private fun cycleOctave() {
        val idx = OCTAVES.indexOf(octaveDenom).let { if (it < 0) 1 else it }
        val next = OCTAVES[(idx + 1) % OCTAVES.size]
        octaveDenom = next
        savePrefs()
        latestFrames = arrayOfNulls(2)
        chart.liveFrame = null
        engine.setOctave(next)
        refreshRefOverlays()
        refreshControls()
        refreshReadout()
        if (viewMode == 2) waterfall.invalidate()
        chart.invalidate()
    }

    private fun cycleSmoothing() {
        // In exponential mode the pill cycles the time constant; otherwise it opens the averaging settings.
        if (averageMode != AverageMode.EXPONENTIAL) {
            showDisplaySettingsDialog()
            return
        }
        val idx = SMOOTH_PRESETS.indexOf(smoothingMs).let { if (it < 0) 1 else it }
        val next = SMOOTH_PRESETS[(idx + 1) % SMOOTH_PRESETS.size]
        smoothingMs = next
        savePrefs()
        engine.setSmoothing(next)
        refreshControls()
    }

    private fun linearWindowLabel(ms: Int): String = when (ms) {
        1000 -> "1s"
        2000 -> "2s"
        4000 -> "4s"
        8000 -> "8s"
        else -> "${ms}ms"
    }

    private fun averageSummary(): String = when (averageMode) {
        AverageMode.OFF -> "平均 关"
        AverageMode.EXPONENTIAL -> "平滑 ${smoothLabel(smoothingMs)}"
        AverageMode.LINEAR -> "线性 ${linearWindowLabel(linearWindowMs)}"
    }

    private fun setViewMode(index: Int) {
        viewMode = index.coerceIn(0, 2)
        savePrefs()
        applyVisualSettings()
        refreshControls()
    }

    private fun toggleFocus() = setFocus(!focused)

    private fun setFocus(on: Boolean) {
        focused = on
        applyFocusVisibility(on)
        chart.focused = on
        waterfall.focused = on
        refreshControls()
        chart.invalidate()
        waterfall.invalidate()
    }

    private fun applyFocusVisibility(on: Boolean) {
        topBar.visibility = if (on) View.GONE else View.VISIBLE
        traceArea.visibility = if (on) View.GONE else View.VISIBLE
        controlDeck.visibility = if (on) View.GONE else View.VISIBLE
        sidePanel.visibility = if (on) View.GONE else View.VISIBLE
        focusPill.visibility = if (on) View.VISIBLE else View.GONE
        val pad = if (on) dp(72) else 0
        chart.setPadding(0, 0, 0, pad)
        waterfall.setPadding(0, 0, 0, pad)
    }

    // --------------------------------------------------------------------- recommended reference curves

    private fun hasVisibleRefCurves(): Boolean = refStates.values.any { it.visible }

    private fun live1kRaw(): Float? {
        val f = currentFrame() ?: return null
        return RefCurveMath.liveAt1k(f.centerFreqs, f.levelsDbfs)
    }

    private fun buildRefOverlays(): List<RefCurveOverlay> {
        if (!hasVisibleRefCurves()) return emptyList()
        val centers = OctaveBands.forDenominator(octaveDenom).centers
        val live1k = live1kRaw()
        val out = ArrayList<RefCurveOverlay>(refStates.size)
        for (p in RefPreset.values()) {
            val st = refStates[p] ?: continue
            if (!st.visible) continue
            val shape = RefCurveMath.shapeLevels(p, centers)
            val anchor = RefCurveMath.anchorRaw(st.auto, live1k, st.offsetDb)
            val levels = FloatArray(shape.size) { anchor + shape[it] }
            out.add(RefCurveOverlay(p.id, p.label, p.shortName, p.colorHex, centers, levels, anchor))
        }
        return out
    }

    private fun refreshRefOverlays() {
        chart.refCurves = buildRefOverlays()
        refreshRefButton()
        chart.invalidate()
    }

    private fun refreshRefButton() {
        if (!::refBtn.isInitialized) return
        val n = refStates.values.count { it.visible }
        refBtn.text = if (n > 0) "参考曲线 · $n" else "参考曲线"
        refBtn.setTextColor(if (n > 0) Ink.ACCENT else Ink.TEXT)
        refBtn.background = ripple(
            roundedDrawable(
                if (n > 0) 0xFF122A38.toInt() else 0xFF142231.toInt(),
                16f,
                if (n > 0) 0x663AD6FF else Ink.STROKE,
                1f
            )
        )
    }

    private fun startRefSlide(id: String) {
        val p = RefPreset.byId(id) ?: return
        val st = refStates[p] ?: return
        val base = if (st.auto) {
            // Grabbing an auto-aligned curve freezes it where it currently sits, then slides manually.
            val frozen = RefCurveMath.clampOffset((live1kRaw() ?: RefCurveMath.FALLBACK_1K_RAW) + st.offsetDb)
            refStates[p] = st.copy(auto = false, offsetDb = frozen)
            frozen
        } else {
            st.offsetDb
        }
        refDragPreset = p
        refDragBaseOffset = base
    }

    private fun slideRef(id: String, deltaDb: Float) {
        val p = RefPreset.byId(id) ?: return
        val st = refStates[p] ?: return
        val base = if (refDragPreset == p) refDragBaseOffset else st.offsetDb
        val newOffset = RefCurveMath.clampOffset(base + deltaDb)
        refStates[p] = st.copy(offsetDb = newOffset)
        refreshRefOverlays()
    }

    private fun endRefSlide(id: String) {
        val p = RefPreset.byId(id)
        refDragPreset = null
        saveRefPrefs()
        val st = p?.let { refStates[it] }
        if (p != null && st != null && st.visible && !st.auto) {
            val display = st.offsetDb + effectiveOffset()
            toast(
                String.format(
                    Locale.US, "%s 已移至 1 kHz %.1f %s", p.shortName, display,
                    if (splActive()) "dB SPL" else "dBFS"
                )
            )
        }
        refreshRefOverlays()
    }

    private fun showReferenceDialog() {
        val ctx = this
        val content = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }

        fun applyChange(p: RefPreset, st: RefCurveState) {
            refStates[p] = st
            saveRefPrefs()
            refreshRefOverlays()
        }

        for (group in RefGroup.values()) {
            content.addView(sectionLabel(group.label))
            for (p in RefPreset.values().filter { it.group == group }) {
                val stateNow = { refStates[p] ?: RefCurveState(p) }
                val card = LinearLayout(ctx).apply {
                    orientation = LinearLayout.VERTICAL
                    setPadding(dp(10), dp(8), dp(10), dp(8))
                    background = roundedDrawable(0xFF121B27.toInt(), 11f, Ink.STROKE, 1f)
                }
                val head = LinearLayout(ctx).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                }
                val dot = View(ctx).apply {
                    background = GradientDrawable().apply {
                        shape = GradientDrawable.OVAL
                        setColor(runCatching { Color.parseColor(p.colorHex) }.getOrDefault(Ink.MUTED))
                    }
                }
                head.addView(dot, LinearLayout.LayoutParams(dp(9), dp(9)).withMargins(right = dp(7)))
                head.addView(
                    textView(p.label, 13.5f, Ink.TEXT, com.pocketrta.app.ui.Fonts.medium, Gravity.CENTER_VERTICAL),
                    LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                )
                val showCb = checkBox("显示", stateNow().visible)
                head.addView(showCb)
                card.addView(head, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
                card.addView(hintText(p.desc, 3, 0))

                val controls = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
                val autoCb = checkBox("1 kHz 自动对齐实时曲线", stateNow().auto)
                controls.addView(autoCb)
                val slideRow = LinearLayout(ctx).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                }
                slideRow.addView(textView("上下滑动", 11f, Ink.MUTED, com.pocketrta.app.ui.Fonts.sans, Gravity.CENTER_VERTICAL))
                val bar = SeekBar(ctx).apply {
                    max = RefCurveMath.SLIDER_MAX
                    progressTintList = ColorStateList.valueOf(Ink.ACCENT)
                    progressBackgroundTintList = ColorStateList.valueOf(Ink.STROKE)
                    thumbTintList = ColorStateList.valueOf(Ink.ACCENT)
                    splitTrack = false
                    minimumHeight = dp(28)
                    setPadding(0, 0, 0, 0)
                }
                val valTxt = textView("", 11.5f, Ink.ACCENT, com.pocketrta.app.ui.Fonts.mono, Gravity.END or Gravity.CENTER_VERTICAL).apply {
                    minWidth = dp(98)
                    setSingleLine(true)
                }
                slideRow.addView(bar, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).withMargins(left = dp(6), right = dp(6)))
                slideRow.addView(valTxt)
                controls.addView(slideRow, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
                card.addView(controls, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))

                fun syncUi() {
                    val st = stateNow()
                    controls.visibility = if (st.visible) View.VISIBLE else View.GONE
                    if (showCb.isChecked != st.visible) showCb.isChecked = st.visible
                    if (autoCb.isChecked != st.auto) autoCb.isChecked = st.auto
                    val anchor = RefCurveMath.anchorRaw(st.auto, live1kRaw(), st.offsetDb)
                    val display = anchor + effectiveOffset()
                    val unit = if (splActive()) "dB SPL" else "dBFS"
                    valTxt.text = String.format(Locale.US, "1k %.1f %s", display, unit)
                    val prog = RefCurveMath.sliderProgress(st.offsetDb)
                    if (bar.progress != prog) bar.progress = prog
                }
                syncUi()

                showCb.setOnCheckedChangeListener { _, checked ->
                    val st = stateNow()
                    if (st.visible == checked) return@setOnCheckedChangeListener
                    applyChange(p, st.copy(visible = checked))
                    syncUi()
                }
                autoCb.setOnCheckedChangeListener { _, checked ->
                    val st = stateNow()
                    if (st.auto == checked) return@setOnCheckedChangeListener
                    val ns = if (checked) {
                        st.copy(auto = true, offsetDb = 0f)
                    } else {
                        val frozen = (live1kRaw() ?: RefCurveMath.FALLBACK_1K_RAW) + st.offsetDb
                        st.copy(auto = false, offsetDb = RefCurveMath.clampOffset(frozen))
                    }
                    applyChange(p, ns)
                    syncUi()
                }
                bar.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                    override fun onProgressChanged(sb: SeekBar?, progress: Int, fromUser: Boolean) {
                        if (!fromUser) return
                        val st = stateNow()
                        val off = RefCurveMath.offsetForProgress(progress)
                        if (abs(off - st.offsetDb) < 1e-3f) return
                        applyChange(p, st.copy(offsetDb = off))
                        syncUi()
                    }

                    override fun onStartTrackingTouch(sb: SeekBar?) {}

                    override fun onStopTrackingTouch(sb: SeekBar?) {
                        saveRefPrefs()
                    }
                })

                content.addView(
                    card,
                    LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).withMargins(bottom = dp(7))
                )
            }
        }
        content.addView(
            hintText(
                "参考曲线只改变显示位置，不会改动已保存的快照。开启“1 kHz 自动对齐”时曲线 1 kHz 点跟随实时测量（偏移从 0 起）；关闭后可用滑杆，或回到图表在曲线区内按住曲线上下拖动。粉噪/白噪按带总电平绘制：粉噪水平、白噪每倍频程 +3.01 dB；安静房间底噪通常低频高、高频低，不必与这些参考线重合。车载风格为社区常见调音走向的示意曲线，非厂商官方目标曲线。",
                8, 2
            )
        )
        showPanelDialog(
            "推荐参考曲线",
            "内置 7 条：噪声分布 · 房间与影院 · 车载风格",
            content,
            listOf(PanelButton("完成") {}),
            scrollFraction = 0.66f
        )
    }

    // --------------------------------------------------------------------- snapshots & traces

    private fun saveSnapshot() {
        val f = currentFrame()
        if (f == null) {
            toast("暂无测量数据，请先开始测量")
            return
        }
        if (traces.size >= 24) {
            toast("参考曲线已达 24 条，请先删除部分曲线")
            return
        }
        var n = nextTraceNumber
        while (traces.any { it.name == "曲线 $n" }) n++
        nextTraceNumber = n + 1
        val st = engineStatus
        val usedColors = traces.map { it.colorHex }.toSet()
        val color = TraceMeta.PALETTE.firstOrNull { it !in usedColors }
            ?: TraceMeta.PALETTE[traces.size % TraceMeta.PALETTE.size]
        val trace = Trace(
            id = UUID.randomUUID().toString(),
            name = "曲线 $n",
            colorHex = color,
            visible = true,
            createdAtMs = System.currentTimeMillis(),
            levelsDbfs = f.levelsDbfs.copyOf(),
            centerFreqs = f.centerFreqs.copyOf(),
            octaveDenominator = f.octaveDenominator,
            smoothingMs = f.smoothingMs,
            sampleRate = st.sampleRate.takeIf { it > 0 } ?: 48000,
            sourceLabel = AudioDevices.sourceShortName(st.actualSourceName.ifBlank { if (sourcePref == AudioDevices.AUTO) "AUTO" else sourcePref }),
            deviceLabel = st.deviceName.ifBlank { "未识别输入" },
            channelLabel = channelLabelForTrace(st)
        )
        traces.add(trace)
        saveSession()
        chart.traces = traces
        refreshTraceStrip()
        refreshControls()
        chart.invalidate()
        chart.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
        toast("已保存 ${trace.name}（${fractionLabel(f.octaveDenominator)} 倍频程，${smoothLabelSpaced(f.smoothingMs)} 平滑）")
    }

    private fun refreshTraceStrip() {
        traceRow.removeAllViews()
        refreshRefButton()
        val has = traces.isNotEmpty()
        traceScroll.visibility = if (has) View.VISIBLE else View.GONE
        traceHint.visibility = if (has) View.GONE else View.VISIBLE
        for (t in traces) {
            val color = runCatching { Color.parseColor(t.colorHex) }.getOrDefault(Ink.MUTED)
            val chip = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(9), 0, dp(9), 0)
                background = ripple(
                    roundedDrawable(
                        if (t.visible) 0xFF142231.toInt() else Ink.PANEL,
                        16f,
                        if (t.visible) ((color and 0x00FFFFFF) or 0xAA000000.toInt()) else Ink.STROKE,
                        1f
                    )
                )
                isClickable = true
                isFocusable = true
            }
            val dot = View(this).apply {
                background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(if (t.visible) color else ((color and 0x00FFFFFF) or 0x66000000))
                }
            }
            chip.addView(dot, LinearLayout.LayoutParams(dp(8), dp(8)).withMargins(right = dp(6)))
            val name = textView(t.name, 12f, if (t.visible) Ink.TEXT else Ink.DIM, com.pocketrta.app.ui.Fonts.medium).apply {
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
                maxWidth = dp(132)
            }
            chip.addView(name)
            val glyph = textView(if (t.visible) "◉" else "○", 12f, if (t.visible) color else Ink.DIM, com.pocketrta.app.ui.Fonts.sans, Gravity.CENTER).apply {
                setPadding(dp(6), 0, 0, 0)
            }
            chip.addView(glyph)
            chip.layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, dp(32)).withMargins(right = dp(6))
            chip.setOnClickListener { toggleTrace(t.id) }
            chip.setOnLongClickListener {
                showTraceDialog(t.id)
                true
            }
            traceRow.addView(chip)
        }
    }

    private fun toggleTrace(id: String) {
        val i = traces.indexOfFirst { it.id == id }
        if (i < 0) return
        traces[i] = traces[i].copy(visible = !traces[i].visible)
        saveSession()
        refreshTraceStrip()
        chart.traces = traces
        refreshControls()
        chart.invalidate()
    }

    private fun formatTime(ms: Long): String =
        SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date(ms))

    private fun showTraceDialog(id: String) {
        val index = traces.indexOfFirst { it.id == id }
        if (index < 0) return
        val t = traces[index]
        val content = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        content.addView(sectionLabel("曲线名称"))
        val edit = inputBox("曲线名称")
        edit.filters = arrayOf(InputFilter.LengthFilter(24))
        edit.setText(t.name)
        content.addView(edit, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(46)))
        content.addView(
            hintText(
                "保存于 ${formatTime(t.createdAtMs)}\n${fractionLabel(t.octaveDenominator)} 倍频程 · 平滑 ${smoothLabelSpaced(t.smoothingMs)} · ${srLabel(t.sampleRate)}\n${t.deviceLabel} · ${t.sourceLabel} · ${t.channelLabel}",
                8, 2
            )
        )
        content.addView(hintText("电平值以 dBFS 保存；SPL 仅为当前链路校准偏移下的估算显示。", 4, 2))
        var dlg: Dialog? = null
        dlg = showPanelDialog(
            "参考曲线",
            null,
            content,
            listOf(
                PanelButton("删除", fill = 0xFF3A1A1E.toInt(), textColor = Ink.WARN, stroke = 0xFF6B2B33.toInt(), dismissOnClick = false) {
                    val idx = traces.indexOfFirst { it.id == id }
                    if (idx >= 0) {
                        traces.removeAt(idx)
                        saveSession()
                        chart.traces = traces
                        refreshTraceStrip()
                        refreshControls()
                        chart.invalidate()
                        toast("已删除曲线")
                    }
                    dlg?.dismiss()
                },
                PanelButton("取消", dismissOnClick = false) { dlg?.dismiss() },
                PanelButton("保存名称", fill = Ink.ACCENT, textColor = 0xFF03161F.toInt(), stroke = null, dismissOnClick = false) {
                    val idx = traces.indexOfFirst { it.id == id }
                    if (idx >= 0) {
                        val newName = edit.text.toString().trim().ifBlank { "曲线" }.take(24)
                        traces[idx] = traces[idx].copy(name = newName)
                        saveSession()
                        refreshTraceStrip()
                        refreshControls()
                        chart.invalidate()
                    }
                    dlg?.dismiss()
                }
            ),
            scrollFraction = 0.34f
        )
    }

    private fun clearAllTraces() {
        traces.clear()
        saveSession()
        chart.traces = traces
        refreshTraceStrip()
        refreshControls()
        chart.invalidate()
    }

    // --------------------------------------------------------------------- dialogs: input

    private fun showInputDialog() {
        val ctx = this
        val content = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }

        content.addView(sectionLabel("输入设备（固定后不会跟随系统自动切换）"))
        val devices: List<InputDeviceItem> = AudioDevices.inputDevices(ctx)
        val deviceGroup = RadioGroup(ctx).apply { orientation = LinearLayout.VERTICAL }
        val autoRb = radioButton("自动（系统默认路由）")
        autoRb.id = View.generateViewId()
        deviceGroup.addView(autoRb)
        var initialDeviceId = autoRb.id
        var found = false
        for (d in devices) {
            val sub = if (d.subtitle.isBlank()) "" else " · ${d.subtitle}"
            val rb = radioButton("${d.name}$sub")
            rb.id = View.generateViewId()
            rb.tag = d.key
            deviceGroup.addView(rb)
            if (d.key == deviceKey) {
                initialDeviceId = rb.id
                found = true
            }
        }
        deviceGroup.check(initialDeviceId)
        content.addView(deviceGroup)
        if (deviceKey != null && !found) {
            content.addView(hintText("上次固定的输入设备当前离线，已改为“自动”；可重新插入后再选择。", 4, 2).apply { setTextColor(Ink.AMBER) })
        }
        if (devices.isEmpty()) {
            content.addView(hintText("未枚举到输入设备，将使用系统默认路由。", 4, 2))
        }

        content.addView(sectionLabel("录制流（AudioSource）"))
        val sourceGroup = RadioGroup(ctx).apply { orientation = LinearLayout.VERTICAL }
        val sourceRadios = ArrayList<Pair<RadioButton, String>>()
        for (opt in AudioDevices.SOURCE_OPTIONS) {
            val rb = radioButton(opt.label)
            rb.id = View.generateViewId()
            rb.tag = opt.key
            if (opt.risky) rb.setTextColor(Ink.AMBER)
            sourceGroup.addView(rb)
            sourceRadios.add(rb to opt.key)
        }
        val checkedSourceId = sourceRadios.firstOrNull { it.second == sourcePref }?.first?.id
            ?: sourceRadios.first().first.id
        sourceGroup.check(checkedSourceId)
        content.addView(sourceGroup)
        content.addView(hintText("默认“自动”：系统支持时优先 UNPROCESSED，否则 DEFAULT → MIC；绝不会自动使用 VOICE_RECOGNITION。部分机型会忽略请求或附加系统处理，此时 SPL 估算可能失真。", 4, 2))

        content.addView(sectionLabel("声道"))
        val stereoGroup = RadioGroup(ctx).apply { orientation = LinearLayout.VERTICAL }
        val monoRb = radioButton("单声道")
        val stereoRb = radioButton("立体声（最多 2 声道，设备支持时）")
        monoRb.id = View.generateViewId()
        stereoRb.id = View.generateViewId()
        stereoGroup.addView(monoRb)
        stereoGroup.addView(stereoRb)
        stereoGroup.check(if (stereoRequested) stereoRb.id else monoRb.id)
        content.addView(stereoGroup)

        content.addView(sectionLabel("显示声道（仅立体声有效）"))
        val showGroup = RadioGroup(ctx).apply { orientation = LinearLayout.VERTICAL }
        val ch1Rb = radioButton("声道 1（左）")
        val ch2Rb = radioButton("声道 2（右）")
        ch1Rb.id = View.generateViewId()
        ch2Rb.id = View.generateViewId()
        showGroup.addView(ch1Rb)
        showGroup.addView(ch2Rb)
        showGroup.check(if (selectedChannel == 1) ch2Rb.id else ch1Rb.id)
        content.addView(showGroup)
        val swapBox = checkBox("交换左右声道（核对顶/底麦或双 USB 麦的物理对应）", swapChannels)
        content.addView(swapBox)
        content.addView(hintText("手机顶/底麦或两只 USB 麦克风在系统里的左右映射因机型而异；立体声打开后，对每只麦克风发声并观察下方各声道电平即可确认。若固定内置麦克风，系统可能只提供单声道或把双麦混合后输出。", 4, 4))

        content.addView(sectionLabel("当前实时电平（应用前为旧链路）"))
        val levelRow = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL }
        val level1 = textView("声道1  --.- dBFS", 11.5f, Ink.TEXT, com.pocketrta.app.ui.Fonts.mono)
        val level2 = textView("声道2  --.- dBFS", 11.5f, Ink.TEXT, com.pocketrta.app.ui.Fonts.mono)
        levelRow.addView(level1, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        levelRow.addView(level2, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        content.addView(levelRow)
        dialogLevelUpdater = {
            fun textFor(i: Int): String {
                val f = latestFrames.getOrNull(i)
                return if (f != null) String.format(Locale.US, "声道%d  %.1f dBFS", i + 1, f.overallDbfs)
                else String.format(Locale.US, "声道%d  --.- dBFS", i + 1)
            }
            level1.text = textFor(0)
            level2.text = textFor(1)
        }
        dialogLevelUpdater?.invoke()

        var dlg: Dialog? = null
        dlg = showPanelDialog(
            "输入与声道",
            "当前链路：${currentChainSummary()}",
            content,
            listOf(
                PanelButton("取消", dismissOnClick = false) { dlg?.dismiss() },
                PanelButton("应用", fill = Ink.ACCENT, textColor = 0xFF03161F.toInt(), stroke = null, dismissOnClick = false) {
                    val checkedDevice = deviceGroup.findViewById<RadioButton>(deviceGroup.checkedRadioButtonId)
                    val newDeviceKey = checkedDevice?.tag as? String
                    val newSource = sourceGroup.findViewById<RadioButton>(sourceGroup.checkedRadioButtonId)?.tag as? String
                        ?: AudioDevices.AUTO
                    val newStereo = stereoGroup.checkedRadioButtonId == stereoRb.id
                    val newChannel = if (newStereo && showGroup.checkedRadioButtonId == ch2Rb.id) 1 else 0
                    val newSwap = newStereo && swapBox.isChecked
                    val changed = newDeviceKey != deviceKey || newSource != sourcePref ||
                        newStereo != stereoRequested || newChannel != selectedChannel || newSwap != swapChannels
                    deviceKey = newDeviceKey
                    sourcePref = newSource
                    stereoRequested = newStereo
                    selectedChannel = newChannel
                    swapChannels = newSwap
                    savePrefs()
                    dlg?.dismiss()
                    if (changed) {
                        if (measuring) {
                            startEngine()
                        } else {
                            inputDirty = true
                            applyVisualSettings()
                            refreshTopBar()
                            refreshControls()
                        }
                    }
                }
            ),
            scrollFraction = 0.62f
        )
        dlg.setOnDismissListener { dialogLevelUpdater = null }
    }

    private fun currentChainSummary(): String {
        val st = engineStatus
        if (!st.hasRoute) return "尚未开始测量"
        val src = AudioDevices.sourceShortName(st.actualSourceName.ifBlank { st.requestedSourcePref })
        return "${st.deviceName} · $src · ${channelLabel(st)} · ${srLabel(st.sampleRate)}"
    }

    // --------------------------------------------------------------------- dialogs: display & analysis

    private fun showDisplaySettingsDialog() {
        val ctx = this
        val spl = splActive()
        val off = effectiveOffset()
        val unit = if (spl) "dB SPL" else "dBFS"
        val content = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }

        fun fmtInput(v: Double): String =
            if (abs(v - Math.round(v)) < 1e-6) Math.round(v).toString()
            else String.format(Locale.US, "%.4f", v).trimEnd('0').trimEnd('.')

        fun fmtDbInput(v: Float): String =
            if (abs(v - Math.round(v)) < 0.005f) Math.round(v).toString()
            else String.format(Locale.US, "%.2f", v).trimEnd('0').trimEnd('.')

        val numSigned = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL or InputType.TYPE_NUMBER_FLAG_SIGNED
        val numPositive = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL

        fun rangeRow(first: EditText, second: EditText): LinearLayout {
            val row = LinearLayout(ctx).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            row.addView(first, LinearLayout.LayoutParams(0, dp(44), 1f))
            row.addView(
                textView(" – ", 13f, Ink.MUTED, com.pocketrta.app.ui.Fonts.mono, Gravity.CENTER),
                LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT)
            )
            row.addView(second, LinearLayout.LayoutParams(0, dp(44), 1f))
            return row
        }

        // ---- frequency scale ----
        content.addView(sectionLabel("频率轴尺度"))
        val scaleGroup = RadioGroup(ctx).apply { orientation = LinearLayout.VERTICAL }
        val rbLog = radioButton("对数 · 倍频程等距（100 / 1k / 10k 粗网格）")
        val rbLinear = radioButton("线性 · Hz 等距")
        rbLog.id = View.generateViewId()
        rbLinear.id = View.generateViewId()
        scaleGroup.addView(rbLog)
        scaleGroup.addView(rbLinear)
        scaleGroup.check(if (freqScale == FreqScale.LINEAR) rbLinear.id else rbLog.id)
        content.addView(scaleGroup)

        // ---- frequency range ----
        content.addView(sectionLabel("频率显示范围（Hz）"))
        val fMinEdit = inputBox("下限，如 20", numPositive).apply {
            filters = arrayOf(InputFilter.LengthFilter(9))
            setText(fmtInput(freqMinHz))
        }
        val fMaxEdit = inputBox("上限，如 20000", numPositive).apply {
            filters = arrayOf(InputFilter.LengthFilter(9))
            setText(fmtInput(freqMaxHz))
        }
        content.addView(rangeRow(fMinEdit, fMaxEdit))
        content.addView(hintText("默认 20 – 20000 Hz（20 Hz – 20 kHz）。范围为 20 – 20000 Hz，上限需比下限至少高 1 Hz；只改变坐标显示范围，不改变采集与频带计算。", 4, 2))

        // ---- amplitude range ----
        content.addView(sectionLabel("幅度显示范围（$unit）"))
        val dbMinEdit = inputBox("下限，如 -100", numSigned).apply {
            filters = arrayOf(InputFilter.LengthFilter(8))
            setText(fmtDbInput(dbMinRel + off))
        }
        val dbMaxEdit = inputBox("上限，如 0", numSigned).apply {
            filters = arrayOf(InputFilter.LengthFilter(8))
            setText(fmtDbInput(dbMaxRel + off))
        }
        content.addView(rangeRow(dbMinEdit, dbMaxEdit))
        val dbHint = if (spl) {
            "当前为估算 SPL 模式（偏移 ${String.format(Locale.US, "%+.1f", off)} dB）：请输入 dB SPL 显示值，例如 30 – 110；保存时自动换算为相对幅度。"
        } else {
            "当前为 dBFS 模式：请输入 dBFS 显示值，默认 -100 – 0。"
        }
        content.addView(hintText("$dbHint 幅度上限需比下限至少高 10 dB；该范围同时作为瀑布图的纵向高度范围。", 4, 2))

        // ---- averaging (TrueRTA-style Average) ----
        content.addView(sectionLabel("测量平均（类似 TrueRTA Average）"))
        val avgModeGroup = RadioGroup(ctx).apply { orientation = LinearLayout.VERTICAL }
        val avgRbs = ArrayList<RadioButton>()
        for (m in AverageMode.values()) {
            val rb = radioButton(m.label)
            rb.id = View.generateViewId()
            rb.tag = m
            avgModeGroup.addView(rb)
            avgRbs.add(rb)
            if (m == averageMode) avgModeGroup.check(rb.id)
        }
        content.addView(avgModeGroup)

        content.addView(sectionLabel("指数平均时间常数（仅指数平均生效）"))
        val tauGroup = RadioGroup(ctx).apply { orientation = LinearLayout.VERTICAL }
        val tauRbs = ArrayList<RadioButton>()
        val tauLabels = mapOf(
            35 to "35 ms（Impulse）",
            125 to "125 ms（Fast）",
            500 to "500 ms",
            1000 to "1 s（Slow，推荐）",
            3000 to "3 s",
            5000 to "5 s"
        )
        for (ms in SMOOTH_PRESETS) {
            val rb = radioButton(tauLabels[ms] ?: "$ms ms")
            rb.id = View.generateViewId()
            rb.tag = ms
            tauGroup.addView(rb)
            tauRbs.add(rb)
            if (ms == smoothingMs) tauGroup.check(rb.id)
        }
        content.addView(tauGroup)

        content.addView(sectionLabel("线性平均时间窗（仅线性平均生效）"))
        val linGroup = RadioGroup(ctx).apply { orientation = LinearLayout.VERTICAL }
        val linRbs = ArrayList<RadioButton>()
        val linLabels = mapOf(
            1000 to "最近 1 秒",
            2000 to "最近 2 秒（推荐）",
            4000 to "最近 4 秒",
            8000 to "最近 8 秒"
        )
        for (ms in AverageConfig.LINEAR_PRESETS) {
            val rb = radioButton(linLabels[ms] ?: "最近 ${ms} ms")
            rb.id = View.generateViewId()
            rb.tag = ms
            linGroup.addView(rb)
            linRbs.add(rb)
            if (ms == linearWindowMs) linGroup.check(rb.id)
        }
        content.addView(linGroup)

        val peakBox = checkBox("峰值保持（Peak Hold）：每频带保留历史最大读数（默认关闭）", peakHold)
        content.addView(peakBox, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).withMargins(top = dp(4)))
        content.addView(hintText("• 指数平均：一阶功率平滑，效果类似声级计 Fast（125 ms）/ Slow（1 s）。瞬时冲击抬一下后按时间常数慢慢回落，持续测量时整体更稳；顶部“平滑”按钮可快速循环时间常数（仅在指数平均下生效）。\n• 线性平均：最近时间窗内的帧等权平均，帧数 = 时间窗 ÷ 帧间隔，随 Speed Tradeoff / 倍频程自动换算；冲击被摊薄，曲线更稳、跟随更滞后。\n• 关闭：逐帧显示原始值，反应最快、抖动最大。\n• 峰值保持独立于平均，默认关闭：开启后读数只增不减，直到重新开始测量、切换倍频程 / Speed Tradeoff 或关闭后复位；它会把读数抬到历史最高值，不代表当前真实电平，瀑布图仍记录平均后的历史（不受峰值保持影响）。", 4, 2))

        // ---- speed tradeoff ----
        content.addView(sectionLabel("Speed Tradeoff（FFT 窗长 / 更新速度）"))
        val speedGroup = RadioGroup(ctx).apply { orientation = LinearLayout.VERTICAL }
        val speedRbs = ArrayList<RadioButton>()
        for (opt in SpeedTradeoff.values()) {
            val rb = radioButton(opt.label)
            rb.id = View.generateViewId()
            speedGroup.addView(rb)
            speedRbs.add(rb)
            if (opt == speedTradeoff) speedGroup.check(rb.id)
        }
        content.addView(speedGroup)
        content.addView(hintText("• 自动：按倍频程选择窗长（1/1–1/3：32768 点；1/6–1/12：65536 点；1/24：131072 点）。\n• 20 Hz（精细 / 慢）：固定 131072 点，48 kHz 下约 0.34 s 一帧。\n• 40 Hz（均衡）：固定 65536 点，约 0.17 s 一帧。\n• 80 Hz（快速）：固定 32768 点，约 0.085 s 一帧；窗口最短，80 Hz 以下窄频带（尤其 1/24）精度会明显下降。\n切换后正在进行的测量与瀑布历史会从新窗口重新开始。", 4, 2))

        // ---- waterfall time span ----
        content.addView(sectionLabel("瀑布图时间窗（显示时长）"))
        val spanValue = textView("$wfSpanSec 秒", 12f, Ink.ACCENT, com.pocketrta.app.ui.Fonts.mono, Gravity.END or Gravity.CENTER_VERTICAL).apply {
            minWidth = dp(56)
            setSingleLine(true)
        }
        val spanBar = SeekBar(ctx).apply {
            max = (WF_SPAN_MAX_S - WF_SPAN_MIN_S) / WF_SPAN_STEP_S
            progress = ((wfSpanSec - WF_SPAN_MIN_S) / WF_SPAN_STEP_S).coerceIn(0, max)
            progressTintList = ColorStateList.valueOf(Ink.ACCENT)
            progressBackgroundTintList = ColorStateList.valueOf(Ink.STROKE)
            thumbTintList = ColorStateList.valueOf(Ink.ACCENT)
            splitTrack = false
            minimumHeight = dp(30)
            setPadding(0, 0, 0, 0)
        }
        spanBar.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(sb: SeekBar?, progress: Int, fromUser: Boolean) {
                spanValue.text = "${WF_SPAN_MIN_S + progress * WF_SPAN_STEP_S} 秒"
            }
            override fun onStartTrackingTouch(sb: SeekBar?) {}
            override fun onStopTrackingTouch(sb: SeekBar?) {}
        })
        val spanRow = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        spanRow.addView(textView("最近", 11.5f, Ink.MUTED, com.pocketrta.app.ui.Fonts.sans, Gravity.CENTER_VERTICAL))
        spanRow.addView(spanBar, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).withMargins(left = dp(6), right = dp(6)))
        spanRow.addView(spanValue)
        content.addView(spanRow)
        content.addView(hintText("默认 10 秒，可调 5 – 120 秒（步进 5 秒）。只控制瀑布图显示与取平均的最近时间范围，不会清空更长的历史缓存。", 3, 2))

        // ---- waterfall smoothing ----
        content.addView(sectionLabel("瀑布图平滑（时间片移动平均）"))
        val smoothGroup = RadioGroup(ctx).apply { orientation = LinearLayout.VERTICAL }
        val smoothRbs = ArrayList<RadioButton>()
        val smoothLabels = arrayOf("关（不平滑）", "轻（3 段平均）", "中（5 段平均，推荐）", "重（7 段平均）")
        for (i in WF_SMOOTH_CHOICES.indices) {
            val rb = radioButton(smoothLabels[i])
            rb.id = View.generateViewId()
            rb.tag = WF_SMOOTH_CHOICES[i]
            smoothGroup.addView(rb)
            smoothRbs.add(rb)
            if (WF_SMOOTH_CHOICES[i] == wfSmoothRows) smoothGroup.check(rb.id)
        }
        content.addView(smoothGroup)
        content.addView(hintText("在功率域对相邻时间片取平均，减少 3D 山脊的随机毛刺；档位越高曲线越平滑，但时间细节越少。实时平均方式见上方“测量平均”（指数 / 线性 / 关闭；顶部“平滑”按钮可快速切换指数时间常数）。", 4, 2))

        var dlg: Dialog? = null
        dlg = showPanelDialog(
            "显示与测量设置",
            "坐标范围、频率尺度、测量平均与峰值保持、Speed Tradeoff 与瀑布图显示；全部保存在本机。",
            content,
            listOf(
                PanelButton("取消", dismissOnClick = false) { dlg?.dismiss() },
                PanelButton("应用", fill = Ink.ACCENT, textColor = 0xFF03161F.toInt(), stroke = null, dismissOnClick = false, onClick = apply@{
                    fun parse(ed: EditText): Double? =
                        ed.text.toString().trim().replace(',', '.').toDoubleOrNull()?.takeIf { it.isFinite() }

                    val fMin = parse(fMinEdit)
                    val fMax = parse(fMaxEdit)
                    val dBottom = parse(dbMinEdit)
                    val dTop = parse(dbMaxEdit)
                    if (fMin == null || fMax == null) {
                        toast("请输入有效的频率上下限数字")
                        return@apply
                    }
                    if (dBottom == null || dTop == null) {
                        toast("请输入有效的幅度上下限数字")
                        return@apply
                    }
                    val newAxis = AxisConfig(
                        freqMinHz = fMin,
                        freqMaxHz = fMax,
                        dbMin = (dBottom - off).toFloat(),
                        dbMax = (dTop - off).toFloat(),
                        freqScale = if (scaleGroup.checkedRadioButtonId == rbLinear.id) FreqScale.LINEAR else FreqScale.LOG
                    )
                    val axisError = newAxis.validationError()
                    if (axisError != null) {
                        toast(axisError)
                        return@apply
                    }
                    if (newAxis.dbMin < AxisConfig.HARD_MIN_DB - 1e-3f || newAxis.dbMax > AxisConfig.HARD_MAX_DB + 1e-3f) {
                        toast("幅度范围超出允许区间（相对 dB -200 – 60；当前偏移 ${String.format(Locale.US, "%+.1f", off)} dB）")
                        return@apply
                    }
                    val newSpeed = SpeedTradeoff.values()[speedRbs.indexOfFirst { it.id == speedGroup.checkedRadioButtonId }.coerceAtLeast(0)]
                    val newSmooth = smoothRbs.firstOrNull { it.id == smoothGroup.checkedRadioButtonId }?.tag as? Int ?: 5
                    val newSpan = WF_SPAN_MIN_S + spanBar.progress * WF_SPAN_STEP_S
                    val speedChanged = newSpeed != speedTradeoff
                    val newAvgMode = avgRbs.firstOrNull { it.id == avgModeGroup.checkedRadioButtonId }?.tag as? AverageMode ?: averageMode
                    val newTau = tauRbs.firstOrNull { it.id == tauGroup.checkedRadioButtonId }?.tag as? Int ?: smoothingMs
                    val newLinear = linRbs.firstOrNull { it.id == linGroup.checkedRadioButtonId }?.tag as? Int ?: linearWindowMs
                    val newPeak = peakBox.isChecked
                    val avgStateChanged = newAvgMode != averageMode || newTau != smoothingMs ||
                        newLinear != linearWindowMs || newPeak != peakHold

                    freqScale = newAxis.freqScale
                    freqMinHz = newAxis.freqMinHz
                    freqMaxHz = newAxis.freqMaxHz
                    dbMinRel = newAxis.dbMin
                    dbMaxRel = newAxis.dbMax
                    speedTradeoff = newSpeed
                    wfSpanSec = newSpan
                    wfSmoothRows = newSmooth
                    averageMode = newAvgMode
                    smoothingMs = newTau
                    linearWindowMs = newLinear
                    peakHold = newPeak
                    savePrefs()

                    if (speedChanged || avgStateChanged) {
                        if (measuring) {
                            latestFrames = arrayOfNulls(2)
                            chart.liveFrame = null
                            if (viewMode == 2) waterfall.invalidate()
                        }
                    }
                    if (speedChanged) engine.setSpeedTradeoff(newSpeed)
                    if (avgStateChanged) {
                        engine.setAverageMode(newAvgMode)
                        engine.setSmoothing(newTau)
                        engine.setLinearWindowMs(newLinear)
                        engine.setPeakHold(newPeak)
                    }
                    applyVisualSettings()
                    refreshControls()
                    refreshReadout()
                    chart.invalidate()
                    waterfall.invalidate()
                    dlg?.dismiss()
                    toast("已应用显示与测量设置")
                })
            ),
            scrollFraction = 0.68f
        )
    }

    // --------------------------------------------------------------------- dialogs: calibration

    private fun showCalibrationDialog() {
        val ctx = this
        val st = engineStatus
        if (currentChainKey == null && st.hasRoute) {
            currentChainKey = st.calibrationChainKey(selectedChannel.coerceIn(0, st.channelCount - 1))
            currentOffsetDb = profiles[currentChainKey]?.let { 94f - it.refDbfsAt94 } ?: Float.NaN
        }
        val chainKey = currentChainKey
        val content = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }

        content.addView(sectionLabel("当前链路"))
        content.addView(
            textView(currentChainSummary(), 12.5f, Ink.TEXT, com.pocketrta.app.ui.Fonts.mono).apply {
                setLineSpacing(dpf(2), 1f)
            }
        )
        if (chainKey == null) {
            content.addView(hintText("还没有确定的实际输入链路。请先点击“开始测量”一次，让应用识别路由后的设备、录制流和声道，再回来保存校准。", 6, 2).apply { setTextColor(Ink.AMBER) })
        }

        content.addView(sectionLabel("显示单位"))
        val modeGroup = RadioGroup(ctx).apply { orientation = LinearLayout.VERTICAL }
        val rbDbfs = radioButton("未校准（显示 dBFS）")
        val rbSpl = radioButton("估算 SPL（显示 dB SPL）")
        rbDbfs.id = View.generateViewId()
        rbSpl.id = View.generateViewId()
        modeGroup.addView(rbDbfs)
        modeGroup.addView(rbSpl)
        modeGroup.check(if (splMode) rbSpl.id else rbDbfs.id)
        content.addView(modeGroup)

        content.addView(sectionLabel("94 dB SPL 时的读数（dBFS）"))
        val edit = inputBox("例如 -37", InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL or InputType.TYPE_NUMBER_FLAG_SIGNED)
        edit.filters = arrayOf(InputFilter.LengthFilter(8))
        val existing = chainKey?.let { profiles[it]?.refDbfsAt94 }
        if (existing != null) edit.setText(String.format(Locale.US, "%.2f", existing).trimEnd('0').trimEnd('.'))
        content.addView(edit, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(46)))
        content.addView(hintText("在 94 dB SPL、1 kHz 下读取此时链路的 dBFS，例如 −37 dBFS → 偏移 +131.0 dB；之后 SPL = dBFS + 偏移。", 4, 2))

        val preview = textView("", 12f, Ink.MUTED, com.pocketrta.app.ui.Fonts.mono).apply {
            setLineSpacing(dpf(2), 1f)
            setPadding(0, dp(8), 0, dp(4))
        }
        content.addView(preview)

        content.addView(sectionLabel("适用范围与注意"))
        content.addView(hintText("• 只对“未处理、固定增益”的链路有效；若系统或设备带 AGC、降噪、音色/增益预设，读数会随信号变化，此处只能作为估算。\n• 校准档案按“设备 + 录制流 + 声道 + 采样率 + 是否交换声道”分别保存，切换链路不会串用。\n• 手机示例：某华为手机未处理链路约为 −37 dBFS @ 94 dB SPL @ 1 kHz → 偏移 +131 dB；请以本机验证为准。\n• DJI Mic Mini 2S：官网只标注麦头单体 −36±1 dBV @ 1 kHz、94 dB SPL，未给出 USB-C 数字输出在 94 dB SPL 下的 dBFS 灵敏度；且发射器可能带降噪、音色与自动增益处理，不能由单体 dBV 直接换算，必须在关闭处理并实测得到读数后填写。", 2, 2))

        fun parseRef(): Float? {
            val s = edit.text.toString().trim().replace(',', '.')
            return s.toFloatOrNull()?.takeIf { it.isFinite() && it > -140f && it < 60f }
        }

        fun syncPreview() {
            val spl = modeGroup.checkedRadioButtonId == rbSpl.id
            edit.isEnabled = spl
            edit.alpha = if (spl) 1f else 0.45f
            preview.alpha = if (spl) 1f else 0.55f
            if (!spl) {
                preview.setTextColor(Ink.MUTED)
                preview.text = if (existing != null) {
                    "当前选择未校准：图表显示 dBFS（已保存的参考读数 ${String.format(Locale.US, "%.2f", existing).trimEnd('0').trimEnd('.')} dBFS 仍保留）。"
                } else "当前选择未校准：图表纵轴与读数显示 dBFS。"
            } else {
                val ref = parseRef()
                preview.setTextColor(if (ref != null) Ink.ACCENT else Ink.AMBER)
                preview.text = if (ref != null) {
                    val off = 94f - ref
                    String.format(Locale.US, "偏移 = %+.1f dB；示例：74.0 dBFS → %.1f dB SPL", off, 74f + off)
                } else "请输入有效读数（dBFS，例如 -37）"
            }
        }
        edit.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) = syncPreview()
        })
        modeGroup.setOnCheckedChangeListener { _, _ -> syncPreview() }
        syncPreview()

        var dlg: Dialog? = null
        dlg = showPanelDialog(
            "校准与显示单位",
            "仅对当前链路生效；切换设备/录制流/声道会自动读取对应档案。",
            content,
            listOf(
                PanelButton("取消", dismissOnClick = false) { dlg?.dismiss() },
                PanelButton("保存", fill = Ink.ACCENT, textColor = 0xFF03161F.toInt(), stroke = null, dismissOnClick = false, onClick = saveCal@{
                    val wantSpl = modeGroup.checkedRadioButtonId == rbSpl.id
                    if (wantSpl) {
                        val key = chainKey
                        if (key == null) {
                            toast("请先开始一次测量，确定实际输入链路后再保存校准")
                            return@saveCal
                        }
                        val ref = parseRef()
                        if (ref == null) {
                            toast("请输入有效的参考读数（dBFS，例如 -37）")
                            return@saveCal
                        }
                        profiles[key] = CalibrationProfile(ref, System.currentTimeMillis())
                        if (currentChainKey == null || currentChainKey == key) {
                            currentChainKey = key
                            currentOffsetDb = 94f - ref
                        }
                    }
                    splMode = wantSpl
                    savePrefs()
                    saveSession()
                    applyVisualSettings()
                    refreshTopBar()
                    refreshControls()
                    refreshReadout()
                    dlg?.dismiss()
                })
            ),
            scrollFraction = 0.62f
        )
    }

    // --------------------------------------------------------------------- dialogs: menu & about

    private fun showMenuDialog() {
        val ctx = this
        val content = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
        var dlg: Dialog? = null

        fun addItem(title: String, desc: String, danger: Boolean = false, action: () -> Unit) {
            val item = LinearLayout(ctx).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(12), dp(9), dp(12), dp(9))
                background = ripple(roundedDrawable(0xFF121B27.toInt(), 11f))
                isClickable = true
                isFocusable = true
                setOnClickListener {
                    dlg?.dismiss()
                    action()
                }
            }
            val t = textView(title, 13.5f, if (danger) Ink.WARN else Ink.TEXT, com.pocketrta.app.ui.Fonts.medium, Gravity.START or Gravity.CENTER_VERTICAL)
            val d = textView(desc, 11f, Ink.MUTED, com.pocketrta.app.ui.Fonts.sans, Gravity.START or Gravity.TOP).apply {
                setPadding(0, dp(3), 0, 0)
                setLineSpacing(dpf(1.5f), 1f)
            }
            item.addView(t)
            item.addView(d)
            content.addView(item, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).withMargins(bottom = dp(6)))
        }

        addItem("显示与测量设置", "频率轴对数/线性、100/1k/10k 粗网格、频率与幅度上下限、测量平均（指数/线性/关闭）与峰值保持、Speed Tradeoff（20/40/80 Hz）、瀑布时间窗与平滑") { showDisplaySettingsDialog() }
        addItem("输入与声道", "选择输入设备、录制流 AudioSource、单/立体声、显示声道与左右交换") { showInputDialog() }
        addItem("校准与显示单位", "dBFS 或估算 dB SPL；按设备/录制流/声道分别保存校准档案") { showCalibrationDialog() }
        addItem("推荐参考曲线", "粉噪、白噪、哈曼风格、影院 X 曲线与车载风格曲线；可显示开关、上下滑动或按 1 kHz 自动对齐") { showReferenceDialog() }
        addItem("导入工程（.rta.json）", "恢复参考曲线和校准档案；会替换当前参考曲线，再点“曲线”查看叠加结果") { confirmImport() }
        addItem("导出工程（.rta.json）", "保存全部参考曲线与校准档案，可再次导入查看") { exportJsonPicker() }
        addItem("导出 CSV（Excel）", "每条曲线输出“频率 Hz、电平 dBFS”两列，UTF-8 带 BOM") { exportCsvPicker() }
        addItem("清空已保存快照", "只删除已保存的参考曲线快照（最多 24 条），不影响实时测量、推荐参考曲线与校准档案", danger = true) {
            if (traces.isEmpty()) {
                toast("当前没有已保存的快照")
            } else {
                showConfirm("清空已保存快照", "将删除全部 ${traces.size} 条已保存快照，且无法撤销（不会删除校准档案和推荐参考曲线）。", "清空", true) {
                    clearAllTraces()
                    toast("已清空已保存快照")
                }
            }
        }
        addItem("关于与测量说明", "版本、作者与项目（GitHub / 邮箱）、DSP 参数、功率谱密度口径、数据文件与精度边界说明") { showAboutDialog() }

        dlg = showPanelDialog(
            "更多",
            "Pocket RTA 1.0 · 实时声学测量",
            content,
            listOf(PanelButton("关闭", dismissOnClick = false) { dlg?.dismiss() }),
            scrollFraction = 0.66f
        )
    }

    private fun showAboutDialog() {
        val ctx = this
        val content = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
        fun para(title: String, body: String) {
            content.addView(sectionLabel(title))
            content.addView(hintText(body, 0, 2).apply {
                setTextColor(Ink.TEXT)
                textSize = 12.5f
                setLineSpacing(dpf(2.5f), 1f)
            })
        }
        // Author & project links (GitHub opens the browser, e-mail opens the mail app).
        content.addView(sectionLabel("关于作者与项目"))
        val authorCard = textView(
            "作者：Li Bin（lb0621）\nGitHub：https://github.com/lb0621\n邮箱：lb0621@qq.com\n项目：Pocket RTA · Android 实时声学测量",
            12.5f, Ink.TEXT, com.pocketrta.app.ui.Fonts.sans, Gravity.TOP or Gravity.START
        ).apply {
            setLineSpacing(dpf(2.5f), 1f)
            setPadding(0, dp(2), 0, dp(4))
            setLinkTextColor(Ink.ACCENT)
            highlightColor = 0x553AD6FF
        }
        Linkify.addLinks(authorCard, Linkify.WEB_URLS or Linkify.EMAIL_ADDRESSES)
        authorCard.movementMethod = LinkMovementMethod.getInstance()
        content.addView(authorCard)

        para("测量引擎", "• 实时 FFT + Hann 窗 + 分数倍频程频带积分 + 功率域时间平均；频带按 IEC 61260 标称中心频率计算并做频点能量积分；dBFS 以“满幅正弦 = 0 dBFS”为基准。\n• Speed Tradeoff：自动档按倍频程选择 1/1–1/3 为 32768 点（hop 为 1/8，87.5% 重叠）、1/6–1/12 为 65536 点、1/24 为 131072 点；20 Hz 档固定 131072 点（最精细、最慢，48 kHz 约 0.34 s/帧）；40 Hz 档固定 65536 点（约 0.17 s/帧）；80 Hz 档固定 32768 点（最快，约 0.085 s/帧），80 Hz 以下窄带尤其 1/24 精度会明显下降。\n• 切换倍频程或 Speed Tradeoff 会清空瀑布历史并重新起算窗口。\n• 频率轴默认 20 Hz – 20 kHz；对数尺度下 100 Hz / 1 kHz / 10 kHz 为加粗粗网格，中间按 2–9 倍对数刻度细分（放大后自动加密）；可切换为 Hz 等距的线性尺度。")
        para("测量平均与峰值保持", "• 平均方式类似 TrueRTA Average，均在功率域计算：指数平均 s[n] = a·x[n] + (1−a)·s[n−1]，a = 1 − exp(−Δt/τ)，时间常数 35 ms（Impulse）/ 125 ms（Fast）/ 500 ms / 1 s（Slow，默认）/ 3 s / 5 s，瞬时冲击抬升后按 τ 平滑回落；线性平均取最近 1 / 2 / 4 / 8 秒内所有帧等权平均（帧数 = 时间窗 ÷ 帧间隔，随 Speed Tradeoff 与倍频程自动换算）；关闭则逐帧显示原始值。\n• 峰值保持（Peak Hold）是独立开关，默认关闭：开启后每个频带保留本次测量中的最大平均功率，读数只增不减（重新开始测量、切换倍频程 / Speed Tradeoff、关闭或修改平均设置后复位），会抬高读数、不代表当前电平；瀑布图始终记录平均后的历史，不受峰值保持影响。\n• 平均设置保存在本机；顶部“平滑”按钮在指数平均下循环时间常数，其它模式下点击打开显示与测量设置。")
        para("显示范围与坐标操作", "• “更多 → 显示与测量设置”可精确填写频率下限/上限（20–20000 Hz）与幅度下限/上限（当前显示单位，至少 10 dB 跨度），不必依赖双指捏合；该幅度范围同时作为瀑布图的纵向高度范围。\n• 坐标轴上的双指缩放仍然保留：在底部频率轴带捏合只缩放频率，在左侧 dB 轴带捏合只缩放幅度；绘图区内不触发缩放，只允许双击进入专注模式或两指平移。")
        para("幅度读数与功率谱密度", "• 图表显示的是每个分数倍频程频带的“带总电平（dBFS）”：把频带内所有 FFT 频点功率相加，再按满幅正弦 0 dBFS 换算；它不是每 Hz 的功率谱密度（PSD）。\n• 换算关系：PSD ≈ 带电平 − 10·log10(带宽 Hz)。例如 1/3 倍频程 1 kHz 带宽约 231 Hz，0 dBFS 带电平约等于 −23.6 dBFS/Hz。\n• 粉噪每 Hz 功率 ∝ 1/f（−3.01 dB/倍频程），但倍频程带宽也翻倍，二者抵消，带电平平坦；白噪每 Hz 功率恒定，带功率 ∝ 带宽 ∝ f，带电平每倍频程 +3.01 dB。\n• 粉噪/白噪是测试信号分布，哈曼/影院 X/车载曲线是目标或风格曲线，都不是安静房间底噪模型。安静房间常因空调、交通、结构振动、50 Hz 工频与麦克风低频自噪而低频更强，高频受空气吸收、软装与手机麦克风频响影响而下降，所以原始未计权频谱常呈“低频高、高频低”，与水平粉噪线不同是正常现象；dB SPL 单点校准也不修正频响。")
        para("精度与校准", "• Android 不能直接读取麦克风灵敏度；未校准时只显示 dBFS，用于相对比较。\n• dB SPL 是基于单点（94 dB SPL、1 kHz）偏移的估算，不含麦克风频响修正。切换设备、录制流、声道、采样率或交换声道都会使用各自的校准档案。\n• 若系统强制 AGC/降噪/波束成形或设备带降噪、音色/自动增益，估算 SPL 会失真；请用“未处理、固定增益”的链路。\n• DJI Mic Mini 2S 官网只给出麦头单体 −36±1 dBV @ 1 kHz、94 dB SPL，没有 USB-C 数字输出在 94 dB SPL 下的 dBFS 读数，不能直接换算，需要实测后填写。")
        para("瀑布图与参考曲线", "• 瀑布图采用伪 3D 显示（参考 REW 的瀑布视角）：横轴为频率，纵向高度与颜色同时表示频带电平，深度轴为时间——最新数据在最前方，历史向右上方后退，默认显示最近 10 秒，可在“显示与测量设置”中调到 5–120 秒。幅度越高，山脊越高、颜色越暖。\n• 瀑布图记录的是平均后的频带电平（不含峰值保持）；显示时先按最多 56 个时间片对帧做功率域分组合并，再按“瀑布平滑”档位（关 / 3 / 5 / 7 段）做相邻时间片功率移动平均，减少随机毛刺；暂停时冻结，继续测量或切换倍频程 / Speed Tradeoff 会从新窗口重新开始。\n• 双击图表或瀑布图进入专注模式：隐藏状态栏、顶部与底部按钮和参考曲线条，只保留悬浮的“开始/暂停、保存快照、退出”；再次双击退出。放大视图支持坐标轴双指缩放与平移、点按十字光标读数。\n• 已保存快照最多 24 条，点击标签显示/隐藏，长按改名或删除；保存的是当时的频带 dBFS 与设置元数据，电平值不会被推荐曲线的滑动改变。")
        para("推荐参考曲线", "• 内置 7 条（按分数倍频程带总电平定义、1 kHz 归一为 0 dB；用于比较形态或播放目标，不是安静房间底噪模型）：粉噪分布（各频带等电平；每 Hz 功率 ∝ 1/f）、白噪分布（每倍频程 +3.01 dB；每 Hz 功率恒定）、哈曼风格房间曲线（≤100 Hz +8 dB，≥1 kHz 每倍频程 -1 dB）、影院 X 曲线（2–10 kHz 每倍频程 -3 dB 滚降）、柏林之声/宝华韦健/BOSE 风格（车载，社区常见走向示意，非厂商官方曲线）。\n• 安静房间底噪通常是“低频高、高频低”的下降形状，不必与粉噪水平线或这些目标曲线重合；只有播放粉噪等测试信号时才应接近对应分布。\n• 点击曲线条左侧“参考曲线”打开面板，逐条勾选显示。曲线以虚线绘制，并在 1 kHz 处标出对齐点。\n• 每条曲线可单独开启“1 kHz 自动对齐实时曲线”：曲线 1 kHz 点与实测 1 kHz 重合并随测量更新；关闭后保留当前位置，可用面板滑杆或在图表曲线区内按住曲线上下拖动（拖动时会自动关闭自动对齐）。")
        para("文件", "• .rta.json：原生工程文件，包含全部已保存快照、校准档案、显示单位；导入会替换当前已保存快照。\n• .csv：UTF-8 带 BOM，适合 Excel；每条曲线两列（Frequency_Hz、Level_dBFS），多曲线按列并排。\n• 应用私有目录会自动保留当前快照、校准档案与推荐参考曲线状态。")
        para("使用边界", "• 需要麦克风权限；测量时保持本应用在前台并点亮屏幕。切到后台会自动暂停并在返回时恢复测量；系统回收、通话抢占或拔插设备可能中断采集并提示。\n• 自动录制流按“系统支持则 UNPROCESSED → DEFAULT → MIC”尝试，不会自动选择 VOICE_RECOGNITION；手动选择带处理风险的流时请自行判断结果是否可用。\n• 当前最多 2 声道（单声道或立体声），蓝牙输入可能带系统处理与延迟，不适合精确测量。\n• 当前为 1.0 版本；测量数值与界面行为已在真机验证，但估算 SPL 与未校准 FFT 结果仍不应替代经过校准的声级计或实验室分析仪。")
        showPanelDialog(
            "关于 Pocket RTA",
            "版本 1.0",
            content,
            listOf(PanelButton("关闭") {}),
            scrollFraction = 0.72f
        )
    }

    private fun showConfirm(title: String, message: String, confirmLabel: String, danger: Boolean, onConfirm: () -> Unit) {
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(hintText(message, 4, 4).apply {
                setTextColor(Ink.TEXT)
                textSize = 13.5f
                setLineSpacing(dpf(3f), 1f)
            })
        }
        var dlg: Dialog? = null
        dlg = showPanelDialog(
            title,
            null,
            content,
            listOf(
                PanelButton("取消", dismissOnClick = false) { dlg?.dismiss() },
                PanelButton(
                    confirmLabel,
                    fill = if (danger) 0xFF3A1A1E.toInt() else Ink.ACCENT,
                    textColor = if (danger) Ink.WARN else 0xFF03161F.toInt(),
                    stroke = if (danger) 0xFF6B2B33.toInt() else null,
                    dismissOnClick = false
                ) {
                    dlg?.dismiss()
                    onConfirm()
                }
            ),
            scrollFraction = 0.24f
        )
    }

    // --------------------------------------------------------------------- files

    private fun confirmImport() {
        if (traces.isEmpty()) {
            importPicker()
        } else {
            showConfirm(
                "导入工程",
                "导入会替换当前 ${traces.size} 条参考曲线（校准档案也会被导入文件替换）。是否继续？",
                "继续导入",
                false
            ) { importPicker() }
        }
    }

    private fun importPicker() {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "*/*"
        }
        runCatching { startActivityForResult(intent, REQ_IMPORT) }
            .onFailure { toast("无法打开文件选择器：${it.message ?: "未知错误"}") }
    }

    private fun exportJsonPicker() {
        if (traces.isEmpty()) {
            toast("暂无参考曲线可导出，请先保存快照")
            return
        }
        val name = "PocketRTA_${ProjectStore.exportFileStamp(System.currentTimeMillis())}.rta.json"
        val intent = Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "application/json"
            putExtra(Intent.EXTRA_TITLE, name)
        }
        runCatching { startActivityForResult(intent, REQ_EXPORT_JSON) }
            .onFailure { toast("无法打开文件选择器：${it.message ?: "未知错误"}") }
    }

    private fun exportCsvPicker() {
        if (traces.isEmpty()) {
            toast("暂无参考曲线可导出，请先保存快照")
            return
        }
        val name = "PocketRTA_${ProjectStore.exportFileStamp(System.currentTimeMillis())}.csv"
        val intent = Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "text/csv"
            putExtra(Intent.EXTRA_TITLE, name)
        }
        runCatching { startActivityForResult(intent, REQ_EXPORT_CSV) }
            .onFailure { toast("无法打开文件选择器：${it.message ?: "未知错误"}") }
    }

    private fun exportProject(uri: Uri) {
        val text = runCatching {
            ProjectStore.exportProject(traces, profiles, splMode, if (splActive()) currentOffsetDb else null)
        }.getOrElse {
            toast("导出失败：${it.message ?: "序列化错误"}")
            return
        }
        writeUri(uri, text.toByteArray(Charsets.UTF_8), "JSON 工程")
    }

    private fun exportCsv(uri: Uri) {
        val text = ProjectStore.buildCsv(traces)
        writeUri(uri, text.toByteArray(Charsets.UTF_8), "CSV")
    }

    private fun writeUri(uri: Uri, bytes: ByteArray, label: String) {
        runCatching {
            contentResolver.openOutputStream(uri)?.use { it.write(bytes) } ?: error("无法写入目标文件")
        }.onSuccess {
            toast("已导出 $label（${traces.size} 条曲线）")
        }.onFailure {
            toast("导出失败：${it.message ?: "写入错误"}")
        }
    }

    private fun importProject(uri: Uri) {
        val text = runCatching {
            contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
                ?: error("无法读取所选文件")
        }.getOrElse {
            toast("导入失败：${it.message ?: "读取错误"}")
            return
        }
        val project = runCatching { ProjectStore.parse(text) }.getOrElse {
            toast("导入失败：${it.message ?: "文件格式不正确"}")
            return
        }
        if (project.traces.isEmpty()) {
            toast("文件中没有可导入的参考曲线")
            return
        }
        traces.clear()
        traces.addAll(project.traces.take(64))
        profiles.clear()
        profiles.putAll(project.calibrationProfiles)
        splMode = project.splMode
        if (currentChainKey != null && profiles.containsKey(currentChainKey)) {
            currentOffsetDb = 94f - profiles[currentChainKey]!!.refDbfsAt94
        } else if (project.splMode && project.displaySplOffsetDb != null) {
            currentOffsetDb = project.displaySplOffsetDb
        } else if (currentChainKey != null) {
            currentOffsetDb = Float.NaN
        }
        nextTraceNumber = 1
        while (traces.any { it.name == "曲线 $nextTraceNumber" }) nextTraceNumber++
        viewMode = 0
        inputDirty = false
        savePrefs()
        saveSession()
        applyVisualSettings()
        refreshTraceStrip()
        refreshTopBar()
        refreshControls()
        chart.resetZoom()
        toast("已导入 ${traces.size} 条参考曲线")
    }

    private fun toast(message: String) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
    }
}
