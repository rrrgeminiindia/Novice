package com.example.audio

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaPlayer
import android.media.MediaRecorder
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File
import java.io.FileOutputStream
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.max
import kotlin.math.sqrt

class AudioRecordHelper(private val context: Context) {

    companion object {
        const val SAMPLE_RATE = 44100
        const val BUFFER_SIZE = 2048
    }

    private val isRecording = AtomicBoolean(false)
    private var recordThread: Thread? = null
    private var audioRecord: AudioRecord? = null

    private var mediaPlayer: MediaPlayer? = null

    private val _recordingRms = MutableStateFlow(0f)
    val recordingRms: StateFlow<Float> = _recordingRms.asStateFlow()

    private val _recordedDurationMs = MutableStateFlow(0L)
    val recordedDurationMs: StateFlow<Long> = _recordedDurationMs.asStateFlow()

    private val _isRecordingActive = MutableStateFlow(false)
    val isRecordingActive: StateFlow<Boolean> = _isRecordingActive.asStateFlow()

    private val _isPlayingSample = MutableStateFlow(false)
    val isPlayingSample: StateFlow<Boolean> = _isPlayingSample.asStateFlow()

    private var currentOutputFile: File? = null
    private val recordedSamplesList = mutableListOf<Short>()

    @SuppressLint("MissingPermission")
    fun startRecording(targetFile: File): Boolean {
        if (isRecording.get()) return false

        stopPlayback()
        currentOutputFile = targetFile
        recordedSamplesList.clear()

        val minBuf = AudioRecord.getMinBufferSize(
            SAMPLE_RATE,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        )
        val bufSize = max(minBuf, BUFFER_SIZE * 2)

        try {
            audioRecord = AudioRecord(
                MediaRecorder.AudioSource.MIC,
                SAMPLE_RATE,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                bufSize
            )

            if (audioRecord?.state != AudioRecord.STATE_INITIALIZED) {
                return false
            }

            isRecording.set(true)
            audioRecord?.startRecording()
            _isRecordingActive.value = true
            _recordedDurationMs.value = 0L

            recordThread = Thread({
                val fos = FileOutputStream(targetFile)
                // Write 44 bytes placeholder for WAV header
                fos.write(ByteArray(44))

                val buffer = ShortArray(BUFFER_SIZE)
                val byteBuffer = ByteArray(BUFFER_SIZE * 2)
                val startTime = System.currentTimeMillis()
                var totalBytesWritten = 0L

                while (isRecording.get()) {
                    val read = audioRecord?.read(buffer, 0, BUFFER_SIZE) ?: -1
                    if (read > 0) {
                        var sumSq = 0.0
                        synchronized(recordedSamplesList) {
                            for (i in 0 until read) {
                                val s = buffer[i]
                                recordedSamplesList.add(s)
                                val norm = s / 32768.0
                                sumSq += norm * norm
                            }
                        }
                        val rms = sqrt(sumSq / read).toFloat()
                        _recordingRms.value = rms
                        _recordedDurationMs.value = System.currentTimeMillis() - startTime

                        ByteBuffer.wrap(byteBuffer).order(ByteOrder.LITTLE_ENDIAN)
                            .asShortBuffer().put(buffer, 0, read)
                        fos.write(byteBuffer, 0, read * 2)
                        totalBytesWritten += read * 2
                    }
                }

                try {
                    fos.flush()
                    fos.close()
                } catch (_: Exception) {}

                // Fix WAV header
                writeWavHeader(targetFile, totalBytesWritten)
            }, "VoiceCloneSampleRecorder")

            recordThread?.start()
            return true
        } catch (e: Exception) {
            isRecording.set(false)
            _isRecordingActive.value = false
            return false
        }
    }

    fun stopRecording(): ShortArray {
        isRecording.set(false)
        try {
            recordThread?.join(500)
        } catch (_: Exception) {}
        recordThread = null

        try {
            audioRecord?.stop()
            audioRecord?.release()
        } catch (_: Exception) {}
        audioRecord = null

        _isRecordingActive.value = false
        _recordingRms.value = 0f

        val array: ShortArray
        synchronized(recordedSamplesList) {
            array = recordedSamplesList.toShortArray()
        }
        return array
    }

    fun playSample(file: File, onComplete: () -> Unit = {}) {
        stopPlayback()
        if (!file.exists()) return

        try {
            mediaPlayer = MediaPlayer().apply {
                setDataSource(file.absolutePath)
                prepare()
                setOnCompletionListener {
                    _isPlayingSample.value = false
                    onComplete()
                }
                start()
            }
            _isPlayingSample.value = true
        } catch (e: Exception) {
            _isPlayingSample.value = false
        }
    }

    fun stopPlayback() {
        try {
            mediaPlayer?.stop()
            mediaPlayer?.release()
        } catch (_: Exception) {}
        mediaPlayer = null
        _isPlayingSample.value = false
    }

    private fun writeWavHeader(file: File, totalAudioLen: Long) {
        try {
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
            bb.putInt(16)
            bb.putShort(1)
            bb.putShort(1)
            bb.putInt(SAMPLE_RATE)
            bb.putInt(byteRate.toInt())
            bb.putShort((1 * 16 / 8).toShort())
            bb.putShort(16)
            bb.put("data".toByteArray())
            bb.putInt(totalAudioLen.toInt())

            raf.write(header)
            raf.close()
        } catch (_: Exception) {}
    }

    fun cleanUp() {
        stopRecording()
        stopPlayback()
    }
}
