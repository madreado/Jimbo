package dev.jimmnext.sharedui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.jimmnext.designsystem.AvatarColors
import dev.jimmnext.designsystem.JimmAvatar
import dev.jimmnext.designsystem.JimmIcons
import dev.jimmnext.designsystem.LocalJimmColors
import dev.jimmnext.domain.ProtocolId

@Composable
internal fun AvatarSyncPill(
    status: AvatarSyncStatus,
    modifier: Modifier = Modifier,
) {
    val palette = LocalJimmColors.current
    val (label, dotColor, icon) = when (status) {
        AvatarSyncStatus.NONE -> Triple("Фото не выбрано", palette.textSecondary, null)
        AvatarSyncStatus.LOCAL_ONLY -> Triple("Только локально · не на сервере", palette.statusAway, JimmIcons.CloudOff)
        AvatarSyncStatus.UPLOADING -> Triple("Выгрузка на сервер…", palette.protoXmpp, null)
        AvatarSyncStatus.SYNCED -> Triple("Загружено на сервер", palette.accent, JimmIcons.Check)
        AvatarSyncStatus.FAILED -> Triple("Ошибка выгрузки на сервер", palette.statusDnd, JimmIcons.CloudOff)
    }

    Row(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(dotColor.copy(alpha = 0.14f))
            .border(0.6.dp, dotColor.copy(alpha = 0.45f), RoundedCornerShape(10.dp))
            .padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = dotColor, modifier = Modifier.size(12.dp))
        } else {
            Box(modifier = Modifier.size(7.dp).clip(CircleShape).background(dotColor))
        }
        Text(
            text = label,
            color = dotColor,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
internal fun SettingsProfileTab(
    state: MessengerUiState,
    store: MessengerStore,
    isCompact: Boolean,
    avatarLoader: (String) -> ImageBitmap?,
    onPickAvatarFile: ((String) -> Unit) -> Unit,
    onUploadAvatar: (String) -> Unit = {},
) {
    val palette = LocalJimmColors.current
    val profile = state.selfProfile
    val bitmap = remember(profile.avatarImagePath) { profile.avatarImagePath?.let(avatarLoader) }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // Карточка аватара со статусом выгрузки на сервер
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(palette.surface)
                .border(1.dp, palette.border, RoundedCornerShape(16.dp))
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                if (bitmap != null) {
                    Image(
                        bitmap = bitmap,
                        contentDescription = "Аватар",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.size(68.dp).clip(CircleShape),
                    )
                } else {
                    JimmAvatar(
                        initials = profile.nickname.ifBlank { state.selfUin },
                        avatarColors = AvatarColors(palette.accent, Color(0xFF0EA5E9)),
                        statusColor = palette.statusOnline,
                        size = 68.dp,
                    )
                }
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Text(
                        text = "UIN ${state.selfUin}",
                        color = palette.textPrimary,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    AvatarSyncPill(status = profile.avatarSyncStatus)
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Button(
                    onClick = {
                        onPickAvatarFile { path ->
                            store.updateSelfProfile {
                                it.copy(
                                    avatarImagePath = path,
                                    avatarSyncStatus = AvatarSyncStatus.LOCAL_ONLY,
                                    avatarServerHash = null,
                                )
                            }
                        }
                    },
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = Color(0xFF04210F)),
                    modifier = Modifier.weight(1f).height(44.dp),
                ) {
                    Icon(JimmIcons.Camera, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(7.dp))
                    Text("Выбрать фото", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false)
                }
                if (profile.avatarImagePath != null) {
                    OutlinedButton(
                        onClick = {
                            store.updateSelfProfile {
                                it.copy(
                                    avatarImagePath = null,
                                    avatarSyncStatus = AvatarSyncStatus.NONE,
                                    avatarServerHash = null,
                                )
                            }
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.height(44.dp),
                    ) {
                        Text("Убрать", color = palette.textSecondary, fontSize = 13.sp, maxLines = 1, softWrap = false)
                    }
                }
            }
        }

        OutlinedTextField(
            value = profile.nickname,
            onValueChange = { v -> store.updateSelfProfile { it.copy(nickname = v) } },
            label = { Text("Никнейм") },
            singleLine = true,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth(),
        )
        if (isCompact) {
            OutlinedTextField(
                value = profile.firstName,
                onValueChange = { v -> store.updateSelfProfile { it.copy(firstName = v) } },
                label = { Text("Имя") },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = profile.city,
                onValueChange = { v -> store.updateSelfProfile { it.copy(city = v) } },
                label = { Text("Город") },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth(),
            )
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedTextField(
                    value = profile.firstName,
                    onValueChange = { v -> store.updateSelfProfile { it.copy(firstName = v) } },
                    label = { Text("Имя") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f),
                )
                OutlinedTextField(
                    value = profile.city,
                    onValueChange = { v -> store.updateSelfProfile { it.copy(city = v) } },
                    label = { Text("Город") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f),
                )
            }
        }
        OutlinedTextField(
            value = profile.about,
            onValueChange = { v -> store.updateSelfProfile { it.copy(about = v) } },
            label = { Text("О себе / Био") },
            maxLines = 4,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth(),
        )

        // Кнопки реальной синхронизации BART (0x0010) и ICQ Meta (0x0015)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Button(
                onClick = { store.saveSelfProfileToServer() },
                enabled = state.isOnlineConnected && !state.isDemoMode,
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = Color(0xFF04210F)),
                modifier = Modifier.weight(1f).height(44.dp),
            ) {
                Text("Сохранить на сервер", fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false)
            }
            OutlinedButton(
                onClick = { store.requestOwnProfileFromServer() },
                enabled = state.isOnlineConnected && !state.isDemoMode,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.height(44.dp),
            ) {
                Text("Обновить", color = palette.textPrimary, fontSize = 12.5.sp, maxLines = 1, softWrap = false)
            }
        }
        val avatarPath = profile.avatarImagePath
        if (avatarPath != null) {
            OutlinedButton(
                onClick = { onUploadAvatar(avatarPath) },
                enabled = state.isOnlineConnected && !state.isDemoMode && profile.avatarSyncStatus != AvatarSyncStatus.UPLOADING,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth().height(42.dp),
            ) {
                val uploadLabel = if (profile.avatarSyncStatus == AvatarSyncStatus.UPLOADING) {
                    "Выгрузка аватара в BART…"
                } else {
                    "Загрузить аватар на сервер (BART 64×64)"
                }
                Text(uploadLabel, color = palette.accent, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false)
            }
        }

        val syncTint = when (profile.avatarSyncStatus) {
            AvatarSyncStatus.SYNCED -> palette.accent
            AvatarSyncStatus.FAILED -> palette.statusDnd
            else -> palette.textSecondary
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(syncTint.copy(alpha = 0.08f))
                .border(1.dp, syncTint.copy(alpha = 0.25f), RoundedCornerShape(14.dp))
                .padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.Top,
        ) {
            Icon(
                if (profile.avatarSyncStatus == AvatarSyncStatus.SYNCED) JimmIcons.Check else JimmIcons.Info,
                contentDescription = null,
                tint = syncTint,
                modifier = Modifier.size(18.dp).padding(top = 2.dp),
            )
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    when (profile.avatarSyncStatus) {
                        AvatarSyncStatus.SYNCED -> "Аватар загружен на сервер BART"
                        AvatarSyncStatus.UPLOADING -> "Идёт отправка в BART 0x0010…"
                        AvatarSyncStatus.FAILED -> "Сервер отклонил загрузку аватара"
                        else -> "Синхронизация BART 0x0010 и Meta 0x0015"
                    },
                    color = palette.textPrimary,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                val detail = buildString {
                    if (profile.avatarSyncStatus == AvatarSyncStatus.FAILED && !state.lastNotice.isNullOrBlank()) {
                        append(state.lastNotice)
                        append("\n")
                    }
                    profile.avatarServerHash?.let { append("MD5 на сервере: $it. ") }
                    append("Фото автоматически сжимается до 64×64 (≤7 КБ) для совместимости с ICQ/Jimm/QIP. Анкета сохраняется через ICQ Meta 0x03EA + 0x0406 (CP1251).")
                }
                Text(
                    detail,
                    color = palette.textSecondary,
                    fontSize = 11.5.sp,
                    lineHeight = 16.sp,
                )
            }
        }
    }
}

