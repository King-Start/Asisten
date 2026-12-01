package com.naturalagent.app.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.naturalagent.app.automation.InstalledApps
import com.naturalagent.app.ui.theme.Accent
import com.naturalagent.app.ui.theme.TextMuted

/** Tombol yang menampilkan aplikasi terpilih dan membuka pemilih aplikasi. */
@Composable
fun AppField(title: String, pkg: String, onPick: (String) -> Unit) {
    val context = LocalContext.current
    var open by remember { mutableStateOf(false) }
    SecondaryButton(
        text = if (pkg.isBlank()) "Pilih aplikasi" else "$title: ${InstalledApps.label(context, pkg)}",
        onClick = { open = true }
    )
    if (open) {
        AppPickerDialog(
            onDismiss = { open = false },
            onPick = {
                onPick(it)
                open = false
            }
        )
    }
}

/** Daftar aplikasi dengan pencarian; aplikasi chat/sosial populer yang terpasang diletakkan di atas. */
@Composable
fun AppPickerDialog(onDismiss: () -> Unit, onPick: (String) -> Unit) {
    val context = LocalContext.current
    val pm = context.packageManager
    val apps = remember { InstalledApps.list(pm) }
    val popular = remember { InstalledApps.installedKnown(pm).distinctBy { it.second } }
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
                LazyColumn(modifier = Modifier.height(340.dp)) {
                    if (query.isBlank() && popular.isNotEmpty()) {
                        item { Text("Populer", style = MaterialTheme.typography.labelSmall, color = Accent) }
                        items(popular) { (label, pkg) -> AppRow(label, pkg, onPick) }
                        item { Text("Semua aplikasi", style = MaterialTheme.typography.labelSmall, color = TextMuted) }
                    }
                    items(filtered) { (label, pkg) -> AppRow(label, pkg, onPick) }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text("Tutup") } }
    )
}

@Composable
private fun AppRow(label: String, pkg: String, onPick: (String) -> Unit) {
    TextButton(onClick = { onPick(pkg) }, modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Text(label, style = MaterialTheme.typography.bodyMedium)
            Text(pkg, style = MaterialTheme.typography.bodySmall, color = TextMuted)
        }
    }
}
