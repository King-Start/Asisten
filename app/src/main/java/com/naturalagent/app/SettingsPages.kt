package com.naturalagent.app

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.naturalagent.app.agent.ChatStore
import com.naturalagent.app.agent.Modules
import com.naturalagent.app.agent.Source
import com.naturalagent.app.core.AgentPrefs
import com.naturalagent.app.core.AppLog
import com.naturalagent.app.core.MemoryItem
import com.naturalagent.app.core.MemoryStore
import com.naturalagent.app.core.ModuleConfig
import com.naturalagent.app.core.ModuleStore
import com.naturalagent.app.core.QuickAction
import com.naturalagent.app.core.QuickActionStore
import com.naturalagent.app.service.AgentAccessibilityService
import com.naturalagent.app.service.FloatingOverlay
import com.naturalagent.app.ui.CompactButton
import com.naturalagent.app.ui.DividerLine
import com.naturalagent.app.ui.DropdownField
import com.naturalagent.app.ui.ElegantTextField
import com.naturalagent.app.ui.GlassCard
import com.naturalagent.app.ui.GlowSwitch
import com.naturalagent.app.ui.NavRow
import com.naturalagent.app.ui.PrimaryButton
import com.naturalagent.app.ui.RadioDot
import com.naturalagent.app.ui.ScreenScaffold
import com.naturalagent.app.ui.SecondaryButton
import com.naturalagent.app.ui.SectionLabel
import com.naturalagent.app.ui.SelectCard
import com.naturalagent.app.ui.sketchBox
import com.naturalagent.app.ui.theme.Bg
import com.naturalagent.app.ui.theme.Danger
import com.naturalagent.app.ui.theme.Teal
import com.naturalagent.app.ui.theme.TextMuted
import com.naturalagent.app.ui.theme.TextPrimary
import com.naturalagent.app.ui.theme.TextSoft
import com.naturalagent.app.ui.theme.Warning
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val Ink = TextPrimary

private fun toast(c: Context, m: String) = Toast.makeText(c, m, Toast.LENGTH_SHORT).show()

private fun granted(c: Context, p: String) =
    ContextCompat.checkSelfPermission(c, p) == PackageManager.PERMISSION_GRANTED

/** Tick yang naik setiap layar kembali aktif; dipakai untuk menghitung ulang status izin. */
@Composable
private fun rememberResumeTick(): Int {
    var tick by remember { mutableIntStateOf(0) }
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner) {
        val obs = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_RESUME) tick++ }
        owner.lifecycle.addObserver(obs)
        onDispose { owner.lifecycle.removeObserver(obs) }
    }
    return tick
}

// ───────────────────────── Navigasi ─────────────────────────

@Composable
fun SettingsRoot(initialRoute: String?, onExit: () -> Unit) {
    val stack = remember {
        mutableStateListOf("hub").apply { if (initialRoute != null && initialRoute != "hub") add(initialRoute) }
    }
    val push: (String) -> Unit = { stack.add(it) }
    val pop: () -> Unit = { if (stack.size > 1) stack.removeAt(stack.lastIndex) else onExit() }
    BackHandler { pop() }

    val route = stack.last()
    when {
        route == "hub" -> HubScreen(push, onExit)
        route == "appmode" -> SettingsScreen(pop, SettingsPart.Ai)
        route == "pin" -> SettingsScreen(pop, SettingsPart.Pin)
        route == "server" -> SettingsScreen(pop, SettingsPart.Server)
        route == "appearance" -> AppearanceScreen(pop)
        route == "agent" -> AgentScreen(pop)
        route == "memory" -> MemoryScreen(pop)
        route == "modules" -> ModulesScreen(pop, push)
        route.startsWith("module:") -> ModuleConfigScreen(route.removePrefix("module:"), pop)
        route == "voice" -> VoiceScreen(pop)
        route == "diagnostics" -> DiagnosticsScreen(pop)
        route == "quick" -> QuickActionsScreen(pop)
        route == "onboarding" -> OnboardingScreen(pop)
        else -> HubScreen(push, onExit)
    }
}

