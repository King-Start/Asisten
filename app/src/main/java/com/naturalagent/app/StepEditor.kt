package com.naturalagent.app

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.naturalagent.app.automation.Automation
import com.naturalagent.app.automation.FieldKind
import com.naturalagent.app.automation.InstalledApps
import com.naturalagent.app.automation.Step
import com.naturalagent.app.automation.StepSpec
import com.naturalagent.app.automation.StepSpecs
import com.naturalagent.app.ui.AppCard
import com.naturalagent.app.ui.AppPickerDialog
import com.naturalagent.app.ui.EmojiBadge
import com.naturalagent.app.ui.PrimaryButton
import com.naturalagent.app.ui.ScreenScaffold
import com.naturalagent.app.ui.SecondaryButton
import com.naturalagent.app.ui.SectionLabel
import com.naturalagent.app.ui.theme.Danger
import com.naturalagent.app.ui.theme.TextMuted

/** Editor tugas kustom: susun langkah apa pun dari katalog langkah. */
@Composable
internal fun CustomEditor(
    initial: Automation,
    onCancel: () -> Unit,
    onSave: (Automation) -> Unit
) {
    val context = LocalContext.current
    var name by remember { mutableStateOf(initial.name) }
    var steps by remember { mutableStateOf(initial.steps) }
    val schedule = remember { ScheduleState(initial.hour, initial.minute, initial.daysMask, initial.enabled) }

    var picking by remember { mutableStateOf(false) }
    var newSpec by remember { mutableStateOf<StepSpec?>(null) }
    var editIndex by remember { mutableStateOf(-1) }

    fun appLabel(pkg: String) = InstalledApps.label(context, pkg)

    ScreenScaffold("Tugas kustom", "Susun langkah sendiri, dari aplikasi apa pun", onBack = onCancel) {
        OutlinedTextField(
            value = name,
            onValueChange = { name = it },
            label = { Text("Nama tugas") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        ScheduleSection(schedule)

        SectionLabel("Langkah")
        if (steps.isEmpty()) {
            Text("Belum ada langkah.", style = MaterialTheme.typography.bodySmall, color = TextMuted)
        }
        steps.forEachIndexed { i, step ->
            AppCard {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    EmojiBadge(StepSpecs.emoji(step.type))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("${i + 1}. ${StepSpecs.title(step.type)}", style = MaterialTheme.typography.titleSmall)
                        val summary = StepSpecs.summary(step, ::appLabel)
                        if (summary.isNotBlank()) {
                            Text(summary, style = MaterialTheme.typography.bodySmall, color = TextMuted)
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    if (StepSpecs.spec(step.type)?.fields?.isNotEmpty() == true) {
                        TextButton(onClick = { editIndex = i }) { Text("Ubah") }
                    }
                    TextButton(enabled = i > 0, onClick = {
                        steps = steps.toMutableList().also { l ->
                            val t = l[i]; l[i] = l[i - 1]; l[i - 1] = t
                        }
                    }) { Text("▲") }
                    TextButton(enabled = i < steps.size - 1, onClick = {
                        steps = steps.toMutableList().also { l ->
                            val t = l[i]; l[i] = l[i + 1]; l[i + 1] = t
                        }
                    }) { Text("▼") }
                    TextButton(onClick = { steps = steps.toMutableList().also { it.removeAt(i) } }) {
                        Text("Hapus", color = Danger)
                    }
                }
            }
        }

        SecondaryButton("＋ Tambah langkah", onClick = { picking = true })
        PrimaryButton("Simpan tugas", onClick = {
            when {
                name.isBlank() -> toast(context, "Isi nama tugas")
                steps.isEmpty() -> toast(context, "Tambahkan minimal satu langkah")
                else -> onSave(
                    initial.copy(
                        name = name.trim(),
                        kind = "custom",
                        enabled = schedule.enabled,
                        hour = schedule.hour,
                        minute = schedule.minute,
                        daysMask = schedule.mask,
                        steps = steps
                    )
                )
            }
        })
    }

    if (picking) {
        StepTypeDialog(
            onDismiss = { picking = false },
            onPick = { spec ->
                picking = false
                if (spec.fields.isEmpty()) steps = steps + Step(spec.type) else newSpec = spec
            }
        )
    }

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

/** Katalog langkah dikelompokkan per kategori. */
@Composable
private fun StepTypeDialog(onDismiss: () -> Unit, onPick: (StepSpec) -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Tambah langkah") },
        text = {
            LazyColumn {
                StepSpecs.categories.forEach { cat ->
                    item {
                        Text(cat.uppercase(), style = MaterialTheme.typography.labelSmall, color = TextMuted)
                    }
                    items(StepSpecs.all.filter { it.category == cat && !it.hidden }) { spec ->
                        TextButton(onClick = { onPick(spec) }, modifier = Modifier.fillMaxWidth()) {
                            Text("${spec.emoji}  ${spec.title}", modifier = Modifier.fillMaxWidth())
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text("Tutup") } }
    )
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
    var pickingKey by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("${spec.emoji}  ${spec.title}") },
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
                            label = { Text(if (f.optional) "${f.label} (opsional)" else f.label) },
                            singleLine = f.kind != FieldKind.MULTILINE,
                            keyboardOptions = KeyboardOptions(
                                keyboardType = if (f.kind == FieldKind.NUMBER) KeyboardType.Number else KeyboardType.Text
                            ),
                            modifier = Modifier.fillMaxWidth()
                        )
                        FieldKind.CHOICE -> Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(f.label, style = MaterialTheme.typography.labelSmall, color = TextMuted)
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                f.choices.forEach { c ->
                                    FilterChip(
                                        selected = v == c,
                                        onClick = { values = values + (f.key to c) },
                                        label = { Text(c) }
                                    )
                                }
                            }
                        }
                        FieldKind.APP -> Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            SecondaryButton(
                                text = if (v.isBlank()) "${f.label}: pilih" else InstalledApps.label(context, v),
                                onClick = { pickingKey = f.key }
                            )
                            if (f.optional && v.isNotBlank()) {
                                TextButton(onClick = { values = values + (f.key to "") }) { Text("Tanpa aplikasi") }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = spec.fields.all { it.optional || values[it.key].orEmpty().isNotBlank() },
                onClick = { onSave(values) }
            ) { Text("Simpan") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Batal") } }
    )

    val key = pickingKey
    if (key != null) {
        AppPickerDialog(
            onDismiss = { pickingKey = null },
            onPick = { pkg ->
                values = values + (key to pkg)
                pickingKey = null
            }
        )
    }
}
