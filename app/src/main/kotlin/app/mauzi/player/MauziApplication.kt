package app.mauzi.player

import android.app.Application
import app.mauzi.player.ui.SongArtFetcher
import app.mauzi.player.ui.SongArtKeyer
import coil.ImageLoader
import coil.ImageLoaderFactory

class MauziApplication : Application(), ImageLoaderFactory {
    override fun newImageLoader(): ImageLoader =
        ImageLoader.Builder(this)
            .components {
                add(SongArtKeyer())
                add(SongArtFetcher.Factory(this@MauziApplication))
            }
            .crossfade(true)
            .build()
}
