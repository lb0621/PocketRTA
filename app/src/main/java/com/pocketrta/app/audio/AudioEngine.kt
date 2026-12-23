package com.pocketrta.app.audio

import android.annotation.SuppressLint
import android.content.Context
import android.media.audiofx.AudioEffect
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.audiofx.AcousticEchoCanceler
import android.media.audiofx.AutomaticGainControl
import android.media.MediaRecorder
import android.media.audiofx.NoiseSuppressor
import android.os.Handler
import android.os.Looper
import android.os.Process
import android.os.SystemClock
import com.pocketrta.app.data.AverageConfig
import com.pocketrta.app.data.AverageMode
import com.pocketrta.app.data.SpeedTradeoff
import com.pocketrta.app.dsp.BandFrame
import com.pocketrta.app.dsp.OctaveBands
import com.pocketrta.app.dsp.RtaCore
import com.pocketrta.app.dsp.WaterfallBuffer
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import kotlin.math.max

/**
 * AudioRecord capture + per-channel RTA analysis. All [Listener] callbacks are
 * delivered on the main thread.
 */
class AudioEngine(
    private val context: Context,
    private val listener: Listener
) {
    interface Listener {
        fun onFrame(frame: BandFrame)
        fun onStatus(status: EngineStatus)
        fun onStopped(message: String?)
    }

    data class CaptureConfig(
        val deviceKey: String?,
        val sourcePref: String,
        val stereoRequested: Boolean,
        val swapChannels: Boolean,
        val octaveDenominator: Int,
        val smoothingMs: Int,
        val speedTradeoff: SpeedTradeoff = SpeedTradeoff.AUTO,
        val averageMode: AverageMode = AverageMode.EXPONENTIAL,
        val linearWindowMs: Int = 2000,
        val peakHold: Boolean = false
    )

    data class EngineStatus(
        val running: Boolean = false,
        val hasRoute: Boolean = false,
        val deviceKey: String = "",
        val deviceName: String = "",
        val deviceTypeLabel: String = "",
        val requestedDeviceKey: String? = null,
        val requestedDeviceLabel: String = "自动（系统默认）",
        val actualSourceName: String = "",
        val requestedSourcePref: String = AudioDevices.AUTO,
        val sampleRate: Int = 0,
        val encodingLabel: String = "",
        val channelCount: Int = 1,
        val stereoRequested: Boolean = false,
        val swapChannels: Boolean = false,
        val sourceSupportsUnprocessed: Boolean = false,
        val effectsNote: String = "",
        val note: String = "",
        val error: String? = null
    ) {
        /** Key for calibration profiles; includes physical channel mapping and swap. */
        fun calibrationChainKey(displayChannel: Int): String =
            "$deviceKey|$actualSourceName|$channelCount|$sampleRate|${if (swapChannels) "swap" else "norm"}|ch$displayChannel"
    }

    private data class BuiltCapture(
        val record: AudioRecord,
        val effects: List<AudioEffect>,
        val sourceName: String,
        val sampleRate: Int,
        val channelCount: Int,
        val useFloat: Boolean,
        val encodingLabel: String,
        val swapChannels: Boolean,
        val supportsUnprocessed: Boolean,
        val actualDeviceKey: String,
        val deviceName: String,
        val deviceTypeLabel: String,
        val requestedDeviceLabel: String,
        val effectsNote: String,
        val note: String
    )

    private class Session(
        val built: BuiltCapture,
        val generation: Long,
        val channels: Int
    ) {
        @Volatile
        var active: Boolean = true
        val queues: Array<LinkedBlockingQueue<FloatArray>> =
            Array(channels) { LinkedBlockingQueue(64) }
        var captureThread: Thread? = null
        val analysisThreads = ArrayList<Thread>(channels)
    }

    private val mainHandler = Handler(Looper.getMainLooper())
    private val lock = Any()

    @Volatile
    private var session: Session? = null

    @Volatile
    private var generation: Long = 0L

    @Volatile
    private var status: EngineStatus = EngineStatus()

    @Volatile
    private var octaveDenominator: Int = 3

    @Volatile
    private var smoothingMs: Int = 1000

    @Volatile
    private var speedTradeoff: SpeedTradeoff = SpeedTradeoff.AUTO

    @Volatile
    private var averageMode: AverageMode = AverageMode.EXPONENTIAL

    @Volatile
    private var linearWindowMs: Int = 2000

    @Volatile
    private var peakHold: Boolean = false

    /** Replaced on every start; old analyzer threads may still finish one block on their own cores. */
    @Volatile
    private var cores: Array<RtaCore> = emptyArray()

    val currentStatus: EngineStatus get() = status
    val isRunning: Boolean get() = session?.active == true

    fun waterfall(channel: Int): WaterfallBuffer? = cores.getOrNull(channel)?.waterfall

    /** Reconfigure while running; the analyzer jumps to the new resolution and clears waterfall history. */
    fun setOctave(denominator: Int) {
        if (!OctaveBands.isSupported(denominator)) return
        octaveDenominator = denominator
        cores.forEach { it.setOctave(denominator) }
    }

    fun setSmoothing(ms: Int) {
        smoothingMs = ms.coerceIn(10, 10000)
        cores.forEach { it.setSmoothing(smoothingMs) }
    }

    fun setAverageMode(mode: AverageMode) {
        averageMode = mode
        cores.forEach { it.setAverageMode(mode) }
    }

    fun setLinearWindowMs(ms: Int) {
        linearWindowMs = ms.coerceIn(AverageConfig.MIN_LINEAR_MS, AverageConfig.MAX_LINEAR_MS)
        cores.forEach { it.setLinearWindowMs(linearWindowMs) }
    }

    fun setPeakHold(enabled: Boolean) {
        peakHold = enabled
        cores.forEach { it.setPeakHold(enabled) }
    }

    /** Change FFT window / speed tradeoff; each analyzer clears its stream and waterfall when it changes. */
    fun setSpeedTradeoff(tradeoff: SpeedTradeoff) {
        speedTradeoff = tradeoff
        cores.forEach { it.setSpeedTradeoff(tradeoff) }
    }

    fun start(config: CaptureConfig) {
        stopInternal(notify = true)
        octaveDenominator = if (OctaveBands.isSupported(config.octaveDenominator)) config.octaveDenominator else 3
        smoothingMs = config.smoothingMs.coerceIn(10, 10000)
        speedTradeoff = config.speedTradeoff
        averageMode = config.averageMode
        linearWindowMs = config.linearWindowMs.coerceIn(AverageConfig.MIN_LINEAR_MS, AverageConfig.MAX_LINEAR_MS)
        peakHold = config.peakHold

        val built = try {
            buildCapture(config)
        } catch (t: Throwable) {
            val msg = t.message?.takeIf { it.isNotBlank() } ?: t.javaClass.simpleName
            val st = status.copy(running = false, note = "启动失败：$msg", error = msg)
            status = st
            mainHandler.post {
                listener.onStatus(st)
                listener.onStopped("无法开始测量：$msg")
            }
            return
        }

        val gen = synchronized(lock) { ++generation }
        val newCores = Array(built.channelCount) { channel ->
            RtaCore(
                built.sampleRate, octaveDenominator, smoothingMs, channel, speedTradeoff,
                averageMode, linearWindowMs, peakHold
            )
        }
        cores = newCores
        val s = Session(built, gen, built.channelCount)
        synchronized(lock) { session = s }

        val st = EngineStatus(
            running = true,
            hasRoute = true,
            deviceKey = built.actualDeviceKey,
            deviceName = built.deviceName,
            deviceTypeLabel = built.deviceTypeLabel,
            requestedDeviceKey = config.deviceKey,
            requestedDeviceLabel = built.requestedDeviceLabel,
            actualSourceName = built.sourceName,
            requestedSourcePref = config.sourcePref,
            sampleRate = built.sampleRate,
            encodingLabel = built.encodingLabel,
            channelCount = built.channelCount,
            stereoRequested = config.stereoRequested,
            swapChannels = built.swapChannels,
            sourceSupportsUnprocessed = built.supportsUnprocessed,
            effectsNote = built.effectsNote,
            note = built.note,
            error = null
        )
        status = st
        mainHandler.post { listener.onStatus(st) }

        startCaptureThread(s, newCores)
        for (ch in newCores.indices) startAnalysisThread(s, ch, newCores[ch])
    }

    fun stop() {
        stopInternal(notify = true)
    }

    private fun stopInternal(notify: Boolean) {
        val s: Session?
        synchronized(lock) {
            s = session
            session = null
            s?.active = false
        }
        if (s == null) {
            if (notify && status.running) {
                val st = status.copy(running = false, note = "已暂停")
                status = st
                mainHandler.post { listener.onStatus(st) }
            }
            return
        }
        runCatching { s.built.record.stop() }
        s.captureThread?.interrupt()
        s.analysisThreads.forEach { it.interrupt() }
        if (notify) {
            val st = status.copy(running = false, note = "已暂停")
            status = st
            mainHandler.post { listener.onStatus(st) }
        }
    }

    private fun startCaptureThread(s: Session, sessionCores: Array<RtaCore>) {
        val t = Thread {
            runCatching { Process.setThreadPriority(Process.THREAD_PRIORITY_AUDIO) }
            val record = s.built.record
            var failure: String? = null
            try {
                val channels = s.channels
                val sampleRate = s.built.sampleRate
                val readFrames = max(240, sampleRate / 100)
                while (s.active) {
                    if (s.built.useFloat) {
                        val buf = FloatArray(readFrames * channels)
                        val read = record.read(buf, 0, buf.size, AudioRecord.READ_BLOCKING)
                        if (read < 0) throw IllegalStateException("AudioRecord.read 失败（$read）")
                        if (read == 0) continue
                        val frames = read / channels
                        for (ch in 0 until channels) {
                            val src = if (channels == 2 && s.built.swapChannels) 1 - ch else ch
                            val out = FloatArray(frames)
                            if (channels == 1) {
                                System.arraycopy(buf, 0, out, 0, frames)
                            } else {
                                var j = src
                                for (i in 0 until frames) {
                                    out[i] = buf[j]
                                    j += channels
                                }
                            }
                            enqueue(s.queues[ch], out)
                        }
                    } else {
                        val buf = ShortArray(readFrames * channels)
                        val read = record.read(buf, 0, buf.size, AudioRecord.READ_BLOCKING)
                        if (read < 0) throw IllegalStateException("AudioRecord.read 失败（$read）")
                        if (read == 0) continue
                        val frames = read / channels
                        for (ch in 0 until channels) {
                            val src = if (channels == 2 && s.built.swapChannels) 1 - ch else ch
                            val out = FloatArray(frames)
                            if (channels == 1) {
                                for (i in 0 until frames) out[i] = buf[i] / 32768f
                            } else {
                                var j = src
                                for (i in 0 until frames) {
                                    out[i] = buf[j] / 32768f
                                    j += channels
                                }
                            }
                            enqueue(s.queues[ch], out)
                        }
                    }
                }
            } catch (t: Throwable) {
                if (s.active) failure = t.message?.takeIf { it.isNotBlank() } ?: t.javaClass.simpleName
            } finally {
                runCatching { record.stop() }
                runCatching { record.release() }
                s.built.effects.forEach { runCatching { it.release() } }
                if (s.active) {
                    s.active = false
                    failSession(s, "采集流中断：${failure ?: "未知错误"}")
                }
            }
        }
        t.name = "PocketRtaCapture"
        t.isDaemon = true
        s.captureThread = t
        t.start()
    }

    private fun enqueue(q: LinkedBlockingQueue<FloatArray>, block: FloatArray) {
        if (!q.offer(block)) {
            q.poll()
            q.offer(block)
        }
    }

    private fun startAnalysisThread(s: Session, channel: Int, core: RtaCore) {
        val t = Thread {
            val q = s.queues[channel]
            val gen = s.generation
            try {
                while (s.active) {
                    val block = try {
                        q.poll(100, TimeUnit.MILLISECONDS)
                    } catch (e: InterruptedException) {
                        break
                    } ?: continue
                    val frame = core.feed(block, SystemClock.elapsedRealtime()) ?: continue
                    if (!s.active) break
                    mainHandler.post {
                        if (session === s && s.active && s.generation == gen && generation == gen) {
                            listener.onFrame(frame)
                        }
                    }
                }
            } catch (t: Throwable) {
                if (s.active) {
                    failSession(s, "分析线程异常：${t.message ?: t.javaClass.simpleName}")
                }
            }
        }
        t.name = "PocketRtaAnalyzer-$channel"
        t.isDaemon = true
        s.analysisThreads.add(t)
        t.start()
    }

    private fun failSession(s: Session, message: String) {
        mainHandler.post {
            if (session !== s) return@post
            stopInternal(notify = false)
            val st = status.copy(running = false, note = message, error = message)
            status = st
            listener.onStatus(st)
            listener.onStopped(message)
        }
    }

    @SuppressLint("MissingPermission")
    private fun buildCapture(config: CaptureConfig): BuiltCapture {
        val am = context.applicationContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
            ?: throw IllegalStateException("系统音频服务不可用")
        val supports = AudioDevices.supportsUnprocessed(am)
        val wantedDevice = if (config.deviceKey != null) {
            AudioDevices.resolveAudioDevice(context, config.deviceKey)
                ?: throw IllegalStateException("所选输入设备当前不在线，请重新选择")
        } else null
        val requestedDeviceLabel = wantedDevice?.let { AudioDevices.displayName(it) } ?: "自动（系统默认）"

        val candidates: List<Int> = if (config.sourcePref == AudioDevices.AUTO) {
            // 部分机型（如鸿蒙/EMUI）未声明支持属性，但实际接受 UNPROCESSED；
            // 这里始终优先尝试，创建或启动失败时再回退 DEFAULT → MIC。
            buildList {
                add(MediaRecorder.AudioSource.UNPROCESSED)
                add(MediaRecorder.AudioSource.DEFAULT)
                add(MediaRecorder.AudioSource.MIC)
            }
        } else {
            listOfNotNull(AudioDevices.sourceConstant(config.sourcePref))
        }
        if (candidates.isEmpty()) throw IllegalStateException("未知的录制流选项")

        val encodings = intArrayOf(AudioFormat.ENCODING_PCM_FLOAT, AudioFormat.ENCODING_PCM_16BIT)
        val stereoModes = if (config.stereoRequested) booleanArrayOf(true, false) else booleanArrayOf(false)
        val sampleRates = intArrayOf(48000, 44100)
        val errors = ArrayList<String>()

        for (encoding in encodings) {
            for (stereo in stereoModes) {
                for (source in candidates) {
                    for (sr in sampleRates) {
                        var record: AudioRecord? = null
                        var effects: MutableList<AudioEffect> = ArrayList()
                        var accepted = false
                        try {
                            val channels = if (stereo) 2 else 1
                            val mask = if (stereo) AudioFormat.CHANNEL_IN_STEREO else AudioFormat.CHANNEL_IN_MONO
                            val bytesPerSample = if (encoding == AudioFormat.ENCODING_PCM_FLOAT) 4 else 2
                            val minBytes = AudioRecord.getMinBufferSize(sr, mask, encoding)
                            if (minBytes <= 0) {
                                errors.add("${sr}Hz ${if (stereo) "立体声" else "单声道"} 编码$encoding 不受支持（$minBytes）")
                                continue
                            }
                            val format = AudioFormat.Builder()
                                .setEncoding(encoding)
                                .setSampleRate(sr)
                                .setChannelMask(mask)
                                .build()
                            val bufferBytes = max(minBytes * 2, bytesPerSample * channels * max(240, sr / 25) * 4)
                            val rec = AudioRecord.Builder()
                                .setAudioSource(source)
                                .setAudioFormat(format)
                                .setBufferSizeInBytes(bufferBytes)
                                .build()
                            record = rec
                            if (rec.state != AudioRecord.STATE_INITIALIZED) {
                                errors.add("AudioRecord 未初始化成功")
                                continue
                            }
                            if (wantedDevice != null) {
                                if (!rec.setPreferredDevice(wantedDevice)) {
                                    errors.add("无法将输入固定到 ${AudioDevices.displayName(wantedDevice)}")
                                    continue
                                }
                            }
                            val disabled = disableEffects(rec.audioSessionId, effects)
                            rec.startRecording()
                            if (rec.recordingState != AudioRecord.RECORDSTATE_RECORDING) {
                                errors.add("录音流未能启动（source=$source）")
                                continue
                            }
                            val routed = runCatching { rec.routedDevice }.getOrNull()
                            if (wantedDevice != null && routed != null &&
                                AudioDevices.deviceKey(routed) != AudioDevices.deviceKey(wantedDevice)
                            ) {
                                errors.add("实际路由为 ${AudioDevices.displayName(routed)}，未固定到所选设备")
                                continue
                            }
                            val actualDevice = routed ?: wantedDevice
                            val sourceName = sourceNameOf(source)
                            val notes = ArrayList<String>()
                            if (config.sourcePref == AudioDevices.AUTO) {
                                val first = candidates.first()
                                if (source != first) {
                                    notes.add("自动回退至 ${AudioDevices.sourceShortName(sourceName)}")
                                } else if (!supports) {
                                    notes.add("系统未声明支持 UNPROCESSED，已按未处理流尝试")
                                }
                            }
                            if (config.sourcePref == AudioDevices.UNPROCESSED && !supports) {
                                notes.add("系统标记不支持 UNPROCESSED，链路可能被系统处理")
                            }
                            if (config.stereoRequested && !stereo) notes.add("立体声不可用，已回退单声道")
                            if (encoding != AudioFormat.ENCODING_PCM_FLOAT) notes.add("使用 PCM 16-bit 采集")
                            val effectsNote = if (disabled.isEmpty()) {
                                "无可关闭的 AGC/NS/AEC（或链路未启用）"
                            } else {
                                "已尝试关闭 ${disabled.joinToString("/")}"
                            }
                            val built = BuiltCapture(
                                record = rec,
                                effects = effects.toList(),
                                sourceName = sourceName,
                                sampleRate = rec.sampleRate.takeIf { it > 0 } ?: sr,
                                channelCount = if (rec.channelCount > 0) rec.channelCount else channels,
                                useFloat = encoding == AudioFormat.ENCODING_PCM_FLOAT,
                                encodingLabel = if (encoding == AudioFormat.ENCODING_PCM_FLOAT) "PCM Float" else "PCM 16-bit",
                                swapChannels = config.swapChannels && channels == 2,
                                supportsUnprocessed = supports,
                                actualDeviceKey = actualDevice?.let { AudioDevices.deviceKey(it) } ?: "unknown",
                                deviceName = actualDevice?.let { AudioDevices.displayName(it) } ?: "系统默认输入",
                                deviceTypeLabel = actualDevice?.let { AudioDevices.typeLabel(it.type) } ?: "输入设备",
                                requestedDeviceLabel = requestedDeviceLabel,
                                effectsNote = effectsNote,
                                note = notes.joinToString("；")
                            )
                            accepted = true
                            return built
                        } catch (t: Throwable) {
                            val msg = t.message?.takeIf { it.isNotBlank() } ?: t.javaClass.simpleName
                            errors.add("source=$source ${sr}Hz ${if (stereo) "2ch" else "1ch"}：$msg")
                        } finally {
                            if (!accepted) {
                                runCatching { record?.stop() }
                                runCatching { record?.release() }
                                effects.forEach { runCatching { it.release() } }
                            }
                        }
                    }
                }
            }
        }
        val detail = errors.takeLast(6).joinToString("；")
        throw IllegalStateException(if (detail.isEmpty()) "没有可用的录音配置" else detail)
    }

    private fun disableEffects(sessionId: Int, effects: MutableList<AudioEffect>): List<String> {
        val disabled = ArrayList<String>()
        fun tryDisable(name: String, fx: AudioEffect?) {
            if (fx == null) return
            effects.add(fx)
            val off = runCatching {
                fx.setEnabled(false)
                !fx.getEnabled()
            }.getOrDefault(false)
            if (off) disabled.add(name)
        }
        val agc: AutomaticGainControl? = runCatching { AutomaticGainControl.create(sessionId) }.getOrNull()
        if (agc != null) tryDisable("AGC", agc)
        val ns: NoiseSuppressor? = runCatching { NoiseSuppressor.create(sessionId) }.getOrNull()
        if (ns != null) tryDisable("NS", ns)
        val aec: AcousticEchoCanceler? = runCatching { AcousticEchoCanceler.create(sessionId) }.getOrNull()
        if (aec != null) tryDisable("AEC", aec)
        return disabled
    }

    private fun sourceNameOf(source: Int): String = when (source) {
        MediaRecorder.AudioSource.UNPROCESSED -> AudioDevices.UNPROCESSED
        MediaRecorder.AudioSource.DEFAULT -> AudioDevices.DEFAULT
        MediaRecorder.AudioSource.MIC -> AudioDevices.MIC
        MediaRecorder.AudioSource.CAMCORDER -> AudioDevices.CAMCORDER
        MediaRecorder.AudioSource.VOICE_RECOGNITION -> AudioDevices.VOICE_RECOGNITION
        MediaRecorder.AudioSource.VOICE_COMMUNICATION -> AudioDevices.VOICE_COMMUNICATION
        else -> "SOURCE_$source"
    }
}
