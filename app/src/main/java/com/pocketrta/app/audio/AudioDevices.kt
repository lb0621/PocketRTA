package com.pocketrta.app.audio

import android.content.Context
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.media.MediaRecorder

data class InputDeviceItem(
    val key: String,
    val id: Int,
    val type: Int,
    val name: String,
    val typeLabel: String,
    val address: String,
    val channelCounts: IntArray,
    val sampleRates: IntArray,
    val maxChannels: Int
) {
    val subtitle: String
        get() {
            val ch = if (maxChannels > 0) "$maxChannels 声道" else "声道数未知"
            val sr = if (sampleRates.isNotEmpty()) {
                sampleRates.sortedDescending().take(3).joinToString("/") { "${it / 1000}k" }
            } else ""
            return if (sr.isEmpty()) ch else "$ch · 支持 $sr"
        }
}

/** Input device / recording source helpers. No stream is started here. */
object AudioDevices {
    const val AUTO = "auto"
    const val UNPROCESSED = "unprocessed"
    const val DEFAULT = "default"
    const val MIC = "mic"
    const val CAMCORDER = "camcorder"
    const val VOICE_RECOGNITION = "voice_recognition"
    const val VOICE_COMMUNICATION = "voice_communication"

    data class SourceOption(
        val key: String,
        val label: String,
        val risky: Boolean = false,
        val hint: String = ""
    )

    val SOURCE_OPTIONS = listOf(
        SourceOption(AUTO, "自动（优先 UNPROCESSED → DEFAULT）", hint = "不会自动使用 VOICE_RECOGNITION"),
        SourceOption(UNPROCESSED, "UNPROCESSED（未处理）", hint = "系统若不支持可能回退或被处理"),
        SourceOption(DEFAULT, "DEFAULT（默认录制流）", hint = "部分机型会附加系统处理"),
        SourceOption(MIC, "MIC（主麦克风）", hint = "可能带有厂商处理"),
        SourceOption(CAMCORDER, "CAMCORDER（摄像）", hint = "可能带有厂商处理"),
        SourceOption(
            VOICE_RECOGNITION, "VOICE_RECOGNITION（语音识别）", risky = true,
            hint = "不建议用于测量：可能包含语音相关处理"
        ),
        SourceOption(
            VOICE_COMMUNICATION, "VOICE_COMMUNICATION（通话）", risky = true,
            hint = "不建议用于测量：可能包含通话处理"
        )
    )

    fun sourceOption(key: String): SourceOption = SOURCE_OPTIONS.firstOrNull { it.key == key } ?: SOURCE_OPTIONS[0]

    fun sourceShortName(key: String): String = when (key) {
        AUTO -> "AUTO"
        UNPROCESSED -> "UNPROCESSED"
        DEFAULT -> "DEFAULT"
        MIC -> "MIC"
        CAMCORDER -> "CAMCORDER"
        VOICE_RECOGNITION -> "VOICE_RECOGNITION"
        VOICE_COMMUNICATION -> "VOICE_COMMUNICATION"
        else -> key.uppercase()
    }

    fun sourceConstant(key: String): Int? = when (key) {
        UNPROCESSED -> MediaRecorder.AudioSource.UNPROCESSED
        DEFAULT -> MediaRecorder.AudioSource.DEFAULT
        MIC -> MediaRecorder.AudioSource.MIC
        CAMCORDER -> MediaRecorder.AudioSource.CAMCORDER
        VOICE_RECOGNITION -> MediaRecorder.AudioSource.VOICE_RECOGNITION
        VOICE_COMMUNICATION -> MediaRecorder.AudioSource.VOICE_COMMUNICATION
        else -> null
    }

    fun supportsUnprocessed(am: AudioManager): Boolean =
        runCatching {
            am.getProperty(AudioManager.PROPERTY_SUPPORT_AUDIO_SOURCE_UNPROCESSED) == "true"
        }.getOrDefault(false)

    fun deviceKey(d: AudioDeviceInfo): String {
        val product = d.productName?.toString()?.trim().orEmpty()
        val addr = d.address?.trim().orEmpty()
        return "${d.type}|$product|$addr"
    }

