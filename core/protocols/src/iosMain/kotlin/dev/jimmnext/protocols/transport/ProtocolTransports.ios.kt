package dev.jimmnext.protocols.transport

/**
 * Заглушки iOS до подключения нативного `Network.framework` / `NSURLSession` (Фаза 2).
 * Позволяют всему `:core:protocols` компилироваться под iOS-таргеты без внешних зависимостей.
 */
actual fun createPlatformTextSocketFactory(): TextSocketFactory = object : TextSocketFactory {
    override suspend fun connect(
        host: String,
        port: Int,
        directTls: Boolean,
        connectTimeoutMs: Long,
        readTimeoutMs: Long,
    ): TextSocket = error("iOS Network.framework TextSocket подключается в Фазе 2")
}

actual fun createPlatformHttpClient(): SimpleHttpClient = object : SimpleHttpClient {
    override suspend fun request(
        method: String,
        url: String,
        headers: Map<String, String>,
        body: String?,
        connectTimeoutMs: Int,
        readTimeoutMs: Int,
    ): SimpleHttpResponse = error("iOS NSURLSession HttpClient подключается в Фазе 2")
}

actual fun createPlatformBinaryHttpClient(): BinaryHttpClient = object : BinaryHttpClient {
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
    ): SimpleHttpResponse = error("iOS NSURLSession BinaryHttpClient подключается в Фазе 2")

    override suspend fun getBytes(
        url: String,
        headers: Map<String, String>,
        connectTimeoutMs: Int,
        readTimeoutMs: Int,
    ): BinaryHttpResponse = error("iOS NSURLSession BinaryHttpClient подключается в Фазе 2")
}

actual fun createPlatformLanMeshDriver(): LanMeshDriver = object : LanMeshDriver {
    override suspend fun start(
        selfId: String,
        selfName: String,
        preferredTcpPort: Int,
        onPeerSeen: (peerId: String, peerName: String, host: String, tcpPort: Int) -> Unit,
        onFrameReceived: (remoteHost: String, line: String) -> Unit,
    ): Int = error("iOS LAN Mesh driver подключается в Фазе 2")

    override suspend fun broadcastBeacon(
        selfId: String,
        selfName: String,
        tcpPort: Int,
        extraDirectTarget: Pair<String, Int>?,
    ) {}

    override suspend fun sendLine(host: String, port: Int, line: String, timeoutMs: Int): Boolean = false
    override suspend fun stop() {}
}
