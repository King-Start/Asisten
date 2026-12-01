package com.naturalagent.app.ui

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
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
import com.naturalagent.app.ui.theme.Accent2
import com.naturalagent.app.ui.theme.Bg
import com.naturalagent.app.ui.theme.Border
import com.naturalagent.app.ui.theme.BorderInput
import com.naturalagent.app.ui.theme.Danger
import com.naturalagent.app.ui.theme.Glass
import com.naturalagent.app.ui.theme.GlassBorderBottom
import com.naturalagent.app.ui.theme.GlassBorderTop
import com.naturalagent.app.ui.theme.GlassHigh
import com.naturalagent.app.ui.theme.OnAccent
import com.naturalagent.app.ui.theme.Teal
import com.naturalagent.app.ui.theme.TextMuted
import com.naturalagent.app.ui.theme.TextPrimary
import com.naturalagent.app.ui.theme.TextSoft
import kotlin.math.roundToInt
import kotlin.math.sqrt

private val CardShape = RoundedCornerShape(22.dp)
private val ButtonShape = RoundedCornerShape(16.dp)
private val InputShape = RoundedCornerShape(14.dp)

private val GlassFill = Brush.verticalGradient(listOf(GlassHigh, Glass))
private val GlassStroke = Brush.verticalGradient(listOf(GlassBorderTop, GlassBorderBottom))

// ───────────────────────── Kerangka layar ─────────────────────────

/** Latar navy dengan pendar cyan (kiri atas) dan ungu (kanan bawah) yang halus. */
@Composable
fun ScreenScaffold(
    title: String,
    subtitle: String? = null,
    onBack: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Bg)
            .drawBehind {
                val r = size.width * 0.95f
                drawCircle(
                    brush = Brush.radialGradient(
                        listOf(Accent.copy(alpha = 0.16f), Color.Transparent),
                        center = Offset(size.width * 0.05f, size.height * 0.02f),
                        radius = r
                    ),
                    radius = r,
                    center = Offset(size.width * 0.05f, size.height * 0.02f)
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        listOf(Accent2.copy(alpha = 0.14f), Color.Transparent),
                        center = Offset(size.width * 0.98f, size.height * 0.92f),
                        radius = r
                    ),
                    radius = r,
                    center = Offset(size.width * 0.98f, size.height * 0.92f)
                )
            }
    ) {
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
                if (subtitle != null) {
                    Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = TextMuted)
                }
            }
            content()
        }
    }
}

// ───────────────────────── Kartu kaca ─────────────────────────

@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    glow: Color? = null,
    padding: Dp = 18.dp,
    content: @Composable ColumnScope.() -> Unit
) {
    var m = modifier.fillMaxWidth()
    if (glow != null) {
        m = m.shadow(16.dp, CardShape, ambientColor = glow.copy(alpha = 0.6f), spotColor = glow)
    }
    m = m
        .clip(CardShape)
        .background(GlassFill)
        .border(1.dp, GlassStroke, CardShape)
    if (onClick != null) m = m.clickable(role = Role.Button, onClick = onClick)
    Column(
        modifier = m.padding(padding),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        content = content
    )
}

/** Nama lama dipertahankan agar layar lain tidak berubah. */
@Composable
fun AppCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) = GlassCard(modifier = modifier, onClick = onClick, content = content)

/** Kartu bertema AI: tepi gradien cyan→ungu dengan grafik jaringan saraf tipis di latar. */
@Composable
fun AiCard(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .shadow(18.dp, CardShape, ambientColor = Accent2.copy(alpha = 0.5f), spotColor = Accent)
            .clip(CardShape)
            .background(
                Brush.linearGradient(
                    listOf(Accent.copy(alpha = 0.14f), Accent2.copy(alpha = 0.14f), Glass)
                )
            )
            .border(
                1.dp,
                Brush.linearGradient(listOf(Accent.copy(alpha = 0.75f), Accent2.copy(alpha = 0.75f))),
                CardShape
            )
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

/** Jaringan simpul & garis tipis; sengaja redup supaya teks di atasnya tetap terbaca. */
@Composable
fun NeuralGraphic(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val pts = NeuralPoints.map { Offset(it.first * size.width, it.second * size.height) }
        val maxD = size.width * 0.34f
        for (i in pts.indices) for (j in i + 1 until pts.size) {
            val dx = pts[i].x - pts[j].x
            val dy = pts[i].y - pts[j].y
            val d = sqrt(dx * dx + dy * dy)
            if (d < maxD) {
                drawLine(
                    brush = Brush.linearGradient(
                        listOf(Accent.copy(alpha = 0.22f), Accent2.copy(alpha = 0.22f)),
                        start = pts[i], end = pts[j]
                    ),
                    start = pts[i], end = pts[j], strokeWidth = 1.dp.toPx()
                )
            }
        }
        pts.forEachIndexed { i, p ->
            val c = if (i % 2 == 0) Accent else Accent2
            drawCircle(c.copy(alpha = 0.12f), radius = 7.dp.toPx(), center = p)
            drawCircle(c.copy(alpha = 0.65f), radius = 2.2.dp.toPx(), center = p)
        }
    }
}

