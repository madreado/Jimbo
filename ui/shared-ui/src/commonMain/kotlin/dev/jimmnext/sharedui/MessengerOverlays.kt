package dev.jimmnext.sharedui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.jimmnext.designsystem.AvatarColors
import dev.jimmnext.designsystem.JimmAvatar
import dev.jimmnext.designsystem.JimmIcons
import dev.jimmnext.designsystem.JimmMotion
import dev.jimmnext.designsystem.JimmVisualStyle
import dev.jimmnext.designsystem.JimboIcon1D
import dev.jimmnext.designsystem.JimboMascot1A
import dev.jimmnext.designsystem.JimboMood
import dev.jimmnext.designsystem.LocalJimmColors
import dev.jimmnext.designsystem.LocalJimmMetrics

private data class SettingsSectionMeta(
    val id: String,
    val title: String,
    val icon: ImageVector,
    val tint: Color,
)

private fun settingsSections(palette: dev.jimmnext.designsystem.JimmColors): List<SettingsSectionMeta> = listOf(
    SettingsSectionMeta("profile", "Профиль", JimmIcons.User, Color(0xFF38BDF8)),
    SettingsSectionMeta("accounts", "Аккаунты", JimmIcons.Key, Color(0xFFF59E0B)),
    SettingsSectionMeta("design", "Оформление и Колобки", JimmIcons.Palette, Color(0xFFA78BFA)),
    SettingsSectionMeta("sound", "Звук «О-оу!»", JimmIcons.Bell, palette.accent),
    SettingsSectionMeta("privacy", "Приватность и бан-лист", JimmIcons.Shield, Color(0xFF60A5FA)),
    SettingsSectionMeta("folders", "Папки чатов", JimmIcons.Folder, Color(0xFFFBBF24)),
    SettingsSectionMeta("lab", "Протокол Lab", JimmIcons.Terminal, Color(0xFF2DD4BF)),
    SettingsSectionMeta("about", "О программе", JimmIcons.Info, palette.accent),
)

