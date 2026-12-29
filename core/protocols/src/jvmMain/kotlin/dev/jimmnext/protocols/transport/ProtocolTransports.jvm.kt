package dev.jimmnext.protocols.transport

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.ByteArrayOutputStream
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.HttpURLConnection
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.net.URI
import java.nio.charset.StandardCharsets
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import javax.net.ssl.SNIHostName
import javax.net.ssl.SSLSocket
import javax.net.ssl.SSLSocketFactory
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

private const val MAX_HTTP_BODY_BYTES = 4 * 1024 * 1024
private const val MAX_MESH_FRAME_BYTES = 16_384
private const val MESH_UDP_PORT = 49_519

actual fun createPlatformTextSocketFactory(): TextSocketFactory = JvmTextSocketFactory()
actual fun createPlatformHttpClient(): SimpleHttpClient = JvmSimpleHttpClient()

actual fun createPlatformBinaryHttpClient(): BinaryHttpClient = JvmBinaryHttpClient()
actual fun createPlatformLanMeshDriver(): LanMeshDriver = JvmLanMeshDriver()

private class JvmTextSocketFactory : TextSocketFactory {
    override suspend fun connect(
        host: String,
        port: Int,
        directTls: Boolean,
        connectTimeoutMs: Long,
        readTimeoutMs: Long,
    ): TextSocket = withContext(Dispatchers.IO) {
        val raw = Socket()
        raw.tcpNoDelay = true
        raw.keepAlive = true
        raw.soTimeout = readTimeoutMs.coerceIn(0L, Int.MAX_VALUE.toLong()).toInt()
        raw.connect(InetSocketAddress(host, port), connectTimeoutMs.coerceAtMost(Int.MAX_VALUE.toLong()).toInt())
        val socket = if (directTls) wrapTls(raw, host, port) else raw
        JvmTextSocket(socket, tlsInitially = directTls)
    }
}

private fun wrapTls(raw: Socket, sniHost: String, port: Int): SSLSocket {
    val factory = SSLSocketFactory.getDefault() as SSLSocketFactory
    val ssl = factory.createSocket(raw, sniHost, port, true) as SSLSocket
    val params = ssl.sslParameters
    params.endpointIdentificationAlgorithm = "HTTPS"
    if (sniHost.isNotBlank() && sniHost != "localhost" && !sniHost.matches(Regex("""\d+\.\d+\.\d+\.\d+"""))) {
        params.serverNames = listOf(SNIHostName(sniHost))
    }
    ssl.sslParameters = params
    ssl.startHandshake()
    return ssl
}

private class JvmTextSocket(
    @Volatile private var socket: Socket,
    tlsInitially: Boolean,
) : TextSocket {
    @Volatile
    private var input = BufferedInputStream(socket.getInputStream())
    @Volatile
    private var output = BufferedOutputStream(socket.getOutputStream())
    @Volatile
    private var tlsFlag = tlsInitially
    private var pendingUtf8 = ByteArray(0)

    override val isTls: Boolean
        get() = tlsFlag

    override val isOpen: Boolean
        get() = !socket.isClosed && socket.isConnected

    override suspend fun readChunk(maxBytes: Int): String? = withContext(Dispatchers.IO) {
        suspendCancellableCoroutine<String?> { cont ->
            cont.invokeOnCancellation { runCatching { socket.close() } }
            try {
                val buf = ByteArray(maxBytes.coerceIn(256, 32_768))
                val n = input.read(buf)
                if (n < 0) {
                    if (cont.isActive) cont.resume(null)
                    return@suspendCancellableCoroutine
                }
                // Склеиваем возможный разорванный на границе TCP многобайтовый UTF-8 символ
                val merged = if (pendingUtf8.isEmpty()) {
                    buf.copyOf(n)
                } else {
                    ByteArray(pendingUtf8.size + n).also {
                        pendingUtf8.copyInto(it, 0)
                        buf.copyInto(it, pendingUtf8.size, 0, n)
                    }
                }
                val completeLen = completeUtf8PrefixLength(merged)
                pendingUtf8 = if (completeLen < merged.size) {
                    merged.copyOfRange(completeLen, merged.size)
                } else {
                    ByteArray(0)
                }
                val text = if (completeLen > 0) String(merged, 0, completeLen, StandardCharsets.UTF_8) else ""
                if (cont.isActive) cont.resume(text)
            } catch (t: Throwable) {
                if (cont.isActive) cont.resumeWithException(t)
            }
        }
    }

    override suspend fun write(text: String) {
        val bytes = text.toByteArray(StandardCharsets.UTF_8)
        withContext(Dispatchers.IO) {
            output.write(bytes)
            output.flush()
        }
    }

    override suspend fun upgradeToTls(sniHost: String, port: Int) {
        withContext(Dispatchers.IO) {
            val ssl = wrapTls(socket, sniHost, port)
            socket = ssl
            input = BufferedInputStream(ssl.getInputStream())
            output = BufferedOutputStream(ssl.getOutputStream())
            pendingUtf8 = ByteArray(0)
            tlsFlag = true
        }
    }

    override suspend fun close() {
        withContext(Dispatchers.IO) {
            runCatching { socket.close() }
        }
    }

    private fun completeUtf8PrefixLength(bytes: ByteArray): Int {
        if (bytes.isEmpty()) return 0
        val tail = minOf(bytes.size, 4)
        for (i in 1..tail) {
            val idx = bytes.size - i
            val b = bytes[idx].toInt() and 0xFF
            when {
                b < 0x80 -> return bytes.size
                b >= 0xC0 -> {
                    val expected = when {
                        b >= 0xF0 -> 4
                        b >= 0xE0 -> 3
                        else -> 2
                    }
                    return if (i < expected) idx else bytes.size
                }
            }
        }
        return bytes.size
    }
}

