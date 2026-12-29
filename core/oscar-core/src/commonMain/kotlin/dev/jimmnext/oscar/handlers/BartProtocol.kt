package dev.jimmnext.oscar.handlers

import dev.jimmnext.oscar.auth.SnacFamily
import dev.jimmnext.oscar.codec.Iso88591Codec
import dev.jimmnext.oscar.protocol.ByteReader
import dev.jimmnext.oscar.protocol.ByteWriter
import dev.jimmnext.oscar.protocol.ParseResult
import dev.jimmnext.oscar.protocol.SnacPacket
import dev.jimmnext.oscar.protocol.toHexString

object BartSubtype {
    const val UPLOAD_QUERY: Int = 0x0002
    const val UPLOAD_REPLY: Int = 0x0003
    const val DOWNLOAD_QUERY: Int = 0x0004
    const val DOWNLOAD_REPLY: Int = 0x0005
    const val DOWNLOAD2_QUERY: Int = 0x0006
    const val DOWNLOAD2_REPLY: Int = 0x0007
}

data class BartId(
    val type: Int,
    val flags: Int,
    val hash: ByteArray,
) {
    val hashHex: String get() = hash.toHexString(separator = "")

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is BartId) return false
        return type == other.type && flags == other.flags && hash.contentEquals(other.hash)
    }

    override fun hashCode(): Int {
        var r = type
        r = 31 * r + flags
        r = 31 * r + hash.contentHashCode()
        return r
    }
}

data class BartUploadReply(
    val code: Int,
    val bartId: BartId,
) {
    val isSuccess: Boolean get() = code == BartProtocol.REPLY_SUCCESS

    fun errorMessage(): String = when (code) {
        BartProtocol.REPLY_SUCCESS -> "OK"
        BartProtocol.REPLY_INVALID -> "Неверный формат изображения (поддерживаются PNG/JPEG/GIF/BMP)"
        BartProtocol.REPLY_NO_CUSTOM -> "Нет пользовательской иконки"
        BartProtocol.REPLY_TOO_SMALL -> "Изображение слишком маленькое"
        BartProtocol.REPLY_TOO_BIG -> "Превышен лимит размера/пикселей (64×64, ≤7 КБ для 0x0001)"
        BartProtocol.REPLY_INVALID_TYPE -> "Неподдерживаемый тип BART"
        BartProtocol.REPLY_BANNED -> "Тип BART запрещён сервером"
        BartProtocol.REPLY_NOT_FOUND -> "Аватар не найден"
        else -> "Код ошибки BART: $code"
    }
}

data class BartDownloadReply(
    val screenName: String,
    val bartId: BartId,
    val data: ByteArray,
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is BartDownloadReply) return false
        return screenName == other.screenName && bartId == other.bartId && data.contentEquals(other.data)
    }

    override fun hashCode(): Int {
        var r = screenName.hashCode()
        r = 31 * r + bartId.hashCode()
        r = 31 * r + data.contentHashCode()
        return r
    }
}

/**
 * Pure-KMP кодек семейства BART (SNAC 0x0010) — совместим с `mk6i/open-oscar-server` (`icq.jimm.online`).
 */
object BartProtocol {
    const val TYPE_BUDDY_ICON_SMALL: Int = 0x0000 // <= 32x32, 2048 B
    const val TYPE_BUDDY_ICON: Int = 0x0001       // <= 64x64, 7168 B
    const val TYPE_BUDDY_ICON_BIG: Int = 0x000C   // <= 600x600, 65536 B

    const val MAX_BYTES_STANDARD: Int = 7_168
    const val MAX_BYTES_BIG: Int = 65_535
    const val FLAG_CUSTOM: Int = 0x01

    const val REPLY_SUCCESS: Int = 0x00
    const val REPLY_INVALID: Int = 0x01
    const val REPLY_NO_CUSTOM: Int = 0x02
    const val REPLY_TOO_SMALL: Int = 0x03
    const val REPLY_TOO_BIG: Int = 0x04
    const val REPLY_INVALID_TYPE: Int = 0x05
    const val REPLY_BANNED: Int = 0x06
    const val REPLY_NOT_FOUND: Int = 0x07