@Composable
private fun HubScreen(go: (String) -> Unit, onBack: () -> Unit) {
    val context = LocalContext.current
    ScreenScaffold("Pengaturan", "Atur cara agentku bekerja", onBack = onBack) {
        GlassCard {
            NavRow("Mode Aplikasi", "Hubungkan ke penyedia AI dengan API key sendiri") { go("appmode") }
            DividerLine()
            NavRow("Penampilan", "Tombol mengambang dan tampilan hasil tugas", badge = "BARU") { go("appearance") }
            DividerLine()
            NavRow("Agen", "Konfirmasi aksi, mode perencanaan, aturan khusus") { go("agent") }
            DividerLine()
            NavRow("Memori", "Kelola ingatan dan pengetahuan jangka panjang agen") { go("memory") }
            DividerLine()
            NavRow("Modul & MCP", "Perluas agen dengan kemampuan tambahan", badge = "BETA") { go("modules") }
            DividerLine()
            NavRow("Suara", "Pengenalan suara untuk memberi perintah") { go("voice") }
        }
        GlassCard {
            NavRow("Server MCP", "Buka alat perangkat ke agen AI eksternal") { go("server") }
            DividerLine()
            NavRow("PIN & Sandi", "Kunci aplikasi dengan PIN") { go("pin") }
            DividerLine()
            NavRow("Aksi Cepat", "Tugas siap pakai yang bisa dijalankan sekali ketuk") { go("quick") }
            DividerLine()
            NavRow("Orientasi", "Daftar izin dan pengaturan awal") { go("onboarding") }
            DividerLine()
            NavRow("Log diagnostik", "Lihat dan ekspor log lokal untuk dibagikan ke pengembang") { go("diagnostics") }
        }
        val version = remember {
            try { context.packageManager.getPackageInfo(context.packageName, 0).versionName } catch (_: Exception) { null }
        }
        Text(
            "agentku · versi ${version ?: "-"}", style = MaterialTheme.typography.labelMedium, color = TextSoft,
            modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp), textAlign = androidx.compose.ui.text.style.TextAlign.Center
        )
    }
}

// ───────────────────────── Penampilan ─────────────────────────

@Composable
private fun BubblePreview(style: Int, selected: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(60.dp)
            .clip(RoundedCornerShape(16.dp))
            .drawBehind { sketchBox(Ink, 16.dp.toPx(), seed = 100 + style, width = if (selected) 2.4.dp.toPx() else 1.1.dp.toPx()) }
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Canvas(Modifier.size(36.dp)) {
            val cx = size.width / 2; val cy = size.height / 2; val r = size.width / 2
            when (style) {
                0 -> {
                    drawCircle(Ink, r * 0.78f, Offset(cx, cy)); drawCircle(Bg, r * 0.2f, Offset(cx, cy))
                    drawCircle(Ink.copy(alpha = 0.35f), r * 0.94f, Offset(cx, cy), style = Stroke(1.5.dp.toPx()))
                }
                1 -> {
                    drawCircle(Ink, r * 0.78f, Offset(cx, cy), style = Stroke(2.2.dp.toPx())); drawCircle(Ink, r * 0.18f, Offset(cx, cy))
                }
                2 -> drawCircle(Ink, r * 0.7f, Offset(cx, cy), style = Stroke(3.5.dp.toPx()))
                3 -> {
                    drawRoundRect(Ink, Offset(cx - r * 0.72f, cy - r * 0.72f), Size(r * 1.44f, r * 1.44f), CornerRadius(8.dp.toPx()))
                    drawCircle(Bg, r * 0.18f, Offset(cx, cy))
                }
                else -> {
                    val path = Path().apply {
                        moveTo(cx - r * 0.45f, cy - r * 0.62f); lineTo(cx + r * 0.68f, cy); lineTo(cx - r * 0.45f, cy + r * 0.62f); close()
                    }
                    drawPath(path, Ink)
                }
            }
        }
    }
}

