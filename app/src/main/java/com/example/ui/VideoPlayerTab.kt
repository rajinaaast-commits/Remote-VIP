@file:OptIn(androidx.media3.common.util.UnstableApi::class)

package com.example.ui

import android.net.Uri
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddLink
import androidx.compose.material.icons.filled.AspectRatio
import androidx.compose.material.icons.filled.ClosedCaption
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.FastRewind
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.VideoFile
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material.icons.filled.Language
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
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
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.example.ui.theme.AuraAccentBorderGradient
import com.example.ui.theme.AuraAmber
import com.example.ui.theme.AuraCardDark
import com.example.ui.theme.AuraCyanDim
import com.example.ui.theme.AuraCyanGlow
import com.example.ui.theme.AuraCyanNeon
import com.example.ui.theme.AuraDarkBg
import com.example.ui.theme.AuraGreen
import com.example.ui.theme.AuraRed
import com.example.ui.theme.AuraSurfaceDark
import com.example.ui.theme.AuraTextMuted
import com.example.ui.theme.AuraTextPrimary
import com.example.ui.theme.AuraTextSecondary
import com.example.video.ActivePlayerBridge
import com.example.video.VideoDurationCategory
import com.example.video.VideoDurationDetector
import com.example.video.VideoItem
import com.example.video.VideoPlaybackPositionStore
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

private enum class AspectResizeOption(val label: String, val mode: Int) {
    FIT("FIT", AspectRatioFrameLayout.RESIZE_MODE_FIT),
    FILL("FILL", AspectRatioFrameLayout.RESIZE_MODE_FILL),
    ZOOM("ZOOM", AspectRatioFrameLayout.RESIZE_MODE_ZOOM)
}

private data class TrackOption(
    val label: String,
    val groupIndex: Int,
    val trackIndex: Int,
    val isSelected: Boolean
)

