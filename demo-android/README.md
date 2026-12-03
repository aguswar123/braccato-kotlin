# demo-android

An Android demo for braccato-kotlin. Pick a song and it plays, shows its cover, title and artist, and
reads the lyrics, TTML included, straight out of the file's tags.

    ./gradlew :demo-android:installDebug

- **Top bar:** album cover, title, artist, and a 3-dot menu on the right.
- **Menu:** Open music, Open lyrics file (TTML, LRC, SRT, QRC or plain text), Settings.
- **Settings:** Scroll or Stage layout, font, size, line spacing, inactive-line opacity, lyric offset,
  colours from the cover, player controls, smooth scroll, and each lyric animation.
- **Embedded lyrics:** MP3 (ID3v2 `USLT`, `TXXX`), FLAC / Ogg Vorbis / Opus (Vorbis comments such as
  `LYRICS`, `TTML`), M4A (`©lyr`, freeform `----` atoms). See `EmbeddedLyrics.kt`.
