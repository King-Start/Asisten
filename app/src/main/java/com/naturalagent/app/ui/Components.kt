package com.naturalagent.app.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.LinearGradient
import androidx.compose.ui.graphics.drawscope.drawRoundRect
import androidx.compose.ui.graphics.drawscope.withTranslate
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.naturalagent.app.ui.theme.Accent
import com.naturalagent.app.ui.theme.Accent2
import com.naturalagent.app.ui.theme.AccentSoft
import com.naturalagent.app.ui.theme.Bg
import com.naturalagent.app.ui.theme.Border
import com.naturalagent.app.ui.theme.BorderInput
import com.naturalagent.app.ui.theme.Glass
import com.naturalagent.app.ui.theme.OnAccent
import com.naturalagent.app.ui.theme.Surface
import com.naturalagent.app.ui.theme.SurfaceHigh
import com.naturalagent.app.ui.theme.TextMuted
import com.naturalagent.app.ui.theme.TextPrimary
import com.naturalagent.app.ui.theme.TextSoft
import com.naturalagent.app.ui.theme.Surface as CardColor

private val CardShape = RoundedCornerShape(24.dp)
private val ButtonShape = RoundedCornerShape(18.dp)
private val InputShape = RoundedCornerShape(14.dp)

/** Kerangka layar: latar natural, glow lembut di atas, judul besar. */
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
    ) {
        // Glow aksen lembut di pojok kanan atas.
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(200.dp)
                .align(Alignment.TopCenter)
                .background(
                    Brush.verticalGradient(
                        colors = listOf(Accent.copy(alpha = 0.08f), Color.Transparent)
                    )
                )
        )
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            if (onBack != null) {
                TextButton(onClick = onBack, contentPadding = PaddingValues(0.dp)) {
                    Text("← Kembali", color = TextMuted, fontSize = 14.sp)
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .width(4.dp)
                        .height(28.dp)
                        .clip(RoundedCornerShape(50))
                        .background(Brush.linearGradient(listOf(Accent, Accent2)))
                )
                Column(modifier = Modifier.padding(start = 12.dp)) {
                    Text(title, fontSize = 32.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
                    if (subtitle != null) {
                        Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = TextSoft)
                    }
                }
            }
            content()
        }
    }
}

/** Kartu elegan dengan gradien halus, bayang lembut, dan border halus. */
@Composable
fun AppCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val base = modifier
        .fillMaxWidth()
        .clip(CardShape)
        .background(
            Brush.verticalGradient(listOf(SurfaceHigh, Surface))
        )
        .border(1.dp, Border.copy(alpha = 0.5f), CardShape)
        .drawWithContent {
            // Bayang dalam (inner shadow) untuk efek kedalaman halus.
            withTranslate(left = 0f, top = 2f) {
                drawRoundRect(
                    color = Color.Black.copy(alpha = 0.15f),
                    cornerRadius = CardShape.cornerRadius(topLeft = true, topRight = true, bottomLeft = true, bottomRight = true),
                    size = size
                )
            }
            drawContent()
        }
    val clickable = if (onClick != null) {
        base.clickable(role = Role.Button, onClick = onClick)
    } else base
    Column(
        modifier = clickable.padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        content = content
    )
}

@Composable
fun SectionLabel(text: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.padding(top = 10.dp)
    ) {
        Box(
            modifier = Modifier
                .width(3.dp)
                .height(16.dp)
                .clip(RoundedCornerShape(50))
                .background(Accent)
        )
        Text(
            text.uppercase(),
            style = MaterialTheme.typography.labelSmall,
            color = TextSoft,
            modifier = Modifier.padding(start = 10.dp)
        )
    }
}

