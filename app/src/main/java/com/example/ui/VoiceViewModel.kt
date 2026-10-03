package com.example.ui

import android.app.Application
import android.content.Context
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.audio.AcousticAnalyzer
import com.example.audio.AudioRecordHelper
import com.example.audio.LiveSpeechRecognizer
import com.example.audio.SpeechSynthesisManager
import com.example.audio.VoiceAnalysisResult
import com.example.audio.VoiceDspEngine
import com.example.data.local.VoiceDatabase
import com.example.data.model.VoiceProfile
import com.example.data.repository.VoiceRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

enum class CloneWizardStep {
    READY_TO_RECORD,
    RECORDING,
    ANALYZING,
    REVIEW_AND_SAVE,
    SUCCESS
}

class VoiceViewModel(application: Application) : AndroidViewModel(application) {

    private val repository: VoiceRepository
    val dspEngine = VoiceDspEngine()
    val recordHelper = AudioRecordHelper(application)
    val speechManager = SpeechSynthesisManager(application)
    val liveRecognizer = LiveSpeechRecognizer(application)

    val allProfiles: StateFlow<List<VoiceProfile>>

    private val _selectedProfile = MutableStateFlow<VoiceProfile?>(null)
    val selectedProfile: StateFlow<VoiceProfile?> = _selectedProfile.asStateFlow()

    // Clone Studio State
    private val _cloneStep = MutableStateFlow(CloneWizardStep.READY_TO_RECORD)
    val cloneStep: StateFlow<CloneWizardStep> = _cloneStep.asStateFlow()

    private val _analysisResult = MutableStateFlow<VoiceAnalysisResult?>(null)
    val analysisResult: StateFlow<VoiceAnalysisResult?> = _analysisResult.asStateFlow()

    private val _cloneNameInput = MutableStateFlow("")
    val cloneNameInput: StateFlow<String> = _cloneNameInput.asStateFlow()

    private var currentRecordedFile: File? = null
    private var recordedSamplesCache: ShortArray? = null

    // Real-Time Mic Passthrough Flags
    private val _isRecordingLiveOutput = MutableStateFlow(false)
    val isRecordingLiveOutput: StateFlow<Boolean> = _isRecordingLiveOutput.asStateFlow()

    private val _lastSavedAudioPath = MutableStateFlow<String?>(null)
    val lastSavedAudioPath: StateFlow<String?> = _lastSavedAudioPath.asStateFlow()

    private val _headphonesNoticeDismissed = MutableStateFlow(false)
    val headphonesNoticeDismissed: StateFlow<Boolean> = _headphonesNoticeDismissed.asStateFlow()

    // Text to Speech Input
    val ttsInput = MutableStateFlow("Hello! This is my newly cloned voice speaking in real-time.")
    private val _autoSpeakRecognized = MutableStateFlow(true)
    val autoSpeakRecognized: StateFlow<Boolean> = _autoSpeakRecognized.asStateFlow()

    init {
        val dao = VoiceDatabase.getDatabase(application).voiceProfileDao()
        repository = VoiceRepository(dao)
        allProfiles = repository.allProfiles.stateIn(
            viewModelScope,
            SharingStarted.Eagerly,
            emptyList()
        )

        viewModelScope.launch {
            repository.initializePresetsIfEmpty()
        }

        // Default selected profile when list loads
        viewModelScope.launch {
            allProfiles.collect { profiles ->
                if (_selectedProfile.value == null && profiles.isNotEmpty()) {
                    selectProfile(profiles.first())
                }
            }
        }

        // Connect Speech Recognizer to Speech Manager
        liveRecognizer.onSpeechRecognizedCallback = { text ->
            if (_autoSpeakRecognized.value && text.isNotBlank()) {
                val profile = _selectedProfile.value
                if (profile != null) {
                    speechManager.speak(text, profile, viewModelScope)
                }
            }
        }
    }

    fun selectProfile(profile: VoiceProfile) {
        _selectedProfile.value = profile
        dspEngine.applyVoiceProfile(profile)
    }

    fun setHeadphonesNoticeDismissed(dismissed: Boolean) {
        _headphonesNoticeDismissed.value = dismissed
    }

    fun setAutoSpeakRecognized(enabled: Boolean) {
        _autoSpeakRecognized.value = enabled
    }

    // --- Live DSP Controls ---

    fun toggleLiveChanger(): Boolean {
        if (dspEngine.isEngineActive.value) {
            dspEngine.stop()
            _isRecordingLiveOutput.value = false
            return false
        } else {
            val profile = _selectedProfile.value
            if (profile != null) {
                dspEngine.applyVoiceProfile(profile)
            }
            return dspEngine.start()
        }
    }

    fun toggleRecordLiveOutput(context: Context) {
        if (_isRecordingLiveOutput.value) {
            dspEngine.stop()
            _isRecordingLiveOutput.value = false
        } else {
            val audioDir = File(context.filesDir, "recordings").apply { mkdirs() }
            val file = File(audioDir, "live_clone_${System.currentTimeMillis()}.wav")
            _lastSavedAudioPath.value = file.absolutePath
            val started = dspEngine.start(outputCaptureFile = file)
            _isRecordingLiveOutput.value = started
        }
    }