@Composable
fun SettingsAndLabModal(
    state: MessengerUiState,
    store: MessengerStore,
    avatarLoader: (String) -> ImageBitmap? = { null },
    onPickAvatarFile: ((String) -> Unit) -> Unit = {},
    onUploadAvatar: (String) -> Unit = {},
    onPickWavFile: ((String) -> Unit) -> Unit = {},
    onPickKolobokFolder: ((String) -> Unit) -> Unit = {},
    onRequestNowPlayingAccess: () -> Unit = {},
    isNowPlayingGranted: Boolean = false,
) {
    val palette = LocalJimmColors.current
    val metrics = LocalJimmMetrics.current
    val sections = remember(palette) { settingsSections(palette) }
    var desktopSection by remember { mutableStateOf("profile") }
    var mobileSection by remember { mutableStateOf<String?>(null) }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isCompact = maxWidth < 680.dp
        val animDur = if (metrics.reducedMotion) 1 else 220

        // Иерархический жест/кнопка «Назад»: с подэкрана возвращаем в список разделов, со списка — закрываем настройки
        JimmBackHandler(enabled = true) {
            if (isCompact && mobileSection != null) {
                mobileSection = null
            } else {
                store.toggleSettingsModal(false)
            }
        }

        if (isCompact) {
            // Полноэкранный мобильный режим в стиле Telegram (2 уровня навигации, 100% ширины под контент)
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(palette.background),
            ) {
                AnimatedContent(
                    targetState = mobileSection,
                    transitionSpec = {
                        val enteringDetail = targetState != null
                        if (enteringDetail) {
                            (slideInHorizontally(tween(animDur)) { it / 3 } + fadeIn(tween(animDur))) togetherWith
                                (slideOutHorizontally(tween(animDur)) { -it / 5 } + fadeOut(tween(animDur / 2 + 40)))
                        } else {
                            (slideInHorizontally(tween(animDur)) { -it / 5 } + fadeIn(tween(animDur))) togetherWith
                                (slideOutHorizontally(tween(animDur)) { it / 3 } + fadeOut(tween(animDur / 2 + 40)))
                        }
                    },
                    label = "mobileSettingsNav",
                    modifier = Modifier.fillMaxSize(),
                ) { activeSec ->
                    if (activeSec == null) {
                        MobileSettingsHub(
                            state = state,
                            sections = sections,
                            avatarLoader = avatarLoader,
                            onSelectSection = { mobileSection = it },
                            onClose = { store.toggleSettingsModal(false) },
                        )
                    } else {
                        val meta = sections.firstOrNull { it.id == activeSec } ?: sections.first()
                        Column(modifier = Modifier.fillMaxSize().background(palette.background)) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(40.dp)
                                        .clip(CircleShape)
                                        .background(palette.surface)
                                        .clickable { mobileSection = null },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(JimmIcons.Back, contentDescription = "Назад", tint = palette.textPrimary, modifier = Modifier.size(20.dp))
                                }
                                Text(
                                    text = meta.title,
                                    color = palette.textPrimary,
                                    fontSize = 18.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                            }
                            Box(Modifier.fillMaxWidth().height(1.dp).background(palette.border))
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxWidth()
                                    .verticalScroll(rememberScrollState())
                                    .padding(horizontal = 16.dp, vertical = 14.dp),
                            ) {
                                SettingsSectionBody(
                                    section = activeSec,
                                    isCompact = true,
                                    state = state,
                                    store = store,
                                    avatarLoader = avatarLoader,
                                    onPickAvatarFile = onPickAvatarFile,
                                    onUploadAvatar = onUploadAvatar,
                                    onPickWavFile = onPickWavFile,
                                    onPickKolobokFolder = onPickKolobokFolder,
                                    onRequestNowPlayingAccess = onRequestNowPlayingAccess,
                                    isNowPlayingGranted = isNowPlayingGranted,
                                    onOpenLab = { mobileSection = "lab" },
                                )
                            }
                        }
                    }
                }
            }
        } else {
            // Просторная 2-колоночная модалка для Desktop и планшетов
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.56f))
                    .clickable { store.toggleSettingsModal(false) },
                contentAlignment = Alignment.Center,
            ) {
                Column(
                    modifier = Modifier
                        .widthIn(max = 780.dp)
                        .fillMaxWidth(0.92f)
                        .heightIn(max = 620.dp)
                        .clip(RoundedCornerShape(22.dp))
                        .background(palette.background)
                        .border(1.dp, palette.border, RoundedCornerShape(22.dp))
                        .clickable(enabled = false) {},
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 13.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(JimmIcons.Settings, contentDescription = null, tint = palette.accent, modifier = Modifier.size(18.dp))
                            Text("Настройки Jimbo", color = palette.textPrimary, fontSize = 15.5.sp, fontWeight = FontWeight.Bold)
                        }
                        Box(
                            modifier = Modifier
                                .size(32.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(palette.surface)
                                .clickable { store.toggleSettingsModal(false) },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(JimmIcons.Close, contentDescription = "Закрыть", tint = palette.textSecondary, modifier = Modifier.size(16.dp))
                        }
                    }
                    Box(Modifier.fillMaxWidth().height(1.dp).background(palette.border))

                    Row(modifier = Modifier.fillMaxWidth().weight(1f, fill = false)) {
                        Column(
                            modifier = Modifier.width(210.dp).fillMaxHeight().background(palette.surface).padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            sections.forEach { sec ->
                                val on = desktopSection == sec.id
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(11.dp))
                                        .background(if (on) palette.accentSoft else Color.Transparent)
                                        .clickable { desktopSection = sec.id }
                                        .padding(horizontal = 10.dp, vertical = 9.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(9.dp),
                                ) {
                                    Icon(sec.icon, contentDescription = null, tint = if (on) palette.accent else sec.tint, modifier = Modifier.size(16.dp))
                                    Text(
                                        sec.title,
                                        color = if (on) palette.accent else palette.textPrimary,
                                        fontSize = 12.sp,
                                        fontWeight = if (on) FontWeight.SemiBold else FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                        Box(Modifier.width(1.dp).fillMaxHeight().background(palette.border))

                        AnimatedContent(
                            targetState = desktopSection,
                            transitionSpec = { fadeIn(tween(140)) togetherWith fadeOut(tween(100)) },
                            label = "desktopSettingsSection",
                            modifier = Modifier
                                .weight(1f)
                                .verticalScroll(rememberScrollState())
                                .padding(18.dp),
                        ) { sec ->
                            SettingsSectionBody(
                                section = sec,
                                isCompact = false,
                                state = state,
                                store = store,
                                avatarLoader = avatarLoader,
                                onPickAvatarFile = onPickAvatarFile,
                                onUploadAvatar = onUploadAvatar,
                                onPickWavFile = onPickWavFile,
                                onPickKolobokFolder = onPickKolobokFolder,
                                onRequestNowPlayingAccess = onRequestNowPlayingAccess,
                                isNowPlayingGranted = isNowPlayingGranted,
                                onOpenLab = { desktopSection = "lab" },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MobileSettingsHub(
    state: MessengerUiState,
    sections: List<SettingsSectionMeta>,
    avatarLoader: (String) -> ImageBitmap?,
    onSelectSection: (String) -> Unit,
    onClose: () -> Unit,
) {
    val palette = LocalJimmColors.current
    val selfAvatarBitmap = remember(state.selfProfile.avatarImagePath) {
        state.selfProfile.avatarImagePath?.let(avatarLoader)
    }

    Column(modifier = Modifier.fillMaxSize().background(palette.background)) {
        // Верхняя шапка экрана настроек
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(palette.surface)
                    .clickable(onClick = onClose),
                contentAlignment = Alignment.Center,
            ) {
                Icon(JimmIcons.Back, contentDescription = "Назад", tint = palette.textPrimary, modifier = Modifier.size(20.dp))
            }
            Text(
                "Настройки",
                color = palette.textPrimary,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
            )
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(palette.border))

        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 14.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // Карточка профиля сверху (сразу виден честный статус синхронизации аватара!)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(palette.surface)
                    .border(1.dp, palette.border, RoundedCornerShape(18.dp))
                    .clickable { onSelectSection("profile") }
                    .padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                if (selfAvatarBitmap != null) {
                    Image(
                        bitmap = selfAvatarBitmap,
                        contentDescription = "Мой аватар",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.size(56.dp).clip(CircleShape),
                    )
                } else {
                    JimmAvatar(
                        initials = state.selfProfile.nickname.ifBlank { state.selfUin },
                        avatarColors = AvatarColors(palette.accent, Color(0xFF0EA5E9)),
                        statusColor = selfEffectiveStatusColor(state, palette),
                        size = 56.dp,
                    )
                }
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(
                        state.selfProfile.nickname.ifBlank { "UIN ${state.selfUin}" },
                        color = palette.textPrimary,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        "UIN ${state.selfUin} · ${state.selfXStatus}",
                        color = palette.textSecondary,
                        fontSize = 12.5.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    AvatarSyncPill(status = state.selfProfile.avatarSyncStatus)
                }
                Icon(JimmIcons.ChevronRight, contentDescription = null, tint = palette.textSecondary, modifier = Modifier.size(18.dp))
            }

            // Группированный список разделов
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(palette.surface)
                    .border(1.dp, palette.border, RoundedCornerShape(18.dp)),
            ) {
                sections.forEachIndexed { idx, sec ->
                    val subtitle = sectionSubtitle(sec.id, state)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSelectSection(sec.id) }
                            .padding(horizontal = 14.dp, vertical = 13.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(RoundedCornerShape(11.dp))
                                .background(sec.tint.copy(alpha = 0.16f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(sec.icon, contentDescription = null, tint = sec.tint, modifier = Modifier.size(19.dp))
                        }
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                            Text(
                                sec.title,
                                color = palette.textPrimary,
                                fontSize = 14.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                subtitle,
                                color = palette.textSecondary,
                                fontSize = 12.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Icon(JimmIcons.ChevronRight, contentDescription = null, tint = palette.textSecondary, modifier = Modifier.size(18.dp))
                    }
                    if (idx < sections.lastIndex) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 62.dp)
                                .height(0.8.dp)
                                .background(palette.border),
                        )
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}

private fun sectionSubtitle(id: String, state: MessengerUiState): String = when (id) {
    "profile" -> when (state.selfProfile.avatarSyncStatus) {
        AvatarSyncStatus.LOCAL_ONLY -> "Аватар локально · не на сервере"
        AvatarSyncStatus.SYNCED -> "Аватар синхронизирован"
        AvatarSyncStatus.UPLOADING -> "Загружается на сервер…"
        AvatarSyncStatus.FAILED -> "Ошибка загрузки аватара"
        AvatarSyncStatus.NONE -> "Анкета и фото профиля"
    }
    "accounts" -> "${state.savedAccounts.size.coerceAtLeast(1)} акк. · ${state.selfServerLabel}"
    "design" -> {
        val styleName = when (state.visualStyle) {
            JimmVisualStyle.NEO_JIMM_PRO -> "Jimbo Classic"
            JimmVisualStyle.EMERALD_AIR -> "Emerald Air"
            JimmVisualStyle.OBSIDIAN_SILK -> "Obsidian Silk"
            JimmVisualStyle.AMOLED_BLACK -> "AMOLED Black"
            JimmVisualStyle.CLASSIC_QIP -> "Classic QIP"
        }
        "$styleName · ${if (state.darkTheme) "Тёмная" else "Светлая"}"
    }
    "sound" -> {
        val s = state.soundSettings
        if (!s.enabled || s.dndSilent) "Выключены"
        else {
            val name = state.soundLibrary.firstOrNull { it.id == s.incomingSoundId }?.label ?: "О-оу!"
            "$name · ${s.volumePercent}%"
        }
    }
    "privacy" -> if (state.privacySettings.banned.isEmpty()) "Бан-лист пуст" else "Забанено: ${state.privacySettings.banned.size}"
    "folders" -> "Папок: ${state.folders.size} · контактов: ${state.contacts.size}"
    "lab" -> "Событий в журнале: ${state.labLines.size}"
    else -> "$APP_DISPLAY_NAME v$APP_VERSION_NAME (build $APP_VERSION_CODE)"
}

@Composable
private fun SettingsSectionBody(
    section: String,
    isCompact: Boolean,
    state: MessengerUiState,
    store: MessengerStore,
    avatarLoader: (String) -> ImageBitmap?,
    onPickAvatarFile: ((String) -> Unit) -> Unit,
    onUploadAvatar: (String) -> Unit,
    onPickWavFile: ((String) -> Unit) -> Unit,
    onPickKolobokFolder: ((String) -> Unit) -> Unit,
    onRequestNowPlayingAccess: () -> Unit,
    isNowPlayingGranted: Boolean,
    onOpenLab: () -> Unit,
) {
    when (section) {
        "profile" -> SettingsProfileTab(state, store, isCompact, avatarLoader, onPickAvatarFile, onUploadAvatar)
        "accounts" -> SettingsAccountsTab(state, store, isCompact)
        "design" -> SettingsDesignTab(state, store, onPickKolobokFolder)
        "sound" -> SettingsSoundTab(state, store, onPickWavFile, onRequestNowPlayingAccess, isNowPlayingGranted)
        "privacy" -> SettingsPrivacyTab(state, store)
        "folders" -> SettingsFoldersAndLabTab(isLab = false, state = state, store = store)
        "lab" -> SettingsFoldersAndLabTab(isLab = true, state = state, store = store)
        else -> SettingsAboutTab(state = state, onOpenLab = onOpenLab)
    }
}

@Composable
private fun SettingsAboutTab(
    state: MessengerUiState,
    onOpenLab: () -> Unit,
) {
    val palette = LocalJimmColors.current
    val playfulMoods = remember {
        listOf(
            JimboMood.WAVE to "Привет! Нажми ещё :)",
            JimboMood.HAPPY to "Быстрый и прыгучий!",
            JimboMood.COOL to "TLS из коробки",
            JimboMood.LOVE to "Спасибо, что с Jimbo!",
            JimboMood.COFFEE to "Кофе-брейк?",
            JimboMood.FIRE to "Pure KMP 120 FPS!",
            JimboMood.THINK to "Найти пасхалку?",
            JimboMood.WALL to "*WALL* классика QIP!",
            JimboMood.FACEPALM to "Бывает и такое…",
            JimboMood.THUMBS_UP to "Хорошего чата!",
        )
    }
    var tapCount by remember { mutableStateOf(0) }
    val activePair = remember(tapCount) {
        when {
            tapCount == 0 -> JimboMood.WAVE to "Потыкай в Джимбо!"
            tapCount % 5 == 0 -> JimboMood.PARTY to "Пасхалка! Ура! ×$tapCount"
            else -> playfulMoods[tapCount % playfulMoods.size]
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(palette.surface)
                .border(1.dp, palette.border, RoundedCornerShape(18.dp))
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Box(contentAlignment = Alignment.BottomEnd) {
                JimboMascot1A(
                    size = 82.dp,
                    mood = activePair.first,
                    tapTrigger = tapCount,
                    onTap = { tapCount++ },
                )
                JimboIcon1D(size = 22.dp, modifier = Modifier.clip(RoundedCornerShape(6.dp)))
            }
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(APP_DISPLAY_NAME, color = palette.textPrimary, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold)
                Text(
                    "Версия $APP_VERSION_NAME (build $APP_VERSION_CODE)",
                    color = palette.accent,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                Text("Независимый KMP-клиент OSCAR", color = palette.textSecondary, fontSize = 12.sp)
                Text(
                    activePair.second,
                    color = palette.accent,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(palette.accentSoft)
                        .clickable { tapCount++ }
                        .padding(horizontal = 8.dp, vertical = 2.dp),
                )
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(palette.surface)
                .border(1.dp, palette.border, RoundedCornerShape(16.dp))
                .padding(horizontal = 14.dp, vertical = 6.dp),
        ) {
            AboutInfoRow("Текущий сервер", state.selfServerLabel)
            Box(Modifier.fillMaxWidth().height(0.7.dp).background(palette.border))
            AboutInfoRow("Ядро протокола", "Pure KMP oscar-core")
            Box(Modifier.fillMaxWidth().height(0.7.dp).background(palette.border))
            AboutInfoRow("Колобки", "Noto WebP (Apache 2.0) + Canvas")
            Box(Modifier.fillMaxWidth().height(0.7.dp).background(palette.border))
            AboutInfoRow("Звуки", "Google Material (CC-BY 4.0)")
            Box(Modifier.fillMaxWidth().height(0.7.dp).background(palette.border))
            AboutInfoRow("Исходный код", "github.com/madreado/Jimbo")
            Box(Modifier.fillMaxWidth().height(0.7.dp).background(palette.border))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onOpenLab)
                    .padding(vertical = 11.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Диагностика пакетов", color = palette.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                Text("Открыть Lab →", color = palette.accent, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            }
        }

        Text(
            "$APP_DISPLAY_NAME — независимый проект с открытым кодом и не аффилирован с ICQ, AOL, VK или авторами классических Jimm / QIP. Пароли и auth cookies не сохраняются в локальной БД и скрываются в Протокол Lab.",
            color = palette.textSecondary,
            fontSize = 11.5.sp,
            lineHeight = 16.sp,
            modifier = Modifier.padding(horizontal = 4.dp),
        )
    }
}

@Composable
private fun AboutInfoRow(label: String, value: String) {
    val palette = LocalJimmColors.current
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 11.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, color = palette.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.Medium)
        Text(
            value,
            color = palette.textSecondary,
            fontSize = 12.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(start = 12.dp),
        )
    }
}

private val CLASSIC_X_STATUSES = listOf(
    "☕ Кофе", "💻 Кодю", "🎧 Музыка", "🎮 Играю",
    "🎬 Кино", "🍕 Ем", "🍺 Пиво", "🚗 В пути",
    "✈️ Полёт", "🏠 Дома", "💼 Работа", "📚 Учусь",
    "😴 Сплю", "🤒 Болею", "💪 Спорт", "🛒 Покупки",
    "🎉 Тусовка", "❤️ Влюблён", "😡 Злой", "😔 Грущу",
    "🤔 Думаю", "📞 Звоню", "🌐 В сети", "🛠 Чиню",
    "📷 Фото", "🎨 Рисую", "🐾 Питомец", "🌙 Фокус",
    "👻 Невидимка", "🔥 Проект", "⚡ Доступен", "🚫 Нет",
)

private val MAIN_OSCAR_STATUSES = listOf(
    "ONLINE" to "🟢 В сети",
    "FREE_FOR_CHAT" to "💬 Поболтать",
    "AWAY" to "🟡 Отошёл",
    "OCCUPIED" to "🟠 Занят",
    "DND" to "🔴 Не беспокоить",
    "INVISIBLE" to "🟣 Невидимый",
)

@Composable
fun PresenceQuickModal(
    currentMainStatus: String,
    currentXStatus: String,
    isOnlineConnected: Boolean = false,
    isManualOffline: Boolean = false,
    isDemoMode: Boolean = false,
    onPickMainStatus: (String) -> Unit,
    onPickXStatus: (String) -> Unit,
    onDisconnectManual: () -> Unit = {},
    onReconnect: () -> Unit = {},
    onClose: () -> Unit,
) {
    val palette = LocalJimmColors.current
    val metrics = LocalJimmMetrics.current
    var customNote by remember { mutableStateOf("") }
    var selectedBase by remember { mutableStateOf(currentXStatus) }
    var dragY by remember { mutableFloatStateOf(0f) }
    val animDragY by animateFloatAsState(
        targetValue = dragY,
        animationSpec = JimmMotion.snappySpring(metrics.reducedMotion),
        label = "presenceDragY",
    )

    JimmBackHandler(enabled = true, onBack = onClose)

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.54f))
            .clickable(onClick = onClose),
    ) {
        val isCompact = maxWidth < 680.dp
        val mainCols = if (isCompact) 2 else 3
        val xCols = if (isCompact) 2 else 3

        Column(
            modifier = Modifier
                .align(if (isCompact) Alignment.BottomCenter else Alignment.Center)
                .then(
                    if (isCompact) {
                        Modifier
                            .fillMaxWidth()
                            .heightIn(max = maxHeight * 0.86f)
                            .graphicsLayer { translationY = animDragY.coerceAtLeast(0f) }
                            .pointerInput(Unit) {
                                detectVerticalDragGestures(
                                    onVerticalDrag = { _, delta -> dragY = (dragY + delta).coerceAtLeast(0f) },
                                    onDragEnd = { if (dragY > 110f) onClose() else dragY = 0f },
                                    onDragCancel = { dragY = 0f },
                                )
                            }
                            .clip(RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp))
                    } else {
                        Modifier
                            .widthIn(max = 500.dp)
                            .fillMaxWidth(0.92f)
                            .clip(RoundedCornerShape(22.dp))
                    }
                )
                .background(palette.background)
                .border(
                    1.dp,
                    palette.border,
                    if (isCompact) RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp) else RoundedCornerShape(22.dp),
                )
                .clickable(enabled = false) {}
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (isCompact) {
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterHorizontally)
                        .width(40.dp)
                        .height(4.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(palette.textSecondary.copy(alpha = 0.4f)),
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Статус и X-статус", color = palette.textPrimary, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(palette.surface)
                        .clickable(onClick = onClose),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(JimmIcons.Close, contentDescription = "Закрыть", tint = palette.textSecondary, modifier = Modifier.size(16.dp))
                }
            }

            Text("Основной статус (OSCAR)", color = palette.textSecondary, fontSize = 12.sp, fontWeight = FontWeight.Medium)
            MAIN_OSCAR_STATUSES.chunked(mainCols).forEach { row ->
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { (code, label) ->
                        val on = currentMainStatus.equals(code, ignoreCase = true)
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (on) palette.accentSoft else palette.surface)
                                .border(1.dp, if (on) palette.accent else palette.border, RoundedCornerShape(12.dp))
                                .clickable { onPickMainStatus(code) }
                                .padding(horizontal = 12.dp, vertical = 11.dp),
                        ) {
                            Text(
                                label,
                                color = if (on) palette.accent else palette.textPrimary,
                                fontSize = 13.sp,
                                fontWeight = if (on) FontWeight.SemiBold else FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    repeat(mainCols - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }

            if (!isDemoMode) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (isManualOffline || !isOnlineConnected) palette.accentSoft else palette.statusDnd.copy(alpha = 0.12f))
                        .border(
                            1.dp,
                            if (isManualOffline || !isOnlineConnected) palette.accent.copy(alpha = 0.45f) else palette.statusDnd.copy(alpha = 0.45f),
                            RoundedCornerShape(12.dp),
                        )
                        .clickable {
                            if (isManualOffline || !isOnlineConnected) onReconnect() else onDisconnectManual()
                            onClose()
                        }
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        if (isManualOffline || !isOnlineConnected) "Подключиться к серверу" else "Офлайн (отключиться без выхода)",
                        color = if (isManualOffline || !isOnlineConnected) palette.accent else palette.statusDnd,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        if (isManualOffline || !isOnlineConnected) "Онлайн" else "Сеть стоп",
                        color = palette.textSecondary,
                        fontSize = 11.sp,
                    )
                }
            }

            Text("X-статус (32 классических)", color = palette.textSecondary, fontSize = 12.sp, fontWeight = FontWeight.Medium)
            LazyColumn(
                modifier = Modifier.fillMaxWidth().height(if (isCompact) 260.dp else 230.dp),
                contentPadding = PaddingValues(vertical = 2.dp),
                verticalArrangement = Arrangement.spacedBy(7.dp),
            ) {
                items(CLASSIC_X_STATUSES.chunked(xCols)) { row ->
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        row.forEach { status ->
                            val on = status == selectedBase
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(if (on) palette.accentSoft else palette.surface)
                                    .border(1.dp, if (on) palette.accent else palette.border, RoundedCornerShape(12.dp))
                                    .clickable {
                                        selectedBase = status
                                        if (customNote.isBlank()) onPickXStatus(status)
                                    }
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                            ) {
                                Text(
                                    status,
                                    color = if (on) palette.accent else palette.textPrimary,
                                    fontSize = 13.5.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                        repeat(xCols - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = customNote,
                    onValueChange = { customNote = it },
                    label = { Text("Своя подпись к статусу") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f),
                )
                Button(
                    onClick = {
                        val icon = selectedBase.substringBefore(" ")
                        onPickXStatus(if (customNote.isNotBlank()) "$icon ${customNote.trim()}" else selectedBase)
                    },
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = Color(0xFF04210F)),
                    modifier = Modifier.height(52.dp),
                ) { Text("ОК", fontWeight = FontWeight.Bold, fontSize = 13.sp, maxLines = 1, softWrap = false) }
            }
            Spacer(Modifier.height(4.dp))
        }
    }
}
