package braccato.demo.android

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.platform.ComposeView

class MainActivity : ComponentActivity() {
    private lateinit var state: DemoState

    private val pickMusic = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) state.openMusic(uri)
    }
    private val pickLyricsFile = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) state.openLyricsFile(uri)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        state = DemoState(applicationContext)
        setContentView(
            ComposeView(this).apply {
                setContent {
                    DemoScreen(
                        state = state,
                        onOpenMusic = { pickMusic.launch(arrayOf("audio/*", "application/ogg")) },
                        onOpenLyricsFile = { pickLyricsFile.launch(arrayOf("*/*")) },
                    )
                }
            },
        )
    }

    override fun onStop() {
        super.onStop()
        if (state.player.playing) state.player.toggle()
    }

    override fun onDestroy() {
        super.onDestroy()
        if (isFinishing) state.close()
    }
}
