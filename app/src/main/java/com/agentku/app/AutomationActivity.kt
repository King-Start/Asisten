package com.agentku.app

import android.app.TimePickerDialog
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.agentku.app.automation.Automation
import com.agentku.app.automation.AutomationRunner
import com.agentku.app.automation.AutomationScheduler
import com.agentku.app.automation.AutomationStore
import com.agentku.app.automation.FieldKind
import com.agentku.app.automation.InstalledApps
import com.agentku.app.automation.Step
import com.agentku.app.automation.StepSpec
import com.agentku.app.automation.StepSpecs
import com.agentku.app.ui.theme.AgentkuTheme
import com.agentku.app.ui.theme.Danger
import com.agentku.app.ui.theme.Success
import com.agentku.app.ui.theme.TextMuted
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

/** Daftar & editor otomasi terjadwal. */
class AutomationActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            AgentkuTheme {
                AutomationScreen(onBack = { finish() })
            }
        }
    }
}

private val DAY_LABELS = listOf("Min", "Sen", "Sel", "Rab", "Kam", "Jum", "Sab")

private fun toast(context: Context, msg: String) =
    Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()

private fun daysText(mask: Int): String = when {
    mask == 0 -> "Sekali"
    mask == 127 -> "Setiap hari"
    else -> DAY_LABELS.filterIndexed { i, _ -> (mask and (1 shl i)) != 0 }.joinToString(", ")
}

private fun timeText(h: Int, m: Int) = String.format(Locale.US, "%02d:%02d", h, m)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AutomationScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    var automations by remember { mutableStateOf(AutomationStore.all(context)) }
    var editing by remember { mutableStateOf<Automation?>(null) }

    fun reload() {
        automations = AutomationStore.all(context)
    }

    BackHandler(enabled = editing != null) { editing = null }

    val current = editing
    if (current != null) {
        EditorScreen(
            initial = current,
            onCancel = { editing = null },
            onSave = { saved ->
                AutomationStore.save(context, saved)
                val at = AutomationScheduler.schedule(context, saved)
                toast(
                    context,
                    if (at != null) "Tersimpan. Berikutnya: " +
                        SimpleDateFormat("EEE dd MMM HH:mm", Locale("id", "ID")).format(Date(at))
                    else "Tersimpan (tidak aktif)"
                )
                reload()
                editing = null
            }
        )
        return
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Otomasi & jadwal") },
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
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Button(
                onClick = {
                    editing = Automation(
                        id = UUID.randomUUID().toString(),
                        name = "",
                        enabled = true,
                        hour = 8,
                        minute = 0,
                        daysMask = 0,
                        steps = emptyList()
                    )
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
            ) { Text("Tambah otomasi") }

            if (automations.isEmpty()) {
                Text(
                    "Belum ada otomasi. Contoh: pilih aplikasi, tentukan jam, lalu susun langkah " +
                        "(klik, ketik, cari & salin teks, kirim WhatsApp).",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextMuted
                )
            }

            automations.forEach { a ->
                AutomationCard(
                    a = a,
                    onToggle = { on ->
                        val updated = a.copy(enabled = on)
                        AutomationStore.save(context, updated)
                        AutomationScheduler.schedule(context, updated)
                        reload()
                    },
                    onRun = {
                        AutomationRunner.runAsync(context, a.id)
                        toast(context, "Dijalankan. Hasilnya muncul di notifikasi.")
                    },
                    onEdit = { editing = a },
                    onDelete = {
                        AutomationScheduler.cancel(context, a.id)
                        AutomationStore.delete(context, a.id)
                        reload()
                    }
                )
            }

            Text("Agar jadwal andal", style = MaterialTheme.typography.labelSmall, color = TextMuted)
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        "• Layanan aksesibilitas harus tetap aktif.\n" +
                            "• Kunci layar harus \"Tidak ada\" atau \"Geser\" — PIN/pola tidak bisa dibuka otomatis.\n" +
                            "• Izinkan agentku tampil di atas aplikasi lain dan keluarkan dari penghemat baterai " +
                            "(di HP tertentu juga aktifkan Mulai otomatis).\n" +
                            "• HP yang benar-benar mati tidak bisa dihidupkan oleh aplikasi.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextMuted
                    )
                    OutlinedButton(
                        onClick = {
                            context.startActivity(
                                Intent(
                                    Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                    Uri.parse("package:${context.packageName}")
                                )
                            )
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("Izin tampil di atas aplikasi lain") }
                    OutlinedButton(
                        onClick = {
                            context.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("Pengaturan penghemat baterai") }
                }
            }
        }
    }
}

