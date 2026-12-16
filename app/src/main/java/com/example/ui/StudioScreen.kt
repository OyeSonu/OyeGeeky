package com.example.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.LibraryAdd
import androidx.compose.material.icons.rounded.PlayArrow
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
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.audio.PlaybackState
import com.example.data.DownloadState
import com.example.data.GeneratedClipEntity
import com.example.data.VoiceModelEntity
import com.example.ui.theme.AcidLime
import com.example.ui.theme.MintOnline
import com.example.ui.theme.SaffronAmber
import com.example.ui.theme.StudioBorder
import com.example.ui.theme.StudioObsidian
import com.example.ui.theme.StudioSurfaceElevated
import com.example.ui.theme.StudioSurfaceHighest
import com.example.ui.theme.VioletPulse
import java.util.Locale

@Composable
fun StudioScreen(
    voices: List<VoiceModelEntity>,
    selectedVoice: VoiceModelEntity?,
    clips: List<GeneratedClipEntity>,
    scriptText: String,
    selectedVibe: String,
    pitch: Float,
    speed: Float,
    preferOffline: Boolean,
    ttsState: AsyncUiState<GeneratedClipEntity>,
    polishState: AsyncUiState<String>,
    playbackState: PlaybackState,
    onSelectVoice: (VoiceModelEntity) -> Unit,
    onScriptChange: (String) -> Unit,
    onApplyQuickPrompt: (String) -> Unit,
    onPolishWithGemini: () -> Unit,
    onSelectVibe: (String) -> Unit,
    onPitchChange: (Float) -> Unit,
    onSpeedChange: (Float) -> Unit,
    onToggleOffline: (Boolean) -> Unit,
    onGenerateSpeech: (Boolean) -> Unit,
    onTogglePlayClip: (GeneratedClipEntity) -> Unit,
    onDeleteClip: (GeneratedClipEntity) -> Unit,
    onOpenPacksTab: () -> Unit,
    userDisplayName: String = "",
    onSignOutClick: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var showAccountDialog by remember { mutableStateOf(false) }
    val readyVoices = voices.filter { it.downloadState == DownloadState.DOWNLOADED }
    val displayVoices = readyVoices.ifEmpty { voices }
    val vibes = listOf("Creator Hype", "Podcast Warm", "Desi Comedy", "Storyteller", "Calm Pro")
    val quickPrompts = listOf(
        "Hindi Reel" to "Aaj ki video mein hum dekhenge kaise ek simple AI script aapke channel ko next level le ja sakti hai!",
        "Punjabi Vlog" to "Sat Sri Akal dosto! Ajj di reel kuch khaas hon wali hai, end tak zaroor vekhna.",
        "Bhojpuri Meme" to "Ka ho bhaiya, sab badhiya ba na? Aaj hamni ke dekhajai ki AI se video kaise banavela!",
        "Marathi Tech" to "Namaskar mandali! Aaj apan pahuya ki smart creator tools tumcha vel kasa vachavtat.",
        "Hinglish Hook" to "Wait—stop scrolling! Yeh 10-second AI voiceover trick aapki next reel viral kar sakti hai."
    )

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
            // Header + Engine Mode Switch
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "AAWAZLAB",
                            style = MaterialTheme.typography.labelMedium,
                            color = AcidLime
                        )
                        Text(
                            text = "Creator TTS Studio",
                            style = MaterialTheme.typography.headlineMedium,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        SwaraPillChip(
                            label = if (preferOffline) "Offline Mode" else "Free Gemini AI",
                            selected = !preferOffline,
                            accentColor = if (preferOffline) MintOnline else AcidLime,
                            onClick = { onToggleOffline(!preferOffline) },
                            testTag = "engine_mode_toggle"
                        )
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
            }

            // Hero Studio Card
            item {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(126.dp),
                    shape = MaterialTheme.shapes.large,
                    border = BorderStroke(1.dp, StudioBorder)
                ) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        Image(
                            painter = painterResource(id = R.drawable.img_studio_hero),
                            contentDescription = "AawazLab audio studio waves",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(
                                    Brush.horizontalGradient(
                                        colors = listOf(
                                            StudioObsidian.copy(alpha = 0.92f),
                                            StudioObsidian.copy(alpha = 0.55f)
                                        )
                                    )
                                )
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(16.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = "Indian AI Voiceovers",
                                    style = MaterialTheme.typography.titleLarge,
                                    color = MaterialTheme.colorScheme.onBackground
                                )
                                Text(
                                    text = "Hindi • Punjabi • Bhojpuri • Marathi • BYO API",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Surface(
                                        color = AcidLime.copy(alpha = 0.16f),
                                        shape = RoundedCornerShape(50)
                                    ) {
                                        Text(
                                            text = "${readyVoices.size} Ready Packs",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = AcidLime,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                        )
                                    }
                                    Surface(
                                        color = SaffronAmber.copy(alpha = 0.16f),
                                        shape = RoundedCornerShape(50)
                                    ) {
                                        Text(
                                            text = "${clips.size} Exports",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = SaffronAmber,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Active Voice Model Selector
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Active Voice Model",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            text = "Browse Packs →",
                            style = MaterialTheme.typography.labelLarge,
                            color = AcidLime,
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable(onClick = onOpenPacksTab)
                                .padding(horizontal = 8.dp, vertical = 6.dp)
                        )
                    }

                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(displayVoices, key = { it.id }) { voice ->
                            val isSelected = voice.id == selectedVoice?.id
                            Surface(
                                modifier = Modifier
                                    .width(196.dp)
                                    .clip(MaterialTheme.shapes.medium)
                                    .clickable { onSelectVoice(voice) }
                                    .testTag("studio_voice_${voice.id}"),
                                color = if (isSelected) StudioSurfaceHighest else MaterialTheme.colorScheme.surface,
                                shape = MaterialTheme.shapes.medium,
                                border = BorderStroke(
                                    width = if (isSelected) 1.5.dp else 1.dp,
                                    color = if (isSelected) AcidLime else StudioBorder
                                )
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        VoiceMonogram(
                                            name = voice.name,
                                            regionLabel = voice.regionLabel,
                                            accentColor = if (isSelected) AcidLime else SaffronAmber,
                                            modifier = Modifier.size(36.dp)
                                        )
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = voice.name,
                                                style = MaterialTheme.typography.titleSmall,
                                                color = MaterialTheme.colorScheme.onSurface,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = voice.regionLabel,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = SaffronAmber
                                            )
                                        }
                                    }

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        RatingBadge(rating = voice.averageRating, count = voice.ratingCount)
                                        EngineBadge(
                                            category = voice.category,
                                            engineType = voice.engineType,
                                            isFree = voice.isFree
                                        )
                                    }
                                }
                            }
                        }

                        item {
                            Surface(
                                modifier = Modifier
                                    .width(136.dp)
                                    .height(104.dp)
                                    .clip(MaterialTheme.shapes.medium)
                                    .clickable(onClick = onOpenPacksTab),
                                color = StudioSurfaceElevated,
                                shape = MaterialTheme.shapes.medium,
                                border = BorderStroke(1.dp, StudioBorder)
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(12.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.LibraryAdd,
                                        contentDescription = "Download more voice packs",
                                        tint = AcidLime
                                    )
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Text(
                                        text = "Get Packs / API",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Creator Script Editor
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
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Reel / Video Script",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "${scriptText.length} chars",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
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
                            minLines = 4,
                            maxLines = 8,
                            placeholder = {
                                Text(
                                    "Type in Hindi, Punjabi, Bhojpuri, Marathi, or Hinglish...",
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
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedButton(
                                onClick = onPolishWithGemini,
                                enabled = polishState !is AsyncUiState.Loading,
                                border = BorderStroke(1.dp, VioletPulse.copy(alpha = 0.6f)),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = VioletPulse),
                                modifier = Modifier.testTag("ai_polish_button")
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
                                Text("AI Accent Polish", style = MaterialTheme.typography.labelLarge)
                            }

                            if (selectedVoice != null) {
                                Text(
                                    text = selectedVoice.accentStyle,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(start = 8.dp)
                                )
                            }
                        }

                        AnimatedVisibility(visible = polishState is AsyncUiState.Error) {
                            val err = (polishState as? AsyncUiState.Error)?.message.orEmpty()
                            ErrorNoticeCard(message = err)
                        }
                    }
                }
            }

            // Vibe & Acoustic Sliders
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
                            text = "Delivery Vibe & Tuning",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )

                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(vibes) { vibe ->
                                SwaraPillChip(
                                    label = vibe,
                                    selected = selectedVibe == vibe,
                                    onClick = { onSelectVibe(vibe) }
                                )
                            }
                        }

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
                    }
                }
            }

            // Generate CTA + Transparent Error State with Offline Fallback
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
                            containerColor = AcidLime,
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
                                text = if (preferOffline) "Synthesizing Offline..." else "Generating AI Speech...",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                        } else {
                            Icon(
                                imageVector = if (preferOffline) Icons.Rounded.CloudOff else Icons.Rounded.GraphicEq,
                                contentDescription = null
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = if (preferOffline) "Generate Offline Voiceover" else "Generate Voiceover",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    if (ttsState is AsyncUiState.Error) {
                        ErrorNoticeCard(
                            message = ttsState.message,
                            actionLabel = if (!preferOffline) "Use Offline Device Voice Instead" else null,
                            onActionClick = if (!preferOffline) {
                                {
                                    onToggleOffline(true)
                                    onGenerateSpeech(true)
                                }
                            } else null
                        )
                    }
                }
            }

            // Recent Clips
            item {
                Text(
                    text = "Generated Voiceovers (${clips.size})",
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
                            modifier = Modifier.padding(18.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PlayArrow,
                                contentDescription = null,
                                tint = AcidLime
                            )
                            Text(
                                text = "Hit Generate Voiceover above to create a ready-to-export .wav clip for Reels, Shorts, or CapCut.",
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
                        onShare = { shareAudioFile(context, clip.audioFilePath, clip.voiceName) },
                        onDelete = { onDeleteClip(clip) }
                    )
                }
            }

            item { Spacer(modifier = Modifier.height(16.dp)) }
        }
    }

    if (showAccountDialog) {
        AlertDialog(
            onDismissRequest = { showAccountDialog = false },
            containerColor = MaterialTheme.colorScheme.surface,
            title = {
                Text(
                    text = "AawazLab Creator Account",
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
                        text = "Your cloned voice profiles, clip history, and community pack ratings sync automatically across devices.",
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
