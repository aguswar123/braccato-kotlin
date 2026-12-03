package braccato.demo.android

import android.graphics.Bitmap
import androidx.compose.ui.graphics.Color

/** The colours a cover gives the screen: a three-stop background and one bright colour for the text. */
class CoverPalette(val top: Color, val middle: Color, val bottom: Color, val accent: Color) {
    companion object {
        val Default = CoverPalette(
            top = Color(0xFF3A2F00),
            middle = Color(0xFF4A2D00),
            bottom = Color(0xFF1B3300),
            accent = Color(0xFFE6F53A),
        )
    }
}

private fun hsvColor(h: Float, s: Float, v: Float): Color =
    Color(android.graphics.Color.HSVToColor(floatArrayOf(((h % 360f) + 360f) % 360f, s.coerceIn(0f, 1f), v.coerceIn(0f, 1f))))

/**
 * Finds the cover's two strongest hues (weighted by saturation and brightness, so grey and black don't
 * win) and darkens them into a background; the text takes the strongest hue at full brightness.
 */
fun paletteOf(bitmap: Bitmap?): CoverPalette {
    if (bitmap == null) return CoverPalette.Default
    val small = Bitmap.createScaledBitmap(bitmap, 24, 24, true)
    val weight = FloatArray(12)
    val hueSum = FloatArray(12)
    val count = IntArray(12)
    val hsv = FloatArray(3)
    for (y in 0 until small.height) for (x in 0 until small.width) {
        android.graphics.Color.colorToHSV(small.getPixel(x, y), hsv)
        if (hsv[1] < 0.15f || hsv[2] < 0.15f) continue
        val bin = (hsv[0] / 30f).toInt().coerceIn(0, 11)
        weight[bin] += hsv[1] * hsv[2]
        hueSum[bin] += hsv[0]
        count[bin]++
    }
    if (small !== bitmap) small.recycle()
    val first = weight.indices.maxByOrNull { weight[it] } ?: return CoverPalette.Default
    if (weight[first] <= 0f) return CoverPalette.Default
    val second = weight.indices
        .filter { i -> val d = kotlin.math.abs(i - first); minOf(d, 12 - d) >= 2 && weight[i] > 0f }
        .maxByOrNull { weight[it] }
    val h1 = hueSum[first] / count[first]
    val h2 = second?.let { hueSum[it] / count[it] } ?: (h1 + 35f)
    return CoverPalette(
        top = hsvColor(h1, 0.85f, 0.26f),
        middle = hsvColor(h2, 0.9f, 0.30f),
        bottom = hsvColor(h1 + (h2 - h1) / 2f, 0.9f, 0.17f),
        accent = hsvColor(h1, 0.72f, 1f),
    )
}
