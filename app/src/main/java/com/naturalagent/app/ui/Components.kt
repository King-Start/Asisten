package com.naturalagent.app.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.naturalagent.app.ui.theme.Accent
import com.naturalagent.app.ui.theme.Bg
import com.naturalagent.app.ui.theme.Border
import com.naturalagent.app.ui.theme.BorderInput
import com.naturalagent.app.ui.theme.Danger
import com.naturalagent.app.ui.theme.Glass
import com.naturalagent.app.ui.theme.OnAccent
import com.naturalagent.app.ui.theme.TextMuted
import com.naturalagent.app.ui.theme.TextPrimary
import com.naturalagent.app.ui.theme.TextSoft
import kotlin.math.roundToInt
import kotlin.math.sqrt

private val CardShape = RoundedCornerShape(22.dp)
private val ButtonShape = RoundedCornerShape(16.dp)
private val InputShape = RoundedCornerShape(14.dp)
private val Ink = TextPrimary

// ───────────────────────── Kerangka layar ─────────────────────────

/** Halaman kertas krem; judul diberi garis bawah gambar tangan. */
@Composable
fun ScreenScaffold(
    title: String,
    subtitle: String? = null,
    onBack: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    CompositionLocalProvider(LocalContentColor provides TextPrimary) {
        Box(modifier = Modifier.fillMaxSize().paperBackground()) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .systemBarsPadding()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 18.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                if (onBack != null) {
                    Text(
                        "‹  Kembali",
                        color = TextMuted,
                        fontSize = 14.sp,
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .clickable(role = Role.Button, onClick = onBack)
                            .padding(vertical = 6.dp, horizontal = 2.dp)
                    )
                }
                Column(modifier = Modifier.padding(bottom = 4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(title, style = MaterialTheme.typography.titleLarge, color = TextPrimary)
                    Canvas(Modifier.width(120.dp).height(10.dp)) {
                        sketchLine(Ink, Offset(0f, 5.dp.toPx()), Offset(size.width, 4.dp.toPx()), 2.2.dp.toPx(), 5, 1.6.dp.toPx())
                    }
                    if (subtitle != null) {
                        Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = TextMuted)
                    }
                }
                content()
            }
        }
    }
}

// ───────────────────────── Kartu ─────────────────────────

/** Kartu bergaris tinta; param [glow] dipertahankan demi kompatibilitas tetapi diabaikan. */
@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    @Suppress("UNUSED_PARAMETER") glow: Color? = null,
    padding: Dp = 18.dp,
    content: @Composable ColumnScope.() -> Unit
) {
    var m = modifier
        .fillMaxWidth()
        .clip(CardShape)
        .background(Glass)
        .drawBehind { sketchBox(Ink, 22.dp.toPx(), seed = 3) }
    if (onClick != null) m = m.clickable(role = Role.Button, onClick = onClick)
    Column(
        modifier = m.padding(padding),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        content = content
    )
}

@Composable
fun AppCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) = GlassCard(modifier = modifier, onClick = onClick, content = content)

/** Kartu sorotan bertema AI: bingkai lebih tebal + jaringan saraf dari goresan pensil. */
@Composable
fun AiCard(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(CardShape)
            .background(Color(0x80E6DCC4))
            .drawBehind { sketchBox(Ink, 22.dp.toPx(), seed = 9, width = 2.2.dp.toPx()) }
    ) {
        NeuralGraphic(Modifier.matchParentSize())
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            content = content
        )
    }
}

private val NeuralPoints = listOf(
    0.04f to 0.18f, 0.16f to 0.62f, 0.10f to 0.92f, 0.28f to 0.32f, 0.40f to 0.78f,
    0.50f to 0.12f, 0.60f to 0.52f, 0.70f to 0.90f, 0.78f to 0.22f, 0.88f to 0.58f,
    0.96f to 0.10f, 0.97f to 0.88f
)

/** Simpul & garis pensil tipis; sengaja pudar agar teks tetap terbaca. */
@Composable
fun NeuralGraphic(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val pts = NeuralPoints.map { Offset(it.first * size.width, it.second * size.height) }
        val maxD = size.width * 0.34f
        var k = 0
        for (i in pts.indices) for (j in i + 1 until pts.size) {
            val dx = pts[i].x - pts[j].x
            val dy = pts[i].y - pts[j].y
            if (sqrt(dx * dx + dy * dy) < maxD) {
                sketchLine(Ink.copy(alpha = 0.16f), pts[i], pts[j], 1.dp.toPx(), 40 + k++, 1.2.dp.toPx())
            }
        }
        pts.forEach { p ->
            drawCircle(Ink.copy(alpha = 0.35f), radius = 3.6.dp.toPx(), center = p, style = Stroke(1.2.dp.toPx()))
            drawCircle(Ink.copy(alpha = 0.45f), radius = 1.1.dp.toPx(), center = p)
        }
    }
}