    /** SNAC 0x0010/0x0002 — загрузка аватара на BART-сервер. */
    fun buildUploadQuery(
        imageBytes: ByteArray,
        requestId: Long,
        bartType: Int = TYPE_BUDDY_ICON,
    ): SnacPacket {
        require(imageBytes.isNotEmpty()) { "Avatar image is empty" }
        val limit = if (bartType == TYPE_BUDDY_ICON_BIG) MAX_BYTES_BIG else MAX_BYTES_STANDARD
        require(imageBytes.size <= limit) { "Avatar exceeds limit ($limit B): ${imageBytes.size} B" }
        val writer = ByteWriter(4 + imageBytes.size)
            .writeUShortBE(bartType)
            .writeUShortBE(imageBytes.size)
            .writeBytes(imageBytes)
        return SnacPacket(
            family = SnacFamily.BART,
            subtype = BartSubtype.UPLOAD_QUERY,
            requestId = requestId,
            data = writer.toByteArray(),
        )
    }

    /** SNAC 0x0010/0x0003 — ответ сервера на загрузку аватара. */
    fun parseUploadReply(packet: SnacPacket): ParseResult<BartUploadReply> {
        if (packet.family != SnacFamily.BART || packet.subtype != BartSubtype.UPLOAD_REPLY) {
            return ParseResult.Error("Expected SNAC 0x0010/0x0003, got $packet")
        }
        return runCatching {
            val r = ByteReader(packet.data)
            val code = r.readUByte()
            val bartId = readBartId(r)
            BartUploadReply(code = code, bartId = bartId)
        }.fold(
            onSuccess = { ParseResult.Ok(it) },
            onFailure = { ParseResult.Error("Malformed BART upload reply: ${it.message}") },
        )
    }

    /** SNAC 0x0010/0x0004 — скачивание аватара собеседника по хэшу из TLV 0x001D. */
    fun buildDownloadQuery(
        screenName: String,
        hash: ByteArray,
        requestId: Long,
        bartType: Int = TYPE_BUDDY_ICON,
        flags: Int = FLAG_CUSTOM,
    ): SnacPacket {
        val nameBytes = Iso88591Codec.encode(screenName.trim())
        require(nameBytes.size in 1..255) { "Invalid screenName length: ${nameBytes.size}" }
        require(hash.size in 1..64) { "Invalid BART hash length: ${hash.size}" }
        val writer = ByteWriter(6 + nameBytes.size + hash.size)
            .writeByte(nameBytes.size)
            .writeBytes(nameBytes)
            .writeByte(0x01) // command
            .writeUShortBE(bartType)
            .writeByte(flags)
            .writeByte(hash.size)
            .writeBytes(hash)
        return SnacPacket(
            family = SnacFamily.BART,
            subtype = BartSubtype.DOWNLOAD_QUERY,
            requestId = requestId,
            data = writer.toByteArray(),
        )
    }

    /** SNAC 0x0010/0x0005 — ответ сервера с бинарными байтами аватара. */
    fun parseDownloadReply(packet: SnacPacket): ParseResult<BartDownloadReply> {
        if (packet.family != SnacFamily.BART || packet.subtype != BartSubtype.DOWNLOAD_REPLY) {
            return ParseResult.Error("Expected SNAC 0x0010/0x0005, got $packet")
        }
        return runCatching {
            val r = ByteReader(packet.data)
            val nameLen = r.readUByte()
            val screenName = Iso88591Codec.decode(r.readBytes(nameLen))
            val bartId = readBartId(r)
            val dataLen = r.readUShortBE()
            if (dataLen > r.remaining) error("BART data length $dataLen exceeds remaining ${r.remaining}")
            val imageBytes = r.readBytes(dataLen)
            BartDownloadReply(screenName = screenName, bartId = bartId, data = imageBytes)
        }.fold(
            onSuccess = { ParseResult.Ok(it) },
            onFailure = { ParseResult.Error("Malformed BART download reply: ${it.message}") },
        )
    }

    private fun readBartId(r: ByteReader): BartId {
        val type = r.readUShortBE()
        val flags = r.readUByte()
        val hashLen = r.readUByte()
        if (hashLen > r.remaining) error("BART hash length $hashLen exceeds remaining ${r.remaining}")
        val hash = r.readBytes(hashLen)
        return BartId(type = type, flags = flags, hash = hash)
    }
}
