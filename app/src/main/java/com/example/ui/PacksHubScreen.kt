package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material.icons.rounded.AddLink
import androidx.compose.material.icons.rounded.Api
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material.icons.rounded.SystemUpdateAlt
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.audio.ExternalRemoteVoice
import com.example.audio.OfflineLocaleStatus
import com.example.audio.PlaybackState
import com.example.data.DownloadState
import com.example.data.ExternalApiConfigEntity
import com.example.data.VoiceCategory
import com.example.data.VoiceEngine
import com.example.data.VoiceModelEntity
import com.example.data.VoiceReviewEntity
import com.example.ui.theme.AcidLime
import com.example.ui.theme.MintOnline
import com.example.ui.theme.SaffronAmber
import com.example.ui.theme.StudioBorder
import com.example.ui.theme.StudioObsidian
import com.example.ui.theme.StudioSurfaceElevated
import com.example.ui.theme.VioletPulse

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun PacksHubScreen(
    voices: List<VoiceModelEntity>,
    reviews: List<VoiceReviewEntity>,
    apiConfigs: List<ExternalApiConfigEntity>,
    offlineLocales: List<OfflineLocaleStatus>,
    playbackState: PlaybackState,
    apiVoicesResult: AsyncUiState<List<ExternalRemoteVoice>>,
    onDownloadPack: (VoiceModelEntity) -> Unit,
    onRemovePack: (VoiceModelEntity) -> Unit,
    onDeleteCustomVoice: (VoiceModelEntity) -> Unit,
    onPreviewPack: (VoiceModelEntity) -> Unit,
    onUseVoiceInStudio: (VoiceModelEntity) -> Unit,
    onSubmitRating: (VoiceModelEntity, Int, String, String) -> Unit,
    onOpenSystemTtsInstaller: () -> Unit,
    onFetchElevenLabsVoices: (String) -> Unit,
    onResetApiFetchState: () -> Unit,
    onSaveExternalApiVoice: (
        provider: String,
        displayName: String,
        apiKey: String,
        baseUrl: String,
        modelId: String,
        voiceId: String,
        voiceName: String,
        regionLabel: String,
        languageTag: String,
        isPaidPlan: Boolean,
        previewUrl: String?
    ) -> Unit,
    onDownloadPackFromUrl: (url: String, name: String, region: String) -> Unit,
    onRemoveApiConfig: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var activeFilter by remember { mutableStateOf("All") }
    var ratingTargetVoice by remember { mutableStateOf<VoiceModelEntity?>(null) }
    var showApiSheet by remember { mutableStateOf(false) }
    var showUrlDownloadDialog by remember { mutableStateOf(false) }

    val filters = listOf(
        "All", "Hindi", "Punjabi", "Bhojpuri", "Marathi", "Hinglish", "Downloaded", "My APIs"
    )

    val filteredVoices = voices.filter { voice ->
        when (activeFilter) {
            "All" -> true
            "Downloaded" -> voice.downloadState == DownloadState.DOWNLOADED
            "My APIs" -> voice.category == VoiceCategory.EXTERNAL_API
            else -> voice.regionLabel.equals(activeFilter, ignoreCase = true)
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
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                Column {
                    Text(
                        text = "FREE DOWNLOADS • RATINGS • BYO API",
                        style = MaterialTheme.typography.labelMedium,
                        color = MintOnline
                    )
                    Text(
                        text = "Voice Packs & AI APIs",
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                }
            }

            // Quick Actions: Connect External API & Download Custom URL Pack
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = {
                            onResetApiFetchState()
                            showApiSheet = true
                        },
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("connect_api_button"),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = VioletPulse,
                            contentColor = Color(0xFF0F0824)
                        )
                    ) {
                        Icon(imageVector = Icons.Rounded.Api, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Add Paid/Free API", style = MaterialTheme.typography.labelLarge, maxLines = 1)
                    }

                    OutlinedButton(
                        onClick = { showUrlDownloadDialog = true },
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("download_url_pack_button"),
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, AcidLime.copy(alpha = 0.6f)),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = AcidLime)
                    ) {
                        Icon(imageVector = Icons.Rounded.AddLink, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Download URL Pack", style = MaterialTheme.typography.labelLarge, maxLines = 1)
                    }
                }
            }

            // Device Offline Language Data Status Card
            item {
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
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Offline HD Voice Packs (Google TTS)",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "Download free neural Hindi, Punjabi & Marathi packs onto your phone for smooth, non-robotic offline audio.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            OutlinedButton(
                                onClick = onOpenSystemTtsInstaller,
                                border = BorderStroke(1.dp, StudioBorder)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.SystemUpdateAlt,
                                    contentDescription = "Download offline device voice packs",
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Download", style = MaterialTheme.typography.labelLarge)
                            }
                        }

                        if (offlineLocales.isNotEmpty()) {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                offlineLocales.forEach { loc ->
                                    val badgeText = when {
                                        loc.localVoiceCount > 0 -> "${loc.languageTag} (${loc.localVoiceCount} HD)"
                                        loc.isAvailableOffline -> "${loc.languageTag} ✓"
                                        else -> "${loc.languageTag} • Install"
                                    }
                                    Surface(
                                        color = if (loc.isAvailableOffline) MintOnline.copy(alpha = 0.14f) else StudioSurfaceElevated,
                                        shape = RoundedCornerShape(50),
                                        border = BorderStroke(
                                            1.dp,
                                            if (loc.isAvailableOffline) MintOnline.copy(alpha = 0.4f) else StudioBorder
                                        )
                                    ) {
                                        Text(
                                            text = badgeText,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (loc.isAvailableOffline) MintOnline else MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Connected External APIs summary
            if (apiConfigs.isNotEmpty()) {
                item {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        color = VioletPulse.copy(alpha = 0.1f),
                        shape = MaterialTheme.shapes.medium,
                        border = BorderStroke(1.dp, VioletPulse.copy(alpha = 0.35f))
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "Connected External AI APIs (${apiConfigs.size})",
                                style = MaterialTheme.typography.titleSmall,
                                color = VioletPulse
                            )
                            apiConfigs.forEach { cfg ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "${cfg.displayName} • ${cfg.modelId} (${if (cfg.isPaidPlan) "Paid Plan" else "Free API"})",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.weight(1f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    IconButton(onClick = { onRemoveApiConfig(cfg.id) }) {
                                        Icon(
                                            imageVector = Icons.Rounded.DeleteOutline,
                                            contentDescription = "Disconnect API",
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Filter Chips
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(filters) { filter ->
                        SwaraPillChip(
                            label = filter,
                            selected = activeFilter == filter,
                            accentColor = AcidLime,
                            onClick = { activeFilter = filter }
                        )
                    }
                }
            }

            // Voice Pack Cards
            items(filteredVoices, key = { it.id }) { voice ->
                val isPlaying = playbackState.activeItemId == voice.id && playbackState.isPlaying
                val isDownloaded = voice.downloadState == DownloadState.DOWNLOADED
                val isDownloading = voice.downloadState == DownloadState.DOWNLOADING

                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("pack_card_${voice.id}"),
                    color = MaterialTheme.colorScheme.surface,
                    shape = MaterialTheme.shapes.large,
                    border = BorderStroke(
                        1.dp,
                        if (isDownloaded) AcidLime.copy(alpha = 0.35f) else StudioBorder
                    )
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            VoiceMonogram(
                                name = voice.name,
                                regionLabel = voice.regionLabel,
                                accentColor = if (isDownloaded) AcidLime else SaffronAmber
                            )

                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = voice.name,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${voice.regionLabel} • ${voice.accentStyle} • ${voice.packSizeLabel}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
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

                        // Rating & Tags Row (helps new creators pick top packs!)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                RatingBadge(
                                    rating = voice.averageRating,
                                    count = voice.ratingCount
                                )
                                val firstTag = voice.topTags.split(",").firstOrNull()?.trim().orEmpty()
                                if (firstTag.isNotEmpty()) {
                                    Surface(
                                        color = StudioSurfaceElevated,
                                        shape = RoundedCornerShape(50)
                                    ) {
                                        Text(
                                            text = firstTag,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                        )
                                    }
                                }
                            }

                            TextButton(
                                onClick = { ratingTargetVoice = voice },
                                modifier = Modifier.testTag("rate_pack_${voice.id}")
                            ) {
                                Icon(
                                    imageVector = if (voice.userRating > 0) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                                    contentDescription = "Rate voice pack",
                                    tint = SaffronAmber,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = if (voice.userRating > 0) "Rated ${voice.userRating}★" else "Rate Pack",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = SaffronAmber
                                )
                            }
                        }

                        // Action Buttons Row
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedButton(
                                onClick = { onPreviewPack(voice) },
                                border = BorderStroke(1.dp, StudioBorder),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.onSurface)
                            ) {
                                Icon(
                                    imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                    contentDescription = "Preview voice",
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(if (isPlaying) "Pause" else "Preview", style = MaterialTheme.typography.labelLarge)
                            }

                            if (voice.category == VoiceCategory.PACK) {
                                if (isDownloaded) {
                                    Button(
                                        onClick = { onUseVoiceInStudio(voice) },
                                        modifier = Modifier.weight(1f),
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = AcidLime,
                                            contentColor = Color(0xFF0A0D02)
                                        )
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.CheckCircle,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Use in Studio", style = MaterialTheme.typography.labelLarge)
                                    }
                                    IconButton(onClick = { onRemovePack(voice) }) {
                                        Icon(
                                            imageVector = Icons.Rounded.DeleteOutline,
                                            contentDescription = "Remove downloaded pack",
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                } else {
                                    Button(
                                        onClick = { onDownloadPack(voice) },
                                        enabled = !isDownloading,
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("download_pack_${voice.id}"),
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = StudioSurfaceElevated,
                                            contentColor = AcidLime
                                        )
                                    ) {
                                        if (isDownloading) {
                                            CircularProgressIndicator(
                                                modifier = Modifier.size(16.dp),
                                                strokeWidth = 2.dp,
                                                color = AcidLime
                                            )
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text("Downloading...", style = MaterialTheme.typography.labelLarge)
                                        } else {
                                            Icon(
                                                imageVector = Icons.Rounded.CloudDownload,
                                                contentDescription = null,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text("Download Free", style = MaterialTheme.typography.labelLarge)
                                        }
                                    }
                                }
                            } else {
                                Button(
                                    onClick = { onUseVoiceInStudio(voice) },
                                    modifier = Modifier.weight(1f),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = AcidLime,
                                        contentColor = Color(0xFF0A0D02)
                                    )
                                ) {
                                    Text("Use in Studio", style = MaterialTheme.typography.labelLarge)
                                }
                                IconButton(onClick = { onDeleteCustomVoice(voice) }) {
                                    Icon(
                                        imageVector = Icons.Rounded.DeleteOutline,
                                        contentDescription = "Delete voice",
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

    // Rating & Reviews Bottom Sheet
    ratingTargetVoice?.let { targetVoice ->
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        var chosenStars by remember(targetVoice.id) {
            mutableIntStateOf(targetVoice.userRating.takeIf { it > 0 } ?: 5)
        }
        var selectedTag by remember { mutableStateOf("Natural Accent") }
        var reviewComment by remember { mutableStateOf("") }
        val voiceReviews = reviews.filter { it.voiceId == targetVoice.id }
        val vibeTags = listOf("Natural Accent", "Reels Ready", "Desi Swag", "Zero Noise", "Clear Diction")

        ModalBottomSheet(
            onDismissRequest = { ratingTargetVoice = null },
            sheetState = sheetState,
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Text(
                    text = "Rate ${targetVoice.name}",
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "Your rating helps new creators discover the best ${targetVoice.regionLabel} voice packs.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                // Interactive 48dp Star Picker
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center
                ) {
                    (1..5).forEach { star ->
                        IconButton(
                            onClick = { chosenStars = star },
                            modifier = Modifier.testTag("star_btn_$star")
                        ) {
                            Icon(
                                imageVector = if (star <= chosenStars) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                                contentDescription = "$star stars",
                                tint = if (star <= chosenStars) SaffronAmber else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(32.dp)
                            )
                        }
                    }
                }

                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(vibeTags) { tag ->
                        SwaraPillChip(
                            label = tag,
                            selected = selectedTag == tag,
                            accentColor = SaffronAmber,
                            onClick = { selectedTag = tag }
                        )
                    }
                }

                OutlinedTextField(
                    value = reviewComment,
                    onValueChange = { reviewComment = it },
                    label = { Text("Quick feedback (optional)") },
                    placeholder = { Text("How does it sound for Reels / Shorts?") },
                    modifier = Modifier.fillMaxWidth(),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = SaffronAmber,
                        unfocusedBorderColor = StudioBorder,
                        focusedContainerColor = StudioObsidian,
                        unfocusedContainerColor = StudioObsidian
                    )
                )

                Button(
                    onClick = {
                        onSubmitRating(targetVoice, chosenStars, selectedTag, reviewComment)
                        ratingTargetVoice = null
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("submit_rating_button"),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = AcidLime,
                        contentColor = Color(0xFF0A0D02)
                    )
                ) {
                    Text("Submit $chosenStars★ Rating", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                }

                if (voiceReviews.isNotEmpty()) {
                    Text(
                        text = "Creator Reviews (${voiceReviews.size})",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    voiceReviews.take(3).forEach { rev ->
                        Surface(
                            color = StudioSurfaceElevated,
                            shape = MaterialTheme.shapes.small,
                            border = BorderStroke(1.dp, StudioBorder)
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = "${rev.authorName} • ${rev.tag}",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = AcidLime
                                    )
                                    Text(
                                        text = "${rev.stars} ★",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = SaffronAmber
                                    )
                                }
                                Text(
                                    text = rev.comment,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }

    // Connect Paid or Free External AI Voice API Sheet
    if (showApiSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        var selectedProvider by remember { mutableStateOf(VoiceEngine.ELEVENLABS) }
        var apiKey by remember { mutableStateOf("") }
        var baseUrl by remember { mutableStateOf("https://api.elevenlabs.io") }
        var modelId by remember { mutableStateOf("eleven_multilingual_v2") }
        var voiceId by remember { mutableStateOf("") }
        var voiceName by remember { mutableStateOf("") }
        var regionLabel by remember { mutableStateOf("Hindi") }
        var isPaidPlan by remember { mutableStateOf(true) }

        val providers = listOf(
            VoiceEngine.ELEVENLABS to "ElevenLabs",
            VoiceEngine.SARVAM to "Sarvam AI",
            VoiceEngine.OPENAI to "OpenAI",
            VoiceEngine.CUSTOM_API to "Custom REST"
        )
        val regionTags = listOf("Hindi", "Punjabi", "Bhojpuri", "Marathi", "Hinglish", "Indian EN")

        ModalBottomSheet(
            onDismissRequest = { showApiSheet = false },
            sheetState = sheetState,
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp),
                contentPadding = PaddingValues(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item {
                    Text(
                        text = "Connect External AI Voice API",
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Already have an active paid or free voice API plan? Connect your key locally to use or download your voices inside AawazLab.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                item {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(providers) { (code, title) ->
                            SwaraPillChip(
                                label = title,
                                selected = selectedProvider == code,
                                accentColor = VioletPulse,
                                onClick = {
                                    selectedProvider = code
                                    when (code) {
                                        VoiceEngine.ELEVENLABS -> {
                                            baseUrl = "https://api.elevenlabs.io"
                                            modelId = "eleven_multilingual_v2"
                                        }
                                        VoiceEngine.SARVAM -> {
                                            baseUrl = "https://api.sarvam.ai/text-to-speech"
                                            modelId = "bulbul:v2"
                                            voiceId = "meera"
                                        }
                                        VoiceEngine.OPENAI -> {
                                            baseUrl = "https://api.openai.com/v1/audio/speech"
                                            modelId = "gpt-4o-mini-tts"
                                            voiceId = "coral"
                                        }
                                        else -> {
                                            baseUrl = ""
                                            modelId = "default"
                                            voiceId = "default"
                                        }
                                    }
                                }
                            )
                        }
                    }
                }

                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (isPaidPlan) "Plan Type: Active Paid API Plan" else "Plan Type: Free API Tier",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Switch(
                            checked = isPaidPlan,
                            onCheckedChange = { isPaidPlan = it },
                            colors = SwitchDefaults.colors(checkedTrackColor = VioletPulse)
                        )
                    }
                }

                item {
                    OutlinedTextField(
                        value = apiKey,
                        onValueChange = { apiKey = it },
                        label = { Text("API Key (stored privately on device)") },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = VioletPulse,
                            unfocusedBorderColor = StudioBorder,
                            focusedContainerColor = StudioObsidian,
                            unfocusedContainerColor = StudioObsidian
                        )
                    )
                }

                if (selectedProvider == VoiceEngine.ELEVENLABS) {
                    item {
                        OutlinedButton(
                            onClick = { onFetchElevenLabsVoices(apiKey) },
                            enabled = apiVoicesResult !is AsyncUiState.Loading,
                            border = BorderStroke(1.dp, AcidLime.copy(alpha = 0.6f)),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = AcidLime),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            if (apiVoicesResult is AsyncUiState.Loading) {
                                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = AcidLime)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Fetching ElevenLabs Voices...")
                            } else {
                                Icon(imageVector = Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Fetch & Download My ElevenLabs Voices")
                            }
                        }
                    }

                    if (apiVoicesResult is AsyncUiState.Error) {
                        item { ErrorNoticeCard(message = apiVoicesResult.message) }
                    }

                    if (apiVoicesResult is AsyncUiState.Success) {
                        items(apiVoicesResult.data.take(8)) { remote ->
                            Surface(
                                color = StudioSurfaceElevated,
                                shape = MaterialTheme.shapes.small,
                                border = BorderStroke(1.dp, StudioBorder)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(10.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(remote.name, style = MaterialTheme.typography.titleSmall)
                                        Text(remote.accentLabel, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    Button(
                                        onClick = {
                                            onSaveExternalApiVoice(
                                                VoiceEngine.ELEVENLABS,
                                                "ElevenLabs",
                                                apiKey,
                                                baseUrl,
                                                modelId,
                                                remote.voiceId,
                                                remote.name,
                                                regionLabel,
                                                languageTagForRegion(regionLabel),
                                                isPaidPlan,
                                                remote.previewUrl
                                            )
                                            showApiSheet = false
                                        },
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = AcidLime,
                                            contentColor = Color(0xFF0A0D02)
                                        )
                                    ) {
                                        Text("Add")
                                    }
                                }
                            }
                        }
                    }
                }

                item {
                    OutlinedTextField(
                        value = voiceName,
                        onValueChange = { voiceName = it },
                        label = { Text("Display Voice Name") },
                        placeholder = { Text("e.g. My Sarvam Hindi Pro") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = VioletPulse,
                            unfocusedBorderColor = StudioBorder,
                            focusedContainerColor = StudioObsidian,
                            unfocusedContainerColor = StudioObsidian
                        )
                    )
                }

                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = voiceId,
                            onValueChange = { voiceId = it },
                            label = { Text("Voice / Speaker ID") },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = VioletPulse,
                                unfocusedBorderColor = StudioBorder,
                                focusedContainerColor = StudioObsidian,
                                unfocusedContainerColor = StudioObsidian
                            )
                        )
                        OutlinedTextField(
                            value = modelId,
                            onValueChange = { modelId = it },
                            label = { Text("Model ID") },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = VioletPulse,
                                unfocusedBorderColor = StudioBorder,
                                focusedContainerColor = StudioObsidian,
                                unfocusedContainerColor = StudioObsidian
                            )
                        )
                    }
                }

                item {
                    OutlinedTextField(
                        value = baseUrl,
                        onValueChange = { baseUrl = it },
                        label = { Text("Endpoint URL") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = VioletPulse,
                            unfocusedBorderColor = StudioBorder,
                            focusedContainerColor = StudioObsidian,
                            unfocusedContainerColor = StudioObsidian
                        )
                    )
                }

                item {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(regionTags) { reg ->
                            SwaraPillChip(
                                label = reg,
                                selected = regionLabel == reg,
                                accentColor = SaffronAmber,
                                onClick = { regionLabel = reg }
                            )
                        }
                    }
                }

                item {
                    Button(
                        onClick = {
                            onSaveExternalApiVoice(
                                selectedProvider,
                                providers.firstOrNull { it.first == selectedProvider }?.second ?: "Custom API",
                                apiKey,
                                baseUrl,
                                modelId,
                                voiceId,
                                voiceName.ifBlank { "$regionLabel ${selectedProvider.lowercase()}" },
                                regionLabel,
                                languageTagForRegion(regionLabel),
                                isPaidPlan,
                                null
                            )
                            showApiSheet = false
                        },
                        enabled = apiKey.isNotBlank(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = AcidLime,
                            contentColor = Color(0xFF0A0D02)
                        )
                    ) {
                        Text("Save & Connect Voice", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }

    // Download Custom Pack from URL Dialog
    if (showUrlDownloadDialog) {
        var packUrl by remember { mutableStateOf("") }
        var packName by remember { mutableStateOf("") }
        var packRegion by remember { mutableStateOf("Hindi") }
        val regionChoices = listOf("Hindi", "Punjabi", "Bhojpuri", "Marathi", "Hinglish")

        AlertDialog(
            onDismissRequest = { showUrlDownloadDialog = false },
            containerColor = MaterialTheme.colorScheme.surface,
            title = { Text("Download Voice Pack URL") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Paste a direct .wav/.mp3 sample link or .json voice pack manifest URL to download locally.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = packUrl,
                        onValueChange = { packUrl = it },
                        label = { Text("Pack or Audio URL") },
                        placeholder = { Text("https://.../voice_pack.json") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = packName,
                        onValueChange = { packName = it },
                        label = { Text("Pack Name") },
                        placeholder = { Text("e.g. Custom Creator Voice") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(regionChoices) { reg ->
                            SwaraPillChip(
                                label = reg,
                                selected = packRegion == reg,
                                accentColor = SaffronAmber,
                                onClick = { packRegion = reg }
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onDownloadPackFromUrl(packUrl, packName, packRegion)
                        showUrlDownloadDialog = false
                    },
                    enabled = packUrl.isNotBlank(),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = AcidLime,
                        contentColor = Color(0xFF0A0D02)
                    )
                ) {
                    Text("Download")
                }
            },
            dismissButton = {
                TextButton(onClick = { showUrlDownloadDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}

private fun languageTagForRegion(region: String): String {
    return when (region) {
        "Punjabi" -> "pa-IN"
        "Bhojpuri" -> "bho-IN"
        "Marathi" -> "mr-IN"
        "Hinglish", "Indian EN" -> "en-IN"
        else -> "hi-IN"
    }
}
