package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CloudDownload
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.credentials.CredentialManager
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.ai.configureAppCheck
import com.example.data.FirestoreSyncRepository
import com.example.ui.AuthScreen
import com.example.ui.CloneScreen
import com.example.ui.PacksHubScreen
import com.example.ui.StudioScreen
import com.example.ui.SwaraViewModel
import com.example.ui.signOut
import com.example.ui.theme.AcidLime
import com.example.ui.theme.StudioSurface
import com.example.ui.theme.SwaraLabTheme
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

object Routes {
    const val STUDIO = "studio"
    const val CLONE = "clone"
    const val PACKS = "packs"
}

private data class NavDestination(
    val route: String,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // STEP 1: Configure App Check with launch intent before any UI or ViewModels.
        configureAppCheck(this, intent)

        enableEdgeToEdge()
        setContent {
            SwaraLabTheme(darkTheme = true) {
                AawazLabRoot()
            }
        }
    }
}

@Composable
fun AawazLabRoot() {
    val auth = remember { Firebase.auth }
    var currentUser by remember { mutableStateOf(auth.currentUser) }

    DisposableEffect(auth) {
        val listener = FirebaseAuth.AuthStateListener { firebaseAuth ->
            currentUser = firebaseAuth.currentUser
        }
        auth.addAuthStateListener(listener)
        onDispose {
            auth.removeAuthStateListener(listener)
        }
    }

    val user = currentUser
    if (user == null) {
        AuthScreen(
            onAuthSuccess = {
                currentUser = auth.currentUser
            }
        )
    } else {
        val uid = user.uid
        val displayName = user.displayName?.takeIf { it.isNotBlank() }
            ?: user.email?.substringBefore("@")
            ?: "Creator"
        val context = LocalContext.current
        val appContext = remember(context) { context.applicationContext }

        key(uid) {
            val viewModel: SwaraViewModel = viewModel(
                key = uid,
                factory = viewModelFactory {
                    initializer {
                        val db = FirebaseFirestore.getInstance(
                            appContext.getString(R.string.firestore_database_id)
                        )
                        val firestoreSync = FirestoreSyncRepository(db)
                        SwaraViewModel(
                            appContext = appContext,
                            firestoreSync = firestoreSync,
                            currentUserId = uid,
                            currentUserDisplayName = displayName
                        )
                    }
                }
            )
            AawazLabApp(
                viewModel = viewModel,
                userDisplayName = displayName
            )
        }
    }
}

