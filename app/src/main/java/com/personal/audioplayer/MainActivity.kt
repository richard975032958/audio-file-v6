package com.personal.audioplayer

import android.Manifest
import android.content.ComponentName
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.MoreExecutors
import kotlinx.coroutines.delay

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
                Surface(modifier = Modifier.fillMaxSize(), color = Color(0xFF101218)) {
                    AudioPlayerScreen()
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AudioPlayerScreen() {
    val context = LocalContext.current
    var tracks by remember { mutableStateOf<List<AudioTrack>>(emptyList()) }
    var currentTab by remember { mutableIntStateOf(0) } // 0 = Library, 1 = Sound FX
    var isPlaying by remember { mutableStateOf(false) }
    var currentTitle by remember { mutableStateOf("No track selected") }
    var currentArtist by remember { mutableStateOf("Tap a song to play") }
    var currentPosition by remember { mutableLongStateOf(0L) }
    var duration by remember { mutableLongStateOf(0L) }
    var shuffleEnabled by remember { mutableStateOf(false) }
    var repeatMode by remember { mutableIntStateOf(Player.REPEAT_MODE_OFF) }

    // Sound FX States
    val effectsManager = remember { AudioEffectsManager() }
    var bandLevels by remember { mutableStateOf<List<Float>>(emptyList()) }
    var bassStrength by remember { mutableFloatStateOf(0f) }
    var virtualizerStrength by remember { mutableFloatStateOf(0f) }
    var preampGain by remember { mutableFloatStateOf(0f) }
    var playbackSpeed by remember { mutableFloatStateOf(1.0f) }
    var playbackPitch by remember { mutableFloatStateOf(1.0f) }
    var presets by remember { mutableStateOf<List<String>>(emptyList()) }

    // Local ExoPlayer bound to service or direct fallback
    val player = remember {
        ExoPlayer.Builder(context).build().apply {
            effectsManager.attachToSession(audioSessionId)
            val bands = effectsManager.numberOfBands.toInt()
            bandLevels = List(bands) { i -> effectsManager.getBandLevel(i.toShort()).toFloat() }
            presets = effectsManager.getPresets()
        }
    }

    // Permission Handling
    val permission = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        Manifest.permission.READ_MEDIA_AUDIO
    } else {
        Manifest.permission.READ_EXTERNAL_STORAGE
    }

    val launcher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            tracks = AudioRepository.loadLocalAudio(context)
        }
    }

    LaunchedEffect(Unit) {
        if (ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED) {
            tracks = AudioRepository.loadLocalAudio(context)
        } else {
            launcher.launch(permission)
        }
    }

    // Connect MediaSession Service in background
    LaunchedEffect(Unit) {
        val sessionToken = SessionToken(context, ComponentName(context, PlaybackService::class.java))
        val controllerFuture = MediaController.Builder(context, sessionToken).buildAsync()
        controllerFuture.addListener({}, MoreExecutors.directExecutor())
    }

    // Progress & state polling
    LaunchedEffect(player) {
        while (true) {
            isPlaying = player.isPlaying
            currentPosition = player.currentPosition.coerceAtLeast(0L)
            duration = player.duration.coerceAtLeast(0L)
            player.currentMediaItem?.mediaMetadata?.let { meta ->
                if (!meta.title.isNullOrEmpty()) currentTitle = meta.title.toString()
                if (!meta.artist.isNullOrEmpty()) currentArtist = meta.artist.toString()
            }
            delay(400)
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            effectsManager.release()
            player.release()
        }
    }

    Scaffold(
        containerColor = Color(0xFF101218),
        topBar = {
            TopAppBar(
                title = { Text("Personal Audio Studio", fontWeight = FontWeight.Bold) },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Color(0xFF161922),
                    titleContentColor = Color.White
                ),
                actions = {
                    IconButton(onClick = { tracks = AudioRepository.loadLocalAudio(context) }) {
                        Icon(Icons.Default.Refresh, contentDescription = "Rescan", tint = Color.White)
                    }
                }
            )
        },
        bottomBar = {
            Column(modifier = Modifier.background(Color(0xFF161922))) {
                // Mini / Full Player Bar
                Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                    Text(currentTitle, color = Color.White, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(currentArtist, color = Color.Gray, style = MaterialTheme.typography.bodySmall, maxLines = 1)

                    Slider(
                        value = if (duration > 0) currentPosition.toFloat() / duration else 0f,
                        onValueChange = { ratio ->
                            if (duration > 0) player.seekTo((ratio * duration).toLong())
                        },
                        modifier = Modifier.fillMaxWidth()
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(onClick = {
                            shuffleEnabled = !shuffleEnabled
                            player.shuffleModeEnabled = shuffleEnabled
                        }) {
                            Icon(
                                Icons.Default.Shuffle,
                                contentDescription = "Shuffle",
                                tint = if (shuffleEnabled) Color(0xFF64B5F6) else Color.Gray
                            )
                        }

                        IconButton(onClick = { player.seekToPreviousMediaItem() }) {
                            Icon(Icons.Default.SkipPrevious, contentDescription = "Previous", tint = Color.White)
                        }

                        FilledIconButton(
                            onClick = { if (player.isPlaying) player.pause() else player.play() },
                            modifier = Modifier.size(52.dp)
                        ) {
                            Icon(
                                if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                contentDescription = "Play/Pause"
                            )
                        }

                        IconButton(onClick = { player.seekToNextMediaItem() }) {
                            Icon(Icons.Default.SkipNext, contentDescription = "Next", tint = Color.White)
                        }

                        IconButton(onClick = {
                            repeatMode = when (repeatMode) {
                                Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
                                Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
                                else -> Player.REPEAT_MODE_OFF
                            }
                            player.repeatMode = repeatMode
                        }) {
                            Icon(
                                if (repeatMode == Player.REPEAT_MODE_ONE) Icons.Default.RepeatOne else Icons.Default.Repeat,
                                contentDescription = "Repeat",
                                tint = if (repeatMode != Player.REPEAT_MODE_OFF) Color(0xFF64B5F6) else Color.Gray
                            )
                        }
                    }
                }

                NavigationBar(containerColor = Color(0xFF101218)) {
                    NavigationBarItem(
                        selected = currentTab == 0,
                        onClick = { currentTab = 0 },
                        icon = { Icon(Icons.Default.LibraryMusic, contentDescription = "Library") },
                        label = { Text("Library (${tracks.size})") }
                    )
                    NavigationBarItem(
                        selected = currentTab == 1,
                        onClick = { currentTab = 1 },
                        icon = { Icon(Icons.Default.Equalizer, contentDescription = "Sound FX") },
                        label = { Text("Sound Adjust") }
                    )
                }
            }
        }
    ) { padding ->
        Box(modifier = Modifier.padding(padding).fillMaxSize()) {
            if (currentTab == 0) {
                if (tracks.isEmpty()) {
                    Column(
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text("No offline audio files found.", color = Color.Gray)
                        Spacer(modifier = Modifier.height(8.dp))
                        Button(onClick = { launcher.launch(permission) }) {
                            Text("Grant Storage Permission & Scan")
                        }
                    }
                } else {
                    LazyColumn(modifier = Modifier.fillMaxSize()) {
                        itemsIndexed(tracks) { index, track ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        val mediaItems = tracks.map { t ->
                                            MediaItem.Builder()
                                                .setUri(t.uri)
                                                .setMediaMetadata(
                                                    MediaMetadata.Builder()
                                                        .setTitle(t.title)
                                                        .setArtist(t.artist)
                                                        .build()
                                                )
                                                .build()
                                        }
                                        player.setMediaItems(mediaItems, index, 0L)
                                        player.prepare()
                                        player.play()
                                    }
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Default.MusicNote, contentDescription = null, tint = Color(0xFF64B5F6))
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(track.title, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(track.artist, color = Color.Gray, style = MaterialTheme.typography.bodySmall, maxLines = 1)
                                }
                                Text(formatTime(track.durationMs), color = Color.Gray, style = MaterialTheme.typography.bodySmall)
                            }
                            HorizontalDivider(color = Color(0xFF1F2430))
                        }
                    }
                }
            } else {
                // Sound Adjustment Tab
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Text("Equalizer Presets", color = Color.White, fontWeight = FontWeight.Bold)
                    if (presets.isNotEmpty()) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            presets.take(4).forEachIndexed { idx, name ->
                                FilterChip(
                                    selected = false,
                                    onClick = {
                                        effectsManager.usePreset(idx.toShort())
                                        bandLevels = List(effectsManager.numberOfBands.toInt()) { b ->
                                            effectsManager.getBandLevel(b.toShort()).toFloat()
                                        }
                                    },
                                    label = { Text(name, maxLines = 1) }
                                )
                            }
                        }
                    }

                    // Multi-Band EQ Sliders
                    Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF161922)), shape = RoundedCornerShape(12.dp)) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Text("Multi-Band Equalizer", color = Color.White, fontWeight = FontWeight.SemiBold)
                            Spacer(modifier = Modifier.height(8.dp))
                            bandLevels.forEachIndexed { index, level ->
                                val freq = effectsManager.getCenterFreqHz(index.toShort())
                                Text("${freq} Hz : ${(level / 100).toInt()} dB", color = Color.LightGray, style = MaterialTheme.typography.bodySmall)
                                Slider(
                                    value = level,
                                    onValueChange = { newVal ->
                                        val updated = bandLevels.toMutableList()
                                        updated[index] = newVal
                                        bandLevels = updated
                                        effectsManager.setBandLevel(index.toShort(), newVal.toInt().toShort())
                                    },
                                    valueRange = effectsManager.minBandLevel.toFloat()..effectsManager.maxBandLevel.toFloat()
                                )
                            }
                        }
                    }

                    // Bass Boost, Virtualizer & Preamp
                    Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF161922)), shape = RoundedCornerShape(12.dp)) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Text("Bass Boost: ${(bassStrength / 10).toInt()}%", color = Color.White)
                            Slider(
                                value = bassStrength,
                                onValueChange = {
                                    bassStrength = it
                                    effectsManager.setBassBoost(it.toInt().toShort())
                                },
                                valueRange = 0f..1000f
                            )

                            Text("Stereo Virtualizer: ${(virtualizerStrength / 10).toInt()}%", color = Color.White)
                            Slider(
                                value = virtualizerStrength,
                                onValueChange = {
                                    virtualizerStrength = it
                                    effectsManager.setVirtualizer(it.toInt().toShort())
                                },
                                valueRange = 0f..1000f
                            )

                            Text("Preamp / Loudness Boost: +${(preampGain / 100).toInt()} dB", color = Color.White)
                            Slider(
                                value = preampGain,
                                onValueChange = {
                                    preampGain = it
                                    effectsManager.setPreampGain(it.toInt())
                                },
                                valueRange = 0f..2000f
                            )
                        }
                    }

                    // Speed & Pitch
                    Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF161922)), shape = RoundedCornerShape(12.dp)) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Text("Playback Speed: ${String.format("%.2fx", playbackSpeed)}", color = Color.White)
                            Slider(
                                value = playbackSpeed,
                                onValueChange = {
                                    playbackSpeed = it
                                    player.playbackParameters = PlaybackParameters(playbackSpeed, playbackPitch)
                                },
                                valueRange = 0.5f..2.0f
                            )

                            Text("Pitch Shift: ${String.format("%.2fx", playbackPitch)}", color = Color.White)
                            Slider(
                                value = playbackPitch,
                                onValueChange = {
                                    playbackPitch = it
                                    player.playbackParameters = PlaybackParameters(playbackSpeed, playbackPitch)
                                },
                                valueRange = 0.5f..2.0f
                            )

                            TextButton(onClick = {
                                playbackSpeed = 1.0f
                                playbackPitch = 1.0f
                                player.playbackParameters = PlaybackParameters(1.0f, 1.0f)
                            }) {
                                Text("Reset Speed & Pitch")
                            }
                        }
                    }
                }
            }
        }
    }
}

fun formatTime(ms: Long): String {
    val totalSeconds = ms / 1000
    val minutes = totalSeconds / 60
    val seconds = totalSeconds % 60
    return String.format("%d:%02d", minutes, seconds)
}
