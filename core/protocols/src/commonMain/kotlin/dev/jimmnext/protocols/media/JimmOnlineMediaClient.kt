package dev.jimmnext.protocols.media

import dev.jimmnext.domain.MediaKind
import dev.jimmnext.domain.MediaMeta
import dev.jimmnext.domain.MediaRef
import dev.jimmnext.domain.MediaServiceBridge
import dev.jimmnext.domain.MediaUploadPayload
import dev.jimmnext.protocols.codec.JsonValue
import dev.jimmnext.protocols.codec.MiniJson
import dev.jimmnext.protocols.transport.BinaryHttpClient
import dev.jimmnext.protocols.transport.SimpleHttpClient
import dev.jimmnext.protocols.transport.createPlatformBinaryHttpClient
import dev.jimmnext.protocols.transport.createPlatformHttpClient
import kotlinx.coroutines.delay

/**
 * Опциональный клиент официального медиа-API `https://jimm.online` (по спецификации OpenAPI 3.1.0).
 * - Активируется ТОЛЬКО при подключении к `icq.jimm.online` / `jimm.online` / `jimm.fun`.
 * - Токен `Bearer` хранится строго в RAM и очищается при `clearAuth()` / выходе.
 * - 0 внешних зависимостей (работает поверх `SimpleHttpClient` / `BinaryHttpClient`).
 * - Файлы на стороне сервера ограничены 10 МБ и хранятся до 30 дней без E2E.
 */
