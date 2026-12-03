package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.Path
import com.example.R
import com.example.model.AppNotification
import com.example.model.CalendarColorConfig
import com.example.model.ConflictSeverity
import com.example.model.ConflictWarning
import com.example.model.DutyStatistics
import com.example.model.ShiftType
import com.example.ui.theme.contrastingForegroundFor
import com.example.ui.theme.parseHexColor

@Composable
fun NurseFlowBrandMark(
    modifier: Modifier = Modifier,
    badgeSize: Dp = 36.dp,
    showWordmark: Boolean = true,
    subtitle: String? = null
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = modifier
    ) {
        Surface(
            color = MaterialTheme.colorScheme.primary,
            shape = MaterialTheme.shapes.medium,
            modifier = Modifier.size(badgeSize)
        ) {
            Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(badgeSize * 0.16f)) {
                Image(
                    painter = painterResource(id = R.drawable.ic_nurseflow_mark),
                    contentDescription = "NurseFlow emblem",
                    modifier = Modifier.size(badgeSize * 0.68f)
                )
            }
        }
        if (showWordmark) {
            Column {
                Text(
                    text = "NurseFlow",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface
                )
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
fun ShiftPillBadge(
    shiftType: ShiftType,
    darkTheme: Boolean = isSystemInDarkTheme(),
    customConfig: CalendarColorConfig? = null,
    compact: Boolean = false,
    modifier: Modifier = Modifier
) {
    val (bg, fg) = shiftType.colors(darkTheme, customConfig)
    Surface(
        color = bg,
        shape = MaterialTheme.shapes.small,
        modifier = modifier
    ) {
        Text(
            text = if (compact) shiftType.shortCode else shiftType.displayLabel,
            color = fg,
            style = if (compact) MaterialTheme.typography.labelSmall else MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(
                horizontal = if (compact) 6.dp else 10.dp,
                vertical = if (compact) 2.dp else 4.dp
            )
        )
    }
}

fun resolveSplitColorsForCodes(
    componentCodes: List<String>,
    primaryShiftType: ShiftType,
    customColorHex: String = "",
    colorConfig: CalendarColorConfig = CalendarColorConfig(),
    darkTheme: Boolean = false
): List<Color> {
    if (customColorHex.isNotBlank()) {
        val fallback = primaryShiftType.colors(darkTheme, colorConfig).first
        val parsed = parseHexColor(customColorHex, fallback)
        return listOf(if (darkTheme) parsed.copy(alpha = 0.85f) else parsed)
    }
    val mapped = componentCodes.mapNotNull { code ->
        when (code.trim().uppercase()) {
            "M" -> ShiftType.MORNING.colors(darkTheme, colorConfig).first
            "E" -> ShiftType.EVENING.colors(darkTheme, colorConfig).first
            "N" -> ShiftType.NIGHT.colors(darkTheme, colorConfig).first
            "FD" -> null // expands to M+E when split, or handled below
            "PH" -> ShiftType.PUBLIC_HOLIDAY.colors(darkTheme, colorConfig).first
            "OFF" -> ShiftType.DAY_OFF.colors(darkTheme, colorConfig).first
            "AL" -> ShiftType.ANNUAL_LEAVE.colors(darkTheme, colorConfig).first
            "CL" -> ShiftType.CASUAL_LEAVE.colors(darkTheme, colorConfig).first
            "SL" -> ShiftType.SICK_LEAVE.colors(darkTheme, colorConfig).first
            "LL" -> ShiftType.LIEU_LEAVE.colors(darkTheme, colorConfig).first
            "OL" -> ShiftType.OTHER_LEAVE.colors(darkTheme, colorConfig).first
            else -> primaryShiftType.colors(darkTheme, colorConfig).first
        }
    }
    return when {
        mapped.isNotEmpty() -> mapped.distinct()
        primaryShiftType == ShiftType.FULL_DAY -> listOf(
            ShiftType.MORNING.colors(darkTheme, colorConfig).first,
            ShiftType.EVENING.colors(darkTheme, colorConfig).first
        )
        else -> listOf(primaryShiftType.colors(darkTheme, colorConfig).first)
    }
}

@Composable
fun SplitShiftTileBackground(
    colors: List<Color>,
    modifier: Modifier = Modifier
) {
    if (colors.size <= 1) {
        Box(modifier = modifier.background(colors.firstOrNull() ?: MaterialTheme.colorScheme.surface))
    } else {
        Canvas(modifier = modifier) {
            val w = size.width
            val h = size.height
            when (colors.size) {
                2 -> {
                    val leftPath = Path().apply {
                        moveTo(0f, 0f)
                        lineTo(w * 0.65f, 0f)
                        lineTo(w * 0.35f, h)
                        lineTo(0f, h)
                        close()
                    }
                    val rightPath = Path().apply {
                        moveTo(w * 0.65f, 0f)
                        lineTo(w, 0f)
                        lineTo(w, h)
                        lineTo(w * 0.35f, h)
                        close()
                    }
                    drawPath(leftPath, colors[0])
                    drawPath(rightPath, colors[1])
                }
                else -> {
                    val slice = w / colors.size.toFloat()
                    colors.forEachIndexed { idx, col ->
                        drawRect(
                            color = col,
                            topLeft = Offset(idx * slice, 0f),
                            size = Size(slice + 1f, h)
                        )
                    }
                }
            }
        }
    }
}

fun splitTextForegroundColor(colors: List<Color>): Color {
    val first = colors.firstOrNull() ?: return Color(0xFF1B1923)
    return contrastingForegroundFor(first)
}


@Composable
fun SemanticStatusChip(
    label: String,
    containerColor: Color,
    contentColor: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        color = containerColor,
        shape = MaterialTheme.shapes.extraSmall,
        modifier = modifier
    ) {
        Text(
            text = label,
            color = contentColor,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
        )
    }
}

@Composable
fun ExpressiveStatCard(
    title: String,
    value: String,
    subtitle: String,
    icon: ImageVector,
    containerColor: Color = MaterialTheme.colorScheme.surfaceContainerLow,
    accentColor: Color = MaterialTheme.colorScheme.primary,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null
) {
    Card(
        modifier = modifier.then(
            if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier
        ),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = containerColor)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(CircleShape)
                        .background(accentColor.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = title,
                        tint = accentColor,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DutyDistributionDonutCard(
    stats: DutyStatistics,
    title: String,
    darkTheme: Boolean = isSystemInDarkTheme(),
    modifier: Modifier = Modifier
) {
    val segments = listOf(
        Triple(ShiftType.MORNING, stats.morningCount, ShiftType.MORNING.colors(darkTheme).second),
        Triple(ShiftType.EVENING, stats.eveningCount, ShiftType.EVENING.colors(darkTheme).second),
        Triple(ShiftType.NIGHT, stats.nightCount, ShiftType.NIGHT.colors(darkTheme).second),
        Triple(ShiftType.FULL_DAY, stats.fullDayCount, ShiftType.FULL_DAY.colors(darkTheme).second),
        Triple(ShiftType.ANNUAL_LEAVE, stats.leaveCount, ShiftType.ANNUAL_LEAVE.colors(darkTheme).second),
        Triple(ShiftType.DAY_OFF, stats.dayOffCount, ShiftType.DAY_OFF.colors(darkTheme).second)
    ).filter { it.second > 0 }

    val total = segments.sumOf { it.second }.coerceAtLeast(1)
    val trackColor = MaterialTheme.colorScheme.surfaceContainerHigh

    Card(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(Modifier.height(14.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(20.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Box(
                    modifier = Modifier.size(116.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Canvas(modifier = Modifier.size(116.dp)) {
                        val strokeWidth = 18.dp.toPx()
                        val diameter = size.minDimension - strokeWidth
                        val topLeft = Offset(strokeWidth / 2f, strokeWidth / 2f)
                        val arcSize = Size(diameter, diameter)

                        if (segments.isEmpty()) {
                            drawArc(
                                color = trackColor,
                                startAngle = 0f,
                                sweepAngle = 360f,
                                useCenter = false,
                                topLeft = topLeft,
                                size = arcSize,
                                style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
                            )
                        } else {
                            var start = -90f
                            segments.forEach { (_, count, color) ->
                                val sweep = (count.toFloat() / total.toFloat()) * 360f
                                drawArc(
                                    color = color,
                                    startAngle = start,
                                    sweepAngle = (sweep - 3f).coerceAtLeast(2f),
                                    useCenter = false,
                                    topLeft = topLeft,
                                    size = arcSize,
                                    style = Stroke(width = strokeWidth, cap = StrokeCap.Butt)
                                )
                                start += sweep
                            }
                        }
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = "${"%.0f".format(stats.totalWorkingHours)}h",
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Scheduled",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    if (segments.isEmpty()) {
                        Text(
                            text = "No duties recorded for this filter yet.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        segments.forEach { (type, count, color) ->
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .clip(MaterialTheme.shapes.small)
                                    .background(MaterialTheme.colorScheme.surface)
                                    .padding(horizontal = 8.dp, vertical = 5.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .clip(CircleShape)
                                        .background(color)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = "${if (type == ShiftType.ANNUAL_LEAVE) "Leave" else type.displayLabel}: $count",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ConflictWarningItemCard(
    warning: ConflictWarning,
    modifier: Modifier = Modifier
) {
    val isHigh = warning.severity == ConflictSeverity.HIGH
    val bg = if (isHigh) MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.7f)
    else MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.7f)
    val fg = if (isHigh) MaterialTheme.colorScheme.onErrorContainer
    else MaterialTheme.colorScheme.onTertiaryContainer

    Surface(
        color = bg,
        shape = MaterialTheme.shapes.medium,
        modifier = modifier
            .fillMaxWidth()
            .border(1.dp, fg.copy(alpha = 0.18f), MaterialTheme.shapes.medium)
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.Top
        ) {
            Icon(
                imageVector = Icons.Rounded.WarningAmber,
                contentDescription = warning.severity.name,
                tint = fg,
                modifier = Modifier.size(20.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = warning.category,
                        style = MaterialTheme.typography.titleSmall,
                        color = fg
                    )
                    Text(
                        text = warning.date,
                        style = MaterialTheme.typography.labelSmall,
                        color = fg.copy(alpha = 0.8f)
                    )
                }
                Spacer(Modifier.height(2.dp))
                Text(
                    text = warning.message,
                    style = MaterialTheme.typography.bodySmall,
                    color = fg
                )
            }
        }
    }
}

@Composable
fun EmptyStateCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    actionLabel: String? = null,
    testTagName: String = "empty_state_action",
    onAction: (() -> Unit)? = null
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = title,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(28.dp)
                )
            }
            Spacer(Modifier.height(12.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (actionLabel != null && onAction != null) {
                Spacer(Modifier.height(14.dp))
                androidx.compose.material3.FilledTonalButton(
                    onClick = onAction,
                    modifier = Modifier.testTag(testTagName)
                ) {
                    Text(actionLabel)
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NotificationsSheet(
    notifications: List<AppNotification>,
    onMarkRead: (String) -> Unit,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Notifications,
                        contentDescription = "Notifications",
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = "Notifications",
                        style = MaterialTheme.typography.titleLarge
                    )
                }
                Text(
                    text = "${notifications.count { !it.readFlag }} unread",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            Spacer(Modifier.height(12.dp))

            if (notifications.isEmpty()) {
                EmptyStateCard(
                    icon = Icons.Rounded.Notifications,
                    title = "All caught up",
                    subtitle = "Roster publications, shift swap updates, overtime decisions, and reconciliation reminders will appear here."
                )
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    items(notifications, key = { it.id }) { item ->
                        Card(
                            shape = MaterialTheme.shapes.medium,
                            colors = CardDefaults.cardColors(
                                containerColor = if (item.readFlag) {
                                    MaterialTheme.colorScheme.surfaceContainerLow
                                } else {
                                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                                }
                            )
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Row(
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    SemanticStatusChip(
                                        label = item.categoryEnum.label,
                                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                                    )
                                    if (!item.readFlag) {
                                        TextButton(onClick = { onMarkRead(item.id) }) {
                                            Text("Mark read")
                                        }
                                    }
                                }
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    text = item.title,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Spacer(Modifier.height(3.dp))
                                Text(
                                    text = item.body,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