@Composable
fun SectionLabel(text: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.padding(top = 8.dp, start = 2.dp)
    ) {
        Canvas(Modifier.size(width = 22.dp, height = 8.dp)) {
            sketchLine(Ink, Offset(0f, size.height / 2), Offset(size.width, size.height / 2 - 1.dp.toPx()), 2.dp.toPx(), 12, 1.dp.toPx())
        }
        Text(
            text.uppercase(),
            style = MaterialTheme.typography.labelSmall,
            color = TextMuted,
            modifier = Modifier.padding(start = 10.dp)
        )
    }
}

// ───────────────────────── Ikon & lencana ─────────────────────────

@Composable
fun IconBadge(tint: Color = Accent, size: Dp = 44.dp, content: @Composable BoxScope.() -> Unit) {
    Box(
        modifier = Modifier
            .size(size)
            .drawBehind { sketchBox(tint, 13.dp.toPx(), seed = 21, width = 1.5.dp.toPx()) },
        contentAlignment = Alignment.Center,
        content = content
    )
}

@Composable
fun EmojiBadge(emoji: String, tint: Color = Accent) {
    IconBadge(tint = tint, size = 48.dp) { Text(emoji, fontSize = 22.sp) }
}

@Composable
fun Chevron(expanded: Boolean, tint: Color = TextMuted) {
    val angle by animateFloatAsState(if (expanded) 180f else 0f, tween(200), label = "chev")
    Icon(
        imageVector = Icons.Default.KeyboardArrowDown,
        contentDescription = null,
        tint = tint,
        modifier = Modifier.size(22.dp).rotate(angle)
    )
}

/** Matahari sederhana untuk "Pengaturan Layar". */
@Composable
fun BrightnessGlyph(tint: Color, size: Dp = 22.dp) {
    Canvas(Modifier.size(size)) {
        val c = Offset(this.size.width / 2, this.size.height / 2)
        val r = this.size.width * 0.20f
        val sw = 1.8.dp.toPx()
        drawCircle(tint, radius = r, center = c, style = Stroke(sw))
        for (i in 0 until 8) {
            val a = Math.toRadians(i * 45.0)
            val dx = Math.cos(a).toFloat()
            val dy = Math.sin(a).toFloat()
            drawLine(
                tint,
                Offset(c.x + dx * r * 1.65f, c.y + dy * r * 1.65f),
                Offset(c.x + dx * r * 2.25f, c.y + dy * r * 2.25f),
                strokeWidth = sw, cap = StrokeCap.Round
            )
        }
    }
}

/** Lingkaran dicoret untuk "Jangan Ganggu". */
@Composable
fun DndGlyph(tint: Color, size: Dp = 22.dp) {
    Canvas(Modifier.size(size)) {
        val w = this.size.width
        val sw = 1.9.dp.toPx()
        drawCircle(tint, radius = w * 0.42f, center = Offset(w / 2, w / 2), style = Stroke(sw))
        drawLine(tint, Offset(w * 0.24f, w * 0.24f), Offset(w * 0.76f, w * 0.76f), strokeWidth = sw, cap = StrokeCap.Round)
    }
}

@Composable
fun Pill(text: String, color: Color = TextSoft) {
    Text(
        text,
        style = MaterialTheme.typography.labelMedium,
        color = color,
        modifier = Modifier
            .drawBehind { sketchBox(color, size.height, seed = 31, width = 1.3.dp.toPx()) }
            .padding(horizontal = 14.dp, vertical = 6.dp)
    )
}

// ───────────────────────── Kontrol ─────────────────────────