@Composable
fun SectionLabel(text: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.padding(top = 8.dp, start = 2.dp)
    ) {
        Box(
            modifier = Modifier
                .size(6.dp)
                .shadow(6.dp, CircleShape, ambientColor = Accent, spotColor = Accent)
                .background(Accent, CircleShape)
        )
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
            .clip(RoundedCornerShape(14.dp))
            .background(Brush.linearGradient(listOf(tint.copy(alpha = 0.20f), tint.copy(alpha = 0.06f))))
            .border(1.dp, tint.copy(alpha = 0.32f), RoundedCornerShape(14.dp)),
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
        modifier = Modifier
            .size(22.dp)
            .rotate(angle)
    )
}

/** Matahari sederhana untuk "Pengaturan Layar". */
@Composable
fun BrightnessGlyph(tint: Color, size: Dp = 22.dp) {
    Canvas(Modifier.size(size)) {
        val c = Offset(this.size.width / 2, this.size.height / 2)
        val r = this.size.width * 0.20f
        val sw = 1.8.dp.toPx()
        drawCircle(tint, radius = r, center = c, style = androidx.compose.ui.graphics.drawscope.Stroke(sw))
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
        drawCircle(
            tint, radius = w * 0.42f, center = Offset(w / 2, w / 2),
            style = androidx.compose.ui.graphics.drawscope.Stroke(sw)
        )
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
            .clip(RoundedCornerShape(50))
            .background(color.copy(alpha = 0.12f))
            .border(1.dp, color.copy(alpha = 0.28f), RoundedCornerShape(50))
            .padding(horizontal = 12.dp, vertical = 5.dp)
    )
}

// ───────────────────────── Kontrol ─────────────────────────

private val SwitchOff = Color(0xFF1A2340)
private val SwitchOn = Color(0xFF0E9F90)

