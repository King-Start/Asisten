package com.naturalagent.app.automation

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import androidx.core.content.FileProvider
import java.io.File
import java.io.FileInputStream
import java.util.Locale
import java.util.UUID

/**
 * Creates safe ACTION_SEND intents for media shares. All media is copied to app cache and
 * re-exposed through FileProvider, avoiding file:// URI failures and missing URI grants in
 * receiving apps (including TikTok).
 */
object MediaShareHelper {

    data class ShareIntent(val intent: Intent, val sharedUri: Uri?)

    fun build(
        context: Context,
        targetPackage: String,
        caption: String,
        source: String?,
        requestedMime: String?
    ): ShareIntent {
        val app = context.applicationContext
        val intent = Intent(Intent.ACTION_SEND)
            .setPackage(targetPackage)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)

        if (source.isNullOrBlank()) {
            intent.type = "text/plain"
            if (caption.isNotBlank()) {
                copyCaption(app, caption)
                intent.putExtra(Intent.EXTRA_TEXT, caption)
            }
            return ShareIntent(intent, null)
        }

        val uri = stageAsFileProviderUri(app, source)
        val inferred = mimeFromName(uri.lastPathSegment.orEmpty())
        val mime = requestedMime?.trim()?.takeIf { it.isNotEmpty() && it != "*/*" }
            ?: inferred ?: "application/octet-stream"
        intent.type = mime
        intent.putExtra(Intent.EXTRA_STREAM, uri)
        intent.clipData = ClipData.newUri(app.contentResolver, "Media untuk dibagikan", uri)
        if (caption.isNotBlank()) {
            copyCaption(app, caption)
            intent.putExtra(Intent.EXTRA_TEXT, caption)
        }
        return ShareIntent(intent, uri)
    }

    private fun stageAsFileProviderUri(context: Context, source: String): Uri {
        val inputUri = runCatching { Uri.parse(source) }.getOrNull()
        val displayName = when {
            inputUri?.scheme.equals("content", ignoreCase = true) -> queryDisplayName(context, inputUri!!)
            inputUri?.scheme.equals("file", ignoreCase = true) -> inputUri?.lastPathSegment
            else -> File(source).name
        }.orEmpty().ifBlank { "shared-media" }
        val safeName = displayName.substringAfterLast('/').replace(Regex("[^A-Za-z0-9._-]"), "_")
            .takeLast(100).ifBlank { "shared-media" }
        val directory = File(context.cacheDir, "shared_media").apply { mkdirs() }
        directory.listFiles()?.filter { System.currentTimeMillis() - it.lastModified() > CACHE_TTL_MS }
            ?.forEach { runCatching { it.delete() } }
        val destination = File(directory, "${UUID.randomUUID()}_$safeName")

        val stream = when {
            inputUri?.scheme.equals("content", ignoreCase = true) ->
                context.contentResolver.openInputStream(inputUri!!)
                    ?: throw IllegalArgumentException("berkas content:// tidak dapat dibaca")
            inputUri?.scheme.equals("file", ignoreCase = true) -> {
                val file = File(inputUri?.path ?: throw IllegalArgumentException("path media kosong"))
                if (!file.isFile || !file.canRead()) throw IllegalArgumentException("berkas media tidak dapat dibaca")
                FileInputStream(file)
            }
            else -> {
                val file = File(source)
                if (!file.isFile || !file.canRead()) throw IllegalArgumentException("URI/path media tidak valid")
                FileInputStream(file)
            }
        }
        stream.use { input -> destination.outputStream().buffered().use { output -> input.copyTo(output) } }
        if (destination.length() == 0L) {
            destination.delete()
            throw IllegalArgumentException("berkas media kosong")
        }
        return FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", destination)
    }

    private fun queryDisplayName(context: Context, uri: Uri): String? = runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME))
                else null
            }
    }.getOrNull()

    private fun mimeFromName(name: String): String? = when (name.substringAfterLast('.', "").lowercase(Locale.ROOT)) {
        "jpg", "jpeg" -> "image/jpeg"
        "png" -> "image/png"
        "webp" -> "image/webp"
        "gif" -> "image/gif"
        "mp4", "m4v" -> "video/mp4"
        "mov" -> "video/quicktime"
        "3gp" -> "video/3gpp"
        "mkv" -> "video/x-matroska"
        "mp3" -> "audio/mpeg"
        "m4a" -> "audio/mp4"
        else -> null
    }

    private fun copyCaption(context: Context, caption: String) {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText("Caption", caption))
    }

    private const val CACHE_TTL_MS = 24 * 60 * 60 * 1000L
}
