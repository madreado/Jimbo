package dev.jimmnext.sharedui

import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.jimmnext.designsystem.AnimatedKolobok
import dev.jimmnext.designsystem.JimmDensityMode
import dev.jimmnext.designsystem.JimmIcons
import dev.jimmnext.designsystem.JimmVisualStyle
import dev.jimmnext.designsystem.JimboMascot1A
import dev.jimmnext.designsystem.JimboMood
import dev.jimmnext.designsystem.KolobokKind
import dev.jimmnext.designsystem.LocalJimmColors
import dev.jimmnext.designsystem.ProtocolBadgeStyle

@Composable
internal fun SettingsDesignTab(
    state: MessengerUiState,
    store: MessengerStore,
    onPickKolobokFolder: ((String) -> Unit) -> Unit = {},
) {
    val palette = LocalJimmColors.current
    var designTap by remember { mutableStateOf(0) }
    val (previewMood, previewLine) = when {
        state.metrics.reducedMotion -> JimboMood.SLEEP to "Тихий режим — анимации сведены к минимуму"
        !state.metrics.animateKoloboks -> JimboMood.SQUINT to "Анимация Колобков и стикеров на паузе"
        state.visualStyle == JimmVisualStyle.AMOLED_BLACK -> JimboMood.COOL to "Глубокий AMOLED — экономия OLED"
        state.visualStyle == JimmVisualStyle.CLASSIC_QIP -> JimboMood.COFFEE to "Та самая классика QIP!"
        state.visualStyle == JimmVisualStyle.EMERALD_AIR -> JimboMood.LOVE to "Лёгкий изумрудный стиль"
        state.visualStyle == JimmVisualStyle.OBSIDIAN_SILK -> JimboMood.THINK to "Строгий обсидиан"
        else -> JimboMood.HAPPY to "Фирменный стиль Jimbo Classic"
    }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(palette.surface)
                .border(1.dp, palette.border, RoundedCornerShape(16.dp))
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            JimboMascot1A(
                size = 60.dp,
                mood = previewMood,
                tapTrigger = designTap,
                onTap = { designTap++ },
            )
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("Предпросмотр атмосферы", color = palette.textPrimary, fontSize = 13.5.sp, fontWeight = FontWeight.Bold)
                Text(previewLine, color = palette.textSecondary, fontSize = 11.5.sp, maxLines = 2)
            }
        }
        Text("Стиль оформления", color = palette.textSecondary, fontSize = 12.sp, fontWeight = FontWeight.Medium)
        val styleRows = listOf(
            listOf(
                JimmVisualStyle.NEO_JIMM_PRO to "Jimbo Classic",
                JimmVisualStyle.EMERALD_AIR to "Emerald",
                JimmVisualStyle.OBSIDIAN_SILK to "Obsidian",
            ),
            listOf(
                JimmVisualStyle.AMOLED_BLACK to "AMOLED",
                JimmVisualStyle.CLASSIC_QIP to "Classic QIP",
            ),
        )
        Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
            styleRows.forEach { itemsRow ->
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                    itemsRow.forEach { (style, name) ->
                        val on = state.visualStyle == style
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (on) palette.accentSoft else palette.surface)
                                .border(1.dp, if (on) palette.accent else palette.border, RoundedCornerShape(12.dp))
                                .clickable { store.setThemeStyle(style, if (style == JimmVisualStyle.AMOLED_BLACK) true else state.darkTheme) }
                                .padding(vertical = 11.dp, horizontal = 4.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(name, color = if (on) palette.accent else palette.textPrimary, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false)
                        }
                    }
                    repeat(3 - itemsRow.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }

        Text("Плотность интерфейса", color = palette.textSecondary, fontSize = 12.sp, fontWeight = FontWeight.Medium)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
            JimmDensityMode.entries.forEach { mode ->
                val on = state.metrics.density == mode
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (on) palette.accentSoft else palette.surface)
                        .border(1.dp, if (on) palette.accent else palette.border, RoundedCornerShape(12.dp))
                        .clickable { store.setDensityMode(mode) }
                        .padding(vertical = 10.dp, horizontal = 4.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(mode.label, color = if (on) palette.accent else palette.textPrimary, fontSize = 12.5.sp, fontWeight = FontWeight.Medium, maxLines = 1, softWrap = false)
                }
            }
        }

        Text("Значок протокола (ICQ / XMPP)", color = palette.textSecondary, fontSize = 12.sp, fontWeight = FontWeight.Medium)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
            ProtocolBadgeStyle.entries.forEach { st ->
                val on = state.metrics.protocolBadgeStyle == st
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (on) palette.accentSoft else palette.surface)
                        .border(1.dp, if (on) palette.accent else palette.border, RoundedCornerShape(12.dp))
                        .clickable { store.setProtocolBadgeStyle(st) }
                        .padding(vertical = 10.dp, horizontal = 4.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(st.label, color = if (on) palette.accent else palette.textPrimary, fontSize = 12.5.sp, maxLines = 1, softWrap = false)
                }
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(palette.surface)
                .border(1.dp, palette.border, RoundedCornerShape(16.dp))
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                AnimatedKolobok(kind = KolobokKind.LAUGH, size = state.metrics.kolobokSizeDp.dp)
                Column(modifier = Modifier.weight(1f)) {
                    Text("Размер Колобков: ${state.metrics.kolobokSizeDp}dp", color = palette.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    Slider(
                        value = state.metrics.kolobokSizeDp.toFloat(),
                        onValueChange = { store.setKolobokSize(it.toInt()) },
                        valueRange = 22f..52f,
                    )
                }
            }
            Text(
                if (state.customKolobokDir != null) "Свой GIF-пак: ${state.customKolobokDir}" else "Встроенный пак: Google Noto Animated WebP (36 шт.)",
                color = palette.textSecondary,
                fontSize = 11.sp,
            )
            if (state.customKolobokDir != null) {
                OutlinedButton(onClick = { store.setCustomKolobokDir(null) }, shape = RoundedCornerShape(10.dp)) {
                    Text("Вернуть встроенные Колобки", color = palette.textSecondary, fontSize = 12.sp)
                }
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
            SettingSwitchRow("Тёмная тема", state.darkTheme) { store.setThemeStyle(state.visualStyle, it) }
            Box(Modifier.fillMaxWidth().height(0.7.dp).background(palette.border))
            SettingSwitchRow("Отправлять Колобки сразу по тапу", state.metrics.instantSendSmileys) { store.toggleInstantSendSmileys() }
            Box(Modifier.fillMaxWidth().height(0.7.dp).background(palette.border))
            SettingSwitchRow("Анимация Колобков", state.metrics.animateKoloboks) { store.toggleKolobokAnimation() }
            Box(Modifier.fillMaxWidth().height(0.7.dp).background(palette.border))
            SettingSwitchRow("Уменьшить анимацию", state.metrics.reducedMotion) { store.toggleReducedMotion() }
        }
    }
}