/** Saklar dengan pendar teal saat menyala. Tanda tangan sama dengan Switch Material. */
@Composable
fun GlowSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    val p by animateFloatAsState(if (checked) 1f else 0f, tween(180), label = "switch")
    val glow = checked && enabled
    Box(
        modifier = modifier
            .alpha(if (enabled) 1f else 0.45f)
            .size(width = 50.dp, height = 28.dp)
            .then(
                if (glow) Modifier.shadow(10.dp, CircleShape, ambientColor = Teal, spotColor = Teal)
                else Modifier
            )
            .clip(CircleShape)
            .background(lerp(SwitchOff, SwitchOn, p))
            .border(1.dp, lerp(BorderInput, Teal, p), CircleShape)
            .toggleable(value = checked, enabled = enabled, role = Role.Switch, onValueChange = onCheckedChange)
    ) {
        Box(
            modifier = Modifier
                .align(Alignment.CenterStart)
                .offset { IntOffset(((4f + 22f * p).dp.roundToPx()), 0) }
                .size(20.dp)
                .background(lerp(TextSoft, Color.White, p), CircleShape)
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
    val shape = RoundedCornerShape(7.dp)
    Box(
        modifier = modifier
            .alpha(if (enabled) 1f else 0.45f)
            .size(22.dp)
            .clip(shape)
            .background(if (checked) Teal.copy(alpha = 0.18f) else Color.Transparent)
            .border(1.5.dp, if (checked) Teal else BorderInput, shape)
            .toggleable(value = checked, enabled = enabled, role = Role.Checkbox, onValueChange = onCheckedChange),
        contentAlignment = Alignment.Center
    ) {
        if (checked) {
            Canvas(Modifier.size(12.dp)) {
                val w = size.width
                val sw = 2.2.dp.toPx()
                drawLine(Teal, Offset(w * 0.08f, w * 0.55f), Offset(w * 0.38f, w * 0.86f), strokeWidth = sw, cap = StrokeCap.Round)
                drawLine(Teal, Offset(w * 0.38f, w * 0.86f), Offset(w * 0.95f, w * 0.14f), strokeWidth = sw, cap = StrokeCap.Round)
            }
        }
    }
}

/**
 * Slider berpendar. [marks] menggambar titik kecil di jalur (mis. 30/60/100/150).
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
            val track = 6.dp.toPx()

            drawLine(Border, Offset(pad, cy), Offset(size.width - pad, cy), strokeWidth = track, cap = StrokeCap.Round)
            marks.forEach { m ->
                val mx = pad + usable * ((m - min).toFloat() / (max - min)).coerceIn(0f, 1f)
                drawCircle(if (mx <= tx) Color.White.copy(alpha = 0.55f) else BorderInput, 2.dp.toPx(), Offset(mx, cy))
            }
            val end = tx.coerceAtLeast(pad + 1f)
            val grad = Brush.horizontalGradient(listOf(Accent, Accent2), startX = pad, endX = end)
            drawLine(grad, Offset(pad, cy), Offset(tx, cy), strokeWidth = track * 2.6f, cap = StrokeCap.Round, alpha = 0.18f)
            drawLine(grad, Offset(pad, cy), Offset(tx, cy), strokeWidth = track, cap = StrokeCap.Round)

            drawCircle(Accent.copy(alpha = 0.18f), 20.dp.toPx(), Offset(tx, cy))
            drawCircle(Accent.copy(alpha = 0.32f), 14.dp.toPx(), Offset(tx, cy))
            drawCircle(Color.White, 9.dp.toPx(), Offset(tx, cy))
            drawCircle(Accent, 4.5.dp.toPx(), Offset(tx, cy))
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
            .then(
                if (active) Modifier.shadow(12.dp, ButtonShape, ambientColor = Accent, spotColor = Accent2)
                else Modifier
            )
            .clip(ButtonShape)
            .background(
                if (active) Brush.horizontalGradient(listOf(Accent, Accent2))
                else Brush.horizontalGradient(listOf(GlassHigh, GlassHigh))
            )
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
            .background(GlassFill)
            .border(1.dp, GlassStroke, ButtonShape)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(text, color = TextPrimary, style = MaterialTheme.typography.labelLarge)
    }
}

/** Tombol pil kecil (Tampilkan / Salin). */
@Composable
fun CompactButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tint: Color = Accent,
    enabled: Boolean = true
) {
    val shape = RoundedCornerShape(12.dp)
    Box(
        modifier = modifier
            .alpha(if (enabled) 1f else 0.45f)
            .clip(shape)
            .background(tint.copy(alpha = 0.10f))
            .border(1.dp, tint.copy(alpha = 0.35f), shape)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 9.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(text, color = tint, style = MaterialTheme.typography.labelLarge)
    }
}

/** Input teks kaca: label kecil di atas, border menyala cyan saat fokus. */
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
    secret: Boolean = false
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(
            label,
            style = MaterialTheme.typography.labelMedium,
            color = TextMuted,
            modifier = Modifier.padding(start = 2.dp)
        )
        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            placeholder = { Text(placeholder, color = TextSoft) },
            singleLine = singleLine,
            isError = error != null,
            keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
            visualTransformation = if (secret) PasswordVisualTransformation() else VisualTransformation.None,
            modifier = Modifier.fillMaxWidth(),
            enabled = enabled,
            colors = OutlinedTextFieldDefaults.colors(
                focusedTextColor = TextPrimary,
                unfocusedTextColor = TextPrimary,
                disabledTextColor = TextSoft,
                focusedContainerColor = Glass,
                unfocusedContainerColor = Glass,
                disabledContainerColor = Glass,
                cursorColor = Accent,
                focusedBorderColor = Accent,
                unfocusedBorderColor = BorderInput,
                disabledBorderColor = Border,
                errorBorderColor = Danger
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
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
            .height(1.dp)
            .background(Brush.horizontalGradient(listOf(Color.Transparent, Border, Color.Transparent)))
    )
}

/** Kartu status dengan titik berdenyut saat aktif. */
@Composable
fun StatusIndicator(
    tone: Color,
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier
) {
    val pulse = rememberInfiniteTransition(label = "pulse")
    val ring by pulse.animateFloat(
        initialValue = 0.15f, targetValue = 0.45f,
        animationSpec = infiniteRepeatable(tween(1400), RepeatMode.Reverse),
        label = "ring"
    )
    GlassCard(modifier = modifier, glow = tone.copy(alpha = 0.5f)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Box(
                modifier = Modifier
                    .size(46.dp)
                    .clip(CircleShape)
                    .background(tone.copy(alpha = ring * 0.5f))
                    .border(1.dp, tone.copy(alpha = 0.40f), CircleShape),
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
