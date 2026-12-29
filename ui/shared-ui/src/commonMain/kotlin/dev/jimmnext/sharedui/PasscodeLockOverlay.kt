package dev.jimmnext.sharedui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.jimmnext.designsystem.JimmIcons
import dev.jimmnext.designsystem.JimboMascot1A
import dev.jimmnext.designsystem.JimboMood
import dev.jimmnext.designsystem.LocalJimmColors
import dev.jimmnext.designsystem.LocalJimmMetrics
import kotlinx.coroutines.launch

/**
 * Полноэкранная блокировка интерфейса код-паролем (как в Telegram).
 * Сокет остаётся подключённым, уведомления продолжают приходить (текст скрывается при `hideNotificationText`).
 */
@Composable
internal fun PasscodeLockOverlay(
    hideNotificationText: Boolean,
    onUnlock: (String) -> Boolean,
    onForgotAndLogout: () -> Unit,
) {
    val palette = LocalJimmColors.current
    val reduced = LocalJimmMetrics.current.reducedMotion
    val scope = rememberCoroutineScope()
    var pin by remember { mutableStateOf("") }
    var showPin by remember { mutableStateOf(false) }
    var errorText by remember { mutableStateOf<String?>(null) }
    val shakeX = remember { Animatable(0f) }
    val focusRequester = remember { FocusRequester() }

    // Перехватываем «Назад», чтобы нельзя было обойти экран блокировки
    JimmBackHandler(enabled = true) {}

    LaunchedEffect(Unit) {
        runCatching { focusRequester.requestFocus() }
    }

    fun tryUnlock() {
        if (pin.isEmpty()) return
        if (onUnlock(pin)) {
            pin = ""
            errorText = null
        } else {
            errorText = "Неверный код-пароль"
            pin = ""
            if (!reduced) {
                scope.launch {
                    shakeX.snapTo(22f)
                    shakeX.animateTo(0f, spring(stiffness = 950f, dampingRatio = 0.24f))
                }
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.background)
            .clickable(enabled = false) {}
            .padding(24.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 360.dp)
                .fillMaxWidth()
                .graphicsLayer { translationX = shakeX.value }
                .clip(RoundedCornerShape(24.dp))
                .background(palette.surface)
                .border(1.dp, palette.border, RoundedCornerShape(24.dp))
                .padding(22.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            val lockMood = when {
                errorText != null -> JimboMood.DIZZY
                pin.isNotEmpty() && showPin -> JimboMood.SQUINT
                pin.isNotEmpty() -> JimboMood.COVER_EYES
                else -> JimboMood.SLEEP
            }
            val lockLook = if (pin.isNotEmpty() && showPin) {
                Offset(((pin.length.coerceAtMost(12) / 12f) - 0.5f) * 1.0f, 0.55f)
            } else Offset.Zero
            JimboMascot1A(size = 82.dp, mood = lockMood, lookTarget = lockLook)
            Text("Jimbo заблокирован", color = palette.textPrimary, fontSize = 19.sp, fontWeight = FontWeight.ExtraBold)
            Text(
                if (hideNotificationText) "Введите код-пароль. Уведомления приходят без текста." else "Введите локальный код-пароль для доступа к чатам.",
                color = palette.textSecondary,
                fontSize = 12.sp,
            )
            OutlinedTextField(
                value = pin,
                onValueChange = { pin = it; errorText = null },
                label = { Text("Код-пароль") },
                singleLine = true,
                visualTransformation = if (showPin) VisualTransformation.None else PasswordVisualTransformation(),
                trailingIcon = {
                    Box(
                        modifier = Modifier.size(34.dp).clip(CircleShape).clickable { showPin = !showPin },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(JimmIcons.Eye, contentDescription = "Показать", tint = if (showPin) palette.accent else palette.textSecondary, modifier = Modifier.size(18.dp))
                    }
                },
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(focusRequester)
                    .onPreviewKeyEvent { ev ->
                        if (ev.type == KeyEventType.KeyDown && (ev.key == Key.Enter || ev.key == Key.NumPadEnter)) {
                            tryUnlock()
                            true
                        } else false
                    },
            )
            errorText?.let { err ->
                Text(err, color = palette.statusDnd, fontSize = 12.sp, fontWeight = FontWeight.Medium)
            }
            Button(
                onClick = ::tryUnlock,
                enabled = pin.isNotEmpty(),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = Color(0xFF04210F)),
                modifier = Modifier.fillMaxWidth().height(46.dp),
            ) {
                Text("Разблокировать", fontWeight = FontWeight.Bold, fontSize = 14.sp)
            }
            Text(
                "Забыли код-пароль? Сбросить и выйти",
                color = palette.textSecondary,
                fontSize = 12.sp,
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(onClick = onForgotAndLogout)
                    .padding(horizontal = 8.dp, vertical = 4.dp),
            )
        }
    }
}
