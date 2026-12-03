package com.naturalagent.app

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.os.PersistableBundle
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.rememberCoroutineScope
import com.naturalagent.app.agent.LlmClient
import com.naturalagent.app.ui.SelectCard
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.naturalagent.app.core.AIConfig
import com.naturalagent.app.core.AgentState
import com.naturalagent.app.core.CapabilityConfig
import com.naturalagent.app.core.CapabilityGroup
import com.naturalagent.app.core.Capabilities
import com.naturalagent.app.core.PinConfig
import com.naturalagent.app.mcp.McpConfig
import com.naturalagent.app.mcp.NetUtil
import com.naturalagent.app.service.AgentAccessibilityService
import com.naturalagent.app.service.McpForegroundService
import com.naturalagent.app.ui.AiCard
import com.naturalagent.app.ui.BrightnessGlyph
import com.naturalagent.app.ui.Chevron
import com.naturalagent.app.ui.CompactButton
import com.naturalagent.app.ui.DndGlyph
import com.naturalagent.app.ui.DividerLine
import com.naturalagent.app.ui.ElegantTextField
import com.naturalagent.app.ui.GlassCard
import com.naturalagent.app.ui.GlowCheck
import com.naturalagent.app.ui.GlowSlider
import com.naturalagent.app.ui.GlowSwitch
import com.naturalagent.app.ui.IconBadge
import com.naturalagent.app.ui.Pill
import com.naturalagent.app.ui.PrimaryButton
import com.naturalagent.app.ui.ScreenScaffold
import com.naturalagent.app.ui.SecondaryButton
import com.naturalagent.app.ui.SectionLabel
import com.naturalagent.app.ui.theme.Accent
import com.naturalagent.app.ui.theme.Accent2
import com.naturalagent.app.ui.theme.AgentkuTheme
import com.naturalagent.app.ui.theme.Danger
import com.naturalagent.app.ui.theme.Success
import com.naturalagent.app.ui.theme.Teal
import com.naturalagent.app.ui.theme.TextMuted
import com.naturalagent.app.ui.theme.TextPrimary
import com.naturalagent.app.ui.theme.TextSoft
import com.naturalagent.app.ui.theme.Warning

class SettingsActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        com.naturalagent.app.core.AppLog.init(this)
        setContent {
            AgentkuTheme {
                SettingsRoot(initialRoute = intent.getStringExtra("route"), onExit = { finish() })
            }
        }
    }
}

enum class SettingsPart { Server, Ai, Pin }

private val DepthPresets = listOf(30, 60, 100, 150)
private val CodeBg = Color(0x142A2521)

