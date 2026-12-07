package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CropSquare
import androidx.compose.material.icons.rounded.DragIndicator
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.OpenInFull
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.BotConditionStatus
import com.example.data.BotRunStatus
import com.example.data.BotWorkerState
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.MdrkEmerald
import com.example.ui.theme.MdrkMagentaHeart
import com.example.ui.theme.MdrkViolet
import com.example.ui.theme.SpaceGroteskFontFamily
import java.util.Locale

private val HudSurfaceBg = Color(0xBAFFFFFF)
private val HudBorder = Color(0xFFD9D0F5)
private val HudTitleInk = Color(0xFF1E1B4B)
private val HudMutedInk = Color(0xFF5B5576)
private val HudInsetBg = Color(0xB8F6F4FC)
private val HudInsetBorder = Color(0xFFE3DCF7)

@Composable
fun MdrkBotFloatingHud(
    worker: BotWorkerState,
    containerWidthPx: Int,
    containerHeightPx: Int,
    compactMode: Boolean,
    isTopPane: Boolean = true,
    onToggleMinimize: () -> Unit,
    onCycleDelay: () -> Unit,
    onScrollToTask: () -> Unit,
    onOpenConfig: () -> Unit,
    onStop: () -> Unit,
    onPlayOrPause: () -> Unit,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    val initialTopPx = with(density) {
        (if (isTopPane) (if (compactMode) 100.dp else 104.dp) else 34.dp).toPx()
    }
    val sideMarginPx = with(density) { 10.dp.toPx() }
    val bottomSafePx = with(density) { 46.dp.toPx() }

    var offsetX by remember(worker.slotIndex) { mutableFloatStateOf(sideMarginPx) }
    var offsetY by remember(worker.slotIndex) { mutableFloatStateOf(initialTopPx) }
    var hudWidthPx by remember { mutableFloatStateOf(0f) }
    var hudHeightPx by remember { mutableFloatStateOf(0f) }

    val latestContainerWidth by rememberUpdatedState(containerWidthPx)
    val latestContainerHeight by rememberUpdatedState(containerHeightPx)
    val latestHudWidth by rememberUpdatedState(hudWidthPx)
    val latestHudHeight by rememberUpdatedState(hudHeightPx)

    LaunchedEffect(containerWidthPx, containerHeightPx, hudWidthPx, hudHeightPx) {
        if (containerWidthPx > 0 && hudWidthPx > 0f) {
            val maxX = (containerWidthPx - hudWidthPx).coerceAtLeast(0f)
            offsetX = offsetX.coerceIn(0f, maxX)
        }
        if (containerHeightPx > 0 && hudHeightPx > 0f) {
            val maxY = (containerHeightPx - hudHeightPx - if (isTopPane && !compactMode) bottomSafePx else 0f)
                .coerceAtLeast(0f)
            offsetY = offsetY.coerceIn(0f, maxY)
        }
    }

    val badgeBg by animateColorAsState(
        targetValue = when {
            worker.conditionStatus == BotConditionStatus.CAPTCHA_DETECTED ||
                worker.conditionStatus == BotConditionStatus.WAITING_LOGIN -> Color(0xFFFEE2E2)
            worker.status == BotRunStatus.ACTIVE -> Color(0xFFE0E7FF)
            worker.status == BotRunStatus.PAUSED -> Color(0xFFFEF3C7)
            else -> Color(0xFFF1F5F9)
        },
        label = "hudBadgeBg"
    )
    val badgeText by animateColorAsState(
        targetValue = when {
            worker.conditionStatus == BotConditionStatus.CAPTCHA_DETECTED ||
                worker.conditionStatus == BotConditionStatus.WAITING_LOGIN -> Color(0xFFB91C1C)
            worker.status == BotRunStatus.ACTIVE -> Color(0xFF3730A3)
            worker.status == BotRunStatus.PAUSED -> Color(0xFFB45309)
            else -> Color(0xFF475569)
        },
        label = "hudBadgeText"
    )
    val statusLabel = when (worker.status) {
        BotRunStatus.ACTIVE -> "ACTIF"
        BotRunStatus.PAUSED -> "PAUSE"
        BotRunStatus.STOPPED -> "PRÊT"
    }

    val rawProgress = if (worker.status == BotRunStatus.ACTIVE && worker.totalCountdownSeconds > 0.05f && worker.countdownSeconds > 0f) {
        (1f - (worker.countdownSeconds / worker.totalCountdownSeconds)).coerceIn(0f, 1f)
    } else {
        0f
    }
    val smoothProgress by animateFloatAsState(
        targetValue = rawProgress,
        animationSpec = tween(durationMillis = 120),
        label = "hudCountdownProgress"
    )

    Box(
        modifier = modifier
            .graphicsLayer {
                val maxX = if (containerWidthPx > 0 && hudWidthPx > 0f) {
                    (containerWidthPx - hudWidthPx).coerceAtLeast(0f)
                } else Float.MAX_VALUE
                val maxY = if (containerHeightPx > 0 && hudHeightPx > 0f) {
                    (containerHeightPx - hudHeightPx).coerceAtLeast(0f)
                } else Float.MAX_VALUE
                translationX = offsetX.coerceIn(0f, maxX)
                translationY = offsetY.coerceIn(0f, maxY)
            }
            .onSizeChanged {
                hudWidthPx = it.width.toFloat()
                hudHeightPx = it.height.toFloat()
            }
            .pointerInput(worker.slotIndex) {
                detectDragGestures { change, dragAmount ->
                    change.consume()
                    val maxX = if (latestContainerWidth > 0 && latestHudWidth > 0f) {
                        (latestContainerWidth - latestHudWidth).coerceAtLeast(0f)
                    } else Float.MAX_VALUE
                    val maxY = if (latestContainerHeight > 0 && latestHudHeight > 0f) {
                        (latestContainerHeight - latestHudHeight).coerceAtLeast(0f)
                    } else Float.MAX_VALUE
                    offsetX = (offsetX + dragAmount.x).coerceIn(0f, maxX)
                    offsetY = (offsetY + dragAmount.y).coerceIn(0f, maxY)
                }
            }
    ) {
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = HudSurfaceBg,
            border = BorderStroke(1.2.dp, HudBorder),
            shadowElevation = 6.dp,
            modifier = Modifier
                .widthIn(max = if (worker.isWidgetMinimized) 224.dp else 296.dp)
                .animateContentSize(animationSpec = spring(stiffness = Spring.StiffnessMedium))
                .testTag("mdrk_hud_card_${worker.slotIndex}")
        ) {
            if (worker.isWidgetMinimized) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    modifier = Modifier
                        .padding(horizontal = 7.dp, vertical = 4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DragIndicator,
                        contentDescription = "Déplacer F20 BOT",
                        tint = HudMutedInk.copy(alpha = 0.7f),
                        modifier = Modifier.size(14.dp)
                    )
                    Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = "F20 BOT",
                        tint = MdrkViolet,
                        modifier = Modifier.size(15.dp)
                    )
                Text(
                    text = "F20 BOT",
                    fontFamily = SpaceGroteskFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.sp,
                    color = HudTitleInk
                )
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(badgeBg)
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = statusLabel,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = badgeText
                    )
                }
                if (worker.followCount > 0 || worker.verifiedCount > 0) {
                    Text(
                        text = "F:${worker.followCount} ✓${worker.verifiedCount}",
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = MdrkEmerald
                    )
                }
                if (worker.status == BotRunStatus.ACTIVE && worker.countdownSeconds > 0f) {
                    Text(
                        text = String.format(Locale.US, "%.1fs", worker.countdownSeconds),
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = MdrkViolet
                    )
                }
                Box(
                    modifier = Modifier
                        .size(30.dp)
                        .clip(CircleShape)
                        .background(Color(0xFFF3F0FA))
                        .clickable(onClick = onPlayOrPause)
                        .testTag("bot_mini_toggle_${worker.slotIndex}"),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (worker.status == BotRunStatus.ACTIVE) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = if (worker.status == BotRunStatus.ACTIVE) "Pause" else "Démarrer",
                        tint = HudTitleInk,
                        modifier = Modifier.size(16.dp)
                    )
                }
                Box(
                    modifier = Modifier
                        .size(30.dp)
                        .clip(CircleShape)
                        .clickable(onClick = onToggleMinimize)
                        .testTag("bot_expand_${worker.slotIndex}"),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.OpenInFull,
                        contentDescription = "Agrandir F20 BOT",
                        tint = HudMutedInk,
                        modifier = Modifier.size(15.dp)
                    )
                }
            }
        } else {
            Column(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = if (compactMode) 7.dp else 9.dp),
                verticalArrangement = Arrangement.spacedBy(if (compactMode) 5.dp else 7.dp)
            ) {
                // Header: ✦ MDRK BOT [ACTIF] [IG • Suivre] ... [□]
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DragIndicator,
                            contentDescription = "Déplacer F20 BOT",
                            tint = HudMutedInk.copy(alpha = 0.7f),
                            modifier = Modifier.size(14.dp)
                        )
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = "F20 BOT",
                            tint = MdrkViolet,
                            modifier = Modifier.size(15.dp)
                        )
                        Text(
                            text = "F20 BOT",
                            fontFamily = SpaceGroteskFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp,
                            color = HudTitleInk
                        )
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(badgeBg)
                                .padding(horizontal = 6.dp, vertical = 1.dp)
                        ) {
                            Text(
                                text = statusLabel,
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold,
                                color = badgeText
                            )
                        }
                        val conditionChipText = when (worker.conditionStatus) {
                            BotConditionStatus.CAPTCHA_DETECTED,
                            BotConditionStatus.WAITING_LOGIN,
                            BotConditionStatus.NO_TASKS_AVAILABLE,
                            BotConditionStatus.TARGET_BROKEN -> worker.conditionStatus.label
                            else -> {
                                val net = worker.currentTaskNetwork
                                if (net != null) "$net • ${worker.currentTaskType.shortLabel}"
                                else worker.currentTaskType.shortLabel
                            }
                        }
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(Color(0xFFF3EEFF))
                                .padding(horizontal = 5.dp, vertical = 1.dp)
                        ) {
                            Text(
                                text = conditionChipText,
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 9.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = Color(0xFF5B21B6),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (compactMode) {
                            Text(
                                text = "C${worker.slotIndex + 1}",
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 9.sp,
                                color = HudMutedInk
                            )
                        }
                    }

                    Box(
                        modifier = Modifier
                            .size(26.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .clickable(onClick = onToggleMinimize)
                            .testTag("bot_minimize_${worker.slotIndex}"),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CropSquare,
                            contentDescription = "Réduire",
                            tint = HudMutedInk,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                }

                // Telemetry row: ♥ 131  ♡ 202  +$0.0058  ✦ $0.28   [Sparkline]  [Lien 1s]
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Favorite,
                            contentDescription = "Tâches faites",
                            tint = MdrkMagentaHeart,
                            modifier = Modifier.size(12.dp)
                        )
                        Text(
                            text = "${worker.followCount}",
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 11.sp,
                            color = HudTitleInk
                        )
                        Icon(
                            imageVector = Icons.Rounded.CheckCircle,
                            contentDescription = "Tâches validées",
                            tint = MdrkEmerald,
                            modifier = Modifier.size(12.dp)
                        )
                        Text(
                            text = "${worker.verifiedCount}",
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 11.sp,
                            color = MdrkEmerald
                        )
                        Text(
                            text = String.format(Locale.US, "+$%.4f", worker.sessionEarningsUsd),
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = FontWeight.Medium,
                            fontSize = 10.sp,
                            color = Color(0xFF059669),
                            maxLines = 1
                        )
                        Text(
                            text = String.format(Locale.US, "✦$%.2f", worker.detectedBalanceUsd),
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 10.sp,
                            color = HudTitleInk,
                            maxLines = 1
                        )
                    }

                    BotSparklineCanvas(
                        points = worker.waveformPoints,
                        isActive = worker.status == BotRunStatus.ACTIVE,
                        modifier = Modifier
                            .width(56.dp)
                            .height(24.dp)
                    )

                    Surface(
                        shape = RoundedCornerShape(7.dp),
                        color = Color(0xFFF3EEFF),
                        border = BorderStroke(1.dp, Color(0xFFD6C7FA)),
                        modifier = Modifier
                            .clickable(onClick = onCycleDelay)
                            .testTag("bot_delay_chip_${worker.slotIndex}")
                    ) {
                        Text(
                            text = "Lien ${worker.linkDelaySeconds}s",
                            fontFamily = SpaceGroteskFontFamily,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 10.sp,
                            color = Color(0xFF4C1D95),
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp)
                        )
                    }
                }

                // Live countdown / status ticker box with smooth progress bar
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(HudInsetBg)
                        .border(1.dp, HudInsetBorder, RoundedCornerShape(8.dp))
                ) {
                    Text(
                        text = worker.statusMessage,
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        color = HudTitleInk,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
                    )
                    if (smoothProgress > 0.005f) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(2.5.dp)
                                .background(Color(0xFFE7DDFB))
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxHeight()
                                    .fillMaxWidth(smoothProgress)
                                    .background(MdrkViolet)
                            )
                        }
                    }
                }

                // Bottom 4-button action row: [↓] [✎] [■ STOP] [PAUSE / START]
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    HudSmallIconButton(
                        icon = Icons.Rounded.ArrowDownward,
                        contentDescription = "Aller à la tâche",
                        onClick = onScrollToTask,
                        modifier = Modifier
                            .weight(0.9f)
                            .testTag("bot_scroll_${worker.slotIndex}")
                    )
                    HudSmallIconButton(
                        icon = Icons.Rounded.Edit,
                        contentDescription = "Configurer macro",
                        onClick = onOpenConfig,
                        modifier = Modifier
                            .weight(0.9f)
                            .testTag("bot_edit_${worker.slotIndex}")
                    )
                    OutlinedButton(
                        onClick = onStop,
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.dp, Color(0xFFD8CCFA)),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = Color(0xFFF6F2FF),
                            contentColor = Color(0xFF5B21B6)
                        ),
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                        modifier = Modifier
                            .weight(1.45f)
                            .height(30.dp)
                            .testTag("bot_stop_${worker.slotIndex}")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Stop,
                            contentDescription = null,
                            modifier = Modifier.size(13.dp)
                        )
                        Spacer(Modifier.width(3.dp))
                        Text(
                            text = "STOP",
                            fontFamily = SpaceGroteskFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 10.sp
                        )
                    }
                    OutlinedButton(
                        onClick = onPlayOrPause,
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(
                            1.dp,
                            if (worker.status == BotRunStatus.ACTIVE) Color(0xFFD6D3E5) else MdrkViolet
                        ),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = if (worker.status == BotRunStatus.ACTIVE) Color.White else MdrkViolet,
                            contentColor = if (worker.status == BotRunStatus.ACTIVE) HudTitleInk else Color.White
                        ),
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                        modifier = Modifier
                            .weight(1.45f)
                            .height(30.dp)
                            .testTag("bot_toggle_${worker.slotIndex}")
                    ) {
                        if (worker.status != BotRunStatus.ACTIVE) {
                            Icon(
                                imageVector = Icons.Rounded.PlayArrow,
                                contentDescription = null,
                                modifier = Modifier.size(13.dp)
                            )
                            Spacer(Modifier.width(2.dp))
                        }
                        Text(
                            text = when (worker.status) {
                                BotRunStatus.ACTIVE -> "PAUSE"
                                BotRunStatus.PAUSED -> "REPRENDRE"
                                BotRunStatus.STOPPED -> "START"
                            },
                            fontFamily = SpaceGroteskFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 10.sp,
                            maxLines = 1
                        )
                    }
                }
            }
        }
        }
    }
}