@Composable
internal fun SettingsSoundTab(
    state: MessengerUiState,
    store: MessengerStore,
    onPickWavFile: ((String) -> Unit) -> Unit = {},
    onRequestNowPlayingAccess: () -> Unit = {},
    isNowPlayingGranted: Boolean = false,
) {
    val palette = LocalJimmColors.current
    val s = state.soundSettings
    var targetEvent by remember { mutableStateOf(SoundEffect.INCOMING_UH_OH) }
    var showArchive by remember { mutableStateOf(false) }

    val activeId = when (targetEvent) {
        SoundEffect.INCOMING_UH_OH -> s.incomingSoundId
        SoundEffect.OUTGOING_SEND -> s.outgoingSoundId
        SoundEffect.BUDDY_ONLINE -> s.onlineSoundId
    }
    val activeCustom = when (targetEvent) {
        SoundEffect.INCOMING_UH_OH -> s.incomingCustomWav
        SoundEffect.OUTGOING_SEND -> s.outgoingCustomWav
        SoundEffect.BUDDY_ONLINE -> s.onlineCustomWav
    }

    val recommendedSounds = remember(state.soundLibrary) { state.soundLibrary.filter { it.isRecommended } }
    val archiveSounds = remember(state.soundLibrary) { state.soundLibrary.filterNot { it.isRecommended } }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(palette.surface)
                .border(1.dp, palette.border, RoundedCornerShape(16.dp))
                .padding(horizontal = 14.dp, vertical = 6.dp),
        ) {
            SettingSwitchRow("Звуки приложения", s.enabled) { v -> store.updateSoundSettings { it.copy(enabled = v) } }
            Box(Modifier.fillMaxWidth().height(0.7.dp).background(palette.border))
            SettingSwitchRow("Не беспокоить (тихий режим)", s.dndSilent) { v -> store.updateSoundSettings { it.copy(dndSilent = v) } }
            Box(Modifier.fillMaxWidth().height(0.7.dp).background(palette.border))
            SettingSwitchRow("Уведомления о входящих сообщениях", s.incomingNotifications) { v -> store.updateSoundSettings { it.copy(incomingNotifications = v) } }
            Box(Modifier.fillMaxWidth().height(0.7.dp).background(palette.border))
            SettingSwitchRow("Постоянное уведомление в фоне (24/7 сокет)", s.keepAliveNotification) { v -> store.updateSoundSettings { it.copy(keepAliveNotification = v) } }
            Box(Modifier.fillMaxWidth().height(0.7.dp).background(palette.border))
            SettingSwitchRow("Музыка в X-статусе («Сейчас играет»)", state.nowPlayingEnabled) { v ->
                store.setNowPlayingEnabled(v)
                if (v && !isNowPlayingGranted) onRequestNowPlayingAccess()
            }
            if (state.nowPlayingEnabled) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.weight(1f)) {
                        Icon(JimmIcons.MusicNote, contentDescription = null, tint = palette.accent, modifier = Modifier.size(14.dp))
                        Text(
                            when {
                                !isNowPlayingGranted -> "Нужен доступ к медиасессиям в системе"
                                !state.nowPlayingTrack.isNullOrBlank() -> "Играет: ${state.nowPlayingTrack}"
                                else -> "Ожидание плеера…"
                            },
                            color = if (isNowPlayingGranted) palette.textSecondary else palette.statusAway,
                            fontSize = 11.5.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (!isNowPlayingGranted) {
                        Text(
                            "Разрешить",
                            color = palette.accent,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.clickable(onClick = onRequestNowPlayingAccess).padding(start = 8.dp),
                        )
                    }
                }
            }
            Box(Modifier.fillMaxWidth().height(0.7.dp).background(palette.border))
            Column(modifier = Modifier.padding(vertical = 8.dp)) {
                Text("Громкость: ${s.volumePercent}%", color = palette.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                Slider(
                    value = s.volumePercent.toFloat(),
                    onValueChange = { v -> store.updateSoundSettings { it.copy(volumePercent = v.toInt()) } },
                    valueRange = 0f..100f,
                )
            }
        }

        Text("Событие:", color = palette.textSecondary, fontSize = 12.sp, fontWeight = FontWeight.Medium)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
            listOf(
                SoundEffect.INCOMING_UH_OH to "Входящее",
                SoundEffect.OUTGOING_SEND to "Отправка",
                SoundEffect.BUDDY_ONLINE to "Онлайн",
            ).forEach { (ev, label) ->
                val on = targetEvent == ev
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (on) palette.accentSoft else palette.surface)
                        .border(1.dp, if (on) palette.accent else palette.border, RoundedCornerShape(12.dp))
                        .clickable { targetEvent = ev }
                        .padding(vertical = 10.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(label, color = if (on) palette.accent else palette.textPrimary, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false)
                }
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            Button(
                onClick = { store.testSound(targetEvent) },
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = Color(0xFF04210F)),
                modifier = Modifier.weight(1f).height(44.dp),
            ) {
                Icon(JimmIcons.Play, contentDescription = null, modifier = Modifier.size(15.dp))
                Spacer(Modifier.width(6.dp))
                Text("Прослушать", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false)
            }
            OutlinedButton(
                onClick = {
                    onPickWavFile { path ->
                        store.updateSoundSettings {
                            when (targetEvent) {
                                SoundEffect.INCOMING_UH_OH -> it.copy(incomingCustomWav = path)
                                SoundEffect.OUTGOING_SEND -> it.copy(outgoingCustomWav = path)
                                SoundEffect.BUDDY_ONLINE -> it.copy(onlineCustomWav = path)
                            }
                        }
                        store.testSound(targetEvent)
                    }
                },
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.height(44.dp),
            ) { Text("Свой .wav", color = palette.textPrimary, fontSize = 13.sp, maxLines = 1, softWrap = false) }
        }

        if (activeCustom != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(palette.accentSoft)
                    .padding(horizontal = 12.dp, vertical = 9.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "Свой файл: ${activeCustom.substringAfterLast('\\').substringAfterLast('/')}",
                    color = palette.accent,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    "Сброс",
                    color = palette.statusDnd,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.clickable {
                        store.updateSoundSettings {
                            when (targetEvent) {
                                SoundEffect.INCOMING_UH_OH -> it.copy(incomingCustomWav = null)
                                SoundEffect.OUTGOING_SEND -> it.copy(outgoingCustomWav = null)
                                SoundEffect.BUDDY_ONLINE -> it.copy(onlineCustomWav = null)
                            }
                        }
                    }.padding(start = 10.dp),
                )
            }
        }

        Text("Студийные звуки (Google Material Design + системный):", color = palette.textSecondary, fontSize = 12.sp, fontWeight = FontWeight.Medium)
        SoundPresetGroup(
            presets = recommendedSounds.ifEmpty { state.soundLibrary },
            activeId = activeId,
            activeCustom = activeCustom,
            onPick = { item ->
                store.updateSoundSettings {
                    when (targetEvent) {
                        SoundEffect.INCOMING_UH_OH -> it.copy(incomingSoundId = item.id, incomingCustomWav = null)
                        SoundEffect.OUTGOING_SEND -> it.copy(outgoingSoundId = item.id, outgoingCustomWav = null)
                        SoundEffect.BUDDY_ONLINE -> it.copy(onlineSoundId = item.id, onlineCustomWav = null)
                    }
                }
                store.previewSoundPreset(item.id)
            },
        )

        if (archiveSounds.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(palette.surface)
                    .clickable { showArchive = !showArchive }
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Архив звуков (синтез / CC0 / Lyria, ${archiveSounds.size})", color = palette.textSecondary, fontSize = 12.5.sp, fontWeight = FontWeight.Medium)
                Text(if (showArchive) "Скрыть" else "Показать", color = palette.accent, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            }
            AnimatedVisibility(visible = showArchive) {
                SoundPresetGroup(
                    presets = archiveSounds,
                    activeId = activeId,
                    activeCustom = activeCustom,
                    onPick = { item ->
                        store.updateSoundSettings {
                            when (targetEvent) {
                                SoundEffect.INCOMING_UH_OH -> it.copy(incomingSoundId = item.id, incomingCustomWav = null)
                                SoundEffect.OUTGOING_SEND -> it.copy(outgoingSoundId = item.id, outgoingCustomWav = null)
                                SoundEffect.BUDDY_ONLINE -> it.copy(onlineSoundId = item.id, onlineCustomWav = null)
                            }
                        }
                        store.previewSoundPreset(item.id)
                    },
                )
            }
        }
    }
}