@Composable
fun SettingsScreen(onBack: () -> Unit, part: SettingsPart = SettingsPart.Server) {
    val context = LocalContext.current
    val config = remember { McpConfig(context) }
    val aiConfig = remember { AIConfig(context) }
    val pinConfig = remember { PinConfig(context) }
    val caps = remember { CapabilityConfig(context) }
    val scope = rememberCoroutineScope()

    var enabled by remember { mutableStateOf(config.enabled) }
    var bindLan by remember { mutableStateOf(config.bindLan) }
    var portText by remember { mutableStateOf(config.port.toString()) }
    var depth by remember { mutableIntStateOf(config.depth) }
    var depthSaved by remember { mutableStateOf(false) }
    var token by remember { mutableStateOf(config.token()) }
    var showToken by remember { mutableStateOf(false) }
    var guideOpen by remember { mutableStateOf(false) }
    val revealed = remember { mutableStateMapOf<String, Boolean>() }

    // AI config
    var aiProvider by remember { mutableStateOf(aiConfig.provider) }
    var aiModel by remember { mutableStateOf(aiConfig.model) }
    var aiBaseUrl by remember { mutableStateOf(aiConfig.baseUrl) }
    var aiApiKey by remember { mutableStateOf(aiConfig.apiKey) }
    var aiEnabled by remember { mutableStateOf(aiConfig.isEnabled) }

    // PIN config
    var pinEnabled by remember { mutableStateOf(pinConfig.enabled) }
    var pinText by remember { mutableStateOf("") }

    // Kemampuan & tool
    val allTools = remember { Capabilities.accessibilityTools + Capabilities.groups.flatMap { it.tools } }
    val toolOn = remember {
        mutableStateMapOf<String, Boolean>().apply { allTools.forEach { put(it, caps.isToolEnabled(it)) } }
    }
    val groupOn = remember {
        mutableStateMapOf<String, Boolean>().apply {
            Capabilities.groups.forEach { put(it.id, caps.isGroupEnabled(it.id)) }
        }
    }
    val expanded = remember { mutableStateMapOf<String, Boolean>() }
    var tick by remember { mutableIntStateOf(0) }
    var serviceEnabled by remember { mutableStateOf(AgentAccessibilityService.isEnabledByUser(context)) }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                serviceEnabled = AgentAccessibilityService.isEnabledByUser(context)
                tick++
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val running by AgentState.serverRunning.collectAsStateWithLifecycle()
    val endpoint by AgentState.serverEndpoint.collectAsStateWithLifecycle()
    val error by AgentState.serverError.collectAsStateWithLifecycle()
    val connected by AgentState.serviceConnected.collectAsStateWithLifecycle()

    val notifPermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { _ -> McpForegroundService.start(context) }

    val groupPermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { _ -> tick++ }

    fun requestAccess(id: String) {
        val perms = Capabilities.runtimePermissions(id)
        if (perms.isNotEmpty()) {
            groupPermission.launch(perms)
        } else {
            Capabilities.specialAccessIntent(context, id)?.let { context.startActivity(it) }
        }
    }

    fun setGroup(id: String, on: Boolean) {
        caps.setGroupEnabled(id, on)
        groupOn[id] = on
        if (on && !Capabilities.hasAccess(context, id)) requestAccess(id)
    }

    fun setTool(name: String, on: Boolean) {
        caps.setToolEnabled(name, on)
        toolOn[name] = on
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

    val accessActive = serviceEnabled && connected
    val a11yEnabledCount = Capabilities.accessibilityTools.count { toolOn[it] == true }
    val availableCount = allTools.count { t ->
        toolOn[t] == true && (Capabilities.groupOfTool(t)?.let { groupOn[it.id] == true } ?: true)
    }
    val maskedToken = maskToken(token)

    ScreenScaffold(
        title = when (part) {
            SettingsPart.Server -> "Server MCP"
            SettingsPart.Ai -> "Mode Aplikasi"
            SettingsPart.Pin -> "PIN & Sandi"
        },
        subtitle = when (part) {
            SettingsPart.Server -> "Kontrol perangkat lewat layanan aksesibilitas dan server MCP"
            SettingsPart.Ai -> "Pilih cara agentku terhubung ke layanan AI"
            SettingsPart.Pin -> "Lindungi akses ke aplikasi"
        },
        onBack = onBack
    ) {
        if (part == SettingsPart.Server) {
        // ── Layanan aksesibilitas ──
        GlassCard(glow = if (accessActive) Teal else null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { expanded["a11y"] = expanded["a11y"] != true },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                IconBadge(tint = if (accessActive) Teal else Warning) {
                    Icon(Icons.Default.Check, null, tint = if (accessActive) Teal else Warning)
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text("Layanan Aksesibilitas", style = MaterialTheme.typography.titleMedium)
                    Text(
                        if (serviceEnabled) "Aktif · $a11yEnabledCount dari ${Capabilities.accessibilityTools.size} alat aktif"
                        else "Belum aktif",
                        style = MaterialTheme.typography.bodySmall,
                        color = if (serviceEnabled) Teal else Warning
                    )
                }
                Chevron(expanded["a11y"] == true)
            }
            if (expanded["a11y"] == true) {
                DividerLine()
                Capabilities.accessibilityTools.forEach { name ->
                    ToolRow(name, toolOn[name] == true, true) { setTool(name, it) }
                }
            }
            SecondaryButton("Buka pengaturan aksesibilitas", onClick = {
                context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
            })
        }

        // ── Server MCP ──
        SectionLabel("Server MCP")
        GlassCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Nyalakan server", style = MaterialTheme.typography.titleMedium)
                    Text(statusText, style = MaterialTheme.typography.bodySmall, color = statusColor)
                }
                GlowSwitch(checked = enabled, onCheckedChange = { on -> if (on) applyAndStart() else turnOff() })
            }

            InfoBox("Alamat server") {
                Text(plannedEndpoint, style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace, color = TextPrimary)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    CompactButton("Salin alamat", onClick = { copyText(context, "Alamat", plannedEndpoint) })
                    if (enabled) CompactButton("Mulai ulang", tint = Accent2, onClick = { applyAndStart() })
                }
            }

            InfoBox("Token akses") {
                Text(
                    if (showToken) token else maskedToken,
                    style = MaterialTheme.typography.bodySmall,
                    fontFamily = FontFamily.Monospace,
                    color = TextPrimary
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    CompactButton(if (showToken) "Sembunyikan" else "Tampilkan", onClick = { showToken = !showToken })
                    CompactButton("Salin token", onClick = { copyText(context, "Token", token, sensitive = true) })
                    CompactButton("Buat baru", tint = Accent2, onClick = {
                        token = config.regenerateToken()
                        toast(context, "Token baru dibuat — klien lama terputus")
                    })
                }
            }

            Text("$availableCount alat tersedia", style = MaterialTheme.typography.bodySmall, color = TextSoft)

            ElegantTextField(
                value = portText,
                onValueChange = { portText = it.filter(Char::isDigit).take(5) },
                label = "Port",
                placeholder = "1024–65535",
                keyboardType = KeyboardType.Number
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                    Text("Izinkan perangkat lain di Wi-Fi", style = MaterialTheme.typography.bodyMedium)
                    Text(
                        if (bindLan) "Terbuka di jaringan Wi-Fi yang sama" else "Hanya perangkat ini (127.0.0.1)",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextMuted
                    )
                }
                GlowSwitch(checked = bindLan, onCheckedChange = { bindLan = it })
            }
            Text(
                "Perubahan port dan jaringan berlaku setelah Mulai ulang.",
                style = MaterialTheme.typography.bodySmall,
                color = TextSoft
            )
        }

        // ── Panduan pemasangan ──
        GlassCard {
            Row(
                modifier = Modifier.fillMaxWidth().clickable { guideOpen = !guideOpen },
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Panduan pemasangan", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                Chevron(guideOpen)
            }
            if (guideOpen) {
                CodeBlock(
                    title = "Claude Desktop / OpenClaw",
                    hint = "Tambahkan ke config JSON di bawah \"mcpServers\":",
                    code = desktopConfig(plannedEndpoint, token),
                    token = token,
                    revealed = revealed["desktop"] == true,
                    onToggle = { revealed["desktop"] = revealed["desktop"] != true },
                    onCopy = { copyText(context, "Konfigurasi Claude Desktop", desktopConfig(plannedEndpoint, token), sensitive = true) }
                )
                CodeBlock(
                    title = "Claude Code / Cline",
                    hint = "Jalankan di terminal:",
                    code = claudeCodeCommand(plannedEndpoint, token),
                    token = token,
                    revealed = revealed["code"] == true,
                    onToggle = { revealed["code"] = revealed["code"] != true },
                    onCopy = { copyText(context, "Perintah Claude Code", claudeCodeCommand(plannedEndpoint, token), sensitive = true) }
                )
                CodeBlock(
                    title = "Klien MCP lain (HTTP)",
                    hint = "Konfigurasi JSON untuk klien yang mendukung HTTP langsung:",
                    code = clientConfig(plannedEndpoint, token),
                    token = token,
                    revealed = revealed["http"] == true,
                    onToggle = { revealed["http"] = revealed["http"] != true },
                    onCopy = { copyText(context, "Konfigurasi klien", clientConfig(plannedEndpoint, token), sensitive = true) }
                )
            }
        }

        // ── Kemampuan ──
        SectionLabel("Kemampuan")
        Text(
            "Aktifkan izin untuk membuka alat tambahan",
            style = MaterialTheme.typography.bodySmall,
            color = TextMuted
        )
        Capabilities.groups.forEach { group ->
            val on = groupOn[group.id] == true
            // tick dibaca agar status izin dihitung ulang setelah kembali dari layar izin
            val granted = tick >= 0 && Capabilities.hasAccess(context, group.id)
            CapabilityCard(
                group = group,
                on = on,
                granted = granted,
                open = expanded[group.id] == true,
                toolOn = toolOn,
                onOpen = { expanded[group.id] = expanded[group.id] != true },
                onSwitch = { setGroup(group.id, it) },
                onTool = { name, v -> setTool(name, v) },
                onGrant = { requestAccess(group.id) }
            )
        }

        // ── Baca layar ──
        SectionLabel("Baca Layar")
        GlassCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                    Text("Kedalaman baca layar", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Seberapa dalam agen menelusuri tata letak tiap aplikasi. Nilai tinggi menjangkau elemen di aplikasi kompleks. Bawaan: 100.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextMuted
                    )
                }
                Text(
                    depth.toString(),
                    fontSize = 30.sp,
                    color = Accent,
                    fontFamily = FontFamily.Monospace
                )
            }
            GlowSlider(
                value = depth,
                onValueChange = { depth = it; depthSaved = false },
                onValueChangeFinished = { config.depth = depth; depthSaved = true },
                min = 1,
                max = 500,
                marks = DepthPresets
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                DepthPresets.forEach { p ->
                    CompactButton(
                        p.toString(),
                        tint = if (depth == p) Accent else TextSoft,
                        onClick = { depth = p; config.depth = p; depthSaved = true }
                    )
                }
            }
            Text(
                if (depthSaved) "Tersimpan" else "Rentang 1–500",
                style = MaterialTheme.typography.bodySmall,
                color = if (depthSaved) Teal else TextSoft
            )
        }

        }
        if (part == SettingsPart.Ai) {
        // ── Konfigurasi AI ──
        SectionLabel("Konfigurasi AI")
        SelectCard(
            "Gunakan API key sendiri (BYOK)",
            "Permintaan langsung ke penyedia AI-mu. Butuh endpoint kompatibel OpenAI (chat/completions).",
            selected = true
        ) { }
        GlassCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                    Text("Aktifkan integrasi AI", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Hubungkan ke penyedia AI untuk opsi eksekusi lanjutan",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextMuted
                    )
                }
                GlowSwitch(checked = aiEnabled, onCheckedChange = { aiEnabled = it })
            }
            ElegantTextField(
                value = aiProvider, onValueChange = { aiProvider = it },
                label = "Penyedia AI", placeholder = "OpenAI, Anthropic, Google, dll."
            )
            ElegantTextField(
                value = aiModel, onValueChange = { aiModel = it },
                label = "Model AI", placeholder = "gpt-4o-mini, claude-3-haiku, dll."
            )
            ElegantTextField(
                value = aiBaseUrl, onValueChange = { aiBaseUrl = it },
                label = "Base URL", placeholder = "https://api.openai.com/v1"
            )
            ElegantTextField(
                value = aiApiKey, onValueChange = { aiApiKey = it },
                label = "API Key", placeholder = "Masukkan API key Anda", secret = true, revealable = true
            )
            Text("Preset penyedia", style = MaterialTheme.typography.labelMedium, color = TextMuted)
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(
                    Triple("OpenAI", "https://api.openai.com/v1", "gpt-4o-mini"),
                    Triple("Gemini", "https://generativelanguage.googleapis.com/v1beta/openai", "gemini-2.0-flash"),
                    Triple("Anthropic", "https://api.anthropic.com/v1", "claude-3-5-haiku-latest"),
                    Triple("OpenRouter", "https://openrouter.ai/api/v1", "openai/gpt-4o-mini"),
                    Triple("Groq", "https://api.groq.com/openai/v1", "llama-3.3-70b-versatile")
                ).forEach { (name, url, model) ->
                    CompactButton(name, tint = TextMuted, onClick = { aiProvider = name; aiBaseUrl = url; aiModel = model })
                }
            }
            CompactButton("Uji koneksi", onClick = {
                aiConfig.provider = aiProvider; aiConfig.model = aiModel
                aiConfig.baseUrl = aiBaseUrl; aiConfig.apiKey = aiApiKey
                scope.launch {
                    val msg = withContext(Dispatchers.IO) {
                        try { "Berhasil: ${LlmClient(aiConfig).ping()}" } catch (e: Exception) { "Gagal: ${e.message}" }
                    }
                    toast(context, msg.take(200))
                }
            })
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
        if (part == SettingsPart.Pin) {
        // ── PIN & Sandi ──
        SectionLabel("PIN & Sandi")
        GlassCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                    Text("Kunci Aplikasi dengan PIN", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Lindungi akses ke aplikasi NaturalAgent",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextMuted
                    )
                }
                GlowSwitch(checked = pinEnabled, onCheckedChange = { pinEnabled = it; pinConfig.enabled = it })
            }
            if (pinEnabled) {
                ElegantTextField(
                    value = pinText,
                    onValueChange = { pinText = it.filter(Char::isDigit).take(6) },
                    label = "PIN (6 digit)",
                    placeholder = "Masukkan PIN",
                    keyboardType = KeyboardType.Number,
                    secret = true
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    CompactButton("Simpan PIN", onClick = {
                        if (pinText.length == 6) {
                            pinConfig.setPin(pinText)
                            pinConfig.enabled = true
                            pinText = ""
                            toast(context, "PIN disimpan")
                        } else {
                            toast(context, "PIN harus 6 digit")
                        }
                    })
                    CompactButton("Hapus PIN", tint = Danger, onClick = {
                        pinConfig.clearPin()
                        pinEnabled = false
                        toast(context, "PIN dihapus")
                    })
                }
            }
        }

        }
        if (part == SettingsPart.Server) {
        // ── Cara kerja ──
        SectionLabel("Cara Kerja")
        AiCard {
            Pill("MOBILE USE", Accent)
            Text("Kontrol perangkat berbasis AI", style = MaterialTheme.typography.titleMedium)
            Text(
                "Aplikasi ini memberi agen AI kemampuan Mobile Use: membaca layar, mengetuk, mengusap, mengetik, dan berpindah antar aplikasi lewat Layanan Aksesibilitas Android.",
                style = MaterialTheme.typography.bodySmall,
                color = TextMuted
            )
            Text("Dua cara memakainya:", style = MaterialTheme.typography.labelLarge, color = TextPrimary)
            Text(
                "•  Server MCP — nyalakan di atas agar klien MCP apa pun (Claude Code, Cursor, dll.) mengontrol perangkat lewat HTTP.\n" +
                    "•  Tugas terjadwal & Auto-balas — berjalan langsung di perangkat tanpa server.",
                style = MaterialTheme.typography.bodySmall,
                color = TextMuted
            )
        }

        }
        val version = remember {
            try { context.packageManager.getPackageInfo(context.packageName, 0).versionName } catch (e: Exception) { null }
        }
        Text(
            "agentku · versi ${version ?: "-"}",
            style = MaterialTheme.typography.labelMedium,
            color = TextSoft,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)
        )
    }
}

