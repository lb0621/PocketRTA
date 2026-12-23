package com.pocketrta.app.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import kotlin.math.abs
import kotlin.math.roundToInt

/** JSON project / session and Excel-friendly CSV serialisation. */
object ProjectStore {
    const val SCHEMA_PROJECT = "pocketrta.project"
    const val SCHEMA_SESSION = "pocketrta.session"
    const val VERSION = 1
    private const val SESSION_FILE = "session.json"

    fun saveSession(context: Context, traces: List<Trace>, profiles: Map<String, CalibrationProfile>): Boolean {
        return runCatching {
            val json = serialize(SCHEMA_SESSION, traces, profiles, false, null, includeExportTime = false)
            val tmp = File(context.filesDir, "$SESSION_FILE.tmp")
            tmp.writeText(json, Charsets.UTF_8)
            val target = File(context.filesDir, SESSION_FILE)
            if (target.exists()) target.delete()
            tmp.renameTo(target)
        }.isSuccess
    }

    fun loadSession(context: Context): SessionData {
        val file = File(context.filesDir, SESSION_FILE)
        if (!file.exists()) return SessionData()
        return runCatching {
            val imported = parse(file.readText(Charsets.UTF_8))
            SessionData(imported.traces, imported.calibrationProfiles)
        }.getOrElse { SessionData() }
    }

    fun exportProject(
        traces: List<Trace>,
        profiles: Map<String, CalibrationProfile>,
        splMode: Boolean,
        displayOffsetDb: Float?
    ): String = serialize(SCHEMA_PROJECT, traces, profiles, splMode, displayOffsetDb, includeExportTime = true)

    fun serialize(
        schema: String,
        traces: List<Trace>,
        profiles: Map<String, CalibrationProfile>,
        splMode: Boolean,
        displayOffsetDb: Float?,
        includeExportTime: Boolean
    ): String {
        val root = JSONObject()
        root.put("schema", schema)
        root.put("version", VERSION)
        root.put("app", "Pocket RTA 1.0")
        if (includeExportTime) root.put("exportedAt", isoTime(System.currentTimeMillis()))
        root.put("splMode", splMode)
        if (displayOffsetDb != null && displayOffsetDb.isFinite()) {
            root.put("displaySplOffsetDb", displayOffsetDb.toDouble())
        } else {
            root.put("displaySplOffsetDb", JSONObject.NULL)
        }
        val arr = JSONArray()
        for (t in traces) arr.put(traceToJson(t))
        root.put("traces", arr)
        val prof = JSONObject()
        for ((key, p) in profiles) {
            val o = JSONObject()
            o.put("refDbfsAt94", p.refDbfsAt94.toDouble())
            o.put("updatedAt", p.updatedAtMs)
            prof.put(key, o)
        }
        root.put("calibrationProfiles", prof)
        return root.toString(2)
    }

    private fun traceToJson(t: Trace): JSONObject {
        val o = JSONObject()
        o.put("id", t.id)
        o.put("name", t.name)
        o.put("color", t.colorHex)
        o.put("visible", t.visible)
        o.put("createdAt", t.createdAtMs)
        o.put("createdAtText", isoTime(t.createdAtMs))
        o.put("octaveDenominator", t.octaveDenominator)
        o.put("smoothingMs", t.smoothingMs)
        o.put("sampleRate", t.sampleRate)
        o.put("sourceLabel", t.sourceLabel)
        o.put("deviceLabel", t.deviceLabel)
        o.put("channelLabel", t.channelLabel)
        val lv = JSONArray()
        for (v in t.levelsDbfs) lv.put(round2(v))
        o.put("levelsDbfs", lv)
        val cf = JSONArray()
        for (f in t.centerFreqs) cf.put(round3(f))
        o.put("centerFrequenciesHz", cf)
        return o
    }

