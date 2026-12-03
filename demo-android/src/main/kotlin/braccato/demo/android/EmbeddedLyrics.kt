// Reads lyrics, TTML included, straight out of an audio file's tags. No library: the tag formats are
// small enough to walk by hand, and walking them keeps the file seekable, so a large song is never
// loaded whole.
//
//   MP3 (and anything with an ID3v2 header)  USLT frames, and TXXX frames named like lyrics or TTML
//   FLAC                                     Vorbis comments: LYRICS, UNSYNCEDLYRICS, TTML, ...
//   M4A / MP4                                the ©lyr atom, and freeform ---- atoms named like TTML
//   Ogg Vorbis / Opus                        the same Vorbis comments as FLAC
package braccato.demo.android

import android.content.Context
import android.net.Uri
import java.io.FileInputStream
import java.nio.ByteBuffer
import java.nio.channels.FileChannel
import java.nio.charset.Charset

/** Lyrics found in a file, and which tag they came from. */
class EmbeddedLyricsResult(val text: String, val source: String) {
    val isTtml: Boolean get() = looksLikeTtml(text)
}

private class Candidate(val source: String, val text: String)

private const val MAX_TAG_BYTES = 32 * 1024 * 1024

fun looksLikeTtml(text: String): Boolean = text.contains("<tt", ignoreCase = true) && text.contains("</tt>", ignoreCase = true)

private fun keyLooksLikeLyrics(key: String): Boolean {
    val k = key.lowercase()
    return "lyric" in k || "ttml" in k || k == "lrc"
}

object EmbeddedLyrics {
    /** The best lyrics in the file: a TTML document if there is one, else the first non-blank text. Null if none. */
    fun read(context: Context, uri: Uri): EmbeddedLyricsResult? {
        val candidates = try {
            context.contentResolver.openFileDescriptor(uri, "r")?.use { pfd ->
                FileInputStream(pfd.fileDescriptor).channel.use { readCandidates(it) }
            }
        } catch (_: Exception) {
            null
        } ?: return null
        val best = candidates.firstOrNull { looksLikeTtml(it.text) } ?: candidates.firstOrNull { it.text.isNotBlank() }
        return best?.let { EmbeddedLyricsResult(it.text.trim().trimStart('\uFEFF'), it.source) }
    }

    private fun readCandidates(ch: FileChannel): List<Candidate> {
        val size = ch.size()
        val head = readAt(ch, 0, 12)
        if (head.size < 8) return emptyList()
        val out = ArrayList<Candidate>()
        fun tag(b: ByteArray, at: Int, s: String) = b.size >= at + s.length && String(b, at, s.length, Charsets.ISO_8859_1) == s
        when {
            tag(head, 0, "ID3") -> {
                val tagEnd = readId3(ch, out)
                // A FLAC file can carry an ID3 tag in front of its own.
                if (tag(readAt(ch, tagEnd, 4), 0, "fLaC")) readFlac(ch, tagEnd, out)
            }
            tag(head, 0, "fLaC") -> readFlac(ch, 0, out)
            tag(head, 0, "OggS") -> readOgg(ch, size, out)
            tag(head, 4, "ftyp") -> readMp4(ch, size, out)
        }
        return out
    }

    // ---- ID3v2 ----