/** Saklar sketsa: mati = diarsir pensil, bulat kosong di kiri; nyala = terisi tinta, bulat di kanan. */
@Composable
fun GlowSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    val p by animateFloatAsState(if (checked) 1f else 0f, tween(180), label = "switch")
    Box(
        modifier = modifier
            .alpha(if (enabled) 1f else 0.45f)
            .size(width = 52.dp, height = 30.dp)
            .clip(CircleShape)
            .background(lerp(Color.Transparent, Ink, p))
            .drawBehind {
                if (p < 1f) hatch(Ink.copy(alpha = 0.35f * (1f - p)), 5.dp.toPx(), 1.dp.toPx())
                sketchBox(Ink, size.height, seed = 5, width = 1.8.dp.toPx())
            }
            .toggleable(value = checked, enabled = enabled, role = Role.Switch, onValueChange = onCheckedChange)
    ) {
        Box(
            modifier = Modifier
                .align(Alignment.CenterStart)
                .offset { IntOffset(((5f + 22f * p).dp.roundToPx()), 0) }
                .size(20.dp)
                .background(Bg, CircleShape)
                .border(1.8.dp, if (checked) Bg else Ink, CircleShape)
        )
    }
}

@Composable
fun GlowCheck(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    Box(
        modifier = modifier
            .alpha(if (enabled) 1f else 0.45f)
            .size(24.dp)
            .drawBehind { sketchBox(Ink, 5.dp.toPx(), seed = 14, width = 1.6.dp.toPx()) }
            .toggleable(value = checked, enabled = enabled, role = Role.Checkbox, onValueChange = onCheckedChange),
        contentAlignment = Alignment.Center
    ) {
        if (checked) {
            Canvas(Modifier.size(16.dp)) {
                val w = size.width
                val sw = 2.3.dp.toPx()
                sketchLine(Ink, Offset(w * 0.05f, w * 0.55f), Offset(w * 0.38f, w * 0.90f), sw, 2, 0.5.dp.toPx())
                sketchLine(Ink, Offset(w * 0.38f, w * 0.90f), Offset(w * 1.0f, w * 0.05f), sw, 4, 0.5.dp.toPx())
            }
        }
    }
}

/**
 * Slider pensil. [marks] menggambar goresan kecil di jalur (mis. 30/60/100/150).
 * [onValueChangeFinished] dipanggil saat jari diangkat atau saat tap.
 */
@Composable
fun GlowSlider(
    value: Int,
    onValueChange: (Int) -> Unit,
    onValueChangeFinished: () -> Unit,
    min: Int,
    max: Int,
    modifier: Modifier = Modifier,
    marks: List<Int> = emptyList()
) {
    var widthPx by remember { mutableIntStateOf(1) }
    val change by rememberUpdatedState(onValueChange)
    val finished by rememberUpdatedState(onValueChangeFinished)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(44.dp)
            .onSizeChanged { widthPx = it.width.coerceAtLeast(1) }
            .pointerInput(min, max) {
                val pad = 14.dp.toPx()
                fun toValue(x: Float): Int {
                    val usable = (size.width - 2 * pad).coerceAtLeast(1f)
                    return (min + ((x - pad) / usable).coerceIn(0f, 1f) * (max - min)).roundToInt()
                }
                detectTapGestures { offset ->
                    change(toValue(offset.x))
                    finished()
                }
            }
            .pointerInput(min, max) {
                val pad = 14.dp.toPx()
                fun toValue(x: Float): Int {
                    val usable = (size.width - 2 * pad).coerceAtLeast(1f)
                    return (min + ((x - pad) / usable).coerceIn(0f, 1f) * (max - min)).roundToInt()
                }
                detectHorizontalDragGestures(
                    onDragStart = { change(toValue(it.x)) },
                    onDragEnd = { finished() },
                    onDragCancel = { finished() }
                ) { pointerChange, _ ->
                    pointerChange.consume()
                    change(toValue(pointerChange.position.x))
                }
            }
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val pad = 14.dp.toPx()
            val cy = size.height / 2
            val usable = size.width - 2 * pad
            val frac = ((value - min).toFloat() / (max - min)).coerceIn(0f, 1f)
            val tx = pad + usable * frac

            sketchLine(Border, Offset(pad, cy), Offset(size.width - pad, cy), 3.dp.toPx(), 8, 1.dp.toPx())
            sketchLine(BorderInput.copy(alpha = 0.5f), Offset(pad, cy + 1.5.dp.toPx()), Offset(size.width - pad, cy + 1.dp.toPx()), 1.dp.toPx(), 9, 1.dp.toPx())
            marks.forEach { m ->
                val mx = pad + usable * ((m - min).toFloat() / (max - min)).coerceIn(0f, 1f)
                drawLine(Ink.copy(alpha = 0.55f), Offset(mx, cy - 7.dp.toPx()), Offset(mx, cy + 7.dp.toPx()), strokeWidth = 1.3.dp.toPx(), cap = StrokeCap.Round)
            }
            if (tx > pad + 1f) {
                sketchLine(Ink, Offset(pad, cy), Offset(tx, cy), 4.5.dp.toPx(), 6, 0.8.dp.toPx())
            }
            // pegangan: lingkaran kertas dengan dua goresan tinta
            drawCircle(Bg, 11.dp.toPx(), Offset(tx, cy))
            drawCircle(Ink, 11.dp.toPx(), Offset(tx, cy), style = Stroke(2.dp.toPx()))
            drawCircle(Ink.copy(alpha = 0.4f), 11.5.dp.toPx(), Offset(tx + 0.8.dp.toPx(), cy - 0.6.dp.toPx()), style = Stroke(1.dp.toPx()))
            drawCircle(Ink, 2.2.dp.toPx(), Offset(tx, cy))
        }
    }
}

