package com.example.audio

import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sqrt

data class VoiceAnalysisResult(
    val detectedPitchHz: Float,
    val pitchCategory: String, // "Deep Baritone", "Tenor", "Alto", "Bright Soprano"
    val recommendedPitchShift: Float,
    val recommendedFormantShift: Float,
    val recommendedWarmth: Float,
    val recommendedResonance: Float,
    val recommendedBreathiness: Float,
    val recommendedRobotize: Float,
    val suggestedGeminiVoice: String,
    val suggestedPersonaPrompt: String,
    val spectralBrightness: Float,
    val averageRms: Float
)

object AcousticAnalyzer {

    /**
     * Analyzes PCM 16-bit mono audio samples at given sample rate (e.g. 44100Hz or 22050Hz).
     */
    fun analyzePcmData(samples: ShortArray, sampleRate: Int = 44100): VoiceAnalysisResult {
        if (samples.isEmpty()) {
            return defaultResult()
        }

        // 1. Calculate RMS energy to ensure voiced speech presence
        var sumSquares = 0.0
        for (s in samples) {
            val normalized = s / 32768.0
            sumSquares += normalized * normalized
        }
        val rms = sqrt(sumSquares / samples.size).toFloat()

        // 2. Pitch Detection via Windowed Autocorrelation on a voiced segment
        val pitchHz = detectPitchAutocorrelation(samples, sampleRate)

        // 3. Spectral Brightness (Zero-Crossing Rate as an efficient proxy)
        var zeroCrossings = 0
        for (i in 1 until samples.size) {
            if ((samples[i] >= 0 && samples[i - 1] < 0) || (samples[i] < 0 && samples[i - 1] >= 0)) {
                zeroCrossings++
            }
        }
        val zcr = zeroCrossings.toFloat() / samples.size // Typically 0.02 - 0.25 for voice

        // 4. Characterize Vocal Tract
        val (category, tractType, geminiVoice) = when {
            pitchHz < 125f -> Triple("Deep Baritone", "Baritone", "Charon")
            pitchHz < 175f -> Triple("Tenor", "Tenor", "Puck")
            pitchHz < 235f -> Triple("Warm Alto", "Alto", "Kore")
            else -> Triple("Bright Soprano", "Soprano", "Aoede")
        }

        // 5. Compute DSP Clone Parameters
        // Neutral reference user voice is typically around 160Hz
        val neutralReferenceHz = 160.0f
        val pitchRatio = (pitchHz / neutralReferenceHz).coerceIn(0.5f, 2.5f)
        val pitchShift = (12.0f * (ln(pitchRatio.toDouble()) / ln(2.0))).toFloat()
            .coerceIn(-12.0f, 12.0f)

        // Formant shift is vocal tract length scaling (~ pitchShift power 0.3)
        val formantShift = pitchRatio.pow(0.35f).coerceIn(0.65f, 1.55f)

        val warmth = when {
            pitchHz < 140f -> 0.55f + (140f - pitchHz) / 300f
            zcr > 0.15f -> 0.25f
            else -> 0.35f
        }.coerceIn(0.1f, 0.85f)

        val resonance = (0.4f + (1.0f - (pitchHz / 400f)) * 0.3f).coerceIn(0.3f, 0.8f)
        val breathiness = if (zcr > 0.18f && rms < 0.15f) 0.45f else 0.08f
        val robotize = 0.0f

        val personaPrompt = buildPersonaPrompt(category, pitchHz, zcr, warmth)

        return VoiceAnalysisResult(
            detectedPitchHz = pitchHz,
            pitchCategory = category,
            recommendedPitchShift = (pitchShift * 10f).toInt() / 10f,
            recommendedFormantShift = (formantShift * 100f).toInt() / 100f,
            recommendedWarmth = (warmth * 100f).toInt() / 100f,
            recommendedResonance = (resonance * 100f).toInt() / 100f,
            recommendedBreathiness = breathiness,
            recommendedRobotize = robotize,
            suggestedGeminiVoice = geminiVoice,
            suggestedPersonaPrompt = personaPrompt,
            spectralBrightness = zcr,
            averageRms = rms
        )
    }

    private fun detectPitchAutocorrelation(samples: ShortArray, sampleRate: Int): Float {
        // Voice pitch is between 65 Hz (deep bass) and 450 Hz (high soprano)
        val minPeriod = sampleRate / 450
        val maxPeriod = sampleRate / 65

        val windowSize = min(samples.size / 2, sampleRate / 10) // ~100ms window
        if (windowSize <= maxPeriod) return 160.0f

        // Find the segment with the highest energy
        var bestStart = 0
        var maxEnergy = 0.0
        val step = max(1, (samples.size - windowSize) / 8)
        var i = 0
        while (i < samples.size - windowSize) {
            var energy = 0.0
            for (j in 0 until min(512, windowSize)) {
                val s = samples[i + j] / 32768.0
                energy += s * s
            }
            if (energy > maxEnergy) {
                maxEnergy = energy
                bestStart = i
            }
            i += step
        }

        if (maxEnergy < 0.0001) return 160.0f // Silent/unvoiced

        // Autocorrelation within the best window
        var bestLag = 0
        var maxCorr = -1.0
        for (lag in minPeriod..min(maxPeriod, windowSize - 1)) {
            var corr = 0.0
            for (j in 0 until (windowSize - lag)) {
                val s1 = samples[bestStart + j] / 32768.0
                val s2 = samples[bestStart + j + lag] / 32768.0
                corr += s1 * s2
            }
            if (corr > maxCorr) {
                maxCorr = corr
                bestLag = lag
            }
        }

        if (bestLag <= 0) return 160.0f
        return (sampleRate.toFloat() / bestLag).coerceIn(65.0f, 450.0f)
    }

    private fun buildPersonaPrompt(category: String, pitchHz: Float, zcr: Float, warmth: Float): String {
        val pitchDesc = when {
            pitchHz < 120f -> "very low fundamental pitch and deep chest resonance"
            pitchHz < 160f -> "mellow, grounded baritone register"
            pitchHz < 220f -> "clear, balanced conversational tone"
            else -> "bright, elevated pitch and expressive soprano range"
        }
        val timbre = if (warmth > 0.45f) "warm, harmonic acoustic richness" else "crisp, articulate presence"
        return "Speak with $pitchDesc, $timbre, matching the exact rhythm, cadence, and vocal styling of the reference cloned voice."
    }

    private fun defaultResult(): VoiceAnalysisResult {
        return VoiceAnalysisResult(
            detectedPitchHz = 160.0f,
            pitchCategory = "Neutral Conversational",
            recommendedPitchShift = 0.0f,
            recommendedFormantShift = 1.0f,
            recommendedWarmth = 0.3f,
            recommendedResonance = 0.5f,
            recommendedBreathiness = 0.05f,
            recommendedRobotize = 0.0f,
            suggestedGeminiVoice = "Puck",
            suggestedPersonaPrompt = "Speak with natural clarity and balanced resonance.",
            spectralBrightness = 0.1f,
            averageRms = 0.1f
        )
    }
}
