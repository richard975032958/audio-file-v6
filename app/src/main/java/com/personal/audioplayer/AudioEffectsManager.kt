package com.personal.audioplayer

import android.media.audiofx.BassBoost
import android.media.audiofx.Equalizer
import android.media.audiofx.LoudnessEnhancer
import android.media.audiofx.Virtualizer

class AudioEffectsManager {
    private var equalizer: Equalizer? = null
    private var bassBoost: BassBoost? = null
    private var virtualizer: Virtualizer? = null
    private var loudnessEnhancer: LoudnessEnhancer? = null

    var numberOfBands: Short = 0
        private set
    var minBandLevel: Short = -1500
        private set
    var maxBandLevel: Short = 1500
        private set

    fun attachToSession(audioSessionId: Int) {
        if (audioSessionId == 0) return
        release()
        try {
            val eq = Equalizer(0, audioSessionId)
            eq.enabled = true
            numberOfBands = eq.numberOfBands
            minBandLevel = eq.bandLevelRange[0]
            maxBandLevel = eq.bandLevelRange[1]
            equalizer = eq
            bassBoost = BassBoost(0, audioSessionId).apply {
                enabled = true
            }
            virtualizer = Virtualizer(0, audioSessionId).apply {
                enabled = true
            }
            loudnessEnhancer = LoudnessEnhancer(audioSessionId).apply {
                enabled = true
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    fun getCenterFreqHz(band: Short): Int {
        return (equalizer?.getCenterFreq(band) ?: 0) / 1000
    }

    fun getBandLevel(band: Short): Short {
        return equalizer?.getBandLevel(band) ?: 0
    }

    fun setBandLevel(band: Short, level: Short) {
        try {
            equalizer?.setBandLevel(band, level)
        } catch (_: Exception) {}
    }

    fun getPresets(): List<String> {
        val eq = equalizer ?: return emptyList()
        return (0 until eq.numberOfPresets).map { eq.getPresetName(it.toShort()) }
    }

    fun usePreset(presetIndex: Short) {
        try {
            equalizer?.usePreset(presetIndex)
        } catch (_: Exception) {}
    }

    fun setBassBoost(strength: Short) {
        try {
            if (bassBoost?.strengthSupported == true) {
                bassBoost?.setStrength(strength.toInt().coerceIn(0, 1000).toShort())
            }
        } catch (_: Exception) {}
    }

    fun setVirtualizer(strength: Short) {
        try {
            if (virtualizer?.strengthSupported == true) {
                virtualizer?.setStrength(strength.toInt().coerceIn(0, 1000).toShort())
            }
        } catch (_: Exception) {}
    }

    fun setPreampGain(millibels: Int) {
        try {
            loudnessEnhancer?.setTargetGain(millibels.coerceIn(0, 2000))
        } catch (_: Exception) {}
    }

    fun release() {
        try { equalizer?.release() } catch (_: Exception) {}
        try { bassBoost?.release() } catch (_: Exception) {}
        try { virtualizer?.release() } catch (_: Exception) {}
        try { loudnessEnhancer?.release() } catch (_: Exception) {}
        equalizer = null
        bassBoost = null
        virtualizer = null
        loudnessEnhancer = null
    }
}