@Composable
fun PrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    loading: Boolean = false
) {
    val active = enabled && !loading
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(52.dp)
            .clip(ButtonShape)
            .background(if (active) Ink.copy(alpha = 0.92f) else Color.Transparent)
            .drawBehind { sketchBox(if (active) Ink else Border, 16.dp.toPx(), seed = 23, width = 1.8.dp.toPx()) }
            .clickable(enabled = active, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(
            if (loading) "…" else text,
            color = if (active) OnAccent else TextSoft,
            fontWeight = FontWeight.SemiBold,
            style = MaterialTheme.typography.titleSmall
        )
    }
}

@Composable
fun SecondaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(48.dp)
            .alpha(if (enabled) 1f else 0.45f)
            .clip(ButtonShape)
            .drawBehind { sketchBox(Ink, 16.dp.toPx(), seed = 27, width = 1.6.dp.toPx()) }
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(text, color = TextPrimary, style = MaterialTheme.typography.labelLarge)
    }
}

/** Tombol pil kecil (Tampilkan / Salin). [tint] menjadi warna garis dan teks. */
@Composable
fun CompactButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tint: Color = Accent,
    enabled: Boolean = true
) {
    Box(
        modifier = modifier
            .alpha(if (enabled) 1f else 0.45f)
            .clip(RoundedCornerShape(12.dp))
            .drawBehind { sketchBox(tint, 12.dp.toPx(), seed = 35, width = 1.4.dp.toPx()) }
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 9.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(text, color = tint, style = MaterialTheme.typography.labelLarge)
    }
}

/** Input teks: label kecil di atas, bingkai gambar tangan yang menebal saat fokus. */
@Composable
fun ElegantTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    placeholder: String = "",
    singleLine: Boolean = true,
    keyboardType: KeyboardType = KeyboardType.Text,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    error: String? = null,
    secret: Boolean = false,
    revealable: Boolean = false
) {
    var shown by remember { mutableStateOf(false) }
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    val line = when {
        error != null -> Danger
        focused -> Ink
        else -> BorderInput
    }
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                label,
                style = MaterialTheme.typography.labelMedium,
                color = TextMuted,
                modifier = Modifier.padding(start = 2.dp)
            )
            if (revealable) {
                Text(
                    if (shown) "Sembunyikan" else "Lihat",
                    style = MaterialTheme.typography.labelMedium,
                    color = TextPrimary,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(role = Role.Button) { shown = !shown }
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                )
            }
        }
        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            placeholder = { Text(placeholder, color = TextSoft) },
            singleLine = singleLine,
            isError = error != null,
            keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
            visualTransformation = if (secret && !shown) PasswordVisualTransformation() else VisualTransformation.None,
            interactionSource = source,
            modifier = Modifier
                .fillMaxWidth()
                .drawBehind { sketchBox(line, 14.dp.toPx(), seed = 41, width = if (focused) 2.dp.toPx() else 1.4.dp.toPx()) },
            enabled = enabled,
            colors = OutlinedTextFieldDefaults.colors(
                focusedTextColor = TextPrimary,
                unfocusedTextColor = TextPrimary,
                disabledTextColor = TextSoft,
                focusedContainerColor = Color(0x40FFFFFF),
                unfocusedContainerColor = Color(0x40FFFFFF),
                disabledContainerColor = Color(0x20FFFFFF),
                cursorColor = Ink,
                focusedBorderColor = Color.Transparent,
                unfocusedBorderColor = Color.Transparent,
                disabledBorderColor = Color.Transparent,
                errorBorderColor = Color.Transparent
            ),
            shape = InputShape,
            textStyle = LocalTextStyle.current.copy(color = TextPrimary, fontSize = 15.sp)
        )
        if (error != null) {
            Text(
                error,
                style = MaterialTheme.typography.labelMedium,
                color = Danger,
                modifier = Modifier.padding(start = 4.dp)
            )
        }
    }
}

