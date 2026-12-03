// Small controls drawn by hand, so the demo needs Compose's foundation and nothing else.
package braccato.demo.android

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun Label(
    text: String,
    color: Color = Color.White,
    size: Float = 14f,
    weight: FontWeight = FontWeight.Normal,
    family: FontFamily? = null,
    modifier: Modifier = Modifier,
) {
    BasicText(text, modifier, style = TextStyle(color = color, fontSize = size.sp, fontWeight = weight, fontFamily = family), maxLines = 1)
}

/** A round button with three dots, the menu's anchor. */
@Composable
fun DotsButton(accent: Color, onClick: () -> Unit) {
    Box(
        Modifier.size(44.dp).clip(CircleShape).background(accent.copy(alpha = 0.28f)).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.size(24.dp)) {
            val r = 2.6.dp.toPx()
            for (i in -1..1) drawCircle(accent, r, Offset(size.width / 2, size.height / 2 + i * 7.dp.toPx()))
        }
    }
}

@Composable
fun PlayPauseButton(playing: Boolean, accent: Color, onClick: () -> Unit) {
    Box(
        Modifier.size(48.dp).clip(CircleShape).background(accent.copy(alpha = 0.28f)).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.size(20.dp)) {
            if (playing) {
                val w = size.width * 0.28f
                drawRoundRect(accent, Offset(size.width * 0.1f, 0f), Size(w, size.height), CornerRadius(2.dp.toPx()))
                drawRoundRect(accent, Offset(size.width * 0.62f, 0f), Size(w, size.height), CornerRadius(2.dp.toPx()))
            } else {
                val p = Path().apply {
                    moveTo(size.width * 0.15f, 0f)
                    lineTo(size.width, size.height / 2)
                    lineTo(size.width * 0.15f, size.height)
                    close()
                }
                drawPath(p, accent)
            }
        }
    }
}

@Composable
fun SeekBar(position: Double, duration: Double, accent: Color, onSeek: (Double) -> Unit, modifier: Modifier = Modifier) {
    val seek by rememberUpdatedState(onSeek)
    Box(
        modifier
            .height(32.dp)
            .pointerInput(duration) { detectTapGestures { seek(it.x / size.width * duration) } }
            .pointerInput(duration) {
                detectHorizontalDragGestures { change, _ -> seek((change.position.x / size.width).coerceIn(0f, 1f) * duration) }
            },
    ) {
        Canvas(Modifier.matchParentSize()) {
            val track = 4.dp.toPx()
            val top = (size.height - track) / 2
            drawRoundRect(accent.copy(alpha = 0.22f), Offset(0f, top), Size(size.width, track), CornerRadius(track))
            val fraction = if (duration > 0) (position / duration).coerceIn(0.0, 1.0).toFloat() else 0f
            drawRoundRect(accent, Offset(0f, top), Size(size.width * fraction, track), CornerRadius(track))
            drawCircle(accent, 7.dp.toPx(), Offset(size.width * fraction, size.height / 2))
        }
    }
}

@Composable
fun SettingSlider(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    valueText: String,
    accent: Color,
    onChange: (Float) -> Unit,
) {
    val change by rememberUpdatedState(onChange)
    Column(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Label(label, Color.White)
            Label(valueText, accent)
        }
        Box(
            Modifier
                .fillMaxWidth()
                .height(32.dp)
                .pointerInput(range) {
                    detectTapGestures { change(range.start + (it.x / size.width).coerceIn(0f, 1f) * (range.endInclusive - range.start)) }
                }
                .pointerInput(range) {
                    detectHorizontalDragGestures { c, _ ->
                        change(range.start + (c.position.x / size.width).coerceIn(0f, 1f) * (range.endInclusive - range.start))
                    }
                },
        ) {
            Canvas(Modifier.matchParentSize()) {
                val track = 4.dp.toPx()
                val top = (size.height - track) / 2
                val f = ((value - range.start) / (range.endInclusive - range.start)).coerceIn(0f, 1f)
                drawRoundRect(Color.White.copy(alpha = 0.16f), Offset(0f, top), Size(size.width, track), CornerRadius(track))
                drawRoundRect(accent, Offset(0f, top), Size(size.width * f, track), CornerRadius(track))
                drawCircle(accent, 9.dp.toPx(), Offset(size.width * f, size.height / 2))
            }
        }
    }
}

@Composable
fun SettingSwitch(label: String, checked: Boolean, accent: Color, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable { onChange(!checked) }.padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Label(label)
        Box(
            Modifier.width(44.dp).height(26.dp).clip(CircleShape)
                .background(if (checked) accent.copy(alpha = 0.9f) else Color.White.copy(alpha = 0.18f)),
        ) {
            Box(
                Modifier.padding(3.dp).offset(x = if (checked) 18.dp else 0.dp).size(20.dp).clip(CircleShape)
                    .background(if (checked) Color.Black.copy(alpha = 0.75f) else Color.White),
            )
        }
    }
}

@Composable
fun <T> ChoiceRow(options: List<T>, selected: T, text: (T) -> String, accent: Color, onSelect: (T) -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        for (option in options) {
            val on = option == selected
            Box(
                Modifier
                    .clip(RoundedCornerShape(50))
                    .background(if (on) accent else Color.White.copy(alpha = 0.12f))
                    .clickable { onSelect(option) }
                    .padding(horizontal = 14.dp, vertical = 8.dp),
            ) {
                Label(text(option), if (on) Color.Black.copy(alpha = 0.85f) else Color.White, weight = if (on) FontWeight.SemiBold else FontWeight.Normal)
            }
        }
    }
}

@Composable
fun SectionTitle(text: String, accent: Color) {
    Label(text.uppercase(), accent.copy(alpha = 0.8f), 12f, FontWeight.SemiBold, modifier = Modifier.padding(top = 16.dp, bottom = 4.dp))
}

fun formatTime(s: Double): String {
    val total = s.toInt().coerceAtLeast(0)
    return "%d:%02d".format(total / 60, total % 60)
}