@Composable
private fun AppearanceScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val prefs = remember { AgentPrefs(context) }
    var floating by remember { mutableStateOf(prefs.floatingEnabled) }
    var style by remember { mutableIntStateOf(prefs.floatingStyle) }
    var display by remember { mutableStateOf(prefs.taskDisplay) }
    ScreenScaffold("Penampilan", "Atur tampilan dan perilaku agentku", onBack = onBack) {
        SectionLabel("Tombol mengambang")
        GlassCard {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f).padding(end = 12.dp)) {
                    Text("Tampilkan tombol mengambang", style = MaterialTheme.typography.titleMedium)
                    Text("Ketuk untuk membuka obrolan dari aplikasi mana pun. Butuh layanan aksesibilitas aktif.",
                        style = MaterialTheme.typography.bodySmall, color = TextMuted)
                }
                GlowSwitch(checked = floating, onCheckedChange = { on ->
                    if (on) {
                        if (FloatingOverlay.showBubble(context)) { floating = true; prefs.floatingEnabled = true }
                        else toast(context, "Aktifkan layanan aksesibilitas dulu")
                    } else { floating = false; prefs.floatingEnabled = false; FloatingOverlay.hideBubble() }
                })
            }
            DividerLine()
            Text("Gaya tombol", style = MaterialTheme.typography.titleSmall)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                for (i in 0 until 5) BubblePreview(i, style == i) {
                    style = i; prefs.floatingStyle = i; FloatingOverlay.refreshStyle(context)
                }
            }
        }
        SectionLabel("Tampilan hasil tugas")
        Text("Cara hasil tugas ditampilkan saat kamu sedang di aplikasi lain", style = MaterialTheme.typography.bodySmall, color = TextMuted)
        SelectCard("Diperluas", "Jendela mengambang penuh dengan kontrol", display == "expanded") {
            display = "expanded"; prefs.taskDisplay = "expanded"
        }
        SelectCard("Ringkas", "Notifikasi kecil di bagian bawah", display == "compact") {
            display = "compact"; prefs.taskDisplay = "compact"
        }
    }
}

// ───────────────────────── Agen ─────────────────────────

@Composable
private fun AgentScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val prefs = remember { AgentPrefs(context) }
    var confirm by remember { mutableStateOf(prefs.confirmActions) }
    var planning by remember { mutableStateOf(prefs.planningMode) }
    var rules by remember { mutableStateOf(prefs.customRules) }
    ScreenScaffold("Agen", "Konfirmasi aksi, mode perencanaan, dan aturan khusus", onBack = onBack) {
        GlassCard {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f).padding(end = 12.dp)) {
                    Text("Konfirmasi aksi sensitif", style = MaterialTheme.typography.titleMedium)
                    Text("Minta izin dulu sebelum kirim SMS, telepon, mengetik atau mengirim teks, dan mengubah pengaturan perangkat.",
                        style = MaterialTheme.typography.bodySmall, color = TextMuted)
                }
                GlowSwitch(confirm, { confirm = it; prefs.confirmActions = it })
            }
            DividerLine()
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f).padding(end = 12.dp)) {
                    Text("Mode perencanaan", style = MaterialTheme.typography.titleMedium)
                    Text("Agen menulis rencana singkat sebelum mulai bertindak.", style = MaterialTheme.typography.bodySmall, color = TextMuted)
                }
                GlowSwitch(planning, { planning = it; prefs.planningMode = it })
            }
        }
        SectionLabel("Aturan khusus")
        GlassCard {
            ElegantTextField(
                value = rules, onValueChange = { rules = it.take(2000) },
                label = "Instruksi tambahan untuk agen", placeholder = "Contoh: selalu jawab singkat, jangan buka aplikasi belanja",
                singleLine = false
            )
            PrimaryButton("Simpan aturan", onClick = { prefs.customRules = rules.trim(); toast(context, "Aturan tersimpan") })
        }
    }
}

// ───────────────────────── Memori ─────────────────────────

