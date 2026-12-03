package braccato.demo.android

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import dev.kiyoshi.braccato.compose.BraccatoLyrics
import dev.kiyoshi.braccato.compose.BraccatoStage
import dev.kiyoshi.braccato.compose.BraccatoTheme
import dev.kiyoshi.braccato.compose.PlaybackSnapshot
import dev.kiyoshi.braccato.compose.rememberBraccatoLyricsState
import dev.kiyoshi.braccato.core.TickOptions
import kotlinx.coroutines.delay

@Composable
fun DemoScreen(state: DemoState, onOpenMusic: () -> Unit, onOpenLyricsFile: () -> Unit) {
    val settings = state.settings
    val palette = state.song?.palette ?: CoverPalette.Default
    val top by animateColorAsState(palette.top, tween(700))
    val middle by animateColorAsState(palette.middle, tween(700))
    val bottom by animateColorAsState(palette.bottom, tween(700))
    val accentTarget = if (settings.coverColors) palette.accent else Color.White
    val accent by animateColorAsState(accentTarget, tween(700))

    var menuOpen by remember { mutableStateOf(false) }
    var settingsOpen by remember { mutableStateOf(false) }

    Box(
        Modifier
            .fillMaxSize()
            .drawBehind {
                drawRect(Brush.verticalGradient(listOf(top, bottom)))
                drawRect(
                    Brush.radialGradient(
                        listOf(middle, Color.Transparent),
                        center = Offset(size.width, size.height * 0.28f),
                        radius = size.maxDimension * 0.75f,
                    ),
                )
            },
    ) {
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
            TopBar(
                song = state.song,
                settings = settings,
                accent = accent,
                menuOpen = menuOpen,
                onMenuToggle = { menuOpen = it },
                onOpenMusic = { menuOpen = false; onOpenMusic() },
                onOpenLyricsFile = { menuOpen = false; onOpenLyricsFile() },
                onSettings = { menuOpen = false; settingsOpen = true },
            )

            Box(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 24.dp)) {
                LyricsArea(state, accent)
            }

            if (settings.showControls && state.song != null) PlayerBar(state, accent)
        }

        if (settingsOpen) SettingsPanel(state, accent) { settingsOpen = false }
    }
}

@Composable
private fun TopBar(
    song: Song?,
    settings: DemoSettings,
    accent: Color,
    menuOpen: Boolean,
    onMenuToggle: (Boolean) -> Unit,
    onOpenMusic: () -> Unit,
    onOpenLyricsFile: () -> Unit,
    onSettings: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(86.dp).clip(RoundedCornerShape(18.dp)).background(accent.copy(alpha = 0.16f)), contentAlignment = Alignment.Center) {
            val cover = song?.cover
            if (cover != null) {
                Image(cover, contentDescription = "Album cover", modifier = Modifier.matchParentSize(), contentScale = ContentScale.Crop)
            } else {
                Label("\u266A", accent, 34f)
            }
        }
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Label(song?.title ?: "Nothing playing", accent, 22f, FontWeight.Medium, settings.font.family)
            Label(song?.artist ?: "Open music from the menu", accent.copy(alpha = 0.65f), 16f, family = settings.font.family)
        }
        Spacer(Modifier.width(8.dp))
        Box {
            DotsButton(accent) { onMenuToggle(!menuOpen) }
            if (menuOpen) {
                val offsetY = with(LocalDensity.current) { 52.dp.roundToPx() }
                Popup(
                    alignment = Alignment.TopEnd,
                    offset = IntOffset(0, offsetY),
                    onDismissRequest = { onMenuToggle(false) },
                    properties = PopupProperties(focusable = true),
                ) {
                    Column(
                        Modifier
                            .width(230.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(Color(0xFF1E1E1E))
                            .padding(vertical = 6.dp),
                    ) {
                        MenuItem("Open music", onOpenMusic)
                        MenuItem("Open lyrics file (TTML)", onOpenLyricsFile)
                        MenuItem("Settings", onSettings)
                    }
                }
            }
        }
    }
}

@Composable
private fun MenuItem(text: String, onClick: () -> Unit) {
    Box(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 18.dp, vertical = 14.dp)) {
        Label(text, Color.White, 16f)
    }
}

@Composable
private fun BoxScope.LyricsArea(state: DemoState, accent: Color) {
    val s = state.settings
    val lyrics = state.lyrics
    if (lyrics == null) {
        Column(Modifier.align(Alignment.Center).padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Label(state.message ?: "Open a song with TTML lyrics in its tags.", accent.copy(alpha = 0.8f), 16f, family = s.font.family)
            if (state.message == null) Label("\u22EE  \u2192  Open music", accent.copy(alpha = 0.5f), 14f, family = s.font.family)
        }
        return
    }
    val theme = remember(s, accent) {
        BraccatoTheme.Default.copy(
            textColor = accent,
            inactiveOpacity = s.inactiveOpacity,
            glowColor = accent.copy(alpha = 0.5f),
            translatedColor = accent.copy(alpha = 0.6f),
            fontFamily = s.font.family,
            fontSize = s.fontSizeDp.dp,
            translatedFontSize = (s.fontSizeDp * 0.66f).dp,
            linePadding = s.linePaddingDp.dp,
            animations = s.animations,
        )
    }
    val tick = remember(s.smoothScroll, s.offsetS) {
        TickOptions(isPlaying = false, smoothScroll = s.smoothScroll, globalLyricOffset = s.offsetS.toDouble())
    }
    val playback = { PlaybackSnapshot(timeS = state.player.positionS(), isPlaying = state.player.playing) }

    if (s.stage) {
        BraccatoStage(lyrics = lyrics, playback = playback, modifier = Modifier.fillMaxSize(), theme = theme, tickOptions = tick)
    } else {
        val lyricsState = rememberBraccatoLyricsState()
        BraccatoLyrics(
            lyrics = lyrics,
            playback = playback,
            modifier = Modifier.fillMaxSize(),
            theme = theme,
            state = lyricsState,
            tickOptions = tick,
            onSeek = { state.player.seekTo(it) },
        )
        if (lyricsState.resumeAffordanceVisible) {
            Box(
                Modifier
                    .align(Alignment.BottomCenter)
                    .padding(16.dp)
                    .clip(RoundedCornerShape(50))
                    .background(accent.copy(alpha = 0.3f))
                    .clickable { lyricsState.resumeAutoscroll() }
                    .padding(horizontal = 16.dp, vertical = 8.dp),
            ) { Label("Resume autoscroll", accent) }
        }
    }
}

