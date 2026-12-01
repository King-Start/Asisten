package com.naturalagent.app

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import com.naturalagent.app.ui.GlowSwitch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.naturalagent.app.automation.Automation
import com.naturalagent.app.automation.AutomationRunner
import com.naturalagent.app.automation.AutomationScheduler
import com.naturalagent.app.automation.AutomationStore
import com.naturalagent.app.automation.InstalledApps
import com.naturalagent.app.automation.JobTemplates
import com.naturalagent.app.ui.AppCard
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
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

/** Tugas terjadwal: kirim pesan ke tujuan, posting, atau alur kustom. */
class AutomationActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            AgentkuTheme {
                TasksRoot(onExit = { finish() })
            }
        }
    }
}

private sealed class TaskScreen {
    object Home : TaskScreen()
    object Chooser : TaskScreen()
    class Form(val a: Automation) : TaskScreen()
    class Custom(val a: Automation) : TaskScreen()
}

private fun newTask(kind: String) = Automation(
    id = UUID.randomUUID().toString(),
    name = "",
    enabled = true,
    hour = 8,
    minute = 0,
    daysMask = 0,
    steps = emptyList(),
    kind = kind
)

@Composable
private fun TasksRoot(onExit: () -> Unit) {
    val context = LocalContext.current
    var screen by remember { mutableStateOf<TaskScreen>(TaskScreen.Home) }
    var automations by remember { mutableStateOf(AutomationStore.all(context)) }

    fun reload() {
        automations = AutomationStore.all(context)
    }

    fun saveAndClose(a: Automation) {
        AutomationStore.save(context, a)
        val at = AutomationScheduler.schedule(context, a)
        toast(
            context,
            if (at != null) "Tersimpan. Berikutnya: " +
                SimpleDateFormat("EEE dd MMM HH:mm", Locale("id", "ID")).format(Date(at))
            else "Tersimpan (tidak aktif)"
        )
        reload()
        screen = TaskScreen.Home
    }

    BackHandler(enabled = screen !is TaskScreen.Home) {
        screen = TaskScreen.Home
    }

    when (val sc = screen) {
        is TaskScreen.Home -> HomeList(
            automations = automations,
            onBack = onExit,
            onNew = { screen = TaskScreen.Chooser },
            onToggle = { a, on ->
                val updated = a.copy(enabled = on)
                AutomationStore.save(context, updated)
                AutomationScheduler.schedule(context, updated)
                reload()
            },
            onRun = { a ->
                AutomationRunner.runAsync(context, a.id)
                toast(context, "Dijalankan. Hasilnya muncul di notifikasi.")
            },
            onEdit = { a ->
                screen = if (a.kind == "custom") TaskScreen.Custom(a) else TaskScreen.Form(a)
            },
            onDelete = { a ->
                AutomationScheduler.cancel(context, a.id)
                AutomationStore.delete(context, a.id)
                reload()
            }
        )

        is TaskScreen.Chooser -> ChooserScreen(
            onBack = { screen = TaskScreen.Home },
            onPick = { kind ->
                screen = if (kind == "custom") TaskScreen.Custom(newTask(kind)) else TaskScreen.Form(newTask(kind))
            },
            onAutoReply = { context.startActivity(Intent(context, AutoReplyActivity::class.java)) }
        )

        is TaskScreen.Form -> {
            val back = { screen = TaskScreen.Home }
            if (sc.a.kind == JobTemplates.KIND_POST) {
                PostForm(sc.a, onCancel = back, onSave = { saveAndClose(it) }, onAdvanced = { screen = TaskScreen.Custom(it) })
            } else {
                MessageForm(sc.a, onCancel = back, onSave = { saveAndClose(it) }, onAdvanced = { screen = TaskScreen.Custom(it) })
            }
        }

        is TaskScreen.Custom -> CustomEditor(
            initial = sc.a,
            onCancel = { screen = TaskScreen.Home },
            onSave = { saveAndClose(it) }
        )
    }
}

