package com.movtery.zalithlauncher.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.IndicationNodeFactory
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.material3.ripple
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.node.DelegatableNode
import androidx.compose.ui.node.DelegatingNode
import androidx.compose.ui.node.DrawModifierNode
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * Replaces the default ripple: every button, card and clickable that uses the theme indication
 * shrinks a little while pressed and bounces back, and still shows the ripple.
 */
object PressScaleIndication : IndicationNodeFactory {
    private val ripple = ripple()

    override fun create(interactionSource: InteractionSource): DelegatableNode =
        PressScaleNode(interactionSource, ripple.create(interactionSource))

    override fun equals(other: Any?) = other === this
    override fun hashCode() = System.identityHashCode(this)
}

private class PressScaleNode(
    private val interactionSource: InteractionSource,
    rippleNode: DelegatableNode,
) : DelegatingNode(), DrawModifierNode {
    private val scale = Animatable(1f)

    init {
        delegate(rippleNode)
    }

    override fun onAttach() {
        coroutineScope.launch {
            var shrink: Job? = null
            interactionSource.interactions.collect { interaction ->
                when (interaction) {
                    is PressInteraction.Press -> shrink = launch { scale.animateTo(0.9f, tween(90)) }
                    is PressInteraction.Release, is PressInteraction.Cancel -> {
                        val pending = shrink
                        launch {
                            // a quick tap lifts before the shrink is visible, so let it finish first
                            pending?.join()
                            scale.animateTo(1f, spring(dampingRatio = 0.45f, stiffness = Spring.StiffnessMediumLow))
                        }
                    }
                }
            }
        }
    }

    override fun ContentDrawScope.draw() {
        scale(scale.value) { this@draw.drawContent() }
    }
}
