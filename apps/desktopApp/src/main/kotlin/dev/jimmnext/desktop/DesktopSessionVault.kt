package dev.jimmnext.desktop

import dev.jimmnext.domain.ProtocolId
import dev.jimmnext.sharedui.LoginConnectionRequest
import java.io.File
import java.util.Properties
import java.util.concurrent.TimeUnit

/**
 * Безопасное сохранение последней сессии Desktop для автоматического входа при перезапуске.
 *
 * - Метаданные подключения (protocolId, uin, host, port, useTls, useRoastedAuth) пишутся в
 *   `%USERPROFILE%\.jimmnext\session.properties` (без пароля!).
 * - Пароль шифруется встроенным **Windows DPAPI** (`ConvertFrom-SecureString` / `ConvertTo-SecureString`)
 *   под текущего пользователя Windows и сохраняется в `session.dpapi`.
 * - Секрет передаётся в PowerShell **строго через stdin**, а не через аргументы командной строки.
 * - На ОС без Windows (macOS/Linux) сохранение пароля пропускается (открытый текст на диск НИКОГДА не пишется).
 */
object DesktopSessionVault {
    private val baseDir = File(System.getProperty("user.home"), ".jimmnext")
    private val metaFile = File(baseDir, "session.properties")
    private val secretFile = File(baseDir, "session.dpapi")

    private val isWindows: Boolean =
        System.getProperty("os.name").orEmpty().lowercase().contains("win")

    fun save(request: LoginConnectionRequest) {
        runCatching {
            baseDir.mkdirs()
            val needsPassword = request.protocolId != ProtocolId.MESH
            if (needsPassword) {
                if (!isWindows || request.password.isEmpty()) return
                val encrypted = protectWithDpapi(request.password) ?: return
                secretFile.writeText(encrypted, Charsets.UTF_8)
            } else {
                if (secretFile.exists()) secretFile.delete()
            }
            val p = Properties()
            p["autoLogin"] = "true"
            p["protocolId"] = request.protocolId.value
            p["uin"] = request.uin
            p["host"] = request.host
            p["port"] = request.port.toString()
            p["useTls"] = request.useTls.toString()
            p["useRoastedAuth"] = request.useRoastedAuth.toString()
            metaFile.bufferedWriter(Charsets.UTF_8).use {
                p.store(it, "Jimbo last session metadata (password stored separately via Windows DPAPI)")
            }
        }
    }

    fun load(): LoginConnectionRequest? = runCatching {
        if (!metaFile.isFile) return null
        val p = Properties()
        metaFile.bufferedReader(Charsets.UTF_8).use { p.load(it) }
        if (!p.getProperty("autoLogin", "false").toBoolean()) return null

        val rawProto = p.getProperty("protocolId", "oscar").trim().lowercase()
        val protocolId = when (rawProto) {
            "xmpp" -> ProtocolId.XMPP
            "matrix" -> ProtocolId.MATRIX
            "mesh" -> ProtocolId.MESH
            "telegram" -> ProtocolId.TELEGRAM
            else -> ProtocolId.OSCAR
        }
        val uin = p.getProperty("uin", "").trim()
        val host = p.getProperty("host", "icq.jimm.online").trim()
        val port = p.getProperty("port", "5193").toIntOrNull() ?: 5193
        val useTls = p.getProperty("useTls", "true").toBoolean()
        val useRoasted = p.getProperty("useRoastedAuth", "false").toBoolean()
        if (uin.isBlank()) return null

        val password = if (protocolId == ProtocolId.MESH) {
            ""
        } else {
            if (!isWindows || !secretFile.isFile) return null
            val blob = secretFile.readText(Charsets.UTF_8).trim()
            if (blob.isEmpty()) return null
            unprotectWithDpapi(blob) ?: return null
        }
        LoginConnectionRequest(
            uin = uin,
            password = password,
            host = host.ifBlank { if (protocolId == ProtocolId.MESH) "lan-mesh" else "icq.jimm.online" },
            port = port,
            useTls = if (protocolId == ProtocolId.MESH) false else useTls,
            useRoastedAuth = useRoasted,
            protocolId = protocolId,
        )
    }.getOrNull()

    fun clear() {
        runCatching {
            if (secretFile.exists()) secretFile.delete()
            if (metaFile.exists()) metaFile.delete()
        }
    }

    private fun protectWithDpapi(plainPassword: String): String? {
        val script = """
            [Console]::InputEncoding = [Text.Encoding]::UTF8
            [Console]::OutputEncoding = [Text.Encoding]::UTF8
            ${'$'}p = [Console]::In.ReadLine()
            if ([string]::IsNullOrEmpty(${'$'}p)) { exit 2 }
            ${'$'}sec = ConvertTo-SecureString -String ${'$'}p -AsPlainText -Force
            ${'$'}enc = ConvertFrom-SecureString -SecureString ${'$'}sec
            [Console]::Out.Write(${'$'}enc)
        """.trimIndent()
        return runPowerShell(script, plainPassword)?.trim()?.takeIf { it.isNotEmpty() }
    }

    private fun unprotectWithDpapi(encryptedBlob: String): String? {
        val script = """
            [Console]::InputEncoding = [Text.Encoding]::UTF8
            [Console]::OutputEncoding = [Text.Encoding]::UTF8
            ${'$'}enc = [Console]::In.ReadToEnd().Trim()
            if ([string]::IsNullOrEmpty(${'$'}enc)) { exit 2 }
            ${'$'}sec = ConvertTo-SecureString -String ${'$'}enc
            ${'$'}bstr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR(${'$'}sec)
            try {
                [Console]::Out.Write([Runtime.InteropServices.Marshal]::PtrToStringBSTR(${'$'}bstr))
            } finally {
                [Runtime.InteropServices.Marshal]::ZeroFreeBSTR(${'$'}bstr)
            }
        """.trimIndent()
        val raw = runPowerShell(script, encryptedBlob) ?: return null
        return raw.trimEnd('\r', '\n').takeIf { it.isNotEmpty() }
    }

    private fun runPowerShell(script: String, stdinPayload: String): String? = runCatching {
        val proc = ProcessBuilder("powershell.exe", "-NoProfile", "-NonInteractive", "-Command", script)
            .redirectErrorStream(false)
            .start()
        proc.outputStream.bufferedWriter(Charsets.UTF_8).use { writer ->
            writer.write(stdinPayload)
            writer.flush()
        }
        val stdout = proc.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        val finished = proc.waitFor(10, TimeUnit.SECONDS)
        if (!finished) {
            proc.destroyForcibly()
            return null
        }
        if (proc.exitValue() == 0) stdout else null
    }.getOrNull()
}
