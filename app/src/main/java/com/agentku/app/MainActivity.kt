package com.agentku.app

import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.agentku.app.core.AgentState
import com.agentku.app.service.AgentAccessibilityService
import com.agentku.app.ui.AppCard
import com.agentku.app.ui.EmojiBadge
import com.agentku.app.ui.PrimaryButton
import com.agentku.app.ui.ScreenScaffold
import com.agentku.app.ui.SecondaryButton
import com.agentku.app.ui.SectionLabel
import com.agentku.app.ui.theme.AgentkuTheme
import com.agentku.app.ui.theme.Danger
import com.agentku.app.ui.theme.Success
import com.agentku.app.ui.theme.TextMuted
import com.agentku.app.ui.theme.Warning

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            AgentkuTheme {
                HomeScreen()
            }
        }
    }
}

@Composable
fun HomeScreen() {
    val context = LocalContext.current
    var enabled by remember {
        mutableStateOf(AgentAccessibilityService.isEnabledByUser(context))
    }
    val connected by AgentState.serviceConnected.collectAsStateWithLifecycle()
    val snapshot by AgentState.lastSnapshot.collectAsStateWithLifecycle()
    val log by AgentState.log.collectAsStateWithLifecycle()

    // Segarkan status saat kembali dari layar pengaturan
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                enabled = AgentAccessibilityService.isEnabledByUser(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    ScreenScaffold("agentku", "Kontrol perangkat, tugas terjadwal, dan auto-balas") {
        StatusCard(enabled = enabled, connected = connected)

        if (!enabled && Build.VERSION.SDK_INT >= 33) {
            AppCard {
                Text(
                    "Sakelar terkunci? Buka Info aplikasi → menu ⋮ → \"Izinkan pengaturan terbatas\", " +
                        "lalu aktifkan kembali.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextMuted
                )
            }
        }

        if (enabled) {
            SecondaryButton("Buka pengaturan aksesibilitas", onClick = {
                context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
            })
        } else {
            PrimaryButton("Aktifkan layanan aksesibilitas", onClick = {
                context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
            })
        }

        SectionLabel("Fitur")
        FeatureCard("🗓️", "Tugas terjadwal", "Kirim pesan ke tujuan, posting, atau alur kustom sesuai jam") {
            context.startActivity(Intent(context, AutomationActivity::class.java))
        }
        FeatureCard("🤖", "Auto-balas", "Balas pesan masuk otomatis tanpa AI, dengan aturan") {
            context.startActivity(Intent(context, AutoReplyActivity::class.java))
        }
        FeatureCard("🔌", "Server MCP & baca layar", "Kontrol dari klien MCP lewat 22 tool") {
            context.startActivity(Intent(context, SettingsActivity::class.java))
        }

        SectionLabel("Uji coba")
        AppCard {
            SecondaryButton(
                "Baca layar (3 detik lagi)",
                enabled = connected,
                onClick = {
                    AgentState.addLog("membaca layar dalam 3 detik — pindah ke aplikasi lain")
                    Handler(Looper.getMainLooper()).postDelayed({
                        AgentAccessibilityService.instance?.readScreen()
                            ?: AgentState.addLog("layanan belum aktif")
                    }, 3000)
                }
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SecondaryButton(
                    "Home",
                    enabled = connected,
                    modifier = Modifier.weight(1f),
                    onClick = {
                        AgentAccessibilityService.instance?.pressKey(AgentAccessibilityService.KEY_HOME)
                    }
                )
                SecondaryButton(
                    "Back",
                    enabled = connected,
                    modifier = Modifier.weight(1f),
                    onClick = {
                        AgentAccessibilityService.instance?.pressKey(AgentAccessibilityService.KEY_BACK)
                    }
                )
            }
            snapshot?.let { snap ->
                Text(snap.summary, style = MaterialTheme.typography.bodySmall, color = TextMuted)
                Text(
                    snap.tree,
                    style = MaterialTheme.typography.bodySmall,
                    fontFamily = FontFamily.Monospace,
                    maxLines = 12
                )
            }
        }

        SectionLabel("Catatan")
        AppCard {
            if (log.isEmpty()) {
                Text("Belum ada aktivitas.", style = MaterialTheme.typography.bodySmall, color = TextMuted)
            }
            log.takeLast(6).forEach { line ->
                Text(line, style = MaterialTheme.typography.bodySmall, color = TextMuted)
            }
        }
    }
}

@Composable
private fun StatusCard(enabled: Boolean, connected: Boolean) {
    val (tone, title, subtitle) = when {
        enabled && connected -> Triple(Success, "Aktif", "Layanan tersambung dan siap menerima perintah")
        enabled && !connected -> Triple(Warning, "Menunggu layanan", "Aktif di sistem, layanan sedang tidak terhubung")
        else -> Triple(Danger, "Belum aktif", "Aktifkan layanan aksesibilitas untuk mulai")
    }
    AppCard {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(CircleShape)
                    .background(tone.copy(alpha = 0.15f))
                    .border(1.dp, tone.copy(alpha = 0.30f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Box(modifier = Modifier.size(12.dp).background(tone, CircleShape))
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium, color = tone)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = TextMuted)
            }
        }
    }
}

@Composable
private fun FeatureCard(emoji: String, title: String, subtitle: String, onClick: () -> Unit) {
    AppCard(onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            EmojiBadge(emoji)
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = TextMuted)
            }
            Text("›", color = TextMuted, fontSize = 28.sp)
        }
    }
}
