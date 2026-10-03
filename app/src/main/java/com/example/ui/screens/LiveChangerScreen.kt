package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FiberManualRecord
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.VoiceProfile
import com.example.ui.VoiceViewModel
import com.example.ui.components.CircularVoiceRadar
import com.example.ui.components.FrequencyBarSpectrum
import com.example.ui.components.LiveWaveformVisualizer
import com.example.ui.theme.AudioGreen
import com.example.ui.theme.ElectricViolet
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.PulseRose
import com.example.ui.theme.StudioBorder
import com.example.ui.theme.StudioCardBg
import com.example.ui.theme.StudioCardElevated
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.WarningAmber

@Composable
fun LiveChangerScreen(
    viewModel: VoiceViewModel,
    onNavigateToClone: () -> Unit,
    onNavigateToLibrary: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val selectedProfile by viewModel.selectedProfile.collectAsStateWithLifecycle()
    val isEngineActive by viewModel.dspEngine.isEngineActive.collectAsStateWithLifecycle()
    val liveRms by viewModel.dspEngine.liveRms.collectAsStateWithLifecycle()
    val liveWaveform by viewModel.dspEngine.liveWaveform.collectAsStateWithLifecycle()
    val engineError by viewModel.dspEngine.engineError.collectAsStateWithLifecycle()
    val isRecordingLive by viewModel.isRecordingLiveOutput.collectAsStateWithLifecycle()
    val lastSavedPath by viewModel.lastSavedAudioPath.collectAsStateWithLifecycle()
    val headphonesDismissed by viewModel.headphonesNoticeDismissed.collectAsStateWithLifecycle()

    var showControlsDetail by remember { mutableStateOf(false) }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        if (isGranted) {
            viewModel.toggleLiveChanger()
        } else {
            Toast.makeText(context, "Microphone permission is required for live voice cloning", Toast.LENGTH_LONG).show()
        }
    }

    val scrollState = rememberScrollState()

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xFF090D16))
            .padding(horizontal = 16.dp)
            .verticalScroll(scrollState),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Spacer(modifier = Modifier.height(12.dp))

        // Active Voice Profile Card Header
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .border(1.dp, StudioBorder, RoundedCornerShape(16.dp))
                .clickable { onNavigateToLibrary() }
                .testTag("active_voice_selector_card"),
            colors = CardDefaults.cardColors(containerColor = StudioCardBg)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    val avatarColor = Color(selectedProfile?.avatarColorHex ?: 0xFF06B6D4)
                    Box(
                        modifier = Modifier
                            .size(46.dp)
                            .clip(CircleShape)
                            .background(avatarColor.copy(alpha = 0.2f))
                            .border(1.5.dp, avatarColor, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.GraphicEq,
                            contentDescription = "Active Voice",
                            tint = avatarColor,
                            modifier = Modifier.size(24.dp)
                        )
                    }

                    Spacer(modifier = Modifier.width(12.dp))

                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = selectedProfile?.name ?: "Select Voice Profile",
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                fontSize = 17.sp
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            if (selectedProfile?.category == "AI Clone") {
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(4.dp))
                                        .background(PulseRose.copy(alpha = 0.25f))
                                        .padding(horizontal = 6.dp, vertical = 2.dp)
                                ) {
                                    Text("AI CLONED", color = PulseRose, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                        Text(
                            text = "Shift: ${String.format("%.1f", selectedProfile?.pitchShiftSemitones ?: 0f)} st • Formant: ${String.format("%.2f", selectedProfile?.formantShift ?: 1f)}x",
                            color = TextSecondary,
                            fontSize = 12.sp
                        )
                    }
                }

                Button(
                    onClick = { onNavigateToLibrary() },
                    colors = ButtonDefaults.buttonColors(containerColor = StudioCardElevated),
                    shape = RoundedCornerShape(8.dp),
                    contentPadding = ButtonDefaults.ButtonWithIconContentPadding
                ) {
                    Text("Change", color = NeonCyan, fontSize = 12.sp)
                }
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        // Headphones Recommendation Notice
        if (!headphonesDismissed) {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .border(1.dp, WarningAmber.copy(alpha = 0.35f), RoundedCornerShape(12.dp)),
                colors = CardDefaults.cardColors(containerColor = Color(0xFF1E1B18))
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.Headphones,
                        contentDescription = "Headphones recommended",
                        tint = WarningAmber,
                        modifier = Modifier.size(24.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Headphones Recommended",
                            color = WarningAmber,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 13.sp
                        )
                        Text(
                            text = "Plug in headphones or earbuds to avoid microphone audio feedback loop.",
                            color = TextSecondary,
                            fontSize = 11.sp
                        )
                    }
                    IconButton(
                        onClick = { viewModel.setHeadphonesNoticeDismissed(true) },
                        modifier = Modifier.size(28.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Dismiss",
                            tint = TextMuted,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(14.dp))
        }

        // Central Radar & Waveform
        val avatarColor = Color(selectedProfile?.avatarColorHex ?: 0xFF06B6D4)
        CircularVoiceRadar(
            rms = liveRms,
            isActive = isEngineActive,
            avatarColor = if (isEngineActive) NeonCyan else avatarColor,
            size = 150.dp
        )

        Spacer(modifier = Modifier.height(12.dp))

        // Status Badge: Latency & State
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
            modifier = Modifier
                .clip(RoundedCornerShape(20.dp))
                .background(if (isEngineActive) AudioGreen.copy(alpha = 0.15f) else StudioCardBg)
                .border(
                    1.dp,
                    if (isEngineActive) AudioGreen.copy(alpha = 0.4f) else StudioBorder,
                    RoundedCornerShape(20.dp)
                )
                .padding(horizontal = 14.dp, vertical = 6.dp)
        ) {
            Icon(
                imageVector = if (isEngineActive) Icons.Default.Speed else Icons.Default.MicOff,
                contentDescription = null,
                tint = if (isEngineActive) AudioGreen else TextMuted,
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = if (isEngineActive) "REAL-TIME PASSTHROUGH ACTIVE • ~25ms" else "LIVE DSP STANDBY",
                color = if (isEngineActive) AudioGreen else TextMuted,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.5.sp
            )
        }

        Spacer(modifier = Modifier.height(14.dp))

        // Waveform Visualizer
        LiveWaveformVisualizer(
            waveform = liveWaveform,
            rms = liveRms,
            isActive = isEngineActive,
            height = 76.dp
        )

        Spacer(modifier = Modifier.height(8.dp))

        // Frequency Equalizer Spectrum
        FrequencyBarSpectrum(
            rms = liveRms,
            isActive = isEngineActive,
            barCount = 28
        )

        if (engineError != null) {
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = engineError ?: "",
                color = PulseRose,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium
            )
        }

        Spacer(modifier = Modifier.height(18.dp))

        // Main Action Button: Start / Stop Live Mic Passthrough
        val buttonGradient = if (isEngineActive) {
            Brush.horizontalGradient(listOf(PulseRose, Color(0xFFE11D48)))
        } else {
            Brush.horizontalGradient(listOf(NeonCyan, ElectricViolet))
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(buttonGradient)
                .clickable {
                    val hasPerm = ContextCompat.checkSelfPermission(
                        context,
                        Manifest.permission.RECORD_AUDIO
                    ) == PackageManager.PERMISSION_GRANTED
                    if (!hasPerm) {
                        micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                    } else {
                        viewModel.toggleLiveChanger()
                    }
                }
                .testTag("toggle_live_mic_button"),
            contentAlignment = Alignment.Center
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = if (isEngineActive) Icons.Default.Stop else Icons.Default.Mic,
                    contentDescription = "Toggle Live Voice",
                    tint = Color.White,
                    modifier = Modifier.size(24.dp)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = if (isEngineActive) "STOP LIVE VOICE" else "START SPEAKING IN CLONED VOICE",
                    color = Color.White,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 15.sp,
                    letterSpacing = 0.5.sp
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        // Secondary Action: Record Transformed Voice
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Button(
                onClick = {
                    val hasPerm = ContextCompat.checkSelfPermission(
                        context,
                        Manifest.permission.RECORD_AUDIO
                    ) == PackageManager.PERMISSION_GRANTED
                    if (!hasPerm) {
                        micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                    } else {
                        viewModel.toggleRecordLiveOutput(context)
                    }
                },
                modifier = Modifier
                    .weight(1f)
                    .height(44.dp)
                    .testTag("record_speech_output_button"),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (isRecordingLive) PulseRose.copy(alpha = 0.3f) else StudioCardElevated
                ),
                border = androidx.compose.foundation.BorderStroke(
                    1.dp,
                    if (isRecordingLive) PulseRose else StudioBorder
                )
            ) {
                Icon(
                    imageVector = Icons.Default.FiberManualRecord,
                    contentDescription = null,
                    tint = if (isRecordingLive) PulseRose else TextSecondary,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = if (isRecordingLive) "Recording Voice..." else "Record Cloned Audio",
                    color = if (isRecordingLive) PulseRose else Color.White,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }

            Button(
                onClick = { showControlsDetail = !showControlsDetail },
                modifier = Modifier
                    .weight(1f)
                    .height(44.dp)
                    .testTag("toggle_tuning_controls_button"),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = StudioCardElevated),
                border = androidx.compose.foundation.BorderStroke(1.dp, StudioBorder)
            ) {
                Icon(
                    imageVector = Icons.Default.Tune,
                    contentDescription = null,
                    tint = NeonCyan,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = if (showControlsDetail) "Hide Tuning" else "Tune Cloned Voice",
                    color = Color.White,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }

        if (isRecordingLive && lastSavedPath != null) {
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "Writing live output to WAV...",
                color = PulseRose,
                fontSize = 11.sp
            )
        }

        // Real-Time DSP Parameter Tuning Panel
        AnimatedVisibility(visible = showControlsDetail) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 16.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(StudioCardBg)
                    .border(1.dp, StudioBorder, RoundedCornerShape(16.dp))
                    .padding(16.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Real-Time Acoustic Tuning",
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp
                    )
                    IconButton(
                        onClick = {
                            selectedProfile?.let { viewModel.selectProfile(it) }
                        },
                        modifier = Modifier.size(24.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = "Reset to Voice Defaults",
                            tint = NeonCyan,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                // Pitch Slider (-12 to +12 semitones)
                val pitchVal = viewModel.dspEngine.pitchShiftSemitones
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Pitch Transposition", color = TextSecondary, fontSize = 12.sp)
                    Text(
                        text = "${if (pitchVal >= 0) "+" else ""}${String.format("%.1f", pitchVal)} st",
                        color = NeonCyan,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                Slider(
                    value = pitchVal,
                    onValueChange = { viewModel.updatePitchShift(it) },
                    valueRange = -12f..12f,
                    colors = SliderDefaults.colors(
                        thumbColor = NeonCyan,
                        activeTrackColor = NeonCyan,
                        inactiveTrackColor = StudioBorder
                    ),
                    modifier = Modifier.testTag("pitch_slider")
                )

                Spacer(modifier = Modifier.height(10.dp))

                // Formant Shift (0.6x to 1.6x)
                val formantVal = viewModel.dspEngine.formantShift
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Vocal Tract Formant", color = TextSecondary, fontSize = 12.sp)
                    Text(
                        text = "${String.format("%.2f", formantVal)}x",
                        color = ElectricViolet,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                Slider(
                    value = formantVal,
                    onValueChange = { viewModel.updateFormantShift(it) },
                    valueRange = 0.6f..1.6f,
                    colors = SliderDefaults.colors(
                        thumbColor = ElectricViolet,
                        activeTrackColor = ElectricViolet,
                        inactiveTrackColor = StudioBorder
                    ),
                    modifier = Modifier.testTag("formant_slider")
                )

                Spacer(modifier = Modifier.height(10.dp))

                // Warmth / Harmonic Saturation
                val warmthVal = viewModel.dspEngine.warmth
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Harmonic Warmth", color = TextSecondary, fontSize = 12.sp)
                    Text(
                        text = "${(warmthVal * 100).toInt()}%",
                        color = PulseRose,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                Slider(
                    value = warmthVal,
                    onValueChange = { viewModel.updateWarmth(it) },
                    valueRange = 0f..1f,
                    colors = SliderDefaults.colors(
                        thumbColor = PulseRose,
                        activeTrackColor = PulseRose,
                        inactiveTrackColor = StudioBorder
                    ),
                    modifier = Modifier.testTag("warmth_slider")
                )

                Spacer(modifier = Modifier.height(10.dp))

                // Noise Gate Threshold
                val gateVal = viewModel.dspEngine.noiseGateThreshold
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Noise Gate (Feedback Guard)", color = TextSecondary, fontSize = 12.sp)
                    Text(
                        text = "${(gateVal * 100).toInt()}%",
                        color = AudioGreen,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                Slider(
                    value = gateVal,
                    onValueChange = { viewModel.updateNoiseGate(it) },
                    valueRange = 0.002f..0.08f,
                    colors = SliderDefaults.colors(
                        thumbColor = AudioGreen,
                        activeTrackColor = AudioGreen,
                        inactiveTrackColor = StudioBorder
                    ),
                    modifier = Modifier.testTag("noise_gate_slider")
                )
            }
        }

        Spacer(modifier = Modifier.height(24.dp))
    }
}
