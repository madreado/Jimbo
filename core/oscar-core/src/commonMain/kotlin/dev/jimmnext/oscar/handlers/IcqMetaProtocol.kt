package dev.jimmnext.oscar.handlers

import dev.jimmnext.oscar.auth.SnacFamily
import dev.jimmnext.oscar.codec.Cp1251Codec
import dev.jimmnext.oscar.protocol.ByteReader
import dev.jimmnext.oscar.protocol.ByteWriter
import dev.jimmnext.oscar.protocol.ParseResult
import dev.jimmnext.oscar.protocol.SnacPacket
import dev.jimmnext.oscar.protocol.Tlv
import dev.jimmnext.oscar.protocol.firstValue

data class IcqMetaBasicInfo(
    val uin: String,
    val nickname: String = "",
    val firstName: String = "",
    val lastName: String = "",
    val email: String = "",
    val city: String = "",
    val state: String = "",
    val countryCode: Int = 0,
    val about: String = "",
)

data class IcqMetaSearchHit(
    val uin: String,
    val nickname: String = "",
    val firstName: String = "",
    val lastName: String = "",
    val email: String = "",
    val onlineStatus: Int = 0,
    val isLast: Boolean = false,
)

sealed class IcqMetaReply {
    data class BasicInfo(val seq: Int, val success: Boolean, val info: IcqMetaBasicInfo) : IcqMetaReply()
    data class NotesInfo(val seq: Int, val success: Boolean, val notes: String) : IcqMetaReply()
    data class SetBasicInfoAck(val seq: Int, val success: Boolean) : IcqMetaReply()
    data class SetNotesAck(val seq: Int, val success: Boolean) : IcqMetaReply()
    data class SearchResult(val seq: Int, val success: Boolean, val hit: IcqMetaSearchHit?) : IcqMetaReply()
}

/**
 * Pure-KMP кодек семейства ICQ Meta (SNAC 0x0015, Little-Endian, CP1251 null-terminated strings).
 * Проверен по точному формату `mk6i/open-oscar-server` (`icq.jimm.online`).
 */
object IcqMetaProtocol {
    const val SUBTYPE_META_REQUEST: Int = 0x0002
    const val SUBTYPE_META_REPLY: Int = 0x0003

    const val REQ_TYPE_DB_QUERY: Int = 0x07D0
    const val REPLY_TYPE_DB_QUERY: Int = 0x07DA

    // Клиентские подкоманды (0x07D0)
    const val CMD_SET_BASIC_INFO: Int = 0x03EA
    const val CMD_SET_NOTES: Int = 0x0406
    const val CMD_FULL_USER_INFO: Int = 0x04B2
    const val CMD_SEARCH_BY_UIN: Int = 0x051F

    // Серверные подкоманды (0x07DA)
    const val REPLY_SET_BASIC_INFO: Int = 0x0064
    const val REPLY_SET_NOTES: Int = 0x0082
    const val REPLY_BASIC_INFO: Int = 0x00C8
    const val REPLY_NOTES: Int = 0x00E6
    const val REPLY_USER_FOUND: Int = 0x01A4
    const val REPLY_LAST_USER_FOUND: Int = 0x01AE

    const val SUCCESS_OK: Int = 0x0A
    const val SUCCESS_FAIL: Int = 0x32

    fun buildSetBasicInfo(
        myUin: Long,
        seq: Int,
        requestId: Long,
        nickname: String,
        firstName: String,
        lastName: String,
        email: String = "",
        city: String = "",
        state: String = "",
    ): SnacPacket {
        val body = ByteWriter(128)
        writeLeNullString(body, nickname)
        writeLeNullString(body, firstName)
        writeLeNullString(body, lastName)
        writeLeNullString(body, email)
        writeLeNullString(body, city)
        writeLeNullString(body, state)
        writeLeNullString(body, "") // phone
        writeLeNullString(body, "") // fax
        writeLeNullString(body, "") // homeAddress
        writeLeNullString(body, "") // cellPhone
        writeLeNullString(body, "") // zip
        body.writeUShortLE(0)       // countryCode
        body.writeByte(0)           // gmtOffset
        body.writeByte(0)           // publishEmail
        return wrapMetaRequest(myUin, CMD_SET_BASIC_INFO, seq, body.toByteArray(), requestId)
    }

    fun buildSetNotes(
        myUin: Long,
        seq: Int,
        requestId: Long,
        notes: String,
    ): SnacPacket {
        val body = ByteWriter(64)
        writeLeNullString(body, notes)
        return wrapMetaRequest(myUin, CMD_SET_NOTES, seq, body.toByteArray(), requestId)
    }

    fun buildFullUserInfoRequest(
        myUin: Long,
        targetUin: Long,
        seq: Int,
        requestId: Long,
    ): SnacPacket {
        val body = ByteWriter(4).writeUIntLE(targetUin and 0xFFFF_FFFFL)
        return wrapMetaRequest(myUin, CMD_FULL_USER_INFO, seq, body.toByteArray(), requestId)
    }

    fun buildSearchByUinRequest(
        myUin: Long,
        targetUin: Long,
        seq: Int,
        requestId: Long,
    ): SnacPacket {
        val body = ByteWriter(4).writeUIntLE(targetUin and 0xFFFF_FFFFL)
        return wrapMetaRequest(myUin, CMD_SEARCH_BY_UIN, seq, body.toByteArray(), requestId)
    }