// ───────────────────────── Bagian-bagian kecil ─────────────────────────

@Composable
private fun InfoBox(label: String, content: @Composable () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(CodeBg, RoundedCornerShape(14.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(label.uppercase(), style = MaterialTheme.typography.labelSmall, color = TextSoft)
        content()
    }
}

@Composable
private fun CodeBlock(
    title: String,
    hint: String,
    code: String,
    token: String,
    revealed: Boolean,
    onToggle: () -> Unit,
    onCopy: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(title, style = MaterialTheme.typography.titleSmall)
        Text(hint, style = MaterialTheme.typography.bodySmall, color = TextMuted)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(CodeBg, RoundedCornerShape(14.dp))
                .padding(14.dp)
        ) {
            Text(
                if (revealed) code else code.replace(token, maskToken(token)),
                fontFamily = FontFamily.Monospace,
                fontSize = 12.sp,
                lineHeight = 18.sp,
                color = TextPrimary
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            CompactButton(if (revealed) "Sembunyikan" else "Tampilkan", onClick = onToggle)
            CompactButton("Salin", onClick = onCopy)
        }
    }
}

@Composable
private fun ToolRow(name: String, checked: Boolean, enabled: Boolean, onChecked: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                name,
                fontFamily = FontFamily.Monospace,
                fontSize = 13.sp,
                color = if (enabled) TextPrimary else TextSoft
            )
            Capabilities.toolDescriptions[name]?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, color = TextSoft)
            }
        }
        GlowCheck(checked = checked, onCheckedChange = onChecked, enabled = enabled)
    }
}

