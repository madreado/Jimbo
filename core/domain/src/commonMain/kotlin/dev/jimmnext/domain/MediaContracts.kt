package dev.jimmnext.domain

/**
 * Протокольно-нейтральные контракты медиа (фото, голосовые, видео-кружочки).
 * Совместимы с форматом ссылок `jimm.online/f/<id>`, но изолируют `:core:domain` и UI
 * от конкретного сервера (для других серверов позже подключается OFT2 / BYOS).
 */
enum class MediaKind(val apiValue: String, val prefixChar: Char, val labelRu: String) {
    PHOTO("photo", 'p', "Фото"),
    VOICE("voice", 'v', "Голосовое сообщение"),
    VIDEO_NOTE("video_note", 'c', "Видео-кружочек"),
    ;

    companion object {
        fun fromApi(value: String?): MediaKind = when (value?.lowercase()) {
            "voice" -> VOICE
            "video_note" -> VIDEO_NOTE
            else -> PHOTO
        }

        fun fromFileId(id: String): MediaKind? = when (id.firstOrNull()?.lowercaseChar()) {
            'p' -> PHOTO
            'v' -> VOICE
            'c' -> VIDEO_NOTE
            else -> null
        }
    }
}

data class MediaRef(
    val id: String,
    val kind: MediaKind,
    val url: String,
    val senderPrefix: String? = null,
)

data class MediaMeta(
    val id: String,
    val kind: MediaKind,
    val status: String, // "processing" | "ready" | "failed" | "expired"
    val mime: String? = null,
    val sizeBytes: Long? = null,
    val durationSec: Double? = null,
    val width: Int? = null,
    val height: Int? = null,
    val waveform: List<Int> = emptyList(),
    val hasPreview: Boolean = false,
)

data class MediaUploadPayload(
    val kind: MediaKind,
    val fileName: String,
    val contentType: String,
    val bytes: ByteArray,
    val waveform: List<Int> = emptyList(),
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is MediaUploadPayload) return false
        return kind == other.kind &&
            fileName == other.fileName &&
            contentType == other.contentType &&
            waveform == other.waveform &&
            bytes.contentEquals(other.bytes)
    }

    override fun hashCode(): Int {
        var r = kind.hashCode()
        r = 31 * r + fileName.hashCode()
        r = 31 * r + contentType.hashCode()
        r = 31 * r + waveform.hashCode()
        r = 31 * r + bytes.contentHashCode()
        return r
    }
}

/**
 * Официальная регулярка из `https://jimm.online/developers/openapi.json`:
 * `^(?:([^\r\n]{1,80}?): )?https://(?:www\.)?(?:jimm\.online|jimm\.fun)/f/([pvc][0-9a-f]{32})$`
 */
private val JIMM_MEDIA_LINK_REGEX = Regex(
    pattern = """^(?:([^\r\n]{1,80}?): )?https://(?:www\.)?(?:jimm\.online|jimm\.fun)/f/([pvc][0-9a-f]{32})$""",
    option = RegexOption.IGNORE_CASE,
)

fun parseJimmMediaMessage(rawText: String): MediaRef? {
    val trimmed = rawText.trim()
    val match = JIMM_MEDIA_LINK_REGEX.matchEntire(trimmed) ?: return null
    val senderPrefix = match.groupValues[1].takeIf { it.isNotBlank() }
    val fileId = match.groupValues[2].lowercase()
    val kind = MediaKind.fromFileId(fileId) ?: return null
    return MediaRef(
        id = fileId,
        kind = kind,
        url = "https://jimm.online/f/$fileId",
        senderPrefix = senderPrefix,
    )
}

fun isJimmOnlineHost(host: String): Boolean {
    val h = host.trim().lowercase()
    return h == "icq.jimm.online" || h == "jimm.online" || h.endsWith(".jimm.online") ||
        h == "jimm.fun" || h.endsWith(".jimm.fun")
}

interface MediaServiceBridge {
    val isAuthenticated: Boolean
    suspend fun ensureAuth(uin: String, password: String): Result<Unit>
    fun clearAuth()
    suspend fun upload(recipientUin: String, payload: MediaUploadPayload): Result<MediaRef>
    suspend fun fetchMeta(id: String): Result<MediaMeta>
    suspend fun downloadPreview(id: String): Result<ByteArray>
    suspend fun downloadFile(id: String): Result<ByteArray>
}
