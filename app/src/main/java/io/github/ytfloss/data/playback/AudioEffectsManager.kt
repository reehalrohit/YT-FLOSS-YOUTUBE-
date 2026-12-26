package io.github.ytfloss.data.playback

import android.media.audiofx.BassBoost
import android.media.audiofx.Equalizer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class EqBand(
    val index: Short,
    val centerFreqHz: Int,
    val levelMb: Short,
)

data class AudioEqState(
    val available: Boolean = false,
    val enabled: Boolean = false,
    val selectedPreset: String = "Flat",
    val minLevelMb: Short = -1500,
    val maxLevelMb: Short = 1500,
    val bands: List<EqBand> = emptyList(),
    val bassBoostStrength: Int = 0, // 0..1000
)

/**
 * Wraps Android's hardware/software Equalizer and BassBoost attached to ExoPlayer's
 * audioSessionId. Gracefully no-ops on devices where audio effects are unavailable.
 */
class AudioEffectsManager {
    private var attachedSessionId: Int = 0
    private var equalizer: Equalizer? = null
    private var bassBoost: BassBoost? = null

    private val _state = MutableStateFlow(AudioEqState())
    val state: StateFlow<AudioEqState> = _state.asStateFlow()

    @Synchronized
    fun attach(
        audioSessionId: Int,
        enabled: Boolean,
        presetName: String,
        customLevelsCsv: String,
        bassBoostStrength: Int,
    ) {
        if (audioSessionId <= 0) return
        if (attachedSessionId != audioSessionId) {
            releaseEffectsOnly()
            attachedSessionId = audioSessionId
            equalizer = runCatching { Equalizer(0, audioSessionId) }.getOrNull()
            bassBoost = runCatching { BassBoost(0, audioSessionId) }.getOrNull()
        }
        applyConfig(enabled, presetName, customLevelsCsv, bassBoostStrength)
    }

    @Synchronized
    fun applyConfig(
        enabled: Boolean,
        presetName: String,
        customLevelsCsv: String,
        bassBoostStrength: Int,
    ) {
        val eq = equalizer
        val bb = bassBoost
        val clampedBass = bassBoostStrength.coerceIn(0, 1000)

        if (eq == null) {
            _state.value = AudioEqState(
                available = false,
                enabled = enabled,
                selectedPreset = presetName,
                bassBoostStrength = clampedBass,
            )
            return
        }

        val numBands = runCatching { eq.numberOfBands.toInt() }.getOrDefault(0)
        val range = runCatching { eq.bandLevelRange }.getOrDefault(shortArrayOf(-1500, 1500))
        val minMb = range.getOrElse(0) { -1500 }
        val maxMb = range.getOrElse(1) { 1500 }

        val customLevels = parseLevelsCsv(customLevelsCsv)
        val targetLevels: List<Short> = if (presetName == "Custom" && customLevels.size == numBands) {
            customLevels.map { it.coerceIn(minMb.toInt(), maxMb.toInt()).toShort() }
        } else {
            presetGainLevels(presetName, numBands, minMb, maxMb)
        }

        val bands = mutableListOf<EqBand>()
        runCatching {
            eq.enabled = enabled
            for (i in 0 until numBands) {
                val band = i.toShort()
                val lvl = targetLevels.getOrElse(i) { 0 }
                eq.setBandLevel(band, lvl)
                val freqHz = (eq.getCenterFreq(band) / 1000).coerceAtLeast(20)
                bands.add(EqBand(index = band, centerFreqHz = freqHz, levelMb = lvl))
            }
        }

        runCatching {
            if (bb != null) {
                bb.enabled = enabled && clampedBass > 0
                bb.setStrength(clampedBass.toShort())
            }
        }

        _state.value = AudioEqState(
            available = true,
            enabled = enabled,
            selectedPreset = presetName,
            minLevelMb = minMb,
            maxLevelMb = maxMb,
            bands = bands,
            bassBoostStrength = clampedBass,
        )
    }

    @Synchronized
    fun setBandLevel(bandIndex: Short, levelMb: Short): String {
        val eq = equalizer
        val cur = _state.value
        val clamped = levelMb.coerceIn(cur.minLevelMb, cur.maxLevelMb)
        runCatching { eq?.setBandLevel(bandIndex, clamped) }
        val updatedBands = cur.bands.map {
            if (it.index == bandIndex) it.copy(levelMb = clamped) else it
        }
        _state.value = cur.copy(selectedPreset = "Custom", bands = updatedBands)
        return updatedBands.joinToString(",") { it.levelMb.toString() }
    }

    @Synchronized
    fun setBassBoost(strength: Int) {
        val clamped = strength.coerceIn(0, 1000)
        val cur = _state.value
        runCatching {
            bassBoost?.let { bb ->
                bb.enabled = cur.enabled && clamped > 0
                bb.setStrength(clamped.toShort())
            }
        }
        _state.value = cur.copy(bassBoostStrength = clamped)
    }

    @Synchronized
    fun release() {
        releaseEffectsOnly()
        attachedSessionId = 0
    }

    private fun releaseEffectsOnly() {
        runCatching { equalizer?.release() }
        runCatching { bassBoost?.release() }
        equalizer = null
        bassBoost = null
    }

    companion object {
        val PRESETS = listOf("Flat", "Bass Boost", "Vocal", "Rock", "Pop", "Jazz", "Electronic")

        fun parseLevelsCsv(csv: String): List<Int> {
            if (csv.isBlank()) return emptyList()
            return csv.split(",").mapNotNull { it.trim().toIntOrNull() }
        }

        /**
         * Maps named presets onto any band count (typically 5 or 10 bands on Android)
         * scaled cleanly into the device's [minMb, maxMb] range.
         */
        fun presetGainLevels(presetName: String, bandCount: Int, minMb: Short, maxMb: Short): List<Short> {
            if (bandCount <= 0) return emptyList()
            val normCurve: List<Float> = when (presetName) {
                "Bass Boost" -> listOf(0.8f, 0.55f, 0.1f, -0.05f, 0.05f)
                "Vocal" -> listOf(-0.2f, 0.05f, 0.55f, 0.4f, -0.1f)
                "Rock" -> listOf(0.5f, 0.2f, -0.15f, 0.35f, 0.55f)
                "Pop" -> listOf(-0.1f, 0.3f, 0.45f, 0.2f, -0.1f)
                "Jazz" -> listOf(0.35f, 0.15f, -0.15f, 0.25f, 0.4f)
                "Electronic" -> listOf(0.7f, 0.3f, -0.25f, 0.25f, 0.6f)
                else -> listOf(0f, 0f, 0f, 0f, 0f)
            }
            return List(bandCount) { i ->
                val frac = if (bandCount == 1) 0f else i.toFloat() / (bandCount - 1).toFloat()
                val scaledIdx = frac * (normCurve.size - 1)
                val lo = scaledIdx.toInt().coerceIn(0, normCurve.lastIndex)
                val hi = (lo + 1).coerceIn(0, normCurve.lastIndex)
                val t = scaledIdx - lo
                val ratio = normCurve[lo] + (normCurve[hi] - normCurve[lo]) * t
                val target = if (ratio >= 0f) ratio * maxMb else (-ratio) * minMb
                target.toInt().coerceIn(minMb.toInt(), maxMb.toInt()).toShort()
            }
        }
    }
}
