package com.naturalagent.app.mcp

import com.naturalagent.app.core.AgentState
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import org.json.JSONTokener
import java.io.BufferedInputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.security.MessageDigest
import java.util.Locale
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.RejectedExecutionException

/**
 * Server MCP minimal: HTTP/1.1 + JSON-RPC 2.0 (Streamable HTTP, mode balasan JSON, tanpa SSE).
 * Ditulis di atas ServerSocket supaya tidak perlu dependensi tambahan.
 *
 *   POST /mcp   (wajib header Authorization: Bearer <token>)
 *   GET  /      health check tanpa token
 */
class McpServer(
    private val tokenProvider: () -> String,
    private val tools: McpTools
) {
    @Volatile private var serverSocket: ServerSocket? = null
    private var pool: ExecutorService? = null

    /** @return alamat endpoint, mis. http://192.168.1.5:8485/mcp */
    @Synchronized
    fun start(port: Int, bindLan: Boolean): String {
        check(serverSocket == null) { "server sudah berjalan" }
        val address: InetAddress = (if (bindLan) NetUtil.lanAddress() else null) ?: NetUtil.loopback()
        val ss = ServerSocket()
        try {
            ss.reuseAddress = true
            ss.bind(InetSocketAddress(address, port), 8)
        } catch (e: IOException) {
            runCatching { ss.close() }
            throw e
        }
        val executor = Executors.newFixedThreadPool(4)
        serverSocket = ss
        pool = executor
        Thread({ acceptLoop(ss, executor) }, "mcp-accept").apply {
            isDaemon = true
            start()
        }
        return "http://${address.hostAddress}:$port/mcp"
    }

    @Synchronized
    fun stop() {
        runCatching { serverSocket?.close() }
        serverSocket = null
        pool?.shutdownNow()
        pool = null
    }

    private fun acceptLoop(ss: ServerSocket, executor: ExecutorService) {
        while (!ss.isClosed) {
            try {
                val socket = ss.accept()
                executor.execute { handle(socket) }
            } catch (e: RejectedExecutionException) {
                // sedang berhenti
            } catch (e: IOException) {
                if (!ss.isClosed) AgentState.addLog("mcp: accept error ${e.message}")
            }
        }
    }

    // ---------- HTTP ----------

    private class Request(
        val method: String,
        val path: String,
        val headers: Map<String, String>,
        val body: ByteArray
    )

    private class Response(
        val status: Int,
        val body: ByteArray = ByteArray(0),
        val headers: Map<String, String> = emptyMap()
    )

    private class HttpError(val status: Int, message: String) : Exception(message)

    private fun handle(socket: Socket) {
        socket.use { s ->
            try {
                s.soTimeout = READ_TIMEOUT_MS
                val input = BufferedInputStream(s.getInputStream())
                val out = s.getOutputStream()
                val response = try {
                    process(readRequest(input, out))
                } catch (e: HttpError) {
                    jsonResponse(e.status, JSONObject().put("error", e.message ?: "error"))
                } catch (e: IOException) {
                    throw e
                } catch (e: Exception) {
                    jsonResponse(500, JSONObject().put("error", "internal error"))
                }
                writeResponse(out, response)
            } catch (_: IOException) {
                // klien putus / timeout — abaikan
            }
        }
    }

    private fun readLine(input: InputStream): String? {
        val sb = StringBuilder()
        while (true) {
            val b = input.read()
            if (b == -1) return if (sb.isEmpty()) null else sb.toString()
            if (b == '\n'.code) return sb.toString()
            if (b != '\r'.code) {
                sb.append(b.toChar())
                if (sb.length > MAX_LINE) throw HttpError(431, "baris terlalu panjang")
            }
        }
    }

    private fun readRequest(input: InputStream, out: OutputStream): Request {
        val requestLine = readLine(input) ?: throw HttpError(400, "bad request")
        val parts = requestLine.split(' ')
        if (parts.size < 3) throw HttpError(400, "bad request")

        val headers = HashMap<String, String>()
        var total = 0
        while (true) {
            val line = readLine(input) ?: throw HttpError(400, "bad request")
            if (line.isEmpty()) break
            total += line.length
            if (total > MAX_HEADER_BYTES || headers.size >= 64) throw HttpError(431, "header terlalu besar")
            val idx = line.indexOf(':')
            if (idx <= 0) throw HttpError(400, "bad request")
            headers[line.substring(0, idx).trim().lowercase(Locale.ROOT)] = line.substring(idx + 1).trim()
        }
        if (headers.containsKey("transfer-encoding")) throw HttpError(411, "gunakan Content-Length")
        val cl = headers["content-length"]
        val length = if (cl == null) 0 else (cl.toIntOrNull() ?: throw HttpError(400, "Content-Length tidak valid"))
        if (length < 0 || length > MAX_BODY_BYTES) throw HttpError(413, "body terlalu besar")
        if (length > 0 && headers["expect"]?.equals("100-continue", ignoreCase = true) == true) {
            out.write("HTTP/1.1 100 Continue\r\n\r\n".toByteArray(Charsets.ISO_8859_1))
            out.flush()
        }
        val body = ByteArray(length)
        var read = 0
        while (read < length) {
            val n = input.read(body, read, length - read)
            if (n < 0) throw HttpError(400, "body terpotong")
            read += n
        }
        return Request(parts[0].uppercase(Locale.ROOT), parts[1], headers, body)
    }

    private fun process(req: Request): Response {
        val path = req.path.substringBefore('?')
        if (path == "/") {
            return if (req.method == "GET" || req.method == "HEAD") {
                jsonResponse(200, JSONObject().put("name", "naturalagent").put("status", "ok"))
            } else {
                Response(405, headers = mapOf("Allow" to "GET"))
            }
        }
        if (path == "/mcp" || path == "/mcp/") {
            if (!authorized(req)) {
                return jsonResponse(
                    401,
                    JSONObject().put("error", "token tidak valid"),
                    mapOf("WWW-Authenticate" to "Bearer")
                )
            }
            if (req.method != "POST") return Response(405, headers = mapOf("Allow" to "POST"))
            return handleRpcBody(req.body)
        }
        return jsonResponse(404, JSONObject().put("error", "tidak ditemukan"))
    }

    private fun authorized(req: Request): Boolean {
        val header = req.headers["authorization"] ?: return false
        if (!header.startsWith("Bearer ", ignoreCase = true)) return false
        val supplied = header.substring(7).trim().toByteArray(Charsets.UTF_8)
        return MessageDigest.isEqual(supplied, tokenProvider().toByteArray(Charsets.UTF_8))
    }

    private fun writeResponse(out: OutputStream, r: Response) {
        val sb = StringBuilder()
        sb.append("HTTP/1.1 ").append(r.status).append(' ').append(reason(r.status)).append("\r\n")
        sb.append("Content-Type: application/json; charset=utf-8\r\n")
        r.headers.forEach { (k, v) -> sb.append(k).append(": ").append(v).append("\r\n") }
        sb.append("Content-Length: ").append(r.body.size).append("\r\n")
        sb.append("Cache-Control: no-store\r\nConnection: close\r\n\r\n")
        out.write(sb.toString().toByteArray(Charsets.ISO_8859_1))
        out.write(r.body)
        out.flush()
    }

    private fun reason(status: Int): String = when (status) {
        200 -> "OK"
        202 -> "Accepted"
        400 -> "Bad Request"
        401 -> "Unauthorized"
        404 -> "Not Found"
        405 -> "Method Not Allowed"
        411 -> "Length Required"
        413 -> "Payload Too Large"
        431 -> "Request Header Fields Too Large"
        else -> "Internal Server Error"
    }

    private fun jsonResponse(
        status: Int,
        json: Any,
        headers: Map<String, String> = emptyMap()
    ) = Response(status, json.toString().toByteArray(Charsets.UTF_8), headers)

    // ---------- JSON-RPC ----------

    private fun handleRpcBody(body: ByteArray): Response {
        val parsed: Any = try {
            JSONTokener(String(body, Charsets.UTF_8)).nextValue()
        } catch (e: JSONException) {
            return jsonResponse(200, rpcError(JSONObject.NULL, -32700, "Parse error"))
        }
        return when (parsed) {
            is JSONObject -> {
                val result = handleMessage(parsed)
                if (result == null) Response(202) else jsonResponse(200, result)
            }
            is JSONArray -> {
                val results = JSONArray()
                for (i in 0 until parsed.length()) {
                    val msg = parsed.optJSONObject(i)
                    if (msg == null) {
                        results.put(rpcError(JSONObject.NULL, -32600, "Invalid Request"))
                    } else {
                        handleMessage(msg)?.let { results.put(it) }
                    }
                }
                if (results.length() == 0) Response(202) else jsonResponse(200, results)
            }
            else -> jsonResponse(200, rpcError(JSONObject.NULL, -32600, "Invalid Request"))
        }
    }

    /** null = notifikasi/respons dari klien (tidak perlu dibalas). */
    private fun handleMessage(msg: JSONObject): JSONObject? {
        val hasId = msg.has("id")
        val id: Any = if (hasId) msg.get("id") else JSONObject.NULL
        val method = msg.optString("method", "")
        if (method.isEmpty()) {
            return if (msg.has("result") || msg.has("error")) null
            else rpcError(id, -32600, "Invalid Request")
        }
        if (!hasId) return null

        val params = msg.optJSONObject("params") ?: JSONObject()
        return try {
            when (method) {
                "initialize" -> rpcResult(id, initializeResult(params))
                "ping" -> rpcResult(id, JSONObject())
                "tools/list" -> rpcResult(id, JSONObject().put("tools", tools.list()))
                "tools/call" -> {
                    val name = params.optString("name", "")
                    val args = params.optJSONObject("arguments") ?: JSONObject()
                    val out = tools.call(name, args)
                        ?: return rpcError(id, -32602, "Unknown tool: $name")
                    val content = JSONArray().put(JSONObject().put("type", "text").put("text", out.text))
                    val image = out.imageBase64
                    if (image != null) {
                        content.put(
                            JSONObject().put("type", "image").put("data", image)
                                .put("mimeType", out.imageMime ?: "image/jpeg")
                        )
                    }
                    rpcResult(id, JSONObject().put("content", content).put("isError", out.isError))
                }
                else -> rpcError(id, -32601, "Method not found: $method")
            }
        } catch (e: Exception) {
            rpcError(id, -32603, "Internal error: ${e.message}")
        }
    }

    private fun initializeResult(params: JSONObject): JSONObject {
        val requested = params.optString("protocolVersion", "")
        val version = if (requested in SUPPORTED_VERSIONS) requested else SUPPORTED_VERSIONS[0]
        return JSONObject()
            .put("protocolVersion", version)
            .put("capabilities", JSONObject().put("tools", JSONObject().put("listChanged", false)))
            .put("serverInfo", JSONObject().put("name", "naturalagent").put("version", SERVER_VERSION))
            .put("instructions", INSTRUCTIONS)
    }

    private fun rpcResult(id: Any, result: JSONObject): JSONObject =
        JSONObject().put("jsonrpc", "2.0").put("id", id).put("result", result)

    private fun rpcError(id: Any, code: Int, message: String): JSONObject =
        JSONObject().put("jsonrpc", "2.0").put("id", id)
            .put("error", JSONObject().put("code", code).put("message", message))

    private companion object {
        const val READ_TIMEOUT_MS = 15_000
        const val MAX_LINE = 8192
        const val MAX_HEADER_BYTES = 16 * 1024
        const val MAX_BODY_BYTES = 256 * 1024
        const val SERVER_VERSION = "0.3.0"
        val SUPPORTED_VERSIONS = listOf("2025-06-18", "2025-03-26", "2024-11-05")
        const val INSTRUCTIONS =
            "Controls an Android phone through accessibility. Start with get_device_status, then " +
                "get_screen_state. Prefer click_node (nid from get_screen_state) over click_text or tap. " +
                "After every action, read the screen again before deciding the next step. " +
                "analyze_screen_with_ai sends visible screen text to the AI provider configured by the user " +
                "and returns a recommendation only; it does not execute that recommendation."
    }
}