    fun typeLabel(type: Int): String = when (type) {
        AudioDeviceInfo.TYPE_BUILTIN_MIC -> "内置麦克风"
        AudioDeviceInfo.TYPE_USB_DEVICE -> "USB 音频设备"
        AudioDeviceInfo.TYPE_USB_HEADSET -> "USB 耳机"
        AudioDeviceInfo.TYPE_WIRED_HEADSET -> "有线耳机麦"
        AudioDeviceInfo.TYPE_WIRED_HEADPHONES -> "耳机"
        AudioDeviceInfo.TYPE_BLUETOOTH_SCO -> "蓝牙通话"
        AudioDeviceInfo.TYPE_TELEPHONY -> "通话设备"
        AudioDeviceInfo.TYPE_LINE_ANALOG -> "模拟线路"
        AudioDeviceInfo.TYPE_LINE_DIGITAL -> "数字线路"
        AudioDeviceInfo.TYPE_HDMI -> "HDMI"
        AudioDeviceInfo.TYPE_HDMI_ARC -> "HDMI ARC"
        else -> "输入设备（类型 $type）"
    }

    fun displayName(d: AudioDeviceInfo): String {
        val type = typeLabel(d.type)
        val product = d.productName?.toString()?.trim().orEmpty()
        return when {
            product.isEmpty() -> type
            product == type -> product
            else -> "$product（$type）"
        }
    }

    fun inputDevices(context: Context): List<InputDeviceItem> {
        val am = context.applicationContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
            ?: return emptyList()
        val devices = runCatching { am.getDevices(AudioManager.GET_DEVICES_INPUTS).toList() }.getOrElse { emptyList() }
        val counts = HashMap<String, Int>()
        val raw = devices.map { d ->
            val key = deviceKey(d)
            val n = (counts[key] ?: 0) + 1
            counts[key] = n
            val chCounts = runCatching { d.channelCounts }.getOrNull() ?: IntArray(0)
            val rates = runCatching { d.sampleRates }.getOrNull() ?: IntArray(0)
            val masks = runCatching { d.channelMasks }.getOrNull() ?: IntArray(0)
            val maxCh = chCounts.maxOrNull() ?: 0
            val baseName = displayName(d)
            val name = if (n > 1) "$baseName #$n" else baseName
            InputDeviceItem(key, d.id, d.type, name, typeLabel(d.type), d.address ?: "", chCounts, rates, maxCh)
        }
        return raw.sortedWith(compareBy<InputDeviceItem>({ typePriority(it.type) }, { it.name }))
    }

    private fun typePriority(type: Int): Int = when (type) {
        AudioDeviceInfo.TYPE_BUILTIN_MIC -> 0
        AudioDeviceInfo.TYPE_USB_DEVICE, AudioDeviceInfo.TYPE_USB_HEADSET -> 1
        AudioDeviceInfo.TYPE_WIRED_HEADSET, AudioDeviceInfo.TYPE_WIRED_HEADPHONES -> 2
        AudioDeviceInfo.TYPE_BLUETOOTH_SCO -> 3
        else -> 4
    }

    /** Resolve a stored device key to the platform AudioDeviceInfo (used for setPreferredDevice). */
    fun resolveAudioDevice(context: Context, key: String?): AudioDeviceInfo? {
        if (key == null) return null
        val am = context.applicationContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return null
        val list = runCatching { am.getDevices(AudioManager.GET_DEVICES_INPUTS).toList() }.getOrElse { emptyList() }
        return list.firstOrNull { deviceKey(it) == key }
    }

    fun resolve(context: Context, key: String?): InputDeviceItem? {
        if (key == null) return null
        val am = context.applicationContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return null
        val list = runCatching { am.getDevices(AudioManager.GET_DEVICES_INPUTS).toList() }.getOrElse { emptyList() }
        return list.firstOrNull { deviceKey(it) == key }?.let { d ->
            InputDeviceItem(
                key = deviceKey(d),
                id = d.id,
                type = d.type,
                name = displayName(d),
                typeLabel = typeLabel(d.type),
                address = d.address ?: "",
                channelCounts = runCatching { d.channelCounts }.getOrNull() ?: IntArray(0),
                sampleRates = runCatching { d.sampleRates }.getOrNull() ?: IntArray(0),
                maxChannels = (runCatching { d.channelCounts }.getOrNull() ?: IntArray(0)).maxOrNull() ?: 0
            )
        }
    }
}
