package com.naturalagent.app

import android.app.TimePickerDialog
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import com.naturalagent.app.ui.GlowSwitch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.fillMaxWidth
import com.naturalagent.app.automation.Automation
import com.naturalagent.app.automation.InstalledApps
import com.naturalagent.app.automation.JobTemplates
import com.naturalagent.app.automation.StepSpecs
import com.naturalagent.app.ui.AppCard
import com.naturalagent.app.ui.AppField
import com.naturalagent.app.ui.PrimaryButton
import com.naturalagent.app.ui.ScreenScaffold
import com.naturalagent.app.ui.SecondaryButton
import com.naturalagent.app.ui.SectionLabel
import com.naturalagent.app.ui.theme.Accent
import com.naturalagent.app.ui.theme.TextMuted
import java.util.Locale

// ---------- pembantu bersama ----------

internal val DAY_LABELS = listOf("Min", "Sen", "Sel", "Rab", "Kam", "Jum", "Sab")

internal fun toast(context: Context, msg: String) =
    Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()

internal fun daysText(mask: Int): String = when {
    mask == 0 -> "Sekali"
    mask == 127 -> "Setiap hari"
    else -> DAY_LABELS.filterIndexed { i, _ -> (mask and (1 shl i)) != 0 }.joinToString(", ")
}

internal fun timeText(h: Int, m: Int): String = String.format(Locale.US, "%02d:%02d", h, m)

internal fun kindEmoji(kind: String) = when (kind) {
    JobTemplates.KIND_MESSAGE -> "💬"
    JobTemplates.KIND_POST -> "📣"
    else -> "⚙️"
}

private fun displayName(context: Context, uri: Uri): String = try {
    context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
        if (c.moveToFirst()) c.getString(0) else null
    } ?: uri.lastPathSegment.orEmpty()
} catch (e: Exception) {
    uri.lastPathSegment.orEmpty()
}

/** Keadaan jadwal yang dipakai bersama oleh semua formulir tugas. */
internal class ScheduleState(hour: Int, minute: Int, mask: Int, enabled: Boolean) {
    var hour by mutableStateOf(hour)
    var minute by mutableStateOf(minute)
    var mask by mutableStateOf(mask)
    var enabled by mutableStateOf(enabled)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ScheduleSection(state: ScheduleState) {
    val context = LocalContext.current
    SectionLabel("Jadwal")
    AppCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                timeText(state.hour, state.minute),
                fontSize = 44.sp,
                fontWeight = FontWeight.Light,
                color = Accent,
                modifier = Modifier.clickable {
                    TimePickerDialog(
                        context,
                        { _, h, m -> state.hour = h; state.minute = m },
                        state.hour, state.minute, true
                    ).show()
                }
            )
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Aktif", color = TextMuted)
                GlowSwitch(checked = state.enabled, onCheckedChange = { state.enabled = it })
            }
        }
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            DAY_LABELS.forEachIndexed { i, label ->
                FilterChip(
                    selected = (state.mask and (1 shl i)) != 0,
                    onClick = { state.mask = state.mask xor (1 shl i) },
                    label = { Text(label) }
                )
            }
        }
        Text(
            "Ketuk angka jam untuk mengubah. Tanpa hari dipilih = sekali saja pada jam berikutnya.",
            style = MaterialTheme.typography.bodySmall,
            color = TextMuted
        )
    }
}

@Composable
private fun StepPreview(steps: List<com.naturalagent.app.automation.Step>, context: Context) {
    SectionLabel("Langkah yang akan dijalankan")
    AppCard {
        steps.forEachIndexed { i, st ->
            val summary = StepSpecs.summary(st) { InstalledApps.label(context, it) }
            Text(
                "${i + 1}. ${StepSpecs.emoji(st.type)} ${StepSpecs.title(st.type)}" +
                    if (summary.isNotBlank()) " — $summary" else "",
                style = MaterialTheme.typography.bodySmall,
                color = TextMuted
            )
        }
    }
}

// ---------- Kirim pesan ----------

