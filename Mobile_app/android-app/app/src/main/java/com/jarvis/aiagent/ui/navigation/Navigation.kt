package com.jarvis.aiagent.ui.navigation

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jarvis.aiagent.R
import com.jarvis.aiagent.model.JarvisCoreState
import com.jarvis.aiagent.ui.components.SystemStatusIndicator
import com.jarvis.aiagent.ui.components.jarvisStateColor
import com.jarvis.aiagent.ui.theme.JarvisIcons
import com.jarvis.aiagent.ui.theme.JarvisTheme

enum class JarvisRoute(val label: String, val icon: ImageVector) {
    HOME("HOME", JarvisIcons.Home),
    CHAT("CHAT", JarvisIcons.Chat),
    VOICE("VOICE", JarvisIcons.Voice),
    AGENTS("AGENTS", JarvisIcons.Agents),
    SETTINGS("SETTINGS", JarvisIcons.Settings),
    MODELS("MODELS", JarvisIcons.Database);

    companion object {
        val bottomTabs = listOf(HOME, CHAT, VOICE, AGENTS, SETTINGS)
    }
}

@Composable
fun JarvisTopBar(
    currentRoute: JarvisRoute,
    coreState: JarvisCoreState,
    isOnline: Boolean,
    onBack: (() -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null
) {
    val colors = JarvisTheme.colors
    val statusColor = if (coreState != JarvisCoreState.IDLE) jarvisStateColor(coreState) else if (isOnline) colors.success else colors.warning
    val statusLabel = if (coreState != JarvisCoreState.IDLE) coreState.label else if (isOnline) "ONLINE" else "NO MODEL"

    Surface(
        color = colors.surface.copy(alpha = 0.96f),
        border = BorderStroke(0.5.dp, colors.border)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (onBack != null) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier
                            .size(36.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(colors.elevatedSurface)
                            .border(1.dp, colors.border, RoundedCornerShape(10.dp))
                    ) {
                        Icon(
                            JarvisIcons.Back,
                            contentDescription = "Back",
                            tint = colors.primaryText,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                } else {
                    Image(
                        painter = painterResource(id = R.drawable.jarvis_logo),
                        contentDescription = "JARVIS Logo",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .border(1.2.dp, colors.cyanBorder, CircleShape)
                    )
                    Spacer(Modifier.width(10.dp))
                }
                Column {
                    Text(
                        text = when (currentRoute) {
                            JarvisRoute.MODELS -> "AI MODELS"
                            JarvisRoute.HOME -> "JARVIS"
                            else -> currentRoute.label
                        },
                        color = colors.primaryText,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.8.sp
                    )
                    Text(
                        text = when (currentRoute) {
                            JarvisRoute.MODELS -> "Provider & endpoint registry"
                            JarvisRoute.AGENTS -> "Autonomous automation hub"
                            JarvisRoute.VOICE -> "Neural voice interface"
                            JarvisRoute.CHAT -> "Command conversation"
                            JarvisRoute.SETTINGS -> "System configuration"
                            JarvisRoute.HOME -> "Autonomous AI OS"
                        },
                        color = colors.secondaryText,
                        fontSize = 10.5.sp
                    )
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (trailing != null) {
                    trailing()
                } else {
                    SystemStatusIndicator(label = statusLabel, color = statusColor, compact = true)
                }
            }
        }
    }
}

@Composable
fun JarvisBottomBar(
    currentRoute: JarvisRoute,
    onSelect: (JarvisRoute) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = JarvisTheme.colors
    Surface(
        color = colors.surface,
        border = BorderStroke(1.dp, colors.border),
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 6.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceAround,
            verticalAlignment = Alignment.CenterVertically
        ) {
            JarvisRoute.bottomTabs.forEach { tab ->
                val selected = currentRoute == tab
                val tint by animateColorAsState(
                    targetValue = if (selected) colors.cyan else colors.secondaryText,
                    animationSpec = tween(220),
                    label = "navTint"
                )
                val bgAlphaColor by animateColorAsState(
                    targetValue = if (selected) colors.cyan.copy(alpha = 0.12f) else colors.surface.copy(alpha = 0f),
                    animationSpec = tween(220),
                    label = "navBg"
                )

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(12.dp))
                        .background(bgAlphaColor)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) { onSelect(tab) }
                        .padding(vertical = 7.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Box(
                        modifier = Modifier
                            .width(if (selected) 18.dp else 0.dp)
                            .height(2.dp)
                            .clip(RoundedCornerShape(1.dp))
                            .background(colors.cyan)
                    )
                    Spacer(Modifier.height(4.dp))
                    Icon(
                        imageVector = tab.icon,
                        contentDescription = tab.label,
                        tint = tint,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(Modifier.height(3.dp))
                    Text(
                        text = tab.label,
                        color = tint,
                        style = MaterialTheme.typography.labelSmall,
                        fontSize = 9.sp,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        letterSpacing = 0.6.sp
                    )
                }
            }
        }
    }
}
