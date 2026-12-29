package dev.jimmnext.sharedui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.jimmnext.designsystem.AnimatedKolobok
import dev.jimmnext.designsystem.AvatarColors
import dev.jimmnext.designsystem.ElasticFolderTabs
import dev.jimmnext.designsystem.JimmAvatar
import dev.jimmnext.designsystem.JimmIcons
import dev.jimmnext.designsystem.JimmMotion
import dev.jimmnext.designsystem.JimmTheme
import dev.jimmnext.designsystem.JimboIcon1D
import dev.jimmnext.designsystem.JimboMascot1A
import dev.jimmnext.designsystem.JimboMiniEmoji
import dev.jimmnext.designsystem.JimboMood
import dev.jimmnext.designsystem.JimboSticker
import dev.jimmnext.designsystem.JimboStickerCatalog
import dev.jimmnext.designsystem.JimboStickerText
import dev.jimmnext.designsystem.KolobokCatalog
import dev.jimmnext.designsystem.LocalJimmColors
import dev.jimmnext.designsystem.LocalJimmMetrics
import dev.jimmnext.designsystem.ProtocolBadge
import dev.jimmnext.designsystem.ProtocolBadgeStyle
import dev.jimmnext.designsystem.TypingDotsIndicator
import dev.jimmnext.designsystem.jimmBubbleShape
import dev.jimmnext.designsystem.jimboBouncyClickable
import dev.jimmnext.domain.ProtocolId
import dev.jimmnext.domain.parseJimmMediaMessage

@Composable
fun JimmNextApp(
    store: MessengerStore,
    avatarLoader: (String) -> ImageBitmap? = { null },
    onPickAvatarFile: ((String) -> Unit) -> Unit = {},
    onUploadAvatar: (String) -> Unit = {},
    onPickWavFile: ((String) -> Unit) -> Unit = {},
    onPickKolobokFolder: ((String) -> Unit) -> Unit = {},
    onRequestNowPlayingAccess: () -> Unit = {},
    isNowPlayingGranted: Boolean = false,
    backDispatcher: JimmBackDispatcher? = null,
    mediaCallbacks: MediaUiCallbacks = MediaUiCallbacks(),
) {
    val state by store.state.collectAsState()
    val effectiveDispatcher = backDispatcher ?: remember { JimmBackDispatcher() }
    val animDur = if (state.metrics.reducedMotion) 1 else 230

    // Проверка автоблокировки код-паролем каждые 10 секунд
    LaunchedEffect(state.passcodeSettings.enabled, state.passcodeSettings.autoLockMinutes, state.isAppLocked) {
        if (state.passcodeSettings.enabled && state.passcodeSettings.autoLockMinutes > 0 && !state.isAppLocked) {
            store.recordUserActivity()
            while (true) {
                kotlinx.coroutines.delay(10_000L)
                store.checkAutoLockIfNeeded()
            }
        }
    }

    CompositionLocalProvider(LocalBackDispatcher provides effectiveDispatcher) {
        JimmTheme(
            style = state.visualStyle,
            darkTheme = state.darkTheme,
            metrics = state.metrics,
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(Unit) {
                        awaitPointerEventScope {
                            while (true) {
                                awaitPointerEvent(PointerEventPass.Initial)
                                store.recordUserActivity()
                            }
                        }
                    },
            ) {
            AnimatedContent(
                targetState = state.isLoggedIn,
                transitionSpec = {
                    if (targetState) {
                        (fadeIn(tween(animDur)) + scaleIn(tween(animDur), initialScale = 0.96f)) togetherWith
                            fadeOut(tween(animDur / 2 + 40))
                    } else {
                        fadeIn(tween(animDur)) togetherWith fadeOut(tween(animDur / 2 + 40))
                    }
                },
                label = "authToShell",
            ) { loggedIn ->
                if (!loggedIn) {
                    LoginScreen(
                        state = state,
                        onLogin = store::connectLive,
                        onDemoLogin = store::enterDemoMode,
                    )
                } else {
                    MessengerShell(
                        state = state,
                        store = store,
                        avatarLoader = avatarLoader,
                        onPickAvatarFile = onPickAvatarFile,
                        onUploadAvatar = onUploadAvatar,
                        onPickWavFile = onPickWavFile,
                        onPickKolobokFolder = onPickKolobokFolder,
                        onRequestNowPlayingAccess = onRequestNowPlayingAccess,
                        isNowPlayingGranted = isNowPlayingGranted,
                        mediaCallbacks = mediaCallbacks,
                    )
                }
            }
            if (state.isAppLocked) {
                PasscodeLockOverlay(
                    hideNotificationText = state.passcodeSettings.hideNotificationText,
                    onUnlock = store::verifyAndUnlock,
                    onForgotAndLogout = store::forgotPasscodeAndLogout,
                )
            }
            }
        }
    }
}

