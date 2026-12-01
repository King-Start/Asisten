package com.naturalagent.app

import android.app.TimePickerDialog
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import com.naturalagent.app.ui.GlowSwitch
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.naturalagent.app.autoreply.AgentNotificationListener
import com.naturalagent.app.autoreply.AutoReplyRule
import com.naturalagent.app.autoreply.AutoReplyStore
import com.naturalagent.app.automation.InstalledApps
import com.naturalagent.app.ui.AppCard
import com.naturalagent.app.ui.AppPickerDialog
import com.naturalagent.app.ui.EmojiBadge
import com.naturalagent.app.ui.Pill
import com.naturalagent.app.ui.PrimaryButton
import com.naturalagent.app.ui.ScreenScaffold
import com.naturalagent.app.ui.SecondaryButton
import com.naturalagent.app.ui.SectionLabel
import com.naturalagent.app.ui.theme.AgentkuTheme
import com.naturalagent.app.ui.theme.Danger
import com.naturalagent.app.ui.theme.Success
import com.naturalagent.app.ui.theme.TextMuted
import com.naturalagent.app.ui.theme.Warning
import java.util.UUID

/** Aturan balas otomatis tanpa AI: pengirim, kata kunci, dan waktu. */
class AutoReplyActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            AgentkuTheme {
                AutoReplyRoot(onExit = { finish() })
            }
        }
    }
}

private fun newRule() = AutoReplyRule(
    id = UUID.randomUUID().toString(),
    name = "",
    enabled = true,
    packages = emptyList(),
    senders = "",
    keywords = "",
    includeGroups = false,
    mode = 1,
    fromMin = 22 * 60,
    toMin = 7 * 60,
    reply = "Halo {nama}, saya sedang tidak aktif. Nanti saya balas ya.",
    cooldownMin = 60,
    delaySec = 5,
    fallbackUi = false
)

private fun modeText(r: AutoReplyRule) = when (r.mode) {
    1 -> "Saat layar mati"
    2 -> "Jam ${timeText(r.fromMin / 60, r.fromMin % 60)}–${timeText(r.toMin / 60, r.toMin % 60)}"
    else -> "Selalu"
}

@Composable
private fun AutoReplyRoot(onExit: () -> Unit) {
    val context = LocalContext.current
    var rules by remember { mutableStateOf(AutoReplyStore.all(context)) }
    var editing by remember { mutableStateOf<AutoReplyRule?>(null) }
    var granted by remember { mutableStateOf(AgentNotificationListener.isGranted(context)) }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) granted = AgentNotificationListener.isGranted(context)
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    BackHandler(enabled = editing != null) { editing = null }

    val current = editing
    if (current != null) {
        RuleForm(
            initial = current,
            onCancel = { editing = null },
            onSave = {
                AutoReplyStore.save(context, it)
                rules = AutoReplyStore.all(context)
                editing = null
                toast(context, "Aturan tersimpan")
            }
        )
    } else {
        ScreenScaffold("Auto-balas", "Balas pesan masuk otomatis, tanpa AI", onBack = onExit) {
            AppCard {
                if (granted) {
                    Pill("Akses notifikasi aktif", Success)
                } else {
                    Pill("Akses notifikasi belum diberikan", Warning)
                    Text(
                        "agentku membaca notifikasi pesan untuk tahu siapa yang mengirim, lalu membalas lewat " +
                            "tombol Balas pada notifikasi itu. Di Android 13+, buka Info aplikasi → menu ⋮ → " +
                            "\"Izinkan pengaturan terbatas\" bila sakelarnya terkunci.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextMuted
                    )
                    SecondaryButton("Beri akses notifikasi", onClick = {
                        context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
                    })
                }
            }

            PrimaryButton("＋ Aturan baru", onClick = { editing = newRule() })

            rules.forEach { r ->
                val apps = r.packages.joinToString(", ") { InstalledApps.label(context, it) }
                AppCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        EmojiBadge("🤖")
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(r.name.ifBlank { "Auto-balas" }, style = MaterialTheme.typography.titleMedium)
                            Text(
                                "$apps · ${modeText(r)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextMuted
                            )
                        }
                        GlowSwitch(checked = r.enabled, onCheckedChange = { on ->
                            AutoReplyStore.save(context, r.copy(enabled = on))
                            rules = AutoReplyStore.all(context)
                        })
                    }
                    Text(
                        "\"${r.reply.take(80)}\"",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextMuted
                    )
                    if (r.repliedCount > 0) Pill("Sudah membalas ${r.repliedCount} kali", Success)
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        TextButton(onClick = { editing = r }) { Text("Ubah") }
                        TextButton(onClick = {
                            AutoReplyStore.delete(context, r.id)
                            rules = AutoReplyStore.all(context)
                        }) { Text("Hapus", color = Danger) }
                    }
                }
            }

            SectionLabel("Cara kerja")
            AppCard {
                Text(
                    "• Hanya membalas pesan baru dari orang (bukan dari dirimu sendiri).\n" +
                        "• Grup tidak dibalas kecuali kamu mengaktifkannya.\n" +
                        "• Satu balasan per orang dalam rentang jeda yang kamu atur, supaya tidak membanjiri.\n" +
                        "• Pesan dibaca dari notifikasi, jadi notifikasi aplikasinya harus aktif.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextMuted
                )
            }
        }
    }
}

