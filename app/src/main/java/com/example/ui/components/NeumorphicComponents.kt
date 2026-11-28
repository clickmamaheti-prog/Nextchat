package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.ui.theme.EmeraldAccent
import com.example.ui.theme.NeuDarkAmbientShadow
import com.example.ui.theme.NeuDarkBevelHighlight
import com.example.ui.theme.NeuDarkBorder
import com.example.ui.theme.NeuDarkElevatedCard
import com.example.ui.theme.NeuDarkRecessed
import com.example.ui.theme.NeuDarkSurface

/**
 * Floating Dark Graphite Neumorphism card with soft ambient shadow, subtle bevel edge,
 * and tactile pressed-state feedback with proper ripple indication.
 */
@Composable
fun NeumorphicFloatingCard(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 20.dp,
    elevated: Boolean = true,
    isActive: Boolean = false,
    onClick: (() -> Unit)? = null,
    contentPadding: PaddingValues = PaddingValues(16.dp),
    content: @Composable ColumnScope.() -> Unit
) {
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.2f
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()

    val scale by animateFloatAsState(
        targetValue = if (onClick != null && pressed) 0.988f else 1f,
        animationSpec = tween(110),
        label = "neu_card_scale"
    )
    val shadowDp by animateDpAsState(
        targetValue = if (onClick != null && pressed) 4.dp else if (elevated) 12.dp else 6.dp,
        animationSpec = tween(110),
        label = "neu_card_shadow"
    )

    val containerColor = when {
        isDark && elevated -> NeuDarkElevatedCard
        isDark -> NeuDarkSurface
        else -> MaterialTheme.colorScheme.surface
    }

    val borderBrush = if (isActive) {
        Brush.linearGradient(
            listOf(
                MaterialTheme.colorScheme.primary.copy(alpha = 0.72f),
                MaterialTheme.colorScheme.primary.copy(alpha = 0.28f)
            )
        )
    } else if (isDark) {
        Brush.linearGradient(
            listOf(
                NeuDarkBevelHighlight.copy(alpha = 0.55f),
                NeuDarkBorder.copy(alpha = 0.65f),
                Color.Black.copy(alpha = 0.35f)
            )
        )
    } else {
        Brush.linearGradient(
            listOf(
                MaterialTheme.colorScheme.outline.copy(alpha = 0.55f),
                MaterialTheme.colorScheme.outline
            )
        )
    }

    val shape = RoundedCornerShape(cornerRadius)
    val shadowColor = if (isDark) NeuDarkAmbientShadow.copy(alpha = 0.75f) else Color.Black.copy(alpha = 0.12f)

    Box(
        modifier = modifier
            .scale(scale)
            .shadow(
                elevation = shadowDp,
                shape = shape,
                ambientColor = shadowColor,
                spotColor = shadowColor
            )
            .clip(shape)
            .background(containerColor, shape)
            .border(width = if (isActive) 1.25.dp else 1.dp, brush = borderBrush, shape = shape)
            .then(
                if (onClick != null) {
                    Modifier.clickable(
                        interactionSource = interactionSource,
                        indication = LocalIndication.current,
                        onClick = onClick
                    )
                } else {
                    Modifier
                }
            )
    ) {
        Column(modifier = Modifier.padding(contentPadding), content = content)
    }
}

/**
 * Recessed / inner-shadow container for inputs, search boxes, dropdown triggers, and pressed wells.
 */
@Composable
fun NeumorphicInsetContainer(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 14.dp,
    isFocused: Boolean = false,
    content: @Composable BoxScope.() -> Unit
) {
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.2f
    val shape = RoundedCornerShape(cornerRadius)
    val bgColor = if (isDark) NeuDarkRecessed else MaterialTheme.colorScheme.surfaceContainerLow
    val borderColor by animateColorAsState(
        targetValue = when {
            isFocused -> MaterialTheme.colorScheme.primary.copy(alpha = 0.8f)
            isDark -> NeuDarkBorder.copy(alpha = 0.78f)
            else -> MaterialTheme.colorScheme.outline
        },
        animationSpec = tween(160),
        label = "neu_inset_border"
    )

    Box(
        modifier = modifier
            .clip(shape)
            .background(bgColor, shape)
            .drawWithContent {
                drawContent()
                val radiusPx = cornerRadius.toPx()
                drawRoundRect(
                    brush = Brush.verticalGradient(
                        0f to Color.Black.copy(alpha = if (isDark) 0.36f else 0.08f),
                        0.28f to Color.Transparent,
                        0.85f to Color.Transparent,
                        1f to Color.White.copy(alpha = if (isDark) 0.04f else 0.55f)
                    ),
                    cornerRadius = CornerRadius(radiusPx, radiusPx)
                )
            }
            .border(width = 1.dp, color = borderColor, shape = shape),
        content = content
    )
}

/**
 * Raised button with soft shadow, emerald primary or neutral elevated fill, and tactile press motion.
 */
@Composable
fun NeumorphicRaisedButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    primaryAccent: Boolean = false,
    cornerRadius: Dp = 14.dp,
    content: @Composable () -> Unit
) {
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.2f
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()

    val scale by animateFloatAsState(
        targetValue = if (enabled && pressed) 0.98f else 1f,
        animationSpec = tween(100),
        label = "neu_btn_scale"
    )

    val shape = RoundedCornerShape(cornerRadius)
    val bgColor = when {
        !enabled -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
        primaryAccent -> MaterialTheme.colorScheme.primary
        isDark -> NeuDarkElevatedCard
        else -> MaterialTheme.colorScheme.surface
    }
    val borderColor = when {
        !enabled -> MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
        primaryAccent -> EmeraldAccent.copy(alpha = 0.85f)
        isDark -> NeuDarkBevelHighlight.copy(alpha = 0.7f)
        else -> MaterialTheme.colorScheme.outline
    }
    val shadowDp = if (!enabled || pressed) 2.dp else 8.dp

    Surface(
        onClick = onClick,
        enabled = enabled,
        interactionSource = interactionSource,
        shape = shape,
        color = bgColor,
        border = BorderStroke(1.dp, borderColor),
        shadowElevation = shadowDp,
        modifier = modifier
            .scale(scale)
            .heightIn(min = 48.dp)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
        ) {
            content()
        }
    }
}
