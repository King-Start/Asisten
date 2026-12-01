package com.naturalagent.app

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.os.PersistableBundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.naturalagent.app.core.AIConfig
import com.naturalagent.app.core.AgentState
import com.naturalagent.app.core.McpConfig
import com.naturalagent.app.core.PinConfig
import com.naturalagent.app.mcp.NetUtil
import com.naturalagent.app.service.McpForegroundService
import com.naturalagent.app.ui.AppCard
import com.naturalagent.app.ui.DividerLine
import com.naturalagent.app.ui.ElegantTextField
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

class SettingsActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            AgentkuTheme {
                SettingsScreen(onBack = { finish() })
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val config = remember { McpConfig(context) }
    val aiConfig = remember { AIConfig(context) }
    val pinConfig = remember { PinConfig(context) }

    var enabled by remember { mutableStateOf(config.enabled) }
    var bindLan by remember { mutableStateOf(config.bindLan) }
    var portText by remember { mutableStateOf(config.port.toString()) }
    var depthText by remember { mutableStateOf(config.depth.toString()) }
    var token by remember { mutableStateOf(config.token()) }
    var showToken by remember { mutableStateOf(false) }

    // AI config
    var aiProvider by remember { mutableStateOf(aiConfig.provider) }
    var aiModel by remember { mutableStateOf(aiConfig.model) }
    var aiBaseUrl by remember { mutableStateOf(aiConfig.baseUrl) }
    var aiApiKey by remember { mutableStateOf(aiConfig.apiKey) }
    var aiEnabled by remember { mutableStateOf(aiConfig.isEnabled) }

    // PIN config
    var pinEnabled by remember { mutableStateOf(pinConfig.enabled) }
    var pinText by remember { mutableStateOf("") }

    val running by AgentState.serverRunning.collectAsStateWithLifecycle()
    val endpoint by AgentState.serverEndpoint.collectAsStateWithLifecycle()
    val error by AgentState.serverError.collectAsStateWithLifecycle()

    val notifPermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { _ ->
        McpForegroundService.start(context)
    }

    fun applyAndStart() {
        val port = portText.toIntOrNull()
        if (port == null || port !in 1024..65535) {
            toast(context, "Port harus 1024–65535")
            return
        }
        config.port = port
        config.bindLan = bindLan
        config.enabled = true
        enabled = true
        AgentState.clearServerError()
        val needsNotifPermission = Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        if (needsNotifPermission) {
            notifPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            McpForegroundService.start(context)
        }
    }

    fun turnOff() {
        config.enabled = false
        enabled = false
        AgentState.clearServerError()
        McpForegroundService.stop(context)
    }

    val plannedEndpoint = endpoint ?: run {
        val host = (if (bindLan) NetUtil.lanAddress() else null)?.hostAddress ?: "127.0.0.1"
        "http://$host:${portText.ifBlank { McpConfig.DEFAULT_PORT.toString() }}/mcp"
    }

    val (statusText, statusColor) = when {
        running -> "Berjalan" to Success
        error != null -> "Gagal: $error" to Danger
        enabled -> "Dinyalakan, belum berjalan" to Warning
        else -> "Mati" to TextMuted
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Pengaturan") },
                navigationIcon = { TextButton(onClick = onBack) { Text("Kembali") } }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // ── Server MCP ──
            SectionLabel("Server MCP")
            AppCard {
                Row(
                    modifier = androidx.compose.foundation.layout.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Nyalakan server", style = MaterialTheme.typography.titleMedium)
                        Text(statusText, style = MaterialTheme.typography.bodySmall, color = statusColor)
                    }
                    androidx.compose.material3.Switch(
                        checked = enabled,
                        onCheckedChange = { on -> if (on) applyAndStart() else turnOff() }
                    )
                }

                Text(
                    plannedEndpoint,
                    style = MaterialTheme.typography.bodySmall,
                    fontFamily = FontFamily.Monospace
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { copyText(context, "Alamat", plannedEndpoint) }) {
                        Text("Salin alamat")
                    }
                    if (enabled) {
                        OutlinedButton(onClick = { applyAndStart() }) { Text("Mulai ulang") }
                    }
                }

                ElegantTextField(
                    value = portText,
                    onValueChange = { portText = it.filter(Char::isDigit).take(5) },
                    label = "Port",
                    placeholder = "1024–65535",
                    keyboardType = KeyboardType.Number
                )

