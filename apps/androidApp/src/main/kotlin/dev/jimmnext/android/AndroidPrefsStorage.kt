package dev.jimmnext.android

import android.content.Context
import dev.jimmnext.designsystem.JimmDensityMode
import dev.jimmnext.designsystem.JimmMetrics
import dev.jimmnext.designsystem.JimmVisualStyle
import dev.jimmnext.designsystem.ProtocolBadgeStyle
import dev.jimmnext.sharedui.AvatarSyncStatus
import dev.jimmnext.sharedui.BannedEntryUi
import dev.jimmnext.sharedui.ChatSortMode
import dev.jimmnext.sharedui.FolderUi
import dev.jimmnext.sharedui.MessengerStore
import dev.jimmnext.sharedui.MessengerUiState
import dev.jimmnext.sharedui.PasscodeSettingsUi
import dev.jimmnext.sharedui.PrivacySettingsUi
import dev.jimmnext.sharedui.SelfProfileUi
import dev.jimmnext.sharedui.SoundSettingsUi

/**
 * Локальное сохранение пользовательских настроек Android (без паролей в SharedPreferences).
 */
object AndroidPrefsStorage {
    private const val PREF_NAME = "jimmnext_prefs"
    private const val CURRENT_SOUND_SCHEMA = 3

    fun isKeepAliveEnabled(context: Context): Boolean =
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .getBoolean("keepAliveNotif", false)

    fun savedUin(context: Context): String? =
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .getString("uin", null)
            ?.takeIf { it.isNotBlank() }

    fun loadInto(context: Context, store: MessengerStore) {
        val p = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        if (!p.contains("uin")) return
        runCatching {
            val style = runCatching { JimmVisualStyle.valueOf(p.getString("style", "NEO_JIMM_PRO")!!) }.getOrDefault(JimmVisualStyle.NEO_JIMM_PRO)
            val density = runCatching { JimmDensityMode.valueOf(p.getString("density", "COMPACT")!!) }.getOrDefault(JimmDensityMode.COMPACT)
            val badgeStyle = runCatching { ProtocolBadgeStyle.valueOf(p.getString("badgeStyle", "DOT")!!) }.getOrDefault(ProtocolBadgeStyle.DOT)
            val metrics = JimmMetrics(
                density = density,
                protocolBadgeStyle = badgeStyle,
                showProtocolBadges = badgeStyle != ProtocolBadgeStyle.HIDDEN,
                kolobokSizeDp = p.getInt("kolobokSize", 36).coerceIn(22, 52),
                animateKoloboks = p.getBoolean("animateKoloboks", true),
                instantSendSmileys = p.getBoolean("instantSendSmileys", true),
                reducedMotion = p.getBoolean("reducedMotion", false),
            )
            val avatarPath = p.getString("avatarPath", null)?.takeIf { it.isNotBlank() }
            val profile = SelfProfileUi(
                nickname = p.getString("nick", "").orEmpty(),
                firstName = p.getString("firstName", "").orEmpty(),
                lastName = p.getString("lastName", "").orEmpty(),
                city = p.getString("city", "").orEmpty(),
                about = p.getString("about", "").orEmpty(),
                avatarImagePath = avatarPath,
                avatarSyncStatus = if (avatarPath != null) AvatarSyncStatus.LOCAL_ONLY else AvatarSyncStatus.NONE,
            )

            // Миграция на студийные звуки Google Material Design (CC-BY 4.0)
            val soundSchema = p.getInt("soundSchema", 1)
            val rawIn = p.getString("soundInId", "mat_simple_1").orEmpty().ifBlank { "mat_simple_1" }
            val rawOut = p.getString("soundOutId", "mat_nav_min").orEmpty().ifBlank { "mat_nav_min" }
            val rawOn = p.getString("soundOnId", "mat_hero_1").orEmpty().ifBlank { "mat_hero_1" }
            val migrateSound = soundSchema < CURRENT_SOUND_SCHEMA
            val inId = if (migrateSound && (rawIn == "lyria_upward_1" || rawIn == "jimm_oou_soft")) "mat_simple_1" else rawIn
            val outId = if (migrateSound && (rawOut == "lyria_knotted_2" || rawOut == "jimm_send_tick")) "mat_nav_min" else rawOut
            val onId = if (migrateSound && (rawOn == "lyria_soft_1" || rawOn == "jimm_online_chime")) "mat_hero_1" else rawOn

            val sound = SoundSettingsUi(
                enabled = p.getBoolean("soundEnabled", true),
                classicUhOh = p.getBoolean("soundUhOh", true),
                playOnSend = p.getBoolean("soundSend", true),
                playOnOnline = p.getBoolean("soundOnline", true),
                volumePercent = p.getInt("soundVol", 80).coerceIn(0, 100),
                dndSilent = p.getBoolean("soundDnd", false),
                incomingSoundId = inId,
                outgoingSoundId = outId,
                onlineSoundId = onId,
                incomingCustomWav = p.getString("soundInWav", null)?.takeIf { it.isNotBlank() },
                outgoingCustomWav = p.getString("soundOutWav", null)?.takeIf { it.isNotBlank() },
                onlineCustomWav = p.getString("soundOnWav", null)?.takeIf { it.isNotBlank() },
                incomingNotifications = p.getBoolean("incomingNotifs", true),
                keepAliveNotification = p.getBoolean("keepAliveNotif", false),
            )
            val banned = p.getString("banned", "").orEmpty()
                .split("|").filter { it.isNotBlank() }
                .map { BannedEntryUi(it, it, "Сохранён в бан-листе") }
            val privacy = PrivacySettingsUi(
                banned = banned,
                hideBannedCompletely = p.getBoolean("hideBanned", true),
                antiSpamEnabled = p.getBoolean("antiSpam", false),
                antiSpamQuestion = p.getString("antiSpamQ", "Сколько будет два плюс два?")!!,
                antiSpamAnswer = p.getString("antiSpamA", "4")!!,
            )
            val folders = p.getString("customFolders", "").orEmpty()
                .split("|").filter { it.isNotBlank() }
                .mapIndexed { idx, title -> FolderUi("saved-$idx", title, isCustom = true) }

            val sortMode = runCatching { ChatSortMode.valueOf(p.getString("chatSortMode", "ACTIVITY")!!) }
                .getOrDefault(ChatSortMode.ACTIVITY)
            val passcodeHash = p.getString("passcodeHash", null)?.takeIf { it.isNotBlank() }
            val passcode = PasscodeSettingsUi(
                enabled = p.getBoolean("passcodeEnabled", false) && passcodeHash != null,
                saltHash = passcodeHash,
                autoLockMinutes = p.getInt("passcodeAutoLockMin", 5).coerceIn(0, 120),
                hideNotificationText = p.getBoolean("passcodeHideNotif", true),
            )
            store.applyThemeAndPrefs(
                selfUin = p.getString("uin", "900900")!!,
                selfXStatus = p.getString("xStatus", "☕ Кофе")!!,
                selfProfile = profile,
                visualStyle = style,
                darkTheme = p.getBoolean("dark", true),
                metrics = metrics,
                soundSettings = sound,
                privacySettings = privacy,
                customKolobokDir = null,
                customFolders = folders,
                chatSortMode = sortMode,
                nowPlayingEnabled = p.getBoolean("nowPlayingEnabled", false),
                passcodeSettings = passcode,
            )
        }
    }

