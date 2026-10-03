package com.example.audio

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaRecorder
import android.os.Process
import com.example.data.model.VoiceProfile
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File
import java.io.FileOutputStream
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

class VoiceDspEngine {

    companion object {
        const val SAMPLE_RATE = 44100
        const val BUFFER_SIZE = 1024
        private const val GRAIN_SIZE = 1764 // ~40ms at 44.1kHz
        private const val DELAY_BUFFER_SIZE = 8192
    }

    private val isRunning = AtomicBoolean(false)
    private var audioThread: Thread? = null

    // Audio hardware components
    private var audioRecord: AudioRecord? = null
    private var audioTrack: AudioTrack? = null

    // Real-time parameters (atomic / volatile for thread-safety)
    @Volatile var pitchShiftSemitones: Float = 0.0f
    @Volatile var formantShift: Float = 1.0f
    @Volatile var warmth: Float = 0.2f
    @Volatile var resonance: Float = 0.5f
    @Volatile var breathiness: Float = 0.0f
    @Volatile var robotize: Float = 0.0f
    @Volatile var inputGain: Float = 1.0f
    @Volatile var outputGain: Float = 1.0f
    @Volatile var noiseGateThreshold: Float = 0.015f
    @Volatile var isRecordOutputEnabled: Boolean = false

    private var outputRecordFile: File? = null
    private var outputRecordStream: FileOutputStream? = null
    private var recordedByteCount: Long = 0

    // Observables for UI Visualizer
    private val _liveRms = MutableStateFlow(0f)
    val liveRms: StateFlow<Float> = _liveRms.asStateFlow()

    private val _liveWaveform = MutableStateFlow(FloatArray(32))
    val liveWaveform: StateFlow<FloatArray> = _liveWaveform.asStateFlow()

    private val _isEngineActive = MutableStateFlow(false)
    val isEngineActive: StateFlow<Boolean> = _isEngineActive.asStateFlow()

    private val _engineError = MutableStateFlow<String?>(null)
    val engineError: StateFlow<String?> = _engineError.asStateFlow()

    fun applyVoiceProfile(profile: VoiceProfile) {
        pitchShiftSemitones = profile.pitchShiftSemitones
        formantShift = profile.formantShift
        warmth = profile.warmth
        resonance = profile.resonance
        breathiness = profile.breathiness
        robotize = profile.robotize
    }

    @SuppressLint("MissingPermission")
    fun start(outputCaptureFile: File? = null): Boolean {
        if (isRunning.get()) return true

        try {
            val minRecordBuf = AudioRecord.getMinBufferSize(
                SAMPLE_RATE,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            )
            val recordBufSize = max(minRecordBuf, BUFFER_SIZE * 4)

            audioRecord = AudioRecord(
                MediaRecorder.AudioSource.MIC,
                SAMPLE_RATE,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                recordBufSize
            )

            if (audioRecord?.state != AudioRecord.STATE_INITIALIZED) {
                _engineError.value = "Failed to initialize AudioRecord (Mic access issue)"
                stop()
                return false
            }

            val minTrackBuf = AudioTrack.getMinBufferSize(
                SAMPLE_RATE,
                AudioFormat.CHANNEL_OUT_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            )
            val trackBufSize = max(minTrackBuf, BUFFER_SIZE * 4)

            val audioAttributes = android.media.AudioAttributes.Builder()
                .setUsage(android.media.AudioAttributes.USAGE_MEDIA)
                .setContentType(android.media.AudioAttributes.CONTENT_TYPE_SPEECH)
                .build()

            val audioFormat = AudioFormat.Builder()
                .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                .setSampleRate(SAMPLE_RATE)
                .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                .build()

            audioTrack = AudioTrack.Builder()
                .setAudioAttributes(audioAttributes)
                .setAudioFormat(audioFormat)
                .setBufferSizeInBytes(trackBufSize)
                .setTransferMode(AudioTrack.MODE_STREAM)
                .build()

            if (audioTrack?.state != AudioTrack.STATE_INITIALIZED) {
                _engineError.value = "Failed to initialize AudioTrack (Audio output issue)"
                stop()
                return false
            }

            // Setup recording if requested
            if (outputCaptureFile != null) {
                outputRecordFile = outputCaptureFile
                outputRecordStream = FileOutputStream(outputCaptureFile)
                writeWavHeaderPlaceholder(outputRecordStream!!)
                recordedByteCount = 0
                isRecordOutputEnabled = true
            } else {
                isRecordOutputEnabled = false
            }

            isRunning.set(true)
            audioRecord?.startRecording()
            audioTrack?.play()
            _isEngineActive.value = true
            _engineError.value = null

            audioThread = Thread({ runAudioLoop() }, "VoiceCloneDspThread")
            audioThread?.start()
            return true
        } catch (e: Exception) {
            _engineError.value = "Error starting DSP engine: ${e.message}"
            stop()
            return false
        }
    }

