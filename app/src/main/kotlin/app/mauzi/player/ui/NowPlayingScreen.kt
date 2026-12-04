package app.mauzi.player.ui

import android.graphics.drawable.BitmapDrawable
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.Player
import androidx.palette.graphics.Palette
import app.mauzi.player.MauziViewModel
import app.mauzi.player.data.Lrc
import app.mauzi.player.data.LrcLine
import coil.imageLoader
import coil.request.ImageRequest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.max

private enum class Panel { Cover, Lyrics, Queue }

@Composable
fun NowPlayingScreen(vm: MauziViewModel, actions: SongActions, onClose: () -> Unit) {
    val song by vm.current.collectAsStateWithLifecycle()
    val s = song
    if (s == null) {
        LaunchedEffect(Unit) { onClose() }
        return
    }

    val context = LocalContext.current
    val playing by vm.playing.collectAsStateWithLifecycle()
    val position by vm.positionMs.collectAsStateWithLifecycle()
    val duration by vm.durationMs.collectAsStateWithLifecycle()
    val shuffle by vm.shuffle.collectAsStateWithLifecycle()
    val repeat by vm.repeat.collectAsStateWithLifecycle()
    val lyrics by vm.lyrics.collectAsStateWithLifecycle()
    val queue by vm.queue.collectAsStateWithLifecycle()
    val sleepEndsAt by vm.sleepEndsAt.collectAsStateWithLifecycle()

    var panel by remember { mutableStateOf(Panel.Cover) }
    var sleepDialog by remember { mutableStateOf(false) }
    var dragging by remember { mutableStateOf<Float?>(null) }

    // Pick a colour from the cover picture and use it to tint the whole screen.
    var tint by remember { mutableStateOf(Accent) }
    LaunchedEffect(s.id) {
        val request = ImageRequest.Builder(context)
            .data(s.art)
            .allowHardware(false)
            .size(256)
            .build()
        val bitmap = (context.imageLoader.execute(request).drawable as? BitmapDrawable)?.bitmap
        tint = if (bitmap == null) {
            Accent
        } else {
            withContext(Dispatchers.Default) {
                val palette = Palette.from(bitmap).generate()
                val rgb = palette.getVibrantColor(
                    palette.getMutedColor(palette.getDominantColor(Accent.toArgb())),
                )
                Color(rgb)
            }
        }
    }
    val animatedTint by animateColorAsState(tint, label = "tint")
    val bright = lerp(animatedTint, Color.White, 0.4f)

    val lyricsPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) vm.attachLyrics(uri)
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(animatedTint.copy(alpha = 0.55f), MaterialTheme.colorScheme.background),
                ),
            )
            .systemBarsPadding(),
    ) {
        Column(Modifier.fillMaxSize()) {
            // top bar
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onClose) {
                    Icon(Icons.Filled.KeyboardArrowDown, contentDescription = "Close")
                }
                Text(
                    "Now playing",
                    modifier = Modifier.weight(1f),
                    textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.titleMedium,
                )
                IconButton(onClick = { sleepDialog = true }) {
                    Icon(
                        Icons.Filled.Timer,
                        contentDescription = "Sleep timer",
                        tint = if (sleepEndsAt != null) bright else MaterialTheme.colorScheme.onSurface,
                    )
                }
            }

            // panel switcher
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
            ) {
                Panel.values().forEach { p ->
                    FilterChip(
                        selected = panel == p,
                        onClick = { panel = p },
                        label = { Text(p.name) },
                    )
                }
            }

            // main area
            Box(
                Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(top = 8.dp),
            ) {
                when (panel) {
                    Panel.Cover -> CoverPanel(s.art, s.title, s.artist, s.album)
                    Panel.Lyrics -> LyricsPanel(
                        lines = lyrics,
                        positionMs = position,
                        accent = bright,
                        onPick = { lyricsPicker.launch(arrayOf("*/*")) },
                        onSeek = { vm.seekTo(it) },
                    )
                    Panel.Queue -> SongList(
                        songs = queue,
                        currentId = s.id,
                        actions = actions,
                        onPlay = { index -> vm.skipTo(index) },
                    )
                }
            }

            // progress bar
            Column(Modifier.padding(horizontal = 24.dp)) {
                Slider(
                    value = (dragging ?: position.toFloat()).coerceIn(0f, max(duration, 1L).toFloat()),
                    onValueChange = { dragging = it },
                    onValueChangeFinished = {
                        dragging?.let { vm.seekTo(it.toLong()) }
                        dragging = null
                    },
                    valueRange = 0f..max(duration, 1L).toFloat(),
                    colors = SliderDefaults.colors(
                        thumbColor = bright,
                        activeTrackColor = bright,
                        inactiveTrackColor = Color.White.copy(alpha = 0.2f),
                    ),
                )
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(
                        formatTime((dragging ?: position.toFloat()).toLong()),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        formatTime(duration),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            // buttons
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(vertical = 12.dp, horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceEvenly,
            ) {
                IconButton(onClick = { vm.toggleShuffle() }) {
                    Icon(
                        Icons.Filled.Shuffle,
                        contentDescription = "Shuffle",
                        tint = if (shuffle) bright else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                IconButton(onClick = { vm.previous() }) {
                    Icon(Icons.Filled.SkipPrevious, contentDescription = "Previous", modifier = Modifier.size(36.dp))
                }
                FilledIconButton(
                    onClick = { vm.togglePlay() },
                    modifier = Modifier.size(72.dp),
                    colors = IconButtonDefaults.filledIconButtonColors(
                        containerColor = bright,
                        contentColor = Color.Black,
                    ),
                ) {
                    Icon(
                        imageVector = if (playing) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                        contentDescription = if (playing) "Pause" else "Play",
                        modifier = Modifier.size(40.dp),
                    )
                }
                IconButton(onClick = { vm.next() }) {
                    Icon(Icons.Filled.SkipNext, contentDescription = "Next", modifier = Modifier.size(36.dp))
                }
                IconButton(onClick = { vm.cycleRepeat() }) {
                    Icon(
                        imageVector = if (repeat == Player.REPEAT_MODE_ONE) Icons.Filled.RepeatOne else Icons.Filled.Repeat,
                        contentDescription = "Repeat",
                        tint = if (repeat == Player.REPEAT_MODE_OFF) MaterialTheme.colorScheme.onSurfaceVariant else bright,
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
        }
    }

    if (sleepDialog) {
        AlertDialog(
            onDismissRequest = { sleepDialog = false },
            title = { Text("Sleep timer") },
            text = {
                Column {
                    Text(
                        if (sleepEndsAt != null) "A timer is running." else "Pause the music after:",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    listOf(15, 30, 45, 60).forEach { minutes ->
                        TextButton(onClick = { vm.setSleepTimer(minutes); sleepDialog = false }) {
                            Text("$minutes minutes")
                        }
                    }
                    if (sleepEndsAt != null) {
                        TextButton(onClick = { vm.setSleepTimer(null); sleepDialog = false }) {
                            Text("Turn timer off")
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { sleepDialog = false }) { Text("Close") }
            },
        )
    }
}

@Composable
private fun CoverPanel(art: Any, title: String, artist: String, album: String) {
    Column(
        Modifier
            .fillMaxSize()
            .padding(horizontal = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Art(
            art,
            Modifier
                .fillMaxWidth()
                .aspectRatio(1f),
        )
        Spacer(Modifier.height(24.dp))
        Text(
            title,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            fontWeight = FontWeight.SemiBold,
            style = MaterialTheme.typography.headlineSmall,
        )
        Spacer(Modifier.height(4.dp))
        Text(
            "$artist · $album",
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodyMedium,
        )
    }
}

@Composable
private fun LyricsPanel(
    lines: List<LrcLine>,
    positionMs: Long,
    accent: Color,
    onPick: () -> Unit,
    onSeek: (Long) -> Unit,
) {
    if (lines.isEmpty()) {
        Column(
            Modifier
                .fillMaxSize()
                .padding(32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Text(
                "No lyrics for this song yet. Pick a .lrc file (synced lyrics) and Mauzi will remember it.",
                textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(12.dp))
            TextButton(onClick = onPick) { Text("Choose .lrc file") }
        }
        return
    }

    val current = Lrc.currentIndex(lines, positionMs)
    val listState = rememberLazyListState()
    LaunchedEffect(current) {
        if (current >= 0) listState.animateScrollToItem(max(current - 2, 0))
    }

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 28.dp, vertical = 24.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        itemsIndexed(lines) { index, line ->
            Text(
                text = line.text.ifBlank { "♪" },
                fontSize = 22.sp,
                fontWeight = if (index == current) FontWeight.Bold else FontWeight.Medium,
                color = if (index == current) accent else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.45f),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onSeek(line.timeMs) },
            )
        }
        item {
            TextButton(onClick = onPick) { Text("Change lyrics file") }
        }
    }
}
