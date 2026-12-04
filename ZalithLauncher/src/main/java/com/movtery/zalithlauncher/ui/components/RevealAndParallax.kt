package com.movtery.zalithlauncher.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalWindowInfo

/** Slides the content up from behind a mask. Replays when [key] changes. */
fun Modifier.maskReveal(key: Any? = Unit): Modifier = composed {
    val progress = remember(key) { Animatable(0f) }
    LaunchedEffect(progress) {
        progress.animateTo(1f, tween(durationMillis = 500, delayMillis = 100, easing = FastOutSlowInEasing))
    }
    clipToBounds().graphicsLayer { translationY = (1f - progress.value) * size.height }
}

/** Moves an image slower than its frame while scrolling. Apply after a clip. */
fun Modifier.parallax(strength: Float = 0.08f): Modifier = composed {
    var position by remember { mutableFloatStateOf(0f) }
    val window = LocalWindowInfo.current
    // measured before the layer, so the transform does not feed back into the position
    onGloballyPositioned { coordinates ->
        val center = coordinates.positionInWindow().y + coordinates.size.height / 2f
        position = (center / window.containerSize.height.coerceAtLeast(1) * 2f - 1f).coerceIn(-1f, 1f)
    }.graphicsLayer {
        scaleX = 1f + strength * 2f
        scaleY = 1f + strength * 2f
        translationY = -position * size.height * strength
    }
}
