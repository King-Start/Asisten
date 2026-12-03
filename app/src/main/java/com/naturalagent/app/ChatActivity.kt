package com.naturalagent.app

import android.Manifest
import android.content.Intent
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.naturalagent.app.agent.ChatMessage
import com.naturalagent.app.agent.ChatStore
import com.naturalagent.app.agent.Role
import com.naturalagent.app.agent.RunStatus
import com.naturalagent.app.agent.Source
import com.naturalagent.app.agent.StepInfo
import com.naturalagent.app.core.AIConfig
import com.naturalagent.app.core.AgentPrefs
import com.naturalagent.app.core.AppLog
import com.naturalagent.app.core.QuickActionStore
import com.naturalagent.app.service.FloatingOverlay
import com.naturalagent.app.ui.CompactButton
import com.naturalagent.app.ui.GlassCard
import com.naturalagent.app.ui.GlowSwitch
import com.naturalagent.app.ui.SecondaryButton
import com.naturalagent.app.ui.paperBackground
import com.naturalagent.app.ui.sketchBox
import com.naturalagent.app.ui.theme.AgentkuTheme
import com.naturalagent.app.ui.theme.Bg
import com.naturalagent.app.ui.theme.Danger
import com.naturalagent.app.ui.theme.Glass
import com.naturalagent.app.ui.theme.TextMuted
import com.naturalagent.app.ui.theme.TextPrimary
import com.naturalagent.app.ui.theme.TextSoft
import com.naturalagent.app.ui.theme.Warning

class ChatActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        AppLog.init(this)
        setContent {
            AgentkuTheme {
                ChatScreen(openSettings = { route ->
                    startActivity(Intent(this, SettingsActivity::class.java).putExtra("route", route))
                })
            }
        }
    }

    override fun onResume() {
        super.onResume()
        ChatStore.chatVisible = true
    }

    override fun onPause() {
        ChatStore.chatVisible = false
        super.onPause()
    }
}

private val Ink = TextPrimary