class JimmOnlineMediaClient(
    private val baseUrl: String = "https://jimm.online",
    private val http: SimpleHttpClient = createPlatformHttpClient(),
    private val binaryHttp: BinaryHttpClient = createPlatformBinaryHttpClient(),
) : MediaServiceBridge {

    private var bearerToken: String? = null
    private val rootUrl: String = baseUrl.trimEnd('/')

    override val isAuthenticated: Boolean
        get() = !bearerToken.isNullOrBlank()

    override suspend fun ensureAuth(uin: String, password: String): Result<Unit> {
        if (!bearerToken.isNullOrBlank()) return Result.success(Unit)
        if (uin.isBlank() || password.isBlank()) {
            return Result.failure(IllegalArgumentException("Не задан UIN или пароль для медиа-API jimm.online"))
        }
        return runCatching {
            val payload = MiniJson.obj(
                "nick" to uin.trim(),
                "pass" to password,
            )
            val resp = http.request(
                method = "POST",
                url = "$rootUrl/api/auth/login",
                headers = mapOf(
                    "Content-Type" to "application/json; charset=utf-8",
                    "Accept" to "application/json",
                ),
                body = payload,
            )
            when (resp.statusCode) {
                in 200..299 -> {
                    val root = MiniJson.parseObject(resp.body).getOrThrow()
                    val token = root.obj("data")?.str("token")
                        ?: error("Сервер не вернул токен медиа-API")
                    bearerToken = token
                }
                403 -> error("Для этого UIN нет аккаунта на сайте jimm.online (нужен вход/регистрация на сайте)")
                422 -> error("Неверный UIN или пароль для медиа-API")
                429 -> error("Слишком много попыток входа в медиа-API (подождите минуту)")
                else -> error("Ошибка авторизации медиа-API (HTTP ${resp.statusCode})")
            }
        }
    }

    override fun clearAuth() {
        bearerToken = null
    }

    override suspend fun upload(recipientUin: String, payload: MediaUploadPayload): Result<MediaRef> = runCatching {
        val token = bearerToken ?: error("Не выполнена авторизация в медиа-API jimm.online")
        require(payload.bytes.isNotEmpty()) { "Файл пустой" }
        require(payload.bytes.size <= MAX_UPLOAD_BYTES) {
            "Файл больше лимита 10 МБ (${payload.bytes.size / (1024 * 1024)} МБ)"
        }
        val fields = buildList {
            add("kind" to payload.kind.apiValue)
            add("recipient_uin" to recipientUin.trim())
            if (payload.kind == MediaKind.VOICE && payload.waveform.isNotEmpty()) {
                val capped = payload.waveform.take(128).map { it.coerceIn(0, 100) }
                // OpenAPI принимает waveform как массив целых 0..100
                capped.forEachIndexed { idx, v -> add("waveform[$idx]" to v.toString()) }
            }
        }
        val resp = binaryHttp.postMultipart(
            url = "$rootUrl/api/app/files",
            headers = mapOf("Authorization" to "Bearer $token"),
            fields = fields,
            fileFieldName = "file",
            fileName = payload.fileName,
            fileContentType = payload.contentType,
            fileBytes = payload.bytes,
        )
        when (resp.statusCode) {
            in 200..299 -> {
                val data = MiniJson.parseObject(resp.body).getOrThrow().obj("data")
                val id = data?.str("id")
                    ?: error("Сервер не вернул id загруженного файла")
                val kind = MediaKind.fromFileId(id) ?: payload.kind
                // Короткое ожидание готовности обработки (особенно быстро для фото и коротких голосовых)
                repeat(4) {
                    val meta = fetchMeta(id).getOrNull()
                    if (meta?.status == "ready" || meta?.status == "failed") return@repeat
                    delay(900L)
                }
                MediaRef(id = id, kind = kind, url = "$rootUrl/f/$id")
            }
            401 -> {
                bearerToken = null
                error("Сессия медиа-API истекла — попробуйте отправить ещё раз")
            }
            403 -> error("К аккаунту jimm.online не привязан UIN")
            413 -> error("Файл превышает лимит 10 МБ")
            422 -> error("Формат файла не подходит для типа «${payload.kind.labelRu}»")
            429 -> error("Превышена квота 1 ГБ или 30 загрузок/мин")
            else -> error("Ошибка загрузки файла (HTTP ${resp.statusCode})")
        }
    }

    override suspend fun fetchMeta(id: String): Result<MediaMeta> = runCatching {
        val token = bearerToken ?: error("Нет токена медиа-API")
        val resp = http.request(
            method = "GET",
            url = "$rootUrl/api/app/files/$id/meta",
            headers = mapOf("Authorization" to "Bearer $token", "Accept" to "application/json"),
        )
        if (resp.statusCode == 401) bearerToken = null
        if (resp.statusCode !in 200..299) error("Meta HTTP ${resp.statusCode}")
        val d = MiniJson.parseObject(resp.body).getOrThrow().obj("data") ?: error("Нет поля data в ответе meta")
        val wf = d.arr("waveform")
            ?.items
            ?.mapNotNull { (it as? JsonValue.Num)?.value?.toInt()?.coerceIn(0, 100) }
            .orEmpty()
        MediaMeta(
            id = d.str("id") ?: id,
            kind = MediaKind.fromApi(d.str("kind")),
            status = d.str("status") ?: "processing",
            mime = d.str("mime"),
            sizeBytes = d.long("size"),
            durationSec = d.num("duration"),
            width = d.num("width")?.toInt(),
            height = d.num("height")?.toInt(),
            waveform = wf,
            hasPreview = d.bool("has_preview") ?: false,
        )
    }

    override suspend fun downloadPreview(id: String): Result<ByteArray> = runCatching {
        val token = bearerToken ?: error("Нет токена медиа-API")
        val resp = binaryHttp.getBytes(
            url = "$rootUrl/api/app/files/$id/preview",
            headers = mapOf("Authorization" to "Bearer $token"),
        )
        if (resp.statusCode == 401) bearerToken = null
        if (resp.statusCode !in 200..299 || resp.bytes.isEmpty()) error("Превью недоступно (HTTP ${resp.statusCode})")
        resp.bytes
    }

    override suspend fun downloadFile(id: String): Result<ByteArray> = runCatching {
        val token = bearerToken ?: error("Нет токена медиа-API")
        val resp = binaryHttp.getBytes(
            url = "$rootUrl/api/app/files/$id",
            headers = mapOf("Authorization" to "Bearer $token"),
        )
        if (resp.statusCode == 401) bearerToken = null
        if (resp.statusCode !in 200..299 || resp.bytes.isEmpty()) error("Файл недоступен (HTTP ${resp.statusCode})")
        resp.bytes
    }

    companion object {
        const val MAX_UPLOAD_BYTES: Int = 10 * 1024 * 1024
    }
}