@Composable
private fun AutomationCard(
    a: Automation,
    onToggle: (Boolean) -> Unit,
    onRun: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val next = if (a.enabled) AutomationScheduler.nextTrigger(a) else null
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(a.name.ifBlank { "(tanpa nama)" }, style = MaterialTheme.typography.titleMedium)
                    Text(
                        "${timeText(a.hour, a.minute)} · ${daysText(a.daysMask)} · ${a.steps.size} langkah",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextMuted
                    )
                }
                Switch(checked = a.enabled, onCheckedChange = onToggle)
            }
            if (next != null) {
                Text(
                    "Berikutnya: " + SimpleDateFormat("EEE dd MMM HH:mm", Locale("id", "ID")).format(Date(next)),
                    style = MaterialTheme.typography.bodySmall,
                    color = TextMuted
                )
            }
            if (a.lastRunAt > 0) {
                Text(
                    "Terakhir: " + SimpleDateFormat("dd MMM HH:mm", Locale("id", "ID")).format(Date(a.lastRunAt)) +
                        " — " + a.lastStatus,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (a.lastStatus == "Selesai") Success else Danger
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = onRun) { Text("Jalankan") }
                OutlinedButton(onClick = onEdit) { Text("Ubah") }
                TextButton(onClick = onDelete) { Text("Hapus", color = Danger) }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EditorScreen(
    initial: Automation,
    onCancel: () -> Unit,
    onSave: (Automation) -> Unit
) {
    val context = LocalContext.current
    var name by remember { mutableStateOf(initial.name) }
    var enabled by remember { mutableStateOf(initial.enabled) }
    var hour by remember { mutableStateOf(initial.hour) }
    var minute by remember { mutableStateOf(initial.minute) }
    var mask by remember { mutableStateOf(initial.daysMask) }
    var steps by remember { mutableStateOf(initial.steps) }

    var picking by remember { mutableStateOf(false) }
    var newSpec by remember { mutableStateOf<StepSpec?>(null) }
    var editIndex by remember { mutableStateOf(-1) }

    fun appLabel(pkg: String) = InstalledApps.label(context, pkg)

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (initial.name.isBlank()) "Otomasi baru" else "Ubah otomasi") },
                navigationIcon = { TextButton(onClick = onCancel) { Text("Batal") } },
                actions = {
                    TextButton(onClick = {
                        when {
                            name.isBlank() -> toast(context, "Isi nama otomasi")
                            steps.isEmpty() -> toast(context, "Tambahkan minimal satu langkah")
                            else -> onSave(
                                initial.copy(
                                    name = name.trim(),
                                    enabled = enabled,
                                    hour = hour,
                                    minute = minute,
                                    daysMask = mask,
                                    steps = steps
                                )
                            )
                        }
                    }) { Text("Simpan") }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("Nama otomasi") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                OutlinedButton(onClick = {
                    TimePickerDialog(context, { _, h, m -> hour = h; minute = m }, hour, minute, true).show()
                }) { Text("Jam ${timeText(hour, minute)}") }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Aktif", style = MaterialTheme.typography.bodyMedium)
                    Switch(
                        checked = enabled,
                        onCheckedChange = { enabled = it },
                        modifier = Modifier.padding(start = 8.dp)
                    )
                }
            }

            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                DAY_LABELS.forEachIndexed { i, label ->
                    FilterChip(
                        selected = (mask and (1 shl i)) != 0,
                        onClick = { mask = mask xor (1 shl i) },
                        label = { Text(label) }
                    )
                }
            }
            Text(
                "Tidak memilih hari = sekali saja pada jam berikutnya.",
                style = MaterialTheme.typography.bodySmall,
                color = TextMuted
            )

            Text("Langkah", style = MaterialTheme.typography.labelSmall, color = TextMuted)

            steps.forEachIndexed { i, step ->
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            "${i + 1}. ${StepSpecs.title(step.type)}",
                            style = MaterialTheme.typography.titleSmall
                        )
                        val summary = StepSpecs.summary(step, ::appLabel)
                        if (summary.isNotBlank()) {
                            Text(summary, style = MaterialTheme.typography.bodySmall, color = TextMuted)
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            if (StepSpecs.spec(step.type)?.fields?.isNotEmpty() == true) {
                                TextButton(onClick = { editIndex = i }) { Text("Ubah") }
                            }
                            TextButton(
                                enabled = i > 0,
                                onClick = {
                                    steps = steps.toMutableList().also { l ->
                                        val t = l[i]; l[i] = l[i - 1]; l[i - 1] = t
                                    }
                                }
                            ) { Text("▲") }
                            TextButton(
                                enabled = i < steps.size - 1,
                                onClick = {
                                    steps = steps.toMutableList().also { l ->
                                        val t = l[i]; l[i] = l[i + 1]; l[i + 1] = t
                                    }
                                }
                            ) { Text("▼") }
                            TextButton(onClick = {
                                steps = steps.toMutableList().also { it.removeAt(i) }
                            }) { Text("Hapus", color = Danger) }
                        }
                    }
                }
            }

            OutlinedButton(
                onClick = { picking = true },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
            ) { Text("Tambah langkah") }
        }
    }

    // pilih jenis langkah
    if (picking) {
        AlertDialog(
            onDismissRequest = { picking = false },
            title = { Text("Jenis langkah") },
            text = {
                LazyColumn {
                    items(StepSpecs.all) { spec ->
                        TextButton(
                            onClick = {
                                picking = false
                                if (spec.fields.isEmpty()) {
                                    steps = steps + Step(spec.type)
                                } else {
                                    newSpec = spec
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text(spec.title, modifier = Modifier.fillMaxWidth()) }
                    }
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = { picking = false }) { Text("Tutup") } }
        )
    }

    // isi parameter langkah baru
    newSpec?.let { spec ->
        StepEditDialog(
            spec = spec,
            initial = spec.fields.associate { it.key to it.default },
            onDismiss = { newSpec = null },
            onSave = { params ->
                steps = steps + Step(spec.type, params)
                newSpec = null
            }
        )
    }

    // ubah langkah yang ada
    if (editIndex in steps.indices) {
        val step = steps[editIndex]
        val spec = StepSpecs.spec(step.type)
        if (spec != null) {
            StepEditDialog(
                spec = spec,
                initial = spec.fields.associate { it.key to (step.params[it.key] ?: it.default) },
                onDismiss = { editIndex = -1 },
                onSave = { params ->
                    steps = steps.toMutableList().also { it[editIndex] = Step(step.type, params) }
                    editIndex = -1
                }
            )
        } else {
            editIndex = -1
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun StepEditDialog(
    spec: StepSpec,
    initial: Map<String, String>,
    onDismiss: () -> Unit,
    onSave: (Map<String, String>) -> Unit
) {
    val context = LocalContext.current
    var values by remember { mutableStateOf(initial) }
    var pickingApp by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(spec.title) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(spec.help, style = MaterialTheme.typography.bodySmall, color = TextMuted)
                spec.fields.forEach { f ->
                    val v = values[f.key].orEmpty()
                    when (f.kind) {
                        FieldKind.TEXT, FieldKind.MULTILINE, FieldKind.NUMBER -> OutlinedTextField(
                            value = v,
                            onValueChange = { nv ->
                                val cleaned = if (f.kind == FieldKind.NUMBER) nv.filter(Char::isDigit).take(6) else nv
                                values = values + (f.key to cleaned)
                            },
                            label = { Text(f.label) },
                            singleLine = f.kind != FieldKind.MULTILINE,
                            keyboardOptions = KeyboardOptions(
                                keyboardType = if (f.kind == FieldKind.NUMBER) KeyboardType.Number else KeyboardType.Text
                            ),
                            modifier = Modifier.fillMaxWidth()
                        )
                        FieldKind.CHOICE -> Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            f.choices.forEach { c ->
                                FilterChip(
                                    selected = v == c,
                                    onClick = { values = values + (f.key to c) },
                                    label = { Text(c) }
                                )
                            }
                        }
                        FieldKind.APP -> OutlinedButton(
                            onClick = { pickingApp = true },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(if (v.isBlank()) "Pilih aplikasi" else InstalledApps.label(context, v))
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = spec.fields.all { values[it.key].orEmpty().isNotBlank() },
                onClick = { onSave(values) }
            ) { Text("Simpan") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Batal") } }
    )

    if (pickingApp) {
        AppPickerDialog(
            onDismiss = { pickingApp = false },
            onPick = { pkg ->
                val key = spec.fields.firstOrNull { it.kind == FieldKind.APP }?.key
                if (key != null) values = values + (key to pkg)
                pickingApp = false
            }
        )
    }
}

@Composable
private fun AppPickerDialog(onDismiss: () -> Unit, onPick: (String) -> Unit) {
    val context = LocalContext.current
    val apps = remember { InstalledApps.list(context.packageManager) }
    var query by remember { mutableStateOf("") }
    val filtered = remember(query) {
        val q = query.trim().lowercase()
        if (q.isEmpty()) apps
        else apps.filter { it.first.lowercase().contains(q) || it.second.lowercase().contains(q) }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Pilih aplikasi") },
        text = {
            Column {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    label = { Text("Cari aplikasi") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                LazyColumn(modifier = Modifier.height(320.dp)) {
                    items(filtered) { (label, pkg) ->
                        TextButton(onClick = { onPick(pkg) }, modifier = Modifier.fillMaxWidth()) {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                Text(label, style = MaterialTheme.typography.bodyMedium)
                                Text(pkg, style = MaterialTheme.typography.bodySmall, color = TextMuted)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text("Tutup") } }
    )
}