@Composable
private fun MemoryScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val prefs = remember { AgentPrefs(context) }
    val store = remember { MemoryStore(context) }
    var enabled by remember { mutableStateOf(prefs.memoryEnabled) }
    var items by remember { mutableStateOf<List<MemoryItem>>(store.all()) }
    var draft by remember { mutableStateOf("") }
    ScreenScaffold("Memori", "Fakta dan preferensi yang diingat agen", onBack = onBack) {
        GlassCard {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f).padding(end = 12.dp)) {
                    Text("Aktifkan memori", style = MaterialTheme.typography.titleMedium)
                    Text("Agen mengingat fakta, preferensi, dan konteks lintas percakapan", style = MaterialTheme.typography.bodySmall, color = TextMuted)
                }
                GlowSwitch(enabled, { enabled = it; prefs.memoryEnabled = it })
            }
        }
        SectionLabel("Memori tersimpan")
        if (items.isEmpty()) {
            Text("Belum ada memori. Agen menyimpannya saat mengenal kamu, atau tambahkan sendiri di bawah.",
                style = MaterialTheme.typography.bodyMedium, color = TextMuted)
        }
        items.forEach { m ->
            GlassCard {
                Text(m.text, style = MaterialTheme.typography.bodyMedium)
                CompactButton("Hapus", tint = Danger, onClick = { store.remove(m.id); items = store.all() })
            }
        }
        GlassCard {
            ElegantTextField(draft, { draft = it.take(500) }, label = "Tambah memori", placeholder = "Contoh: aku lebih suka Google Maps")
            PrimaryButton("Simpan memori", enabled = draft.isNotBlank(), onClick = {
                store.add(draft); draft = ""; items = store.all()
            })
        }
        if (items.isNotEmpty()) SecondaryButton("Hapus semua memori", onClick = { store.clear(); items = emptyList() })
    }
}

// ───────────────────────── Modul ─────────────────────────

