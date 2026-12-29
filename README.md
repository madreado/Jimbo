<p align="center">
  <img src="docs/branding/github_project_icon.png" width="112" alt="Jimbo icon" />
</p>

<h1 align="center">Jimbo</h1>

<p align="center">
  <strong>Быстрый, прыгучий, открытый мультиплатформенный клиент OSCAR / ICQ с душой</strong><br />
  Kotlin Multiplatform (KMP) · Compose Multiplatform (CMP) · Pure <code>commonMain</code> · Android &amp; Desktop
</p>

<p align="center">
  <img src="docs/branding/github_repo_social_preview.png" alt="Jimbo — Social Preview" width="100%" />
</p>

---

## Возможности (`v1.7.2`)

- **4 живых протокола без раздувания APK:**
  - **OSCAR / ICQ:** `icq.jimm.online:5193` (TLS 1.2+ по умолчанию) и `:5190` (plain TCP), `BUCP MD5` + `FLAP Roasted`, клиентский Rate Limiter, автопереподключение (3с / 6с / 12с), **ручное отключение от сервера** без выхода из аккаунта, честный `SERVER_ACK`, **`BART 0x0010`** (загрузка/скачивание аватаров 64×64 ≤7 КБ с plain-TCP редиректом `TLV 0x008E`) и **`ICQ Meta 0x0015`** (анкета и поиск по UIN в `CP1251`).
  - **XMPP / Jabber (`:core:protocols`):** pure-KMP RFC 6120/6121, **STARTTLS (`5222`)** и Direct TLS (`5223`), `SASL PLAIN` (заблокирован без TLS для удалённых серверов), ростер, присутствие, `chatstates` (XEP-0085), `ping` (XEP-0199).
  - **Matrix Client-Server API v3 (`:core:protocols`):** pure-KMP поверх системного HTTPS/JSON (0 новых зависимостей), любой self-hosted homeserver (`Conduit`/`Synapse`/`Dendrite`), `/login`, `/sync`, комнаты, тайпинг, честная заглушка для E2EE-событий, `access_token` строго в RAM.
  - **LAN Mesh (`JIMBO-LAN/1`):** бессерверный Wi-Fi/LAN чат без интернета (UDP-маяк `49519` + прямой TCP `49520` с ACK и ручным вводом `IP:PORT`, без E2EE).
- **Фото, голосовые сообщения и видео-кружочки (`jimm.online` OpenAPI):**
  - Загрузка и отображение `photo`, `voice` (AAC `.m4a` + 48-сэмпл waveform) и `video_note` (кружочки ≤60с) через официальный HTTPS API `jimm.online` без сторонних библиотек.
  - Мгновенное появление пузыря загрузки в чате с кнопками **«Отменить»** / **«Повторить»**.
  - Встроенный лёгкий Android-плеер видео-кружочков (`VideoView` в круглой рамке с ползунком и звуком) и полноэкранный просмотр фото.
  - Интерактивная **перемотка и таймлайн** в голосовых сообщениях прямо по волне.
  - *Ограничение сервера:* `jimm.online` принимает `photo`/`voice`/`video_note` до 10 МБ (хранение до 30 дней без E2EE).
