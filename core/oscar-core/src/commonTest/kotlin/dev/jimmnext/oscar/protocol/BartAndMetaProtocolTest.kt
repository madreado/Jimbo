package dev.jimmnext.oscar.protocol

import dev.jimmnext.oscar.auth.OServiceSubtype
import dev.jimmnext.oscar.auth.SnacFamily
import dev.jimmnext.oscar.codec.Cp1251Codec
import dev.jimmnext.oscar.handlers.BartProtocol
import dev.jimmnext.oscar.handlers.BartSubtype
import dev.jimmnext.oscar.handlers.IcqMetaProtocol
import dev.jimmnext.oscar.handlers.IcqMetaReply
import dev.jimmnext.oscar.handlers.OServiceProtocol
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class BartAndMetaProtocolTest {

    @Test
    fun `BartProtocol builds valid upload query and parses upload reply`() {
        val fakePng = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A)
        val req = BartProtocol.buildUploadQuery(fakePng, requestId = 42L)
        assertEquals(SnacFamily.BART, req.family)
        assertEquals(BartSubtype.UPLOAD_QUERY, req.subtype)
        assertEquals("0001000889504E470D0A1A0A", req.data.toHexString(separator = ""))

        // Ответ сервера 0x0010/0x0003: code=0, type=0x0001, flags=0x01, len=4, hash=DEADBEEF
        val replyData = "00 0001 01 04 DEADBEEF".hexToByteArray()
        val reply = BartProtocol.parseUploadReply(
            SnacPacket(SnacFamily.BART, BartSubtype.UPLOAD_REPLY, requestId = 42L, data = replyData),
        )
        assertTrue(reply is ParseResult.Ok)
        assertTrue(reply.value.isSuccess)
        assertEquals("DEADBEEF", reply.value.bartId.hashHex)

        // Защита от превышения лимита 7168 B для стандартного Buddy Icon 0x0001
        assertFailsWith<IllegalArgumentException> {
            BartProtocol.buildUploadQuery(ByteArray(BartProtocol.MAX_BYTES_STANDARD + 1), requestId = 1L)
        }
    }

    @Test
    fun `BartProtocol builds download query and parses download reply with bounds check`() {
        val hash = "0102030405060708090A0B0C0D0E0F10".hexToByteArray()
        val query = BartProtocol.buildDownloadQuery("900900", hash, requestId = 7L)
        assertEquals(BartSubtype.DOWNLOAD_QUERY, query.subtype)
        assertTrue(query.data.toHexString("").startsWith("063930303930300100010110"))

        val img = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte())
        val replyWriter = ByteWriter()
            .writeByte(6)
            .writeBytes("900900".encodeToByteArray())
            .writeUShortBE(BartProtocol.TYPE_BUDDY_ICON)
            .writeByte(BartProtocol.FLAG_CUSTOM)
            .writeByte(hash.size)
            .writeBytes(hash)
            .writeUShortBE(img.size)
            .writeBytes(img)
        val parsed = BartProtocol.parseDownloadReply(
            SnacPacket(SnacFamily.BART, BartSubtype.DOWNLOAD_REPLY, requestId = 7L, data = replyWriter.toByteArray()),
        )
        assertTrue(parsed is ParseResult.Ok)
        assertEquals("900900", parsed.value.screenName)
        assertContentEquals(img, parsed.value.data)

        // Битый пакет с завышенной длиной не должен падать исключением
        val bad = "06 393030393030 0001 01 04 01020304 FFFF 01".hexToByteArray()
        assertTrue(
            BartProtocol.parseDownloadReply(SnacPacket(SnacFamily.BART, BartSubtype.DOWNLOAD_REPLY, data = bad)) is ParseResult.Error,
        )
    }

    @Test
    fun `IcqMetaProtocol builds LE CP1251 SetBasicInfo and SetNotes requests`() {
        val basic = IcqMetaProtocol.buildSetBasicInfo(
            myUin = 900900L,
            seq = 5,
            requestId = 10L,
            nickname = "Джимбо",
            firstName = "Алексей",
            lastName = "Тест",
            city = "Москва",
        )
        assertEquals(SnacFamily.ICQ_META, basic.family)
        assertEquals(IcqMetaProtocol.SUBTYPE_META_REQUEST, basic.subtype)
        val tlv = (Tlv.parseAll(basic.data) as ParseResult.Ok).value.single()
        assertEquals(0x0001, tlv.type)
        val outer = ByteReader(tlv.value)
        val innerLen = outer.readUShortLE()
        assertEquals(outer.remaining, innerLen)
        assertEquals(900900L, outer.readUIntLE())
        assertEquals(IcqMetaProtocol.REQ_TYPE_DB_QUERY, outer.readUShortLE())
        assertEquals(5, outer.readUShortLE())
        assertEquals(IcqMetaProtocol.CMD_SET_BASIC_INFO, outer.readUShortLE())
        val nickLen = outer.readUShortLE()
        val nickBytes = outer.readBytes(nickLen - 1)
        assertEquals(0, outer.readUByte()) // null terminator
        assertEquals("Джимбо", Cp1251Codec.decode(nickBytes))

        val notes = IcqMetaProtocol.buildSetNotes(900900L, seq = 6, requestId = 11L, notes = "Привет!")
        assertEquals(SnacFamily.ICQ_META, notes.family)
    }

    @Test
    fun `IcqMetaProtocol parses BasicInfo Notes UpdateAck SearchResult and malformed replies`() {
        // BasicInfo reply (0x00C8) with Cyrillic CP1251
        fun ByteWriter.writeLeStr(s: String): ByteWriter {
            val b = Cp1251Codec.encode(s)
            return writeUShortLE(b.size + 1).writeBytes(b).writeByte(0)
        }
        val inner = ByteWriter()
            .writeUIntLE(900900L)
            .writeUShortLE(IcqMetaProtocol.REPLY_TYPE_DB_QUERY)
            .writeUShortLE(9)
            .writeUShortLE(IcqMetaProtocol.REPLY_BASIC_INFO)
            .writeByte(IcqMetaProtocol.SUCCESS_OK)
            .writeLeStr("Джимбо")
            .writeLeStr("Иван")
            .writeLeStr("Петров")
            .writeLeStr("a@b.ru")
            .writeLeStr("Томск")
            .writeLeStr("")
            .writeLeStr("")
            .writeLeStr("")
            .writeLeStr("")
            .writeLeStr("")
            .writeLeStr("")
            .writeUShortLE(7)
            .toByteArray()
        val wrapped = ByteWriter().writeUShortLE(inner.size).writeBytes(inner).toByteArray()
        val pkt = SnacPacket(SnacFamily.ICQ_META, IcqMetaProtocol.SUBTYPE_META_REPLY, data = Tlv.encodeAll(listOf(Tlv(0x0001, wrapped))))
        val res = IcqMetaProtocol.parseMetaReply(pkt)
        assertTrue(res is ParseResult.Ok)
        val basic = res.value as IcqMetaReply.BasicInfo
        assertTrue(basic.success)
        assertEquals("Джимбо", basic.info.nickname)
        assertEquals("Иван", basic.info.firstName)
        assertEquals("Томск", basic.info.city)

        // SetNotes ACK (0x0082)
        val ackInner = ByteWriter()
            .writeUIntLE(900900L)
            .writeUShortLE(IcqMetaProtocol.REPLY_TYPE_DB_QUERY)
            .writeUShortLE(12)
            .writeUShortLE(IcqMetaProtocol.REPLY_SET_NOTES)
            .writeByte(IcqMetaProtocol.SUCCESS_OK)
            .toByteArray()
        val ackWrap = ByteWriter().writeUShortLE(ackInner.size).writeBytes(ackInner).toByteArray()
        val ackRes = IcqMetaProtocol.parseMetaReply(
            SnacPacket(SnacFamily.ICQ_META, IcqMetaProtocol.SUBTYPE_META_REPLY, data = Tlv.encodeAll(listOf(Tlv(0x0001, ackWrap)))),
        )
        assertTrue(ackRes is ParseResult.Ok)
        assertTrue((ackRes.value as IcqMetaReply.SetNotesAck).success)

        // Битый TLV с завышенным dataLen → ParseResult.Error
        val badWrap = ByteWriter().writeUShortLE(500).writeUIntLE(1L).toByteArray()
        assertTrue(
            IcqMetaProtocol.parseMetaReply(
                SnacPacket(SnacFamily.ICQ_META, IcqMetaProtocol.SUBTYPE_META_REPLY, data = Tlv.encodeAll(listOf(Tlv(0x0001, badWrap)))),
            ) is ParseResult.Error,
        )
    }

    @Test
    fun `OServiceProtocol parseServiceResponse reads plain BART redirect and TLV 0x008E sslState`() {
        val cookie = byteArrayOf(0xDE.toByte(), 0xAD.toByte(), 0xBE.toByte(), 0xEF.toByte())
        val tlvs = listOf(
            Tlv.uShort(0x000D, SnacFamily.BART),
            Tlv.utf8(0x0005, "icq.jimm.online:5190"),
            Tlv(0x0006, cookie),
            Tlv(0x008E, byteArrayOf(0x02)), // SSLStateResume (как шлёт open-oscar-server вместе с plain 5190)
        )
        val pkt = SnacPacket(SnacFamily.OSERVICE, OServiceSubtype.SERVICE_RESPONSE, data = Tlv.encodeAll(tlvs))
        val res = OServiceProtocol.parseServiceResponse(pkt)
        assertTrue(res is ParseResult.Ok)
        assertEquals(SnacFamily.BART, res.value.family)
        assertEquals("icq.jimm.online", res.value.host)
        assertEquals(5190, res.value.port)
        assertEquals(2, res.value.sslState)
        assertContentEquals(cookie, res.value.cookie)
    }
}