@Composable
private fun PlayerBar(state: DemoState, accent: Color) {
    var position by remember { mutableDoubleStateOf(0.0) }
    LaunchedEffect(state.song) {
        while (true) {
            position = state.player.positionS()
            delay(200)
        }
    }
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        PlayPauseButton(state.player.playing, accent) { state.player.toggle() }
        Label(formatTime(position), accent.copy(alpha = 0.8f), 12f)
        SeekBar(
            position = position,
            duration = state.player.durationS,
            accent = accent,
            onSeek = { state.player.seekTo(it); position = it },
            modifier = Modifier.weight(1f),
        )
        Label(formatTime(state.player.durationS), accent.copy(alpha = 0.8f), 12f)
    }
}

@Composable
private fun SettingsPanel(state: DemoState, accent: Color, onClose: () -> Unit) {
    val s = state.settings
    fun update(block: DemoSettings.() -> DemoSettings) { state.settings = state.settings.block() }

    BoxWithConstraints(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.5f)).clickable(onClick = onClose)) {
        Column(
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .heightIn(max = maxHeight * 0.82f)
                .clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                .background(Color(0xF2161616))
                .clickable(enabled = false) {}
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 20.dp),
        ) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Label("Settings", Color.White, 20f, FontWeight.SemiBold)
                Box(Modifier.clip(RoundedCornerShape(50)).clickable(onClick = onClose).padding(horizontal = 12.dp, vertical = 6.dp)) {
                    Label("Done", accent, 15f, FontWeight.Medium)
                }
            }
            state.lyricsInfo?.let { Label("Lyrics: ${it.lines} lines from ${it.label}", Color.White.copy(alpha = 0.55f), 12f, modifier = Modifier.padding(top = 4.dp)) }

            SectionTitle("Layout", accent)
            ChoiceRow(listOf(false, true), s.stage, { if (it) "Stage" else "Scroll" }, accent) { v -> update { copy(stage = v) } }

            SectionTitle("Text", accent)
            ChoiceRow(FontChoice.entries, s.font, { it.label }, accent) { v -> update { copy(font = v) } }
            SettingSlider("Font size", s.fontSizeDp, 18f..60f, "${s.fontSizeDp.toInt()} dp", accent) { v -> update { copy(fontSizeDp = v) } }
            SettingSlider("Line spacing", s.linePaddingDp, 4f..48f, "${s.linePaddingDp.toInt()} dp", accent) { v -> update { copy(linePaddingDp = v) } }
            SettingSlider("Inactive lines", s.inactiveOpacity, 0.05f..0.8f, "${(s.inactiveOpacity * 100).toInt()}%", accent) { v -> update { copy(inactiveOpacity = v) } }

            SectionTitle("Timing", accent)
            SettingSlider("Lyric offset", s.offsetS, -2f..2f, "%+.2f s".format(s.offsetS), accent) { v -> update { copy(offsetS = (v * 20).toInt() / 20f) } }

            SectionTitle("Look", accent)
            SettingSwitch("Colors from album cover", s.coverColors, accent) { v -> update { copy(coverColors = v) } }
            SettingSwitch("Player controls", s.showControls, accent) { v -> update { copy(showControls = v) } }
            SettingSwitch("Smooth scroll", s.smoothScroll, accent) { v -> update { copy(smoothScroll = v) } }

            SectionTitle("Animations", accent)
            val a = s.animations
            SettingSwitch("Line grows as sung", a.lineScale, accent) { v -> update { copy(animations = a.copy(lineScale = v)) } }
            SettingSwitch("Word wobble", a.wordWobble, accent) { v -> update { copy(animations = a.copy(wordWobble = v)) } }
            SettingSwitch("Highlight swipe", a.highlightSwipe, accent) { v -> update { copy(animations = a.copy(highlightSwipe = v)) } }
            SettingSwitch("Glow", a.highlightGlow, accent) { v -> update { copy(animations = a.copy(highlightGlow = v)) } }
            SettingSwitch("Highlight fade", a.highlightFade, accent) { v -> update { copy(animations = a.copy(highlightFade = v)) } }
            SettingSwitch("Animated scroll", a.scroll, accent) { v -> update { copy(animations = a.copy(scroll = v)) } }
            SettingSwitch("Instrumental note", a.instrumental, accent) { v -> update { copy(animations = a.copy(instrumental = v)) } }

            Box(
                Modifier
                    .padding(top = 20.dp)
                    .clip(RoundedCornerShape(50))
                    .background(Color.White.copy(alpha = 0.12f))
                    .clickable { state.settings = DemoSettings() }
                    .padding(horizontal = 18.dp, vertical = 10.dp),
            ) { Label("Reset to defaults", Color.White) }
        }
    }
}
