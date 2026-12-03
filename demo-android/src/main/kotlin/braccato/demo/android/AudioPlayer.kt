package braccato.demo.android

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** A thin MediaPlayer. The lyrics view reads [positionS] every frame, so it has to be cheap. */
class AudioPlayer {
    private var mp: MediaPlayer? = null
    var playing by mutableStateOf(false)
        private set
    var durationS by mutableStateOf(0.0)
        private set

    fun positionS(): Double = try {
        (mp?.currentPosition ?: 0) / 1000.0
    } catch (_: IllegalStateException) {
        0.0
    }

    fun load(context: Context, uri: Uri, autoplay: Boolean = true) {
        release()
        val player = MediaPlayer()
        player.setAudioAttributes(
            AudioAttributes.Builder()
                .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .build(),
        )
        player.setDataSource(context, uri)
        player.setOnCompletionListener {
            playing = false
            it.seekTo(0)
        }
        player.prepare()
        mp = player
        durationS = player.duration / 1000.0
        if (autoplay) {
            player.start()
            playing = true
        }
    }

    fun toggle() {
        val player = mp ?: return
        if (player.isPlaying) player.pause() else player.start()
        playing = player.isPlaying
    }

    fun seekTo(seconds: Double) {
        mp?.seekTo((seconds * 1000).toInt().coerceIn(0, (durationS * 1000).toInt()))
    }

    fun release() {
        mp?.release()
        mp = null
        playing = false
        durationS = 0.0
    }
}