    /** Reads the frames; returns where the tag ends in the file. */
    private fun readId3(ch: FileChannel, out: MutableList<Candidate>): Long {
        val h = readAt(ch, 0, 10)
        val version = h[3].toInt()
        val flags = h[5].toInt() and 0xFF
        val tagSize = syncsafe(h, 6)
        val footer = if (version == 4 && flags and 0x10 != 0) 10 else 0
        val end = 10L + tagSize + footer
        if (version !in 2..4) return end
        var data = readAt(ch, 10, tagSize.coerceAtMost(MAX_TAG_BYTES))
        if (version < 4 && flags and 0x80 != 0) data = unsync(data)
        var pos = 0
        if (version >= 3 && flags and 0x40 != 0 && data.size >= 4) {
            pos = if (version == 4) syncsafe(data, 0) else be32(data, 0) + 4
        }
        val idLen = if (version == 2) 3 else 4
        val headerLen = if (version == 2) 6 else 10
        while (pos + headerLen <= data.size && data[pos] != 0.toByte()) {
            val id = String(data, pos, idLen, Charsets.ISO_8859_1)
            val frameSize = when (version) {
                2 -> (u8(data, pos + 3) shl 16) or (u8(data, pos + 4) shl 8) or u8(data, pos + 5)
                3 -> be32(data, pos + 4)
                else -> syncsafe(data, pos + 4)
            }
            val bodyStart = pos + headerLen
            val bodyEnd = bodyStart + frameSize
            if (frameSize < 0 || bodyEnd > data.size) break
            var body = data.copyOfRange(bodyStart, bodyEnd)
            if (version == 4) {
                val formatFlags = u8(data, pos + 9)
                if (formatFlags and 0x01 != 0 && body.size >= 4) body = body.copyOfRange(4, body.size)
                if (formatFlags and 0x02 != 0) body = unsync(body)
            }
            when (id) {
                "USLT", "ULT" -> id3Uslt(body)?.let { out += Candidate("ID3 $id", it) }
                "TXXX", "TXX" -> id3Txxx(body)?.let { (desc, value) ->
                    if (keyLooksLikeLyrics(desc) || looksLikeTtml(value)) out += Candidate("ID3 TXXX:$desc", value)
                }
            }
            pos = bodyEnd
        }
        return end
    }

    /** USLT: encoding, language (3), descriptor, text. */
    private fun id3Uslt(b: ByteArray): String? {
        if (b.size < 5) return null
        val enc = u8(b, 0)
        val textStart = terminatorEnd(b, 4, enc)
        return decode(enc, b, textStart, b.size).ifBlank { null }
    }

    /** TXXX: encoding, description, value. */
    private fun id3Txxx(b: ByteArray): Pair<String, String>? {
        if (b.size < 2) return null
        val enc = u8(b, 0)
        val valueStart = terminatorEnd(b, 1, enc)
        val descEnd = (valueStart - if (enc == 1 || enc == 2) 2 else 1).coerceAtLeast(1)
        val desc = decode(enc, b, 1, descEnd)
        val value = decode(enc, b, valueStart, b.size)
        return if (value.isBlank()) null else desc to value
    }

    /** The index just past the terminator of a string that starts at [from]. */
    private fun terminatorEnd(b: ByteArray, from: Int, enc: Int): Int {
        var i = from
        if (enc == 1 || enc == 2) {
            while (i + 1 < b.size && !(b[i] == 0.toByte() && b[i + 1] == 0.toByte())) i += 2
            return minOf(i + 2, b.size)
        }
        while (i < b.size && b[i] != 0.toByte()) i++
        return minOf(i + 1, b.size)
    }

    private fun decode(enc: Int, b: ByteArray, from: Int, to: Int): String {
        if (from >= to) return ""
        val cs: Charset = when (enc) {
            0 -> Charsets.ISO_8859_1
            1 -> Charsets.UTF_16 // reads the byte order mark
            2 -> Charsets.UTF_16BE
            else -> Charsets.UTF_8
        }
        return String(b, from, to - from, cs).trimEnd('\u0000')
    }

    /** Undoes unsynchronisation: every 0xFF 0x00 stands for 0xFF. */
    private fun unsync(b: ByteArray): ByteArray {
        val out = java.io.ByteArrayOutputStream(b.size)
        var i = 0
        while (i < b.size) {
            out.write(b[i].toInt())
            if (b[i] == 0xFF.toByte() && i + 1 < b.size && b[i + 1] == 0.toByte()) i++
            i++
        }
        return out.toByteArray()
    }

    // ---- FLAC and Ogg: Vorbis comments ----