@Composable
private fun MessengerShell(
    state: MessengerUiState,
    store: MessengerStore,
    avatarLoader: (String) -> ImageBitmap?,
    onPickAvatarFile: ((String) -> Unit) -> Unit,
    onUploadAvatar: (String) -> Unit,
    onPickWavFile: ((String) -> Unit) -> Unit,
    onPickKolobokFolder: ((String) -> Unit) -> Unit,
    onRequestNowPlayingAccess: () -> Unit,
    isNowPlayingGranted: Boolean,
    mediaCallbacks: MediaUiCallbacks,
) {
    val palette = LocalJimmColors.current
    val activeContact = remember(state.contacts, state.activeContactId) {
        state.contacts.firstOrNull { it.id == state.activeContactId }
    }
    val animDuration = if (state.metrics.reducedMotion) 1 else 220

    BoxWithConstraints(
        modifier = Modifier.fillMaxSize().background(palette.background),
    ) {
        val isCompact = maxWidth < 680.dp
        if (isCompact) {
            // Прыгучий физический переход Список чатов ↔ Чат на GPU (60/120 FPS)
            AnimatedContent(
                targetState = activeContact?.id,
                transitionSpec = {
                    val openingChat = targetState != null
                    val sp = JimmMotion.snappySpring<androidx.compose.ui.unit.IntOffset>(state.metrics.reducedMotion)
                    val fade = tween<Float>(if (state.metrics.reducedMotion) 1 else 160)
                    if (openingChat) {
                        (slideInHorizontally(sp) { it } + fadeIn(fade)) togetherWith
                            (slideOutHorizontally(sp) { -it / 4 } + fadeOut(fade))
                    } else {
                        (slideInHorizontally(sp) { -it / 4 } + fadeIn(fade)) togetherWith
                            (slideOutHorizontally(sp) { it } + fadeOut(fade))
                    }
                },
                label = "compactPaneNav",
                modifier = Modifier.fillMaxSize(),
            ) { contactId ->
                val contact = state.contacts.firstOrNull { it.id == contactId }
                if (contact == null) {
                    SidebarPane(
                        state = state,
                        store = store,
                        avatarLoader = avatarLoader,
                        isCompact = true,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    // Системный жест/кнопка «Назад» возвращает к списку контактов вместо выхода на рабочий стол
                    JimmBackHandler(enabled = true) {
                        store.selectContact(null)
                    }
                    ChatPane(
                        contact = contact,
                        messages = state.messagesByContact[contact.id].orEmpty(),
                        showBackButton = true,
                        isCompact = true,
                        onBack = { store.selectContact(null) },
                        state = state,
                        store = store,
                        mediaCallbacks = mediaCallbacks,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
        } else {
            Row(modifier = Modifier.fillMaxSize()) {
                SidebarPane(
                    state = state,
                    store = store,
                    avatarLoader = avatarLoader,
                    isCompact = false,
                    modifier = Modifier.width(316.dp).fillMaxHeight(),
                )
                Box(modifier = Modifier.width(1.dp).fillMaxHeight().background(palette.border))
                if (activeContact != null) {
                    ChatPane(
                        contact = activeContact,
                        messages = state.messagesByContact[activeContact.id].orEmpty(),
                        showBackButton = false,
                        isCompact = false,
                        onBack = {},
                        state = state,
                        store = store,
                        mediaCallbacks = mediaCallbacks,
                        modifier = Modifier.weight(1f).fillMaxHeight(),
                    )
                } else {
                    Box(
                        modifier = Modifier.weight(1f).fillMaxHeight().background(palette.surface),
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.padding(24.dp),
                        ) {
                            JimboMascot1A(size = 104.dp, mood = JimboMood.WAVE)
                            Text("О-оу! Погнали болтать?", color = palette.textPrimary, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                            Text(
                                "Выбери собеседника слева, открой Избранное или загляни в живые группы и каналы.",
                                color = palette.textSecondary,
                                fontSize = 13.sp,
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                QuickServiceChip(JimmIcons.Bookmark, "Избранное", Color(0xFFF59E0B), onClick = store::openSavedMessages)
                                QuickServiceChip(JimmIcons.Users, "Группы", Color(0xFF38BDF8), onClick = { store.sendBotCommandTo("11121", "!all", "PrivateChats") })
                                QuickServiceChip(JimmIcons.Megaphone, "Каналы", palette.accent, onClick = { store.sendBotCommandTo("11114", "!channels", "Channels") })
                            }
                        }
                    }
                }
            }
        }

        AnimatedVisibility(
            visible = state.showContactDrawer && activeContact != null,
            enter = slideInHorizontally(tween(animDuration)) { it / 2 } + fadeIn(tween(animDuration)),
            exit = slideOutHorizontally(tween(animDuration)) { it / 2 } + fadeOut(tween(animDuration)),
        ) {
            activeContact?.let { c ->
                ContactInfoDrawer(
                    contact = c,
                    folders = state.folders,
                    messages = state.messagesByContact[c.id].orEmpty(),
                    isCompact = isCompact,
                    onSelectRoute = store::switchActiveContactRoute,
                    onToggleMute = { store.toggleMuteContact(c.id) },
                    onTogglePin = { store.togglePinContact(c.id) },
                    onToggleArchive = { store.toggleArchiveContact(c.id) },
                    onMoveToFolder = { fid -> store.moveContactToFolder(c.id, fid) },
                    onBan = { store.banContact(c.id) },
                    onDelete = { store.deleteContact(c.id) },
                    onClose = { store.toggleContactDrawer(false) },
                )
            }
        }
        AnimatedVisibility(
            visible = state.showSettingsModal,
            enter = if (isCompact) {
                slideInHorizontally(tween(animDuration)) { it / 2 } + fadeIn(tween(animDuration))
            } else {
                scaleIn(tween(animDuration), initialScale = 0.94f) + fadeIn(tween(animDuration))
            },
            exit = if (isCompact) {
                slideOutHorizontally(tween(animDuration)) { it / 2 } + fadeOut(tween(animDuration))
            } else {
                scaleOut(tween(animDuration), targetScale = 0.96f) + fadeOut(tween(animDuration))
            },
        ) {
            SettingsAndLabModal(
                state = state,
                store = store,
                avatarLoader = avatarLoader,
                onPickAvatarFile = onPickAvatarFile,
                onUploadAvatar = onUploadAvatar,
                onPickWavFile = onPickWavFile,
                onPickKolobokFolder = onPickKolobokFolder,
                onRequestNowPlayingAccess = onRequestNowPlayingAccess,
                isNowPlayingGranted = isNowPlayingGranted,
            )
        }
        AnimatedVisibility(
            visible = state.showPresenceSheet,
            enter = if (isCompact) {
                slideInVertically(tween(animDuration)) { it } + fadeIn(tween(animDuration))
            } else {
                scaleIn(tween(animDuration), initialScale = 0.94f) + fadeIn(tween(animDuration))
            },
            exit = if (isCompact) {
                slideOutVertically(tween(animDuration)) { it } + fadeOut(tween(animDuration))
            } else {
                scaleOut(tween(animDuration), targetScale = 0.96f) + fadeOut(tween(animDuration))
            },
        ) {
            PresenceQuickModal(
                currentMainStatus = state.selfMainStatus,
                currentXStatus = state.selfXStatus,
                isOnlineConnected = state.isOnlineConnected,
                isManualOffline = state.isManualOffline,
                isDemoMode = state.isDemoMode,
                onPickMainStatus = store::setSelfMainStatus,
                onPickXStatus = store::setSelfXStatus,
                onDisconnectManual = store::disconnectManual,
                onReconnect = store::reconnectNow,
                onClose = { store.togglePresenceSheet(false) },
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SidebarPane(
    state: MessengerUiState,
    store: MessengerStore,
    avatarLoader: (String) -> ImageBitmap?,
    isCompact: Boolean,
    modifier: Modifier = Modifier,
) {
    val palette = LocalJimmColors.current
    val metrics = LocalJimmMetrics.current
    val activeFolderId = state.folders.getOrNull(state.selectedFolderIndex)?.id ?: "all"
    val bannedSet = remember(state.privacySettings.banned) { state.privacySettings.banned.map { it.address }.toSet() }
    var contactMenuId by remember { mutableStateOf<String?>(null) }
    var showNewFolderRow by remember { mutableStateOf(false) }
    var newFolderName by remember { mutableStateOf("") }
    var showSearchBar by remember { mutableStateOf(state.searchQuery.isNotEmpty()) }
    val selfAvatarBitmap = remember(state.selfProfile.avatarImagePath) {
        state.selfProfile.avatarImagePath?.let(avatarLoader)
    }

    val archivedCount = remember(state.contacts, bannedSet, state.privacySettings.hideBannedCompletely) {
        state.contacts.count { c ->
            val notHiddenBan = !(state.privacySettings.hideBannedCompletely && c.id in bannedSet)
            notHiddenBan && c.isArchived
        }
    }

    val filteredContacts = remember(
        state.contacts,
        activeFolderId,
        state.searchQuery,
        bannedSet,
        state.privacySettings.hideBannedCompletely,
        state.showArchivedChats,
        state.chatSortMode,
    ) {
        val q = state.searchQuery.trim().lowercase()
        val list = state.contacts.filter { c ->
            val notHiddenBan = !(state.privacySettings.hideBannedCompletely && c.id in bannedSet)
            val archiveMatch = if (q.isNotEmpty()) true else c.isArchived == state.showArchivedChats
            notHiddenBan &&
                archiveMatch &&
                (activeFolderId == "all" || c.groupId == activeFolderId) &&
                (q.isEmpty() || c.displayName.lowercase().contains(q) || c.id.lowercase().contains(q))
        }
        when (state.chatSortMode) {
            ChatSortMode.ACTIVITY -> list.sortedWith(
                compareByDescending<ContactUi> { it.isPinned }
                    .thenByDescending { it.unreadCount > 0 }
                    .thenByDescending { it.lastActivityMs }
                    .thenBy { statusRankFor(it.statusCode) }
                    .thenBy { it.displayName.lowercase() },
            )
            ChatSortMode.ALPHA -> list.sortedWith(
                compareByDescending<ContactUi> { it.isPinned }
                    .thenBy { it.displayName.lowercase() },
            )
            ChatSortMode.STATUS -> list.sortedWith(
                compareByDescending<ContactUi> { it.isPinned }
                    .thenBy { statusRankFor(it.statusCode) }
                    .thenByDescending { it.lastActivityMs }
                    .thenBy { it.displayName.lowercase() },
            )
        }
    }

    JimmBackHandler(enabled = showSearchBar) { showSearchBar = false; store.updateSearch("") }
    JimmBackHandler(enabled = state.showArchivedChats) { store.toggleShowArchived(false) }

    Column(modifier = modifier.background(palette.background)) {
        // Шапка профиля + кнопка настроек
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = if (isCompact) 12.dp else 10.dp, vertical = if (isCompact) 10.dp else 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(14.dp))
                    .clickable { store.togglePresenceSheet(true) }
                    .padding(4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                val avSize = if (isCompact) 42.dp else 38.dp
                if (selfAvatarBitmap != null) {
                    Box(modifier = Modifier.size(avSize)) {
                        Image(
                            bitmap = selfAvatarBitmap,
                            contentDescription = "Мой аватар",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.matchParentSize().clip(CircleShape),
                        )
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .size(13.dp)
                                .clip(CircleShape)
                                .background(palette.background)
                                .padding(1.5.dp)
                                .clip(CircleShape)
                                .background(selfEffectiveStatusColor(state, palette)),
                        )
                    }
                } else {
                    JimmAvatar(
                        initials = state.selfProfile.nickname.ifBlank { state.selfUin },
                        avatarColors = AvatarColors(palette.accent, Color(0xFF0EA5E9)),
                        statusColor = selfEffectiveStatusColor(state, palette),
                        size = avSize,
                    )
                }
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            state.selfProfile.nickname.ifBlank { state.selfUin },
                            color = palette.textPrimary,
                            fontSize = if (isCompact) 15.sp else 13.5.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            state.selfXStatus,
                            color = palette.accent,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(palette.accentSoft)
                                .padding(horizontal = 7.dp, vertical = 2.dp),
                        )
                    }
                    Text(
                        when {
                            state.isDemoMode -> "${statusLabelFor(state.selfMainStatus)} · ${state.selfServerLabel}"
                            state.isManualOffline -> "Офлайн (вручную) · ${state.selfServerLabel}"
                            state.isReconnecting -> "Переподключение… · ${state.selfServerLabel}"
                            state.isConnecting -> "Подключение… · ${state.selfServerLabel}"
                            !state.isOnlineConnected -> "Нет связи · ${state.selfServerLabel}"
                            else -> "${statusLabelFor(state.selfMainStatus)} · ${state.selfServerLabel}"
                        },
                        color = when {
                            state.isDemoMode || state.isManualOffline -> palette.textSecondary
                            state.isConnecting || state.isReconnecting -> palette.statusAway
                            !state.isOnlineConnected -> palette.statusDnd
                            else -> palette.textSecondary
                        },
                        fontSize = if (isCompact) 11.5.sp else 10.5.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
                if (state.passcodeSettings.enabled && !state.isDemoMode) {
                    Box(
                        modifier = Modifier
                            .size(if (isCompact) 34.dp else 30.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(palette.surface)
                            .border(0.6.dp, palette.border, RoundedCornerShape(10.dp))
                            .jimboBouncyClickable(pressedScale = 0.88f) { store.lockAppNow() },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(JimmIcons.Lock, contentDescription = "Заблокировать", tint = palette.accent, modifier = Modifier.size(15.dp))
                    }
                }
                Box(
                    modifier = Modifier
                        .size(if (isCompact) 34.dp else 30.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (showSearchBar || state.searchQuery.isNotEmpty()) palette.accentSoft else palette.surface)
                        .border(0.6.dp, palette.border, RoundedCornerShape(10.dp))
                        .jimboBouncyClickable(pressedScale = 0.88f) {
                            showSearchBar = !showSearchBar
                            if (!showSearchBar) store.updateSearch("")
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(JimmIcons.Search, contentDescription = "Поиск", tint = if (showSearchBar || state.searchQuery.isNotEmpty()) palette.accent else palette.textPrimary, modifier = Modifier.size(16.dp))
                }
                Box(
                    modifier = Modifier
                        .size(if (isCompact) 34.dp else 30.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(palette.surface)
                        .border(0.6.dp, palette.border, RoundedCornerShape(10.dp))
                        .jimboBouncyClickable(pressedScale = 0.88f) {
                            val all = ChatSortMode.entries
                            val next = all[(state.chatSortMode.ordinal + 1) % all.size]
                            store.setChatSortModeWithNotice(next)
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(JimmIcons.Sort, contentDescription = "Сортировка: ${state.chatSortMode.label}", tint = palette.accent, modifier = Modifier.size(16.dp))
                }
                Box(
                    modifier = Modifier
                        .size(if (isCompact) 34.dp else 30.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(palette.surface)
                        .border(0.6.dp, palette.border, RoundedCornerShape(10.dp))
                        .jimboBouncyClickable(pressedScale = 0.88f) { store.toggleSettingsModal(true) },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(JimmIcons.Settings, contentDescription = "Настройки", tint = palette.textPrimary, modifier = Modifier.size(16.dp))
                }
            }
        }

        // Явный баннер демо-режима с кнопкой выхода в 1 тап
        if (state.isDemoMode) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = if (isCompact) 12.dp else 10.dp, vertical = 4.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(palette.statusAway.copy(alpha = 0.14f))
                    .border(1.dp, palette.statusAway.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(JimmIcons.Info, contentDescription = null, tint = palette.statusAway, modifier = Modifier.size(16.dp))
                Text(
                    "Демо-режим (без сети)",
                    color = palette.statusAway,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(9.dp))
                        .background(palette.statusAway)
                        .jimboBouncyClickable(pressedScale = 0.92f) { store.logout() }
                        .padding(horizontal = 10.dp, vertical = 5.dp),
                ) {
                    Text("Выйти", color = Color(0xFF1F1600), fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                }
            }
        }

        // Баннер системного Share With (ACTION_SEND): выберите чат для вставки текста
        val sharedPending = state.pendingSharedText
        if (!sharedPending.isNullOrBlank()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = if (isCompact) 12.dp else 10.dp, vertical = 4.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(palette.accentSoft)
                    .border(1.dp, palette.accent.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(JimmIcons.Reply, contentDescription = null, tint = palette.accent, modifier = Modifier.size(16.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text("Поделиться — выберите чат", color = palette.accent, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
                    Text(sharedPending, color = palette.textPrimary, fontSize = 11.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Box(
                    modifier = Modifier.size(26.dp).clip(CircleShape).clickable { store.cancelSharedText() },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(JimmIcons.Close, contentDescription = "Отмена", tint = palette.textSecondary, modifier = Modifier.size(14.dp))
                }
            }
        }

        // Поиск разворачивается по иконке 🔍 в шапке (экономит ~50dp высоты экрана)
        AnimatedVisibility(visible = showSearchBar || state.searchQuery.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = if (isCompact) 12.dp else 10.dp, vertical = 2.dp)
                    .height(if (isCompact) 38.dp else 34.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(palette.surface)
                    .border(0.6.dp, palette.border, RoundedCornerShape(12.dp))
                    .padding(horizontal = 11.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(JimmIcons.Search, contentDescription = null, tint = palette.textSecondary, modifier = Modifier.size(15.dp))
                BasicTextField(
                    value = state.searchQuery,
                    onValueChange = store::updateSearch,
                    singleLine = true,
                    textStyle = TextStyle(color = palette.textPrimary, fontSize = if (isCompact) 13.sp else 12.sp),
                    cursorBrush = SolidColor(palette.accent),
                    modifier = Modifier.weight(1f),
                    decorationBox = { inner ->
                        if (state.searchQuery.isEmpty()) Text("Поиск контакта или UIN…", color = palette.textSecondary, fontSize = if (isCompact) 13.sp else 12.sp)
                        inner()
                    },
                )
                if (state.searchQuery.isNotBlank() && state.searchQuery.all(Char::isDigit)) {
                    Text(
                        "+ Чат",
                        color = palette.accent,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.clickable {
                            store.addOrOpenContactByUin(state.searchQuery)
                            store.updateSearch("")
                            showSearchBar = false
                        },
                    )
                } else if (state.searchQuery.isNotEmpty()) {
                    Icon(
                        JimmIcons.Close,
                        contentDescription = "Очистить",
                        tint = palette.textSecondary,
                        modifier = Modifier.size(15.dp).clickable { store.updateSearch("") },
                    )
                }
            }
        }

        // Компактная строка папок SSI + "+"
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = if (isCompact) 12.dp else 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            ElasticFolderTabs(
                tabs = state.folders.map { it.title },
                selectedIndex = state.selectedFolderIndex,
                onSelect = store::selectFolder,
                modifier = Modifier.weight(1f),
            )
            Box(
                modifier = Modifier
                    .size(30.dp)
                    .clip(RoundedCornerShape(9.dp))
                    .background(if (showNewFolderRow) palette.accentSoft else palette.surface)
                    .border(0.6.dp, palette.border, RoundedCornerShape(9.dp))
                    .clickable { showNewFolderRow = !showNewFolderRow },
                contentAlignment = Alignment.Center,
            ) {
                Icon(JimmIcons.Plus, contentDescription = "Новая папка", tint = if (showNewFolderRow) palette.accent else palette.textPrimary, modifier = Modifier.size(15.dp))
            }
        }

        AnimatedVisibility(visible = showNewFolderRow) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = if (isCompact) 12.dp else 10.dp, vertical = 6.dp)
                    .clip(RoundedCornerShape(11.dp))
                    .background(palette.surface)
                    .border(0.6.dp, palette.border, RoundedCornerShape(11.dp))
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                BasicTextField(
                    value = newFolderName,
                    onValueChange = { newFolderName = it },
                    singleLine = true,
                    textStyle = TextStyle(color = palette.textPrimary, fontSize = 13.sp),
                    cursorBrush = SolidColor(palette.accent),
                    modifier = Modifier.weight(1f).onPreviewKeyEvent { ev ->
                        if (ev.type == KeyEventType.KeyDown && (ev.key == Key.Enter || ev.key == Key.NumPadEnter)) {
                            if (newFolderName.isNotBlank()) { store.createFolder(newFolderName); newFolderName = ""; showNewFolderRow = false }
                            true
                        } else false
                    },
                    decorationBox = { inner ->
                        if (newFolderName.isEmpty()) Text("Название папки…", color = palette.textSecondary, fontSize = 12.5.sp)
                        inner()
                    },
                )
                Text(
                    "Создать",
                    color = palette.accent,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier.clickable {
                        if (newFolderName.isNotBlank()) { store.createFolder(newFolderName); newFolderName = ""; showNewFolderRow = false }
                    },
                )
            }
        }

        Spacer(Modifier.height(4.dp))
        // Компактные быстрые сервисы (в 1 узкую строку, без дублирования подписи сортировки и баннера переподключения)
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = if (isCompact) 12.dp else 10.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            QuickServiceChip(
                icon = JimmIcons.Bookmark,
                label = "Избранное",
                tint = Color(0xFFF59E0B),
                modifier = Modifier.weight(1f),
                onClick = store::openSavedMessages,
            )
            QuickServiceChip(
                icon = JimmIcons.Users,
                label = "Группы",
                tint = Color(0xFF38BDF8),
                modifier = Modifier.weight(1f),
                onClick = { store.sendBotCommandTo("11121", "!all", "PrivateChats") },
            )
            QuickServiceChip(
                icon = JimmIcons.Megaphone,
                label = "Каналы",
                tint = palette.accent,
                modifier = Modifier.weight(1f),
                onClick = { store.sendBotCommandTo("11114", "!channels", "Channels") },
            )
        }

        Spacer(Modifier.height(5.dp))
        Box(Modifier.fillMaxWidth().height(1.dp).background(palette.border))

        // Показываем баннер ТОЛЬКО при окончательном обрыве (во время подключения/переподключения статус уже в шапке!)
        if (!state.isConnecting && !state.isReconnecting) {
            ConnectionStatusBanner(state = state, onReconnect = store::reconnectNow)
        }

        if (state.showArchivedChats && state.searchQuery.isBlank()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(palette.surface)
                    .clickable { store.toggleShowArchived(false) }
                    .padding(horizontal = 12.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(JimmIcons.Back, contentDescription = "Назад", tint = palette.accent, modifier = Modifier.size(16.dp))
                Text("Архив чатов ($archivedCount)", color = palette.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            }
            Box(Modifier.fillMaxWidth().height(0.8.dp).background(palette.border))
        }

        val d = metrics.density
        val density = LocalDensity.current
        val maxPullPx = with(density) { 104.dp.toPx() }
        val triggerPullPx = with(density) { 64.dp.toPx() }
        var pullPx by remember { mutableFloatStateOf(0f) }
        val animatedPullPx by animateFloatAsState(
            targetValue = pullPx,
            animationSpec = JimmMotion.bouncyPop(metrics.reducedMotion),
            label = "rubberPullY",
        )
        val pullConn = remember(maxPullPx, triggerPullPx) {
            object : NestedScrollConnection {
                override fun onPreScroll(available: androidx.compose.ui.geometry.Offset, source: NestedScrollSource): androidx.compose.ui.geometry.Offset {
                    if (source == NestedScrollSource.UserInput && available.y < 0f && pullPx > 0f) {
                        val consumed = (-available.y).coerceAtMost(pullPx)
                        pullPx -= consumed
                        return androidx.compose.ui.geometry.Offset(0f, -consumed)
                    }
                    return androidx.compose.ui.geometry.Offset.Zero
                }

                override fun onPostScroll(
                    consumed: androidx.compose.ui.geometry.Offset,
                    available: androidx.compose.ui.geometry.Offset,
                    source: NestedScrollSource,
                ): androidx.compose.ui.geometry.Offset {
                    if (source == NestedScrollSource.UserInput && available.y > 0f) {
                        val resistance = 0.46f * (1f - (pullPx / maxPullPx).coerceIn(0f, 0.85f))
                        pullPx = (pullPx + available.y * resistance).coerceIn(0f, maxPullPx)
                        return androidx.compose.ui.geometry.Offset(0f, available.y)
                    }
                    return androidx.compose.ui.geometry.Offset.Zero
                }

                override suspend fun onPreFling(available: Velocity): Velocity {
                    if (pullPx >= triggerPullPx) {
                        store.refreshFromPull()
                    }
                    pullPx = 0f
                    return Velocity.Zero
                }
            }
        }
        Box(modifier = Modifier.weight(1f).fillMaxWidth().nestedScroll(pullConn)) {
            if (animatedPullPx > 4f) {
                val frac = (animatedPullPx / triggerPullPx).coerceIn(0f, 1.35f)
                Row(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 8.dp)
                        .graphicsLayer {
                            alpha = frac.coerceIn(0f, 1f)
                            val sc = 0.6f + 0.42f * frac.coerceIn(0f, 1.15f)
                            scaleX = sc
                            scaleY = sc
                        },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    JimboIcon1D(
                        size = 24.dp,
                        modifier = Modifier.graphicsLayer { rotationZ = animatedPullPx * 2.2f },
                    )
                    Text(
                        if (pullPx >= triggerPullPx) "Отпусти для обновления!" else "Потяни вниз…",
                        color = palette.accent,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
            LazyColumn(
                modifier = Modifier.fillMaxSize().graphicsLayer { translationY = animatedPullPx },
                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(if (isCompact) 3.dp else d.rowGap),
            ) {
            if (!state.showArchivedChats && state.searchQuery.isBlank() && archivedCount > 0) {
                item(key = "__archive_row__", contentType = "archive") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(13.dp))
                            .background(palette.surface)
                            .clickable { store.toggleShowArchived(true) }
                            .padding(horizontal = 10.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(if (isCompact) 36.dp else 32.dp)
                                .clip(CircleShape)
                                .background(palette.surfaceVariant),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(JimmIcons.Archive, contentDescription = null, tint = palette.textSecondary, modifier = Modifier.size(16.dp))
                        }
                        Text("Архив чатов", color = palette.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                        Text(
                            "$archivedCount",
                            color = palette.textSecondary,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(palette.surfaceVariant)
                                .padding(horizontal = 7.dp, vertical = 2.dp),
                        )
                    }
                }
            }
            items(filteredContacts, key = { it.id }, contentType = { "contact" }) { contact ->
                val isSelected = !isCompact && contact.id == state.activeContactId
                val route = contact.routes.getOrElse(contact.activeRouteIndex) { contact.peerId }
                val lastMsg = state.messagesByContact[contact.id]?.lastOrNull()
                val draftText = state.draftsByContact[contact.id]?.takeIf { it.isNotBlank() }
                val subtitle = lastMsg?.text?.lines()?.firstOrNull()
                    ?: listOfNotNull(contact.xStatus.takeIf { it.isNotBlank() }, contact.clientLabel.takeIf { it.isNotBlank() }).joinToString(" · ")
                Box {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(13.dp))
                            .background(if (isSelected) palette.accentSoft else Color.Transparent)
                            .pointerInput(contact.id) {
                                awaitPointerEventScope {
                                    while (true) {
                                        val event = awaitPointerEvent()
                                        if (event.type == PointerEventType.Press && event.buttons.isSecondaryPressed) {
                                            contactMenuId = contact.id
                                        }
                                    }
                                }
                            }
                            .combinedClickable(
                                onClick = { store.selectContact(contact.id) },
                                onLongClick = { contactMenuId = contact.id },
                            )
                            .padding(horizontal = 10.dp, vertical = if (isCompact) (d.rowPadV + 3.dp) else d.rowPadV),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        if (contact.id == state.selfUin) {
                            Box(
                                modifier = Modifier
                                    .size(if (isCompact) (d.avatarSize + 6.dp) else d.avatarSize)
                                    .clip(CircleShape)
                                    .background(Color(0xFFF59E0B).copy(alpha = 0.22f))
                                    .border(1.dp, Color(0xFFF59E0B).copy(alpha = 0.55f), CircleShape),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(JimmIcons.Bookmark, contentDescription = "Избранное", tint = Color(0xFFF59E0B), modifier = Modifier.size(20.dp))
                            }
                        } else {
                            JimmAvatar(
                                initials = contact.displayName,
                                avatarColors = avatarGradientFor(contact.id),
                                statusColor = statusColorFor(contact.statusCode, palette),
                                size = if (isCompact) (d.avatarSize + 6.dp) else d.avatarSize,
                            )
                        }
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(
                                    text = contact.displayName,
                                    color = palette.textPrimary,
                                    fontSize = if (isCompact) 14.5.sp else 12.5.sp,
                                    lineHeight = if (isCompact) 18.sp else 15.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                                if (contact.isPinned) Icon(JimmIcons.Pin, contentDescription = null, tint = palette.textSecondary, modifier = Modifier.size(12.dp))
                                if (contact.isMuted) Icon(JimmIcons.Mute, contentDescription = null, tint = palette.textSecondary, modifier = Modifier.size(12.dp))
                                if (lastMsg != null) {
                                    if (lastMsg.outgoing) {
                                        val (tick, tint) = when (lastMsg.ackLevel) {
                                            2 -> "✓✓" to palette.accent
                                            1 -> "✓" to palette.accent
                                            -1 -> "!" to palette.statusDnd
                                            else -> "·" to palette.textSecondary
                                        }
                                        Text(tick, color = tint, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                    }
                                    Text(lastMsg.timeLabel, color = palette.textSecondary, fontSize = 10.sp, maxLines = 1, softWrap = false)
                                }
                                if (metrics.protocolBadgeStyle != ProtocolBadgeStyle.HIDDEN) {
                                    ProtocolBadge(
                                        label = protocolLabel(route.protocolId),
                                        color = protocolColor(route.protocolId, palette),
                                        compactDot = metrics.protocolBadgeStyle == ProtocolBadgeStyle.DOT,
                                    )
                                }
                                if (contact.unreadCount > 0) {
                                    AnimatedContent(
                                        targetState = contact.unreadCount,
                                        transitionSpec = {
                                            (scaleIn(JimmMotion.bouncyPop(metrics.reducedMotion), initialScale = 0.5f) + fadeIn(tween(120))) togetherWith fadeOut(tween(80))
                                        },
                                        label = "unreadBadgePop",
                                    ) { cnt ->
                                        Box(
                                            modifier = Modifier
                                                .clip(CircleShape)
                                                .background(if (contact.isMuted) palette.textSecondary else palette.accent)
                                                .padding(horizontal = 6.dp, vertical = 1.dp),
                                        ) {
                                            Text("$cnt", color = Color(0xFF04210F), fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                            }
                            if (draftText != null) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text("Черновик:", color = palette.statusAway, fontSize = if (isCompact) 12.sp else 10.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false)
                                    Text(
                                        text = draftText.lines().firstOrNull().orEmpty(),
                                        color = palette.textSecondary,
                                        fontSize = if (isCompact) 12.sp else 10.5.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            } else {
                                Text(
                                    text = subtitle,
                                    color = palette.textSecondary,
                                    fontSize = if (isCompact) 12.5.sp else 11.sp,
                                    lineHeight = if (isCompact) 16.sp else 14.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }

                    DropdownMenu(
                        expanded = contactMenuId == contact.id,
                        onDismissRequest = { contactMenuId = null },
                    ) {
                        DropdownMenuItem(
                            text = { Text(if (contact.isPinned) "Открепить" else "Закрепить сверху", fontSize = 13.sp) },
                            onClick = { store.togglePinContact(contact.id); contactMenuId = null },
                        )
                        DropdownMenuItem(
                            text = { Text(if (contact.isArchived) "Вернуть из архива" else "В архив", fontSize = 13.sp) },
                            onClick = { store.toggleArchiveContact(contact.id); contactMenuId = null },
                        )
                        DropdownMenuItem(
                            text = { Text(if (contact.isMuted) "Включить звук" else "Без звука (мьют)", fontSize = 13.sp) },
                            onClick = { store.toggleMuteContact(contact.id); contactMenuId = null },
                        )
                        state.folders.filter { it.id != "all" }.forEach { folder ->
                            val inFolder = contact.groupId == folder.id
                            DropdownMenuItem(
                                text = { Text("В папку «${folder.title}»${if (inFolder) " ✓" else ""}", fontSize = 13.sp) },
                                onClick = { store.moveContactToFolder(contact.id, folder.id); contactMenuId = null },
                            )
                        }
                        DropdownMenuItem(
                            text = { Text("Забанить", color = palette.statusAway, fontSize = 13.sp) },
                            onClick = { store.banContact(contact.id); contactMenuId = null },
                        )
                        DropdownMenuItem(
                            text = { Text("Удалить контакт", color = palette.statusDnd, fontSize = 13.sp) },
                            onClick = { store.deleteContact(contact.id); contactMenuId = null },
                        )
                    }
                }
            }

            if (state.searchQuery.trim().length >= 2 && state.globalSearchHits.isNotEmpty()) {
                item(key = "__global_hits_header__", contentType = "searchHeader") {
                    Text(
                        "Сообщения (${state.globalSearchHits.size})",
                        color = palette.accent,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    )
                }
                items(state.globalSearchHits, key = { "${it.chatId}|${it.messageUid}" }, contentType = { "searchHit" }) { hit ->
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(palette.surface)
                            .clickable { store.openGlobalSearchHit(hit) }
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(hit.chatTitle, color = palette.textPrimary, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                            Text(hit.timeLabel, color = palette.textSecondary, fontSize = 10.5.sp)
                        }
                        Text(
                            if (hit.outgoing) "Вы: ${hit.text}" else hit.text,
                            color = palette.textSecondary,
                            fontSize = 12.sp,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ChatPane(
    contact: ContactUi,
    messages: List<MessageUi>,
    showBackButton: Boolean,
    isCompact: Boolean,
    onBack: () -> Unit,
    state: MessengerUiState,
    store: MessengerStore,
    mediaCallbacks: MediaUiCallbacks,
    modifier: Modifier = Modifier,
) {
    val palette = LocalJimmColors.current
    val metrics = LocalJimmMetrics.current
    @Suppress("DEPRECATION")
    val clipboard = LocalClipboardManager.current
    val listState = rememberLazyListState()
    val draft = state.draftsByContact[contact.id].orEmpty()
    val replyTarget = state.replyTargetByContact[contact.id]
    var contextMenuMsgUid by remember(contact.id) { mutableStateOf<String?>(null) }
    var forwardMsg by remember(contact.id) { mutableStateOf<MessageUi?>(null) }
    var showAttachDialog by remember(contact.id) { mutableStateOf(false) }
    var selectedUids by remember(contact.id) { mutableStateOf(emptySet<String>()) }
    var showSmileyPicker by remember(contact.id) { mutableStateOf(false) }
    var smileyTab by remember { mutableStateOf(0) }
    var showChatSearch by remember(contact.id) { mutableStateOf(false) }
    var chatSearchQuery by remember(contact.id) { mutableStateOf("") }
    var searchHitPos by remember(contact.id) { mutableStateOf(0) }
    val activeRoute = contact.routes.getOrElse(contact.activeRouteIndex) { contact.peerId }
    val d = metrics.density
    // 120 FPS скролл: запоминаем уже существующие сообщения при открытии чата, чтобы анимировались ТОЛЬКО новые пузыри
    val seenMsgUids = remember(contact.id) { messages.map { it.uid }.toMutableSet() }

    // Внутренние состояния чата перехватывают «Назад» ДО выхода в список контактов
    JimmBackHandler(enabled = forwardMsg != null) { forwardMsg = null }
    JimmBackHandler(enabled = showAttachDialog) { showAttachDialog = false }
    JimmBackHandler(enabled = selectedUids.isNotEmpty()) { selectedUids = emptySet() }
    JimmBackHandler(enabled = replyTarget != null) { store.setReplyTarget(contact.id, null) }
    JimmBackHandler(enabled = showChatSearch) { showChatSearch = false; chatSearchQuery = "" }
    JimmBackHandler(enabled = showSmileyPicker) { showSmileyPicker = false }

    val matchingIndices = remember(messages, chatSearchQuery) {
        val q = chatSearchQuery.trim().lowercase()
        if (q.isEmpty()) emptyList()
        else messages.mapIndexedNotNull { i, m -> if (m.text.lowercase().contains(q)) i else null }
    }
    LaunchedEffect(searchHitPos, matchingIndices) {
        if (matchingIndices.isNotEmpty()) {
            val targetIdx = matchingIndices[searchHitPos.coerceIn(0, matchingIndices.lastIndex)]
            listState.animateScrollToItem(targetIdx)
        }
    }

    LaunchedEffect(state.highlightMessageUid, messages.size) {
        val target = state.highlightMessageUid ?: return@LaunchedEffect
        val idx = messages.indexOfFirst { it.uid == target }
        if (idx >= 0) {
            listState.animateScrollToItem(idx)
        }
    }

    fun toggleSelect(uid: String) {
        selectedUids = if (uid in selectedUids) selectedUids - uid else selectedUids + uid
    }

    LaunchedEffect(messages.size) {
        if (state.highlightMessageUid == null && messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.lastIndex)
        }
    }

    Column(modifier = modifier.background(palette.surface)) {
        // Шапка чата
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(palette.background)
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.weight(1f)) {
                if (showBackButton) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(palette.surface)
                            .clickable(onClick = onBack),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(JimmIcons.Back, contentDescription = "Назад", tint = palette.textPrimary, modifier = Modifier.size(19.dp))
                    }
                }
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(14.dp))
                        .clickable { store.toggleContactDrawer(true) }
                        .padding(4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    JimmAvatar(
                        initials = contact.displayName,
                        avatarColors = avatarGradientFor(contact.id),
                        statusColor = statusColorFor(contact.statusCode, palette),
                        size = 38.dp,
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            contact.displayName,
                            color = palette.textPrimary,
                            fontSize = if (isCompact) 15.sp else 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (contact.isTyping) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                Text("печатает", color = palette.accent, fontSize = 11.5.sp, fontWeight = FontWeight.Medium)
                                TypingDotsIndicator(color = palette.accent, dotSize = 4.dp)
                            }
                        } else {
                            Text(
                                "${contact.xStatus.ifBlank { statusLabelFor(contact.statusCode) }} · ${contact.clientLabel}",
                                color = palette.textSecondary,
                                fontSize = 11.5.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                if (contact.isMuted) Icon(JimmIcons.Mute, contentDescription = null, tint = palette.textSecondary, modifier = Modifier.size(15.dp))
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(RoundedCornerShape(11.dp))
                        .background(if (showChatSearch) palette.accentSoft else palette.surface)
                        .clickable {
                            showChatSearch = !showChatSearch
                            if (!showChatSearch) chatSearchQuery = ""
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(JimmIcons.Search, contentDescription = "Поиск", tint = if (showChatSearch) palette.accent else palette.textPrimary, modifier = Modifier.size(16.dp))
                }
                if (!isCompact) {
                    ProtocolBadge(protocolLabel(activeRoute.protocolId), protocolColor(activeRoute.protocolId, palette), compactDot = false)
                }
            }
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(palette.border))

        ConnectionStatusBanner(state = state, onReconnect = store::reconnectNow)

        AnimatedVisibility(
            visible = showChatSearch,
            enter = expandVertically(tween(180)) + fadeIn(tween(160)),
            exit = shrinkVertically(tween(160)) + fadeOut(tween(140)),
        ) {
            Column {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(palette.background)
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(JimmIcons.Search, contentDescription = null, tint = palette.textSecondary, modifier = Modifier.size(15.dp))
                    BasicTextField(
                        value = chatSearchQuery,
                        onValueChange = { chatSearchQuery = it; searchHitPos = 0 },
                        singleLine = true,
                        textStyle = TextStyle(color = palette.textPrimary, fontSize = 13.sp),
                        cursorBrush = SolidColor(palette.accent),
                        modifier = Modifier.weight(1f),
                        decorationBox = { inner ->
                            if (chatSearchQuery.isEmpty()) Text("Поиск по сообщениям…", color = palette.textSecondary, fontSize = 13.sp)
                            inner()
                        },
                    )
                    if (chatSearchQuery.isNotBlank()) {
                        Text(
                            if (matchingIndices.isEmpty()) "0" else "${searchHitPos.coerceIn(0, matchingIndices.lastIndex) + 1}/${matchingIndices.size}",
                            color = palette.accent,
                            fontSize = 11.5.sp,
                            fontFamily = FontFamily.Monospace,
                        )
                        if (matchingIndices.size > 1) {
                            Text("▲", color = palette.textPrimary, fontSize = 12.sp, modifier = Modifier.clickable { searchHitPos = (searchHitPos - 1 + matchingIndices.size) % matchingIndices.size }.padding(4.dp))
                            Text("▼", color = palette.textPrimary, fontSize = 12.sp, modifier = Modifier.clickable { searchHitPos = (searchHitPos + 1) % matchingIndices.size }.padding(4.dp))
                        }
                    }
                    Icon(
                        JimmIcons.Close,
                        contentDescription = "Закрыть поиск",
                        tint = palette.textSecondary,
                        modifier = Modifier.size(17.dp).clickable { showChatSearch = false; chatSearchQuery = "" },
                    )
                }
                Box(Modifier.fillMaxWidth().height(1.dp).background(palette.border))
            }
        }

        AnimatedVisibility(visible = selectedUids.isNotEmpty()) {
            Column {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(palette.accentSoft)
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Выбрано: ${selectedUids.size}", color = palette.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "Копировать",
                            color = palette.accent,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(palette.background)
                                .clickable {
                                    val combined = messages.filter { it.uid in selectedUids }.joinToString("\n") { it.text }
                                    clipboard.setText(AnnotatedString(combined))
                                    selectedUids = emptySet()
                                }
                                .padding(horizontal = 10.dp, vertical = 5.dp),
                        )
                        Text(
                            "Удалить у себя",
                            color = palette.statusDnd,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(palette.background)
                                .clickable {
                                    store.deleteMessagesLocal(contact.id, selectedUids)
                                    selectedUids = emptySet()
                                }
                                .padding(horizontal = 10.dp, vertical = 5.dp),
                        )
                        Icon(JimmIcons.Close, contentDescription = "Сброс", tint = palette.textPrimary, modifier = Modifier.size(17.dp).clickable { selectedUids = emptySet() })
                    }
                }
                Box(Modifier.fillMaxWidth().height(1.dp).background(palette.border))
            }
        }

        // Лента сообщений
        LazyColumn(
            state = listState,
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(d.bubbleGap + 1.dp),
        ) {
            items(messages.size, key = { messages[it].uid }, contentType = { if (messages[it].outgoing) "out" else "in" }) { index ->
                val msg = messages[index]
                val showDateHeader = index == 0 || messages[index - 1].dateLabel != msg.dateLabel
                val showUnreadDivider = contact.firstUnreadUid != null && msg.uid == contact.firstUnreadUid
                val isHighlighted = state.highlightMessageUid == msg.uid
                val isSearchMatch = isHighlighted || (chatSearchQuery.isNotBlank() && msg.text.lowercase().contains(chatSearchQuery.trim().lowercase()))
                val isSelected = msg.uid in selectedUids
                val jimboSticker = remember(msg.text) { JimboStickerCatalog.findByExactText(msg.text) }
                val kolobok = remember(msg.text) { if (jimboSticker == null) KolobokCatalog.findByExactText(msg.text) else null }
                val isSingleEmoji = remember(msg.text) { jimboSticker == null && kolobok == null && msg.text.trim().length in 1..4 && msg.text.trim().none { it.isLetterOrDigit() } }

                var swipeOffsetPx by remember(msg.uid) { mutableFloatStateOf(0f) }
                val animatedSwipeX by animateFloatAsState(
                    targetValue = swipeOffsetPx,
                    animationSpec = JimmMotion.snappySpring(metrics.reducedMotion),
                    label = "msgSwipeReply",
                )

                // Анимация только для действительно новых сообщений — прокрутка старой истории идёт мгновенно без аллокаций!
                val shouldAnimateEntry = !metrics.reducedMotion && msg.uid !in seenMsgUids
                val enterProgress = remember(msg.uid) { Animatable(if (shouldAnimateEntry) 0f else 1f) }
                LaunchedEffect(msg.uid) {
                    if (enterProgress.value < 1f) {
                        seenMsgUids.add(msg.uid)
                        enterProgress.animateTo(1f, animationSpec = JimmMotion.bouncyPop(metrics.reducedMotion))
                    } else {
                        seenMsgUids.add(msg.uid)
                    }
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .graphicsLayer {
                            val p = enterProgress.value
                            alpha = p.coerceIn(0f, 1f)
                            translationY = (1f - p) * 24f
                            val sc = 0.92f + 0.08f * p
                            scaleX = sc
                            scaleY = sc
                        },
                ) {
                    if (showDateHeader) {
                        Box(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = msg.dateLabel,
                                color = palette.textSecondary,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(palette.background.copy(alpha = 0.90f))
                                    .border(0.6.dp, palette.border, RoundedCornerShape(10.dp))
                                    .padding(horizontal = 10.dp, vertical = 3.dp),
                            )
                        }
                    }
                    if (showUnreadDivider) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp, horizontal = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Box(Modifier.weight(1f).height(0.8.dp).background(palette.accent.copy(alpha = 0.45f)))
                            Text(
                                "Новые сообщения",
                                color = palette.accent,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Box(Modifier.weight(1f).height(0.8.dp).background(palette.accent.copy(alpha = 0.45f)))
                        }
                    }

                    Box(modifier = Modifier.fillMaxWidth()) {
                        if (animatedSwipeX < -6f) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.CenterEnd)
                                    .padding(end = 10.dp)
                                    .size(30.dp)
                                    .graphicsLayer {
                                        val ratio = ((-animatedSwipeX) / 96f).coerceIn(0f, 1f)
                                        alpha = ratio
                                        scaleX = 0.7f + 0.3f * ratio
                                        scaleY = 0.7f + 0.3f * ratio
                                    }
                                    .clip(CircleShape)
                                    .background(if (-animatedSwipeX >= 72f) palette.accent else palette.surfaceVariant),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    JimmIcons.Reply,
                                    contentDescription = "Ответить",
                                    tint = if (-animatedSwipeX >= 72f) Color(0xFF04210F) else palette.accent,
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .graphicsLayer { translationX = animatedSwipeX }
                                .clip(RoundedCornerShape(12.dp))
                                .background(
                                    when {
                                        isSelected -> palette.accentSoft
                                        isSearchMatch -> palette.accent.copy(alpha = 0.16f)
                                        else -> Color.Transparent
                                    }
                                )
                                // Свайп ВЛЕВО для ответа — не конфликтует с системным жестом «Назад» Android от левого края
                                .pointerInput(msg.uid) {
                                    detectHorizontalDragGestures(
                                        onHorizontalDrag = { _, dragAmount ->
                                            val next = (swipeOffsetPx + dragAmount).coerceIn(-110f, 0f)
                                            swipeOffsetPx = next
                                        },
                                        onDragEnd = {
                                            if (swipeOffsetPx <= -72f) {
                                                store.setReplyTarget(contact.id, msg)
                                            }
                                            swipeOffsetPx = 0f
                                        },
                                        onDragCancel = { swipeOffsetPx = 0f },
                                    )
                                }
                                .pointerInput(msg.uid) {
                                    awaitPointerEventScope {
                                        while (true) {
                                            val event = awaitPointerEvent()
                                            if (event.type == PointerEventType.Press && event.buttons.isSecondaryPressed) {
                                                contextMenuMsgUid = msg.uid
                                            }
                                        }
                                    }
                                }
                                .combinedClickable(
                                    onClick = {
                                        if (state.highlightMessageUid != null) store.clearHighlightMessage()
                                        if (selectedUids.isNotEmpty()) {
                                            toggleSelect(msg.uid)
                                        } else {
                                            contextMenuMsgUid = msg.uid
                                        }
                                    },
                                    onLongClick = { contextMenuMsgUid = msg.uid },
                                )
                                .padding(vertical = 1.dp),
                            horizontalArrangement = if (msg.outgoing) Arrangement.End else Arrangement.Start,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                        if (selectedUids.isNotEmpty() && !msg.outgoing) {
                            Text(if (isSelected) "☑" else "☐", color = palette.accent, fontSize = 15.sp, modifier = Modifier.padding(end = 6.dp))
                        }
                        Box {
                            val shape = jimmBubbleShape(msg.outgoing, metrics)
                            val mediaRef = remember(msg.text) { parseJimmMediaMessage(msg.text) }
                            val isBorderlessSticker = jimboSticker != null && msg.replyToPreview.isNullOrBlank() && msg.tags.isEmpty()
                            val inlineMeta = mediaRef == null && jimboSticker == null && kolobok == null && !isSingleEmoji && !JimboStickerCatalog.containsInlineShortcode(msg.text) && msg.replyToPreview == null && msg.text.length <= 28 && '\n' !in msg.text && msg.tags.isEmpty() && msg.reactions.isEmpty()
                            Column(
                                modifier = Modifier
                                    .widthIn(max = if (isCompact) 310.dp else 480.dp)
                                    .clip(shape)
                                    .then(
                                        if (isBorderlessSticker) Modifier
                                        else Modifier.background(if (msg.outgoing) palette.bubbleOutgoing else palette.bubbleIncoming)
                                    )
                                    .then(if (isSelected || isSearchMatch) Modifier.border(1.2.dp, palette.accent, shape) else Modifier)
                                    .padding(
                                        horizontal = if (isBorderlessSticker) 2.dp else d.bubblePadH + 2.dp,
                                        vertical = if (isBorderlessSticker) 2.dp else d.bubblePadV + 1.dp,
                                    ),
                            ) {
                                if (!msg.replyToPreview.isNullOrBlank()) {
                                    val jumpUid = msg.replyToUid
                                    Row(
                                        modifier = Modifier
                                            .padding(bottom = 5.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(palette.background.copy(alpha = 0.45f))
                                            .then(
                                                if (!jumpUid.isNullOrBlank()) {
                                                    Modifier.clickable { store.jumpToMessage(jumpUid) }
                                                } else Modifier,
                                            )
                                            .padding(horizontal = 8.dp, vertical = 4.dp),
                                        horizontalArrangement = Arrangement.spacedBy(7.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Box(Modifier.width(2.5.dp).height(26.dp).clip(RoundedCornerShape(2.dp)).background(palette.accent))
                                        Column {
                                            Text(
                                                msg.replyToAuthor ?: "Цитата",
                                                color = palette.accent,
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                            Text(
                                                msg.replyToPreview,
                                                color = palette.textSecondary,
                                                fontSize = 11.5.sp,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                    }
                                }
                                when {
                                    msg.localMedia != null -> {
                                        LocalMediaUploadCard(
                                            local = msg.localMedia,
                                            callbacks = mediaCallbacks,
                                            isCompact = isCompact,
                                            palette = palette,
                                            onCancel = { store.cancelMediaUpload(contact.id, msg.uid) },
                                            onRetry = { store.retryMediaUpload(contact.id, msg.uid) },
                                            onDelete = { store.cancelMediaUpload(contact.id, msg.uid) },
                                        )
                                        Spacer(Modifier.height(2.dp))
                                        Box(modifier = Modifier.align(Alignment.End)) {
                                            MessageMetaRow(msg, metrics.protocolBadgeStyle, palette)
                                        }
                                    }
                                    mediaRef != null -> {
                                        JimmMediaBubbleCard(
                                            ref = mediaRef,
                                            store = store,
                                            callbacks = mediaCallbacks,
                                            isCompact = isCompact,
                                            palette = palette,
                                        )
                                        Spacer(Modifier.height(3.dp))
                                        Box(modifier = Modifier.align(Alignment.End)) {
                                            MessageMetaRow(msg, metrics.protocolBadgeStyle, palette)
                                        }
                                    }
                                    jimboSticker != null -> {
                                        val stickerSize = if (isCompact) 122.dp else 136.dp
                                        Column(
                                            horizontalAlignment = if (msg.outgoing) Alignment.End else Alignment.Start,
                                            verticalArrangement = Arrangement.spacedBy(2.dp),
                                        ) {
                                            JimboSticker(spec = jimboSticker, size = stickerSize)
                                            Box(
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(10.dp))
                                                    .background(palette.surface.copy(alpha = 0.85f))
                                                    .border(0.6.dp, palette.border, RoundedCornerShape(10.dp))
                                                    .padding(horizontal = 7.dp, vertical = 2.dp),
                                            ) {
                                                MessageMetaRow(msg, metrics.protocolBadgeStyle, palette)
                                            }
                                        }
                                    }
                                    kolobok != null -> {
                                        val displaySize = if (kolobok.isClassicAction) (metrics.kolobokSizeDp * 1.45f).coerceIn(48f, 76f).dp else metrics.kolobokSizeDp.dp
                                        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            AnimatedKolobok(kind = kolobok.kind, size = displaySize)
                                            MessageMetaRow(msg, metrics.protocolBadgeStyle, palette)
                                        }
                                    }
                                    isSingleEmoji -> {
                                        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            Text(msg.text.trim(), fontSize = (metrics.kolobokSizeDp * 0.85f).sp)
                                            MessageMetaRow(msg, metrics.protocolBadgeStyle, palette)
                                        }
                                    }
                                    inlineMeta -> {
                                        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                                            JimboStickerText(
                                                text = msg.text,
                                                color = if (msg.outgoing) palette.bubbleOutgoingText else palette.bubbleIncomingText,
                                                fontSize = if (isCompact) 14.sp else 13.sp,
                                                lineHeight = if (isCompact) 18.sp else 16.sp,
                                            )
                                            MessageMetaRow(msg, metrics.protocolBadgeStyle, palette)
                                        }
                                    }
                                    else -> {
                                        JimboStickerText(
                                            text = msg.text,
                                            color = if (msg.outgoing) palette.bubbleOutgoingText else palette.bubbleIncomingText,
                                            fontSize = if (isCompact) 14.sp else 13.sp,
                                            lineHeight = if (isCompact) 18.5.sp else 16.5.sp,
                                        )
                                        if (msg.tags.isNotEmpty()) {
                                            Spacer(Modifier.height(3.dp))
                                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                                msg.tags.forEach { tag ->
                                                    Text(
                                                        tag,
                                                        color = palette.accent,
                                                        fontSize = 10.sp,
                                                        modifier = Modifier.clip(RoundedCornerShape(7.dp)).background(palette.accentSoft).padding(horizontal = 6.dp, vertical = 2.dp),
                                                    )
                                                }
                                            }
                                        }
                                        Spacer(Modifier.height(2.dp))
                                        Box(modifier = Modifier.align(Alignment.End)) {
                                            MessageMetaRow(msg, metrics.protocolBadgeStyle, palette)
                                        }
                                    }
                                }
                                if (msg.reactions.isNotEmpty()) {
                                    Spacer(Modifier.height(4.dp))
                                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                                        msg.reactions.forEach { em ->
                                            val jimboRx = remember(em) { JimboStickerCatalog.findByReactionToken(em) }
                                            Box(
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(10.dp))
                                                    .background(palette.accentSoft)
                                                    .border(0.6.dp, palette.accent.copy(alpha = 0.45f), RoundedCornerShape(10.dp))
                                                    .jimboBouncyClickable(pressedScale = 0.82f) {
                                                        store.toggleMessageReaction(contact.id, msg.uid, em)
                                                    }
                                                    .padding(horizontal = 7.dp, vertical = 2.dp),
                                                contentAlignment = Alignment.Center,
                                            ) {
                                                if (jimboRx != null) {
                                                    JimboMiniEmoji(mood = jimboRx.mood, size = 18.dp)
                                                } else {
                                                    Text(em, fontSize = 13.sp)
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            DropdownMenu(
                                expanded = contextMenuMsgUid == msg.uid,
                                onDismissRequest = { contextMenuMsgUid = null },
                            ) {
                                // Панель быстрых реакций (хранятся локально в SQLite до запуска JOP/1)
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    QUICK_REACTIONS.forEach { em ->
                                        val active = em in msg.reactions
                                        Box(
                                            modifier = Modifier
                                                .size(34.dp)
                                                .clip(CircleShape)
                                                .background(if (active) palette.accentSoft else Color.Transparent)
                                                .jimboBouncyClickable(pressedScale = 0.80f) {
                                                    store.toggleMessageReaction(contact.id, msg.uid, em)
                                                    contextMenuMsgUid = null
                                                },
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Text(em, fontSize = 17.sp)
                                        }
                                    }
                                }
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    JimboStickerCatalog.miniEmojis.take(6).forEach { spec ->
                                        val active = spec.reactionToken in msg.reactions
                                        Box(
                                            modifier = Modifier
                                                .size(34.dp)
                                                .clip(CircleShape)
                                                .background(if (active) palette.accentSoft else Color.Transparent)
                                                .jimboBouncyClickable(pressedScale = 0.80f) {
                                                    store.toggleMessageReaction(contact.id, msg.uid, spec.reactionToken)
                                                    contextMenuMsgUid = null
                                                },
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            JimboMiniEmoji(mood = spec.mood, size = 21.dp)
                                        }
                                    }
                                }
                                Box(Modifier.fillMaxWidth().height(0.6.dp).background(palette.border))
                                DropdownMenuItem(
                                    text = { Text("В Избранное", fontSize = 13.sp, fontWeight = FontWeight.Medium) },
                                    leadingIcon = { Icon(JimmIcons.Bookmark, contentDescription = null, tint = Color(0xFFF59E0B), modifier = Modifier.size(17.dp)) },
                                    onClick = {
                                        store.saveMessageToFavorites(contact.id, msg)
                                        contextMenuMsgUid = null
                                    },
                                )
                                DropdownMenuItem(
                                    text = { Text("Переслать…", fontSize = 13.sp) },
                                    leadingIcon = { Icon(JimmIcons.Forward, contentDescription = null, tint = palette.accent, modifier = Modifier.size(17.dp)) },
                                    onClick = {
                                        forwardMsg = msg
                                        contextMenuMsgUid = null
                                    },
                                )
                                DropdownMenuItem(
                                    text = { Text("Ответить (цитировать)", fontSize = 13.sp) },
                                    leadingIcon = { Icon(JimmIcons.Reply, contentDescription = null, tint = palette.textSecondary, modifier = Modifier.size(17.dp)) },
                                    onClick = {
                                        store.setReplyTarget(contact.id, msg)
                                        contextMenuMsgUid = null
                                    },
                                )
                                DropdownMenuItem(
                                    text = { Text("Копировать текст", fontSize = 13.sp) },
                                    onClick = { clipboard.setText(AnnotatedString(msg.text)); contextMenuMsgUid = null },
                                )
                                DropdownMenuItem(
                                    text = { Text(if (isSelected) "Снять выделение" else "Выделить сообщение", fontSize = 13.sp) },
                                    onClick = { toggleSelect(msg.uid); contextMenuMsgUid = null },
                                )
                                DropdownMenuItem(
                                    text = { Text("Тег «Договорённость»", fontSize = 13.sp) },
                                    onClick = { store.toggleMessageTag(contact.id, msg.uid, "🤝 Договорённость"); contextMenuMsgUid = null },
                                )
                                DropdownMenuItem(
                                    text = { Text("Тег «Закладка»", fontSize = 13.sp) },
                                    onClick = { store.toggleMessageTag(contact.id, msg.uid, "🔖 Закладка"); contextMenuMsgUid = null },
                                )
                                DropdownMenuItem(
                                    text = {
                                        Column {
                                            Text("Удалить только у меня", color = palette.statusDnd, fontSize = 13.sp)
                                            Text("У собеседника останется", color = palette.textSecondary, fontSize = 10.5.sp)
                                        }
                                    },
                                    onClick = { store.deleteMessagesLocal(contact.id, setOf(msg.uid)); contextMenuMsgUid = null },
                                )
                                if (msg.outgoing && msg.ackLevel == -1) {
                                    DropdownMenuItem(
                                        text = { Text("Повторить отправку", color = palette.accent, fontSize = 13.sp, fontWeight = FontWeight.SemiBold) },
                                        onClick = { store.retryMessage(contact.id, msg); contextMenuMsgUid = null },
                                    )
                                }
                            }
                        }
                        if (selectedUids.isNotEmpty() && msg.outgoing) {
                            Text(if (isSelected) "☑" else "☐", color = palette.accent, fontSize = 15.sp, modifier = Modifier.padding(start = 6.dp))
                        }
                        }
                    }
                }
            }
        }

        // Выдвижная панель Колобков (хиты QIP + 36 анимированных) и Эмодзи
        AnimatedVisibility(
            visible = showSmileyPicker,
            enter = expandVertically(tween(200)) + fadeIn(tween(180)),
            exit = shrinkVertically(tween(170)) + fadeOut(tween(150)),
        ) {
            Column {
                Box(Modifier.fillMaxWidth().height(1.dp).background(palette.border))
                SmileyPickerPanel(
                    isCompact = isCompact,
                    selectedTab = smileyTab,
                    onSelectTab = { smileyTab = it },
                    instantSend = metrics.instantSendSmileys,
                    onPick = { token ->
                        if (metrics.instantSendSmileys) {
                            store.sendMessage(token)
                        } else {
                            val next = if (draft.isEmpty() || draft.endsWith(" ")) "$draft$token " else "$draft $token "
                            store.updateDraft(contact.id, next)
                        }
                    },
                    onClose = { showSmileyPicker = false },
                )
            }
        }

        // Временное уведомление (подтверждения зелёные — 3с, ошибки красные — 6с; исчезают сами!)
        LaunchedEffect(state.lastNotice) {
            val txt = state.lastNotice ?: return@LaunchedEffect
            val isOk = txt.startsWith("Сохранено") ||
                txt.startsWith("Переслано") ||
                txt.startsWith("Сортировка") ||
                txt.startsWith("Аватар загружен") ||
                txt.startsWith("Анкета отправлена") ||
                txt.startsWith("Анкета получена")
            kotlinx.coroutines.delay(if (isOk) 2_800L else 5_500L)
            if (state.lastNotice == txt) store.dismissNotice()
        }
        AnimatedVisibility(visible = !state.lastNotice.isNullOrBlank()) {
            val noticeText = state.lastNotice.orEmpty()
            val isSuccessNotice = noticeText.startsWith("Сохранено") ||
                noticeText.startsWith("Переслано") ||
                noticeText.startsWith("Сортировка") ||
                noticeText.startsWith("Аватар загружен") ||
                noticeText.startsWith("Анкета отправлена") ||
                noticeText.startsWith("Анкета получена")
            val tint = if (isSuccessNotice) palette.accent else palette.statusDnd
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(tint.copy(alpha = 0.14f))
                    .padding(horizontal = 12.dp, vertical = 7.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    noticeText,
                    color = tint,
                    fontSize = 11.5.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Icon(
                    JimmIcons.Close,
                    contentDescription = "Скрыть",
                    tint = tint,
                    modifier = Modifier.size(16.dp).clickable { store.dismissNotice() },
                )
            }
        }

        // Панель быстрых команд для серверных ботов (Группы 11121, Каналы 11114, GameBot 99310055)
        BotQuickCommandsBar(contactId = contact.id, onSend = store::sendMessage)

        // Карточка ответа (Reply) над полем ввода
        AnimatedVisibility(visible = replyTarget != null) {
            replyTarget?.let { target ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(palette.background)
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(JimmIcons.Reply, contentDescription = null, tint = palette.accent, modifier = Modifier.size(16.dp))
                    Box(Modifier.width(2.5.dp).height(30.dp).clip(RoundedCornerShape(2.dp)).background(palette.accent))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            if (target.outgoing) "Ответ на ваше сообщение" else "Ответ ${contact.displayName}",
                            color = palette.accent,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            target.text.lines().firstOrNull().orEmpty(),
                            color = palette.textSecondary,
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Icon(
                        JimmIcons.Close,
                        contentDescription = "Отменить ответ",
                        tint = palette.textSecondary,
                        modifier = Modifier.size(18.dp).clickable { store.setReplyTarget(contact.id, null) },
                    )
                }
            }
        }

        // Полоска загрузки фото / аудио / кружочка
        AnimatedVisibility(visible = !state.mediaUploadingLabel.isNullOrBlank()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(palette.accentSoft)
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(Modifier.size(8.dp).clip(CircleShape).background(palette.accent))
                Text(state.mediaUploadingLabel.orEmpty(), color = palette.accent, fontSize = 12.sp, fontWeight = FontWeight.Medium)
            }
        }

        // Поле ввода + скрепка + запись голоса + пружинная кнопка отправки
        val sendScale by animateFloatAsState(
            targetValue = if (draft.isNotBlank()) 1.07f else 0.96f,
            animationSpec = JimmMotion.bouncyPop(metrics.reducedMotion),
            label = "sendBtnScale",
        )
        Box(Modifier.fillMaxWidth().height(1.dp).background(palette.border))
        if (mediaCallbacks.voiceRecordingActive) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(palette.background)
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(palette.statusDnd.copy(alpha = 0.16f))
                        .jimboBouncyClickable(pressedScale = 0.88f) { mediaCallbacks.onStopVoiceRecord(false) },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(JimmIcons.Close, contentDescription = "Отменить запись", tint = palette.statusDnd, modifier = Modifier.size(18.dp))
                }
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(20.dp))
                        .background(palette.surface)
                        .border(0.8.dp, palette.statusDnd.copy(alpha = 0.55f), RoundedCornerShape(20.dp))
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(9.dp),
                ) {
                    Box(Modifier.size(9.dp).clip(CircleShape).background(palette.statusDnd))
                    Text(
                        "Запись ${formatMediaDuration(mediaCallbacks.voiceRecordingElapsedSec)}",
                        color = palette.textPrimary,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(6.dp)
                            .clip(RoundedCornerShape(3.dp))
                            .background(palette.surfaceVariant),
                    ) {
                        val frac = (mediaCallbacks.voiceRecordingAmp / 100f).coerceIn(0.08f, 1f)
                        Box(
                            Modifier
                                .fillMaxWidth(frac)
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(3.dp))
                                .background(palette.statusDnd),
                        )
                    }
                }
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(palette.accent)
                        .jimboBouncyClickable(pressedScale = 0.86f) { mediaCallbacks.onStopVoiceRecord(true) },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(JimmIcons.Send, contentDescription = "Отправить голосовое", tint = Color(0xFF04210F), modifier = Modifier.size(19.dp))
                }
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth().background(palette.background).padding(horizontal = 8.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(if (showSmileyPicker) palette.accentSoft else palette.surface)
                        .jimboBouncyClickable(pressedScale = 0.88f) { showSmileyPicker = !showSmileyPicker },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(JimmIcons.Smile, contentDescription = "Колобки", tint = if (showSmileyPicker) palette.accent else palette.textPrimary, modifier = Modifier.size(21.dp))
                }
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(palette.surface)
                        .jimboBouncyClickable(pressedScale = 0.88f) { showAttachDialog = true },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(JimmIcons.Paperclip, contentDescription = "Прикрепить фото, аудио или кружочек", tint = if (state.isMediaAvailable) palette.textPrimary else palette.textSecondary, modifier = Modifier.size(20.dp))
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(20.dp))
                        .background(palette.surface)
                        .border(0.6.dp, palette.border, RoundedCornerShape(20.dp))
                        .padding(horizontal = 13.dp, vertical = 10.dp),
                ) {
                    BasicTextField(
                        value = draft,
                        onValueChange = { store.updateDraft(contact.id, it) },
                        textStyle = TextStyle(color = palette.textPrimary, fontSize = if (isCompact) 14.5.sp else 13.sp),
                        cursorBrush = SolidColor(palette.accent),
                        maxLines = 4,
                        modifier = Modifier.fillMaxWidth().onPreviewKeyEvent { ev ->
                            if (ev.type == KeyEventType.KeyDown && (ev.key == Key.Enter || ev.key == Key.NumPadEnter) && !ev.isShiftPressed && !isCompact) {
                                if (draft.isNotBlank()) { store.sendMessage(draft); showSmileyPicker = false }
                                true
                            } else false
                        },
                        decorationBox = { inner ->
                            if (draft.isEmpty()) Text(if (isCompact) "Сообщение…" else "Сообщение (Enter — отправить)…", color = palette.textSecondary, fontSize = if (isCompact) 14.5.sp else 13.sp)
                            inner()
                        },
                    )
                }
                if (draft.isNotBlank()) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .graphicsLayer {
                                scaleX = sendScale
                                scaleY = sendScale
                            }
                            .clip(CircleShape)
                            .background(palette.accent)
                            .jimboBouncyClickable(pressedScale = 0.86f) {
                                store.sendMessage(draft)
                                showSmileyPicker = false
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(JimmIcons.Send, contentDescription = "Отправить", tint = Color(0xFF04210F), modifier = Modifier.size(19.dp))
                    }
                } else {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(if (state.isMediaAvailable) palette.surfaceVariant else palette.surface)
                            .jimboBouncyClickable(pressedScale = 0.86f) {
                                if (state.isMediaAvailable) {
                                    mediaCallbacks.onStartVoiceRecord()
                                } else {
                                    showAttachDialog = true
                                }
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(JimmIcons.Mic, contentDescription = "Записать голосовое", tint = if (state.isMediaAvailable) palette.accent else palette.textSecondary, modifier = Modifier.size(20.dp))
                    }
                }
            }
        }
    }

    forwardMsg?.let { msg ->
        ForwardMessageDialog(
            contacts = state.contacts,
            selfUin = state.selfUin,
            previewText = msg.text,
            onPickTarget = { targetId ->
                store.forwardMessageTo(contact.id, targetId, msg)
                forwardMsg = null
            },
            onDismiss = { forwardMsg = null },
        )
    }

    if (showAttachDialog) {
        AttachMediaDialog(
            isMediaAvailable = state.isMediaAvailable,
            onPickPhoto = mediaCallbacks.onPickPhoto,
            onPickAudio = mediaCallbacks.onPickAudio,
            onRecordVideoNote = mediaCallbacks.onRecordVideoNote,
            onPickVideo = mediaCallbacks.onPickVideo,
            onDismiss = { showAttachDialog = false },
        )
    }
}