@Composable
private fun SwitchRow(title: String, subtitle: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyMedium)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = TextMuted)
        }
        GlowSwitch(checked = checked, onCheckedChange = onChange)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RuleForm(initial: AutoReplyRule, onCancel: () -> Unit, onSave: (AutoReplyRule) -> Unit) {
    val context = LocalContext.current
    var name by remember { mutableStateOf(initial.name) }
    var packages by remember { mutableStateOf(initial.packages) }
    var mode by remember { mutableStateOf(initial.mode) }
    var fromMin by remember { mutableStateOf(initial.fromMin) }
    var toMin by remember { mutableStateOf(initial.toMin) }
    var senders by remember { mutableStateOf(initial.senders) }
    var keywords by remember { mutableStateOf(initial.keywords) }
    var includeGroups by remember { mutableStateOf(initial.includeGroups) }
    var reply by remember { mutableStateOf(initial.reply) }
    var cooldown by remember { mutableStateOf(initial.cooldownMin.toString()) }
    var delay by remember { mutableStateOf(initial.delaySec.toString()) }
    var fallbackUi by remember { mutableStateOf(initial.fallbackUi) }
    var pickingApp by remember { mutableStateOf(false) }

    val known = remember { InstalledApps.installedKnown(context.packageManager).distinctBy { it.second } }

    fun toggle(pkg: String) {
        packages = if (pkg in packages) packages - pkg else packages + pkg
    }

    ScreenScaffold("Aturan auto-balas", "Kapan dan bagaimana membalas", onBack = onCancel) {
        OutlinedTextField(
            value = name,
            onValueChange = { name = it },
            label = { Text("Nama aturan") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )

        SectionLabel("Aplikasi")
        AppCard {
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                known.forEach { (label, pkg) ->
                    FilterChip(selected = pkg in packages, onClick = { toggle(pkg) }, label = { Text(label) })
                }
            }
            packages.filter { p -> known.none { it.second == p } }.forEach { p ->
                FilterChip(
                    selected = true,
                    onClick = { toggle(p) },
                    label = { Text(InstalledApps.label(context, p)) }
                )
            }
            SecondaryButton("Aplikasi lain…", onClick = { pickingApp = true })
        }

        SectionLabel("Kapan membalas")
        AppCard {
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                listOf(0 to "Selalu", 1 to "Saat layar mati", 2 to "Jam tertentu").forEach { (m, label) ->
                    FilterChip(selected = mode == m, onClick = { mode = m }, label = { Text(label) })
                }
            }
            if (mode == 2) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SecondaryButton(
                        "Dari ${timeText(fromMin / 60, fromMin % 60)}",
                        onClick = {
                            TimePickerDialog(context, { _, h, m -> fromMin = h * 60 + m }, fromMin / 60, fromMin % 60, true).show()
                        },
                        modifier = Modifier.weight(1f)
                    )
                    SecondaryButton(
                        "Sampai ${timeText(toMin / 60, toMin % 60)}",
                        onClick = {
                            TimePickerDialog(context, { _, h, m -> toMin = h * 60 + m }, toMin / 60, toMin % 60, true).show()
                        },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
            Text(
                when (mode) {
                    1 -> "Membalas hanya ketika layar HP mati (kamu sedang tidak memegang HP)."
                    2 -> "Membalas hanya pada rentang jam ini, termasuk yang melewati tengah malam."
                    else -> "Membalas setiap pesan yang cocok, kapan pun."
                },
                style = MaterialTheme.typography.bodySmall,
                color = TextMuted
            )
        }

        SectionLabel("Hanya untuk")
        AppCard {
            OutlinedTextField(
                value = senders,
                onValueChange = { senders = it },
                label = { Text("Nama pengirim (kosong = semua)") },
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = keywords,
                onValueChange = { keywords = it },
                label = { Text("Kata kunci di pesan (kosong = semua)") },
                modifier = Modifier.fillMaxWidth()
            )
            Text(
                "Pisahkan beberapa nama atau kata dengan koma.",
                style = MaterialTheme.typography.bodySmall,
                color = TextMuted
            )
            SwitchRow("Balas juga di grup", "Biasanya dimatikan agar tidak mengganggu grup", includeGroups) {
                includeGroups = it
            }
        }

        SectionLabel("Isi balasan")
        AppCard {
            OutlinedTextField(
                value = reply,
                onValueChange = { reply = it },
                label = { Text("Balasan") },
                modifier = Modifier.fillMaxWidth()
            )
            Text(
                "Gunakan {nama} untuk nama pengirim dan {jam} untuk jam saat ini.",
                style = MaterialTheme.typography.bodySmall,
                color = TextMuted
            )
            OutlinedTextField(
                value = cooldown,
                onValueChange = { cooldown = it.filter(Char::isDigit).take(5) },
                label = { Text("Jeda ke orang yang sama (menit)") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = delay,
                onValueChange = { delay = it.filter(Char::isDigit).take(2) },
                label = { Text("Tunda sebelum membalas (detik)") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.fillMaxWidth()
            )
            SwitchRow(
                "Cadangan lewat layar",
                "Bila notifikasi tidak punya tombol Balas (mis. TikTok), buka chat lalu ketik. Butuh layar bisa dinyalakan.",
                fallbackUi
            ) { fallbackUi = it }
        }

        PrimaryButton("Simpan aturan", onClick = {
            when {
                packages.isEmpty() -> toast(context, "Pilih minimal satu aplikasi")
                reply.isBlank() -> toast(context, "Isi balasannya")
                else -> onSave(
                    initial.copy(
                        name = name.trim().ifBlank { "Auto-balas" },
                        packages = packages,
                        mode = mode,
                        fromMin = fromMin,
                        toMin = toMin,
                        senders = senders.trim(),
                        keywords = keywords.trim(),
                        includeGroups = includeGroups,
                        reply = reply,
                        cooldownMin = (cooldown.toIntOrNull() ?: 60).coerceAtLeast(1),
                        delaySec = (delay.toIntOrNull() ?: 5).coerceIn(0, 60),
                        fallbackUi = fallbackUi
                    )
                )
            }
        })
    }

    if (pickingApp) {
        AppPickerDialog(
            onDismiss = { pickingApp = false },
            onPick = { pkg ->
                if (pkg !in packages) packages = packages + pkg
                pickingApp = false
            }
        )
    }
}
