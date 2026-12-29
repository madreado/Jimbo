package dev.jimmnext.protocols.transport

/**
 * Лёгкий текстовый TCP/TLS сокет с поддержкой STARTTLS-апгрейда (XMPP RFC 6120).
 * Использует системный сетевой стек ОС — 0 байт сторонних зависимостей.
 */
interface TextSocket {
    val isTls: Boolean
    val isOpen: Boolean
    suspend fun readChunk(maxBytes: Int = 8192): String?
    suspend fun write(text: String)
    suspend fun upgradeToTls(sniHost: String, port: Int)
    suspend fun close()
}

interface TextSocketFactory {
    suspend fun connect(
        host: String,
        port: Int,
        directTls: Boolean,
        connectTimeoutMs: Long = 10_000L,
        readTimeoutMs: Long = 0L,
    ): TextSocket
}

data class SimpleHttpResponse(
    val statusCode: Int,
    val body: String,
)

data class BinaryHttpResponse(
    val statusCode: Int,
    val contentType: String?,
    val bytes: ByteArray,
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is BinaryHttpResponse) return false
        return statusCode == other.statusCode && contentType == other.contentType && bytes.contentEquals(other.bytes)
    }

    override fun hashCode(): Int {
        var r = statusCode
        r = 31 * r + (contentType?.hashCode() ?: 0)
        r = 31 * r + bytes.contentHashCode()
        return r
    }
}

/**
 * Минималистичный HTTP/HTTPS клиент поверх системного стека (HttpURLConnection на JVM/Android,
 * NSURLSession на iOS) — экономит 3+ МБ APK по сравнению с Ktor/OkHttp.
 */
interface SimpleHttpClient {
    suspend fun request(
        method: String,
        url: String,
        headers: Map<String, String> = emptyMap(),
        body: String? = null,
        connectTimeoutMs: Int = 10_000,
        readTimeoutMs: Int = 35_000,
    ): SimpleHttpResponse
}

/**
 * Бинарный HTTP/HTTPS клиент для загрузки/скачивания медиа (≤ 12 МБ, 0 сторонних библиотек).
 */
interface BinaryHttpClient {
    suspend fun postMultipart(
        url: String,
        headers: Map<String, String>,
        fields: List<Pair<String, String>>,
        fileFieldName: String,
        fileName: String,
        fileContentType: String,
        fileBytes: ByteArray,
        connectTimeoutMs: Int = 15_000,
        readTimeoutMs: Int = 60_000,
    ): SimpleHttpResponse

    suspend fun getBytes(
        url: String,
        headers: Map<String, String> = emptyMap(),
        connectTimeoutMs: Int = 12_000,
        readTimeoutMs: Int = 35_000,
    ): BinaryHttpResponse
}

/**
 * Драйвер локальной бессерверной сети `JIMBO-LAN/1` (UDP beacon + TCP JSON-lines).
 */
interface LanMeshDriver {
    suspend fun start(
        selfId: String,
        selfName: String,
        preferredTcpPort: Int,
        onPeerSeen: (peerId: String, peerName: String, host: String, tcpPort: Int) -> Unit,
        onFrameReceived: (remoteHost: String, line: String) -> Unit,
    ): Int

    suspend fun broadcastBeacon(selfId: String, selfName: String, tcpPort: Int, extraDirectTarget: Pair<String, Int>? = null)
    suspend fun sendLine(host: String, port: Int, line: String, timeoutMs: Int = 4_000): Boolean
    suspend fun stop()
}

expect fun createPlatformTextSocketFactory(): TextSocketFactory
expect fun createPlatformHttpClient(): SimpleHttpClient
expect fun createPlatformBinaryHttpClient(): BinaryHttpClient
expect fun createPlatformLanMeshDriver(): LanMeshDriver
