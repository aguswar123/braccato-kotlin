package braccato.demo.android

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.text.font.FontFamily
import dev.kiyoshi.braccato.compose.BraccatoAnimations
import dev.kiyoshi.braccato.core.BuiltLyrics
import dev.kiyoshi.braccato.core.SetLyricsOptions
import dev.kiyoshi.braccato.core.buildLyrics
import dev.kiyoshi.braccato.parsers.detectParser
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class FontChoice(val label: String, val family: FontFamily) {
    Mono("Mono", FontFamily.Monospace),
    Sans("Sans", FontFamily.SansSerif),
    Serif("Serif", FontFamily.Serif),
    Cursive("Cursive", FontFamily.Cursive),
}

/** Everything the 3-dot menu's settings panel changes. */
data class DemoSettings(
    val stage: Boolean = false,
    val font: FontChoice = FontChoice.Mono,
    val fontSizeDp: Float = 32f,
    val inactiveOpacity: Float = 0.3f,
    val linePaddingDp: Float = 24f,
    val offsetS: Float = 0f,
    val smoothScroll: Boolean = true,
    val coverColors: Boolean = true,
    val showControls: Boolean = true,
    val animations: BraccatoAnimations = BraccatoAnimations(),
)

class Song(
    val title: String,
    val artist: String,
    val cover: ImageBitmap?,
    val palette: CoverPalette,
)

/** What the user sees of the lyrics source, for a line of status under the settings. */
class LyricsInfo(val label: String, val lines: Int)

class DemoState(private val context: Context) {
    val player = AudioPlayer()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    var settings by mutableStateOf(DemoSettings())
    var song by mutableStateOf<Song?>(null)
    var lyrics by mutableStateOf<BuiltLyrics?>(null)
    var lyricsInfo by mutableStateOf<LyricsInfo?>(null)
    var message by mutableStateOf<String?>(null)

    /** Plays the file, shows its cover, title and artist, and reads the lyrics out of its tags. */
    fun openMusic(uri: Uri) {
        scope.launch {
            message = null
            try {
                val loaded = withContext(Dispatchers.IO) {
                    val (song, bitmap) = readSong(uri)
                    Triple(song, bitmap, EmbeddedLyrics.read(context, uri))
                }
                player.load(context, uri)
                song = loaded.first
                val found = loaded.third
                if (found == null) {
                    lyrics = null
                    lyricsInfo = null
                    message = "No lyrics found in this file's tags."
                } else {
                    applyLyrics(found.text, found.source, player.durationS)
                }
            } catch (e: Exception) {
                message = "Could not open this file: ${e.message ?: e.javaClass.simpleName}"
            }
        }
    }

    /** A TTML (or LRC, SRT, QRC, plain) file of its own, for a song whose tags hold none. */
    fun openLyricsFile(uri: Uri) {
        scope.launch {
            try {
                val text = withContext(Dispatchers.IO) {
                    context.contentResolver.openInputStream(uri)!!.use { it.readBytes().toString(Charsets.UTF_8) }
                }
                applyLyrics(text, "file", player.durationS)
            } catch (e: Exception) {
                message = "Could not read lyrics: ${e.message ?: e.javaClass.simpleName}"
            }
        }
    }

    private suspend fun applyLyrics(text: String, source: String, durationS: Double) {
        val built = withContext(Dispatchers.Default) {
            val parser = detectParser(text)
            val durationMs = if (durationS > 0) durationS * 1000 else (parser.parse(text, 0.0).maxOfOrNull { it.startTimeMs + it.durationMs } ?: 0.0) + 8000
            val parsed = parser.parse(text, durationMs)
            buildLyrics(parsed, SetLyricsOptions(songwriters = parser.metadata(text).songwriters))
        }
        lyrics = built
        lyricsInfo = LyricsInfo(source, built.lines.size)
        message = null
    }

    private fun readSong(uri: Uri): Pair<Song, Bitmap?> {
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(context, uri)
            val title = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE)?.takeIf { it.isNotBlank() }
                ?: displayName(uri) ?: "Unknown title"
            val artist = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST)?.takeIf { it.isNotBlank() }
                ?: retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUMARTIST)?.takeIf { it.isNotBlank() }
                ?: "Unknown artist"
            val bitmap = retriever.embeddedPicture?.let { BitmapFactory.decodeByteArray(it, 0, it.size) }
            return Song(title, artist, bitmap?.asImageBitmap(), paletteOf(bitmap)) to bitmap
        } finally {
            retriever.release()
        }
    }

    private fun displayName(uri: Uri): String? = context.contentResolver.query(uri, null, null, null, null)?.use {
        if (it.moveToFirst()) it.getColumnIndex(OpenableColumns.DISPLAY_NAME).takeIf { i -> i >= 0 }?.let { i -> it.getString(i) }?.substringBeforeLast('.') else null
    }

    fun close() {
        player.release()
        scope.cancel()
    }
}