private class JvmSimpleHttpClient : SimpleHttpClient {
    override suspend fun request(
        method: String,
        url: String,
        headers: Map<String, String>,
        body: String?,
        connectTimeoutMs: Int,
        readTimeoutMs: Int,
    ): SimpleHttpResponse = withContext(Dispatchers.IO) {
        val conn = URI(url).toURL().openConnection() as HttpURLConnection
        try {
            conn.requestMethod = method
            conn.connectTimeout = connectTimeoutMs
            conn.readTimeout = readTimeoutMs
            conn.instanceFollowRedirects = true
            conn.useCaches = false
            headers.forEach { (k, v) -> conn.setRequestProperty(k, v) }
            if (body != null) {
                conn.doOutput = true
                if (!headers.keys.any { it.equals("Content-Type", ignoreCase = true) }) {
                    conn.setRequestProperty("Content-Type", "application/json; charset=utf-8")
                }
                val bytes = body.toByteArray(StandardCharsets.UTF_8)
                conn.outputStream.use { it.write(bytes) }
            }
            val code = conn.responseCode
            val stream = if (code in 200..399) conn.inputStream else conn.errorStream
            val text = stream?.use { readBoundedUtf8(it) }.orEmpty()
            SimpleHttpResponse(statusCode = code, body = text)
        } finally {
            conn.disconnect()
        }
    }

    private fun readBoundedUtf8(stream: java.io.InputStream): String {
        val out = ByteArrayOutputStream()
        val buf = ByteArray(8192)
        var total = 0
        while (true) {
            val n = stream.read(buf)
            if (n < 0) break
            total += n
            if (total > MAX_HTTP_BODY_BYTES) error("HTTP response exceeds $MAX_HTTP_BODY_BYTES bytes")
            out.write(buf, 0, n)
        }
        return out.toString(StandardCharsets.UTF_8.name())
    }
}

private const val MAX_BINARY_DOWNLOAD_BYTES = 12 * 1024 * 1024

private class JvmBinaryHttpClient : BinaryHttpClient {
    override suspend fun postMultipart(
        url: String,
        headers: Map<String, String>,
        fields: List<Pair<String, String>>,
        fileFieldName: String,
        fileName: String,
        fileContentType: String,
        fileBytes: ByteArray,
        connectTimeoutMs: Int,
        readTimeoutMs: Int,
    ): SimpleHttpResponse = withContext(Dispatchers.IO) {
        val boundary = "----JimboBoundary${System.nanoTime().toString(16)}"
        val safeFileName = fileName.replace("\"", "").replace("\r", "").replace("\n", "").ifBlank { "media.bin" }
        val conn = (URI(url).toURL().openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = connectTimeoutMs
            readTimeout = readTimeoutMs
            doInput = true
            doOutput = true
            useCaches = false
            setRequestProperty("Accept", "application/json")
            setRequestProperty("Content-Type", "multipart/form-data; boundary=$boundary")
            headers.forEach { (k, v) -> setRequestProperty(k, v) }
        }
        try {
            conn.outputStream.use { os ->
                fun writeUtf8(s: String) = os.write(s.toByteArray(StandardCharsets.UTF_8))
                for ((name, value) in fields) {
                    writeUtf8("--$boundary\r\n")
                    writeUtf8("Content-Disposition: form-data; name=\"$name\"\r\n\r\n")
                    writeUtf8("$value\r\n")
                }
                writeUtf8("--$boundary\r\n")
                writeUtf8("Content-Disposition: form-data; name=\"$fileFieldName\"; filename=\"$safeFileName\"\r\n")
                writeUtf8("Content-Type: $fileContentType\r\n\r\n")
                os.write(fileBytes)
                writeUtf8("\r\n--$boundary--\r\n")
                os.flush()
            }
            val code = conn.responseCode
            val stream = if (code in 200..399) conn.inputStream else conn.errorStream
            val text = stream?.use { readBounded(it, MAX_HTTP_BODY_BYTES).toString(StandardCharsets.UTF_8) }.orEmpty()
            SimpleHttpResponse(statusCode = code, body = text)
        } finally {
            conn.disconnect()
        }
    }

