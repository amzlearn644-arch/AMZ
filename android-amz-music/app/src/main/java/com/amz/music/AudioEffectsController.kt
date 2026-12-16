package com.amz.music

import android.media.audiofx.BassBoost
import android.media.audiofx.Equalizer

class AudioEffectsController {
    private var equalizer: Equalizer? = null
    private var bassBoost: BassBoost? = null

    fun attach(sessionId: Int) {
        release()
        if (sessionId <= 0) return
        runCatching {
            equalizer = Equalizer(0, sessionId).apply { enabled = false }
        }
        runCatching {
            bassBoost = BassBoost(0, sessionId).apply { enabled = false }
        }
    }

    fun presetNames(): List<Pair<Short, String>> {
        val eq = equalizer ?: return emptyList()
        return runCatching {
            (0 until eq.numberOfPresets.toInt()).map { index ->
                index.toShort() to eq.getPresetName(index.toShort()).toString()
            }
        }.getOrDefault(emptyList())
    }

    fun usePreset(preset: Short): Boolean {
        return runCatching {
            val eq = equalizer ?: return false
            eq.usePreset(preset)
            eq.enabled = true
            true
        }.getOrDefault(false)
    }

    fun setEqualizerEnabled(enabled: Boolean) {
        runCatching { equalizer?.enabled = enabled }
    }

    fun isBassBoostEnabled(): Boolean = runCatching { bassBoost?.enabled == true }.getOrDefault(false)

    fun setBassBoostEnabled(enabled: Boolean) {
        runCatching {
            bassBoost?.enabled = enabled
            if (enabled) bassBoost?.setStrength(700)
        }
    }

    fun release() {
        runCatching { equalizer?.release() }
        runCatching { bassBoost?.release() }
        equalizer = null
        bassBoost = null
    }
}
