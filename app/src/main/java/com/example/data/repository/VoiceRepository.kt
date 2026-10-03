package com.example.data.repository

import com.example.data.local.VoiceProfileDao
import com.example.data.model.VoiceProfile
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first

class VoiceRepository(private val dao: VoiceProfileDao) {

    val allProfiles: Flow<List<VoiceProfile>> = dao.getAllProfiles()

    suspend fun initializePresetsIfEmpty() {
        val count = dao.getCount()
        if (count == 0) {
            val presets = listOf(
                VoiceProfile(
                    id = "preset_baritone",
                    name = "Titan Baritone",
                    description = "Deep cinematic movie trailer voice with authoritative acoustic bass resonance.",
                    category = "Archetype",
                    avatarColorHex = 0xFF4F46E5,
                    pitchShiftSemitones = -5.0f,
                    formantShift = 0.75f,
                    warmth = 0.6f,
                    resonance = 0.7f,
                    breathiness = 0.05f,
                    robotize = 0.0f,
                    speechRate = 0.92f,
                    detectedPitchHz = 105.0f,
                    vocalTractType = "Baritone",
                    geminiVoiceName = "Charon",
                    personaPrompt = "Speak in a very deep, rich, resonant cinematic baritone voice, pacing every word with gravitas.",
                    isSystemPreset = true
                ),
                VoiceProfile(
                    id = "preset_cyber",
                    name = "Cybernetic Android",
                    description = "Futuristic AI voice with synthetic harmonic modulation and clean presence.",
                    category = "Archetype",
                    avatarColorHex = 0xFF06B6D4,
                    pitchShiftSemitones = 1.0f,
                    formantShift = 1.05f,
                    warmth = 0.15f,
                    resonance = 0.4f,
                    breathiness = 0.0f,
                    robotize = 0.42f,
                    speechRate = 1.05f,
                    detectedPitchHz = 175.0f,
                    vocalTractType = "Synthetic",
                    geminiVoiceName = "Fenrir",
                    personaPrompt = "Speak like an ultra-smart, slightly robotic and futuristic synthetic artificial intelligence assistant.",
                    isSystemPreset = true
                ),
                VoiceProfile(
                    id = "preset_soprano",
                    name = "Pixie Soprano",
                    description = "Playful, bright, high-pitched voice suitable for animation and cartoons.",
                    category = "Archetype",
                    avatarColorHex = 0xFFEC4899,
                    pitchShiftSemitones = 6.0f,
                    formantShift = 1.42f,
                    warmth = 0.1f,
                    resonance = 0.35f,
                    breathiness = 0.1f,
                    robotize = 0.0f,
                    speechRate = 1.15f,
                    detectedPitchHz = 280.0f,
                    vocalTractType = "Soprano",
                    geminiVoiceName = "Aoede",
                    personaPrompt = "Speak in a cheerful, youthful, high-pitched, enthusiastic animated tone.",
                    isSystemPreset = true
                ),
                VoiceProfile(
                    id = "preset_vintage",
                    name = "Vintage 1940s Radio",
                    description = "Mid-century broadcast announcer with distinct vacuum tube warmth and phonograph timbre.",
                    category = "Archetype",
                    avatarColorHex = 0xFFD97706,
                    pitchShiftSemitones = -1.8f,
                    formantShift = 0.9f,
                    warmth = 0.85f,
                    resonance = 0.85f,
                    breathiness = 0.15f,
                    robotize = 0.0f,
                    speechRate = 1.1f,
                    detectedPitchHz = 140.0f,
                    vocalTractType = "Tenor",
                    geminiVoiceName = "Puck",
                    personaPrompt = "Speak like a fast-talking, charismatic 1940s vintage newsreel radio broadcaster.",
                    isSystemPreset = true
                ),
                VoiceProfile(
                    id = "preset_asmr",
                    name = "Velvet Whisper",
                    description = "Gentle, intimate near-field vocal whisper with breathy harmonics.",
                    category = "Archetype",
                    avatarColorHex = 0xFF8B5CF6,
                    pitchShiftSemitones = 1.2f,
                    formantShift = 1.1f,
                    warmth = 0.35f,
                    resonance = 0.45f,
                    breathiness = 0.75f,
                    robotize = 0.0f,
                    speechRate = 0.85f,
                    detectedPitchHz = 195.0f,
                    vocalTractType = "Alto",
                    geminiVoiceName = "Kore",
                    personaPrompt = "Speak in a gentle, calming, soft velvet whisper close to the microphone.",
                    isSystemPreset = true
                ),
                VoiceProfile(
                    id = "preset_podcaster",
                    name = "Broadcast Podcaster",
                    description = "Polished studio sound with articulate presence and balanced dynamic compression.",
                    category = "Archetype",
                    avatarColorHex = 0xFF10B981,
                    pitchShiftSemitones = -2.2f,
                    formantShift = 0.92f,
                    warmth = 0.45f,
                    resonance = 0.5f,
                    breathiness = 0.05f,
                    robotize = 0.0f,
                    speechRate = 1.0f,
                    detectedPitchHz = 135.0f,
                    vocalTractType = "Tenor",
                    geminiVoiceName = "Charon",
                    personaPrompt = "Speak like a professional podcast host, clear, friendly, engaging, and articulate.",
                    isSystemPreset = true
                )
            )
            dao.insertProfiles(presets)
        }
    }

    suspend fun saveProfile(profile: VoiceProfile) {
        dao.insertProfile(profile)
    }

    suspend fun deleteProfile(id: String) {
        dao.deleteById(id)
    }

    suspend fun getProfile(id: String): VoiceProfile? {
        return dao.getProfileById(id)
    }
}
