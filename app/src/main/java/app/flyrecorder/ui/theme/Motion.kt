package app.flyrecorder.ui.theme

import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.spring
import kotlin.math.sqrt

/**
 * M3 Expressive motion tokens (Compose `MotionScheme.expressive()` values).
 *
 * Spatial specs (position, size, shape) are under-damped and may overshoot.
 * Effects specs (colour, opacity) are critically damped and never bounce.
 *
 * TODO: switch to MaterialExpressiveTheme + MaterialTheme.motionScheme once the project
 * compiles against Material3 1.5 (needs Android SDK platform 37.1).
 */
object FlyMotion {
    fun <T> fastSpatial(): FiniteAnimationSpec<T> = spring(dampingRatio = 0.6f, stiffness = 800f)
    fun <T> defaultSpatial(): FiniteAnimationSpec<T> = spring(dampingRatio = 0.8f, stiffness = 380f)
    fun <T> slowSpatial(): FiniteAnimationSpec<T> = spring(dampingRatio = 0.8f, stiffness = 200f)
    fun <T> fastEffects(): FiniteAnimationSpec<T> = spring(dampingRatio = 1f, stiffness = 3800f)
    fun <T> defaultEffects(): FiniteAnimationSpec<T> = spring(dampingRatio = 1f, stiffness = 1600f)
    fun <T> slowEffects(): FiniteAnimationSpec<T> = spring(dampingRatio = 1f, stiffness = 800f)

    /** Damping coefficient for a given ratio/stiffness (for non-Compose consumers). */
    fun damping(ratio: Float, stiffness: Float, mass: Float = 1f): Float = 2f * ratio * sqrt(stiffness * mass)
}
