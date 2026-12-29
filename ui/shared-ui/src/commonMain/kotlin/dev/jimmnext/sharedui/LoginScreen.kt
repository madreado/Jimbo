package dev.jimmnext.sharedui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.graphicsLayer
import kotlinx.coroutines.launch
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.jimmnext.designsystem.JimmIcons
import dev.jimmnext.designsystem.JimmMotion
import dev.jimmnext.designsystem.JimboMascot1A
import dev.jimmnext.designsystem.JimboMood
import dev.jimmnext.designsystem.LocalJimmColors
import dev.jimmnext.designsystem.LocalJimmMetrics
import dev.jimmnext.designsystem.jimboBouncyClickable
import dev.jimmnext.domain.ProtocolId

@Composable
fun LoginScreen(
    state: MessengerUiState,
    onLogin: (LoginConnectionRequest) -> Unit,
    onDemoLogin: (String) -> Unit,
) {
    val palette = LocalJimmColors.current
    val reduced = LocalJimmMetrics.current.reducedMotion
    val scope = rememberCoroutineScope()
    var proto by remember { mutableStateOf(ProtocolId.OSCAR) }
    var uin by remember { mutableStateOf(state.selfUin) }
    var password by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }
    var host by remember { mutableStateOf("icq.jimm.online") }
    var portText by remember { mutableStateOf("5193") }
    var useTls by remember { mutableStateOf(true) }
    var useRoasted by remember { mutableStateOf(false) }
    var showAdvanced by remember { mutableStateOf(false) }
    val passwordFocus = remember { FocusRequester() }
    var uinFocused by remember { mutableStateOf(false) }
    var passFocused by remember { mutableStateOf(false) }
    val cardScale = remember { Animatable(if (reduced) 1f else 0.90f) }
    val cardOffsetY = remember { Animatable(if (reduced) 0f else 36f) }
    val errorShakeX = remember { Animatable(0f) }
    val uinScale by animateFloatAsState(
        targetValue = if (uinFocused) 1.028f else 1f,
        animationSpec = JimmMotion.bouncyPress(reduced),
        label = "uinFocusPop",
    )
    val passScale by animateFloatAsState(
        targetValue = if (passFocused) 1.028f else 1f,
        animationSpec = JimmMotion.bouncyPress(reduced),
        label = "passFocusPop",
    )

    LaunchedEffect(reduced) {
        if (!reduced) {
            launch { cardScale.animateTo(1f, JimmMotion.bouncyPop(false)) }
            launch { cardOffsetY.animateTo(0f, JimmMotion.bouncyPop(false)) }
        }
    }
    LaunchedEffect(state.connectionError) {
        if (!state.connectionError.isNullOrBlank() && !reduced) {
            errorShakeX.snapTo(18f)
            errorShakeX.animateTo(0f, spring(stiffness = 900f, dampingRatio = 0.25f))
        }
    }

    val needsPassword = proto != ProtocolId.MESH
    val needsHost = proto == ProtocolId.MATRIX
    val canSubmit = !state.isConnecting && uin.isNotBlank() && (!needsPassword || password.isNotBlank()) && (!needsHost || host.isNotBlank())

    fun submitLogin() {
        if (!canSubmit) return
        val defaultPort = when (proto) {
            ProtocolId.OSCAR -> if (useTls) 5193 else 5190
            ProtocolId.XMPP -> 5222
            ProtocolId.MATRIX -> if (useTls) 443 else 8008
            ProtocolId.MESH -> 49520
            else -> 443
        }
        val port = portText.toIntOrNull() ?: defaultPort
        onLogin(
            LoginConnectionRequest(
                uin = uin.trim(),
                password = password,
                host = host.trim().ifBlank { if (proto == ProtocolId.MESH) "lan-mesh" else host.trim() },
                port = port,
                useTls = if (proto == ProtocolId.MESH) false else useTls,
                useRoastedAuth = useRoasted,
                protocolId = proto,
            )
        )
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.background)
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 420.dp)
                .fillMaxWidth()
                .graphicsLayer {
                    scaleX = cardScale.value
                    scaleY = cardScale.value
                    translationY = cardOffsetY.value
                    translationX = errorShakeX.value
                }
                .clip(RoundedCornerShape(26.dp))
                .background(palette.surface)
                .border(1.dp, palette.border, RoundedCornerShape(26.dp))
                .padding(22.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                val loginMood = when {
                    !state.connectionError.isNullOrBlank() -> JimboMood.DIZZY
                    state.isConnecting -> JimboMood.PARTY
                    passFocused && showPassword -> JimboMood.SQUINT
                    passFocused -> JimboMood.COVER_EYES
                    uinFocused && uin.isNotBlank() -> JimboMood.HAPPY
                    uinFocused -> JimboMood.THINK
                    else -> JimboMood.WAVE
                }
                val lookX = when {
                    uinFocused -> ((uin.length.coerceAtMost(14) / 14f) - 0.5f) * 1.1f
                    passFocused && showPassword -> ((password.length.coerceAtMost(14) / 14f) - 0.5f) * 0.9f
                    else -> 0f
                }
                val lookY = if (uinFocused || passFocused) 0.55f else 0f
                JimboMascot1A(
                    size = 94.dp,
                    mood = loginMood,
                    lookTarget = Offset(lookX, lookY),
                )
                Text("Jimbo", color = palette.textPrimary, fontSize = 24.sp, fontWeight = FontWeight.ExtraBold)
                Text("Тёплый чат. Скорость 2026. TLS из коробки.", color = palette.textSecondary, fontSize = 12.5.sp)
            }

            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                listOf(
                    ProtocolId.OSCAR to "ICQ",
                    ProtocolId.XMPP to "XMPP",
                    ProtocolId.MATRIX to "Matrix",
                    ProtocolId.MESH to "Mesh",
                ).forEach { (id, label) ->
                    val on = proto == id
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(11.dp))
                            .background(if (on) palette.accentSoft else palette.background)
                            .border(1.dp, if (on) palette.accent else palette.border, RoundedCornerShape(11.dp))
                            .jimboBouncyClickable(pressedScale = 0.90f) {
                                proto = id
                                if (!reduced) {
                                    scope.launch {
                                        cardScale.snapTo(0.985f)
                                        cardScale.animateTo(1f, JimmMotion.bouncyPop(false))
                                    }
                                }
                                when (id) {
                                    ProtocolId.OSCAR -> { host = "icq.jimm.online"; portText = "5193"; useTls = true; showAdvanced = false }
                                    ProtocolId.XMPP -> { host = "jabber.org"; portText = "5222"; useTls = true; showAdvanced = true }
                                    ProtocolId.MATRIX -> { host = ""; portText = "443"; useTls = true; showAdvanced = true }
                                    else -> { host = ""; portText = "49520"; useTls = false; showAdvanced = false }
                                }
                            }
                            .padding(vertical = 8.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(label, color = if (on) palette.accent else palette.textSecondary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                    }
                }
            }

            OutlinedTextField(
                value = uin,
                onValueChange = { uin = it },
                label = {
                    Text(
                        when (proto) {
                            ProtocolId.OSCAR -> "UIN / Screen Name"
                            ProtocolId.XMPP -> "JID (user@domain)"
                            ProtocolId.MATRIX -> "Логин (@user:server)"
                            else -> "Ник в локальной сети (LAN)"
                        }
                    )
                },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .graphicsLayer {
                        scaleX = uinScale
                        scaleY = uinScale
                    }
                    .onFocusChanged { uinFocused = it.isFocused }
                    .onPreviewKeyEvent { ev ->
                    if (ev.type == KeyEventType.KeyDown && (ev.key == Key.Enter || ev.key == Key.NumPadEnter)) {
                        if (needsPassword && password.isBlank()) passwordFocus.requestFocus() else submitLogin()
                        true
                    } else false
                },
            )

            if (needsPassword) {
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    label = { Text("Пароль") },
                    singleLine = true,
                    visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        Box(
                            modifier = Modifier.size(36.dp).clip(CircleShape).clickable { showPassword = !showPassword },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(JimmIcons.Eye, contentDescription = "Показать пароль", tint = if (showPassword) palette.accent else palette.textSecondary, modifier = Modifier.size(18.dp))
                        }
                    },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .graphicsLayer {
                            scaleX = passScale
                            scaleY = passScale
                        }
                        .onFocusChanged { passFocused = it.isFocused }
                        .focusRequester(passwordFocus)
                        .onPreviewKeyEvent { ev ->
                            if (ev.type == KeyEventType.KeyDown && (ev.key == Key.Enter || ev.key == Key.NumPadEnter)) {
                                submitLogin()
                                true
                            } else false
                        },
                )
            } else {
                Text(
                    "Локальная сеть Wi-Fi/LAN без сервера и интернета (UDP 49519 / TCP 49520, без E2EE).",
                    color = palette.statusAway,
                    fontSize = 11.5.sp,
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(13.dp))
                    .background(palette.background)
                    .border(0.7.dp, palette.border, RoundedCornerShape(13.dp))
                    .jimboBouncyClickable(pressedScale = 0.96f) { showAdvanced = !showAdvanced }
                    .padding(horizontal = 12.dp, vertical = 11.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                    modifier = Modifier.weight(1f).padding(end = 8.dp),
                ) {
                    Icon(JimmIcons.Lock, contentDescription = null, tint = if (useTls) palette.accent else palette.statusAway, modifier = Modifier.size(14.dp))
                    Text(
                        text = "${if (useTls) "TLS" else "Plain TCP"} · $host:$portText",
                        color = if (useTls) palette.accent else palette.statusAway,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Text(
                    if (showAdvanced) "Скрыть ▲" else "Сервер ▼",
                    color = palette.textSecondary,
                    fontSize = 11.5.sp,
                    maxLines = 1,
                    softWrap = false,
                )
            }

            AnimatedVisibility(
                visible = showAdvanced,
                enter = expandVertically(JimmMotion.bouncyPop(reduced)) + fadeIn(),
                exit = shrinkVertically(JimmMotion.snappySpring(reduced)) + fadeOut(),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = host,
                            onValueChange = { host = it },
                            label = { Text("Сервер") },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1.7f),
                        )
                        OutlinedTextField(
                            value = portText,
                            onValueChange = { portText = it.filter(Char::isDigit) },
                            label = { Text("Порт") },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f),
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                            Text("Шифрование TLS", color = palette.textPrimary, fontSize = 13.sp)
                            Text(
                                if (useTls) "Рекомендуется (5193)" else "Трафик не шифруется (5190)!",
                                color = if (useTls) palette.textSecondary else palette.statusDnd,
                                fontSize = 11.sp,
                            )
                        }
                        Switch(
                            checked = useTls,
                            onCheckedChange = { enabled ->
                                useTls = enabled
                                if (portText == "5193" && !enabled) portText = "5190"
                                if (portText == "5190" && enabled) portText = "5193"
                            },
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("FLAP Roasted (вместо BUCP MD5)", color = palette.textSecondary, fontSize = 12.sp, modifier = Modifier.weight(1f).padding(end = 8.dp))
                        Switch(checked = useRoasted, onCheckedChange = { useRoasted = it })
                    }
                }
            }

            state.connectionError?.let { err ->
                Text(
                    text = err,
                    color = palette.statusDnd,
                    fontSize = 12.sp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(palette.statusDnd.copy(alpha = 0.12f))
                        .padding(11.dp),
                )
            }

            Button(
                onClick = ::submitLogin,
                enabled = canSubmit,
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = Color(0xFF04210F)),
                modifier = Modifier.fillMaxWidth().height(48.dp),
            ) {
                if (state.isConnecting) {
                    CircularProgressIndicator(modifier = Modifier.size(19.dp), strokeWidth = 2.dp, color = Color(0xFF04210F))
                } else {
                    val btnTitle = when (proto) {
                        ProtocolId.OSCAR -> "Войти в OSCAR"
                        ProtocolId.XMPP -> "Войти в XMPP"
                        ProtocolId.MATRIX -> "Войти в Matrix"
                        else -> "Войти в LAN Mesh"
                    }
                    Text(btnTitle, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                }
            }

            OutlinedButton(
                onClick = { onDemoLogin(uin.trim()) },
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth().height(44.dp),
            ) {
                Text("Открыть интерфейс (Демо-режим)", color = palette.textPrimary, fontSize = 13.sp)
            }

            Spacer(Modifier.height(2.dp))
        }
    }
}