    fun parseMetaReply(packet: SnacPacket): ParseResult<IcqMetaReply?> {
        if (packet.family != SnacFamily.ICQ_META || packet.subtype != SUBTYPE_META_REPLY) {
            return ParseResult.Error("Expected SNAC 0x0015/0x0003, got $packet")
        }
        val tlvRes = Tlv.parseAll(packet.data)
        if (tlvRes is ParseResult.Error) return tlvRes
        val payload = (tlvRes as ParseResult.Ok).value.firstValue(0x0001)
            ?: return ParseResult.Error("ICQ Meta reply missing TLV 0x0001")

        return runCatching {
            val outer = ByteReader(payload)
            val dataLen = outer.readUShortLE()
            if (dataLen > outer.remaining) error("Meta dataLen $dataLen exceeds remaining ${outer.remaining}")
            val r = ByteReader(outer.readBytes(dataLen))
            val ownerUin = r.readUIntLE().toString()
            val reqType = r.readUShortLE()
            val seq = r.readUShortLE()
            if (reqType != REPLY_TYPE_DB_QUERY || !r.hasRemaining(3)) return@runCatching null
            val subType = r.readUShortLE()
            val success = r.readUByte() == SUCCESS_OK

            when (subType) {
                REPLY_SET_BASIC_INFO -> IcqMetaReply.SetBasicInfoAck(seq, success)
                REPLY_SET_NOTES -> IcqMetaReply.SetNotesAck(seq, success)
                REPLY_BASIC_INFO -> {
                    if (!success) {
                        IcqMetaReply.BasicInfo(seq, false, IcqMetaBasicInfo(uin = ownerUin))
                    } else {
                        val nickname = readLeNullString(r)
                        val firstName = readLeNullString(r)
                        val lastName = readLeNullString(r)
                        val email = readLeNullString(r)
                        val city = readLeNullString(r)
                        val state = readLeNullString(r)
                        readLeNullString(r) // phone
                        readLeNullString(r) // fax
                        readLeNullString(r) // address
                        readLeNullString(r) // cell
                        readLeNullString(r) // zip
                        val country = if (r.hasRemaining(2)) r.readUShortLE() else 0
                        IcqMetaReply.BasicInfo(
                            seq = seq,
                            success = true,
                            info = IcqMetaBasicInfo(
                                uin = ownerUin,
                                nickname = nickname,
                                firstName = firstName,
                                lastName = lastName,
                                email = email,
                                city = city,
                                state = state,
                                countryCode = country,
                            ),
                        )
                    }
                }
                REPLY_NOTES -> {
                    val notes = if (success && r.hasRemaining(2)) readLeNullString(r) else ""
                    IcqMetaReply.NotesInfo(seq, success, notes)
                }
                REPLY_USER_FOUND, REPLY_LAST_USER_FOUND -> {
                    if (!success || !r.hasRemaining(2)) {
                        IcqMetaReply.SearchResult(seq, false, null)
                    } else {
                        val recLen = r.readUShortLE()
                        if (recLen > r.remaining) error("Search record length $recLen exceeds remaining ${r.remaining}")
                        val sr = ByteReader(r.readBytes(recLen))
                        val foundUin = sr.readUIntLE().toString()
                        val nick = readLeNullString(sr)
                        val first = readLeNullString(sr)
                        val last = readLeNullString(sr)
                        val email = readLeNullString(sr)
                        if (sr.hasRemaining(1)) sr.readUByte() // auth flag
                        val status = if (sr.hasRemaining(2)) sr.readUShortLE() else 0
                        IcqMetaReply.SearchResult(
                            seq = seq,
                            success = true,
                            hit = IcqMetaSearchHit(
                                uin = foundUin,
                                nickname = nick,
                                firstName = first,
                                lastName = last,
                                email = email,
                                onlineStatus = status,
                                isLast = subType == REPLY_LAST_USER_FOUND,
                            ),
                        )
                    }
                }
                else -> null
            }
        }.fold(
            onSuccess = { ParseResult.Ok(it) },
            onFailure = { ParseResult.Error("Malformed ICQ Meta reply: ${it.message}") },
        )
    }

    private fun wrapMetaRequest(
        myUin: Long,
        subType: Int,
        seq: Int,
        body: ByteArray,
        requestId: Long,
    ): SnacPacket {
        val innerLen = 4 + 2 + 2 + 2 + body.size // uin + reqType + seq + subType + body
        val w = ByteWriter(2 + innerLen)
            .writeUShortLE(innerLen)
            .writeUIntLE(myUin and 0xFFFF_FFFFL)
            .writeUShortLE(REQ_TYPE_DB_QUERY)
            .writeUShortLE(seq and 0xFFFF)
            .writeUShortLE(subType)
            .writeBytes(body)
        val tlvData = Tlv.encodeAll(listOf(Tlv(0x0001, w.toByteArray())))
        return SnacPacket(
            family = SnacFamily.ICQ_META,
            subtype = SUBTYPE_META_REQUEST,
            requestId = requestId,
            data = tlvData,
        )
    }

    private fun writeLeNullString(w: ByteWriter, text: String) {
        val encoded = Cp1251Codec.encode(text.take(512))
        w.writeUShortLE(encoded.size + 1)
        w.writeBytes(encoded)
        w.writeByte(0x00)
    }

    private fun readLeNullString(r: ByteReader): String {
        if (!r.hasRemaining(2)) return ""
        val len = r.readUShortLE()
        if (len == 0) return ""
        if (len > r.remaining) error("LE string length $len exceeds remaining ${r.remaining}")
        val raw = r.readBytes(len)
        val trimmedLen = if (raw.isNotEmpty() && raw.last() == 0.toByte()) raw.size - 1 else raw.size
        return if (trimmedLen <= 0) "" else Cp1251Codec.decode(raw.copyOf(trimmedLen))
    }
}