@Composable
private fun ModulesScreen(onBack: () -> Unit, go: (String) -> Unit) {
    val context = LocalContext.current
    val store = remember { ModuleStore(context) }
    val configured = remember { store.all() }
    var adding by remember { mutableStateOf(false) }
    ScreenScaffold("Modul & MCP", "Perluas agen dengan kemampuan tambahan", onBack = onBack) {
        GlassCard {
            Text("Semakin banyak modul aktif, semakin banyak token terpakai dan akurasi agen bisa menurun.",
                style = MaterialTheme.typography.bodySmall, color = TextMuted)
        }
        if (configured.isEmpty()) {
            Text("Belum ada modul", style = MaterialTheme.typography.titleMedium, modifier = Modifier.fillMaxWidth(), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
            Text("Tambahkan modul untuk memperluas kemampuan agentku", style = MaterialTheme.typography.bodySmall, color = TextMuted,
                modifier = Modifier.fillMaxWidth(), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        } else {
            GlassCard {
                configured.forEachIndexed { i, c ->
                    if (i > 0) DividerLine()
                    val info = Modules.info(c.type)
                    NavRow(info.title, Modules.availability.first { it.first == c.availableFor }.second) { go("module:${c.type}") }
                }
            }
        }
        PrimaryButton(if (adding) "Tutup daftar" else "Tambah Modul", onClick = { adding = !adding })
        if (adding) {
            GlassCard {
                Text("Pilih jenis modul", style = MaterialTheme.typography.titleMedium)
                Modules.infos.forEachIndexed { i, info ->
                    if (i > 0) DividerLine()
                    NavRow(
                        info.title, info.desc,
                        badge = if (info.supported) null else "SEGERA",
                        enabled = info.supported
                    ) { go("module:${info.type}") }
                }
            }
        }
    }
}

@Composable
private fun ModuleConfigScreen(type: String, onBack: () -> Unit) {
    val context = LocalContext.current
    val store = remember { ModuleStore(context) }
    val existing = remember { store.get(type) }
    val info = remember { Modules.info(type) }
    val providers = if (type == "weather") Modules.weatherProviders else Modules.searchProviders
    var availableFor by remember { mutableStateOf(existing?.availableFor ?: "both") }
    var provider by remember { mutableStateOf(existing?.provider?.ifBlank { null } ?: providers.firstOrNull().orEmpty()) }
    var apiKey by remember { mutableStateOf(existing?.apiKey ?: "") }
    var unit by remember { mutableStateOf(existing?.unit ?: "C") }
    var location by remember { mutableStateOf(existing?.location ?: "") }
    var testResult by remember { mutableStateOf<String?>(null) }
    var testing by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val tick = rememberResumeTick()
    val calPerms = remember { arrayOf(Manifest.permission.READ_CALENDAR, Manifest.permission.WRITE_CALENDAR) }
    val calLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { }
    val calOk = tick >= 0 && calPerms.all { granted(context, it) }

    fun current() = ModuleConfig(type, availableFor, provider, apiKey.trim(), unit, location.trim())

    ScreenScaffold(info.title, info.desc, onBack = onBack) {
        DropdownField("Tersedia untuk", availableFor, Modules.availability) { availableFor = it }
        if (type != "calendar") {
            DropdownField(if (type == "weather") "Penyedia cuaca" else "Penyedia pencarian", provider, providers.map { it to it }) { provider = it }
            ElegantTextField(
                apiKey, { apiKey = it }, label = "API Key", placeholder = "Masukkan API key", secret = true, revealable = true
            )
            Text(
                when {
                    type == "weather" -> "Ambil key gratis di openweathermap.org"
                    provider.startsWith("Tavily") -> "Ambil API key di tavily.com"
                    provider.startsWith("Brave") -> "Ambil API key di brave.com/search/api"
                    else -> "Ambil API key di serper.dev"
                },
                style = MaterialTheme.typography.bodySmall, color = TextSoft
            )
        }
        if (type == "weather") {
            Text("Satuan suhu", style = MaterialTheme.typography.labelMedium, color = TextMuted)
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                RadioDot(unit == "C", "Celsius (°C)") { unit = "C" }
                RadioDot(unit == "F", "Fahrenheit (°F)") { unit = "F" }
            }
            ElegantTextField(location, { location = it }, label = "Lokasi bawaan (opsional)", placeholder = "mis. Jakarta, ID")
            Text("Dipakai saat pengguna tidak menyebut lokasi", style = MaterialTheme.typography.bodySmall, color = TextSoft)
        }
        if (type == "calendar") {
            GlassCard {
                Text(if (calOk) "Izin kalender sudah diberikan" else "Izin kalender belum diberikan",
                    style = MaterialTheme.typography.bodyMedium, color = if (calOk) Teal else Warning)
                if (!calOk) CompactButton("Beri izin", tint = Warning, onClick = { calLauncher.launch(calPerms) })
            }
        }
        SecondaryButton(
            if (testing) "Menguji…" else "Uji konfigurasi",
            enabled = !testing && (type == "calendar" || apiKey.isNotBlank()),
            onClick = {
                testing = true; testResult = null
                val cfg = current()
                scope.launch {
                    val r = withContext(Dispatchers.IO) {
                        try { Modules.test(context, cfg) } catch (e: Exception) { "Gagal: ${e.message}" }
                    }
                    testResult = r; testing = false
                }
            }
        )
        testResult?.let {
            Text(it, style = MaterialTheme.typography.bodySmall, color = if (it.startsWith("Berhasil")) Teal else Danger)
        }
        GlassCard {
            Text("Alat yang disediakan", style = MaterialTheme.typography.titleSmall)
            info.tools.forEach { Text("• $it", fontFamily = FontFamily.Monospace, fontSize = 13.sp, color = TextMuted) }
        }
        PrimaryButton("Simpan konfigurasi", onClick = {
            if (type != "calendar" && apiKey.isBlank()) { toast(context, "API key wajib diisi"); return@PrimaryButton }
            store.save(current()); toast(context, "Konfigurasi tersimpan"); onBack()
        })
        if (existing != null) {
            CompactButton("Hapus modul", tint = Danger, onClick = { store.delete(type); toast(context, "Modul dihapus"); onBack() })
        }
    }
}

// ───────────────────────── Suara ─────────────────────────

@Composable
private fun VoiceScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val tick = rememberResumeTick()
    val micOk = tick >= 0 && granted(context, Manifest.permission.RECORD_AUDIO)
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    ScreenScaffold("Pengaturan Suara", "Pengenalan suara untuk memberi perintah", onBack = onBack) {
        SectionLabel("Pengenalan suara")
        SelectCard(
            "Pengenalan Suara Android/Google",
            "Pengenalan suara bawaan untuk memberi perintah ke agen lewat tombol mikrofon di obrolan. Biasanya butuh internet.",
            selected = true
        ) { }
        GlassCard {
            Text(if (micOk) "Izin mikrofon sudah diberikan" else "Izin mikrofon belum diberikan",
                style = MaterialTheme.typography.bodyMedium, color = if (micOk) Teal else Warning)
            if (!micOk) CompactButton("Beri izin", tint = Warning, onClick = { launcher.launch(Manifest.permission.RECORD_AUDIO) })
        }
        SectionLabel("Model suara offline & kata bangun")
        GlassCard {
            Text("Model suara offline (VOSK) dan deteksi kata bangun belum disertakan di build ini, jadi pilihan ini dinonaktifkan.",
                style = MaterialTheme.typography.bodySmall, color = TextMuted)
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f).padding(end = 12.dp)) {
                    Text("Aktifkan kata bangun", style = MaterialTheme.typography.titleSmall)
                    Text("Aktivasi bebas tangan", style = MaterialTheme.typography.bodySmall, color = TextMuted)
                }
                GlowSwitch(false, { }, enabled = false)
            }
        }
    }
}

