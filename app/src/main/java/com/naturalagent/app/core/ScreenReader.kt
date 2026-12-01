package com.naturalagent.app.core

import android.accessibilityservice.AccessibilityService
import android.graphics.Rect
import android.view.accessibility.AccessibilityNodeInfo
import org.json.JSONArray
import org.json.JSONObject

/**
 * Membaca hierarki UI jendela aktif.
 * - capture(): teks berindentasi untuk ditampilkan di UI aplikasi.
 * - captureTree(): JSON terstruktur untuk tool MCP get_screen_state.
 * Kedalaman dibatasi (default 100, dapat diubah di pengaturan).
 */
object ScreenReader {

    private const val MAX_NODES = 500

    fun capture(service: AccessibilityService, maxDepth: Int = 100): ScreenSnapshot {
        val root: AccessibilityNodeInfo = service.rootInActiveWindow
            ?: return ScreenSnapshot(
                summary = "tidak ada jendela aktif",
                tree = "(kosong)"
            )
        try {
            val sb = StringBuilder()
            val count = intArrayOf(0)
            walk(root, 0, maxDepth, count, sb)
            val summary = "${count[0]} elemen terbaca (batas kedalaman ${maxDepth})"
            return ScreenSnapshot(summary = summary, tree = sb.toString())
        } finally {
            root.recycle()
        }
    }

    /** Snapshot terstruktur. Node tak terlihat dan kolom sandi tidak dibocorkan isinya. */
    fun captureTree(service: AccessibilityService, maxDepth: Int): JSONObject {
        val dm = service.resources.displayMetrics
        val out = JSONObject()
        out.put("screen", JSONObject().put("width", dm.widthPixels).put("height", dm.heightPixels))
        val root = service.rootInActiveWindow
        if (root == null) {
            out.put("package", JSONObject.NULL)
            out.put("tree", JSONArray())
            out.put("note", "tidak ada jendela aktif")
            return out
        }
        try {
            val count = intArrayOf(0)
            val refs = HashMap<Int, NodeRef>()
            val pkg = root.packageName?.toString()
            val nodes = build(root, 0, maxDepth, count, pkg, emptyList(), refs)
            NodeRegistry.publish(refs)
            val arr = JSONArray()
            nodes.forEach { arr.put(it) }
            out.put("package", root.packageName?.toString() ?: JSONObject.NULL)
            out.put("depth_limit", maxDepth)
            out.put("node_count", count[0])
            out.put("truncated", count[0] >= MAX_NODES)
            out.put("tree", arr)
        } finally {
            root.recycle()
        }
        return out
    }

    private fun isInteresting(node: AccessibilityNodeInfo): Boolean =
        !node.text.isNullOrBlank() ||
            !node.contentDescription.isNullOrBlank() ||
            node.isClickable || node.isEditable || node.isScrollable || node.isCheckable

    private fun build(
        node: AccessibilityNodeInfo,
        depth: Int,
        maxDepth: Int,
        count: IntArray,
        pkg: String?,
        path: List<Int>,
        refs: MutableMap<Int, NodeRef>
    ): List<JSONObject> {
        if (count[0] >= MAX_NODES) return emptyList()
        if (!node.isVisibleToUser) return emptyList()
        val interesting = isInteresting(node)
        if (interesting) count[0]++
        val nid = count[0]

        val children = ArrayList<JSONObject>()
        if (depth < maxDepth) {
            for (i in 0 until node.childCount) {
                val child = node.getChild(i) ?: continue
                try {
                    children.addAll(build(child, depth + 1, maxDepth, count, pkg, path + i, refs))
                } finally {
                    child.recycle()
                }
            }
        }
        if (!interesting) return children

        val bounds = Rect()
        node.getBoundsInScreen(bounds)
        refs[nid] = NodeRef(
            pkg = pkg,
            path = path,
            className = node.className?.toString(),
            text = node.text?.toString(),
            desc = node.contentDescription?.toString(),
            bounds = Rect(bounds)
        )
        val obj = JSONObject()
        obj.put("nid", nid)
        obj.put("class", node.className?.toString()?.substringAfterLast('.') ?: "View")
        if (node.isPassword) {
            obj.put("text", "(kolom sandi — isi disembunyikan)")
        } else {
            node.text?.toString()?.takeIf { it.isNotBlank() }?.let { obj.put("text", it) }
        }
        node.contentDescription?.toString()?.takeIf { it.isNotBlank() }?.let { obj.put("desc", it) }
        node.viewIdResourceName?.let { obj.put("id", it) }
        obj.put(
            "bounds",
            JSONArray().put(bounds.left).put(bounds.top).put(bounds.right).put(bounds.bottom)
        )
        if (node.isClickable || node.isEditable || node.isScrollable) {
            obj.put("center", JSONArray().put(bounds.centerX()).put(bounds.centerY()))
        }
        if (node.isClickable) obj.put("clickable", true)
        if (node.isEditable) obj.put("editable", true)
        if (node.isScrollable) obj.put("scrollable", true)
        if (node.isFocused) obj.put("focused", true)
        if (node.isCheckable) obj.put("checked", node.isChecked)
        if (!node.isEnabled) obj.put("enabled", false)
        if (children.isNotEmpty()) {
            val arr = JSONArray()
            children.forEach { arr.put(it) }
            obj.put("children", arr)
        }
        return listOf(obj)
    }

    private fun walk(
        node: AccessibilityNodeInfo,
        depth: Int,
        maxDepth: Int,
        count: IntArray,
        sb: StringBuilder
    ) {
        if (count[0] >= MAX_NODES) return
        val label = describe(node)
        if (label.isNotBlank()) {
            sb.append("  ".repeat(depth.coerceAtMost(12)))
                .append(label)
                .append('\n')
            count[0]++
        }
        if (depth >= maxDepth) return
        val childCount = node.childCount
        for (i in 0 until childCount) {
            val child = node.getChild(i) ?: continue
            walk(child, depth + 1, maxDepth, count, sb)
            child.recycle()
        }
    }

    private fun describe(node: AccessibilityNodeInfo): String {
        val text = node.text?.toString()?.trim()
        val desc = node.contentDescription?.toString()?.trim()
        val cls = node.className?.toString()?.substringAfterLast('.') ?: "?"
        val bounds = Rect()
        node.getBoundsInScreen(bounds)
        val pos = if (bounds.width() > 0 || bounds.height() > 0) {
            " [${bounds.centerX()},${bounds.centerY()} ${bounds.width()}x${bounds.height()}]"
        } else {
            ""
        }
        val clickable = if (node.isClickable) " (klik)" else ""
        val editable = if (node.isEditable) " (input)" else ""
        val label = text ?: desc
        return when {
            label != null -> "$cls \"$label\"$clickable$editable$pos"
            node.isClickable || node.isEditable -> "$cls$clickable$editable$pos"
            else -> ""
        }
    }
}
