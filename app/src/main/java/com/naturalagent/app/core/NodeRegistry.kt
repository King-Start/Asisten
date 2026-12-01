package com.naturalagent.app.core

import android.graphics.Rect

/**
 * Referensi ke elemen layar tanpa menyimpan AccessibilityNodeInfo (yang cepat basi):
 * hanya jalur indeks anak dari akar + ciri untuk verifikasi saat dipakai.
 */
class NodeRef(
    val pkg: String?,
    val path: List<Int>,
    val className: String?,
    val text: String?,
    val desc: String?,
    val bounds: Rect
)

/** nid -> NodeRef dari get_screen_state terakhir. Berlaku sampai layar dibaca lagi. */
object NodeRegistry {
    @Volatile
    private var refs: Map<Int, NodeRef> = emptyMap()

    fun publish(map: Map<Int, NodeRef>) {
        refs = map
    }

    fun get(nid: Int): NodeRef? = refs[nid]
}