@Composable
internal fun MessageForm(
    initial: Automation,
    onCancel: () -> Unit,
    onSave: (Automation) -> Unit,
    onAdvanced: (Automation) -> Unit
) {
    val context = LocalContext.current
    val cfg = initial.config
    var pkg by remember { mutableStateOf(cfg["package"].orEmpty()) }
    var target by remember { mutableStateOf(cfg["target"].orEmpty()) }
    var message by remember { mutableStateOf(cfg["message"].orEmpty()) }
    val schedule = remember { ScheduleState(initial.hour, initial.minute, initial.daysMask, initial.enabled) }

    fun config() = mapOf("package" to pkg, "target" to target.trim(), "message" to message)
    fun build(): Automation {
        val c = config()
        return initial.copy(
            name = initial.name.ifBlank { "Kirim ke ${target.trim()}" },
            kind = JobTemplates.KIND_MESSAGE,
            config = c,
            steps = JobTemplates.message(c),
            enabled = schedule.enabled,
            hour = schedule.hour,
            minute = schedule.minute,
            daysMask = schedule.mask
        )
    }
    fun valid(): Boolean = when {
        pkg.isBlank() -> { toast(context, "Pilih aplikasinya"); false }
        target.isBlank() -> { toast(context, "Isi tujuan pesan"); false }
        message.isBlank() -> { toast(context, "Isi pesannya"); false }
        else -> true
    }

    val isWa = pkg == "com.whatsapp" || pkg == "com.whatsapp.w4b"
    val digits = target.filter { it.isDigit() }
    val numberTarget = digits.length >= 8 && target.all { it.isDigit() || it in "+ -()" }

    ScreenScaffold("Kirim pesan", "Ke siapa, lewat aplikasi apa, dan isinya", onBack = onCancel) {
        SectionLabel("Tujuan")
        AppCard {
            AppField("Aplikasi", pkg) { pkg = it }
            OutlinedTextField(
                value = target,
                onValueChange = { target = it },
                label = { Text("Kirim ke (nomor atau nama chat)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Text(
                when {
                    pkg.isBlank() -> "Pilih aplikasi dulu."
                    isWa && numberTarget -> "Jalur cepat: chat WhatsApp dibuka langsung ke nomor ini."
                    isWa -> "Nama chat dicari lewat kolom Cari. Untuk jalur cepat, tulis nomor format 628xxxxxxxxxx."
                    else -> "Nama chat dicari lewat kolom Cari di aplikasi lalu percakapannya dibuka."
                },
                style = MaterialTheme.typography.bodySmall,
                color = TextMuted
            )
            OutlinedTextField(
                value = message,
                onValueChange = { message = it },
                label = { Text("Isi pesan") },
                modifier = Modifier.fillMaxWidth()
            )
        }
        ScheduleSection(schedule)
        if (pkg.isNotBlank() && target.isNotBlank() && message.isNotBlank()) {
            StepPreview(JobTemplates.message(config()), context)
        }
        PrimaryButton("Simpan tugas", onClick = { if (valid()) onSave(build()) })
        SecondaryButton("Ubah langkah secara manual", onClick = {
            if (valid()) onAdvanced(build().copy(kind = "custom"))
        })
    }
}

// ---------- Posting ----------

@Composable
internal fun PostForm(
    initial: Automation,
    onCancel: () -> Unit,
    onSave: (Automation) -> Unit,
    onAdvanced: (Automation) -> Unit
) {
    val context = LocalContext.current
    val cfg = initial.config
    var pkg by remember { mutableStateOf(cfg["package"].orEmpty()) }
    var caption by remember { mutableStateOf(cfg["caption"].orEmpty()) }
    var media by remember { mutableStateOf(cfg["media"].orEmpty()) }
    var mime by remember { mutableStateOf(cfg["mime"].orEmpty()) }
    var mediaName by remember { mutableStateOf(cfg["mediaName"].orEmpty()) }
    var next by remember { mutableStateOf(cfg["next"] ?: JobTemplates.DEFAULT_NEXT) }
    var last by remember { mutableStateOf(cfg["final"] ?: JobTemplates.DEFAULT_FINAL) }
    val schedule = remember { ScheduleState(initial.hour, initial.minute, initial.daysMask, initial.enabled) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            try {
                context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            } catch (_: SecurityException) {
                // tidak semua penyedia berkas mengizinkan; tetap dicoba saat dijalankan
            }
            media = uri.toString()
            mime = context.contentResolver.getType(uri).orEmpty()
            mediaName = displayName(context, uri)
        }
    }

    fun config() = mapOf(
        "package" to pkg, "caption" to caption, "media" to media, "mime" to mime,
        "mediaName" to mediaName, "next" to next, "final" to last
    )
    fun build(): Automation {
        val c = config()
        return initial.copy(
            name = initial.name.ifBlank { "Posting ke ${InstalledApps.label(context, pkg)}" },
            kind = JobTemplates.KIND_POST,
            config = c,
            steps = JobTemplates.post(c),
            enabled = schedule.enabled,
            hour = schedule.hour,
            minute = schedule.minute,
            daysMask = schedule.mask
        )
    }
    fun valid(): Boolean = when {
        pkg.isBlank() -> { toast(context, "Pilih aplikasi tujuan posting"); false }
        media.isBlank() && caption.isBlank() -> { toast(context, "Pilih media atau isi caption"); false }
        else -> true
    }

    ScreenScaffold("Posting", "Bagikan foto, video, atau teks ke sebuah aplikasi", onBack = onCancel) {
        SectionLabel("Tujuan")
        AppCard {
            AppField("Posting ke", pkg) { pkg = it }
        }
        SectionLabel("Isi")
        AppCard {
            SecondaryButton(
                text = if (media.isBlank()) "Pilih foto/video" else "Media: $mediaName",
                onClick = { picker.launch(arrayOf("image/*", "video/*")) }
            )
            if (media.isNotBlank()) {
                SecondaryButton("Tanpa media (teks saja)", onClick = {
                    media = ""; mime = ""; mediaName = ""
                })
            }
            OutlinedTextField(
                value = caption,
                onValueChange = { caption = it },
                label = { Text("Caption / teks") },
                modifier = Modifier.fillMaxWidth()
            )
        }
        SectionLabel("Tombol di aplikasi")
        AppCard {
            Text(
                "Setelah layar bagikan terbuka, agentku mengklik tombol ini berurutan. " +
                    "Pisahkan kemungkinan teks dengan |. Kosongkan bila tidak perlu.",
                style = MaterialTheme.typography.bodySmall,
                color = TextMuted
            )
            OutlinedTextField(
                value = next,
                onValueChange = { next = it },
                label = { Text("Tombol lanjut (opsional)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = last,
                onValueChange = { last = it },
                label = { Text("Tombol posting terakhir") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        }
        ScheduleSection(schedule)
        if (pkg.isNotBlank() && (media.isNotBlank() || caption.isNotBlank())) {
            StepPreview(JobTemplates.post(config()), context)
        }
        PrimaryButton("Simpan tugas", onClick = { if (valid()) onSave(build()) })
        SecondaryButton("Ubah langkah secara manual", onClick = {
            if (valid()) onAdvanced(build().copy(kind = "custom"))
        })
    }
}