@Composable
fun ChatScreen(openSettings: (String?) -> Unit) {
    val context = LocalContext.current
    val prefs = remember { AgentPrefs(context) }
    val ai = remember { AIConfig(context) }
    val messages by ChatStore.messages.collectAsStateWithLifecycle()
    val running by ChatStore.running.collectAsStateWithLifecycle()
    val confirm by ChatStore.confirm.collectAsStateWithLifecycle()

    var input by remember { mutableStateOf("") }
    var floating by remember { mutableStateOf(prefs.floatingEnabled) }
    var navMenu by remember { mutableStateOf(false) }
    var moreMenu by remember { mutableStateOf(false) }
    var listening by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()

    val last = messages.lastOrNull()
    LaunchedEffect(messages.size, last?.steps?.size, last?.text, last?.status) {
        if (messages.isNotEmpty()) listState.animateScrollToItem(messages.lastIndex)
    }

    // ── suara (pengenalan ucapan bawaan Google/Android) ──
    val recognizer = remember {
        if (SpeechRecognizer.isRecognitionAvailable(context)) SpeechRecognizer.createSpeechRecognizer(context) else null
    }
    DisposableEffect(Unit) { onDispose { recognizer?.destroy() } }

    fun startListening() {
        val r = recognizer
        if (r == null) {
            Toast.makeText(context, "Pengenalan suara tidak tersedia di perangkat ini", Toast.LENGTH_SHORT).show()
            return
        }
        r.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {}
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(rmsdB: Float) {}
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() {}
            override fun onError(error: Int) { listening = false }
            override fun onEvent(eventType: Int, params: Bundle?) {}
            override fun onPartialResults(partialResults: Bundle?) {
                partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()?.let { input = it }
            }
            override fun onResults(results: Bundle?) {
                listening = false
                results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()?.let { input = it }
            }
        })
        val i = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            .putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
        listening = true
        r.startListening(i)
    }

    val micPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (ok) startListening() else Toast.makeText(context, "Izin mikrofon ditolak", Toast.LENGTH_SHORT).show()
    }

    fun onMic() {
        if (listening) { recognizer?.stopListening(); listening = false; return }
        val granted = androidx.core.content.ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
            android.content.pm.PackageManager.PERMISSION_GRANTED
        if (granted) startListening() else micPermission.launch(Manifest.permission.RECORD_AUDIO)
    }

    fun send() {
        if (input.isBlank()) return
        ChatStore.send(context, input, Source.CHAT)
        input = ""
    }

    CompositionLocalProvider(LocalContentColor provides TextPrimary) {
        Box(Modifier.fillMaxSize().paperBackground()) {
            Column(Modifier.fillMaxSize().systemBarsPadding().imePadding()) {
                // ── header ──
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box {
                        Text(
                            "☰", fontSize = 22.sp,
                            modifier = Modifier.clip(CircleShape).clickable { navMenu = true }.padding(12.dp)
                        )
                        DropdownMenu(expanded = navMenu, onDismissRequest = { navMenu = false }) {
                            DropdownMenuItem(text = { Text("Aksi Cepat") }, onClick = { navMenu = false; openSettings("quick") })
                            DropdownMenuItem(text = { Text("Pengaturan") }, onClick = { navMenu = false; openSettings(null) })
                            DropdownMenuItem(text = { Text("Orientasi") }, onClick = { navMenu = false; openSettings("onboarding") })
                            DropdownMenuItem(text = { Text("Beranda") }, onClick = {
                                navMenu = false
                                context.startActivity(Intent(context, MainActivity::class.java))
                            })
                        }
                    }
                    Text("agentku", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(start = 4.dp, end = 12.dp))
                    GlowSwitch(checked = floating, onCheckedChange = { on ->
                        if (on) {
                            val shown = FloatingOverlay.showBubble(context)
                            if (!shown) {
                                Toast.makeText(context, "Aktifkan layanan aksesibilitas dulu", Toast.LENGTH_SHORT).show()
                            } else {
                                floating = true; prefs.floatingEnabled = true
                            }
                        } else {
                            floating = false; prefs.floatingEnabled = false
                            FloatingOverlay.hideBubble()
                        }
                    })
                    Box(Modifier.weight(1f))
                    Box {
                        Text(
                            "⋮", fontSize = 22.sp,
                            modifier = Modifier.clip(CircleShape).clickable { moreMenu = true }.padding(horizontal = 16.dp, vertical = 10.dp)
                        )
                        DropdownMenu(expanded = moreMenu, onDismissRequest = { moreMenu = false }) {
                            DropdownMenuItem(text = { Text("Hapus obrolan") }, onClick = { moreMenu = false; ChatStore.clear() })
                            DropdownMenuItem(text = { Text("Laporkan") }, onClick = { moreMenu = false; openSettings("diagnostics") })
                        }
                    }
                }

                if (!ai.isEnabled || !ai.hasApiKey()) {
                    Box(Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
                        GlassCard {
                            Text(
                                "AI belum diatur. Isi API key dan nyalakan integrasi AI agar agen bisa bekerja.",
                                style = MaterialTheme.typography.bodySmall, color = TextMuted
                            )
                            CompactButton("Buka Mode Aplikasi", onClick = { openSettings("appmode") })
                        }
                    }
                }

                // ── pesan ──
                LazyColumn(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    state = listState,
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    if (messages.isEmpty()) {
                        item {
                            EmptyChat(onPick = { ChatStore.send(context, it, Source.CHAT) })
                        }
                    }
                    items(messages, key = { it.id }) { m -> MessageView(m) }
                }

                // ── input ──
                Row(
                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(22.dp))
                            .background(Glass)
                            .drawBehind { sketchBox(Ink, 22.dp.toPx(), seed = 91, width = 1.6.dp.toPx()) }
                            .padding(horizontal = 18.dp, vertical = 14.dp)
                    ) {
                        BasicTextField(
                            value = input,
                            onValueChange = { input = it },
                            maxLines = 4,
                            textStyle = TextStyle(color = TextPrimary, fontSize = 15.sp),
                            cursorBrush = SolidColor(Ink),
                            modifier = Modifier.fillMaxWidth(),
                            decorationBox = { inner ->
                                if (input.isEmpty()) Text("Apa yang kita kerjakan?", color = TextSoft, fontSize = 15.sp)
                                inner()
                            }
                        )
                    }
                    RoundButton(filled = listening, onClick = { onMic() }) { tint -> MicGlyph(tint) }
                    RoundButton(filled = true, onClick = { if (running) ChatStore.stop() else send() }) { tint ->
                        if (running) StopGlyph(tint) else SendGlyph(tint)
                    }
                }
            }
        }

        confirm?.let { req ->
            AlertDialog(
                onDismissRequest = { ChatStore.resolveConfirm(false) },
                title = { Text("Izinkan aksi ini?") },
                text = { Text("${req.tool}\n${req.args.take(300)}", fontFamily = FontFamily.Monospace, fontSize = 13.sp) },
                confirmButton = { TextButton(onClick = { ChatStore.resolveConfirm(true) }) { Text("Izinkan") } },
                dismissButton = { TextButton(onClick = { ChatStore.resolveConfirm(false) }) { Text("Tolak") } }
            )
        }
    }
}

