package com.naturalagent.app.automation

import android.content.Context
import org.json.JSONArray
import java.io.File

/** Penyimpanan otomasi sebagai satu file JSON di folder privat aplikasi. */
object AutomationStore {

    private const val FILE = "automations.json"
    private val lock = Any()

    fun all(context: Context): List<Automation> = synchronized(lock) { read(context) }

    fun get(context: Context, id: String): Automation? = all(context).firstOrNull { it.id == id }

    fun save(context: Context, automation: Automation) {
        synchronized(lock) {
            val list = read(context)
            val idx = list.indexOfFirst { it.id == automation.id }
            if (idx >= 0) list[idx] = automation else list.add(automation)
            write(context, list)
        }
        AutomationShortcuts.sync(context)
    }

    fun delete(context: Context, id: String) {
        synchronized(lock) {
            val list = read(context)
            list.removeAll { it.id == id }
            write(context, list)
        }
        AutomationShortcuts.sync(context)
    }

    fun setEnabled(context: Context, id: String, enabled: Boolean) = synchronized(lock) {
        val list = read(context)
        val idx = list.indexOfFirst { it.id == id }
        if (idx >= 0) {
            list[idx] = list[idx].copy(enabled = enabled)
            write(context, list)
        }
    }

    fun recordRun(context: Context, id: String, at: Long, status: String) = synchronized(lock) {
        val list = read(context)
        val idx = list.indexOfFirst { it.id == id }
        if (idx >= 0) {
            list[idx] = list[idx].copy(lastRunAt = at, lastStatus = status)
            write(context, list)
        }
    }

    private fun read(context: Context): MutableList<Automation> {
        val f = File(context.filesDir, FILE)
        if (!f.exists()) return mutableListOf()
        return try {
            val arr = JSONArray(f.readText())
            (0 until arr.length()).map { Automation.fromJson(arr.getJSONObject(it)) }.toMutableList()
        } catch (e: Exception) {
            mutableListOf()
        }
    }

    private fun write(context: Context, list: List<Automation>) {
        val arr = JSONArray()
        list.forEach { arr.put(it.toJson()) }
        val tmp = File(context.filesDir, "$FILE.tmp")
        tmp.writeText(arr.toString())
        tmp.renameTo(File(context.filesDir, FILE))
    }
}