    fun parse(text: String): ImportedProject {
        val root = JSONObject(text)
        val schema = root.optString("schema", "")
        require(schema == SCHEMA_PROJECT || schema == SCHEMA_SESSION) { "不是 Pocket RTA 工程文件" }
        val version = root.optInt("version", 0)
        require(version in 1..VERSION) { "不支持的工程版本: $version" }
        val traces = mutableListOf<Trace>()
        val arr = root.optJSONArray("traces") ?: JSONArray()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val levels = readFloatArray(o.optJSONArray("levelsDbfs"))
            val centers = readDoubleArray(o.optJSONArray("centerFrequenciesHz"))
            if (levels.isEmpty() || levels.size != centers.size) continue
            if (levels.any { !it.isFinite() } || centers.any { !it.isFinite() || it <= 0.0 }) continue
            val octave = o.optInt("octaveDenominator", 3)
            val color = o.optString("color", TraceMeta.PALETTE[i % TraceMeta.PALETTE.size])
                .takeIf { it.matches(Regex("#[0-9A-Fa-f]{6,8}")) }
                ?: TraceMeta.PALETTE[i % TraceMeta.PALETTE.size]
            traces.add(
                Trace(
                    id = o.optString("id", "").ifBlank { UUID.randomUUID().toString() },
                    name = o.optString("name", "曲线 ${i + 1}").ifBlank { "曲线 ${i + 1}" },
                    colorHex = color,
                    visible = o.optBoolean("visible", true),
                    createdAtMs = o.optLong("createdAt", System.currentTimeMillis()),
                    levelsDbfs = levels,
                    centerFreqs = centers,
                    octaveDenominator = octave,
                    smoothingMs = o.optInt("smoothingMs", 125),
                    sampleRate = o.optInt("sampleRate", 48000),
                    sourceLabel = o.optString("sourceLabel", ""),
                    deviceLabel = o.optString("deviceLabel", ""),
                    channelLabel = o.optString("channelLabel", "")
                )
            )
            if (traces.size >= 64) break
        }
        val profiles = mutableMapOf<String, CalibrationProfile>()
        val prof = root.optJSONObject("calibrationProfiles")
        if (prof != null) {
            val keys = prof.keys()
            while (keys.hasNext()) {
                val key = keys.next()
                val o = prof.optJSONObject(key) ?: continue
                val ref = o.optDouble("refDbfsAt94", Double.NaN).toFloat()
                if (ref.isFinite()) {
                    profiles[key] = CalibrationProfile(ref, o.optLong("updatedAt", System.currentTimeMillis()))
                }
            }
        }
        val splMode = root.optBoolean("splMode", false)
        val displayOffset = root.optDouble("displaySplOffsetDb", Double.NaN).toFloat()
        return ImportedProject(
            traces = traces,
            calibrationProfiles = profiles,
            splMode = splMode,
            displaySplOffsetDb = displayOffset.takeIf { it.isFinite() }
        )
    }

    private fun readFloatArray(a: JSONArray?): FloatArray {
        if (a == null) return FloatArray(0)
        return FloatArray(a.length()) { a.optDouble(it, Double.NaN).toFloat() }
    }

    private fun readDoubleArray(a: JSONArray?): DoubleArray {
        if (a == null) return DoubleArray(0)
        return DoubleArray(a.length()) { a.optDouble(it, Double.NaN) }
    }

    /**
     * CSV for Excel: one (Frequency_Hz, Level_dBFS) column pair per trace, all
     * levels in dBFS. UTF-8 BOM and CRLF are included for Excel compatibility.
     */
    fun buildCsv(traces: List<Trace>): String {
        val sb = StringBuilder(4096)
        sb.append('\uFEFF')
        for ((i, t) in traces.withIndex()) {
            if (i > 0) sb.append(',')
            sb.append(csvEscape("Frequency_Hz (${t.name})")).append(',')
            sb.append(csvEscape("Level_dBFS (${t.name})"))
        }
        sb.append("\r\n")
        val rows = traces.maxOfOrNull { it.levelsDbfs.size } ?: 0
        for (r in 0 until rows) {
            for ((ti, t) in traces.withIndex()) {
                if (ti > 0) sb.append(',')
                if (r < t.levelsDbfs.size) {
                    sb.append(freqText(t.centerFreqs[r])).append(',')
                    sb.append(String.format(Locale.US, "%.2f", t.levelsDbfs[r]))
                } else {
                    sb.append(',')
                }
            }
            sb.append("\r\n")
        }
        return sb.toString()
    }

    private fun csvEscape(s: String): String {
        return if (s.any { it == ',' || it == '"' || it == '\n' || it == '\r' }) {
            "\"" + s.replace("\"", "\"\"") + "\""
        } else s
    }

    private fun freqText(f: Double): String {
        val r = f.roundToInt()
        return if (abs(f - r) < 0.005) r.toString() else String.format(Locale.US, "%.2f", f)
    }

    private fun round2(v: Float): Double = (Math.round(v * 100.0) / 100.0)
    private fun round3(v: Double): Double = (Math.round(v * 1000.0) / 1000.0)

    fun isoTime(ms: Long): String =
        SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSSXXX", Locale.US).format(Date(ms))

    fun exportFileStamp(ms: Long): String =
        SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date(ms))
}
