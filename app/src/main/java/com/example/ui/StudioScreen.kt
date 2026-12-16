package com.example.ui

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContract
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.LibraryAdd
import androidx.compose.material.icons.rounded.Mood
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.ai.EmotionAnalysis
import com.example.ai.EmotionPresets
import com.example.audio.AudioExportFormat
import com.example.audio.AudioExportManager
import com.example.audio.OfflineLocaleStatus
import com.example.audio.OfflineVoiceOption
import com.example.audio.PlaybackState
import com.example.data.DownloadState
import com.example.data.GeneratedClipEntity
import com.example.data.VoiceModelEntity
import com.example.ui.theme.AcidLime
import com.example.ui.theme.CoralError
import com.example.ui.theme.MintOnline
import com.example.ui.theme.SaffronAmber
import com.example.ui.theme.StudioBorder
import com.example.ui.theme.StudioObsidian
import com.example.ui.theme.StudioSurfaceElevated
import com.example.ui.theme.StudioSurfaceHighest
import com.example.ui.theme.VioletPulse
import java.io.File
import java.util.Locale

@Composable
fun StudioScreen(
    voices: List<VoiceModelEntity>,
    selectedVoice: VoiceModelEntity?,
    clips: List<GeneratedClipEntity>,
    offlineLocales: List<OfflineLocaleStatus>,
    offlineVoices: List<OfflineVoiceOption>,
    selectedOfflineVoiceId: String?,
    scriptText: String,
    selectedEmotion: String,
    emotionIntensity: String,
    detectedEmotionCue: String?,
    emotionState: AsyncUiState<EmotionAnalysis>,
    pitch: Float,
    speed: Float,
    preferOffline: Boolean,
    ttsState: AsyncUiState<GeneratedClipEntity>,
    polishState: AsyncUiState<String>,
    playbackState: PlaybackState,
    onSelectVoice: (VoiceModelEntity) -> Unit,
    onSelectOfflineVoice: (String?) -> Unit,
    onOpenOfflinePackDownloader: () -> Unit,
    onScriptChange: (String) -> Unit,
    onApplyQuickPrompt: (String) -> Unit,
    onPolishWithGemini: () -> Unit,
    onAutoInfuseEmotion: () -> Unit,
    onSelectEmotion: (String) -> Unit,
    onSelectEmotionIntensity: (String) -> Unit,
    onPitchChange: (Float) -> Unit,
    onSpeedChange: (Float) -> Unit,
    onResetToneDefaults: () -> Unit,
    onToggleOffline: (Boolean) -> Unit,
    onGenerateSpeech: (Boolean) -> Unit,
    onTogglePlayClip: (GeneratedClipEntity) -> Unit,
    onDeleteClip: (GeneratedClipEntity) -> Unit,
    onOpenPacksTab: () -> Unit,
    isExportingClip: Boolean = false,
    onClipFileMissingForDownload: () -> Unit = {},
    onDownloadClipToDownloads: (GeneratedClipEntity, AudioExportFormat, () -> Unit) -> Unit = { _, _, _ -> },
    onDownloadClipToUri: (GeneratedClipEntity, AudioExportFormat, Uri, String, () -> Unit) -> Unit = { _, _, _, _, _ -> },
    userDisplayName: String = "",
    onSignOutClick: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var showAccountDialog by remember { mutableStateOf(false) }
    var showToneControls by remember { mutableStateOf(false) }
    var clipPendingDownload by remember { mutableStateOf<GeneratedClipEntity?>(null) }
    var pendingSafClip by remember { mutableStateOf<GeneratedClipEntity?>(null) }
    var pendingSafFormat by remember { mutableStateOf<AudioExportFormat?>(null) }
    var pendingSafFileName by remember { mutableStateOf("") }

    val saveToFolderLauncher = rememberLauncherForActivityResult(
        contract = remember { CreateAudioDocumentContract() }
    ) { uri ->
        val clip = pendingSafClip
        val format = pendingSafFormat
        val name = pendingSafFileName
        if (uri != null && clip != null && format != null) {
            onDownloadClipToUri(clip, format, uri, name) {
                clipPendingDownload = null
            }
        }
        pendingSafClip = null
        pendingSafFormat = null
        pendingSafFileName = ""
    }

    val readyVoices = voices.filter { it.downloadState == DownloadState.DOWNLOADED }
    val displayVoices = readyVoices.ifEmpty { voices }
    val quickPrompts = listOf(
        "Mystery Fear" to "Shh... darwaze ke bahar koi aahat sunai de rahi hai! Raat ke do baje hain... dekhte hain wahan kaun hai.",
        "Bold Rant" to "Yaar har video mein wahi purani galti! Thoda focus karo—ab naya setup aur clean edit banana hi padega!",
        "Sad Story" to "Us shaam station par train chhoot gayi... par wahi ek pal meri poori kahani badal gaya.",
        "Urgent Rush" to "Jaldi karo! Sirf do minute bache hain—export complete hote hi reel upload karni hai!",
        "Hindi Reel" to "Aaj ki video mein dekhiye kaise ek smart voiceover aapki reel ko double engaging bana deta hai!",
        "Punjabi Vlog" to "Sat Sri Akal dosto! Ajj da vlog bahut special hone wala hai, end tak zaroor vekhna.",
        "Marathi Tech" to "Namaskar mandali! Aaj apan pahuya ki smart voice tools tumcha vel kasa vachavtat."
    )

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 640.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Minimal Header
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "AawazLab",
                            style = MaterialTheme.typography.headlineMedium,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            text = "${readyVoices.size} voices • ${clips.size} clips",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    IconButton(
                        onClick = { showAccountDialog = true },
                        modifier = Modifier.testTag("account_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AccountCircle,
                            contentDescription = "Creator account and sign out",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // Clear 2-Way Voice Engine Switch
            item {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    color = MaterialTheme.colorScheme.surface,
                    shape = MaterialTheme.shapes.medium,
                    border = BorderStroke(1.dp, StudioBorder)
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "Voice Mode",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            EngineModeButton(
                                label = "Gemini AI",
                                icon = Icons.Rounded.AutoAwesome,
                                selected = !preferOffline,
                                accentColor = AcidLime,
                                onClick = { onToggleOffline(false) },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("engine_gemini_toggle")
                            )
                            EngineModeButton(
                                label = "Offline Device",
                                icon = Icons.Rounded.PhoneAndroid,
                                selected = preferOffline,
                                accentColor = MintOnline,
                                onClick = { onToggleOffline(true) },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("engine_offline_toggle")
                            )
                        }
                        Text(
                            text = if (preferOffline) {
                                "Uses downloaded on-device HD voices offline (natural pace, zero safety blocks)."
                            } else {
                                "Uses Gemini 3.8 Flash studio AI voice (falls back offline only if unavailable)."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        AnimatedVisibility(visible = preferOffline) {
                            val indianReadyCount = offlineLocales.count { it.isAvailableOffline }
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = if (offlineVoices.isNotEmpty()) {
                                            "Offline Packs (${offlineVoices.size} ready • $indianReadyCount/5 Indian)"
                                        } else {
                                            "No offline voice pack downloaded yet"
                                        },
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (indianReadyCount > 0) MintOnline else SaffronAmber
                                    )
                                    TextButton(
                                        onClick = onOpenOfflinePackDownloader,
                                        modifier = Modifier.testTag("download_offline_pack_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Download,
                                            contentDescription = "Download offline HD voice packs",
                                            modifier = Modifier.size(16.dp),
                                            tint = MintOnline
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(
                                            text = "Download HD Packs",
                                            style = MaterialTheme.typography.labelLarge,
                                            color = MintOnline
                                        )
                                    }
                                }

                                if (offlineVoices.isNotEmpty()) {
                                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        item {
                                            SwaraPillChip(
                                                label = "Auto Match",
                                                selected = selectedOfflineVoiceId == null,
                                                accentColor = MintOnline,
                                                onClick = { onSelectOfflineVoice(null) }
                                            )
                                        }
                                        items(offlineVoices.take(12), key = { it.voiceId }) { opt ->
                                            SwaraPillChip(
                                                label = opt.displayName,
                                                selected = selectedOfflineVoiceId == opt.voiceId,
                                                accentColor = MintOnline,
                                                onClick = { onSelectOfflineVoice(opt.voiceId) }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Compact Voice Picker
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Speaker Voice",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        TextButton(
                            onClick = onOpenPacksTab,
                            modifier = Modifier.testTag("browse_packs_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.LibraryAdd,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                                tint = AcidLime
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "All Voices",
                                style = MaterialTheme.typography.labelLarge,
                                color = AcidLime
                            )
                        }
                    }

                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(displayVoices, key = { it.id }) { voice ->
                            val isSelected = voice.id == selectedVoice?.id
                            SwaraPillChip(
                                label = "${voice.name} • ${voice.regionLabel}",
                                selected = isSelected,
                                accentColor = AcidLime,
                                onClick = { onSelectVoice(voice) },
                                testTag = "studio_voice_${voice.id}"
                            )
                        }
                    }
                }
            }

            // Minimal Script Card with Clear Buttons
            item {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    color = MaterialTheme.colorScheme.surface,
                    shape = MaterialTheme.shapes.large,
                    border = BorderStroke(1.dp, StudioBorder)
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = "Your Script",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "${scriptText.length} chars",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (scriptText.isNotEmpty()) {
                                TextButton(
                                    onClick = { onScriptChange("") },
                                    modifier = Modifier.testTag("clear_script_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Clear,
                                        contentDescription = "Clear script",
                                        modifier = Modifier.size(16.dp),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = "Clear",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }

                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(quickPrompts) { (label, prompt) ->
                                SwaraPillChip(
                                    label = label,
                                    selected = scriptText == prompt,
                                    accentColor = SaffronAmber,
                                    onClick = { onApplyQuickPrompt(prompt) }
                                )
                            }
                        }

                        OutlinedTextField(
                            value = scriptText,
                            onValueChange = onScriptChange,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("script_input"),
                            minLines = 3,
                            maxLines = 7,
                            placeholder = {
                                Text(
                                    "Type or paste your Hindi, Punjabi, Marathi, or Hinglish script...",
                                    style = MaterialTheme.typography.bodyMedium
                                )
                            },
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = AcidLime,
                                unfocusedBorderColor = StudioBorder,
                                focusedContainerColor = StudioObsidian,
                                unfocusedContainerColor = StudioObsidian
                            ),
                            shape = MaterialTheme.shapes.medium
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = onPolishWithGemini,
                                enabled = polishState !is AsyncUiState.Loading,
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, VioletPulse.copy(alpha = 0.6f)),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = VioletPulse),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("ai_polish_button")
                            ) {
                                if (polishState is AsyncUiState.Loading) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(16.dp),
                                        strokeWidth = 2.dp,
                                        color = VioletPulse
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.Rounded.AutoAwesome,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "Rewrite Script",
                                    style = MaterialTheme.typography.labelLarge,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            OutlinedButton(
                                onClick = onAutoInfuseEmotion,
                                enabled = emotionState !is AsyncUiState.Loading,
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, SaffronAmber.copy(alpha = 0.7f)),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = SaffronAmber),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("auto_emotion_button")
                            ) {
                                if (emotionState is AsyncUiState.Loading) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(16.dp),
                                        strokeWidth = 2.dp,
                                        color = SaffronAmber
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.Rounded.Mood,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "Add Emotion",
                                    style = MaterialTheme.typography.labelLarge,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        if (!detectedEmotionCue.isNullOrBlank()) {
                            Surface(
                                color = SaffronAmber.copy(alpha = 0.14f),
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, SaffronAmber.copy(alpha = 0.4f))
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Mood,
                                        contentDescription = null,
                                        tint = SaffronAmber,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = detectedEmotionCue,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = SaffronAmber
                                    )
                                }
                            }
                        }

                        AnimatedVisibility(visible = polishState is AsyncUiState.Error) {
                            val err = (polishState as? AsyncUiState.Error)?.message.orEmpty()
                            ErrorNoticeCard(message = err)
                        }
                        AnimatedVisibility(visible = emotionState is AsyncUiState.Error) {
                            val err = (emotionState as? AsyncUiState.Error)?.message.orEmpty()
                            ErrorNoticeCard(message = err)
                        }
                    }
                }
            }

            // Minimal Emotion & Tone Controls
            item {
                val isAutoEmotion = selectedEmotion == "Auto"
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    color = MaterialTheme.colorScheme.surface,
                    shape = MaterialTheme.shapes.large,
                    border = BorderStroke(1.dp, StudioBorder)
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Auto-Detect Emotion",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = if (isAutoEmotion) {
                                        "Reads script & picks Fear, Anger, Stress, or Sadness."
                                    } else {
                                        "Manual emotion locked: $selectedEmotion"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = isAutoEmotion,
                                onCheckedChange = { checked ->
                                    onSelectEmotion(if (checked) "Auto" else "Fear")
                                },
                                modifier = Modifier.testTag("auto_emotion_switch"),
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = Color(0xFF0A0D02),
                                    checkedTrackColor = AcidLime
                                )
                            )
                        }

                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(EmotionPresets.MANUAL_OPTIONS) { emotion ->
                                val accent = when (emotion) {
                                    "Fear", "Anger", "Stress" -> CoralError
                                    "Sadness", "Suspense" -> VioletPulse
                                    else -> SaffronAmber
                                }
                                SwaraPillChip(
                                    label = emotion,
                                    selected = selectedEmotion == emotion,
                                    accentColor = accent,
                                    onClick = { onSelectEmotion(emotion) },
                                    testTag = "emotion_chip_${emotion.lowercase()}"
                                )
                            }
                        }

                        // Intensity segmented row
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            EmotionPresets.INTENSITIES.forEach { level ->
                                val isActive = emotionIntensity == level
                                Surface(
                                    modifier = Modifier
                                        .weight(1f)
                                        .minimumInteractiveComponentSize()
                                        .clip(RoundedCornerShape(12.dp))
                                        .clickable { onSelectEmotionIntensity(level) }
                                        .testTag("intensity_${level.lowercase()}"),
                                    color = if (isActive) SaffronAmber else StudioSurfaceElevated,
                                    shape = RoundedCornerShape(12.dp),
                                    border = if (isActive) null else BorderStroke(1.dp, StudioBorder)
                                ) {
                                    Box(
                                        modifier = Modifier.padding(vertical = 10.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = level,
                                            style = MaterialTheme.typography.labelLarge,
                                            color = if (isActive) Color(0xFF1A0A00) else MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                        }

                        // Collapsible Speed & Pitch Tuning Row
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { showToneControls = !showToneControls }
                                .padding(vertical = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = String.format(
                                    Locale.US,
                                    "Speed %.2fx • Pitch %.2f",
                                    speed,
                                    pitch
                                ),
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = if (showToneControls) "Hide" else "Adjust",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = AcidLime
                                )
                                Icon(
                                    imageVector = if (showToneControls) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                    contentDescription = if (showToneControls) "Hide speed and pitch" else "Adjust speed and pitch",
                                    tint = AcidLime,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }

                        AnimatedVisibility(visible = showToneControls) {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Text("Speed", style = MaterialTheme.typography.bodySmall)
                                            Text(
                                                text = String.format(Locale.US, "%.2fx", speed),
                                                style = MaterialTheme.typography.labelMedium,
                                                color = AcidLime
                                            )
                                        }
                                        Slider(
                                            value = speed,
                                            onValueChange = onSpeedChange,
                                            valueRange = 0.75f..1.35f,
                                            colors = SliderDefaults.colors(
                                                thumbColor = AcidLime,
                                                activeTrackColor = AcidLime
                                            )
                                        )
                                    }

                                    Column(modifier = Modifier.weight(1f)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Text("Pitch", style = MaterialTheme.typography.bodySmall)
                                            Text(
                                                text = String.format(Locale.US, "%.2f", pitch),
                                                style = MaterialTheme.typography.labelMedium,
                                                color = SaffronAmber
                                            )
                                        }
                                        Slider(
                                            value = pitch,
                                            onValueChange = onPitchChange,
                                            valueRange = 0.75f..1.35f,
                                            colors = SliderDefaults.colors(
                                                thumbColor = SaffronAmber,
                                                activeTrackColor = SaffronAmber
                                            )
                                        )
                                    }
                                }

                                OutlinedButton(
                                    onClick = onResetToneDefaults,
                                    shape = RoundedCornerShape(10.dp),
                                    border = BorderStroke(1.dp, StudioBorder),
                                    modifier = Modifier.align(Alignment.End)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.RestartAlt,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Reset 1.0x", style = MaterialTheme.typography.labelMedium)
                                }
                            }
                        }
                    }
                }
            }

            // Primary Generate Button + Fallback / Error Notice
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(
                        onClick = { onGenerateSpeech(false) },
                        enabled = ttsState !is AsyncUiState.Loading,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(54.dp)
                            .testTag("generate_tts_button"),
                        shape = RoundedCornerShape(16.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (preferOffline) MintOnline else AcidLime,
                            contentColor = Color(0xFF0A0D02)
                        )
                    ) {
                        if (ttsState is AsyncUiState.Loading) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                strokeWidth = 2.5.dp,
                                color = Color(0xFF0A0D02)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = if (preferOffline) "Creating Offline Voice..." else "Generating Voice...",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                        } else {
                            Icon(
                                imageVector = if (preferOffline) Icons.Rounded.PhoneAndroid else Icons.Rounded.GraphicEq,
                                contentDescription = null
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = if (preferOffline) "Generate Offline Voice" else "Generate AI Voice",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    val fallbackNote = (ttsState as? AsyncUiState.Success)?.note
                    if (!fallbackNote.isNullOrBlank()) {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            color = MintOnline.copy(alpha = 0.12f),
                            shape = MaterialTheme.shapes.small,
                            border = BorderStroke(1.dp, MintOnline.copy(alpha = 0.45f))
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Info,
                                    contentDescription = null,
                                    tint = MintOnline,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = fallbackNote,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }

                    if (ttsState is AsyncUiState.Error) {
                        val needsPack = ttsState.message.contains("download", ignoreCase = true) ||
                            ttsState.message.contains("offline", ignoreCase = true) ||
                            ttsState.message.contains("pack", ignoreCase = true)
                        ErrorNoticeCard(
                            message = ttsState.message,
                            actionLabel = when {
                                needsPack -> "Download Offline HD Voice Pack"
                                !preferOffline -> "Use Offline Device Voice"
                                else -> null
                            },
                            onActionClick = when {
                                needsPack -> onOpenOfflinePackDownloader
                                !preferOffline -> {
                                    {
                                        onToggleOffline(true)
                                        onGenerateSpeech(true)
                                    }
                                }
                                else -> null
                            }
                        )
                    }
                }
            }

            // Recent Clips
            item {
                Text(
                    text = "Saved Voiceovers (${clips.size})",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onBackground
                )
            }

            if (clips.isEmpty()) {
                item {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        color = StudioSurfaceElevated,
                        shape = MaterialTheme.shapes.medium,
                        border = BorderStroke(1.dp, StudioBorder)
                    ) {
                        Row(
                            modifier = Modifier.padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PlayArrow,
                                contentDescription = null,
                                tint = AcidLime
                            )
                            Text(
                                text = "Tap Generate above to create an audio clip you can play, download, or share anywhere.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            } else {
                items(clips, key = { it.id }) { clip ->
                    AudioClipCard(
                        clip = clip,
                        playbackState = playbackState,
                        onTogglePlay = { onTogglePlayClip(clip) },
                        onDownload = {
                            if (clip.audioFilePath.isNotBlank() && File(clip.audioFilePath).exists()) {
                                clipPendingDownload = clip
                            } else {
                                onClipFileMissingForDownload()
                            }
                        },
                        onShare = { shareAudioFile(context, clip.audioFilePath, clip.voiceName) },
                        onDelete = { onDeleteClip(clip) }
                    )
                }
            }

            item { Spacer(modifier = Modifier.height(12.dp)) }
        }
    }

    val targetDownloadClip = clipPendingDownload
    if (targetDownloadClip != null) {
        val formats = remember(targetDownloadClip.id, targetDownloadClip.audioFilePath) {
            AudioExportManager.availableFormatsForFile(targetDownloadClip.audioFilePath)
        }
        ExportAudioFormatSheet(
            clip = targetDownloadClip,
            formats = formats,
            isExporting = isExportingClip,
            onDismiss = { clipPendingDownload = null },
            onSaveToDownloads = { format ->
                onDownloadClipToDownloads(targetDownloadClip, format) {
                    clipPendingDownload = null
                }
            },
            onSaveToFolder = { format ->
                val fileName = AudioExportManager.buildDownloadFileName(targetDownloadClip.voiceName, format)
                pendingSafClip = targetDownloadClip
                pendingSafFormat = format
                pendingSafFileName = fileName
                saveToFolderLauncher.launch(format.mimeType to fileName)
            }
        )
    }

    if (showAccountDialog) {
        AlertDialog(
            onDismissRequest = { showAccountDialog = false },
            containerColor = MaterialTheme.colorScheme.surface,
            title = {
                Text(
                    text = "AawazLab Account",
                    style = MaterialTheme.typography.titleLarge
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = if (userDisplayName.isNotBlank()) {
                            "Signed in as $userDisplayName"
                        } else {
                            "Signed in with Google"
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Your cloned voices, clips, and pack ratings sync across devices.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showAccountDialog = false
                        onSignOutClick()
                    },
                    modifier = Modifier.testTag("sign_out_button"),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.errorContainer,
                        contentColor = MaterialTheme.colorScheme.onErrorContainer
                    )
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.Logout,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Sign Out")
                }
            },
            dismissButton = {
                TextButton(onClick = { showAccountDialog = false }) {
                    Text("Close")
                }
            }
        )
    }
}

@Composable
private fun EngineModeButton(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    selected: Boolean,
    accentColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .height(48.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick),
        color = if (selected) accentColor else StudioSurfaceElevated,
        shape = RoundedCornerShape(12.dp),
        border = if (selected) null else BorderStroke(1.dp, StudioBorder)
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 10.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (selected) Color(0xFF0A0D02) else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                color = if (selected) Color(0xFF0A0D02) else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

private class CreateAudioDocumentContract : ActivityResultContract<Pair<String, String>, Uri?>() {
    override fun createIntent(context: Context, input: Pair<String, String>): Intent {
        val (mimeType, fileName) = input
        return Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = mimeType
            putExtra(Intent.EXTRA_TITLE, fileName)
        }
    }

    override fun parseResult(resultCode: Int, intent: Intent?): Uri? {
        return if (resultCode == Activity.RESULT_OK) intent?.data else null
    }
}