    override suspend fun getBytes(
        url: String,
        headers: Map<String, String>,
        connectTimeoutMs: Int,
        readTimeoutMs: Int,
    ): BinaryHttpResponse = withContext(Dispatchers.IO) {
        val conn = (URI(url).toURL().openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = connectTimeoutMs
            readTimeout = readTimeoutMs
            doInput = true
            useCaches = false
            headers.forEach { (k, v) -> setRequestProperty(k, v) }
        }
        try {
            val code = conn.responseCode
            val stream = if (code in 200..399) conn.inputStream else conn.errorStream
            val bytes = stream?.use { readBounded(it, MAX_BINARY_DOWNLOAD_BYTES) } ?: ByteArray(0)
            BinaryHttpResponse(statusCode = code, contentType = conn.contentType, bytes = bytes)
        } finally {
            conn.disconnect()
        }
    }

    private fun readBounded(stream: java.io.InputStream, maxBytes: Int): ByteArray {
        val out = ByteArrayOutputStream()
        val buf = ByteArray(8192)
        var total = 0
        while (true) {
            val n = stream.read(buf)
            if (n < 0) break
            total += n
            if (total > maxBytes) error("HTTP body exceeds $maxBytes bytes")
            out.write(buf, 0, n)
        }
        return out.toByteArray()
    }
}

private class JvmLanMeshDriver : LanMeshDriver {
    private val running = AtomicBoolean(false)
    private var udpSocket: DatagramSocket? = null
    private var tcpServer: ServerSocket? = null
    private var executor = Executors.newCachedThreadPool { r ->
        Thread(r, "jimbo-lan-mesh").apply { isDaemon = true }
    }

