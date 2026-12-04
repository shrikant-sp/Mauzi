package app.mauzi.player.data

import android.content.ContentUris
import android.net.Uri
import android.provider.MediaStore

/** What the image loader is asked to draw for a song's cover. See SongArtFetcher. */
data class SongArt(val songUri: Uri, val albumId: Long)

data class Song(
    val id: Long,
    val title: String,
    val artist: String,
    val album: String,
    val albumId: Long,
    val durationMs: Long,
) {
    val uri: Uri
        get() = ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, id)

    /** Old-style album art address, used for the notification cover. */
    val legacyArtUri: Uri
        get() = ContentUris.withAppendedId(Uri.parse("content://media/external/audio/albumart"), albumId)

    val art: SongArt
        get() = SongArt(uri, albumId)
}