// ───────────────────────── Log diagnostik ─────────────────────────

@Composable
private fun DiagnosticsScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    AppLog.init(context)
    var log by remember { mutableStateOf(AppLog.read()) }
    ScreenScaffold("Log diagnostik", "Disimpan hanya di perangkat ini", onBack = onBack) {
        Text(
            "Log disimpan lokal dan tidak pernah diunggah otomatis. Kalau ada masalah, kamu bisa membagikannya ke pengembang.",
            style = MaterialTheme.typography.bodyMedium
        )
        Text(
            "Log bisa berisi data sensitif seperti perintah yang kamu ketik dan nama aplikasi yang dipakai. Token dan API key otomatis disamarkan.",
            style = MaterialTheme.typography.bodySmall, color = TextMuted
        )
        PrimaryButton("Ekspor log", enabled = log.isNotBlank(), onClick = {
            val send = Intent(Intent.ACTION_SEND).setType("text/plain")
                .putExtra(Intent.EXTRA_SUBJECT, "agentku log")
                .putExtra(Intent.EXTRA_TEXT, log.takeLast(60_000))
            context.startActivity(Intent.createChooser(send, "Bagikan log"))
        })
        SecondaryButton("Hapus log", enabled = log.isNotBlank(), onClick = { AppLog.clear(); log = "" })
        GlassCard {
            Text(if (log.isBlank()) "Belum ada log." else log.lines().filter { it.isNotBlank() }.takeLast(25).joinToString("\n"),
                fontFamily = FontFamily.Monospace, fontSize = 11.sp, lineHeight = 16.sp, color = TextMuted)
        }
    }
}

// ───────────────────────── Aksi cepat ─────────────────────────

@Composable
private fun QuickActionsScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val store = remember { QuickActionStore(context) }
    val items = remember { mutableStateListOf<QuickAction>().apply { addAll(store.list()) } }
    var editing by remember { mutableStateOf<QuickAction?>(null) }
    var creating by remember { mutableStateOf(false) }

    fun persist() = store.save(items.toList())

    ScreenScaffold("Aksi Cepat", "Ketuk untuk menjalankan tugas langsung", onBack = onBack) {
        if (items.isEmpty()) Text("Belum ada aksi cepat.", color = TextMuted, style = MaterialTheme.typography.bodyMedium)
        items.forEachIndexed { idx, a ->
            var menu by remember(a.id) { mutableStateOf(false) }
            GlassCard(onClick = {
                ChatStore.send(context, a.prompt, Source.DEVICE)
                context.startActivity(Intent(context, ChatActivity::class.java))
            }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(a.title, style = MaterialTheme.typography.titleMedium)
                        Text(a.prompt, style = MaterialTheme.typography.bodySmall, color = TextMuted)
                    }
                    Box {
                        Text("⋮", fontSize = 22.sp, modifier = Modifier.clip(CircleShape).clickable { menu = true }.padding(horizontal = 12.dp, vertical = 6.dp))
                        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                            DropdownMenuItem(text = { Text("Ubah") }, onClick = { menu = false; editing = a })
                            if (idx > 0) DropdownMenuItem(text = { Text("Naikkan") }, onClick = {
                                menu = false; items.removeAt(idx); items.add(idx - 1, a); persist()
                            })
                            if (idx < items.lastIndex) DropdownMenuItem(text = { Text("Turunkan") }, onClick = {
                                menu = false; items.removeAt(idx); items.add(idx + 1, a); persist()
                            })
                            DropdownMenuItem(text = { Text("Hapus") }, onClick = { menu = false; items.removeAt(idx); persist() })
                        }
                    }
                }
            }
        }
        PrimaryButton("Tambah aksi", onClick = { creating = true })
    }

    if (creating || editing != null) {
        val base = editing
        var title by remember(base, creating) { mutableStateOf(base?.title ?: "") }
        var prompt by remember(base, creating) { mutableStateOf(base?.prompt ?: "") }
        AlertDialog(
            onDismissRequest = { creating = false; editing = null },
            title = { Text(if (base == null) "Aksi baru" else "Ubah aksi") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    ElegantTextField(title, { title = it.take(40) }, label = "Judul", placeholder = "mis. Spotify")
                    ElegantTextField(prompt, { prompt = it.take(500) }, label = "Perintah untuk agen", placeholder = "mis. Buka Spotify dan putar musik", singleLine = false)
                }
            },
            confirmButton = {
                TextButton(enabled = title.isNotBlank() && prompt.isNotBlank(), onClick = {
                    if (base == null) items.add(QuickAction(QuickActionStore.newId(), title.trim(), prompt.trim()))
                    else items[items.indexOfFirst { it.id == base.id }] = base.copy(title = title.trim(), prompt = prompt.trim())
                    persist(); creating = false; editing = null
                }) { Text("Simpan") }
            },
            dismissButton = { TextButton(onClick = { creating = false; editing = null }) { Text("Batal") } }
        )
    }
}