    fun save(context: Context, state: MessengerUiState) {
        val e = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE).edit()
        e.putInt("soundSchema", CURRENT_SOUND_SCHEMA)
        e.putString("uin", state.selfUin)
        e.putString("xStatus", state.selfXStatus)
        e.putString("style", state.visualStyle.name)
        e.putBoolean("dark", state.darkTheme)
        e.putString("density", state.metrics.density.name)
        e.putString("badgeStyle", state.metrics.protocolBadgeStyle.name)
        e.putInt("kolobokSize", state.metrics.kolobokSizeDp)
        e.putBoolean("animateKoloboks", state.metrics.animateKoloboks)
        e.putBoolean("instantSendSmileys", state.metrics.instantSendSmileys)
        e.putBoolean("reducedMotion", state.metrics.reducedMotion)
        e.putString("nick", state.selfProfile.nickname)
        e.putString("firstName", state.selfProfile.firstName)
        e.putString("lastName", state.selfProfile.lastName)
        e.putString("city", state.selfProfile.city)
        e.putString("about", state.selfProfile.about)
        e.putString("avatarPath", state.selfProfile.avatarImagePath.orEmpty())
        e.putBoolean("soundEnabled", state.soundSettings.enabled)
        e.putBoolean("soundUhOh", state.soundSettings.classicUhOh)
        e.putBoolean("soundSend", state.soundSettings.playOnSend)
        e.putBoolean("soundOnline", state.soundSettings.playOnOnline)
        e.putInt("soundVol", state.soundSettings.volumePercent)
        e.putBoolean("soundDnd", state.soundSettings.dndSilent)
        e.putString("soundInId", state.soundSettings.incomingSoundId)
        e.putString("soundOutId", state.soundSettings.outgoingSoundId)
        e.putString("soundOnId", state.soundSettings.onlineSoundId)
        e.putString("soundInWav", state.soundSettings.incomingCustomWav.orEmpty())
        e.putString("soundOutWav", state.soundSettings.outgoingCustomWav.orEmpty())
        e.putString("soundOnWav", state.soundSettings.onlineCustomWav.orEmpty())
        e.putBoolean("incomingNotifs", state.soundSettings.incomingNotifications)
        e.putBoolean("keepAliveNotif", state.soundSettings.keepAliveNotification)
        e.putString("banned", state.privacySettings.banned.joinToString("|") { it.address })
        e.putBoolean("hideBanned", state.privacySettings.hideBannedCompletely)
        e.putBoolean("antiSpam", state.privacySettings.antiSpamEnabled)
        e.putString("antiSpamQ", state.privacySettings.antiSpamQuestion)
        e.putString("antiSpamA", state.privacySettings.antiSpamAnswer)
        e.putString("customFolders", state.folders.filter { it.isCustom }.joinToString("|") { it.title })
        e.putString("chatSortMode", state.chatSortMode.name)
        e.putBoolean("nowPlayingEnabled", state.nowPlayingEnabled)
        e.putBoolean("passcodeEnabled", state.passcodeSettings.enabled)
        e.putString("passcodeHash", state.passcodeSettings.saltHash.orEmpty())
        e.putInt("passcodeAutoLockMin", state.passcodeSettings.autoLockMinutes)
        e.putBoolean("passcodeHideNotif", state.passcodeSettings.hideNotificationText)
        e.apply()
    }
}
