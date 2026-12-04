package app.mauzi.player

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Color as AndroidColor
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.Album
import androidx.compose.material.icons.filled.Equalizer
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import app.mauzi.player.data.Song
import app.mauzi.player.ui.EmptyMessage
import app.mauzi.player.ui.EqualizerScreen
import app.mauzi.player.ui.GroupItem
import app.mauzi.player.ui.GroupList
import app.mauzi.player.ui.DetailScreen
import app.mauzi.player.ui.MauziTheme
import app.mauzi.player.ui.MiniPlayer
import app.mauzi.player.ui.NowPlayingScreen
import app.mauzi.player.ui.PlaylistsScreen
import app.mauzi.player.ui.SongActions
import app.mauzi.player.ui.SongsScreen

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
        )
        setContent {
            MauziTheme {
                MauziApp()
            }
        }
    }
}

private enum class Tab(val label: String, val icon: ImageVector) {
    Songs("Songs", Icons.Filled.MusicNote),
    Albums("Albums", Icons.Filled.Album),
    Artists("Artists", Icons.Filled.Person),
    Playlists("Playlists", Icons.AutoMirrored.Filled.QueueMusic),
    Equalizer("Equalizer", Icons.Filled.Equalizer),
}

@Composable
fun MauziApp(vm: MauziViewModel = viewModel()) {
    val context = LocalContext.current

    val songs by vm.songs.collectAsStateWithLifecycle()
    val favorites by vm.favorites.collectAsStateWithLifecycle()
    val playlists by vm.playlists.collectAsStateWithLifecycle()
    val current by vm.current.collectAsStateWithLifecycle()
    val playing by vm.playing.collectAsStateWithLifecycle()
    val position by vm.positionMs.collectAsStateWithLifecycle()
    val duration by vm.durationMs.collectAsStateWithLifecycle()

    // ---- permission ---------------------------------------------------------------------
    val audioPermission = if (Build.VERSION.SDK_INT >= 33) {
        Manifest.permission.READ_MEDIA_AUDIO
    } else {
        Manifest.permission.READ_EXTERNAL_STORAGE
    }
    val permissionsToAsk = if (Build.VERSION.SDK_INT >= 33) {
        arrayOf(audioPermission, Manifest.permission.POST_NOTIFICATIONS)
    } else {
        arrayOf(audioPermission)
    }
    var granted by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, audioPermission) == PackageManager.PERMISSION_GRANTED,
        )
    }
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { result ->
        granted = result[audioPermission] == true
    }
    LaunchedEffect(Unit) {
        if (!granted) permissionLauncher.launch(permissionsToAsk)
    }
    LaunchedEffect(granted) {
        if (granted) vm.refresh()
    }

    if (!granted) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(32.dp)) {
                Text(
                    "Mauzi needs permission to read the music on your phone.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Button(
                    onClick = { permissionLauncher.launch(permissionsToAsk) },
                    modifier = Modifier.padding(top = 16.dp),
                ) { Text("Allow access") }
            }
        }
        return
    }

    // ---- what the screens show ------------------------------------------------------------
    val byId = remember(songs) { songs.associateBy { it.id } }

    val actions = SongActions(
        favorites = favorites,
        playlistNames = playlists.keys.toList(),
        playNext = { vm.playNext(it) },
        addToQueue = { vm.addToQueue(it) },
        toggleFavorite = { vm.toggleFavorite(it) },
        addToPlaylist = { name, song -> vm.addToPlaylist(name, song) },
    )

    val albumItems = remember(songs) {
        songs.groupBy { it.albumId }.map { (albumId, list) ->
            GroupItem(
                key = "album:$albumId",
                title = list.first().album,
                subtitle = "${list.first().artist} · ${list.size} songs",
                art = list.first().art,
            )
        }.sortedBy { it.title.lowercase() }
    }
    val artistItems = remember(songs) {
        songs.groupBy { it.artist }.map { (artist, list) ->
            GroupItem(
                key = "artist:$artist",
                title = artist,
                subtitle = "${list.size} songs",
                art = list.first().art,
            )
        }.sortedBy { it.title.lowercase() }
    }
    val playlistItems = playlists.map { (name, ids) ->
        val first = ids.firstNotNullOfOrNull { byId[it] }
        GroupItem(
            key = "pl:$name",
            title = name,
            subtitle = "${ids.count { it in byId }} songs",
            art = first?.art,
        )
    }

    // ---- navigation -----------------------------------------------------------------------
    var tabIndex by rememberSaveable { mutableIntStateOf(0) }
    var detail by rememberSaveable { mutableStateOf<String?>(null) }
    var showNowPlaying by rememberSaveable { mutableStateOf(false) }

    val detailData: Pair<String, List<Song>>? = detail?.let { key ->
        when {
            key.startsWith("album:") -> {
                val id = key.removePrefix("album:").toLongOrNull()
                val list = songs.filter { it.albumId == id }
                (list.firstOrNull()?.album ?: "Album") to list
            }
            key.startsWith("artist:") -> {
                val name = key.removePrefix("artist:")
                name to songs.filter { it.artist == name }
            }
            key.startsWith("pl:") -> {
                val name = key.removePrefix("pl:")
                name to (playlists[name].orEmpty().mapNotNull { byId[it] })
            }
            else -> null
        }
    }

    BackHandler(enabled = detail != null) { detail = null }
    BackHandler(enabled = showNowPlaying) { showNowPlaying = false }

    Box(Modifier.fillMaxSize()) {
        Scaffold(
            bottomBar = {
                Column {
                    val playingSong = current
                    if (playingSong != null) {
                        MiniPlayer(
                            song = playingSong,
                            isPlaying = playing,
                            progress = if (duration > 0) position.toFloat() / duration else 0f,
                            onToggle = { vm.togglePlay() },
                            onNext = { vm.next() },
                            onOpen = { showNowPlaying = true },
                        )
                    }
                    NavigationBar {
                        Tab.values().forEachIndexed { index, tab ->
                            NavigationBarItem(
                                selected = tabIndex == index,
                                onClick = { tabIndex = index; detail = null },
                                icon = { Icon(tab.icon, contentDescription = tab.label) },
                                label = { Text(tab.label, maxLines = 1) },
                            )
                        }
                    }
                }
            },
        ) { padding ->
            Box(Modifier.padding(padding)) {
                val data = detailData
                if (data != null) {
                    val plName = detail?.takeIf { it.startsWith("pl:") }?.removePrefix("pl:")
                    DetailScreen(
                        title = data.first,
                        songs = data.second,
                        currentId = current?.id,
                        actions = actions,
                        vm = vm,
                        onBack = { detail = null },
                        onDelete = if (plName != null) ({ vm.deletePlaylist(plName); detail = null }) else null,
                        onRemoveSong = if (plName != null) ({ song -> vm.removeFromPlaylist(plName, song) }) else null,
                    )
                } else {
                    when (Tab.values()[tabIndex]) {
                        Tab.Songs -> SongsScreen(songs, current?.id, actions, vm)
                        Tab.Albums -> GroupList(albumItems, "No albums found.") { detail = it.key }
                        Tab.Artists -> GroupList(artistItems, "No artists found.") { detail = it.key }
                        Tab.Playlists -> PlaylistsScreen(
                            playlistItems = playlistItems,
                            onCreate = { vm.createPlaylist(it) },
                            onOpen = { detail = it.key },
                        )
                        Tab.Equalizer -> EqualizerScreen(vm)
                    }
                }
            }
        }

        if (showNowPlaying) {
            NowPlayingScreen(vm = vm, actions = actions, onClose = { showNowPlaying = false })
        }
    }
}