- **Единая локальная БД (`:core:data`):** pure-KMP **`BundledSQLiteDriver`** (`SQLite` `Public Domain`, `WAL` + `synchronous=NORMAL`) с поиском **`FTS5 trigram`** по кириллице/«Ё», пагинацией `ROW_NUMBER()`, черновиками, архивом, пинами, мьютами и миграцией Android `v1→v2` / Desktop `TSV→SQLite`.
- **Прыгучий интерфейс 60/120 FPS и живой маскот Jimbo:** GPU-анимации (`bouncyPop`, `bouncyPress`, focus-pop/shake на входе, **резиновый Pull-to-Refresh** с мини-маскотом), **скелетный мини-риг `JimboMood`** (моргание, слежение зрачков за вводом, инерционный хохолок, закрывание глаз на поле пароля, реакции в «Настройки → О программе» с пасхалкой и в предпросмотре «Оформления»), **14 векторных живых стикеров `Jimbo` без рамки пузыря** и **8 мини-эмодзи Джимбо** для реакций и текста, компактная шапка списка чатов, автоисчезающие уведомления, 5 тем (`Jimbo Classic`, `Emerald Air`, `Obsidian Silk`, **`AMOLED Black`**, **`Classic QIP`**).
- **Удобства переписки:** меню сообщений по тапу и удержанию, **реакции** (локально в SQLite), **«В Избранное»**, **«Переслать…»** с поиском, **Swipe-to-Reply** с переходом к оригиналу цитаты, честное **«Удалить только у меня»**, глобальный поиск, сортировка, разделитель «Новые сообщения».
- **Классика Jimm/QIP и `icq.jimm.online`:** 32 X-статуса + opt-in **«Сейчас играет»**, **8 живых Canvas-Колобков (`*WALL*` и др.) + 36 Noto Animated WebP**, **13 студийных звуков Google Material Design (CC-BY 4.0)**, антиспам, бан-лист, **Группы (`11121`)**, **Каналы (`11114`)**, AI-боты `11111`/`11112`.
- **Надёжность, приватность и безопасность:** **автовход на Windows через DPAPI** (`session.dpapi`, без открытого пароля на диске, сбрасывается при выходе), **локальный код-пароль (Passcode Lock)** на `PBKDF2-HMAC-SHA256` (таймер автоблокировки, 🔒 и `Ctrl+L` на Desktop, скрытие текста в уведомлениях при блокировке; *блокирует интерфейс, не шифрует файл SQLite на диске*), **Windows системный трей и всплывающие уведомления** (работают и при блокировке), **«Протокол Lab»** с маскированием секретов (`RedactedPacketTap`), **Rich-уведомления Android** (`MessagingStyle`, `RemoteInput`, «Прочитано»), `BootReceiver` + `stopWithTask="false"` (только при opt-in фоновом режиме), **`Share With` (`ACTION_SEND`)**, **«Настройки → О программе»**.

---

## Архитектура репозитория

```text
Jimbo/
├── core/
│   ├── oscar-core/       # Pure KMP: FLAP/SNAC/TLV, CP1251/UTF-16BE, BUCP/Roasted, BART 0x0010, Meta 0x0015
│   ├── platform/         # expect/actual OscarTransport (JVM SSLSocket/TCP + iOS Network.framework)
│   ├── domain/           # Протокольно-нейтральные контракты, MediaContracts, ChatHistoryStore
│   ├── data/             # Pure KMP SQLite (BundledSQLiteDriver, WAL, FTS5 trigram)
│   └── protocols/        # Pure KMP XMPP, Matrix, LAN Mesh, JimmOnlineMediaClient
├── ui/
│   ├── designsystem/     # Токены, темы, JimmIcons, JimboArtwork, пружины JimmMotion, Колобки
│   └── shared-ui/        # Экраны Compose Multiplatform (Android + Desktop)
├── apps/
│   ├── androidApp/       # Android APK (minSdk 26, targetSdk 35, Rich Notifications, встроенный медиаплеер)
│   └── desktopApp/       # Desktop Compose (Windows / macOS / Linux)
└── tools/oscar-cli/      # Консольный инструмент Protocol Discovery
```

---

## Сборка и проверка

Требуется **JDK 21** (и Android SDK 35 для сборки APK):

```powershell
# Проверка чистоты KMP, все unit-тесты, Desktop и Debug APK
.\gradlew.bat verifyCommonMainPurity :core:oscar-core:jvmTest :core:domain:jvmTest :core:data:jvmTest :core:protocols:jvmTest :apps:desktopApp:compileKotlin :apps:androidApp:assembleDebug

# Живой зонд icq.jimm.online:5193 (TLS) без пароля
.\gradlew.bat :tools:oscar-cli:run --args="probe --host icq.jimm.online --port 5193 --tls"
```

---

## Безопасность и атрибуция

- Пароли, auth cookies и токены `Bearer` **никогда** не сохраняются в локальной БД или логах; в `Протокол Lab` они автоматически маскируются (`[REDACTED]`).
- Анимированные Колобки: **Google Noto Animated Emoji** (Apache 2.0) + оригинальные **Canvas-анимации Jimbo**.
- Студийные звуки по умолчанию: **Google Material Design Product Sounds** (CC-BY 4.0, см. `apps/desktopApp/src/main/resources/sounds/LICENSE-SOUNDS-MATERIAL-CC-BY-4.0.txt`).
- **Jimbo** — независимый проект с открытым кодом; не аффилирован с ICQ, AOL, VK или авторами классических Jimm / QIP.
