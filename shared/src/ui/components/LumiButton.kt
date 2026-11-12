package org.tetraploid.lumimultiplatform.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.tetraploid.lumimultiplatform.ui.design.LocalLumiColors
import org.tetraploid.lumimultiplatform.ui.design.rememberInteractionState
import org.tetraploid.lumimultiplatform.ui.design.restingBackground
import org.tetraploid.lumimultiplatform.ui.design.tappable
import org.tetraploid.lumimultiplatform.ui.icons.LumiIcon

/**
 * 图标按钮：命令栏专用，命中区域 40dp，图标恒定 16dp。
 */
@Composable
fun LumiIconButton(
    icon: ImageVector,
    contentDescription: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    tint: Color? = null,
    size: Dp = 40.dp,
) {
    val colors = LocalLumiColors.current
    val interaction = rememberInteractionState()

    val iconTint = when {
        !enabled -> colors.textTertiary
        tint != null -> tint
        else -> colors.textPrimary
    }

    Box(
        modifier = modifier
            .defaultMinSize(minWidth = size, minHeight = size)
            .tappable(
                interaction,
                background = if (enabled) interaction.restingBackground() else Color.Transparent,
                enabled = enabled,
                role = Role.Button,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        LumiIcon(icon = icon, contentDescription = contentDescription, tint = iconTint)
    }
}