    fun stop() {
        isRunning.set(false)
        try {
            audioThread?.join(500)
        } catch (_: Exception) {}
        audioThread = null

        try {
            audioRecord?.stop()
            audioRecord?.release()
        } catch (_: Exception) {}
        audioRecord = null

        try {
            audioTrack?.stop()
            audioTrack?.release()
        } catch (_: Exception) {}
        audioTrack = null

        // Finalize recorded WAV file if active
        finalizeWavFile()

        _isEngineActive.value = false
        _liveRms.value = 0f
        _liveWaveform.value = FloatArray(32)
    }

    private fun runAudioLoop() {
        Process.setThreadPriority(Process.THREAD_PRIORITY_URGENT_AUDIO)

        val inBuffer = ShortArray(BUFFER_SIZE)
        val outBuffer = ShortArray(BUFFER_SIZE)

        // DSP state buffers
        val delayBuffer = FloatArray(DELAY_BUFFER_SIZE)
        var writeIndex = 0

        // Granular pitch shifter phase pointers
        var grainPhase1 = 0f
        var grainPhase2 = GRAIN_SIZE * 0.5f

        // Biquad formant filter state
        var x1 = 0f; var x2 = 0f
        var y1 = 0f; var y2 = 0f

        // Robotic ring mod phase
        var robotPhase = 0.0

        // Breathiness pseudo-noise seed
        var noiseSeed = 1234567

        var frameCounter = 0

        while (isRunning.get()) {
            val samplesRead = audioRecord?.read(inBuffer, 0, BUFFER_SIZE) ?: -1
            if (samplesRead <= 0) continue

            // 1. Calculate input energy & Noise Gate
            var sumSquare = 0.0
            for (i in 0 until samplesRead) {
                val s = (inBuffer[i] / 32768.0f) * inputGain
                sumSquare += s * s
            }
            val rms = sqrt(sumSquare / samplesRead).toFloat()

            // Update UI telemetry at ~30Hz
            frameCounter++
            if (frameCounter % 2 == 0) {
                _liveRms.value = rms
                val waveSnap = FloatArray(32)
                val step = max(1, samplesRead / 32)
                for (k in 0 until 32) {
                    val idx = min(k * step, samplesRead - 1)
                    waveSnap[k] = (inBuffer[idx] / 32768.0f)
                }
                _liveWaveform.value = waveSnap
            }

            val gateActive = rms < noiseGateThreshold

            // Pitch shift scale factor: 2^(semitones / 12)
            val pitchRatio = 2.0.pow((pitchShiftSemitones / 12.0).toDouble()).toFloat()

            // Formant filter coefficients (Resonant peak filter tuned to vocal tract shift)
            val centerFreq = (1000f * formantShift).coerceIn(200f, 6000f)
            val omega = (2.0 * PI * centerFreq / SAMPLE_RATE).toFloat()
            val alpha = (sin(omega.toDouble()) / (2.0 * (0.8f + resonance * 1.5f))).toFloat()
            val cosOmega = cos(omega.toDouble()).toFloat()

            val b0 = 1.0f + alpha * (0.5f + resonance)
            val b1 = -2.0f * cosOmega
            val b2 = 1.0f - alpha * (0.5f + resonance)
            val a0 = 1.0f + alpha
            val a1 = -2.0f * cosOmega
            val a2 = 1.0f - alpha

            for (i in 0 until samplesRead) {
                if (gateActive) {
                    outBuffer[i] = 0
                    continue
                }

                val inputSample = (inBuffer[i] / 32768.0f) * inputGain

                // Write into circular delay buffer
                delayBuffer[writeIndex] = inputSample

                // Granular Pitch Shifter
                grainPhase1 += (1.0f - pitchRatio)
                if (grainPhase1 >= GRAIN_SIZE) grainPhase1 -= GRAIN_SIZE
                if (grainPhase1 < 0) grainPhase1 += GRAIN_SIZE

                grainPhase2 += (1.0f - pitchRatio)
                if (grainPhase2 >= GRAIN_SIZE) grainPhase2 -= GRAIN_SIZE
                if (grainPhase2 < 0) grainPhase2 += GRAIN_SIZE

                // Window weights (Hann window)
                val w1 = 0.5f * (1.0f - cos(2.0 * PI * grainPhase1 / GRAIN_SIZE)).toFloat()
                val w2 = 0.5f * (1.0f - cos(2.0 * PI * grainPhase2 / GRAIN_SIZE)).toFloat()

                // Read delay samples with linear interpolation
                val readPos1 = (writeIndex - grainPhase1 + DELAY_BUFFER_SIZE) % DELAY_BUFFER_SIZE
                val readPos2 = (writeIndex - grainPhase2 + DELAY_BUFFER_SIZE) % DELAY_BUFFER_SIZE

                val s1 = delayBuffer[readPos1.toInt()]
                val s2 = delayBuffer[readPos2.toInt()]

                var processed = s1 * w1 + s2 * w2

                // Advance write index
                writeIndex = (writeIndex + 1) % DELAY_BUFFER_SIZE

                // 2. Formant Shaping via Resonant Biquad Filter
                val filtered = (b0 / a0) * processed + (b1 / a0) * x1 + (b2 / a0) * x2 - (a1 / a0) * y1 - (a2 / a0) * y2
                x2 = x1
                x1 = processed
                y2 = y1
                y1 = filtered
                processed = (filtered * 0.7f + processed * 0.3f)

                // 3. Harmonic Warmth / Tube Saturation
                if (warmth > 0.05f) {
                    val drive = 1.0f + warmth * 1.8f
                    val saturated = processed * drive
                    // Soft cubic clipper: x - 0.2 * x^3
                    processed = (saturated - 0.22f * saturated * saturated * saturated).coerceIn(-1.0f, 1.0f)
                }

                // 4. Robotic Ring Modulation
                if (robotize > 0.05f) {
                    val carrier = sin(robotPhase).toFloat()
                    robotPhase += (2.0 * PI * 140.0 / SAMPLE_RATE)
                    if (robotPhase > 2.0 * PI) robotPhase -= 2.0 * PI
                    processed = processed * (1.0f - robotize) + (processed * carrier) * robotize
                }

                // 5. Breathiness (Air texture)
                if (breathiness > 0.05f) {
                    noiseSeed = (noiseSeed * 1103515245 + 12345) and 0x7fffffff
                    val whiteNoise = (noiseSeed / 1073741824.0f) - 1.0f
                    val noiseComponent = whiteNoise * breathiness * abs(processed) * 0.25f
                    processed += noiseComponent
                }

                // 6. Master Output Gain & Limiter
                val finalSample = (processed * outputGain).coerceIn(-0.98f, 0.98f)
                outBuffer[i] = (finalSample * 32767.0f).toInt().toShort()
            }

            // Write to AudioTrack
            audioTrack?.write(outBuffer, 0, samplesRead)

            // Save to output file if recording
            if (isRecordOutputEnabled && outputRecordStream != null) {
                try {
                    val byteBuf = ByteArray(samplesRead * 2)
                    ByteBuffer.wrap(byteBuf).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().put(outBuffer, 0, samplesRead)
                    outputRecordStream?.write(byteBuf)
                    recordedByteCount += byteBuf.size
                } catch (_: Exception) {}
            }
        }
    }

