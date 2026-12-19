package com.jarvis.aiagent.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jarvis.aiagent.model.ModelConfig
import com.jarvis.aiagent.model.ModelTestStatus
import com.jarvis.aiagent.ui.theme.JarvisIcons
import com.jarvis.aiagent.ui.theme.JarvisTheme

@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    elevated: Boolean = false,
    borderColor: Color = JarvisTheme.colors.border,
    cornerRadius: Dp = 16.dp,
    contentPadding: PaddingValues = PaddingValues(16.dp),
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val colors = JarvisTheme.colors
    val shape = RoundedCornerShape(cornerRadius)
    val bg = if (elevated) colors.elevatedSurface else colors.surface
    Surface(
        color = bg,
        shape = shape,
        border = BorderStroke(1.dp, borderColor),
        modifier = modifier
            .clip(shape)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
    ) {
        Column(
            modifier = Modifier.padding(contentPadding),
            content = content
        )
    }
}

@Composable
fun SystemStatusIndicator(
    label: String,
    color: Color,
    modifier: Modifier = Modifier,
    compact: Boolean = false
) {
    Surface(
        color = color.copy(alpha = 0.12f),
        shape = RoundedCornerShape(50),
        border = BorderStroke(1.dp, color.copy(alpha = 0.38f)),
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(
                horizontal = if (compact) 8.dp else 10.dp,
                vertical = if (compact) 3.dp else 5.dp
            ),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(if (compact) 6.dp else 7.dp)
                    .clip(CircleShape)
                    .background(color)
            )
            Text(
                text = label,
                color = color,
                style = MaterialTheme.typography.labelSmall,
                fontSize = if (compact) 9.sp else 10.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1
            )
        }
    }
}

@Composable
fun SectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    trailing: (@Composable () -> Unit)? = null
) {
    val colors = JarvisTheme.colors
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .width(3.dp)
                        .height(14.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(colors.cyan)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = title.uppercase(),
                    color = colors.primaryText,
                    style = MaterialTheme.typography.labelMedium,
                    letterSpacing = 1.4.sp
                )
            }
            if (!subtitle.isNullOrBlank()) {
                Spacer(Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    color = colors.secondaryText,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(start = 11.dp)
                )
            }
        }
        trailing?.invoke()
    }
}

