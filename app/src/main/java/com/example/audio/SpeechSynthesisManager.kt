package com.example.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import android.util.Base64
import com.example.BuildConfig
import com.example.data.model.VoiceProfile
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.math.pow

class SpeechSynthesisManager(private val context: Context) : TextToSpeech.OnInitListener {

    private var textToSpeech: TextToSpeech? = null
    private var isTtsInitialized = false

    private val _isSpeaking = MutableStateFlow(false)
    val isSpeaking: StateFlow<Boolean> = _isSpeaking.asStateFlow()

    private val _lastSpokenText = MutableStateFlow("")
    val lastSpokenText: StateFlow<String> = _lastSpokenText.asStateFlow()

    private val _synthesisMode = MutableStateFlow("Local TTS + Cloned Pitch Engine")
    val synthesisMode: StateFlow<String> = _synthesisMode.asStateFlow()

    private val _synthesisError = MutableStateFlow<String?>(null)
    val synthesisError: StateFlow<String?> = _synthesisError.asStateFlow()

    private val okHttpClient = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build()

    init {
        textToSpeech = TextToSpeech(context.applicationContext, this)
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            isTtsInitialized = true
            textToSpeech?.language = Locale.getDefault()
            textToSpeech?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) {
                    _isSpeaking.value = true
                }
                override fun onDone(utteranceId: String?) {
                    _isSpeaking.value = false
                }
                override fun onError(utteranceId: String?) {
                    _isSpeaking.value = false
                }
            })
        }
    }

    fun speak(text: String, profile: VoiceProfile, coroutineScope: CoroutineScope, preferGeminiAi: Boolean = true) {
        if (text.isBlank()) return
        _lastSpokenText.value = text
        _synthesisError.value = null

        val apiKey = try { BuildConfig.GEMINI_API_KEY } catch (_: Exception) { "" }

        if (preferGeminiAi && !apiKey.isNullOrBlank() && apiKey != "MY_GEMINI_API_KEY") {
            _synthesisMode.value = "Gemini AI Audio Engine (${profile.geminiVoiceName})"
            coroutineScope.launch {
                val success = generateAndPlayGeminiTts(text, profile, apiKey)
                if (!success) {
                    // Fallback to local pitch-tuned TTS
                    _synthesisMode.value = "Local Pitch & Formant Engine (Fallback)"
                    speakWithLocalEngine(text, profile)
                }
            }
        } else {
            _synthesisMode.value = "Local Pitch & Formant Engine"
            speakWithLocalEngine(text, profile)
        }
    }

    private fun speakWithLocalEngine(text: String, profile: VoiceProfile) {
        if (!isTtsInitialized || textToSpeech == null) {
            _synthesisError.value = "Local Speech Engine initializing..."
            return
        }

        // Calculate pitch multiplier: 2^(semitones / 12)
        // Default TTS pitch is 1.0. Valid range ~0.5 to 2.0
        val pitchMultiplier = 2.0.pow((profile.pitchShiftSemitones / 12.0).toDouble()).toFloat()
            .coerceIn(0.5f, 2.0f)

        val rate = profile.speechRate.coerceIn(0.6f, 1.8f)

        textToSpeech?.setPitch(pitchMultiplier)
        textToSpeech?.setSpeechRate(rate)

        // Try to pick a matching gender/timbre voice if engine supports it
        val voices = textToSpeech?.voices
        if (!voices.isNullOrEmpty()) {
            val matchingVoice = voices.firstOrNull { voice ->
                val name = voice.name.lowercase()
                when (profile.vocalTractType) {
                    "Baritone" -> name.contains("male") || name.contains("en-us-x-sfg") || name.contains("deep")
                    "Soprano" -> name.contains("female") || name.contains("high")
                    else -> false
                }
            }
            if (matchingVoice != null) {
                textToSpeech?.voice = matchingVoice
            }
        }

        val params = Bundle().apply {
            putString(TextToSpeech.Engine.KEY_PARAM_UTTERANCE_ID, "VoiceCloneUtterance_${System.currentTimeMillis()}")
        }

        _isSpeaking.value = true
        textToSpeech?.speak(text, TextToSpeech.QUEUE_FLUSH, params, "VoiceCloneUtterance")
    }

    private suspend fun generateAndPlayGeminiTts(text: String, profile: VoiceProfile, apiKey: String): Boolean =
        withContext(Dispatchers.IO) {
            try {
                _isSpeaking.value = true

                val url = "https://generativelanguage.googleapis.com/v1beta/models/gemini-2.5-flash-preview-tts:generateContent?key=$apiKey"

                val promptWithPersona = if (profile.personaPrompt.isNotBlank()) {
                    "[Instruction: ${profile.personaPrompt}] $text"
                } else {
                    text
                }

                val jsonBody = JSONObject().apply {
                    put("contents", JSONArray().apply {
                        put(JSONObject().apply {
                            put("parts", JSONArray().apply {
                                put(JSONObject().put("text", promptWithPersona))
                            })
                        })
                    })
                    put("generationConfig", JSONObject().apply {
                        put("responseModalities", JSONArray().apply {
                            put("AUDIO")
                        })
                        put("speechConfig", JSONObject().apply {
                            put("voiceConfig", JSONObject().apply {
                                put("prebuiltVoiceConfig", JSONObject().apply {
                                    put("voiceName", profile.geminiVoiceName)
                                })
                            })
                        })
                    })
                }

                val reqBody = jsonBody.toString().toRequestBody("application/json".toMediaType())
                val request = Request.Builder()
                    .url(url)
                    .post(reqBody)
                    .build()

                val response = okHttpClient.newCall(request).execute()
                if (!response.isSuccessful) {
                    return@withContext false
                }

                val respStr = response.body?.string() ?: return@withContext false
                val respJson = JSONObject(respStr)

                val candidates = respJson.optJSONArray("candidates") ?: return@withContext false
                if (candidates.length() == 0) return@withContext false

                val parts = candidates.getJSONObject(0)
                    .optJSONObject("content")
                    ?.optJSONArray("parts") ?: return@withContext false

                var audioBase64: String? = null
                var mimeType: String? = null

                for (i in 0 until parts.length()) {
                    val part = parts.getJSONObject(i)
                    if (part.has("inlineData")) {
                        val inline = part.getJSONObject("inlineData")
                        audioBase64 = inline.optString("data")
                        mimeType = inline.optString("mimeType")
                        break
                    }
                }

                if (audioBase64.isNullOrEmpty()) return@withContext false

                val audioBytes = Base64.decode(audioBase64, Base64.DEFAULT)
                playRawPcmOrAudio(audioBytes, mimeType ?: "audio/mp3")
                true
            } catch (e: Exception) {
                _synthesisError.value = "Gemini TTS error: ${e.message}"
                false
            } finally {
                _isSpeaking.value = false
            }
        }

    private fun playRawPcmOrAudio(audioBytes: ByteArray, mimeType: String) {
        try {
            // Usually 24000Hz PCM 16bit MONO from Gemini Audio
            val sampleRate = 24000
            val track = AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(sampleRate)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build()
                )
                .setBufferSizeInBytes(audioBytes.size)
                .setTransferMode(AudioTrack.MODE_STATIC)
                .build()

            track.write(audioBytes, 0, audioBytes.size)
            track.play()

            // Wait until played
            val durationMs = (audioBytes.size * 1000L) / (sampleRate * 2)
            Thread.sleep(durationMs + 200)
            track.release()
        } catch (_: Exception) {}
    }

    fun stopSpeaking() {
        try {
            textToSpeech?.stop()
        } catch (_: Exception) {}
        _isSpeaking.value = false
    }

    fun shutdown() {
        stopSpeaking()
        try {
            textToSpeech?.shutdown()
        } catch (_: Exception) {}
        textToSpeech = null
    }
}
