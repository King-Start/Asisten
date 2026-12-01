package com.naturalagent.app.autoreply

import android.app.Notification
import android.app.PendingIntent
import android.app.RemoteInput
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.service.notification.StatusBarNotification
import androidx.core.app.NotificationCompat
import com.naturalagent.app.automation.AutomationRunner
import com.naturalagent.app.core.AgentActions
import com.naturalagent.app.core.AgentState
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.Random
import java.util.concurrent.Executors

/**
 * Membalas pesan masuk sesuai aturan. Tidak memakai AI: hanya pencocokan pengirim/kata kunci/waktu.
 * Jalur utama: tombol "Balas" pada notifikasi (RemoteInput). Cadangan (opsional): buka chat lewat UI.
 */
object AutoReplyEngine {

    private class Incoming(
        val sender: String,
        val text: String,
        val isGroup: Boolean,
        val fromSelf: Boolean
    )

    private val executor = Executors.newSingleThreadExecutor()
    private val random = Random()

    fun onPosted(ctx: Context, sbn: StatusBarNotification) {
        val app = ctx.applicationContext
        if (sbn.packageName == app.packageName) return
        val n = sbn.notification ?: return
        if ((n.flags and Notification.FLAG_GROUP_SUMMARY) != 0) return
        if ((n.flags and Notification.FLAG_ONGOING_EVENT) != 0) return

        val rules = AutoReplyStore.all(app).filter { it.enabled && sbn.packageName in it.packages }
        if (rules.isEmpty()) return
        val msg = parse(n) ?: return

        for (rule in rules) {
            if (!matches(app, rule, msg)) continue
            if (!cooldownOk(app, rule, msg.sender)) continue
            markCooldown(app, rule, msg.sender) // tandai sekarang agar notifikasi ganda tidak membalas dua kali
            executor.execute {
                try {
                    respond(app, rule, sbn, msg)
                } catch (e: Exception) {
                    AgentState.addLog("auto-balas gagal: ${e.message ?: e.javaClass.simpleName}")
                }
            }
            return // satu aturan per notifikasi
        }
    }

    // ---------- membaca notifikasi ----------

    private fun parse(n: Notification): Incoming? {
        val extras = n.extras ?: return null
        val style = NotificationCompat.MessagingStyle.extractMessagingStyleFromNotification(n)
        if (style != null) {
            val last = style.messages.lastOrNull() ?: return null
            val personName = last.person?.name?.toString().orEmpty()
            val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
            val conversation = style.conversationTitle?.toString().orEmpty()
            val sender = if (style.isGroupConversation) conversation.ifBlank { title }
            else personName.ifBlank { conversation.ifBlank { title } }
            return Incoming(sender, last.text?.toString().orEmpty(), style.isGroupConversation, last.person == null)
        }
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
        val text = (extras.getCharSequence(Notification.EXTRA_TEXT)
            ?: extras.getCharSequence(Notification.EXTRA_BIG_TEXT))?.toString().orEmpty()
        if (title.isBlank() && text.isBlank()) return null
        return Incoming(title, text, extras.getBoolean(Notification.EXTRA_IS_GROUP_CONVERSATION, false), false)
    }

    // ---------- pencocokan ----------

    private fun tokens(s: String): List<String> =
        s.split(',', '\n').map { it.trim() }.filter { it.isNotEmpty() }

    private fun matches(app: Context, r: AutoReplyRule, m: Incoming): Boolean {
        if (m.fromSelf) return false
        if (m.isGroup && !r.includeGroups) return false
        if (m.text.isBlank()) return false
        if (r.senders.isNotBlank() && tokens(r.senders).none { m.sender.contains(it, ignoreCase = true) }) return false
        if (r.keywords.isNotBlank() && tokens(r.keywords).none { m.text.contains(it, ignoreCase = true) }) return false
        return when (r.mode) {
            1 -> !(app.getSystemService(Context.POWER_SERVICE) as PowerManager).isInteractive
            2 -> inWindow(r.fromMin, r.toMin)
            else -> true
        }
    }

    private fun inWindow(from: Int, to: Int): Boolean {
        val cal = Calendar.getInstance()
        val now = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
        return if (from <= to) now in from until to else now >= from || now < to
    }