    private fun readFlac(ch: FileChannel, start: Long, out: MutableList<Candidate>) {
        var pos = start + 4
        while (true) {
            val h = readAt(ch, pos, 4)
            if (h.size < 4) return
            val last = h[0].toInt() and 0x80 != 0
            val type = h[0].toInt() and 0x7F
            val len = (u8(h, 1) shl 16) or (u8(h, 2) shl 8) or u8(h, 3)
            if (type == 4 && len <= MAX_TAG_BYTES) vorbisComments(readAt(ch, pos + 4, len), 0, out, "FLAC")
            if (last) return
            pos += 4L + len
        }
    }

    private fun readOgg(ch: FileChannel, size: Long, out: MutableList<Candidate>) {
        val all = readAt(ch, 0, minOf(size, 16L * 1024 * 1024).toInt())
        // The pages' payloads one after another: a comment packet may run over several pages.
        val payload = java.io.ByteArrayOutputStream()
        var pos = 0
        while (pos + 27 <= all.size && String(all, pos, 4, Charsets.ISO_8859_1) == "OggS") {
            val segments = u8(all, pos + 26)
            if (pos + 27 + segments > all.size) break
            var bodyLen = 0
            for (i in 0 until segments) bodyLen += u8(all, pos + 27 + i)
            val bodyStart = pos + 27 + segments
            if (bodyStart + bodyLen > all.size) break
            payload.write(all, bodyStart, bodyLen)
            pos = bodyStart + bodyLen
        }
        val bytes = payload.toByteArray()
        indexOf(bytes, "OpusTags".toByteArray())?.let { vorbisComments(bytes, it + 8, out, "Opus"); return }
        indexOf(bytes, byteArrayOf(3, 'v'.code.toByte(), 'o'.code.toByte(), 'r'.code.toByte(), 'b'.code.toByte(), 'i'.code.toByte(), 's'.code.toByte()))
            ?.let { vorbisComments(bytes, it + 7, out, "Vorbis") }
    }

    /** Vendor string, then `KEY=value` entries, every length a little-endian 32 bit number. */
    private fun vorbisComments(b: ByteArray, start: Int, out: MutableList<Candidate>, format: String) {
        var p = start
        fun le32(): Int {
            if (p + 4 > b.size) return -1
            val v = u8(b, p) or (u8(b, p + 1) shl 8) or (u8(b, p + 2) shl 16) or (u8(b, p + 3) shl 24)
            p += 4
            return v
        }
        val vendor = le32()
        if (vendor < 0 || p + vendor > b.size) return
        p += vendor
        val count = le32()
        repeat(count.coerceAtLeast(0)) {
            val len = le32()
            if (len < 0 || p + len > b.size) return
            val entry = String(b, p, len, Charsets.UTF_8)
            p += len
            val eq = entry.indexOf('=')
            if (eq > 0) {
                val key = entry.substring(0, eq)
                val value = entry.substring(eq + 1)
                if (value.isNotBlank() && (keyLooksLikeLyrics(key) || looksLikeTtml(value))) out += Candidate("$format ${key.uppercase()}", value)
            }
        }
    }

    // ---- MP4 / M4A ----

    private fun readMp4(ch: FileChannel, size: Long, out: MutableList<Candidate>) {
        var pos = 0L
        while (pos + 8 <= size) {
            val h = readAt(ch, pos, 16)
            if (h.size < 8) return
            var atomSize = be32(h, 0).toLong() and 0xFFFFFFFFL
            var headerLen = 8
            if (atomSize == 1L && h.size >= 16) {
                atomSize = (be32(h, 8).toLong() shl 32) or (be32(h, 12).toLong() and 0xFFFFFFFFL)
                headerLen = 16
            } else if (atomSize == 0L) atomSize = size - pos
            if (atomSize < headerLen) return
            if (String(h, 4, 4, Charsets.ISO_8859_1) == "moov") {
                val len = (atomSize - headerLen).coerceAtMost(MAX_TAG_BYTES.toLong()).toInt()
                val moov = readAt(ch, pos + headerLen, len)
                mp4Walk(moov, 0, moov.size, out)
                return
            }
            pos += atomSize
        }
    }

