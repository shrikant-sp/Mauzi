package app.mauzi.player.playback

import android.content.Intent
import android.media.audiofx.Equalizer
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import app.mauzi.player.data.Store

/** Keeps music playing in the background and shows the lock-screen / notification controls. */
class PlaybackService : MediaSessionService() {

    private var session: MediaSession? = null
    private var equalizer: Equalizer? = null

    override fun onCreate() {
        super.onCreate()

        val audioAttributes = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .build()

        val player = ExoPlayer.Builder(this)
            .setAudioAttributes(audioAttributes, true)
            .setHandleAudioBecomingNoisy(true)
            .build()

        player.addListener(object : Player.Listener {
            override fun onAudioSessionIdChanged(audioSessionId: Int) {
                attachEqualizer(audioSessionId)
            }
        })
        attachEqualizer(player.audioSessionId)

        session = MediaSession.Builder(this, player).build()
    }

    private fun attachEqualizer(audioSessionId: Int) {
        if (audioSessionId == C.AUDIO_SESSION_ID_UNSET || audioSessionId == 0) return
        try {
            equalizer?.release()
            val eq = Equalizer(0, audioSessionId)
            val store = Store(this)
            store.eqLevels()?.forEachIndexed { band, level ->
                if (band < eq.numberOfBands) {
                    eq.setBandLevel(band.toShort(), level.toShort())
                }
            }
            eq.enabled = store.eqEnabled()
            equalizer = eq
            EqualizerHolder.equalizer.value = eq
        } catch (e: Exception) {
            // Some phones do not offer an equalizer; playback still works without it.
            EqualizerHolder.equalizer.value = null
        }
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = session

    override fun onTaskRemoved(rootIntent: Intent?) {
        val player = session?.player
        if (player == null || !player.playWhenReady || player.mediaItemCount == 0) {
            stopSelf()
        }
    }

    override fun onDestroy() {
        EqualizerHolder.equalizer.value = null
        equalizer?.release()
        equalizer = null
        session?.run {
            player.release()
            release()
        }
        session = null
        super.onDestroy()
    }
}
