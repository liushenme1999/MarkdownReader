package space.liushenme.markdownreader.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.Spring
import androidx.compose.foundation.border
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeStyle
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.hazeEffect
import space.liushenme.markdownreader.ui.theme.appInDarkTheme
import space.liushenme.markdownreader.ui.theme.glass.LiquidGlassPolicy
import space.liushenme.markdownreader.ui.theme.glass.LiquidGlassTokens
import space.liushenme.markdownreader.ui.theme.glass.LocalLiquidGlassPolicy

/** Shared in-window Haze source; null means the static-glass fallback is used. */
val LocalLiquidGlassState = staticCompositionLocalOf<HazeState?> { null }

@Composable
fun rememberLiquidGlassStyle(
    tint: Color = MaterialTheme.colorScheme.surface,
    dark: Boolean = appInDarkTheme(),
    strong: Boolean = false,
    blurRadius: Dp = LiquidGlassTokens.BlurRadius,
): HazeStyle {
    val tintColor = tint.copy(alpha = LiquidGlassTokens.tintAlpha(dark, strong))
    val fallback = tint.copy(alpha = LiquidGlassTokens.fallbackAlpha(dark, strong))
    return remember(tintColor, fallback, blurRadius) {
        HazeStyle(
            tint = HazeTint(tintColor),
            blurRadius = blurRadius,
            noiseFactor = 0.08f,
            fallbackTint = HazeTint(fallback),
        )
    }
}

/** Glass sheen + 1dp specular rim; drawn inside the clipped shape. */
private fun Modifier.liquidGlassPolish(shape: Shape, dark: Boolean): Modifier =
    this
        .background(
            Brush.linearGradient(
                colors = listOf(
                    Color.White.copy(alpha = if (dark) 0.10f else 0.22f),
                    Color.Transparent,
                    Color.White.copy(alpha = if (dark) 0.03f else 0.07f),
                ),
            ),
            shape,
        )
        .border(
            width = 1.dp,
            brush = Brush.linearGradient(
                colors = listOf(
                    LiquidGlassTokens.rimLight(dark),
                    Color.White.copy(alpha = if (dark) 0.07f else 0.16f),
                    LiquidGlassTokens.rimShadow(dark),
                ),
            ),
            shape = shape,
        )

private fun Modifier.liquidGlassPress(scale: Float): Modifier =
    graphicsLayer {
        scaleX = scale
        scaleY = scale
        transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0.5f, 0.5f)
    }

/**
 * A translucent Liquid Glass container for controls / cards.
 *
 * [blur] is opt-in: Haze needs the surface to be a sibling of its [hazeSource]. Cards inside a
 * scrolling page therefore use the cheap static sheen + rim (same material language) without
 * adding a second Haze layer inside the source.
 */
@Composable
fun LiquidGlassSurface(
    modifier: Modifier = Modifier,
    shape: Shape = LiquidGlassTokens.CardShape,
    tint: Color = MaterialTheme.colorScheme.surface,
    dark: Boolean = appInDarkTheme(),
    strong: Boolean = false,
    blur: Boolean = false,
    shadowElevation: Dp = 10.dp,
    contentPadding: PaddingValues = PaddingValues(0.dp),
    onClick: (() -> Unit)? = null,
    onClickLabel: String? = null,
    role: Role? = null,
    enabled: Boolean = true,
    content: @Composable BoxScope.() -> Unit,
) {
    val policy: LiquidGlassPolicy = LocalLiquidGlassPolicy.current
    val hazeState = LocalLiquidGlassState.current
    val useBlur = blur && policy.blurEnabled && hazeState != null
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val targetScale = if (pressed && policy.motionEnabled) 0.965f else 1f
    val scale by animateFloatAsState(
        targetValue = targetScale,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium,
        ),
        label = "liquidGlassPress",
    )
    val style = rememberLiquidGlassStyle(tint = tint, dark = dark, strong = strong)
    val shapeClip = Modifier.clip(shape)
    val glass = if (useBlur) {
        shapeClip.hazeEffect(state = hazeState!!, style = style)
    } else {
        shapeClip.background(
            tint.copy(alpha = LiquidGlassTokens.tintAlpha(dark, strong)),
        )
    }
    val clickModifier = if (onClick != null) {
        Modifier.clickable(
            interactionSource = interactionSource,
            indication = null,
            enabled = enabled,
            role = role,
            onClickLabel = onClickLabel,
            onClick = onClick,
        )
    } else {
        Modifier
    }
    Box(
        modifier = modifier
            .liquidGlassPress(scale)
            .shadow(
                elevation = shadowElevation,
                shape = shape,
                ambientColor = Color.Black.copy(alpha = if (dark) 0.42f else 0.12f),
                spotColor = Color.Black.copy(alpha = if (dark) 0.42f else 0.16f),
            )
            .then(glass)
            .then(Modifier.liquidGlassPolish(shape, dark))
            .then(clickModifier)
            .padding(contentPadding),
        content = content,
    )
}