    private fun writeWavHeaderPlaceholder(out: FileOutputStream) {
        // Write 44 blank header bytes, which will be filled on stop
        val emptyHeader = ByteArray(44)
        out.write(emptyHeader)
    }

    private fun finalizeWavFile() {
        val file = outputRecordFile ?: return
        try {
            outputRecordStream?.flush()
            outputRecordStream?.close()
        } catch (_: Exception) {}
        outputRecordStream = null

        try {
            val totalAudioLen = recordedByteCount
            val totalDataLen = totalAudioLen + 36
            val byteRate = (SAMPLE_RATE * 1 * 16 / 8).toLong()

            val raf = RandomAccessFile(file, "rw")
            raf.seek(0)
            val header = ByteArray(44)
            val bb = ByteBuffer.wrap(header).order(ByteOrder.LITTLE_ENDIAN)

            bb.put("RIFF".toByteArray())
            bb.putInt(totalDataLen.toInt())
            bb.put("WAVE".toByteArray())
            bb.put("fmt ".toByteArray())
            bb.putInt(16) // Subchunk1Size (16 for PCM)
            bb.putShort(1) // AudioFormat (1 for PCM)
            bb.putShort(1) // NumChannels (1 mono)
            bb.putInt(SAMPLE_RATE)
            bb.putInt(byteRate.toInt())
            bb.putShort((1 * 16 / 8).toShort()) // BlockAlign
            bb.putShort(16) // BitsPerSample
            bb.put("data".toByteArray())
            bb.putInt(totalAudioLen.toInt())

            raf.write(header)
            raf.close()
        } catch (_: Exception) {}
        outputRecordFile = null
    }
}
