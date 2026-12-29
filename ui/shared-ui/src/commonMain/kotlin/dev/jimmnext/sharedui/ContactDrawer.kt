package dev.jimmnext.sharedui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.jimmnext.designsystem.JimmAvatar
import dev.jimmnext.designsystem.JimmIcons
import dev.jimmnext.designsystem.JimmMotion
import dev.jimmnext.designsystem.LocalJimmColors
import dev.jimmnext.designsystem.LocalJimmMetrics
import dev.jimmnext.designsystem.jimboBouncyClickable

@Composable
fun ContactInfoDrawer(
    contact: ContactUi,
    folders: List<FolderUi>,
    messages: List<MessageUi>,
    isCompact: Boolean,
    onSelectRoute: (Int) -> Unit,
    onToggleMute: () -> Unit,
    onTogglePin: () -> Unit,
    onToggleArchive: () -> Unit = {},
    onMoveToFolder: (String) -> Unit,
    onBan: () -> Unit,
    onDelete: () -> Unit,
    onClose: () -> Unit,
) {
    val palette = LocalJimmColors.current
    val metrics = LocalJimmMetrics.current
    val tagged = remember(messages) { messages.filter { it.tags.isNotEmpty() || it.revisionNote != null } }
    var dragOffsetPx by remember(contact.id) { mutableFloatStateOf(0f) }
    val animatedOffset by animateFloatAsState(
        targetValue = dragOffsetPx,
        animationSpec = JimmMotion.snappySpring(metrics.reducedMotion),
        label = "drawerSwipeOffset",
    )

    JimmBackHandler(enabled = true, onBack = onClose)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = if (isCompact) 0.58f else 0.32f))
            .clickable(onClick = onClose),
        contentAlignment = Alignment.CenterEnd,
    ) {
        Column(
            modifier = Modifier
                .then(if (isCompact) Modifier.fillMaxWidth(0.90f) else Modifier.width(360.dp))
                .fillMaxHeight()
                .graphicsLayer { translationX = animatedOffset.coerceAtLeast(0f) }
                .pointerInput(contact.id) {
                    detectHorizontalDragGestures(
                        onHorizontalDrag = { _, dragAmount -> dragOffsetPx = (dragOffsetPx + dragAmount).coerceAtLeast(0f) },
                        onDragEnd = { if (dragOffsetPx > 95f) onClose() else dragOffsetPx = 0f },
                        onDragCancel = { dragOffsetPx = 0f },
                    )
                }
                .background(palette.background)
                .border(1.dp, palette.border)
                .clickable(enabled = false) {}
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Карточка контакта", color = palette.textPrimary, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                Box(
                    modifier = Modifier.size(34.dp).clip(CircleShape).background(palette.surface).clickable(onClick = onClose),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(JimmIcons.Close, contentDescription = "Закрыть", tint = palette.textPrimary, modifier = Modifier.size(16.dp))
                }
            }

            Column(modifier = Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                JimmAvatar(contact.displayName, avatarGradientFor(contact.id), statusColorFor(contact.statusCode, palette), size = 64.dp)
                Text(contact.displayName, color = palette.textPrimary, fontSize = 17.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("${contact.xStatus.ifBlank { statusLabelFor(contact.statusCode) }} · ${contact.peerId.rawAddress}", color = palette.textSecondary, fontSize = 12.sp)
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                DrawerActionTile(JimmIcons.Mute, if (contact.isMuted) "Звук" else "Мьют", contact.isMuted, palette.accent, Modifier.weight(1f), onToggleMute)
                DrawerActionTile(JimmIcons.Pin, if (contact.isPinned) "Откр." else "Закр.", contact.isPinned, palette.accent, Modifier.weight(1f), onTogglePin)
                DrawerActionTile(JimmIcons.Archive, if (contact.isArchived) "Из арх." else "Архив", contact.isArchived, palette.protoXmpp, Modifier.weight(1f), onToggleArchive)
                DrawerActionTile(JimmIcons.Ban, "Бан", false, palette.statusAway, Modifier.weight(1f), onBan)
                DrawerActionTile(JimmIcons.Trash, "Удал.", false, palette.statusDnd, Modifier.weight(1f), onDelete)
            }

            val assignableFolders = folders.filter { it.id != "all" }
            if (assignableFolders.isNotEmpty()) {
                Text("Папка (группа)", color = palette.textSecondary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(assignableFolders, key = { it.id }) { folder ->
                        val on = contact.groupId == folder.id
                        Text(
                            folder.title,
                            color = if (on) palette.accent else palette.textPrimary,
                            fontSize = 12.sp,
                            fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (on) palette.accentSoft else palette.surface)
                                .border(1.dp, if (on) palette.accent else palette.border, RoundedCornerShape(10.dp))
                                .clickable { onMoveToFolder(folder.id) }
                                .padding(horizontal = 12.dp, vertical = 7.dp),
                        )
                    }
                }
            }

            Text("Маршруты Мета-контакта", color = palette.textSecondary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            contact.routes.forEachIndexed { index, route ->
                val selected = index == contact.activeRouteIndex
                val pColor = protocolColor(route.protocolId, palette)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (selected) palette.accentSoft else palette.surface)
                        .border(1.dp, if (selected) palette.accent else palette.border, RoundedCornerShape(12.dp))
                        .clickable { onSelectRoute(index) }
                        .padding(horizontal = 12.dp, vertical = 9.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("#${index + 1} ${protocolLabel(route.protocolId)}${if (selected) " · Активен" else ""}", color = pColor, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
                        Text(route.rawAddress, color = palette.textSecondary, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                    }
                    Text(if (selected) "●" else "○", color = pColor, fontSize = 12.sp)
                }
            }

            Text("Capabilities / Клиент", color = palette.textSecondary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            Text(
                contact.capabilitiesSummary ?: contact.clientLabel,
                color = palette.textPrimary,
                fontSize = 11.sp,
                fontFamily = FontFamily.Monospace,
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(palette.surface).border(1.dp, palette.border, RoundedCornerShape(12.dp)).padding(10.dp),
            )

            Text("Закладки (${tagged.size})", color = palette.textSecondary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            if (tagged.isEmpty()) {
                Text("Долгое нажатие по сообщению → закрепить тег.", color = palette.textSecondary, fontSize = 11.5.sp)
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    tagged.forEach { m ->
                        Text(
                            m.text,
                            color = palette.textPrimary,
                            fontSize = 12.sp,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(palette.surface).padding(9.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DrawerActionTile(
    icon: ImageVector,
    label: String,
    active: Boolean,
    tint: Color,
    modifier: Modifier,
    onClick: () -> Unit,
) {
    val palette = LocalJimmColors.current
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(if (active) palette.accentSoft else palette.surface)
            .border(1.dp, if (active) palette.accent else palette.border, RoundedCornerShape(12.dp))
            .jimboBouncyClickable(pressedScale = 0.90f, onClick = onClick)
            .padding(vertical = 9.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Icon(icon, contentDescription = null, tint = if (active) palette.accent else tint, modifier = Modifier.size(17.dp))
        Text(label, color = if (active) palette.accent else palette.textPrimary, fontSize = 11.sp, fontWeight = FontWeight.Medium, maxLines = 1, softWrap = false)
    }
}