@Composable
private fun CapabilityCard(
    group: CapabilityGroup,
    on: Boolean,
    granted: Boolean,
    open: Boolean,
    toolOn: Map<String, Boolean>,
    onOpen: () -> Unit,
    onSwitch: (Boolean) -> Unit,
    onTool: (String, Boolean) -> Unit,
    onGrant: () -> Unit
) {
    val active = !group.switchable || on
    val tint = if (active) Accent else TextSoft
    GlassCard {
        Row(
            modifier = Modifier.fillMaxWidth().clickable(onClick = onOpen),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            IconBadge(tint = tint) {
                when (group.id) {
                    Capabilities.DEVICE -> Icon(Icons.Default.Settings, null, tint = tint)
                    Capabilities.LOCATION -> Icon(Icons.Default.LocationOn, null, tint = tint)
                    Capabilities.CONTACTS -> Icon(Icons.Default.Person, null, tint = tint)
                    Capabilities.SMS -> Icon(Icons.Default.Email, null, tint = tint)
                    Capabilities.PHONE -> Icon(Icons.Default.Call, null, tint = tint)
                    Capabilities.SCREEN -> BrightnessGlyph(tint)
                    else -> DndGlyph(tint)
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(group.title, style = MaterialTheme.typography.titleMedium)
                Text(group.subtitle, style = MaterialTheme.typography.bodySmall, color = TextMuted)
            }
            if (group.switchable) GlowSwitch(checked = on, onCheckedChange = onSwitch)
            Chevron(open)
        }
        if (group.switchable && on && !granted) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("Izin belum diberikan", style = MaterialTheme.typography.bodySmall, color = Warning)
                CompactButton("Beri izin", tint = Warning, onClick = onGrant)
            }
        }
        if (open) {
            DividerLine()
            group.tools.forEach { name ->
                ToolRow(name, toolOn[name] == true, active) { onTool(name, it) }
            }
        }
    }
}

// ───────────────────────── Util ─────────────────────────

private fun maskToken(token: String): String =
    if (token.length <= 8) "•".repeat(token.length)
    else token.take(3) + "•".repeat(16) + token.takeLast(4)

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

private fun claudeCodeCommand(endpoint: String, token: String): String =
    "claude mcp add naturalagent \\\n" +
        "  -- npx mcp-remote \\\n" +
        "  $endpoint \\\n" +
        "  --header \"Authorization: Bearer $token\" \\\n" +
        "  --allow-http"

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
