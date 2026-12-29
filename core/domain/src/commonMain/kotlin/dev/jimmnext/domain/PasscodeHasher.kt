package dev.jimmnext.domain

import kotlin.random.Random

/**
 * Pure-KMP реализация `PBKDF2-HMAC-SHA256` для локального код-пароля (Passcode Lock).
 * - 0 внешних зависимостей, 0 `java.*`/`android.*` — побитово одинаково на Android, Desktop и iOS.
 * - Формат хранения: `<saltHex>:<iterations>:<hashHex>` (открытый пароль НИКОГДА не сохраняется).
 * - Честная граница: защищает интерфейс от посторонних глаз, но НЕ шифрует файл SQLite на диске.
 */
object PasscodeHasher {
    const val DEFAULT_ITERATIONS: Int = 10_000
    private const val SALT_BYTES: Int = 16
    private const val HEX = "0123456789abcdef"

    private val K = intArrayOf(
        0x428a2f98, 0x71374491, 0xb5c0fbcf.toInt(), 0xe9b5dba5.toInt(),
        0x3956c25b, 0x59f111f1, 0x923f82a4.toInt(), 0xab1c5ed5.toInt(),
        0xd807aa98.toInt(), 0x12835b01, 0x243185be, 0x550c7dc3,
        0x72be5d74, 0x80deb1fe.toInt(), 0x9bdc06a7.toInt(), 0xc19bf174.toInt(),
        0xe49b69c1.toInt(), 0xefbe4786.toInt(), 0x0fc19dc6, 0x240ca1cc,
        0x2de92c6f, 0x4a7484aa, 0x5cb0a9dc, 0x76f988da,
        0x983e5152.toInt(), 0xa831c66d.toInt(), 0xb00327c8.toInt(), 0xbf597fc7.toInt(),
        0xc6e00bf3.toInt(), 0xd5a79147.toInt(), 0x06ca6351, 0x14292967,
        0x27b70a85, 0x2e1b2138, 0x4d2c6dfc, 0x53380d13,
        0x650a7354, 0x766a0abb, 0x81c2c92e.toInt(), 0x92722c85.toInt(),
        0xa2bfe8a1.toInt(), 0xa81a664b.toInt(), 0xc24b8b70.toInt(), 0xc76c51a3.toInt(),
        0xd192e819.toInt(), 0xd6990624.toInt(), 0xf40e3585.toInt(), 0x106aa070,
        0x19a4c116, 0x1e376c08, 0x2748774c, 0x34b0bcb5,
        0x391c0cb3, 0x4ed8aa4a, 0x5b9cca4f, 0x682e6ff3,
        0x748f82ee, 0x78a5636f, 0x84c87814.toInt(), 0x8cc70208.toInt(),
        0x90befffa.toInt(), 0xa4506ceb.toInt(), 0xbef9a3f7.toInt(), 0xc67178f2.toInt(),
    )

    fun generateSaltHex(): String = toHex(Random.nextBytes(SALT_BYTES))

    fun hashPasscode(
        passcode: String,
        saltHex: String = generateSaltHex(),
        iterations: Int = DEFAULT_ITERATIONS,
    ): String {
        require(passcode.isNotEmpty()) { "Passcode must not be empty" }
        val safeIter = iterations.coerceIn(1_000, 100_000)
        val salt = fromHex(saltHex) ?: error("Invalid salt hex")
        val dk = pbkdf2HmacSha256(passcode.encodeToByteArray(), salt, safeIter)
        return "${toHex(salt)}:$safeIter:${toHex(dk)}"
    }

    fun verifyPasscode(passcode: String, stored: String?): Boolean {
        if (passcode.isEmpty() || stored.isNullOrBlank()) return false
        val parts = stored.split(':')
        if (parts.size != 3) return false
        val salt = fromHex(parts[0]) ?: return false
        val iterations = parts[1].toIntOrNull()?.takeIf { it in 1..200_000 } ?: return false
        val expected = fromHex(parts[2]) ?: return false
        val actual = pbkdf2HmacSha256(passcode.encodeToByteArray(), salt, iterations)
        return constantTimeEquals(actual, expected)
    }

    internal fun constantTimeEquals(a: ByteArray, b: ByteArray): Boolean {
        if (a.size != b.size) return false
        var diff = 0
        for (i in a.indices) {
            diff = diff or ((a[i].toInt() xor b[i].toInt()) and 0xFF)
        }
        return diff == 0
    }

    internal fun pbkdf2HmacSha256(password: ByteArray, salt: ByteArray, iterations: Int): ByteArray {
        val blockInput = ByteArray(salt.size + 4)
        salt.copyInto(blockInput, 0)
        blockInput[salt.size] = 0
        blockInput[salt.size + 1] = 0
        blockInput[salt.size + 2] = 0
        blockInput[salt.size + 3] = 1
        var u = hmacSha256(password, blockInput)
        val t = u.copyOf()
        repeat(iterations - 1) {
            u = hmacSha256(password, u)
            for (i in t.indices) {
                t[i] = (t[i].toInt() xor u[i].toInt()).toByte()
            }
        }
        return t
    }