@Composable
private fun MessageMetaRow(
    msg: MessageUi,
    badgeStyle: ProtocolBadgeStyle,
    palette: dev.jimmnext.designsystem.JimmColors,
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (badgeStyle != ProtocolBadgeStyle.HIDDEN) {
            ProtocolBadge(
                label = protocolLabel(msg.protocolId),
                color = protocolColor(msg.protocolId, palette),
                compactDot = badgeStyle == ProtocolBadgeStyle.DOT,
            )
        }
        Text(msg.timeLabel, color = palette.textSecondary, fontSize = 10.sp, lineHeight = 12.sp)
        if (msg.outgoing) {
            val (tick, tint) = when (msg.ackLevel) {
                2 -> "✓✓" to palette.accent
                1 -> "✓" to palette.accent
                -1 -> "!" to palette.statusDnd
                else -> "·" to palette.textSecondary
            }
            Text(
                tick,
                color = tint,
                fontSize = if (msg.ackLevel == -1) 12.sp else 10.5.sp,
                lineHeight = 12.sp,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}

@Composable
private fun QuickServiceChip(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    tint: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val palette = LocalJimmColors.current
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(11.dp))
            .background(palette.surface)
            .border(0.6.dp, palette.border, RoundedCornerShape(11.dp))
            .jimboBouncyClickable(pressedScale = 0.92f, onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 7.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(14.dp))
        Spacer(Modifier.width(5.dp))
        Text(label, color = palette.textPrimary, fontSize = 11.5.sp, fontWeight = FontWeight.Medium, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun BotQuickCommandsBar(
    contactId: String,
    onSend: (String) -> Unit,
) {
    val palette = LocalJimmColors.current
    var showCreateGroupDialog by remember(contactId) { mutableStateOf(false) }
    var showCreateChannelDialog by remember(contactId) { mutableStateOf(false) }
    var nameField by remember(contactId) { mutableStateOf("") }
    var descField by remember(contactId) { mutableStateOf("") }

    val chips: List<Pair<String, () -> Unit>> = when (contactId) {
        "11121" -> listOf(
            "+ Создать группу" to { nameField = ""; showCreateGroupDialog = true },
            "Мои чаты" to { onSend("!all") },
            "Кто в чате" to { onSend("!who") },
            "Помощь" to { onSend("!help") },
        )
        "11114" -> listOf(
            "+ Создать канал" to { nameField = ""; descField = ""; showCreateChannelDialog = true },
            "Каталог" to { onSend("!channels") },
            "Мои каналы" to { onSend("!my") },
            "Помощь" to { onSend("!help") },
        )
        "99310055" -> listOf(
            "Команды (!help)" to { onSend("!help") },
        )
        else -> emptyList()
    }
    if (chips.isEmpty()) return

    LazyRow(
        modifier = Modifier
            .fillMaxWidth()
            .background(palette.background)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        items(chips) { (label, action) ->
            val highlight = label.startsWith("+ ")
            Text(
                text = label,
                color = if (highlight) Color(0xFF04210F) else palette.textPrimary,
                fontSize = 11.5.sp,
                fontWeight = if (highlight) FontWeight.SemiBold else FontWeight.Medium,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .background(if (highlight) palette.accent else palette.surface)
                    .border(0.6.dp, if (highlight) palette.accent else palette.border, RoundedCornerShape(10.dp))
                    .jimboBouncyClickable(pressedScale = 0.91f, onClick = action)
                    .padding(horizontal = 11.dp, vertical = 6.dp),
            )
        }
    }

    if (showCreateGroupDialog) {
        AlertDialog(
            onDismissRequest = { showCreateGroupDialog = false },
            containerColor = palette.background,
            title = { Text("Создать групповой чат", color = palette.textPrimary, fontSize = 16.sp, fontWeight = FontWeight.Bold) },
            text = {
                OutlinedTextField(
                    value = nameField,
                    onValueChange = { nameField = it },
                    label = { Text("Название группы") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (nameField.isNotBlank()) onSend("!create ${nameField.trim()}")
                        showCreateGroupDialog = false
                    },
                    enabled = nameField.isNotBlank(),
                    colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = Color(0xFF04210F)),
                ) { Text("Создать") }
            },
            dismissButton = {
                TextButton(onClick = { showCreateGroupDialog = false }) { Text("Отмена", color = palette.textSecondary) }
            },
        )
    }

    if (showCreateChannelDialog) {
        AlertDialog(
            onDismissRequest = { showCreateChannelDialog = false },
            containerColor = palette.background,
            title = { Text("Создать канал", color = palette.textPrimary, fontSize = 16.sp, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = nameField,
                        onValueChange = { nameField = it },
                        label = { Text("Короткое имя (латиница/цифры)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = descField,
                        onValueChange = { descField = it },
                        label = { Text("Описание канала") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val n = nameField.trim()
                        val d = descField.trim()
                        if (n.isNotEmpty()) onSend(if (d.isNotEmpty()) "!create $n $d" else "!create $n")
                        showCreateChannelDialog = false
                    },
                    enabled = nameField.isNotBlank(),
                    colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = Color(0xFF04210F)),
                ) { Text("Создать") }
            },
            dismissButton = {
                TextButton(onClick = { showCreateChannelDialog = false }) { Text("Отмена", color = palette.textSecondary) }
            },
        )
    }
}

@Composable
private fun ConnectionStatusBanner(
    state: MessengerUiState,
    onReconnect: () -> Unit,
) {
    val palette = LocalJimmColors.current
    val showBanner = !state.isDemoMode && state.isLoggedIn && (!state.isOnlineConnected || state.isReconnecting)
    AnimatedVisibility(visible = showBanner) {
        val accent = when {
            state.isReconnecting -> palette.statusAway
            state.isManualOffline -> palette.textSecondary
            else -> palette.statusDnd
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(accent.copy(alpha = 0.14f))
                .padding(horizontal = 12.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = when {
                    state.isManualOffline -> "Отключено вручную — история и черновики доступны"
                    state.isConnecting || state.isReconnecting -> "Подключение к ${state.selfServerLabel}…"
                    else -> state.connectionError?.let { "Нет связи: $it" } ?: "Нет связи с сервером"
                },
                color = accent,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f).padding(end = 8.dp),
            )
            if (!state.isConnecting) {
                Text(
                    if (state.isManualOffline) "Подключиться" else "Повторить",
                    color = if (state.isManualOffline) palette.accent else accent,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(accent.copy(alpha = 0.18f))
                        .clickable(onClick = onReconnect)
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                )
            }
        }
    }
}

private val QUICK_EMOJIS = listOf(
    "😀", "😂", "🥰", "😎", "🤩", "🤔", "😴", "🤯", "🥳", "😭",
    "😡", "👍", "👎", "👏", "🙏", "🔥", "❤️", "💯", "✨", "🎉",
    "🚀", "☕", "🍕", "🍺", "💻", "📱", "🎮", "🎧", "🚗", "⚡",
)

@Composable
private fun SmileyPickerPanel(
    isCompact: Boolean,
    selectedTab: Int,
    onSelectTab: (Int) -> Unit,
    instantSend: Boolean,
    onPick: (String) -> Unit,
    onClose: () -> Unit,
) {
    val palette = LocalJimmColors.current
    val metrics = LocalJimmMetrics.current
    val pickerIconSize = if (isCompact) metrics.kolobokSizeDp.coerceIn(34, 46).dp else metrics.kolobokSizeDp.coerceIn(28, 42).dp
    val cols = if (isCompact) 6 else 9

    val actionList = remember { KolobokCatalog.all.filter { it.isClassicAction } }
    val allOther = remember { KolobokCatalog.all.filterNot { it.isClassicAction } }

    Column(
        modifier = Modifier.fillMaxWidth().background(palette.background).padding(horizontal = 10.dp, vertical = 7.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                listOf("Jimbo", "QIP", "Все", "Эмодзи").forEachIndexed { idx, title ->
                    val on = idx == selectedTab
                    Text(
                        title,
                        color = if (on) palette.accent else palette.textSecondary,
                        fontSize = 11.5.sp,
                        fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier
                            .clip(RoundedCornerShape(9.dp))
                            .background(if (on) palette.accentSoft else palette.surface)
                            .jimboBouncyClickable(pressedScale = 0.90f) { onSelectTab(idx) }
                            .padding(horizontal = 10.dp, vertical = 5.dp),
                    )
                }
            }
            Icon(JimmIcons.Close, contentDescription = "Закрыть", tint = palette.textSecondary, modifier = Modifier.size(18.dp).clickable(onClick = onClose))
        }

        AnimatedContent(
            targetState = selectedTab,
            transitionSpec = { fadeIn(tween(140)) togetherWith fadeOut(tween(100)) },
            label = "smileyTab",
        ) { tab ->
            when (tab) {
                0 -> {
                    val stickerCols = if (isCompact) 4 else 6
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        // Быстрый ряд мини-эмодзи Джимбо (вставляются прямо в текст или отправляются!)
                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            JimboStickerCatalog.miniEmojis.forEach { mini ->
                                Box(
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clip(CircleShape)
                                        .background(palette.surface)
                                        .border(0.6.dp, palette.border, CircleShape)
                                        .jimboBouncyClickable(pressedScale = 0.84f) { onPick(mini.code) },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    JimboMiniEmoji(mood = mini.mood, size = 22.dp)
                                }
                            }
                        }
                        LazyColumn(
                            modifier = Modifier.fillMaxWidth().height(if (isCompact) 182.dp else 156.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            items(JimboStickerCatalog.all.chunked(stickerCols)) { row ->
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    row.forEach { spec ->
                                        Column(
                                            modifier = Modifier
                                                .weight(1f)
                                                .clip(RoundedCornerShape(13.dp))
                                                .background(palette.surface)
                                                .border(0.6.dp, palette.border, RoundedCornerShape(13.dp))
                                                .jimboBouncyClickable(pressedScale = 0.88f) { onPick(spec.code) }
                                                .padding(vertical = 6.dp, horizontal = 3.dp),
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            verticalArrangement = Arrangement.spacedBy(2.dp),
                                        ) {
                                            JimboSticker(spec = spec, size = 48.dp)
                                            Text(spec.title, color = palette.textSecondary, fontSize = 9.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        }
                                    }
                                    repeat((stickerCols - row.size).coerceAtLeast(0)) { Spacer(Modifier.weight(1f)) }
                                }
                            }
                        }
                    }
                }
                1 -> {
                    LazyColumn(modifier = Modifier.fillMaxWidth().height(if (isCompact) 186.dp else 150.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(actionList.chunked(4)) { row ->
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                row.forEach { spec ->
                                    Column(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(palette.surface)
                                            .border(0.6.dp, palette.border, RoundedCornerShape(12.dp))
                                            .jimboBouncyClickable(pressedScale = 0.88f) { onPick(spec.code) }
                                            .padding(vertical = 7.dp, horizontal = 3.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(3.dp),
                                    ) {
                                        AnimatedKolobok(kind = spec.kind, size = 42.dp)
                                        Text(spec.title, color = palette.textSecondary, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                }
                                repeat((4 - row.size).coerceAtLeast(0)) { Spacer(Modifier.weight(1f)) }
                            }
                        }
                    }
                }
                2 -> {
                    LazyColumn(modifier = Modifier.fillMaxWidth().height(if (isCompact) 210.dp else 176.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        items((actionList + allOther).chunked(cols)) { row ->
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                row.forEach { spec ->
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(RoundedCornerShape(10.dp))
                                            .jimboBouncyClickable(pressedScale = 0.86f) { onPick(spec.code) }
                                            .padding(vertical = 4.dp),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        AnimatedKolobok(kind = spec.kind, size = pickerIconSize)
                                    }
                                }
                                repeat((cols - row.size).coerceAtLeast(0)) { Spacer(Modifier.weight(1f)) }
                            }
                        }
                    }
                }
                else -> {
                    val emojiCols = if (isCompact) 7 else 10
                    LazyColumn(modifier = Modifier.fillMaxWidth().height(150.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        items(QUICK_EMOJIS.chunked(emojiCols)) { row ->
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                                row.forEach { emoji ->
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(RoundedCornerShape(9.dp))
                                            .jimboBouncyClickable(pressedScale = 0.85f) { onPick(emoji) }
                                            .padding(vertical = 5.dp),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Text(emoji, fontSize = 24.sp)
                                    }
                                }
                                repeat((emojiCols - row.size).coerceAtLeast(0)) { Spacer(Modifier.weight(1f)) }
                            }
                        }
                    }
                }
            }
        }
        Text(
            when {
                selectedTab == 0 -> "Векторные стикеры Jimbo (*JIMBO:...*); в старых клиентах виден код"
                instantSend -> "Нажатие сразу отправляет смайл · Настройки → Оформление"
                else -> "Нажатие вставляет код в сообщение"
            },
            color = palette.textSecondary,
            fontSize = 10.sp,
        )
    }
}

internal fun protocolLabel(id: ProtocolId): String = when (id) {
    ProtocolId.OSCAR -> "ICQ"
    ProtocolId.XMPP -> "XMPP"
    ProtocolId.MATRIX -> "Matrix"
    ProtocolId.MESH -> "Mesh"
    ProtocolId.TELEGRAM -> "TG"
    else -> id.value.uppercase()
}

internal fun protocolColor(id: ProtocolId, palette: dev.jimmnext.designsystem.JimmColors): Color = when (id) {
    ProtocolId.OSCAR -> palette.protoOscar
    ProtocolId.XMPP -> palette.protoXmpp
    ProtocolId.MATRIX -> palette.protoMatrix
    ProtocolId.MESH -> palette.protoMesh
    else -> palette.accent
}

internal fun statusRankFor(code: String): Int = when (code.uppercase()) {
    "ONLINE", "FREE_FOR_CHAT" -> 0
    "AWAY", "NA" -> 1
    "OCCUPIED", "DND" -> 2
    "INVISIBLE" -> 3
    else -> 4
}

internal fun statusLabelFor(code: String): String = when (code.uppercase()) {
    "ONLINE" -> "Онлайн"
    "FREE_FOR_CHAT" -> "Готов поболтать"
    "AWAY" -> "Отошёл"
    "NA" -> "Недоступен"
    "DND" -> "Не беспокоить"
    "OCCUPIED" -> "Занят"
    "INVISIBLE" -> "Невидимый"
    else -> "Не в сети"
}

internal fun selfEffectiveStatusColor(
    state: MessengerUiState,
    palette: dev.jimmnext.designsystem.JimmColors,
): Color = when {
    state.isDemoMode -> statusColorFor(state.selfMainStatus, palette)
    state.isManualOffline -> palette.statusOffline
    state.isOnlineConnected -> statusColorFor(state.selfMainStatus, palette)
    state.isConnecting || state.isReconnecting -> palette.statusAway
    else -> palette.statusDnd
}

internal fun statusColorFor(code: String, palette: dev.jimmnext.designsystem.JimmColors): Color = when (code.uppercase()) {
    "ONLINE", "FREE_FOR_CHAT" -> palette.statusOnline
    "AWAY", "NA" -> palette.statusAway
    "DND", "OCCUPIED" -> palette.statusDnd
    "INVISIBLE" -> palette.statusInvisible
    else -> palette.statusOffline
}

internal fun avatarGradientFor(key: String): AvatarColors = when ((key.hashCode() and 0x7FFFFFFF) % 4) {
    0 -> AvatarColors(Color(0xFF21B858), Color(0xFF14B8A6))
    1 -> AvatarColors(Color(0xFFEC4899), Color(0xFFF59E0B))
    2 -> AvatarColors(Color(0xFF6366F1), Color(0xFF0EA5E9))
    else -> AvatarColors(Color(0xFF10B981), Color(0xFF3B82F6))
}
