package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

  @Test
  fun `read string from context`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val appName = context.getString(R.string.app_name)
    assertEquals("VoiceClone Live", appName)
  }

  @Test
  fun `acoustic analyzer calculates pitch and profile`() {
    // Generate a simple 150Hz sine wave tone
    val sampleRate = 44100
    val durationSeconds = 1
    val toneHz = 150.0
    val samples = ShortArray(sampleRate * durationSeconds) { i ->
      (kotlin.math.sin(2.0 * kotlin.math.PI * toneHz * i / sampleRate) * 16000).toInt().toShort()
    }

    val result = com.example.audio.AcousticAnalyzer.analyzePcmData(samples, sampleRate)
    org.junit.Assert.assertNotNull(result)
    org.junit.Assert.assertTrue("Pitch should be detected near 150Hz", result.detectedPitchHz in 130f..170f)
  }
}
