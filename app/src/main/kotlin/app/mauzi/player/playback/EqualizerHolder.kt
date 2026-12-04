package app.mauzi.player.playback

import android.media.audiofx.Equalizer
import kotlinx.coroutines.flow.MutableStateFlow

/**
 * The playback service creates the equalizer once music is playing; the settings screen
 * reads it from here. Both live in the same app process, so a shared holder is enough.
 */
object EqualizerHolder {
    val equalizer = MutableStateFlow<Equalizer?>(null)
}