    internal fun hmacSha256(key: ByteArray, message: ByteArray): ByteArray {
        val blockSize = 64
        val k = if (key.size > blockSize) sha256(key) else key
        val ipad = ByteArray(blockSize)
        val opad = ByteArray(blockSize)
        for (i in 0 until blockSize) {
            val kb = if (i < k.size) k[i].toInt() and 0xFF else 0
            ipad[i] = (kb xor 0x36).toByte()
            opad[i] = (kb xor 0x5c).toByte()
        }
        val inner = ByteArray(blockSize + message.size)
        ipad.copyInto(inner, 0)
        message.copyInto(inner, blockSize)
        val innerHash = sha256(inner)
        val outer = ByteArray(blockSize + innerHash.size)
        opad.copyInto(outer, 0)
        innerHash.copyInto(outer, blockSize)
        return sha256(outer)
    }

    internal fun sha256(input: ByteArray): ByteArray {
        val bitLen = input.size.toLong() * 8L
        val padLen = ((56 - (input.size + 1) % 64) + 64) % 64
        val msg = ByteArray(input.size + 1 + padLen + 8)
        input.copyInto(msg, 0)
        msg[input.size] = 0x80.toByte()
        for (i in 0 until 8) {
            msg[msg.size - 1 - i] = ((bitLen ushr (i * 8)) and 0xFFL).toByte()
        }

        var h0 = 0x6a09e667
        var h1 = 0xbb67ae85.toInt()
        var h2 = 0x3c6ef372
        var h3 = 0xa54ff53a.toInt()
        var h4 = 0x510e527f
        var h5 = 0x9b05688c.toInt()
        var h6 = 0x1f83d9ab
        var h7 = 0x5be0cd19
        val w = IntArray(64)

        var off = 0
        while (off < msg.size) {
            for (i in 0 until 16) {
                val p = off + i * 4
                w[i] = ((msg[p].toInt() and 0xFF) shl 24) or
                    ((msg[p + 1].toInt() and 0xFF) shl 16) or
                    ((msg[p + 2].toInt() and 0xFF) shl 8) or
                    (msg[p + 3].toInt() and 0xFF)
            }
            for (i in 16 until 64) {
                val s0 = w[i - 15].rotr(7) xor w[i - 15].rotr(18) xor (w[i - 15] ushr 3)
                val s1 = w[i - 2].rotr(17) xor w[i - 2].rotr(19) xor (w[i - 2] ushr 10)
                w[i] = w[i - 16] + s0 + w[i - 7] + s1
            }

            var a = h0; var b = h1; var c = h2; var d = h3
            var e = h4; var f = h5; var g = h6; var h = h7
            for (i in 0 until 64) {
                val s1 = e.rotr(6) xor e.rotr(11) xor e.rotr(25)
                val ch = (e and f) xor (e.inv() and g)
                val temp1 = h + s1 + ch + K[i] + w[i]
                val s0 = a.rotr(2) xor a.rotr(13) xor a.rotr(22)
                val maj = (a and b) xor (a and c) xor (b and c)
                val temp2 = s0 + maj
                h = g; g = f; f = e; e = d + temp1
                d = c; c = b; b = a; a = temp1 + temp2
            }
            h0 += a; h1 += b; h2 += c; h3 += d
            h4 += e; h5 += f; h6 += g; h7 += h
            off += 64
        }

        val out = ByteArray(32)
        val state = intArrayOf(h0, h1, h2, h3, h4, h5, h6, h7)
        for (i in state.indices) {
            out[i * 4] = ((state[i] ushr 24) and 0xFF).toByte()
            out[i * 4 + 1] = ((state[i] ushr 16) and 0xFF).toByte()
            out[i * 4 + 2] = ((state[i] ushr 8) and 0xFF).toByte()
            out[i * 4 + 3] = (state[i] and 0xFF).toByte()
        }
        return out
    }

    private fun Int.rotr(n: Int): Int = (this ushr n) or (this shl (32 - n))

    internal fun toHex(bytes: ByteArray): String = buildString(bytes.size * 2) {
        for (b in bytes) {
            val v = b.toInt() and 0xFF
            append(HEX[v ushr 4])
            append(HEX[v and 0x0F])
        }
    }

    private fun fromHex(hex: String): ByteArray? {
        if (hex.isEmpty() || hex.length % 2 != 0) return null
        val out = ByteArray(hex.length / 2)
        for (i in out.indices) {
            val hi = hex[i * 2].digitToIntOrNull(16) ?: return null
            val lo = hex[i * 2 + 1].digitToIntOrNull(16) ?: return null
            out[i] = ((hi shl 4) or lo).toByte()
        }
        return out
    }
}