@Composable
fun AawazLabApp(
    viewModel: SwaraViewModel,
    userDisplayName: String
) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route ?: Routes.STUDIO
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val voices by viewModel.voices.collectAsStateWithLifecycle()
    val clips by viewModel.clips.collectAsStateWithLifecycle()
    val reviews by viewModel.reviews.collectAsStateWithLifecycle()
    val apiConfigs by viewModel.apiConfigs.collectAsStateWithLifecycle()
    val offlineLocales by viewModel.offlineLocales.collectAsStateWithLifecycle()
    val offlineVoices by viewModel.offlineVoices.collectAsStateWithLifecycle()
    val selectedOfflineVoiceId by viewModel.selectedOfflineVoiceId.collectAsStateWithLifecycle()
    val selectedVoiceId by viewModel.selectedVoiceId.collectAsStateWithLifecycle()
    val scriptText by viewModel.scriptText.collectAsStateWithLifecycle()
    val selectedEmotion by viewModel.selectedEmotion.collectAsStateWithLifecycle()
    val emotionIntensity by viewModel.emotionIntensity.collectAsStateWithLifecycle()
    val detectedEmotionCue by viewModel.detectedEmotionCue.collectAsStateWithLifecycle()
    val emotionState by viewModel.emotionState.collectAsStateWithLifecycle()
    val pitch by viewModel.pitch.collectAsStateWithLifecycle()
    val speed by viewModel.speed.collectAsStateWithLifecycle()
    val preferOffline by viewModel.preferOffline.collectAsStateWithLifecycle()
    val ttsState by viewModel.ttsState.collectAsStateWithLifecycle()
    val polishState by viewModel.polishState.collectAsStateWithLifecycle()
    val cloneState by viewModel.cloneState.collectAsStateWithLifecycle()
    val pendingSampleFile by viewModel.pendingSampleFile.collectAsStateWithLifecycle()
    val recordingState by viewModel.recordingState.collectAsStateWithLifecycle()
    val playbackState by viewModel.playbackState.collectAsStateWithLifecycle()
    val apiVoicesResult by viewModel.apiVoicesResult.collectAsStateWithLifecycle()
    val bannerMessage by viewModel.bannerMessage.collectAsStateWithLifecycle()
    val isExportingClip by viewModel.isExportingClip.collectAsStateWithLifecycle()

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, viewModel) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refreshOfflineStatuses()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    val selectedVoice = remember(voices, selectedVoiceId) {
        voices.firstOrNull { it.id == selectedVoiceId } ?: voices.firstOrNull()
    }

    LaunchedEffect(bannerMessage) {
        val msg = bannerMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearBanner()
        }
    }

    val destinations = remember {
        listOf(
            NavDestination(
                route = Routes.STUDIO,
                labelRes = R.string.nav_studio,
                selectedIcon = Icons.Rounded.GraphicEq,
                unselectedIcon = Icons.Outlined.GraphicEq,
                testTag = "nav_studio"
            ),
            NavDestination(
                route = Routes.CLONE,
                labelRes = R.string.nav_clone,
                selectedIcon = Icons.Rounded.Mic,
                unselectedIcon = Icons.Outlined.Mic,
                testTag = "nav_clone"
            ),
            NavDestination(
                route = Routes.PACKS,
                labelRes = R.string.nav_packs,
                selectedIcon = Icons.Rounded.CloudDownload,
                unselectedIcon = Icons.Outlined.CloudDownload,
                testTag = "nav_packs"
            )
        )
    }

    fun navigateTopLevel(route: String) {
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        contentWindowInsets = WindowInsets.safeDrawing,
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        bottomBar = {
            NavigationBar(
                containerColor = StudioSurface
            ) {
                destinations.forEach { dest ->
                    val selected = currentRoute == dest.route
                    NavigationBarItem(
                        selected = selected,
                        onClick = { navigateTopLevel(dest.route) },
                        modifier = Modifier.testTag(dest.testTag),
                        icon = {
                            Icon(
                                imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                contentDescription = stringResource(dest.labelRes)
                            )
                        },
                        label = {
                            Text(
                                text = stringResource(dest.labelRes),
                                style = MaterialTheme.typography.labelLarge
                            )
                        },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = AcidLime,
                            selectedTextColor = AcidLime,
                            indicatorColor = AcidLime.copy(alpha = 0.16f),
                            unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    )
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            NavHost(
                navController = navController,
                startDestination = Routes.STUDIO
            ) {
                composable(Routes.STUDIO) {
                    StudioScreen(
                        voices = voices,
                        selectedVoice = selectedVoice,
                        clips = clips,
                        offlineLocales = offlineLocales,
                        offlineVoices = offlineVoices,
                        selectedOfflineVoiceId = selectedOfflineVoiceId,
                        scriptText = scriptText,
                        selectedEmotion = selectedEmotion,
                        emotionIntensity = emotionIntensity,
                        detectedEmotionCue = detectedEmotionCue,
                        emotionState = emotionState,
                        pitch = pitch,
                        speed = speed,
                        preferOffline = preferOffline,
                        ttsState = ttsState,
                        polishState = polishState,
                        playbackState = playbackState,
                        onSelectVoice = viewModel::selectVoice,
                        onSelectOfflineVoice = viewModel::selectOfflineVoice,
                        onOpenOfflinePackDownloader = { viewModel.openDeviceTtsInstaller(context) },
                        onScriptChange = viewModel::updateScriptText,
                        onApplyQuickPrompt = viewModel::applyQuickPrompt,
                        onPolishWithGemini = { viewModel.polishScript(selectedVoice) },
                        onAutoInfuseEmotion = { viewModel.autoInfuseEmotion(selectedVoice) },
                        onSelectEmotion = viewModel::selectEmotion,
                        onSelectEmotionIntensity = viewModel::selectEmotionIntensity,
                        onPitchChange = viewModel::updatePitch,
                        onSpeedChange = viewModel::updateSpeed,
                        onResetToneDefaults = viewModel::resetToneDefaults,
                        onToggleOffline = viewModel::setPreferOffline,
                        onGenerateSpeech = { forceOffline -> viewModel.generateSpeech(selectedVoice, forceOffline) },
                        onTogglePlayClip = viewModel::togglePlayClip,
                        onDeleteClip = viewModel::deleteClip,
                        onOpenPacksTab = { navigateTopLevel(Routes.PACKS) },
                        isExportingClip = isExportingClip,
                        onClipFileMissingForDownload = viewModel::notifyClipMissingForDownload,
                        onDownloadClipToDownloads = { clip, format, onDone ->
                            viewModel.downloadClipToDownloads(context, clip, format, onDone)
                        },
                        onDownloadClipToUri = { clip, format, uri, fileName, onDone ->
                            viewModel.downloadClipToUri(context, clip, format, uri, fileName, onDone)
                        },
                        userDisplayName = userDisplayName,
                        onSignOutClick = {
                            viewModel.stopActiveAudio()
                            signOut(credentialManager, scope)
                        }
                    )
                }

                composable(Routes.CLONE) {
                    CloneScreen(
                        voices = voices,
                        recordingState = recordingState,
                        pendingSampleFile = pendingSampleFile,
                        cloneState = cloneState,
                        playbackState = playbackState,
                        onStartRecord = viewModel::startVoiceRecording,
                        onStopRecord = viewModel::stopVoiceRecording,
                        onImportAudio = viewModel::importAudioSample,
                        onClearSample = viewModel::clearPendingSample,
                        onTogglePlayFile = { id, path -> viewModel.playerManager.togglePlay(id, path) },
                        onCloneVoice = viewModel::createVoiceClone,
                        onUseVoiceInStudio = { voice ->
                            viewModel.selectVoice(voice)
                            navigateTopLevel(Routes.STUDIO)
                        },
                        onDeleteVoice = viewModel::deleteCustomVoice
                    )
                }

                composable(Routes.PACKS) {
                    PacksHubScreen(
                        voices = voices,
                        reviews = reviews,
                        apiConfigs = apiConfigs,
                        offlineLocales = offlineLocales,
                        playbackState = playbackState,
                        apiVoicesResult = apiVoicesResult,
                        onDownloadPack = viewModel::downloadPack,
                        onRemovePack = viewModel::removePack,
                        onDeleteCustomVoice = viewModel::deleteCustomVoice,
                        onPreviewPack = viewModel::previewVoicePack,
                        onUseVoiceInStudio = { voice ->
                            viewModel.selectVoice(voice)
                            navigateTopLevel(Routes.STUDIO)
                        },
                        onSubmitRating = viewModel::submitRating,
                        onOpenSystemTtsInstaller = { viewModel.openDeviceTtsInstaller(context) },
                        onFetchElevenLabsVoices = viewModel::fetchElevenLabsVoices,
                        onResetApiFetchState = viewModel::resetApiFetchState,
                        onSaveExternalApiVoice = viewModel::saveExternalApiVoice,
                        onDownloadPackFromUrl = viewModel::downloadPackFromUrl,
                        onRemoveApiConfig = viewModel::removeApiConfig
                    )
                }
            }
        }
    }
}