    override suspend fun start(
        selfId: String,
        selfName: String,
        preferredTcpPort: Int,
        onPeerSeen: (peerId: String, peerName: String, host: String, tcpPort: Int) -> Unit,
        onFrameReceived: (remoteHost: String, line: String) -> Unit,
    ): Int = withContext(Dispatchers.IO) {
        stop()
        if (executor.isShutdown) {
            executor = Executors.newCachedThreadPool { r ->
                Thread(r, "jimbo-lan-mesh").apply { isDaemon = true }
            }
        }
        running.set(true)

        val server = runCatching {
            ServerSocket().apply {
                reuseAddress = true
                bind(InetSocketAddress(preferredTcpPort))
            }
        }.getOrElse {
            ServerSocket().apply {
                reuseAddress = true
                bind(InetSocketAddress(0))
            }
        }
        tcpServer = server

        val udp = runCatching {
            DatagramSocket(null).apply {
                reuseAddress = true
                broadcast = true
                bind(InetSocketAddress(MESH_UDP_PORT))
            }
        }.getOrElse {
            DatagramSocket().apply { broadcast = true }
        }
        udpSocket = udp

        // Приём входящих TCP-фреймов
        executor.execute {
            while (running.get() && !server.isClosed) {
                val client = runCatching { server.accept() }.getOrNull() ?: break
                executor.execute {
                    client.use { s ->
                        runCatching {
                            s.soTimeout = 5_000
                            val raw = readLineBounded(s.getInputStream()) ?: return@runCatching
                            val remoteHost = s.inetAddress?.hostAddress.orEmpty()
                            onFrameReceived(remoteHost, raw)
                            // Мгновенно отвечаем коротким ACK на каждое сообщение
                            if (raw.contains("\"t\":\"msg\"")) {
                                val idMatch = Regex(""""id"\s*:\s*"([^"]+)"""").find(raw)
                                if (idMatch != null) {
                                    val ack = """{"v":1,"t":"ack","id":"${idMatch.groupValues[1]}"}""" + "\n"
                                    s.getOutputStream().write(ack.toByteArray(StandardCharsets.UTF_8))
                                    s.getOutputStream().flush()
                                }
                            }
                        }
                    }
                }
            }
        }

        // Приём UDP-маяков соседей в локальной сети
        executor.execute {
            val buf = ByteArray(2048)
            while (running.get() && !udp.isClosed) {
                val packet = DatagramPacket(buf, buf.size)
                runCatching { udp.receive(packet) }.getOrElse { break }
                val text = String(packet.data, 0, packet.length, StandardCharsets.UTF_8)
                val host = packet.address?.hostAddress.orEmpty()
                if (host.isEmpty() || !text.contains("\"t\":\"hello\"")) continue
                val id = Regex(""""id"\s*:\s*"([^"]+)"""").find(text)?.groupValues?.get(1) ?: continue
                if (id == selfId) continue
                val name = Regex(""""name"\s*:\s*"([^"]*)"""").find(text)?.groupValues?.get(1) ?: id
                val port = Regex(""""p"\s*:\s*(\d+)""").find(text)?.groupValues?.get(1)?.toIntOrNull() ?: continue
                if (port in 1..65535) {
                    onPeerSeen(id, name, host, port)
                }
            }
        }

        server.localPort
    }

    override suspend fun broadcastBeacon(
        selfId: String,
        selfName: String,
        tcpPort: Int,
        extraDirectTarget: Pair<String, Int>?,
    ) = withContext(Dispatchers.IO) {
        val safeName = selfName.replace("\\", "").replace("\"", "").take(48)
        val safeId = selfId.replace("\\", "").replace("\"", "").take(64)
        val payload = """{"v":1,"t":"hello","id":"$safeId","name":"$safeName","p":$tcpPort}"""
        val bytes = payload.toByteArray(StandardCharsets.UTF_8)
        val udp = udpSocket
        if (udp != null && !udp.isClosed) {
            val targets = linkedSetOf<InetAddress>()
            runCatching { targets += InetAddress.getByName("255.255.255.255") }
            runCatching {
                val ifaces = NetworkInterface.getNetworkInterfaces()
                while (ifaces.hasMoreElements()) {
                    val iface = ifaces.nextElement()
                    if (!iface.isUp || iface.isLoopback) continue
                    iface.interfaceAddresses.forEach { addr ->
                        val bcast = addr.broadcast
                        if (bcast is Inet4Address) targets += bcast
                    }
                }
            }
            targets.forEach { dest ->
                runCatching { udp.send(DatagramPacket(bytes, bytes.size, dest, MESH_UDP_PORT)) }
            }
        }
        // Прямой handshake для сетей, где роутер режет UDP broadcast (или loopback-тестов)
        if (extraDirectTarget != null && extraDirectTarget.first.isNotBlank() && extraDirectTarget.second in 1..65535) {
            runCatching {
                sendLine(extraDirectTarget.first, extraDirectTarget.second, payload, timeoutMs = 2_000)
            }
        }
    }

    override suspend fun sendLine(host: String, port: Int, line: String, timeoutMs: Int): Boolean =
        withContext(Dispatchers.IO) {
            val bytes = (line.trimEnd('\r', '\n') + "\n").toByteArray(StandardCharsets.UTF_8)
            if (bytes.size > MAX_MESH_FRAME_BYTES) return@withContext false
            runCatching {
                Socket().use { s ->
                    s.tcpNoDelay = true
                    s.soTimeout = timeoutMs
                    s.connect(InetSocketAddress(host, port), timeoutMs)
                    s.getOutputStream().write(bytes)
                    s.getOutputStream().flush()
                    if (line.contains("\"t\":\"msg\"")) {
                        val reply = readLineBounded(s.getInputStream()).orEmpty()
                        reply.contains("\"t\":\"ack\"")
                    } else {
                        true
                    }
                }
            }.getOrDefault(false)
        }

    override suspend fun stop() = withContext(Dispatchers.IO) {
        running.set(false)
        runCatching { udpSocket?.close() }
        runCatching { tcpServer?.close() }
        udpSocket = null
        tcpServer = null
    }

    private fun readLineBounded(input: java.io.InputStream): String? {
        val out = ByteArrayOutputStream()
        while (true) {
            val b = input.read()
            if (b < 0 || b == '\n'.code) break
            if (b != '\r'.code) {
                out.write(b)
                if (out.size() > MAX_MESH_FRAME_BYTES) return null
            }
        }
        return if (out.size() == 0) null else out.toString(StandardCharsets.UTF_8.name())
    }
}