@Composable
fun LiquidGlassIconButton(
    imageVector: ImageVector,
    contentDescription: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tint: Color = MaterialTheme.colorScheme.onSurface,
    containerTint: Color = MaterialTheme.colorScheme.surface,
    size: Dp = 48.dp,
    enabled: Boolean = true,
    strong: Boolean = false,
    blur: Boolean = false,
) {
    LiquidGlassSurface(
        modifier = modifier.size(size),
        shape = CircleShape,
        tint = containerTint,
        strong = strong,
        blur = blur,
        shadowElevation = 6.dp,
        onClick = onClick,
        role = Role.Button,
        enabled = enabled,
    ) {
        Icon(
            imageVector = imageVector,
            contentDescription = contentDescription,
            tint = tint,
            modifier = Modifier.align(Alignment.Center).size(size * 0.48f),
        )
    }
}

/** Borderless icon action used inside a glass toolbar capsule (no nested glass). */
@Composable
fun LiquidGlassToolbarIconButton(
    imageVector: ImageVector,
    contentDescription: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tint: Color = MaterialTheme.colorScheme.onSurface,
    size: Dp = 46.dp,
    enabled: Boolean = true,
) {
    val policy = LocalLiquidGlassPolicy.current
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && policy.motionEnabled) 0.86f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium,
        ),
        label = "liquidToolbarPress",
    )
    Box(
        modifier = modifier
            .size(size)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(CircleShape)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                enabled = enabled,
                role = Role.Button,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = imageVector,
            contentDescription = contentDescription,
            tint = tint,
            modifier = Modifier.size(size * 0.52f),
        )
    }
}

@Composable
fun LiquidGlassButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    tint: Color = MaterialTheme.colorScheme.surface,
    contentColor: Color = MaterialTheme.colorScheme.onSurface,
    strong: Boolean = true,
    shape: Shape = LiquidGlassTokens.CapsuleShape,
    contentPadding: PaddingValues = PaddingValues(horizontal = 20.dp, vertical = 10.dp),
    blur: Boolean = false,
    content: @Composable RowScope.() -> Unit,
) {
    LiquidGlassSurface(
        modifier = modifier,
        shape = shape,
        tint = tint,
        strong = strong,
        blur = blur,
        shadowElevation = 4.dp,
        contentPadding = contentPadding,
        onClick = onClick,
        enabled = enabled,
        role = Role.Button,
    ) {
        androidx.compose.foundation.layout.Row(
            verticalAlignment = Alignment.CenterVertically,
            content = content,
        )
    }
}

@Composable
fun LiquidGlassTextButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    tint: Color = MaterialTheme.colorScheme.surface,
    contentColor: Color = MaterialTheme.colorScheme.onSurface,
    strong: Boolean = true,
) {
    LiquidGlassButton(
        onClick = onClick,
        modifier = modifier,
        enabled = enabled,
        tint = tint,
        contentColor = contentColor,
        strong = strong,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
            color = contentColor,
        )
    }
}
