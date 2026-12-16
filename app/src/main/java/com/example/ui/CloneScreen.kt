package com.example.ui

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.R
import com.example.audio.PlaybackState
import com.example.audio.RecordingState
import com.example.data.VoiceCategory
import com.example.data.VoiceModelEntity
import com.example.ui.theme.AcidLime
import com.example.ui.theme.CoralError
import com.example.ui.theme.SaffronAmber
import com.example.ui.theme.StudioBorder
import com.example.ui.theme.StudioObsidian
import com.example.ui.theme.StudioSurfaceElevated
import com.example.ui.theme.StudioSurfaceHighest
import com.example.ui.theme.VioletPulse
import java.io.File

@Composable
fun CloneScreen(
    voices: List<VoiceModelEntity>,
    recordingState: RecordingState,
    pendingSampleFile: File?,
    cloneState: AsyncUiState<VoiceModelEntity>,
    playbackState: PlaybackState,
    onStartRecord: () -> Unit,
    onStopRecord: () -> Unit,
    onImportAudio: (Uri) -> Unit,
    onClearSample: () -> Unit,
    onTogglePlayFile: (String, String) -> Unit,
    onCloneVoice: (name: String, region: String, langTag: String, useGemini: Boolean) -> Unit,
    onUseVoiceInStudio: (VoiceModelEntity) -> Unit,
    onDeleteVoice: (VoiceModelEntity) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var voiceName by remember { mutableStateOf("") }
    var selectedRegion by remember { mutableStateOf("Hindi" to "hi-IN") }
    var useGeminiAnalysis by remember { mutableStateOf(true) }
    var permissionDeniedNote by remember { mutableStateOf(false) }

    val regions = listOf(
        "Hindi" to "hi-IN",
        "Punjabi" to "pa-IN",
        "Bhojpuri" to "bho-IN",
        "Marathi" to "mr-IN",
        "Hinglish" to "en-IN",
        "Haryanvi" to "hi-IN",
        "Bengali" to "bn-IN",
        "Indian EN" to "en-IN"
    )

    val clonedVoices = voices.filter { it.category == VoiceCategory.CLONED }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            permissionDeniedNote = false
            onStartRecord()
        } else {
            permissionDeniedNote = true
        }
    }

    val audioPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri != null) {
            onImportAudio(uri)
        }
    }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 640.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item {
                Column {
                    Text(
                        text = "VOICE CLONING LAB",
                        style = MaterialTheme.typography.labelMedium,
                        color = SaffronAmber
                    )
                    Text(
                        text = "Clone Any Regional Voice",
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                }
            }

            // Orb Intro Card
            item {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    color = MaterialTheme.colorScheme.surface,
                    shape = MaterialTheme.shapes.large,
                    border = BorderStroke(1.dp, StudioBorder)
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.img_clone_orb),
                            contentDescription = "Vocal resonance sphere",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(68.dp)
                                .clip(RoundedCornerShape(18.dp))
                        )
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = "10-Second Vocal DNA",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Record or upload a clean 5–20s clip. Gemini extracts accent, pitch, and cadence for free—or save locally offline.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            // Step 1: Record or Upload Sample
            item {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    color = MaterialTheme.colorScheme.surface,
                    shape = MaterialTheme.shapes.large,
                    border = BorderStroke(
                        1.dp,
                        if (recordingState.isRecording) CoralError else StudioBorder
                    )
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "1. Capture Voice Sample",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = formatDurationMs(recordingState.elapsedMs),
                                style = MaterialTheme.typography.labelMedium,
                                color = if (recordingState.isRecording) CoralError else AcidLime
                            )
                        }

                        WaveformStrip(
                            amplitudes = recordingState.liveAmplitudes,
                            progress = if (recordingState.isRecording) 1f else 0f,
                            activeColor = if (recordingState.isRecording) CoralError else AcidLime,
                            inactiveColor = StudioSurfaceHighest,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(42.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(StudioObsidian)
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Button(
                                onClick = {
                                    if (recordingState.isRecording) {
                                        onStopRecord()
                                    } else {
                                        val hasMic = ContextCompat.checkSelfPermission(
                                            context,
                                            Manifest.permission.RECORD_AUDIO
                                        ) == PackageManager.PERMISSION_GRANTED
                                        if (hasMic) {
                                            permissionDeniedNote = false
                                            onStartRecord()
                                        } else {
                                            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                        }
                                    }
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(50.dp)
                                    .testTag("record_sample_button"),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (recordingState.isRecording) CoralError else AcidLime,
                                    contentColor = if (recordingState.isRecording) Color.White else Color(0xFF0A0D02)
                                ),
                                shape = RoundedCornerShape(14.dp)
                            ) {
                                Icon(
                                    imageVector = if (recordingState.isRecording) Icons.Rounded.Stop else Icons.Rounded.Mic,
                                    contentDescription = null
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = if (recordingState.isRecording) "Stop" else "Record Mic",
                                    style = MaterialTheme.typography.labelLarge
                                )
                            }

                            OutlinedButton(
                                onClick = { audioPickerLauncher.launch("audio/*") },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(50.dp)
                                    .testTag("upload_sample_button"),
                                border = BorderStroke(1.dp, StudioBorder),
                                shape = RoundedCornerShape(14.dp),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.onSurface)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.FileUpload,
                                    contentDescription = null
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Upload Audio", style = MaterialTheme.typography.labelLarge)
                            }
                        }

                        AnimatedVisibility(visible = permissionDeniedNote) {
                            ErrorNoticeCard(
                                message = "Microphone permission was denied. Grant permission in App Settings or tap Upload Audio to import a clip."
                            )
                        }

                        recordingState.errorMessage?.let { err ->
                            ErrorNoticeCard(message = err)
                        }

                        if (pendingSampleFile != null) {
                            val isPlayingSample = playbackState.activeItemId == "pending_sample" && playbackState.isPlaying
                            Surface(
                                color = StudioSurfaceElevated,
                                shape = MaterialTheme.shapes.small,
                                border = BorderStroke(1.dp, AcidLime.copy(alpha = 0.45f))
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        IconButton(
                                            onClick = {
                                                onTogglePlayFile("pending_sample", pendingSampleFile.absolutePath)
                                            }
                                        ) {
                                            Icon(
                                                imageVector = if (isPlayingSample) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                                contentDescription = "Preview voice sample",
                                                tint = AcidLime
                                            )
                                        }
                                        Column {
                                            Text(
                                                text = "Sample Ready",
                                                style = MaterialTheme.typography.titleSmall,
                                                color = AcidLime
                                            )
                                            Text(
                                                text = "${pendingSampleFile.name} (${pendingSampleFile.length() / 1024} KB)",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }

                                    IconButton(onClick = onClearSample) {
                                        Icon(
                                            imageVector = Icons.Rounded.DeleteOutline,
                                            contentDescription = "Clear sample",
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Step 2: Name & Accent
            item {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    color = MaterialTheme.colorScheme.surface,
                    shape = MaterialTheme.shapes.large,
                    border = BorderStroke(1.dp, StudioBorder)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = "2. Voice Identity & Regional Accent",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )

                        OutlinedTextField(
                            value = voiceName,
                            onValueChange = { voiceName = it },
                            label = { Text("Voice Model Name") },
                            placeholder = { Text("e.g. Mera Desi Vlog Voice") },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("clone_name_input"),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = SaffronAmber,
                                unfocusedBorderColor = StudioBorder,
                                focusedContainerColor = StudioObsidian,
                                unfocusedContainerColor = StudioObsidian
                            ),
                            shape = MaterialTheme.shapes.medium
                        )

                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(regions) { pair ->
                                SwaraPillChip(
                                    label = pair.first,
                                    selected = selectedRegion.first == pair.first,
                                    accentColor = SaffronAmber,
                                    onClick = { selectedRegion = pair }
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Gemini Vocal DNA Match",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "Analyzes timbre & regional accent online (free). Falls back locally if offline.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = useGeminiAnalysis,
                                onCheckedChange = { useGeminiAnalysis = it },
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = Color(0xFF0F0824),
                                    checkedTrackColor = VioletPulse
                                )
                            )
                        }

                        Button(
                            onClick = {
                                onCloneVoice(
                                    voiceName,
                                    selectedRegion.first,
                                    selectedRegion.second,
                                    useGeminiAnalysis
                                )
                            },
                            enabled = cloneState !is AsyncUiState.Loading,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp)
                                .testTag("clone_voice_button"),
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = SaffronAmber,
                                contentColor = Color(0xFF1A0A00)
                            )
                        ) {
                            if (cloneState is AsyncUiState.Loading) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(20.dp),
                                    strokeWidth = 2.5.dp,
                                    color = Color(0xFF1A0A00)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Cloning Vocal DNA...", style = MaterialTheme.typography.titleMedium)
                            } else {
                                Icon(imageVector = Icons.Rounded.AutoFixHigh, contentDescription = null)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Clone Voice Model", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            }
                        }

                        if (cloneState is AsyncUiState.Error) {
                            ErrorNoticeCard(message = cloneState.message)
                        }
                        if (cloneState is AsyncUiState.Success) {
                            Surface(
                                color = AcidLime.copy(alpha = 0.14f),
                                shape = MaterialTheme.shapes.small,
                                border = BorderStroke(1.dp, AcidLime.copy(alpha = 0.45f))
                            ) {
                                Text(
                                    text = "Cloned \"${cloneState.data.name}\" (${cloneState.data.accentStyle})! Ready in Studio.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = AcidLime,
                                    modifier = Modifier.padding(12.dp)
                                )
                            }
                        }
                    }
                }
            }

            // Cloned Voices List
            item {
                Text(
                    text = "My Cloned Voices (${clonedVoices.size})",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onBackground
                )
            }

            if (clonedVoices.isEmpty()) {
                item {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        color = StudioSurfaceElevated,
                        shape = MaterialTheme.shapes.medium,
                        border = BorderStroke(1.dp, StudioBorder)
                    ) {
                        Text(
                            text = "No cloned voices yet. Record or upload a 5-second clip above to create your first custom Indian voice model.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                }
            } else {
                items(clonedVoices, key = { it.id }) { voice ->
                    val isPlaying = playbackState.activeItemId == voice.id && playbackState.isPlaying
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        color = MaterialTheme.colorScheme.surface,
                        shape = MaterialTheme.shapes.medium,
                        border = BorderStroke(1.dp, StudioBorder)
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                VoiceMonogram(
                                    name = voice.name,
                                    regionLabel = voice.regionLabel,
                                    accentColor = VioletPulse
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = voice.name,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = "${voice.accentStyle} • Base: ${voice.geminiVoiceName}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = VioletPulse
                                    )
                                }
                                EngineBadge(
                                    category = voice.category,
                                    engineType = voice.engineType,
                                    isFree = voice.isFree
                                )
                            }

                            Text(
                                text = voice.description,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    if (!voice.sampleFilePath.isNullOrBlank()) {
                                        OutlinedButton(
                                            onClick = {
                                                onTogglePlayFile(voice.id, voice.sampleFilePath)
                                            },
                                            border = BorderStroke(1.dp, StudioBorder)
                                        ) {
                                            Icon(
                                                imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                                contentDescription = "Play voice sample",
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text(if (isPlaying) "Pause" else "Sample")
                                        }
                                    }

                                    Button(
                                        onClick = { onUseVoiceInStudio(voice) },
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = AcidLime,
                                            contentColor = Color(0xFF0A0D02)
                                        )
                                    ) {
                                        Text("Use in Studio", style = MaterialTheme.typography.labelLarge)
                                    }
                                }

                                IconButton(onClick = { onDeleteVoice(voice) }) {
                                    Icon(
                                        imageVector = Icons.Rounded.DeleteOutline,
                                        contentDescription = "Delete cloned voice",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(16.dp)) }
        }
    }
}