@Composable
fun NeonButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    accent: Color = JarvisTheme.colors.cyan,
    icon: ImageVector? = null,
    filled: Boolean = true,
    enabled: Boolean = true
) {
    val colors = JarvisTheme.colors
    val shape = RoundedCornerShape(12.dp)
    if (filled) {
        Button(
            onClick = onClick,
            enabled = enabled,
            shape = shape,
            colors = ButtonDefaults.buttonColors(
                containerColor = accent,
                contentColor = if (accent == colors.cyan || accent == colors.success || accent == colors.warning) {
                    colors.background
                } else {
                    Color.White
                },
                disabledContainerColor = colors.elevatedSurface,
                disabledContentColor = colors.secondaryText
            ),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
            modifier = modifier
        ) {
            if (icon != null) {
                Icon(icon, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
            }
            Text(text = text, style = MaterialTheme.typography.labelLarge)
        }
    } else {
        OutlinedButton(
            onClick = onClick,
            enabled = enabled,
            shape = shape,
            border = BorderStroke(1.dp, if (enabled) accent.copy(alpha = 0.65f) else colors.border),
            colors = ButtonDefaults.outlinedButtonColors(
                containerColor = accent.copy(alpha = 0.08f),
                contentColor = if (enabled) accent else colors.secondaryText
            ),
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
            modifier = modifier
        ) {
            if (icon != null) {
                Icon(icon, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
            }
            Text(text = text, style = MaterialTheme.typography.labelLarge)
        }
    }
}

@Composable
fun QuickActionButton(
    label: String,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    accent: Color = JarvisTheme.colors.cyan
) {
    val colors = JarvisTheme.colors
    GlassCard(
        modifier = modifier,
        cornerRadius = 14.dp,
        borderColor = accent.copy(alpha = 0.28f),
        contentPadding = PaddingValues(12.dp),
        onClick = onClick
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(accent.copy(alpha = 0.14f))
                .border(1.dp, accent.copy(alpha = 0.35f), RoundedCornerShape(10.dp)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = accent,
                modifier = Modifier.size(18.dp)
            )
        }
        Spacer(Modifier.height(10.dp))
        Text(
            text = label,
            color = colors.primaryText,
            style = MaterialTheme.typography.titleMedium,
            fontSize = 13.5.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        if (!subtitle.isNullOrBlank()) {
            Spacer(Modifier.height(2.dp))
            Text(
                text = subtitle,
                color = colors.secondaryText,
                style = MaterialTheme.typography.bodyMedium,
                fontSize = 11.5.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun AgentStatusCard(
    title: String,
    subtitle: String,
    statusLabel: String,
    icon: ImageVector,
    modifier: Modifier = Modifier,
    statusColor: Color = JarvisTheme.colors.cyan,
    detail: String? = null,
    onClick: (() -> Unit)? = null,
    trailingActions: (@Composable () -> Unit)? = null
) {
    val colors = JarvisTheme.colors
    val upper = statusLabel.uppercase()
    val badgeColor = when (upper) {
        "READY", "COMPLETED" -> colors.success
        "RUNNING" -> colors.cyan
        "WAITING" -> colors.warning
        "FAILED" -> colors.error
        else -> statusColor
    }
    GlassCard(
        modifier = modifier.fillMaxWidth(),
        borderColor = if (upper == "RUNNING" || upper == "WAITING") badgeColor.copy(alpha = 0.45f) else colors.border,
        contentPadding = PaddingValues(14.dp),
        onClick = onClick
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(badgeColor.copy(alpha = 0.12f))
                    .border(1.dp, badgeColor.copy(alpha = 0.3f), RoundedCornerShape(10.dp)),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = null, tint = badgeColor, modifier = Modifier.size(19.dp))
            }
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = title,
                        color = colors.primaryText,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(Modifier.width(8.dp))
                    SystemStatusIndicator(label = upper, color = badgeColor, compact = true)
                }
                Spacer(Modifier.height(3.dp))
                Text(
                    text = subtitle,
                    color = colors.secondaryText,
                    style = MaterialTheme.typography.bodyMedium,
                    fontSize = 12.5.sp
                )
                if (!detail.isNullOrBlank()) {
                    Spacer(Modifier.height(8.dp))
                    Surface(
                        color = colors.background.copy(alpha = 0.65f),
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.dp, colors.border.copy(alpha = 0.7f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = detail,
                            color = colors.secondaryText,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 11.sp,
                            lineHeight = 15.sp,
                            maxLines = 6,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(8.dp)
                        )
                    }
                }
                if (trailingActions != null) {
                    Spacer(Modifier.height(10.dp))
                    trailingActions()
                }
            }
        }
    }
}

@Composable
fun ModelCard(
    model: ModelConfig,
    isActive: Boolean,
    testStatus: ModelTestStatus,
    onSelect: () -> Unit,
    onTest: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
    ollamaModels: List<String> = emptyList()
) {
    val colors = JarvisTheme.colors
    val borderColor = if (isActive) colors.cyan.copy(alpha = 0.7f) else colors.border
    val keyHint = if (model.apiKey.isBlank()) "No key set" else "Key configured (••••)"

    GlassCard(
        modifier = modifier.fillMaxWidth(),
        elevated = isActive,
        borderColor = borderColor,
        contentPadding = PaddingValues(14.dp),
        onClick = onSelect
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = model.label,
                        color = colors.primaryText,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (isActive) {
                        SystemStatusIndicator(label = "ACTIVE", color = colors.cyan, compact = true)
                    }
                }
                Spacer(Modifier.height(3.dp))
                Text(
                    text = "${model.provider.label} · ${model.modelId}",
                    color = colors.cyan.copy(alpha = 0.85f),
                    fontFamily = FontFamily.Monospace,
                    fontSize = 11.5.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Row {
                IconButton(onClick = onEdit, modifier = Modifier.size(34.dp)) {
                    Icon(
                        JarvisIcons.Edit,
                        contentDescription = "Edit model",
                        tint = colors.secondaryText,
                        modifier = Modifier.size(16.dp)
                    )
                }
                IconButton(onClick = onDelete, modifier = Modifier.size(34.dp)) {
                    Icon(
                        JarvisIcons.Trash,
                        contentDescription = "Delete model",
                        tint = colors.error.copy(alpha = 0.85f),
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }

        Spacer(Modifier.height(8.dp))
        Text(
            text = "${model.endpoint} · $keyHint",
            color = colors.secondaryText,
            fontSize = 11.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )

        if (ollamaModels.isNotEmpty()) {
            Spacer(Modifier.height(6.dp))
            Text(
                text = "Local models: ${ollamaModels.take(4).joinToString(", ")}",
                color = colors.success,
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        Spacer(Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            when (testStatus) {
                is ModelTestStatus.Untested -> {
                    Text(
                        text = "Not tested yet",
                        color = colors.secondaryText,
                        fontSize = 11.sp
                    )
                }
                is ModelTestStatus.Testing -> {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        LoadingIndicator(size = 16.dp, color = colors.cyan, strokeWidth = 2.dp)
                        Text("Testing connection…", color = colors.cyan, fontSize = 11.sp)
                    }
                }
                is ModelTestStatus.Success -> {
                    SystemStatusIndicator(
                        label = "OK · ${testStatus.latencyMs}ms",
                        color = colors.success,
                        compact = true
                    )
                }
                is ModelTestStatus.Failure -> {
                    Text(
                        text = testStatus.reason.take(48),
                        color = colors.error,
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
            Spacer(Modifier.width(8.dp))
            NeonButton(
                text = "Test",
                onClick = onTest,
                filled = false,
                enabled = testStatus !is ModelTestStatus.Testing,
                accent = colors.cyan,
                modifier = Modifier.height(34.dp)
            )
        }
    }
}

@Composable
fun EmptyState(
    title: String,
    description: String,
    icon: ImageVector,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null
) {
    val colors = JarvisTheme.colors
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(
            modifier = Modifier
                .size(56.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(colors.elevatedSurface)
                .border(1.dp, colors.cyanBorder, RoundedCornerShape(16.dp)),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = null, tint = colors.cyan, modifier = Modifier.size(26.dp))
        }
        Spacer(Modifier.height(14.dp))
        Text(
            text = title,
            color = colors.primaryText,
            style = MaterialTheme.typography.titleMedium
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = description,
            color = colors.secondaryText,
            style = MaterialTheme.typography.bodyMedium
        )
        if (actionLabel != null && onAction != null) {
            Spacer(Modifier.height(16.dp))
            NeonButton(text = actionLabel, onClick = onAction, filled = true)
        }
    }
}

@Composable
fun ErrorState(
    message: String,
    modifier: Modifier = Modifier,
    onDismiss: (() -> Unit)? = null,
    onRetry: (() -> Unit)? = null
) {
    val colors = JarvisTheme.colors
    GlassCard(
        modifier = modifier.fillMaxWidth(),
        borderColor = colors.error.copy(alpha = 0.55f),
        contentPadding = PaddingValues(12.dp)
    ) {
        Row(
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                JarvisIcons.Warning,
                contentDescription = "Error",
                tint = colors.error,
                modifier = Modifier.size(18.dp).padding(top = 1.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = message,
                    color = colors.primaryText,
                    style = MaterialTheme.typography.bodyMedium,
                    fontSize = 12.5.sp
                )
                if (onRetry != null || onDismiss != null) {
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (onRetry != null) {
                            NeonButton(
                                text = "Retry",
                                onClick = onRetry,
                                filled = false,
                                accent = colors.error,
                                modifier = Modifier.height(32.dp)
                            )
                        }
                        if (onDismiss != null) {
                            NeonButton(
                                text = "Dismiss",
                                onClick = onDismiss,
                                filled = false,
                                accent = colors.secondaryText,
                                modifier = Modifier.height(32.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}