    // ---------- jeda antar balasan ----------

    private fun prefs(app: Context) = app.getSharedPreferences("autoreply_state", Context.MODE_PRIVATE)

    private fun key(rule: AutoReplyRule, sender: String) = "${rule.id}|${sender.lowercase(Locale.ROOT)}"

    private fun cooldownOk(app: Context, rule: AutoReplyRule, sender: String): Boolean {
        val last = prefs(app).getLong(key(rule, sender), 0L)
        return System.currentTimeMillis() - last >= rule.cooldownMin.coerceAtLeast(1) * 60_000L
    }

    private fun markCooldown(app: Context, rule: AutoReplyRule, sender: String) {
        prefs(app).edit().putLong(key(rule, sender), System.currentTimeMillis()).apply()
    }

    // ---------- membalas ----------

    private fun respond(app: Context, rule: AutoReplyRule, sbn: StatusBarNotification, msg: Incoming) {
        val text = rule.reply
            .replace("{nama}", msg.sender)
            .replace("{jam}", SimpleDateFormat("HH:mm", Locale.US).format(Date()))
        val wait = rule.delaySec.coerceIn(0, 60) * 1000L + random.nextInt(1500)
        if (wait > 0) Thread.sleep(wait)

        val n = sbn.notification
        val sent = sendInline(app, n, text)
        if (sent) {
            done(app, rule, msg, "balasan terkirim")
            return
        }
        if (!rule.fallbackUi) {
            AgentState.addLog("auto-balas: ${sbn.packageName} tidak punya tombol balas di notifikasi (aktifkan cadangan lewat layar)")
            return
        }
        AutomationRunner.submit {
            if (uiReply(app, n, text)) done(app, rule, msg, "balasan terkirim lewat layar")
            else AgentState.addLog("auto-balas: gagal membalas ${msg.sender} lewat layar")
        }
    }

    private fun done(app: Context, rule: AutoReplyRule, msg: Incoming, how: String) {
        AutoReplyStore.bump(app, rule.id, System.currentTimeMillis())
        AgentState.addLog("auto-balas \"${rule.name}\" → ${msg.sender}: $how")
    }

    private fun sendInline(app: Context, n: Notification, text: String): Boolean {
        val actions = n.actions ?: return false
        val withInput = actions.filter { !it.remoteInputs.isNullOrEmpty() }
        val action = withInput.firstOrNull {
            Build.VERSION.SDK_INT >= 28 && it.semanticAction == Notification.Action.SEMANTIC_ACTION_REPLY
        } ?: withInput.firstOrNull() ?: return false

        val inputs = action.remoteInputs
        val results = Bundle()
        inputs.forEach { results.putCharSequence(it.resultKey, text) }
        val intent = Intent()
        RemoteInput.addResultsToIntent(inputs, intent, results)
        if (Build.VERSION.SDK_INT >= 28) {
            RemoteInput.setResultsSource(intent, RemoteInput.SOURCE_FREE_FORM_INPUT)
        }
        return try {
            action.actionIntent.send(app, 0, intent)
            true
        } catch (e: PendingIntent.CanceledException) {
            false
        }
    }

    /** Cadangan: buka percakapan dari notifikasi, ketik, lalu kirim lewat layar. */
    private fun uiReply(app: Context, n: Notification, text: String): Boolean {
        val content = n.contentIntent ?: return false
        val svc = AutomationRunner.waitForService(10_000L) ?: return false
        if (AutomationRunner.prepareDevice(app, svc) != null) return false
        try {
            content.send()
        } catch (e: PendingIntent.CanceledException) {
            return false
        }
        AgentActions.awaitScreenChange(svc, 5000)
        Thread.sleep(1200)
        if (AutomationRunner.retry(6000) { AgentActions.focusInput(svc) }.isError) return false
        if (AutomationRunner.retry(4000) { AgentActions.typeText(svc, text, false) }.isError) return false
        val send = AutomationRunner.retry(6000) { AgentActions.clickTextAny(svc, "Kirim|Send", 0, true, false) }
        if (send.isError && AgentActions.submitText(svc).isError) return false
        Thread.sleep(800)
        return true
    }
}
