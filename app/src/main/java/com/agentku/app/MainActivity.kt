package com.agentku.app

import android.content.Intent
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.agentku.app.core.AgentState
import com.agentku.app.service.AgentAccessibilityService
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

@OptIn(ExperimentalMaterial3Api::class)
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

    Scaffold(
        topBar = { TopAppBar(title = { Text("agentku") }) }
    ) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            StatusCard(enabled = enabled, connected = connected)

            if (!enabled && Build.VERSION.SDK_INT >= 33) {
                HintBanner(
                    "Sakelar terkunci? Buka Info aplikasi → menu ⋮ → " +
                        "\"Izinkan pengaturan terbatas\", lalu aktifkan kembali."
                )
            }

            Button(
                onClick = {
                    context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp)
            ) {
                Text(if (enabled) "Buka pengaturan aksesibilitas" else "Aktifkan layanan aksesibilitas")
            }

            Button(
                onClick = { context.startActivity(Intent(context, AutomationActivity::class.java)) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
            ) { Text("Otomasi & jadwal") }

            OutlinedButton(
                onClick = { context.startActivity(Intent(context, SettingsActivity::class.java)) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
            ) { Text("Pengaturan: server MCP & baca layar") }

            SectionHeader("Uji coba")

            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            AgentState.addLog("membaca layar dalam 3 detik — pindah ke aplikasi lain")
                            Handler(Looper.getMainLooper()).postDelayed({
                                AgentAccessibilityService.instance?.readScreen()
                                    ?: AgentState.addLog("layanan belum aktif")
                            }, 3000)
                        },
                        modifier = Modifier.fillMaxWidth(),
                        enabled = connected
                    ) { Text("Baca layar sekarang") }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = {
                                AgentAccessibilityService.instance?.pressKey(
                                    AgentAccessibilityService.KEY_HOME
                                )
                            },
                            modifier = Modifier.weight(1f),
                            enabled = connected
                        ) { Text("Home") }
                        OutlinedButton(
                            onClick = {
                                AgentAccessibilityService.instance?.pressKey(
                                    AgentAccessibilityService.KEY_BACK
                                )
                            },
                            modifier = Modifier.weight(1f),
                            enabled = connected
                        ) { Text("Back") }
                    }

                    snapshot?.let { snap ->
                        Card(
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.background
                            )
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text(
                                    snap.summary,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextMuted
                                )
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    snap.tree,
                                    style = MaterialTheme.typography.bodySmall,
                                    fontFamily = FontFamily.Monospace,
                                    maxLines = 12
                                )
                            }
                        }
                    }
                }
            }

            SectionHeader("Catatan")

            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Column(modifier = Modifier.padding(12.dp)) {
                    log.takeLast(5).forEach { line ->
                        Text(
                            line,
                            style = MaterialTheme.typography.bodySmall,
                            color = TextMuted
                        )
                    }
                }
            }

            InfoCard()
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
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Spacer(
                modifier = Modifier
                    .size(12.dp)
                    .background(tone, CircleShape)
            )
            Column {
                Text(title, style = MaterialTheme.typography.titleMedium)
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = TextMuted
                )
            }
        }
    }
}

@Composable
private fun HintBanner(text: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, MaterialTheme.colorScheme.outline, MaterialTheme.shapes.medium)
            .background(MaterialTheme.colorScheme.surface, MaterialTheme.shapes.medium)
            .padding(12.dp)
    ) {
        Text(
            text,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun SectionHeader(title: String) {
    Text(
        title,
        style = MaterialTheme.typography.labelSmall,
        color = TextMuted,
        modifier = Modifier.padding(top = 12.dp)
    )
}

@Composable
private fun InfoCard() {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text("Tentang aplikasi ini", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(4.dp))
            Text(
                "Membaca layar dan menjalankan tindakan perangkat atas perintah " +
                    "agen. Data layar diproses langsung dan tidak disimpan.",
                style = MaterialTheme.typography.bodySmall,
                color = TextMuted
            )
        }
    }
}