                Row(
                    modifier = androidx.compose.foundation.layout.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Izinkan perangkat lain di Wi-Fi", style = MaterialTheme.typography.bodyMedium)
                        Text(
                            if (bindLan) "Terbuka di jaringan Wi-Fi yang sama"
                            else "Hanya perangkat ini (127.0.0.1)",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextMuted
                        )
                    }
                    Switch(checked = bindLan, onCheckedChange = { bindLan = it })
                }
                Text(
                    "Perubahan port dan jaringan berlaku setelah Mulai ulang.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextMuted
                )
            }

            // ── Token ──
            SectionLabel("Token Akses")
            AppCard {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        if (showToken) token else "•".repeat(24),
                        style = MaterialTheme.typography.bodySmall,
                        fontFamily = FontFamily.Monospace
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { showToken = !showToken }) {
                            Text(if (showToken) "Sembunyikan" else "Tampilkan")
                        }
                        OutlinedButton(onClick = { copyText(context, "Token", token, sensitive = true) }) {
                            Text("Salin token")
                        }
                    }
                    OutlinedButton(
                        onClick = {
                            val snippet = clientConfig(plannedEndpoint, token)
                            copyText(context, "Konfigurasi klien", snippet, sensitive = true)
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("Salin konfigurasi klien MCP") }
                    OutlinedButton(
                        onClick = {
                            val snippet = desktopConfig(plannedEndpoint, token)
                            copyText(context, "Konfigurasi Claude Desktop", snippet, sensitive = true)
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("Salin konfigurasi Claude Desktop") }
                    OutlinedButton(
                        onClick = {
                            token = config.regenerateToken()
                            toast(context, "Token baru dibuat — klien lama terputus")
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("Buat token baru") }
                }
            }

            // ── Kedalaman baca layar ──
            SectionLabel("Baca Layar")
            AppCard {
                ElegantTextField(
                    value = depthText,
                    onValueChange = { depthText = it.filter(Char::isDigit).take(3) },
                    label = "Kedalaman baca layar",
                    placeholder = "1–500 (default 100)",
                    keyboardType = KeyboardType.Number
                )
                Button(
                    onClick = {
                        val d = depthText.toIntOrNull()
                        if (d == null || d !in 1..500) {
                            toast(context, "Nilai harus 1–500")
                        } else {
                            config.depth = d
                            toast(context, "Tersimpan")
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Simpan Kedalaman") }
            }

            DividerLine()

            // ── Konfigurasi AI ──
            SectionLabel("Konfigurasi AI")
            AppCard {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = androidx.compose.foundation.layout.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Aktifkan integrasi AI", style = MaterialTheme.typography.titleMedium)
                            Text("Hubungkan ke penyedia AI untuk opsi eksekusi lanjutan", style = MaterialTheme.typography.bodySmall, color = TextMuted)
                        }
                        Switch(checked = aiEnabled, onCheckedChange = { aiEnabled = it })
                    }

                    ElegantTextField(
                        value = aiProvider,
                        onValueChange = { aiProvider = it },
                        label = "Penyedia AI",
                        placeholder = "OpenAI, Anthropic, Google, dll."
                    )
                    ElegantTextField(
                        value = aiModel,
                        onValueChange = { aiModel = it },
                        label = "Model AI",
                        placeholder = "gpt-4o-mini, claude-3-haiku, dll."
                    )
                    ElegantTextField(
                        value = aiBaseUrl,
                        onValueChange = { aiBaseUrl = it },
                        label = "Base URL",
                        placeholder = "https://api.openai.com/v1"
                    )
                    ElegantTextField(
                        value = aiApiKey,
                        onValueChange = { aiApiKey = it },
                        label = "API Key",
                        placeholder = "Masukkan API key Anda",
                        keyboardType = KeyboardType.Text
                    )
                    PrimaryButton(
                        text = "Simpan Pengaturan AI",
                        onClick = {
                            aiConfig.provider = aiProvider
                            aiConfig.model = aiModel
                            aiConfig.baseUrl = aiBaseUrl
                            aiConfig.apiKey = aiApiKey
                            aiConfig.isEnabled = aiEnabled
                            toast(context, "Pengaturan AI tersimpan")
                        }
                    )
                }
            }

            DividerLine()

            // ── PIN & Sandi ──
            SectionLabel("PIN & Sandi")
            AppCard {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = androidx.compose.foundation.layout.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Kunci Aplikasi dengan PIN", style = MaterialTheme.typography.titleMedium)
                            Text("Lindungi akses ke aplikasi NaturalAgent", style = MaterialTheme.typography.bodySmall, color = TextMuted)
                        }
                        Switch(checked = pinEnabled, onCheckedChange = { pinEnabled = it })
                    }

                    if (pinEnabled) {
                        ElegantTextField(
                            value = pinText,
                            onValueChange = { pinText = it.filter(Char::isDigit).take(6) },
                            label = "PIN (6 digit)",
                            placeholder = "Masukkan PIN",
                            keyboardType = KeyboardType.Number
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = {
                                if (pinText.length == 6) {
                                    pinConfig.setPin(pinText)
                                    toast(context, "PIN disimpan")
                                } else {
                                    toast(context, "PIN harus 6 digit")
                                }
                            }) { Text("Simpan PIN") }
                            OutlinedButton(onClick = {
                                pinConfig.clearPin()
                                pinEnabled = false
                                toast(context, "PIN dihapus")
                            }) { Text("Hapus PIN") }
                        }
                    }
                }
            }
        }
    }
}

private fun clientConfig(endpoint: String, token: String): String =
    """
    {
      "mcpServers": {
        "naturalagent": {
          "type": "http",
          "url": "$endpoint",
          "headers": { "Authorization": "Bearer $token" }
        }
      }
    }
    """.trimIndent()

private fun desktopConfig(endpoint: String, token: String): String =
    """
    "naturalagent": {
      "command": "npx",
      "args": [
        "mcp-remote",
        "$endpoint",
        "--header",
        "Authorization: Bearer $token",
        "--allow-http"
      ]
    }
    """.trimIndent()

private fun toast(context: Context, message: String) {
    Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
}

private fun copyText(context: Context, label: String, text: String, sensitive: Boolean = false) {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    val clip = ClipData.newPlainText(label, text)
    if (sensitive && Build.VERSION.SDK_INT >= 33) {
        clip.description.extras = PersistableBundle().apply {
            putBoolean("android.content.extra.IS_SENSITIVE", true)
        }
    }
    cm.setPrimaryClip(clip)
    if (Build.VERSION.SDK_INT < 33) toast(context, "$label disalin")
}