    private fun mp4Walk(b: ByteArray, start: Int, end: Int, out: MutableList<Candidate>) {
        var p = start
        while (p + 8 <= end) {
            val size = be32(b, p)
            val type = String(b, p + 4, 4, Charsets.ISO_8859_1)
            if (size < 8 || p + size > end) return
            val bodyStart = p + 8
            val bodyEnd = p + size
            when (type) {
                "udta", "moov" -> mp4Walk(b, bodyStart, bodyEnd, out)
                "meta" -> mp4Walk(b, bodyStart + 4, bodyEnd, out) // version and flags first
                "ilst" -> mp4Items(b, bodyStart, bodyEnd, out)
            }
            p += size
        }
    }

    private fun mp4Items(b: ByteArray, start: Int, end: Int, out: MutableList<Candidate>) {
        var p = start
        while (p + 8 <= end) {
            val size = be32(b, p)
            val type = String(b, p + 4, 4, Charsets.ISO_8859_1)
            if (size < 8 || p + size > end) return
            val bodyStart = p + 8
            val bodyEnd = p + size
            if (type == "\u00A9lyr") {
                mp4Data(b, bodyStart, bodyEnd)?.let { out += Candidate("MP4 \u00A9lyr", it) }
            } else if (type == "----") {
                var name = ""
                var value: String? = null
                var q = bodyStart
                while (q + 8 <= bodyEnd) {
                    val s = be32(b, q)
                    val t = String(b, q + 4, 4, Charsets.ISO_8859_1)
                    if (s < 8 || q + s > bodyEnd) break
                    if (t == "name" && s > 12) name = String(b, q + 12, s - 12, Charsets.UTF_8)
                    if (t == "data") value = mp4Data(b, p + 8, bodyEnd)
                    q += s
                }
                if (value != null && (keyLooksLikeLyrics(name) || looksLikeTtml(value))) out += Candidate("MP4 ----:$name", value)
            }
            p += size
        }
    }

    /** The text of the first `data` child: after its size and type come a version, flags and a locale. */
    private fun mp4Data(b: ByteArray, start: Int, end: Int): String? {
        var q = start
        while (q + 8 <= end) {
            val s = be32(b, q)
            if (s < 8 || q + s > end) return null
            if (String(b, q + 4, 4, Charsets.ISO_8859_1) == "data" && s > 16) {
                return String(b, q + 16, s - 16, Charsets.UTF_8).ifBlank { null }
            }
            q += s
        }
        return null
    }

    // ---- bytes ----

    private fun readAt(ch: FileChannel, pos: Long, len: Int): ByteArray {
        if (len <= 0 || pos < 0) return ByteArray(0)
        val buf = ByteBuffer.allocate(len)
        var at = pos
        while (buf.hasRemaining()) {
            val n = ch.read(buf, at)
            if (n <= 0) break
            at += n
        }
        return buf.array().copyOf(buf.position())
    }

    private fun u8(b: ByteArray, i: Int) = b[i].toInt() and 0xFF
    private fun be32(b: ByteArray, i: Int) = (u8(b, i) shl 24) or (u8(b, i + 1) shl 16) or (u8(b, i + 2) shl 8) or u8(b, i + 3)
    private fun syncsafe(b: ByteArray, i: Int) = ((b[i].toInt() and 0x7F) shl 21) or ((b[i + 1].toInt() and 0x7F) shl 14) or ((b[i + 2].toInt() and 0x7F) shl 7) or (b[i + 3].toInt() and 0x7F)

    private fun indexOf(hay: ByteArray, needle: ByteArray): Int? {
        outer@ for (i in 0..hay.size - needle.size) {
            for (j in needle.indices) if (hay[i + j] != needle[j]) continue@outer
            return i
        }
        return null
    }
}
