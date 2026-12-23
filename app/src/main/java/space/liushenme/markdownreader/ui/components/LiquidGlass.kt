package space.liushenme.markdownreader.ui.components

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.Spring
import androidx.compose.foundation.border
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
private fun Modifier.liquidGlassPolish(shape: Shape, dark: Boolean, sheen: Boolean): Modifier {
    val withSheen = if (sheen) {
        background(
            Brush.linearGradient(
                colors = listOf(
                    Color.White.copy(alpha = if (dark) 0.10f else 0.22f),
                    Color.Transparent,
                    Color.White.copy(alpha = if (dark) 0.03f else 0.07f),
                ),
            ),
            shape,
        )
    } else {
        this
    }
    return withSheen.border(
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
}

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
    sheen: Boolean = true,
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
            .then(Modifier.liquidGlassPolish(shape, dark, sheen))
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

/** Ripple-less press-responsive tap area used by custom glass buttons. */
@Composable
fun LiquidGlassTapArea(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    role: Role? = null,
    shape: Shape = RoundedCornerShape(50),
    content: @Composable BoxScope.() -> Unit,
) {
    val policy = LocalLiquidGlassPolicy.current
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && policy.motionEnabled) 0.93f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium,
        ),
        label = "liquidTapAreaPress",
    )
    Box(
        modifier = modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(shape)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                enabled = enabled,
                role = role,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
        content = content,
    )
}

/** Two-or-more option glass tab switcher with an animated tinted lens. */
@Composable
fun LiquidGlassTabSwitcher(
    labels: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (labels.isEmpty()) return
    LiquidGlassSurface(
        modifier = modifier,
        shape = LiquidGlassTokens.CapsuleShape,
        strong = false,
        shadowElevation = 6.dp,
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxWidth().padding(3.dp)) {
            val slotWidth = maxWidth / labels.size
            val lensOffset by animateDpAsState(
                targetValue = slotWidth * selectedIndex.coerceIn(0, labels.lastIndex),
                animationSpec = spring(dampingRatio = 0.70f, stiffness = 420f),
                label = "liquidTabLens",
            )
            Box(
                modifier = Modifier
                    .offset(x = lensOffset)
                    .width(slotWidth)
                    .height(42.dp)
                    .clip(LiquidGlassTokens.CapsuleShape)
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)),
            )
            androidx.compose.foundation.layout.Row(modifier = Modifier.fillMaxWidth()) {
                labels.forEachIndexed { index, label ->
                    val selected = index == selectedIndex
                    val interactionSource = remember { MutableInteractionSource() }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(42.dp)
                            .selectable(
                                selected = selected,
                                interactionSource = interactionSource,
                                indication = null,
                                role = Role.Tab,
                                onClick = { onSelect(index) },
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                            ),
                            color = if (selected) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            maxLines = 1,
                        )
                    }
                }
            }
        }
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