@Composable
internal fun SettingsAccountsTab(
    state: MessengerUiState,
    store: MessengerStore,
    isCompact: Boolean,
) {
    val palette = LocalJimmColors.current
    var showAddForm by remember { mutableStateOf(false) }
    var proto by remember { mutableStateOf(ProtocolId.OSCAR) }
    var address by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var host by remember { mutableStateOf("icq.jimm.online") }
    var port by remember { mutableStateOf("5193") }
    var useTls by remember { mutableStateOf(true) }

    fun submit() {
        if (address.isBlank()) return
        val defaultPort = when (proto) {
            ProtocolId.OSCAR -> if (useTls) 5193 else 5190
            ProtocolId.XMPP -> if (useTls) 5222 else 5222
            ProtocolId.MATRIX -> if (useTls) 443 else 8008
            ProtocolId.MESH -> 49520
            else -> 443
        }
        val p = port.toIntOrNull() ?: defaultPort
        val needsPassword = proto != ProtocolId.MESH
        if (needsPassword && password.isBlank()) return
        if (proto == ProtocolId.MATRIX && host.isBlank()) return
        store.connectLive(
            LoginConnectionRequest(
                uin = address.trim(),
                password = password,
                host = host.trim().ifBlank { if (proto == ProtocolId.MESH) "lan-mesh" else host.trim() },
                port = p,
                useTls = if (proto == ProtocolId.MESH) false else useTls,
                protocolId = proto,
            )
        )
        showAddForm = false; address = ""; password = ""
    }

    val accounts = state.savedAccounts.ifEmpty {
        listOf(SavedAccountUi("cur", ProtocolId.OSCAR, state.selfUin, "icq.jimm.online", 5193, true, active = true))
    }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        accounts.forEach { acc ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(if (acc.active) palette.accentSoft else palette.surface)
                    .border(1.dp, if (acc.active) palette.accent else palette.border, RoundedCornerShape(14.dp))
                    .clickable { if (!acc.active) store.switchSavedAccount(acc.id) }
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("${protocolLabel(acc.protocolId)} · ${acc.uin}", color = palette.textPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("${if (acc.useTls) "TLS" else "TCP"} · ${acc.host}:${acc.port}", color = if (acc.active) palette.accent else palette.textSecondary, fontSize = 11.5.sp, fontFamily = FontFamily.Monospace, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Text(if (acc.active) "Активен" else acc.statusNote, color = if (acc.active) palette.accent else palette.textSecondary, fontSize = 11.5.sp, fontWeight = FontWeight.Medium, maxLines = 1)
            }
        }

        if (showAddForm) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(palette.surface)
                    .border(1.dp, palette.border, RoundedCornerShape(16.dp))
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                    listOf(ProtocolId.OSCAR to "ICQ", ProtocolId.XMPP to "XMPP", ProtocolId.MATRIX to "Matrix", ProtocolId.MESH to "Mesh").forEach { (id, label) ->
                        val on = proto == id
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (on) palette.accentSoft else palette.background)
                                .border(1.dp, if (on) palette.accent else palette.border, RoundedCornerShape(10.dp))
                                .clickable {
                                    proto = id
                                    when (id) {
                                        ProtocolId.OSCAR -> { host = "icq.jimm.online"; port = "5193"; useTls = true }
                                        ProtocolId.XMPP -> { host = "jabber.org"; port = "5222"; useTls = true }
                                        ProtocolId.MATRIX -> { host = ""; port = "443"; useTls = true }
                                        else -> { host = ""; port = "49520"; useTls = false }
                                    }
                                }
                                .padding(vertical = 9.dp),
                            contentAlignment = Alignment.Center,
                        ) { Text(label, color = if (on) palette.accent else palette.textSecondary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1) }
                    }
                }
                val addressLabel = when (proto) {
                    ProtocolId.OSCAR -> "UIN"
                    ProtocolId.XMPP -> "JID (user@domain)"
                    ProtocolId.MATRIX -> "Логин (@user:server)"
                    else -> "Ник в LAN"
                }
                val serverLabel = when (proto) {
                    ProtocolId.MATRIX -> "Свой сервер Matrix"
                    ProtocolId.MESH -> "IP пира (опц.)"
                    else -> "Сервер"
                }
                if (isCompact) {
                    OutlinedTextField(value = address, onValueChange = { address = it }, label = { Text(addressLabel) }, singleLine = true, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth())
                    if (proto != ProtocolId.MESH) {
                        OutlinedTextField(
                            value = password, onValueChange = { password = it }, label = { Text("Пароль") }, singleLine = true, visualTransformation = PasswordVisualTransformation(), shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                } else {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(value = address, onValueChange = { address = it }, label = { Text(addressLabel) }, singleLine = true, shape = RoundedCornerShape(12.dp), modifier = Modifier.weight(1f))
                        if (proto != ProtocolId.MESH) {
                            OutlinedTextField(
                                value = password, onValueChange = { password = it }, label = { Text("Пароль") }, singleLine = true, visualTransformation = PasswordVisualTransformation(), shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.weight(1f).onPreviewKeyEvent { ev ->
                                    if (ev.type == KeyEventType.KeyDown && (ev.key == Key.Enter || ev.key == Key.NumPadEnter)) { submit(); true } else false
                                },
                            )
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(value = host, onValueChange = { host = it }, label = { Text(serverLabel) }, singleLine = true, shape = RoundedCornerShape(12.dp), modifier = Modifier.weight(1.6f))
                    OutlinedTextField(value = port, onValueChange = { port = it.filter(Char::isDigit) }, label = { Text("Порт") }, singleLine = true, shape = RoundedCornerShape(12.dp), modifier = Modifier.weight(0.9f))
                }
                if (proto != ProtocolId.MESH) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(if (proto == ProtocolId.MATRIX) "HTTPS / TLS" else "Шифрование TLS", color = palette.textPrimary, fontSize = 13.sp)
                        Switch(checked = useTls, onCheckedChange = { useTls = it })
                    }
                } else {
                    Text("Без интернета и сервера (Wi-Fi/LAN). Без E2EE.", color = palette.statusAway, fontSize = 11.5.sp)
                }
                val canSubmit = address.isNotBlank() &&
                    (proto == ProtocolId.MESH || password.isNotBlank()) &&
                    (proto != ProtocolId.MATRIX || host.isNotBlank())
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = ::submit,
                        enabled = canSubmit,
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = Color(0xFF04210F)),
                        modifier = Modifier.weight(1f).height(44.dp),
                    ) {
                        Text("Подключить", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false)
                    }
                    OutlinedButton(
                        onClick = { showAddForm = false },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.height(44.dp),
                    ) { Text("Отмена", color = palette.textSecondary, fontSize = 13.sp, maxLines = 1, softWrap = false) }
                }
            }
        } else {
            Button(
                onClick = { showAddForm = true },
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = Color(0xFF04210F)),
                modifier = Modifier.fillMaxWidth().height(46.dp),
            ) {
                Text("+ Добавить аккаунт", fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false)
            }
        }

        OutlinedButton(
            onClick = store::logout,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth().height(44.dp),
        ) {
            Text(
                if (state.isDemoMode) "Выйти из демо-режима" else "Выйти на экран входа",
                color = palette.statusDnd,
                fontSize = 13.sp,
                maxLines = 1,
                softWrap = false,
            )
        }
    }
}