@Composable
private fun ChooserScreen(onBack: () -> Unit, onPick: (String) -> Unit, onAutoReply: () -> Unit) {
    ScreenScaffold("Tugas baru", "Pilih jenis tugasnya", onBack = onBack) {
        ChoiceCard("💬", "Kirim pesan", "Ke nomor atau nama chat di WhatsApp, Telegram, TikTok, Instagram, dan lainnya") {
            onPick(JobTemplates.KIND_MESSAGE)
        }
        ChoiceCard("📣", "Posting", "Bagikan foto, video, atau teks ke TikTok, Instagram, Facebook, X, dan lainnya") {
            onPick(JobTemplates.KIND_POST)
        }
        ChoiceCard("⚙️", "Kustom", "Susun langkah sendiri: buka aplikasi, klik, ketik, cari & salin teks, atur volume, dll") {
            onPick("custom")
        }
        SectionLabel("Bukan terjadwal")
        ChoiceCard("🤖", "Auto-balas", "Balas pesan masuk otomatis tanpa AI, berdasarkan aturan pengirim, kata kunci, dan waktu", onAutoReply)
    }
}

@Composable
private fun ChoiceCard(emoji: String, title: String, subtitle: String, onClick: () -> Unit) {
    AppCard(onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            EmojiBadge(emoji)
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = TextMuted)
            }
        }
    }
}

@Composable
private fun HomeList(
    automations: List<Automation>,
    onBack: () -> Unit,
    onNew: () -> Unit,
    onToggle: (Automation, Boolean) -> Unit,
    onRun: (Automation) -> Unit,
    onEdit: (Automation) -> Unit,
    onDelete: (Automation) -> Unit
) {
    val context = LocalContext.current
    ScreenScaffold("Tugas", "Kirim pesan, posting, dan alur apa pun sesuai jadwal", onBack = onBack) {
        PrimaryButton("＋ Buat tugas", onClick = onNew)

        if (automations.isEmpty()) {
            AppCard {
                Text(
                    "Belum ada tugas. Contoh: kirim pesan selamat pagi ke seseorang setiap hari jam 06.30, " +
                        "atau posting video ke TikTok tiap malam.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextMuted
                )
            }
        }

        automations.forEach { a ->
            val next = if (a.enabled) AutomationScheduler.nextTrigger(a) else null
            val appName = a.config["package"]?.takeIf { it.isNotBlank() }?.let { InstalledApps.label(context, it) }
            AppCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    EmojiBadge(kindEmoji(a.kind))
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(a.name.ifBlank { "(tanpa nama)" }, style = MaterialTheme.typography.titleMedium)
                        Text(
                            "${timeText(a.hour, a.minute)} · ${daysText(a.daysMask)}" +
                                if (appName != null) " · $appName" else "",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextMuted
                        )
                    }
                    GlowSwitch(checked = a.enabled, onCheckedChange = { onToggle(a, it) })
                }
                if (next != null) {
                    Text(
                        "Berikutnya: " + SimpleDateFormat("EEE dd MMM HH:mm", Locale("id", "ID")).format(Date(next)),
                        style = MaterialTheme.typography.bodySmall,
                        color = TextMuted
                    )
                }
                if (a.lastRunAt > 0) {
                    val ok = a.lastStatus == "Selesai"
                    Pill(
                        SimpleDateFormat("dd MMM HH:mm", Locale("id", "ID")).format(Date(a.lastRunAt)) +
                            " — " + a.lastStatus,
                        if (ok) Success else Danger
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(onClick = { onRun(a) }) { Text("Jalankan") }
                    TextButton(onClick = { onEdit(a) }) { Text("Ubah") }
                    TextButton(onClick = { onDelete(a) }) { Text("Hapus", color = Danger) }
                }
            }
        }

        SectionLabel("Agar jadwal andal")
        AppCard {
            Text(
                "• Layanan aksesibilitas harus tetap aktif.\n" +
                    "• Kunci layar harus \"Tidak ada\" atau \"Geser\"; PIN/pola tidak bisa dibuka otomatis.\n" +
                    "• Izinkan tampil di atas aplikasi lain, keluarkan agentku dari penghemat baterai, " +
                    "dan aktifkan Mulai otomatis di pengaturan HP.\n" +
                    "• HP yang benar-benar mati tidak bisa dihidupkan oleh aplikasi.",
                style = MaterialTheme.typography.bodySmall,
                color = TextMuted
            )
            SecondaryButton("Izin tampil di atas aplikasi lain", onClick = {
                context.startActivity(
                    Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${context.packageName}"))
                )
            })
            SecondaryButton("Pengaturan penghemat baterai", onClick = {
                context.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
            })
        }
    }
}
