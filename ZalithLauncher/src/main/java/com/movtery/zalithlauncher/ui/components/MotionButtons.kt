package com.movtery.zalithlauncher.ui.components

import androidx.compose.material3.TextButton as M3TextButton
import androidx.compose.material3.OutlinedButton as M3OutlinedButton
import androidx.compose.material3.IconButton as M3IconButton
import androidx.compose.material3.FilledTonalButton as M3FilledTonalButton
import androidx.compose.material3.Button as M3Button
import androidx.compose.ui.graphics.Shape
import androidx.compose.runtime.Composable
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.IconButtonColors
import androidx.compose.material3.ButtonElevation
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ButtonColors
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.BorderStroke
import kotlinx.coroutines.launch
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput

/** Shrinks while touched. Only observes the pointer, so clicks and scrolling are unaffected. */
fun Modifier.pressScale(enabled: Boolean = true, pressedScale: Float = 0.88f): Modifier = composed {
    val scale = remember { Animatable(1f) }
    val scope = rememberCoroutineScope()
    graphicsLayer {
        scaleX = scale.value
        scaleY = scale.value
    }.pointerInput(enabled) {
        if (!enabled) return@pointerInput
        awaitEachGesture {
            awaitFirstDown(requireUnconsumed = false)
            val shrink = scope.launch { scale.animateTo(pressedScale, tween(90)) }
            try {
                waitForUpOrCancellation()
            } finally {
                // a quick tap lifts before the shrink is visible, so let it finish before bouncing back
                scope.launch {
                    shrink.join()
                    scale.animateTo(1f, spring(dampingRatio = 0.4f, stiffness = Spring.StiffnessMediumLow))
                }
            }
        }
    }
}

@Composable
fun Button(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    shape: Shape = ButtonDefaults.shape,
    colors: ButtonColors = ButtonDefaults.buttonColors(),
    elevation: ButtonElevation? = ButtonDefaults.buttonElevation(),
    border: BorderStroke? = null,
    contentPadding: PaddingValues = ButtonDefaults.ContentPadding,
    interactionSource: MutableInteractionSource? = null,
    content: @Composable RowScope.() -> Unit
) = M3Button(
    onClick = onClick, modifier = modifier.pressScale(enabled, 0.93f), enabled = enabled, shape = shape,
    colors = colors, elevation = elevation, border = border, contentPadding = contentPadding,
    interactionSource = interactionSource, content = content
)

@Composable
fun FilledTonalButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    shape: Shape = ButtonDefaults.filledTonalShape,
    colors: ButtonColors = ButtonDefaults.filledTonalButtonColors(),
    elevation: ButtonElevation? = ButtonDefaults.filledTonalButtonElevation(),
    border: BorderStroke? = null,
    contentPadding: PaddingValues = ButtonDefaults.ContentPadding,
    interactionSource: MutableInteractionSource? = null,
    content: @Composable RowScope.() -> Unit
) = M3FilledTonalButton(
    onClick = onClick, modifier = modifier.pressScale(enabled, 0.93f), enabled = enabled, shape = shape,
    colors = colors, elevation = elevation, border = border, contentPadding = contentPadding,
    interactionSource = interactionSource, content = content
)

@Composable
fun OutlinedButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    shape: Shape = ButtonDefaults.outlinedShape,
    colors: ButtonColors = ButtonDefaults.outlinedButtonColors(),
    elevation: ButtonElevation? = null,
    border: BorderStroke? = ButtonDefaults.outlinedButtonBorder(enabled),
    contentPadding: PaddingValues = ButtonDefaults.ContentPadding,
    interactionSource: MutableInteractionSource? = null,
    content: @Composable RowScope.() -> Unit
) = M3OutlinedButton(
    onClick = onClick, modifier = modifier.pressScale(enabled, 0.93f), enabled = enabled, shape = shape,
    colors = colors, elevation = elevation, border = border, contentPadding = contentPadding,
    interactionSource = interactionSource, content = content
)

@Composable
fun TextButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    shape: Shape = ButtonDefaults.textShape,
    colors: ButtonColors = ButtonDefaults.textButtonColors(),
    elevation: ButtonElevation? = null,
    border: BorderStroke? = null,
    contentPadding: PaddingValues = ButtonDefaults.TextButtonContentPadding,
    interactionSource: MutableInteractionSource? = null,
    content: @Composable RowScope.() -> Unit
) = M3TextButton(
    onClick = onClick, modifier = modifier.pressScale(enabled, 0.93f), enabled = enabled, shape = shape,
    colors = colors, elevation = elevation, border = border, contentPadding = contentPadding,
    interactionSource = interactionSource, content = content
)

@Composable
fun IconButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    colors: IconButtonColors = IconButtonDefaults.iconButtonColors(),
    interactionSource: MutableInteractionSource? = null,
    shape: Shape = IconButtonDefaults.standardShape,
    content: @Composable () -> Unit
) = M3IconButton(
    onClick = onClick, modifier = modifier.pressScale(enabled), enabled = enabled, colors = colors,
    interactionSource = interactionSource, shape = shape, content = content
)
