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
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.naturalagent.app.core.AgentState
import com.naturalagent.app.service.AgentAccessibilityService
import com.naturalagent.app.ui.DividerLine
import com.naturalagent.app.ui.PrimaryButton
import com.naturalagent.app.ui.ScreenScaffold
import com.naturalagent.app.ui.SecondaryButton
import com.naturalagent.app.ui.SectionLabel
import com.naturalagent.app.ui.NavRow
import com.naturalagent.app.ui.theme.AgentkuTheme
import com.naturalagent.app.ui.theme.Danger
import com.naturalagent.app.ui.theme.Success
import com.naturalagent.app.ui.theme.TextMuted
import com.naturalagent.app.ui.theme.Warning

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            AgentkuTheme { HomeScreen() }
        }
    }
}

@Composable
fun HomeScreen() {
    val context = LocalContext.current
    var enabled by remember { mutableStateOf(AgentAccessibilityService.isEnabledByUser(context)) }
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

    val active = enabled && connected
    val statusColor = if (active) Success else if (enabled) Warning else Danger
    val statusTitle = if (active) "Layanan aktif" else if (enabled) "Menunggu layanan" else "Layanan belum aktif"
    val statusBody = if (active) "Siap menerima perintah" else if (enabled) "Kembali dari pengaturan untuk menyambungkan" else "Aktifkan aksesibilitas untuk mengendalikan perangkat"

    ScreenScaffold(
        title = "NaturalAgent",
        subtitle = "Asisten perangkat, otomasi, dan auto-balas"
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(Modifier.size(10.dp).background(statusColor, CircleShape))
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(statusTitle, style = MaterialTheme.typography.titleMedium, color = statusColor)
                Text(statusBody, style = MaterialTheme.typography.bodySmall, color = TextMuted)
            }
        }

        if (!enabled && Build.VERSION.SDK_INT >= 33) {
            Text(
                "Jika akses diblokir: Info aplikasi → menu ⋮ → Izinkan pengaturan terbatas.",
                style = MaterialTheme.typography.bodySmall,
                color = TextMuted
            )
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

        SectionLabel("Menu")
        NavRow("Obrolan Agen", "Beri perintah lewat teks atau suara; agen membaca layar") {
            context.startActivity(Intent(context, ChatActivity::class.java))
        }
        DividerLine()
        NavRow("Tugas", "Buat, jadwalkan, dan jalankan alur pada aplikasi lain") {
            context.startActivity(Intent(context, AutomationActivity::class.java))
        }
        DividerLine()
        NavRow("Auto-balas", "Balas notifikasi masuk menggunakan aturan yang Anda atur") {
            context.startActivity(Intent(context, AutoReplyActivity::class.java))
        }
        DividerLine()
        NavRow("Pengaturan", "AI, kemampuan, tampilan, suara, dan server MCP") {
            context.startActivity(Intent(context, SettingsActivity::class.java))
        }

        SectionLabel("Uji perangkat")
        SecondaryButton(
            "Baca layar dalam 3 detik",
            enabled = connected,
            onClick = {
                AgentState.addLog("membaca layar dalam 3 detik — pindah ke aplikasi lain")
                Handler(Looper.getMainLooper()).postDelayed({
                    AgentAccessibilityService.instance?.readScreen()
                        ?: AgentState.addLog("layanan belum aktif")
                }, 3000)
            }
        )
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TextButton(
                enabled = connected,
                modifier = Modifier.weight(1f),
                onClick = { AgentAccessibilityService.instance?.pressKey(AgentAccessibilityService.KEY_HOME) }
            ) { Text("Beranda sistem") }
            TextButton(
                enabled = connected,
                modifier = Modifier.weight(1f),
                onClick = { AgentAccessibilityService.instance?.pressKey(AgentAccessibilityService.KEY_BACK) }
            ) { Text("Kembali") }
        }
        snapshot?.let { snap ->
            Text(snap.summary, style = MaterialTheme.typography.bodySmall, color = TextMuted)
            Text(
                snap.tree,
                style = MaterialTheme.typography.bodySmall,
                fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
                maxLines = 10
            )
        }

        SectionLabel("Aktivitas terbaru")
        if (log.isEmpty()) {
            Text("Belum ada aktivitas.", style = MaterialTheme.typography.bodySmall, color = TextMuted)
        } else {
            log.takeLast(5).forEachIndexed { index, line ->
                Text(line, style = MaterialTheme.typography.bodySmall, color = TextMuted)
                if (index < log.takeLast(5).lastIndex) DividerLine()
            }
        }
    }
}
