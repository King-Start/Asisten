package com.naturalagent.app.automation

import android.content.Context
import android.content.Intent
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat

/** Publishes each saved task as a dynamic system shortcut that Assistant-capable launchers may expose. */
object AutomationShortcuts {
    const val EXTRA_TASK_ID = "com.naturalagent.app.extra.AUTOMATION_ID"

    fun sync(context: Context) {
        runCatching {
            val app = context.applicationContext
            val maxCount = ShortcutManagerCompat.getMaxShortcutCountPerActivity(app)
            if (maxCount <= 0) return
            val shortcuts = AutomationStore.all(app)
                .sortedBy { it.name.lowercase() }
                .take(maxCount)
                .mapIndexed { index, task ->
                    val label = task.name.ifBlank { "Tugas ${index + 1}" }.take(25)
                    val intent = Intent(app, AutomationVoiceActivity::class.java)
                        .setAction(ACTION_RUN_TASK)
                        .putExtra(EXTRA_TASK_ID, task.id)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                    ShortcutInfoCompat.Builder(app, "naturalagent-task-${task.id}")
                        .setShortLabel(label)
                        .setLongLabel("Jalankan tugas ${task.name.ifBlank { label }} di NaturalAgent")
                        .setIntent(intent)
                        .setLongLived(true)
                        .setRank(index)
                        .build()
                }
            ShortcutManagerCompat.setDynamicShortcuts(app, shortcuts)
        }
    }

    private const val ACTION_RUN_TASK = "com.naturalagent.app.action.RUN_SHORTCUT_TASK"
}

/** Internal target of published shortcuts. It accepts only a stored task id and never a free-form command. */
class AutomationVoiceActivity : android.app.Activity() {
    override fun onCreate(savedInstanceState: android.os.Bundle?) {
        super.onCreate(savedInstanceState)
        val id = intent.getStringExtra(AutomationShortcuts.EXTRA_TASK_ID)
        if (!id.isNullOrBlank() && AutomationStore.get(applicationContext, id) != null) {
            AutomationRunner.runAsync(applicationContext, id)
        }
        finish()
    }
}
