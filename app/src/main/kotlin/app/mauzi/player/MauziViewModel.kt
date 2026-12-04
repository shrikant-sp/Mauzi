package app.mauzi.player

import android.app.Application
import android.content.ComponentName
import android.content.Intent
import android.net.Uri
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.common.Timeline
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import app.mauzi.player.data.Lrc
import app.mauzi.player.data.LrcLine
import app.mauzi.player.data.MusicRepository
import app.mauzi.player.data.Song
import app.mauzi.player.data.Store
import app.mauzi.player.playback.PlaybackService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlin.random.Random

/** Holds everything the screens show, and forwards button presses to the player. */
class MauziViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application
    private val repo = MusicRepository(app)
    private val store = Store(app)

    val songs = MutableStateFlow<List<Song>>(emptyList())
    val favorites = MutableStateFlow(store.favorites())
    val playlists = MutableStateFlow(store.playlists())

    val queue = MutableStateFlow<List<Song>>(emptyList())
    val queueIndex = MutableStateFlow(0)
    val current = MutableStateFlow<Song?>(null)
    val playing = MutableStateFlow(false)
    val positionMs = MutableStateFlow(0L)
    val durationMs = MutableStateFlow(0L)
    val shuffle = MutableStateFlow(false)
    val repeat = MutableStateFlow(Player.REPEAT_MODE_OFF)

    val lyrics = MutableStateFlow<List<LrcLine>>(emptyList())
    val sleepEndsAt = MutableStateFlow<Long?>(null)

    private var byId: Map<Long, Song> = emptyMap()
    private var controller: MediaController? = null
    private var lyricsJob: Job? = null
    private var sleepJob: Job? = null

    private val listener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            playing.value = isPlaying
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            syncCurrent()
        }

        override fun onTimelineChanged(timeline: Timeline, reason: Int) {
            syncQueue()
            syncCurrent()
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            syncDuration()
            playing.value = controller?.isPlaying ?: false
        }

        override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) {
            shuffle.value = shuffleModeEnabled
        }

        override fun onRepeatModeChanged(repeatMode: Int) {
            repeat.value = repeatMode
        }
    }

    init {
        connect()
        viewModelScope.launch {
            while (true) {
                controller?.let { positionMs.value = it.currentPosition.coerceAtLeast(0L) }
                delay(300)
            }
        }
    }

    // ---- connecting to the playback service -------------------------------------------

    private fun connect() {
        val token = SessionToken(app, ComponentName(app, PlaybackService::class.java))
        val future = MediaController.Builder(app, token).buildAsync()
        future.addListener(
            {
                try {
                    val c = future.get()
                    controller = c
                    c.addListener(listener)
                    syncAll()
                } catch (e: Exception) {
                    // The service could not start; buttons will simply do nothing.
                }
            },
            ContextCompat.getMainExecutor(app),
        )
    }

    override fun onCleared() {
        controller?.removeListener(listener)
        controller?.release()
        controller = null
        super.onCleared()
    }

    // ---- library -----------------------------------------------------------------------

    fun refresh() {
        viewModelScope.launch {
            val list = repo.loadSongs()
            byId = list.associateBy { it.id }
            songs.value = list
            syncAll()
        }
    }

    // ---- syncing player state into the screens -------------------------------------------

    private fun syncAll() {
        val c = controller ?: return
        playing.value = c.isPlaying
        shuffle.value = c.shuffleModeEnabled
        repeat.value = c.repeatMode
        syncQueue()
        syncCurrent()
    }

    private fun syncCurrent() {
        val c = controller ?: return
        val song = c.currentMediaItem?.mediaId?.toLongOrNull()?.let { id -> byId[id] }
        val changed = song?.id != current.value?.id
        current.value = song
        queueIndex.value = c.currentMediaItemIndex
        syncDuration()
        if (changed) loadLyrics(song)
    }

    private fun syncDuration() {
        val c = controller ?: return
        val d = c.duration
        durationMs.value = if (d == C.TIME_UNSET || d < 0) (current.value?.durationMs ?: 0L) else d
    }

    private fun syncQueue() {
        val c = controller ?: return
        queue.value = (0 until c.mediaItemCount).mapNotNull { i ->
            c.getMediaItemAt(i).mediaId.toLongOrNull()?.let { id -> byId[id] }
        }
    }

    // ---- playback controls -------------------------------------------------------------

    private fun Song.toItem(): MediaItem =
        MediaItem.Builder()
            .setMediaId(id.toString())
            .setUri(uri)
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle(title)
                    .setArtist(artist)
                    .setAlbumTitle(album)
                    .setArtworkUri(legacyArtUri)
                    .build(),
            )
            .build()

    fun play(list: List<Song>, index: Int, shuffleOn: Boolean = false) {
        val c = controller ?: return
        if (list.isEmpty()) return
        if (shuffleOn) c.shuffleModeEnabled = true
        c.setMediaItems(list.map { it.toItem() }, index.coerceIn(0, list.lastIndex), 0L)
        c.prepare()
        c.play()
    }

    fun shuffleAll(list: List<Song>) {
        if (list.isEmpty()) return
        play(list, Random.nextInt(list.size), shuffleOn = true)
    }

    fun playNext(song: Song) {
        val c = controller ?: return
        if (c.mediaItemCount == 0) {
            play(listOf(song), 0)
        } else {
            c.addMediaItem(c.currentMediaItemIndex + 1, song.toItem())
        }
    }

    fun addToQueue(song: Song) {
        val c = controller ?: return
        if (c.mediaItemCount == 0) {
            play(listOf(song), 0)
        } else {
            c.addMediaItem(song.toItem())
        }
    }

    fun skipTo(index: Int) {
        val c = controller ?: return
        c.seekTo(index, 0L)
        c.play()
    }

    fun togglePlay() {
        val c = controller ?: return
        if (c.isPlaying) {
            c.pause()
        } else {
            if (c.playbackState == Player.STATE_IDLE) c.prepare()
            if (c.playbackState == Player.STATE_ENDED) c.seekToDefaultPosition()
            c.play()
        }
    }

    fun next() {
        controller?.seekToNext()
    }

    fun previous() {
        controller?.seekToPrevious()
    }

    fun seekTo(ms: Long) {
        controller?.seekTo(ms)
        positionMs.value = ms
    }

    fun toggleShuffle() {
        val c = controller ?: return
        c.shuffleModeEnabled = !c.shuffleModeEnabled
    }

    fun cycleRepeat() {
        val c = controller ?: return
        c.repeatMode = when (c.repeatMode) {
            Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
            Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
            else -> Player.REPEAT_MODE_OFF
        }
    }

    // ---- favourites and playlists ------------------------------------------------------

    fun toggleFavorite(song: Song) {
        val set = favorites.value.toMutableSet()
        if (!set.add(song.id)) set.remove(song.id)
        favorites.value = set
        store.saveFavorites(set)
    }

    fun createPlaylist(name: String) {
        val clean = name.trim()
        if (clean.isEmpty() || playlists.value.containsKey(clean)) return
        val map = LinkedHashMap(playlists.value)
        map[clean] = emptyList()
        playlists.value = map
        store.savePlaylists(map)
    }

    fun deletePlaylist(name: String) {
        val map = LinkedHashMap(playlists.value)
        map.remove(name)
        playlists.value = map
        store.savePlaylists(map)
    }

    fun addToPlaylist(name: String, song: Song) {
        val current = playlists.value[name] ?: return
        if (song.id in current) return
        val map = LinkedHashMap(playlists.value)
        map[name] = current + song.id
        playlists.value = map
        store.savePlaylists(map)
    }

    fun removeFromPlaylist(name: String, song: Song) {
        val current = playlists.value[name] ?: return
        val map = LinkedHashMap(playlists.value)
        map[name] = current.filter { it != song.id }
        playlists.value = map
        store.savePlaylists(map)
    }

    // ---- lyrics ------------------------------------------------------------------------

    private fun loadLyrics(song: Song?) {
        lyricsJob?.cancel()
        val address = song?.let { store.lyricsFiles()[it.id] }
        if (address == null) {
            lyrics.value = emptyList()
            return
        }
        lyricsJob = viewModelScope.launch(Dispatchers.IO) {
            val text = try {
                app.contentResolver.openInputStream(Uri.parse(address))
                    ?.bufferedReader()
                    ?.use { it.readText() }
            } catch (e: Exception) {
                null
            }
            lyrics.value = if (text == null) emptyList() else Lrc.parse(text)
        }
    }

    fun attachLyrics(uri: Uri) {
        val song = current.value ?: return
        try {
            app.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        } catch (e: Exception) {
            // Not every file picker allows keeping access; it still works for this session.
        }
        store.saveLyricsFile(song.id, uri.toString())
        loadLyrics(song)
    }

    // ---- sleep timer and equalizer -----------------------------------------------------

    fun setSleepTimer(minutes: Int?) {
        sleepJob?.cancel()
        if (minutes == null) {
            sleepEndsAt.value = null
            return
        }
        val millis = minutes * 60_000L
        sleepEndsAt.value = System.currentTimeMillis() + millis
        sleepJob = viewModelScope.launch {
            delay(millis)
            controller?.pause()
            sleepEndsAt.value = null
        }
    }

    fun saveEq(levels: List<Int>, enabled: Boolean) {
        store.saveEq(levels, enabled)
    }
}
