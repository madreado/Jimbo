package dev.jimmnext.protocols

import dev.jimmnext.domain.MediaKind
import dev.jimmnext.domain.MediaUploadPayload
import dev.jimmnext.domain.isJimmOnlineHost
import dev.jimmnext.domain.parseJimmMediaMessage
import dev.jimmnext.protocols.media.JimmOnlineMediaClient
import dev.jimmnext.protocols.transport.BinaryHttpClient
import dev.jimmnext.protocols.transport.BinaryHttpResponse
import dev.jimmnext.protocols.transport.SimpleHttpClient
import dev.jimmnext.protocols.transport.SimpleHttpResponse
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class JimmOnlineMediaClientTest {

    @Test
    fun `parseJimmMediaMessage matches official photo voice and video note links`() {
        val p = parseJimmMediaMessage("https://jimm.online/f/p3f9c2a71d04b8e6a5c19f0d2e7b4a6c8")
        assertNotNull(p)
        assertEquals(MediaKind.PHOTO, p.kind)
        assertNull(p.senderPrefix)

        val v = parseJimmMediaMessage("Alex: https://www.jimm.fun/f/v0123456789abcdef0123456789abcdef")
        assertNotNull(v)
        assertEquals(MediaKind.VOICE, v.kind)
        assertEquals("Alex", v.senderPrefix)
        assertEquals("https://jimm.online/f/v0123456789abcdef0123456789abcdef", v.url)

        val c = parseJimmMediaMessage("https://jimm.online/f/cabcdef0123456789abcdef0123456789")
        assertNotNull(c)
        assertEquals(MediaKind.VIDEO_NOTE, c.kind)

        assertNull(parseJimmMediaMessage("Привет! https://jimm.online/f/p3f9c2a71d04b8e6a5c19f0d2e7b4a6c8"))
        assertNull(parseJimmMediaMessage("https://example.com/f/p3f9c2a71d04b8e6a5c19f0d2e7b4a6c8"))
        assertTrue(isJimmOnlineHost("icq.jimm.online"))
        assertFalse(isJimmOnlineHost("my-own-oscar.local"))
    }

    @Test
    fun `JimmOnlineMediaClient authenticates uploads polls meta and enforces 10MB limit`() = runBlocking {
        var capturedAuthHeader = ""
        var capturedFields = emptyList<Pair<String, String>>()
        val fakeHttp = object : SimpleHttpClient {
            override suspend fun request(
                method: String,
                url: String,
                headers: Map<String, String>,
                body: String?,
                connectTimeoutMs: Int,
                readTimeoutMs: Int,
            ): SimpleHttpResponse = when {
                url.endsWith("/api/auth/login") -> SimpleHttpResponse(200, """{"data":{"token":"tok-test-123"}}""")
                url.endsWith("/meta") -> SimpleHttpResponse(
                    200,
                    """{"data":{"id":"v11111111111111111111111111111111","kind":"voice","status":"ready","mime":"audio/mp4","size":4096,"duration":3.5,"waveform":[10,50,90],"has_preview":false}}""",
                )
                else -> SimpleHttpResponse(404, "")
            }
        }
        val fakeBin = object : BinaryHttpClient {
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
            ): SimpleHttpResponse {
                capturedAuthHeader = headers["Authorization"].orEmpty()
                capturedFields = fields
                return SimpleHttpResponse(
                    201,
                    """{"data":{"id":"v11111111111111111111111111111111","kind":"voice","status":"processing"}}""",
                )
            }

            override suspend fun getBytes(
                url: String,
                headers: Map<String, String>,
                connectTimeoutMs: Int,
                readTimeoutMs: Int,
            ): BinaryHttpResponse = BinaryHttpResponse(200, "audio/mp4", byteArrayOf(1, 2, 3))
        }

        val client = JimmOnlineMediaClient(http = fakeHttp, binaryHttp = fakeBin)
        assertFalse(client.isAuthenticated)
        assertTrue(client.ensureAuth("900900", "secret-pw").isSuccess)
        assertTrue(client.isAuthenticated)

        val uploaded = client.upload(
            recipientUin = "900901",
            payload = MediaUploadPayload(
                kind = MediaKind.VOICE,
                fileName = "voice.m4a",
                contentType = "audio/mp4",
                bytes = byteArrayOf(0, 1, 2, 3),
                waveform = listOf(12, 48, 88),
            ),
        )
        assertTrue(uploaded.isSuccess)
        assertEquals("Bearer tok-test-123", capturedAuthHeader)
        assertTrue(capturedFields.contains("kind" to "voice"))
        assertTrue(capturedFields.contains("recipient_uin" to "900901"))
        assertEquals("https://jimm.online/f/v11111111111111111111111111111111", uploaded.getOrThrow().url)

        val meta = client.fetchMeta("v11111111111111111111111111111111").getOrThrow()
        assertEquals("ready", meta.status)
        assertEquals(listOf(10, 50, 90), meta.waveform)

        val oversized = client.upload(
            recipientUin = "900901",
            payload = MediaUploadPayload(
                kind = MediaKind.PHOTO,
                fileName = "huge.jpg",
                contentType = "image/jpeg",
                bytes = ByteArray(JimmOnlineMediaClient.MAX_UPLOAD_BYTES + 1),
            ),
        )
        assertTrue(oversized.isFailure)

        client.clearAuth()
        assertFalse(client.isAuthenticated)
    }
}