/** Lingkaran berisi emoji sebagai ikon, dengan latar halus. */
@Composable
fun EmojiBadge(emoji: String, tint: Color = Accent) {
    Box(
        modifier = Modifier
            .size(52.dp)
            .clip(CircleShape)
            .background(Brush.linearGradient(listOf(tint.copy(alpha = 0.18f), tint.copy(alpha = 0.06f))))
            .border(1.dp, tint.copy(alpha = 0.30f), CircleShape),
        contentAlignment = Alignment.Center
    ) {
        Text(emoji, fontSize = 24.sp)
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

@Composable
fun PrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    loading: Boolean = false
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(56.dp)
            .clip(ButtonShape)
            .background(
                if (enabled && !loading) {
                    Brush.horizontalGradient(listOf(Accent, Accent2))
                } else {
                    Brush.horizontalGradient(listOf(SurfaceHigh, SurfaceHigh))
                }
            )
            .clickable(enabled = enabled && !loading, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        if (loading) {
            Text("…", color = OnAccent, fontSize = 20.sp)
        } else {
            Text(
                text,
                color = if (enabled && !loading) OnAccent else TextSoft,
                fontWeight = FontWeight.SemiBold,
                style = MaterialTheme.typography.titleMedium
            )
        }
    }
}

@Composable
fun SecondaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        shape = ButtonShape,
        border = BorderStroke(1.dp, if (enabled) BorderInput else Border),
        colors = androidx.compose.material3.ButtonDefaults.outlinedButtonColors(
            contentColor = if (enabled) TextPrimary else TextSoft
        ),
        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 14.dp),
        modifier = modifier
            .fillMaxWidth()
            .height(52.dp)
    ) { Text(text) }
}

/** Input teks elegan dengan border halus dan label di atas. */
@Composable
fun ElegantTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    placeholder: String = "",
    singleLine: Boolean = true,
    keyboardType: androidx.compose.ui.text.input.KeyboardType = androidx.compose.ui.text.input.KeyboardType.Text,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    error: String? = null
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(
            label,
            style = MaterialTheme.typography.labelSmall,
            color = TextSoft,
            modifier = Modifier.padding(start = 2.dp)
        )
        androidx.compose.material3.OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            label = { Text(placeholder, color = TextMuted) },
            singleLine = singleLine,
            keyboardOptions = androidx.compose.ui.text.input.KeyboardOptions(keyboardType = keyboardType),
            modifier = modifier.fillMaxWidth(),
            enabled = enabled,
            colors = androidx.compose.material3.TextFieldDefaults.outlinedTextFieldColors(
                focusedContainerColor = Surface,
                unfocusedContainerColor = Surface,
                focusedBorderColor = Accent,
                unfocusedBorderColor = if (error != null) Danger else BorderInput,
                disabledContainerColor = SurfaceHigh.copy(alpha = 0.6f),
                disabledBorderColor = Border.copy(alpha = 0.3f)
            ),
            shape = InputShape,
            textStyle = androidx.compose.material3.LocalTextStyle.current.copy(
                color = TextPrimary,
                fontSize = 15.sp
            ),
            leadingIcon = if (error != null) {
                androidx.compose.material3.Icon(
                    imageVector = androidx.compose.material3.Icons.Default.Error,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                    tint = Danger
                )
            } else null
        )
        if (error != null) {
            Text(
                error,
                style = MaterialTheme.typography.labelSmall,
                color = Danger,
                modifier = Modifier.padding(start = 4.dp, top = 2.dp)
            )
        }
    }
}

@Composable
fun DividerLine() {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(1.dp)
            .background(Border.copy(alpha = 0.4f))
            .padding(vertical = 8.dp)
    )
}

/** Kartu status dengan indikator lingkaran. */
@Composable
fun StatusIndicator(
    tone: Color,
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier
) {
    AppCard(modifier = modifier) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(tone.copy(alpha = 0.14f))
                    .border(1.dp, tone.copy(alpha = 0.35f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Box(modifier = Modifier.size(13.dp).background(tone, CircleShape))
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(title, style = MaterialTheme.typography.titleMedium, color = tone)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = TextMuted)
            }
        }
    }
}
