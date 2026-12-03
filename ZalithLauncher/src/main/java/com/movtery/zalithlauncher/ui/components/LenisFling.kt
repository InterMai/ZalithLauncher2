package com.movtery.zalithlauncher.ui.components

import androidx.compose.animation.core.AnimationState
import androidx.compose.animation.core.animateDecay
import androidx.compose.animation.core.exponentialDecay
import androidx.compose.foundation.gestures.FlingBehavior
import androidx.compose.foundation.gestures.ScrollScope
import kotlin.math.abs

/**
 * Lenis-style scrolling: after a flick the list keeps gliding with a long, soft ease-out
 * instead of stopping quickly.
 */
object LenisFling : FlingBehavior {
    private val decay = exponentialDecay<Float>(frictionMultiplier = 0.6f)

    override suspend fun ScrollScope.performFling(initialVelocity: Float): Float {
        if (abs(initialVelocity) <= 1f) return initialVelocity
        var last = 0f
        var hitEdge = false
        var velocityLeft = 0f
        AnimationState(0f, initialVelocity).animateDecay(decay) {
            val delta = value - last
            val consumed = scrollBy(delta)
            last = value
            velocityLeft = velocity
            if (abs(delta - consumed) > 0.5f) {
                hitEdge = true
                cancelAnimation()
            }
        }
        // leftover velocity goes to the overscroll effect only when the list ran out of room
        return if (hitEdge) velocityLeft else 0f
    }
}