@Composable
private fun HudSmallIconButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = Color(0xFFF8F7FC),
        border = BorderStroke(1.dp, HudInsetBorder),
        modifier = modifier
            .height(30.dp)
            .clickable(onClick = onClick)
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = HudMutedInk,
                modifier = Modifier.size(15.dp)
            )
        }
    }
}

@Composable
fun BotSparklineCanvas(
    points: List<Float>,
    isActive: Boolean,
    modifier: Modifier = Modifier
) {
    val lineColor = if (isActive) MdrkViolet else Color(0xFF9CA3AF)
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(6.dp))
            .background(Color(0xFFFBF9FF))
            .border(1.dp, Color(0xFFE7DDFB), RoundedCornerShape(6.dp))
            .padding(horizontal = 3.dp, vertical = 3.dp)
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            if (points.size < 2) return@Canvas
            val w = size.width
            val h = size.height
            val stepX = w / (points.size - 1).coerceAtLeast(1)

            val coords = points.mapIndexed { idx, value ->
                Offset(
                    x = idx * stepX,
                    y = h - (value.coerceIn(0.05f, 1f) * (h * 0.86f)) - h * 0.07f
                )
            }

            val linePath = Path().apply {
                moveTo(coords.first().x, coords.first().y)
                for (i in 1 until coords.size) {
                    val prev = coords[i - 1]
                    val curr = coords[i]
                    val midX = (prev.x + curr.x) * 0.5f
                    cubicTo(midX, prev.y, midX, curr.y, curr.x, curr.y)
                }
            }

            val fillPath = Path().apply {
                addPath(linePath)
                lineTo(coords.last().x, h)
                lineTo(coords.first().x, h)
                close()
            }

            drawPath(
                path = fillPath,
                brush = Brush.verticalGradient(
                    colors = listOf(lineColor.copy(alpha = 0.25f), Color.Transparent)
                )
            )
            drawPath(
                path = linePath,
                color = lineColor,
                style = Stroke(width = 1.6.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
            )
            drawLine(
                color = lineColor.copy(alpha = 0.16f),
                start = Offset(0f, h * 0.5f),
                end = Offset(w, h * 0.5f),
                strokeWidth = 0.8.dp.toPx()
            )
        }
    }
}