@Composable
private fun EmptyChat(onPick: (String) -> Unit) {
    val context = LocalContext.current
    val actions = remember { QuickActionStore(context).list().take(4) }
    Column(
        modifier = Modifier.fillMaxWidth().padding(top = 32.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text("Mau dikerjakan apa?", style = MaterialTheme.typography.titleLarge)
        Text(
            "Ketik atau ucapkan tugasnya. Agen akan membaca layar dan mengoperasikan ponsel untukmu.",
            style = MaterialTheme.typography.bodyMedium, color = TextMuted
        )
        Box(Modifier.size(8.dp))
        actions.forEach { a -> SecondaryButton(a.title, onClick = { onPick(a.prompt) }) }
    }
}

@Composable
private fun MessageView(m: ChatMessage) {
    if (m.role == Role.USER) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            Box(
                modifier = Modifier
                    .widthIn(max = 300.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(Glass)
                    .drawBehind { sketchBox(Ink, 18.dp.toPx(), seed = 5, width = 1.5.dp.toPx()) }
                    .padding(horizontal = 16.dp, vertical = 12.dp)
            ) { Text(m.text, style = MaterialTheme.typography.bodyMedium) }
        }
        return
    }
    var open by remember(m.id) { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (m.steps.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .drawBehind { sketchBox(Ink, 10.dp.toPx(), seed = 8, width = 1.2.dp.toPx()) }
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(Modifier.size(8.dp).background(Ink, CircleShape))
                Text("Kontrol perangkat", style = MaterialTheme.typography.labelMedium)
            }
        }
        if (m.text.isNotBlank()) {
            if (m.status == RunStatus.ERROR) {
                Box(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
                        .drawBehind { sketchBox(Danger, 16.dp.toPx(), seed = 12, width = 1.6.dp.toPx()) }
                        .padding(14.dp)
                ) { Text(m.text, color = Danger, style = MaterialTheme.typography.bodyMedium) }
            } else {
                Text(m.text, style = MaterialTheme.typography.bodyMedium)
            }
        } else if (m.status == RunStatus.RUNNING && m.steps.isEmpty()) {
            Text("Berpikir…", color = TextSoft, style = MaterialTheme.typography.bodyMedium)
        }
        if (m.status == RunStatus.STOPPED) {
            Box(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
                    .drawBehind { sketchBox(Warning, 16.dp.toPx(), seed = 15, width = 1.8.dp.toPx()) }
                    .padding(14.dp)
            ) { Text("Tugas dihentikan", style = MaterialTheme.typography.bodyMedium) }
        }
        if (m.status == RunStatus.RUNNING && m.steps.isNotEmpty()) {
            Text("Sedang bekerja…", color = TextSoft, style = MaterialTheme.typography.labelMedium)
        }
        if (m.steps.isNotEmpty()) {
            Text(
                "${m.steps.size} aksi ${if (open) "⌃" else "⌄"}",
                style = MaterialTheme.typography.labelMedium, color = TextMuted,
                modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable { open = !open }.padding(vertical = 4.dp, horizontal = 2.dp)
            )
            if (open) m.steps.forEach { StepRow(it) }
        }
    }
}

@Composable
private fun StepRow(s: StepInfo) {
    Column(Modifier.fillMaxWidth().padding(start = 8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(s.name, fontFamily = FontFamily.Monospace, fontSize = 12.sp, color = TextPrimary)
            if (s.isError) Text("gagal", fontSize = 12.sp, color = Danger)
            if (s.result == null) Text("…", fontSize = 12.sp, color = TextSoft)
        }
        if (s.args != "{}") Text(s.args.take(140), fontFamily = FontFamily.Monospace, fontSize = 11.sp, color = TextSoft)
        s.result?.let { Text(it.take(160), fontSize = 12.sp, color = TextMuted) }
    }
}

@Composable
private fun RoundButton(filled: Boolean, onClick: () -> Unit, glyph: @Composable (Color) -> Unit) {
    Box(
        modifier = Modifier
            .size(46.dp)
            .clip(CircleShape)
            .background(if (filled) Ink else Color.Transparent)
            .drawBehind { sketchBox(Ink, size.height, seed = 33, width = 1.6.dp.toPx()) }
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) { glyph(if (filled) Bg else Ink) }
}

@Composable
private fun MicGlyph(tint: Color) {
    Canvas(Modifier.size(22.dp)) {
        val w = size.width
        val sw = 1.8.dp.toPx()
        drawRoundRect(tint, Offset(w * 0.36f, w * 0.08f), Size(w * 0.28f, w * 0.5f),
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(w * 0.14f), style = Stroke(sw))
        drawArc(tint, 0f, 180f, false, Offset(w * 0.22f, w * 0.3f), Size(w * 0.56f, w * 0.4f), style = Stroke(sw, cap = StrokeCap.Round))
        drawLine(tint, Offset(w * 0.5f, w * 0.7f), Offset(w * 0.5f, w * 0.92f), strokeWidth = sw, cap = StrokeCap.Round)
    }
}

@Composable
private fun SendGlyph(tint: Color) {
    Canvas(Modifier.size(20.dp)) {
        val w = size.width
        val sw = 2.2.dp.toPx()
        drawLine(tint, Offset(w * 0.5f, w * 0.88f), Offset(w * 0.5f, w * 0.14f), strokeWidth = sw, cap = StrokeCap.Round)
        drawLine(tint, Offset(w * 0.5f, w * 0.14f), Offset(w * 0.2f, w * 0.44f), strokeWidth = sw, cap = StrokeCap.Round)
        drawLine(tint, Offset(w * 0.5f, w * 0.14f), Offset(w * 0.8f, w * 0.44f), strokeWidth = sw, cap = StrokeCap.Round)
    }
}

@Composable
private fun StopGlyph(tint: Color) {
    Canvas(Modifier.size(16.dp)) {
        drawRoundRect(tint, Offset.Zero, size, cornerRadius = androidx.compose.ui.geometry.CornerRadius(3.dp.toPx()))
    }
}
