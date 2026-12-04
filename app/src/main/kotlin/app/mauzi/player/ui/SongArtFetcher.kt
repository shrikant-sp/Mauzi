package app.mauzi.player.ui

import android.content.ContentUris
import android.content.Context
import android.graphics.BitmapFactory
import android.graphics.drawable.BitmapDrawable
import android.net.Uri
import android.os.Build
import android.util.Size
import app.mauzi.player.data.SongArt
import coil.ImageLoader
import coil.decode.DataSource
import coil.fetch.DrawableResult
import coil.fetch.FetchResult
import coil.fetch.Fetcher
import coil.key.Keyer
import coil.request.Options
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Loads a song's cover picture in the way that works on each Android version. */
class SongArtFetcher(
    private val context: Context,
    private val data: SongArt,
) : Fetcher {

    override suspend fun fetch(): FetchResult? {
        val bitmap = withContext(Dispatchers.IO) {
            try {
                if (Build.VERSION.SDK_INT >= 29) {
                    context.contentResolver.loadThumbnail(data.songUri, Size(512, 512), null)
                } else {
                    val legacy = ContentUris.withAppendedId(
                        Uri.parse("content://media/external/audio/albumart"),
                        data.albumId,
                    )
                    context.contentResolver.openInputStream(legacy)?.use { BitmapFactory.decodeStream(it) }
                }
            } catch (e: Exception) {
                null
            }
        } ?: return null

        return DrawableResult(
            drawable = BitmapDrawable(context.resources, bitmap),
            isSampled = false,
            dataSource = DataSource.DISK,
        )
    }

    class Factory(private val context: Context) : Fetcher.Factory<SongArt> {
        override fun create(data: SongArt, options: Options, imageLoader: ImageLoader): Fetcher =
            SongArtFetcher(context, data)
    }
}

class SongArtKeyer : Keyer<SongArt> {
    override fun key(data: SongArt, options: Options): String = "songart:${data.songUri}"
}
