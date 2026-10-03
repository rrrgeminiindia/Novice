package com.example.data.model

import androidx.room.Entity
import androidx.room.PrimaryKey
import java.util.UUID

@Entity(tableName = "voice_profiles")
data class VoiceProfile(
    @PrimaryKey
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val description: String = "",
    val category: String = "Custom", // "Archetype", "Custom", "AI Clone"
    val avatarColorHex: Long = 0xFF6366F1,
    // DSP Voice Characteristics
    val pitchShiftSemitones: Float = 0.0f, // -12.0 to +12.0
    val formantShift: Float = 1.0f, // 0.6 (giant/deep) to 1.6 (child/soprano)
    val warmth: Float = 0.2f, // Harmonic distortion/body 0.0 to 1.0
    val resonance: Float = 0.5f, // Filter resonance 0.0 to 1.0
    val breathiness: Float = 0.0f, // Whispering/air 0.0 to 1.0
    val robotize: Float = 0.0f, // Ring-mod / robotic 0.0 to 1.0
    val speechRate: Float = 1.0f, // 0.6 to 1.8
    // Acoustic Analysis Data
    val detectedPitchHz: Float = 160.0f,
    val vocalTractType: String = "Neutral", // "Baritone", "Tenor", "Alto", "Soprano", "Synthetic"
    val sampleDurationMs: Long = 0L,
    val sampleFilePath: String? = null,
    // AI TTS Persona
    val geminiVoiceName: String = "Puck", // Puck, Charon, Kore, Fenrir, Aoede
    val personaPrompt: String = "Speak with standard natural inflection.",
    val isFavorite: Boolean = false,
    val isSystemPreset: Boolean = false,
    val createdAt: Long = System.currentTimeMillis()
)