// ───────────────────────── Orientasi ─────────────────────────

@Composable
private fun OnboardingScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val prefs = remember { AgentPrefs(context) }
    val tick = rememberResumeTick()
    var manualTick by remember { mutableIntStateOf(0) }
    val notifLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { manualTick++ }
    val micLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { manualTick++ }

    val a11y = tick >= 0 && manualTick >= 0 && AgentAccessibilityService.isEnabledByUser(context)
    val notif = tick >= 0 && manualTick >= 0 &&
        (Build.VERSION.SDK_INT < 33 || granted(context, Manifest.permission.POST_NOTIFICATIONS))
    val mic = tick >= 0 && manualTick >= 0 && granted(context, Manifest.permission.RECORD_AUDIO)
    val assistant = manualTick >= 0 && prefs.isOnboardingDone("assistant")
    val done = listOf(a11y, notif, mic, assistant).count { it }

    @Composable
    fun Item(title: String, desc: String, finished: Boolean, content: @Composable () -> Unit) {
        GlassCard {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(
                    Modifier.size(26.dp).drawBehind { sketchBox(if (finished) Teal else Ink, size.height, seed = 120, width = 1.6.dp.toPx()) },
                    contentAlignment = Alignment.Center
                ) { if (finished) Box(Modifier.size(12.dp).background(Teal, CircleShape)) }
                Column(Modifier.weight(1f)) {
                    Text(title, style = MaterialTheme.typography.titleSmall)
                    Text(desc, style = MaterialTheme.typography.bodySmall, color = TextMuted)
                }
            }
            if (!finished) content() else Text("Selesai", style = MaterialTheme.typography.labelMedium, color = Teal)
        }
    }

    ScreenScaffold("Orientasi", "$done/4 selesai", onBack = onBack) {
        Item("Layanan Aksesibilitas", "Wajib: agen membaca layar dan mengoperasikan ponsel lewat layanan ini", a11y) {
            PrimaryButton("Buka pengaturan", onClick = { context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) })
        }
        Item("Notifikasi", "Aktifkan notifikasi agar server MCP dan hasil tugas bisa tampil", notif) {
            PrimaryButton("Beri izin", onClick = {
                if (Build.VERSION.SDK_INT >= 33) notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            })
        }
        Item("Mikrofon", "Aktifkan perintah suara dan kendali bebas tangan", mic) {
            PrimaryButton("Beri izin", onClick = { micLauncher.launch(Manifest.permission.RECORD_AUDIO) })
        }
        Item("Asisten Digital", "Jadikan asisten bawaan untuk tombol daya (opsional)", assistant) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                CompactButton("Buka pengaturan", onClick = {
                    try { context.startActivity(Intent(Settings.ACTION_VOICE_INPUT_SETTINGS)) }
                    catch (_: Exception) { toast(context, "Tidak bisa membuka pengaturan asisten") }
                })
                CompactButton("Tandai selesai", tint = TextMuted, onClick = { prefs.setOnboardingDone("assistant", true); manualTick++ })
            }
        }
    }
}
