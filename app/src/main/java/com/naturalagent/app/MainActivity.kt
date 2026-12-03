package com.naturalagent.app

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
import com.naturalagent.app.core.AgentState
import com.naturalagent.app.service.AgentAccessibilityService
import com.naturalagent.app.ui.AppCard
import com.naturalagent.app.ui.DividerLine
import com.naturalagent.app.ui.EmojiBadge
import com.naturalagent.app.ui.PrimaryButton
import com.naturalagent.app.ui.ScreenScaffold
import com.naturalagent.app.ui.SecondaryButton
import com.naturalagent.app.ui.SectionLabel
import com.naturalagent.app.ui.StatusIndicator
import com.naturalagent.app.ui.theme.AgentkuTheme
import com.naturalagent.app.ui.theme.Danger
import com.naturalagent.app.ui.theme.Success
import com.naturalagent.app.ui.theme.TextMuted
import com.naturalagent.app.ui.theme.TextSoft
import com.naturalagent.app.ui.theme.Warning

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

    ScreenScaffold(
        title = "NaturalAgent",
        subtitle = "Kontrol perangkat natural, tugas terjadwal, dan auto-balas",
        content = {
            StatusIndicator(
                tone = if (enabled && connected) Success else if (enabled) Warning else Danger,
                title = if (enabled && connected) "Aktif" else if (enabled) "Menunggu layanan" else "Belum aktif",
                subtitle = if (enabled && connected) "Siap menerima perintah AI" else if (enabled) "Aktif di sistem, belum terhubung" else "Aktifkan aksesibilitas untuk mulai"
            )

            if (!enabled && Build.VERSION.SDK_INT >= 33) {
                AppCard {
                    Text(
                        "Buka Info aplikasi → menu ⋮ → \"Izinkan pengaturan terbatas\", lalu aktifkan kembali.",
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
                PrimaryButton("Aktifkan aksesibilitas", onClick = {
                    context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                })
            }

            SectionLabel("Fitur")
            FeatureCard("💬", "Obrolan Agen", "Beri perintah lewat teks atau suara, agen mengoperasikan ponselmu") {
                context.startActivity(Intent(context, ChatActivity::class.java))
            }
            FeatureCard("🌿", "Tugas Terjadwal", "Kirim pesan, posting, atau alur kustom sesuai jam") {
                context.startActivity(Intent(context, AutomationActivity::class.java))
            }
            DividerLine()
            FeatureCard("🤖", "Auto-balas", "Balas pesan masuk otomatis dengan aturan") {
                context.startActivity(Intent(context, AutoReplyActivity::class.java))
            }
            DividerLine()
            FeatureCard("⚙️", "Pengaturan", "Mode AI, penampilan, agen, memori, modul, suara, server MCP, log") {
                context.startActivity(Intent(context, SettingsActivity::class.java))
            }

            SectionLabel("Uji Coba")
            AppCard {
                SecondaryButton(
                    "Baca layar (3 detik)",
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
    )
}

@Composable
private fun FeatureCard(emoji: String, title: String, subtitle: String, onClick: () -> Unit) {
    AppCard(onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            EmojiBadge(emoji)
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = TextSoft)
            }
            Text("›", color = TextMuted, fontSize = 28.sp)
        }
    }
}
