package dev.jimmnext.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class PasscodeHasherTest {

    @Test
    fun `sha256 matches official NIST vector for abc`() {
        val digest = PasscodeHasher.toHex(PasscodeHasher.sha256("abc".encodeToByteArray()))
        assertEquals("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad", digest)
    }

    @Test
    fun `hashPasscode and verifyPasscode succeed for right code and reject wrong or malformed`() {
        val stored1 = PasscodeHasher.hashPasscode("1234", saltHex = "00112233445566778899aabbccddeeff", iterations = 2_000)
        val stored2 = PasscodeHasher.hashPasscode("1234", saltHex = "ffeeddccbbaa99887766554433221100", iterations = 2_000)
        assertNotEquals(stored1, stored2)
        assertFalse(stored1.contains("1234"))
        assertTrue(PasscodeHasher.verifyPasscode("1234", stored1))
        assertFalse(PasscodeHasher.verifyPasscode("1235", stored1))
        assertFalse(PasscodeHasher.verifyPasscode("", stored1))
        assertFalse(PasscodeHasher.verifyPasscode("1234", "bad:format"))
        assertFalse(PasscodeHasher.verifyPasscode("1234", null))
    }

    @Test
    fun `constantTimeEquals checks exact bytes and length`() {
        assertTrue(PasscodeHasher.constantTimeEquals(byteArrayOf(1, 2, 3), byteArrayOf(1, 2, 3)))
        assertFalse(PasscodeHasher.constantTimeEquals(byteArrayOf(1, 2, 3), byteArrayOf(1, 2, 4)))
        assertFalse(PasscodeHasher.constantTimeEquals(byteArrayOf(1, 2), byteArrayOf(1, 2, 3)))
    }
}