@Composable
private fun SoundPresetGroup(
    presets: List<SoundPresetUi>,
    activeId: String,
    activeCustom: String?,
    onPick: (SoundPresetUi) -> Unit,
) {
    val palette = LocalJimmColors.current
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        presets.forEach { item ->
            val selected = activeCustom == null && activeId == item.id
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(if (selected) palette.accentSoft else palette.surface)
                    .border(1.dp, if (selected) palette.accent else palette.border, RoundedCornerShape(12.dp))
                    .clickable { onPick(item) }
                    .padding(horizontal = 13.dp, vertical = 11.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    item.label,
                    color = if (selected) palette.accent else palette.textPrimary,
                    fontSize = 13.sp,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(if (selected) palette.accent.copy(alpha = 0.2f) else palette.background),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = if (selected) JimmIcons.Check else JimmIcons.Play,
                        contentDescription = null,
                        tint = if (selected) palette.accent else palette.textSecondary,
                        modifier = Modifier.size(14.dp),
                    )
                }
            }
        }
    }
}

@Composable
internal fun SettingsPrivacyTab(state: MessengerUiState, store: MessengerStore) {
    val palette = LocalJimmColors.current
    val p = state.privacySettings
    val pc = state.passcodeSettings
    var manualBan by remember { mutableStateOf("") }
    var newPin by remember { mutableStateOf("") }
    var confirmPin by remember { mutableStateOf("") }
    var pinErr by remember { mutableStateOf<String?>(null) }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // Локальный код-пароль (Passcode Lock, PBKDF2-HMAC-SHA256)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(palette.surface)
                .border(1.dp, palette.border, RoundedCornerShape(16.dp))
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(JimmIcons.Lock, contentDescription = null, tint = if (pc.enabled) palette.accent else palette.textSecondary, modifier = Modifier.size(18.dp))
                    Text("Код-пароль (Passcode Lock)", color = palette.textPrimary, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                }
                if (pc.enabled) {
                    Text(
                        "🔒 Заблокировать",
                        color = palette.accent,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.clickable { store.lockAppNow() },
                    )
                }
            }
            Text(
                "Блокирует интерфейс до ввода пароля (уведомления продолжают приходить). Хранится как PBKDF2-хэш с солью; файл SQLite на диске не шифрует.",
                color = palette.textSecondary,
                fontSize = 11.5.sp,
                lineHeight = 15.5.sp,
            )
            OutlinedTextField(
                value = newPin,
                onValueChange = { newPin = it; pinErr = null },
                label = { Text(if (pc.enabled) "Новый код-пароль (мин. 4 симв.)" else "Код-пароль (мин. 4 символа)") },
                singleLine = true,
                visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation(),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = confirmPin,
                onValueChange = { confirmPin = it; pinErr = null },
                label = { Text("Повторите код-пароль") },
                singleLine = true,
                visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation(),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth(),
            )
            pinErr?.let { Text(it, color = palette.statusDnd, fontSize = 11.5.sp) }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                Button(
                    onClick = {
                        when {
                            newPin.trim().length < 4 -> pinErr = "Минимум 4 символа"
                            newPin.trim() != confirmPin.trim() -> pinErr = "Пароли не совпадают"
                            else -> {
                                store.setPasscode(newPin)
                                newPin = ""
                                confirmPin = ""
                                pinErr = null
                            }
                        }
                    },
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = Color(0xFF04210F)),
                    modifier = Modifier.weight(1f).height(42.dp),
                ) {
                    Text(if (pc.enabled) "Сменить пароль" else "Включить пароль", fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
                }
                if (pc.enabled) {
                    OutlinedButton(
                        onClick = { store.disablePasscode(); newPin = ""; confirmPin = "" },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.height(42.dp),
                    ) {
                        Text("Отключить", color = palette.statusDnd, fontSize = 12.5.sp)
                    }
                }
            }
            if (pc.enabled) {
                Text("Автоблокировка при бездействии:", color = palette.textSecondary, fontSize = 11.5.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                    listOf(0 to "Выкл", 1 to "1м", 5 to "5м", 15 to "15м", 60 to "1ч").forEach { (mins, label) ->
                        val on = pc.autoLockMinutes == mins
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(9.dp))
                                .background(if (on) palette.accentSoft else palette.background)
                                .border(0.8.dp, if (on) palette.accent else palette.border, RoundedCornerShape(9.dp))
                                .clickable { store.setAutoLockMinutes(mins) }
                                .padding(vertical = 7.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(label, color = if (on) palette.accent else palette.textPrimary, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
                SettingSwitchRow(
                    "Скрывать текст уведомлений при блокировке",
                    pc.hideNotificationText,
                    store::setHideNotificationTextWhenLocked,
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
            SettingSwitchRow("Скрывать забаненных из списка", p.hideBannedCompletely) { v -> store.updatePrivacySettings { it.copy(hideBannedCompletely = v) } }
            Box(Modifier.fillMaxWidth().height(0.7.dp).background(palette.border))
            SettingSwitchRow("Антиспам-бот для незнакомцев", p.antiSpamEnabled) { v -> store.updatePrivacySettings { it.copy(antiSpamEnabled = v) } }
        }
        if (p.antiSpamEnabled) {
            OutlinedTextField(value = p.antiSpamQuestion, onValueChange = { q -> store.updatePrivacySettings { it.copy(antiSpamQuestion = q) } }, label = { Text("Контрольный вопрос") }, singleLine = true, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = p.antiSpamAnswer, onValueChange = { a -> store.updatePrivacySettings { it.copy(antiSpamAnswer = a) } }, label = { Text("Правильный ответ") }, singleLine = true, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth())
        }
        Text("Чёрный список (${p.banned.size})", color = palette.textSecondary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = manualBan,
                onValueChange = { manualBan = it },
                label = { Text("UIN или адрес") },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.weight(1f),
            )
            Button(
                onClick = { store.banManualAddress(manualBan); manualBan = "" },
                enabled = manualBan.isNotBlank(),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = palette.statusDnd, contentColor = Color.White),
                modifier = Modifier.height(52.dp),
            ) {
                Text("В бан", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false)
            }
        }
        if (p.banned.isEmpty()) {
            Text(
                "Бан-лист пуст. Забанить контакт можно долгим нажатием на чат или из карточки контакта.",
                color = palette.textSecondary,
                fontSize = 12.sp,
                lineHeight = 17.sp,
            )
        } else {
            p.banned.forEach { b ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(palette.surface)
                        .border(1.dp, palette.border, RoundedCornerShape(12.dp))
                        .padding(horizontal = 13.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(b.displayName, color = palette.textPrimary, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("${b.address} · ${b.reason}", color = palette.textSecondary, fontSize = 11.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Text(
                        "Разбанить",
                        color = palette.accent,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.clickable { store.unbanContact(b.address) }.padding(horizontal = 8.dp, vertical = 6.dp),
                    )
                }
            }
        }
    }
}

@Composable
internal fun SettingsFoldersAndLabTab(isLab: Boolean, state: MessengerUiState, store: MessengerStore) {
    val palette = LocalJimmColors.current
    if (isLab) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "Трафик FLAP/SNAC (секреты скрыты)",
                    color = palette.textSecondary,
                    fontSize = 12.sp,
                    modifier = Modifier.weight(1f),
                )
                if (state.labLines.isNotEmpty()) {
                    Text(
                        "Очистить",
                        color = palette.accent,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.clickable { store.clearLabLines() }.padding(horizontal = 6.dp, vertical = 4.dp),
                    )
                }
            }
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(340.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(palette.surface)
                    .border(1.dp, palette.border, RoundedCornerShape(14.dp))
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                if (state.labLines.isEmpty()) {
                    item {
                        Text("Журнал пакетов пуст.", color = palette.textSecondary, fontSize = 12.sp, fontFamily = FontFamily.Monospace)
                    }
                } else {
                    items(state.labLines) { line ->
                        Text(line, color = palette.textPrimary, fontSize = 11.sp, lineHeight = 15.sp, fontFamily = FontFamily.Monospace)
                    }
                }
            }
        }
        return
    }

    var folderName by remember { mutableStateOf("") }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            OutlinedTextField(
                value = folderName,
                onValueChange = { folderName = it },
                label = { Text("Название новой папки") },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.weight(1f),
            )
            Button(
                onClick = { store.createFolder(folderName); folderName = "" },
                enabled = folderName.isNotBlank(),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = Color(0xFF04210F)),
                modifier = Modifier.height(52.dp),
            ) {
                Text("Создать", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false)
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            state.folders.forEach { f ->
                val count = if (f.id == "all") state.contacts.size else state.contacts.count { it.groupId == f.id }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(palette.surface)
                        .border(1.dp, palette.border, RoundedCornerShape(14.dp))
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(JimmIcons.Folder, contentDescription = null, tint = Color(0xFFFBBF24), modifier = Modifier.size(19.dp))
                        Text(
                            "${f.title} ($count)",
                            color = palette.textPrimary,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (f.id != "all") {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(palette.statusDnd.copy(alpha = 0.14f))
                                .clickable { store.deleteFolder(f.id) },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(JimmIcons.Trash, contentDescription = "Удалить папку", tint = palette.statusDnd, modifier = Modifier.size(17.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingSwitchRow(title: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    val palette = LocalJimmColors.current
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            title,
            color = palette.textPrimary,
            fontSize = 13.5.sp,
            modifier = Modifier.weight(1f).padding(end = 10.dp),
        )
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