    fun updatePitchShift(semitones: Float) {
        dspEngine.pitchShiftSemitones = semitones
        _selectedProfile.value = _selectedProfile.value?.copy(pitchShiftSemitones = semitones)
    }

    fun updateFormantShift(shift: Float) {
        dspEngine.formantShift = shift
        _selectedProfile.value = _selectedProfile.value?.copy(formantShift = shift)
    }

    fun updateWarmth(warmth: Float) {
        dspEngine.warmth = warmth
        _selectedProfile.value = _selectedProfile.value?.copy(warmth = warmth)
    }

    fun updateResonance(resonance: Float) {
        dspEngine.resonance = resonance
        _selectedProfile.value = _selectedProfile.value?.copy(resonance = resonance)
    }

    fun updateRobotize(robotize: Float) {
        dspEngine.robotize = robotize
        _selectedProfile.value = _selectedProfile.value?.copy(robotize = robotize)
    }

    fun updateInputGain(gain: Float) {
        dspEngine.inputGain = gain
    }

    fun updateOutputGain(gain: Float) {
        dspEngine.outputGain = gain
    }

    fun updateNoiseGate(threshold: Float) {
        dspEngine.noiseGateThreshold = threshold
    }

    // --- Clone Studio Controls ---

    fun startRecordingClone(context: Context) {
        val sampleDir = File(context.filesDir, "clone_samples").apply { mkdirs() }
        val sampleFile = File(sampleDir, "clone_sample_${System.currentTimeMillis()}.wav")
        currentRecordedFile = sampleFile
        val success = recordHelper.startRecording(sampleFile)
        if (success) {
            _cloneStep.value = CloneWizardStep.RECORDING
        }
    }

    fun stopAndAnalyzeClone() {
        val samples = recordHelper.stopRecording()
        recordedSamplesCache = samples
        _cloneStep.value = CloneWizardStep.ANALYZING

        viewModelScope.launch(Dispatchers.Default) {
            val result = AcousticAnalyzer.analyzePcmData(samples)
            withContext(Dispatchers.Main) {
                _analysisResult.value = result
                _cloneNameInput.value = "${result.pitchCategory} Clone"
                _cloneStep.value = CloneWizardStep.REVIEW_AND_SAVE
            }
        }
    }

    fun playRecordedSample() {
        currentRecordedFile?.let {
            recordHelper.playSample(it)
        }
    }

    fun stopPlaybackSample() {
        recordHelper.stopPlayback()
    }

    fun updateCloneNameInput(name: String) {
        _cloneNameInput.value = name
    }

    fun saveClonedVoice(customName: String) {
        val analysis = _analysisResult.value ?: return
        val finalName = if (customName.isNotBlank()) customName else "${analysis.pitchCategory} Clone"

        val profile = VoiceProfile(
            name = finalName,
            description = "Cloned vocal profile from reference recording with ${analysis.detectedPitchHz.toInt()}Hz base pitch.",
            category = "AI Clone",
            avatarColorHex = 0xFFEC4899,
            pitchShiftSemitones = analysis.recommendedPitchShift,
            formantShift = analysis.recommendedFormantShift,
            warmth = analysis.recommendedWarmth,
            resonance = analysis.recommendedResonance,
            breathiness = analysis.recommendedBreathiness,
            robotize = analysis.recommendedRobotize,
            speechRate = 1.0f,
            detectedPitchHz = analysis.detectedPitchHz,
            vocalTractType = analysis.pitchCategory,
            sampleDurationMs = recordHelper.recordedDurationMs.value,
            sampleFilePath = currentRecordedFile?.absolutePath,
            geminiVoiceName = analysis.suggestedGeminiVoice,
            personaPrompt = analysis.suggestedPersonaPrompt,
            isSystemPreset = false
        )

        viewModelScope.launch {
            repository.saveProfile(profile)
            selectProfile(profile)
            _cloneStep.value = CloneWizardStep.SUCCESS
        }
    }

    fun resetCloneWizard() {
        recordHelper.cleanUp()
        _cloneStep.value = CloneWizardStep.READY_TO_RECORD
        _analysisResult.value = null
        currentRecordedFile = null
        recordedSamplesCache = null
    }

    // --- Speech & TTS Controls ---

    fun speakCurrentTtsText(preferGemini: Boolean = true) {
        val text = ttsInput.value.trim()
        val profile = _selectedProfile.value ?: return
        speechManager.speak(text, profile, viewModelScope, preferGeminiAi = preferGemini)
    }

    fun speakPhrase(phrase: String) {
        ttsInput.value = phrase
        val profile = _selectedProfile.value ?: return
        speechManager.speak(phrase, profile, viewModelScope)
    }

    fun toggleContinuousSpeechToSpeech() {
        if (liveRecognizer.isListening.value) {
            liveRecognizer.stopListening()
        } else {
            liveRecognizer.startListening(continuous = true)
        }
    }

    fun deleteProfile(profile: VoiceProfile) {
        if (profile.isSystemPreset) return
        viewModelScope.launch {
            repository.deleteProfile(profile.id)
            if (_selectedProfile.value?.id == profile.id) {
                _selectedProfile.value = allProfiles.value.firstOrNull { it.id != profile.id }
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        dspEngine.stop()
        recordHelper.cleanUp()
        speechManager.shutdown()
        liveRecognizer.stopListening()
    }
}