@Composable
fun DividerLine() {
    Canvas(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
            .height(4.dp)
    ) {
        sketchLine(Border, Offset(0f, size.height / 2), Offset(size.width, size.height / 2), 1.4.dp.toPx(), 17, 1.dp.toPx())
    }
}

/** Kartu status: lingkaran tinta dengan titik berwarna sesuai kondisi. */
@Composable
fun StatusIndicator(
    tone: Color,
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier
) {
    GlassCard(modifier = modifier) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Box(
                modifier = Modifier
                    .size(46.dp)
                    .drawBehind { sketchBox(Ink, size.height, seed = 51, width = 1.6.dp.toPx()) },
                contentAlignment = Alignment.Center
            ) {
                Box(modifier = Modifier.size(14.dp).background(tone, CircleShape))
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(title, style = MaterialTheme.typography.titleMedium, color = tone)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = TextMuted)
            }
        }
    }
}


// ───────────────────────── Baris & pilihan ─────────────────────────

/** Baris menu besar dengan panah, seperti daftar pengaturan. */
@Composable
fun NavRow(
    title: String,
    subtitle: String,
    badge: String? = null,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .alpha(if (enabled) 1f else 0.5f)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(vertical = 10.dp, horizontal = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(title, style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                if (badge != null) Pill(badge, TextMuted)
            }
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = TextMuted)
        }
        Text("→", fontSize = 20.sp, color = TextMuted, modifier = Modifier.padding(start = 12.dp))
    }
}

/** Kartu pilihan tunggal: bingkai menebal + tanda centang saat terpilih. */
@Composable
fun SelectCard(
    title: String,
    subtitle: String,
    selected: Boolean,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .alpha(if (enabled) 1f else 0.5f)
            .clip(RoundedCornerShape(18.dp))
            .background(if (selected) GlassHigh2 else Glass)
            .drawBehind {
                sketchBox(Ink, 18.dp.toPx(), seed = 61, width = if (selected) 2.2.dp.toPx() else 1.2.dp.toPx())
            }
            .clickable(enabled = enabled, role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = TextPrimary)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = TextMuted)
        }
        if (selected) {
            Box(
                modifier = Modifier.padding(start = 12.dp).size(26.dp).background(Ink, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Canvas(Modifier.size(12.dp)) {
                    val w = size.width
                    val sw = 2.2.dp.toPx()
                    drawLine(Bg, Offset(w * 0.05f, w * 0.55f), Offset(w * 0.4f, w * 0.9f), strokeWidth = sw, cap = StrokeCap.Round)
                    drawLine(Bg, Offset(w * 0.4f, w * 0.9f), Offset(w * 0.98f, w * 0.1f), strokeWidth = sw, cap = StrokeCap.Round)
                }
            }
        }
    }
}

private val GlassHigh2 = Color(0x99FFFFFF)

@Composable
fun RadioDot(selected: Boolean, label: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .clickable(role = Role.RadioButton, onClick = onClick)
            .padding(vertical = 6.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Box(
            modifier = Modifier.size(22.dp).drawBehind { sketchBox(Ink, size.height, seed = 71, width = 1.6.dp.toPx()) },
            contentAlignment = Alignment.Center
        ) {
            if (selected) Box(Modifier.size(10.dp).background(Ink, CircleShape))
        }
        Text(label, style = MaterialTheme.typography.bodyMedium, color = TextPrimary)
    }
}

/** Kolom pilihan dropdown: [options] berisi pasangan (nilai, label). */
@Composable
fun DropdownField(
    label: String,
    value: String,
    options: List<Pair<String, String>>,
    onSelect: (String) -> Unit
) {
    var open by remember { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = TextMuted, modifier = Modifier.padding(start = 2.dp))
        Box {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(InputShape)
                    .background(Color(0x40FFFFFF))
                    .drawBehind { sketchBox(BorderInput, 14.dp.toPx(), seed = 81, width = 1.4.dp.toPx()) }
                    .clickable(role = Role.DropdownList) { open = true }
                    .padding(horizontal = 16.dp, vertical = 16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    options.firstOrNull { it.first == value }?.second ?: value,
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextPrimary,
                    modifier = Modifier.weight(1f)
                )
                Text("▾", color = TextMuted)
            }
            DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                options.forEach { (v, l) ->
                    DropdownMenuItem(text = { Text(l) }, onClick = { onSelect(v); open = false })
                }
            }
        }
    }
}