@Composable
fun VideoPlayerTab() {
    var activeSubMode by remember { mutableIntStateOf(0) }
    var queuedBrowserStream by remember { mutableStateOf<Pair<String, String?>?>(null) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .testTag("video_and_browser_tab_root")
    ) {
        // Dual-Mode Switcher: In-Built Browser Video Player vs Dedicated ExoPlayer (> 4 Min)
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 10.dp)
        ) {
            TvRemoteButton(
                text = "IN-BUILT BROWSER PLAYER",
                icon = Icons.Default.Language,
                isSmall = true,
                isAccent = activeSubMode == 0,
                isSecondary = activeSubMode != 0,
                onClick = { activeSubMode = 0 },
                testTag = "btn_mode_inbuilt_browser"
            )
            TvRemoteButton(
                text = "EXOPLAYER (> 4 MIN)",
                icon = Icons.Default.VideoLibrary,
                isSmall = true,
                isAccent = activeSubMode == 1,
                isSecondary = activeSubMode != 1,
                onClick = { activeSubMode = 1 },
                testTag = "btn_mode_exoplayer"
            )
            Text(
                text = if (activeSubMode == 0) {
                    "Watch web videos directly inside the built-in browser with fullscreen & >4m detector"
                } else {
                    "Play local/USB/stream videos with >4 min length detector & +90s intro skip"
                },
                color = AuraTextSecondary,
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
        ) {
            if (activeSubMode == 0) {
                BrowserVideoPlayerView(
                    onOpenStreamInExoPlayer = { url, title ->
                        queuedBrowserStream = url to title
                        activeSubMode = 1
                    }
                )
            } else {
                ExoPlayerVideoSection(
                    queuedStream = queuedBrowserStream,
                    onConsumedQueuedStream = { queuedBrowserStream = null }
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ExoPlayerVideoSection(
    queuedStream: Pair<String, String?>? = null,
    onConsumedQueuedStream: () -> Unit = {}
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val positionStore = remember { VideoPlaybackPositionStore(context) }

    val playlist = remember { mutableStateListOf<VideoItem>() }
    var currentVideoIndex by remember { mutableIntStateOf(-1) }
    var onlyLongVideosFilter by remember { mutableStateOf(false) }
    var isScanning by remember { mutableStateOf(false) }
    var scanSummary by remember { mutableStateOf("Pick videos, scan a USB/local folder, or paste a stream URL") }

    // Playback state
    var isPlaying by remember { mutableStateOf(false) }
    var isBuffering by remember { mutableStateOf(false) }
    var currentPositionMs by remember { mutableLongStateOf(0L) }
    var totalDurationMs by remember { mutableLongStateOf(0L) }
    var playbackSpeed by remember { mutableFloatStateOf(1.0f) }
    var aspectOption by remember { mutableStateOf(AspectResizeOption.FIT) }
    var isRepeatOne by remember { mutableStateOf(false) }
    var isFullscreen by remember { mutableStateOf(false) }
    var playerError by remember { mutableStateOf<String?>(null) }

    // Track state
    var latestTracks by remember { mutableStateOf(Tracks.EMPTY) }
    var showTracksDialog by remember { mutableStateOf(false) }
    var showAddUrlDialog by remember { mutableStateOf(false) }
    var urlInput by remember { mutableStateOf("") }
    var urlTitleInput by remember { mutableStateOf("") }

    // Slider drag state
    var isUserScrubbing by remember { mutableStateOf(false) }
    var scrubPositionMs by remember { mutableLongStateOf(0L) }

    // 1GB RAM tuned LoadControl for Haier 43" Android TV smooth playback & upscaling
    val player = remember {
        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(
                8_000,  // minBufferMs
                20_000, // maxBufferMs
                1_200,  // bufferForPlaybackMs
                2_500   // bufferForPlaybackAfterRebufferMs
            )
            .setTargetBufferBytes(8 * 1024 * 1024)
            .setPrioritizeTimeOverSizeThresholds(false)
            .setBackBuffer(2_000, false)
            .build()

        ExoPlayer.Builder(context)
            .setLoadControl(loadControl)
            .build()
    }

    val currentVideo = playlist.getOrNull(currentVideoIndex)
    val effectiveDurationMs = when {
        totalDurationMs > 0L -> totalDurationMs
        currentVideo != null && currentVideo.durationMs > 0L -> currentVideo.durationMs
        else -> -1L
    }
    val isCurrentVideoLong = VideoDurationDetector.isLongVideo(effectiveDurationMs)

    val displayedVideos = remember(playlist.toList(), onlyLongVideosFilter) {
        VideoDurationDetector.filterVideos(playlist, onlyLongVideosFilter)
    }
    val longVideoCount = VideoDurationDetector.countLongVideos(playlist)

    fun addOrUpdateVideos(newItems: List<VideoItem>, autoSelectFirstLongOrFirst: Boolean = true) {
        if (newItems.isEmpty()) return
        val existingIds = playlist.map { it.id }.toSet()
        val uniqueNew = newItems.filterNot { it.id in existingIds }
        playlist.addAll(uniqueNew)

        if (currentVideoIndex < 0 && playlist.isNotEmpty() && autoSelectFirstLongOrFirst) {
            val firstLongIdx = playlist.indexOfFirst { it.isLongVideo() }
            currentVideoIndex = if (firstLongIdx >= 0) firstLongIdx else 0
        }
        val detectedLong = VideoDurationDetector.countLongVideos(playlist)
        scanSummary = "Loaded ${playlist.size} video(s) • $detectedLong detected > 4 min"
    }

    fun playVideoAt(index: Int) {
        if (index !in playlist.indices) return
        currentVideo?.let { prev ->
            positionStore.savePosition(prev.id, player.currentPosition, effectiveDurationMs)
        }
        currentVideoIndex = index
        playerError = null
    }

    fun playNextVideo() {
        if (playlist.isEmpty()) return
        val pool = if (onlyLongVideosFilter) displayedVideos else playlist
        if (pool.isEmpty()) return
        val currentId = currentVideo?.id
        val poolPos = pool.indexOfFirst { it.id == currentId }
        val nextItem = pool[(poolPos + 1).mod(pool.size)]
        val targetIndex = playlist.indexOfFirst { it.id == nextItem.id }
        if (targetIndex >= 0) playVideoAt(targetIndex)
    }

    fun playPreviousVideo() {
        if (playlist.isEmpty()) return
        val pool = if (onlyLongVideosFilter) displayedVideos else playlist
        if (pool.isEmpty()) return
        val currentId = currentVideo?.id
        val poolPos = pool.indexOfFirst { it.id == currentId }
        val prevItem = pool[(if (poolPos <= 0) pool.lastIndex else poolPos - 1)]
        val targetIndex = playlist.indexOfFirst { it.id == prevItem.id }
        if (targetIndex >= 0) playVideoAt(targetIndex)
    }

    // Back handler exits fullscreen cleanly
    BackHandler(enabled = isFullscreen) {
        isFullscreen = false
    }

    // Initial scoped MediaStore check (graceful, zero broad permission required)
    LaunchedEffect(Unit) {
        isScanning = true
        val scopedItems = VideoDurationDetector.scanAccessibleMediaStore(context)
        if (scopedItems.isNotEmpty()) {
            addOrUpdateVideos(scopedItems)
        }
        isScanning = false
    }

    // Load stream handed off from the In-Built Browser Player
    LaunchedEffect(queuedStream) {
        val stream = queuedStream ?: return@LaunchedEffect
        isScanning = true
        val item = VideoDurationDetector.inspectVideoUri(
            context = context,
            uri = Uri.parse(stream.first),
            sourceLabel = "Browser Stream",
            knownTitle = stream.second
        )
        addOrUpdateVideos(listOf(item), autoSelectFirstLongOrFirst = false)
        val idx = playlist.indexOfFirst { it.id == item.id }
        if (idx >= 0) playVideoAt(idx)
        isScanning = false
        onConsumedQueuedStream()
    }

    // Bind active ExoPlayer item whenever currentVideoIndex changes
    LaunchedEffect(currentVideo?.id) {
        val video = currentVideo ?: return@LaunchedEffect
        playerError = null
        totalDurationMs = if (video.durationMs > 0L) video.durationMs else 0L
        currentPositionMs = 0L

        player.setMediaItem(MediaItem.fromUri(video.uri))
        player.prepare()
        val savedPos = positionStore.getPosition(video.id)
        if (savedPos > 5_000L && (video.durationMs <= 0L || savedPos < video.durationMs - 10_000L)) {
            player.seekTo(savedPos)
        }
        player.playWhenReady = true
    }

    // Listen to ExoPlayer events & update real > 4 min detection dynamically
    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                isBuffering = playbackState == Player.STATE_BUFFERING
                if (playbackState == Player.STATE_READY) {
                    val liveDuration = player.duration
                    if (liveDuration != C.TIME_UNSET && liveDuration > 0L) {
                        totalDurationMs = liveDuration
                        val idx = currentVideoIndex
                        if (idx in playlist.indices && playlist[idx].durationMs != liveDuration) {
                            playlist[idx] = playlist[idx].copy(durationMs = liveDuration)
                            val detectedLong = VideoDurationDetector.countLongVideos(playlist)
                            scanSummary = "Loaded ${playlist.size} video(s) • $detectedLong detected > 4 min"
                        }
                    }
                } else if (playbackState == Player.STATE_ENDED) {
                    currentVideo?.let { positionStore.clearPosition(it.id) }
                    if (isRepeatOne) {
                        player.seekTo(0L)
                        player.playWhenReady = true
                    } else if (playlist.size > 1) {
                        playNextVideo()
                    }
                }
            }

            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
            }

            override fun onTracksChanged(tracks: Tracks) {
                latestTracks = tracks
            }

            override fun onPlayerError(error: PlaybackException) {
                isBuffering = false
                playerError = "Playback failed (${error.errorCodeName}): Check file format or network stream."
            }
        }
        player.addListener(listener)

        val bridgeControls = object : ActivePlayerBridge.PlayerControls {
            override fun togglePlayPause() {
                if (player.isPlaying) player.pause() else player.play()
            }

            override fun playNext() {
                playNextVideo()
            }

            override fun playPrevious() {
                playPreviousVideo()
            }
        }
        ActivePlayerBridge.register(bridgeControls)

        onDispose {
            ActivePlayerBridge.unregister(bridgeControls)
            currentVideo?.let {
                positionStore.savePosition(it.id, player.currentPosition, totalDurationMs)
            }
            player.removeListener(listener)
            player.release()
        }
    }

    // Pause cleanly when app goes to background
    DisposableEffect(lifecycleOwner, player) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE || event == Lifecycle.Event.ON_STOP) {
                currentVideo?.let {
                    positionStore.savePosition(it.id, player.currentPosition, totalDurationMs)
                }
                player.pause()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    // Smooth timeline position ticker & periodic resume-point persistence for > 4 min videos
    LaunchedEffect(player, isPlaying, currentVideo?.id) {
        var tickCount = 0
        while (isActive) {
            if (!isUserScrubbing) {
                currentPositionMs = player.currentPosition.coerceAtLeast(0L)
                val dur = player.duration
                if (dur != C.TIME_UNSET && dur > 0L) {
                    totalDurationMs = dur
                }
            }
            tickCount++
            if (isPlaying && tickCount % 10 == 0) {
                currentVideo?.let {
                    positionStore.savePosition(it.id, player.currentPosition, totalDurationMs)
                }
            }
            delay(400L)
        }
    }

    // Play-Policy compliant Photo Picker (no READ_MEDIA_VIDEO / READ_EXTERNAL_STORAGE required)
    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(20)
    ) { uris ->
        if (uris.isNotEmpty()) {
            scope.launch {
                isScanning = true
                val inspected = uris.map { uri ->
                    VideoDurationDetector.inspectVideoUri(context, uri, "Photo Picker")
                }
                addOrUpdateVideos(inspected)
                isScanning = false
            }
        }
    }

    // SAF Document Picker for any video file formats (MKV, AVI, MP4, USB OTG files)
    val openDocumentsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) {
            scope.launch {
                isScanning = true
                val inspected = uris.map { uri ->
                    VideoDurationDetector.inspectVideoUri(context, uri, "Storage File")
                }
                addOrUpdateVideos(inspected)
                isScanning = false
            }
        }
    }

    // SAF Folder / USB Drive Tree Scanner (recursively checks lengths and flags > 4 min videos)
    val folderScannerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { treeUri ->
        if (treeUri != null) {
            scope.launch {
                isScanning = true
                val scanned = VideoDurationDetector.scanDocumentTreeForVideos(context, treeUri)
                if (scanned.isEmpty()) {
                    Toast.makeText(context, "No supported video files found in selected folder.", Toast.LENGTH_SHORT).show()
                } else {
                    addOrUpdateVideos(scanned)
                    val over4Min = scanned.count { it.isLongVideo() }
                    Toast.makeText(
                        context,
                        "Scanned ${scanned.size} videos — $over4Min longer than 4 minutes!",
                        Toast.LENGTH_LONG
                    ).show()
                }
                isScanning = false
            }
        }
    }

    if (showAddUrlDialog) {
        AlertDialog(
            onDismissRequest = { showAddUrlDialog = false },
            containerColor = AuraSurfaceDark,
            titleContentColor = AuraCyanNeon,
            textContentColor = AuraTextPrimary,
            title = { Text("Add Stream or Network Video URL", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Supports MP4, MKV, HLS (.m3u8), and DASH (.mpd). ExoPlayer inspects exact duration on load to flag > 4 min videos.",
                        color = AuraTextSecondary,
                        fontSize = 12.sp
                    )
                    OutlinedTextField(
                        value = urlTitleInput,
                        onValueChange = { urlTitleInput = it },
                        label = { Text("Title (Optional)") },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = AuraTextPrimary,
                            unfocusedTextColor = AuraTextPrimary,
                            focusedBorderColor = AuraCyanNeon,
                            unfocusedBorderColor = AuraCyanDim
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("input_stream_title")
                    )
                    OutlinedTextField(
                        value = urlInput,
                        onValueChange = { urlInput = it },
                        label = { Text("Video URL (https://...)") },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = AuraTextPrimary,
                            unfocusedTextColor = AuraTextPrimary,
                            focusedBorderColor = AuraCyanNeon,
                            unfocusedBorderColor = AuraCyanDim
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("input_stream_url")
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val trimmed = urlInput.trim()
                        if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) {
                            val parsedUri = Uri.parse(trimmed)
                            val customTitle = urlTitleInput.trim().ifBlank { null }
                            showAddUrlDialog = false
                            urlInput = ""
                            urlTitleInput = ""
                            scope.launch {
                                isScanning = true
                                val item = VideoDurationDetector.inspectVideoUri(
                                    context = context,
                                    uri = parsedUri,
                                    sourceLabel = "Network Stream",
                                    knownTitle = customTitle
                                )
                                addOrUpdateVideos(listOf(item), autoSelectFirstLongOrFirst = false)
                                val idx = playlist.indexOfFirst { it.id == item.id }
                                if (idx >= 0) playVideoAt(idx)
                                isScanning = false
                            }
                        } else {
                            Toast.makeText(context, "Enter a valid http:// or https:// URL", Toast.LENGTH_SHORT).show()
                        }
                    },
                    modifier = Modifier.testTag("btn_confirm_stream_url")
                ) {
                    Text("LOAD & DETECT", color = AuraCyanNeon, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddUrlDialog = false }) {
                    Text("CANCEL", color = AuraTextSecondary)
                }
            }
        )
    }

    if (showTracksDialog) {
        TracksSelectionDialog(
            tracks = latestTracks,
            onSelectTrack = { groupIndex, trackIndex ->
                val group = latestTracks.groups.getOrNull(groupIndex) ?: return@TracksSelectionDialog
                player.trackSelectionParameters = player.trackSelectionParameters
                    .buildUpon()
                    .setOverrideForType(TrackSelectionOverride(group.mediaTrackGroup, trackIndex))
                    .build()
                showTracksDialog = false
            },
            onDisableSubtitles = {
                player.trackSelectionParameters = player.trackSelectionParameters
                    .buildUpon()
                    .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
                    .build()
                showTracksDialog = false
            },
            onEnableSubtitles = {
                player.trackSelectionParameters = player.trackSelectionParameters
                    .buildUpon()
                    .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
                    .clearOverridesOfType(C.TRACK_TYPE_TEXT)
                    .build()
                showTracksDialog = false
            },
            onDismiss = { showTracksDialog = false }
        )
    }

    if (isFullscreen) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
                .testTag("fullscreen_video_container")
        ) {
            ExoPlayerSurface(
                player = player,
                resizeMode = aspectOption.mode,
                modifier = Modifier.fillMaxSize()
            )

            // Top overlay bar with > 4 min badge & Exit Fullscreen
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color.Black.copy(alpha = 0.6f))
                    .padding(horizontal = 16.dp, vertical = 10.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    DurationDetectionBadge(
                        durationMs = effectiveDurationMs,
                        modifier = Modifier.testTag("badge_fullscreen_duration_status")
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = currentVideo?.title ?: "Aura Video Player",
                        color = Color.White,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                TvRemoteButton(
                    text = "EXIT FULLSCREEN",
                    icon = Icons.Default.FullscreenExit,
                    isSmall = true,
                    isAccent = true,
                    onClick = { isFullscreen = false },
                    testTag = "btn_exit_fullscreen"
                )
            }

            // Bottom compact transport bar
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .background(Color.Black.copy(alpha = 0.68f))
                    .padding(horizontal = 16.dp, vertical = 10.dp)
            ) {
                IconButton(
                    onClick = { if (player.isPlaying) player.pause() else player.play() },
                    modifier = Modifier.size(48.dp).testTag("btn_fs_play_pause")
                ) {
                    Icon(
                        imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                        contentDescription = if (isPlaying) "Pause" else "Play",
                        tint = AuraCyanNeon
                    )
                }
                Text(
                    text = "${VideoDurationDetector.formatDuration(currentPositionMs)} / ${VideoDurationDetector.formatDuration(effectiveDurationMs)}",
                    color = Color.White,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                )
                Slider(
                    value = if (effectiveDurationMs > 0L) {
                        ((if (isUserScrubbing) scrubPositionMs else currentPositionMs).toFloat() / effectiveDurationMs.toFloat()).coerceIn(0f, 1f)
                    } else 0f,
                    onValueChange = { frac ->
                        if (effectiveDurationMs > 0L) {
                            isUserScrubbing = true
                            scrubPositionMs = (frac * effectiveDurationMs).toLong()
                        }
                    },
                    onValueChangeFinished = {
                        if (isUserScrubbing) {
                            player.seekTo(scrubPositionMs)
                            isUserScrubbing = false
                        }
                    },
                    colors = SliderDefaults.colors(
                        thumbColor = AuraCyanNeon,
                        activeTrackColor = AuraCyanNeon
                    ),
                    modifier = Modifier.weight(1f)
                )
                TvRemoteButton(
                    text = "+90s INTRO",
                    isSmall = true,
                    isSecondary = true,
                    onClick = { player.seekTo((player.currentPosition + 90_000L).coerceAtMost(effectiveDurationMs.coerceAtLeast(0L))) },
                    testTag = "btn_fs_skip_intro"
                )
            }
        }
        return
    }

    // Standard Two-Pane TV & Tablet Adaptive Layout
    Row(
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        modifier = Modifier
            .fillMaxSize()
            .testTag("video_player_tab_root")
    ) {
        // Left Pane: Advanced ExoPlayer Viewport + Pro Transport & > 4 Min Detection HUD
        Card(
            colors = CardDefaults.cardColors(containerColor = AuraSurfaceDark),
            border = BorderStroke(1.dp, AuraAccentBorderGradient),
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier
                .weight(1.35f)
                .fillMaxHeight()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(14.dp)
            ) {
                // Header with Title + Live > 4 Min Detection Badge
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = currentVideo?.title ?: "AURA ADVANCED VIDEO PLAYER",
                            color = AuraTextPrimary,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = if (currentVideo != null) {
                                "${currentVideo.sourceLabel} • ${currentVideo.resolutionLabel} • ${VideoDurationDetector.formatFileSize(currentVideo.sizeBytes)}"
                            } else {
                                "Hardware-accelerated Media3 ExoPlayer • Auto-detects videos > 4:00"
                            },
                            color = AuraTextSecondary,
                            fontSize = 11.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Spacer(modifier = Modifier.width(8.dp))

                    DurationDetectionBadge(
                        durationMs = effectiveDurationMs,
                        modifier = Modifier.testTag("badge_player_duration_status")
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                // Video Surface Box
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color.Black)
                        .border(
                            1.dp,
                            if (isCurrentVideoLong) AuraGreen.copy(alpha = 0.65f) else AuraCyanDim.copy(alpha = 0.25f),
                            RoundedCornerShape(14.dp)
                        )
                ) {
                    if (currentVideo != null) {
                        ExoPlayerSurface(
                            player = player,
                            resizeMode = aspectOption.mode,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                            modifier = Modifier.padding(24.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.VideoLibrary,
                                contentDescription = "No video loaded",
                                tint = AuraCyanNeon,
                                modifier = Modifier.size(44.dp)
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            Text(
                                text = "SELECT VIDEOS OR SCAN A FOLDER TO DETECT > 4 MIN VIDEOS",
                                color = AuraTextPrimary,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "Use Pick Videos, Scan Folder / USB, or Add URL on the right panel.",
                                color = AuraTextSecondary,
                                fontSize = 11.sp
                            )
                        }
                    }

                    if (isBuffering) {
                        CircularProgressIndicator(
                            color = AuraCyanNeon,
                            modifier = Modifier.size(40.dp)
                        )
                    }

                    if (playerError != null) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .fillMaxWidth()
                                .background(AuraRed.copy(alpha = 0.85f))
                                .padding(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = playerError!!,
                                color = Color.White,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                // Seekbar + Live Time Telemetry
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = VideoDurationDetector.formatDuration(if (isUserScrubbing) scrubPositionMs else currentPositionMs),
                        color = AuraCyanNeon,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Slider(
                        value = if (effectiveDurationMs > 0L) {
                            ((if (isUserScrubbing) scrubPositionMs else currentPositionMs).toFloat() / effectiveDurationMs.toFloat()).coerceIn(0f, 1f)
                        } else 0f,
                        onValueChange = { frac ->
                            if (effectiveDurationMs > 0L) {
                                isUserScrubbing = true
                                scrubPositionMs = (frac * effectiveDurationMs).toLong()
                            }
                        },
                        onValueChangeFinished = {
                            if (isUserScrubbing) {
                                player.seekTo(scrubPositionMs)
                                isUserScrubbing = false
                            }
                        },
                        colors = SliderDefaults.colors(
                            thumbColor = AuraCyanNeon,
                            activeTrackColor = AuraCyanNeon,
                            inactiveTrackColor = AuraCardDark
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("slider_video_seek")
                    )
                    Text(
                        text = VideoDurationDetector.formatDuration(effectiveDurationMs),
                        color = if (isCurrentVideoLong) AuraGreen else AuraTextSecondary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                // Primary Transport Controls
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    TvRemoteButton(
                        text = "PREV",
                        icon = Icons.Default.SkipPrevious,
                        isSmall = true,
                        isSecondary = true,
                        onClick = { playPreviousVideo() },
                        testTag = "btn_video_prev"
                    )
                    TvRemoteButton(
                        text = "-10s",
                        icon = Icons.Default.FastRewind,
                        isSmall = true,
                        isSecondary = true,
                        onClick = { player.seekTo((player.currentPosition - 10_000L).coerceAtLeast(0L)) },
                        testTag = "btn_video_rew_10"
                    )
                    TvRemoteButton(
                        text = if (isPlaying) "PAUSE" else "PLAY",
                        icon = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                        isSmall = true,
                        isAccent = true,
                        onClick = {
                            if (currentVideo == null && playlist.isNotEmpty()) {
                                playVideoAt(0)
                            } else if (player.isPlaying) {
                                player.pause()
                            } else {
                                player.play()
                            }
                        },
                        testTag = "btn_video_play_pause"
                    )
                    TvRemoteButton(
                        text = "+10s",
                        icon = Icons.Default.FastForward,
                        isSmall = true,
                        isSecondary = true,
                        onClick = {
                            val maxPos = effectiveDurationMs.coerceAtLeast(0L)
                            player.seekTo((player.currentPosition + 10_000L).coerceAtMost(if (maxPos > 0L) maxPos else Long.MAX_VALUE))
                        },
                        testTag = "btn_video_fwd_10"
                    )
                    TvRemoteButton(
                        text = "NEXT",
                        icon = Icons.Default.SkipNext,
                        isSmall = true,
                        isSecondary = true,
                        onClick = { playNextVideo() },
                        testTag = "btn_video_next"
                    )
                    TvRemoteButton(
                        text = "+90s INTRO",
                        isSmall = true,
                        isAccent = isCurrentVideoLong,
                        isSecondary = !isCurrentVideoLong,
                        onClick = {
                            val maxPos = effectiveDurationMs.coerceAtLeast(0L)
                            player.seekTo((player.currentPosition + 90_000L).coerceAtMost(if (maxPos > 0L) maxPos else Long.MAX_VALUE))
                        },
                        testTag = "btn_video_skip_intro"
                    )
                    TvRemoteButton(
                        text = "${playbackSpeed}x",
                        icon = Icons.Default.Speed,
                        isSmall = true,
                        isSecondary = true,
                        onClick = {
                            val speeds = listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 2.0f)
                            val next = speeds[(speeds.indexOf(playbackSpeed) + 1) % speeds.size]
                            playbackSpeed = next
                            player.playbackParameters = PlaybackParameters(next)
                        },
                        testTag = "btn_video_speed"
                    )
                    TvRemoteButton(
                        text = aspectOption.label,
                        icon = Icons.Default.AspectRatio,
                        isSmall = true,
                        isSecondary = true,
                        onClick = {
                            val options = AspectResizeOption.entries
                            aspectOption = options[(options.indexOf(aspectOption) + 1) % options.size]
                        },
                        testTag = "btn_video_aspect"
                    )
                    TvRemoteButton(
                        text = if (isRepeatOne) "LOOP: ON" else "LOOP: OFF",
                        icon = Icons.Default.Repeat,
                        isSmall = true,
                        isAccent = isRepeatOne,
                        isSecondary = !isRepeatOne,
                        onClick = { isRepeatOne = !isRepeatOne },
                        testTag = "btn_video_repeat"
                    )
                    TvRemoteButton(
                        text = "TRACKS",
                        icon = Icons.Default.ClosedCaption,
                        isSmall = true,
                        isSecondary = true,
                        onClick = { showTracksDialog = true },
                        testTag = "btn_video_tracks"
                    )
                    TvRemoteButton(
                        text = "FULL",
                        icon = Icons.Default.Fullscreen,
                        isSmall = true,
                        isSecondary = true,
                        onClick = { isFullscreen = true },
                        testTag = "btn_video_fullscreen"
                    )
                }
            }
        }

        // Right Pane: > 4 Minute Video Detector Scanner & Playlist
        Card(
            colors = CardDefaults.cardColors(containerColor = AuraSurfaceDark),
            border = BorderStroke(1.dp, AuraAccentBorderGradient),
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier
                .weight(0.95f)
                .fillMaxHeight()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(14.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.Timer,
                            contentDescription = "Duration Detector",
                            tint = AuraCyanNeon,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "> 4 MIN DETECTOR",
                            color = AuraCyanNeon,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (longVideoCount > 0) AuraGreen.copy(alpha = 0.2f) else AuraCardDark)
                            .border(
                                1.dp,
                                if (longVideoCount > 0) AuraGreen else AuraCyanDim.copy(alpha = 0.3f),
                                RoundedCornerShape(10.dp)
                            )
                            .padding(horizontal = 8.dp, vertical = 3.dp)
                    ) {
                        Text(
                            text = "LONG (>4M): $longVideoCount / ${playlist.size}",
                            color = if (longVideoCount > 0) AuraGreen else AuraTextSecondary,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.testTag("text_long_video_count")
                        )
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = scanSummary,
                    color = AuraTextSecondary,
                    fontSize = 11.sp
                )

                Spacer(modifier = Modifier.height(10.dp))

                // Source discovery buttons (Zero broad permission required)
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    TvRemoteButton(
                        text = "PICK VIDEOS",
                        icon = Icons.Default.VideoLibrary,
                        isSmall = true,
                        isAccent = true,
                        onClick = {
                            photoPickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)
                            )
                        },
                        modifier = Modifier.weight(1f),
                        testTag = "btn_pick_videos"
                    )
                    TvRemoteButton(
                        text = "SCAN FOLDER",
                        icon = Icons.Default.FolderOpen,
                        isSmall = true,
                        isSecondary = true,
                        onClick = { folderScannerLauncher.launch(null) },
                        modifier = Modifier.weight(1f),
                        testTag = "btn_scan_folder"
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))

                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    TvRemoteButton(
                        text = "OPEN FILES",
                        icon = Icons.Default.VideoFile,
                        isSmall = true,
                        isSecondary = true,
                        onClick = { openDocumentsLauncher.launch(arrayOf("video/*")) },
                        modifier = Modifier.weight(1f),
                        testTag = "btn_open_video_files"
                    )
                    TvRemoteButton(
                        text = "ADD URL",
                        icon = Icons.Default.AddLink,
                        isSmall = true,
                        isSecondary = true,
                        onClick = { showAddUrlDialog = true },
                        modifier = Modifier.weight(1f),
                        testTag = "btn_add_video_url"
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                // Filter Toggle Row: All Videos vs Only > 4 Min Detected
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    TvRemoteButton(
                        text = "ALL (${playlist.size})",
                        isSmall = true,
                        isAccent = !onlyLongVideosFilter,
                        isSecondary = onlyLongVideosFilter,
                        onClick = { onlyLongVideosFilter = false },
                        modifier = Modifier.weight(1f),
                        testTag = "btn_filter_all_videos"
                    )
                    TvRemoteButton(
                        text = "> 4 MIN ONLY ($longVideoCount)",
                        isSmall = true,
                        isAccent = onlyLongVideosFilter,
                        isSecondary = !onlyLongVideosFilter,
                        onClick = { onlyLongVideosFilter = true },
                        modifier = Modifier.weight(1.2f),
                        testTag = "btn_filter_long_videos"
                    )
                }

                if (isScanning) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        CircularProgressIndicator(
                            color = AuraCyanNeon,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Inspecting video durations...",
                            color = AuraCyanNeon,
                            fontSize = 11.sp
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                if (displayedVideos.isEmpty()) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color(0xFF120A06))
                            .border(1.dp, AuraCyanDim.copy(alpha = 0.28f), RoundedCornerShape(12.dp))
                            .padding(16.dp)
                    ) {
                        Text(
                            text = if (onlyLongVideosFilter && playlist.isNotEmpty()) {
                                "No videos longer than 4 minutes (4:00) detected yet in current list."
                            } else {
                                "Library empty. Tap PICK VIDEOS, SCAN FOLDER (USB/TV), OPEN FILES, or ADD URL to inspect video lengths."
                            },
                            color = AuraTextMuted,
                            fontSize = 12.sp
                        )
                    }
                } else {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .testTag("video_playlist_column")
                    ) {
                        itemsIndexed(displayedVideos, key = { _, item -> item.id }) { _, item ->
                            val isSelected = currentVideo?.id == item.id
                            val isLong = item.isLongVideo()
                            val interactionSource = remember { MutableInteractionSource() }
                            val isFocused by interactionSource.collectIsFocusedAsState()

                            Surface(
                                onClick = {
                                    val idx = playlist.indexOfFirst { it.id == item.id }
                                    if (idx >= 0) playVideoAt(idx)
                                },
                                interactionSource = interactionSource,
                                shape = RoundedCornerShape(12.dp),
                                color = when {
                                    isSelected -> AuraCyanGlow.copy(alpha = 0.22f)
                                    else -> AuraCardDark
                                },
                                border = BorderStroke(
                                    width = if (isFocused || isSelected) 2.dp else 1.dp,
                                    color = when {
                                        isFocused -> AuraCyanNeon
                                        isSelected -> AuraCyanNeon
                                        isLong -> AuraGreen.copy(alpha = 0.5f)
                                        else -> AuraCyanDim.copy(alpha = 0.25f)
                                    }
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .focusable(interactionSource = interactionSource)
                                    .testTag("video_item_${item.id.hashCode()}")
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = item.title,
                                            color = AuraTextPrimary,
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Spacer(modifier = Modifier.height(3.dp))
                                        Text(
                                            text = "${VideoDurationDetector.formatDuration(item.durationMs)} • ${item.sourceLabel} • ${item.resolutionLabel}",
                                            color = AuraTextSecondary,
                                            fontSize = 11.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(8.dp))
                                    DurationDetectionBadge(durationMs = item.durationMs)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ExoPlayerSurface(
    player: ExoPlayer,
    resizeMode: Int,
    modifier: Modifier = Modifier
) {
    AndroidView(
        factory = { ctx ->
            PlayerView(ctx).apply {
                this.player = player
                useController = false
                keepScreenOn = true
                this.resizeMode = resizeMode
                layoutParams = FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                )
            }
        },
        update = { view ->
            if (view.player !== player) {
                view.player = player
            }
            if (view.resizeMode != resizeMode) {
                view.resizeMode = resizeMode
            }
        },
        modifier = modifier
    )
}

@Composable
private fun DurationDetectionBadge(
    durationMs: Long,
    modifier: Modifier = Modifier
) {
    val category = VideoDurationDetector.classifyDuration(durationMs)
    val (label, bgColor, fgColor) = when (category) {
        VideoDurationCategory.LONG_OVER_4_MIN -> Triple(
            "> 4 MIN DETECTED",
            AuraGreen.copy(alpha = 0.22f),
            AuraGreen
        )
        VideoDurationCategory.SHORT_OR_STANDARD -> Triple(
            "≤ 4 MIN CLIP",
            AuraAmber.copy(alpha = 0.18f),
            AuraAmber
        )
        VideoDurationCategory.PROBING -> Triple(
            "DETECTING…",
            AuraCardDark,
            AuraCyanNeon
        )
    }

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(bgColor)
            .border(1.dp, fgColor.copy(alpha = 0.6f), RoundedCornerShape(8.dp))
            .padding(horizontal = 8.dp, vertical = 4.dp)
    ) {
        Text(
            text = label,
            color = fgColor,
            fontSize = 10.sp,
            fontWeight = FontWeight.ExtraBold
        )
    }
}

@Composable
private fun TracksSelectionDialog(
    tracks: Tracks,
    onSelectTrack: (groupIndex: Int, trackIndex: Int) -> Unit,
    onDisableSubtitles: () -> Unit,
    onEnableSubtitles: () -> Unit,
    onDismiss: () -> Unit
) {
    val audioOptions = remember(tracks) {
        buildList {
            tracks.groups.forEachIndexed { gIdx, group ->
                if (group.type == C.TRACK_TYPE_AUDIO) {
                    for (tIdx in 0 until group.length) {
                        val format = group.getTrackFormat(tIdx)
                        val lang = format.language ?: "Default"
                        val label = format.label ?: "Audio Track ${size + 1} ($lang)"
                        add(TrackOption(label, gIdx, tIdx, group.isTrackSelected(tIdx)))
                    }
                }
            }
        }
    }
    val textOptions = remember(tracks) {
        buildList {
            tracks.groups.forEachIndexed { gIdx, group ->
                if (group.type == C.TRACK_TYPE_TEXT) {
                    for (tIdx in 0 until group.length) {
                        val format = group.getTrackFormat(tIdx)
                        val lang = format.language ?: "Unknown"
                        val label = format.label ?: "Subtitle ${size + 1} ($lang)"
                        add(TrackOption(label, gIdx, tIdx, group.isTrackSelected(tIdx)))
                    }
                }
            }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = AuraSurfaceDark,
        titleContentColor = AuraCyanNeon,
        textContentColor = AuraTextPrimary,
        title = { Text("Audio & Subtitle Tracks", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("AUDIO TRACKS", color = AuraCyanNeon, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                if (audioOptions.isEmpty()) {
                    Text("No alternate audio tracks detected.", color = AuraTextMuted, fontSize = 12.sp)
                } else {
                    audioOptions.forEach { opt ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (opt.isSelected) AuraCyanGlow.copy(alpha = 0.25f) else AuraCardDark)
                                .clickable { onSelectTrack(opt.groupIndex, opt.trackIndex) }
                                .padding(horizontal = 12.dp, vertical = 10.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(if (opt.isSelected) AuraGreen else AuraTextMuted)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(opt.label, color = AuraTextPrimary, fontSize = 13.sp)
                        }
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))
                Text("SUBTITLES / CAPTIONS", color = AuraCyanNeon, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TvRemoteButton(
                        text = "AUTO CC",
                        isSmall = true,
                        isSecondary = true,
                        onClick = onEnableSubtitles,
                        testTag = "btn_subtitles_auto"
                    )
                    TvRemoteButton(
                        text = "OFF",
                        isSmall = true,
                        isSecondary = true,
                        onClick = onDisableSubtitles,
                        testTag = "btn_subtitles_off"
                    )
                }
                textOptions.forEach { opt ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (opt.isSelected) AuraCyanGlow.copy(alpha = 0.25f) else AuraCardDark)
                            .clickable { onSelectTrack(opt.groupIndex, opt.trackIndex) }
                            .padding(horizontal = 12.dp, vertical = 10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(if (opt.isSelected) AuraGreen else AuraTextMuted)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(opt.label, color = AuraTextPrimary, fontSize = 13.sp)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("CLOSE", color = AuraCyanNeon, fontWeight = FontWeight.Bold)
            }
        }
    )
}
