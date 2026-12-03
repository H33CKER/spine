package com.spine.projectspine.hooks.spotify.misc.animation

import android.animation.TimeInterpolator
import android.view.animation.PathInterpolator
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Central animation specs for Project Spine. All objects are stateless/singletons to avoid
 * allocations during animation frames.
 */
object SpineAnimationEngine {

    enum class Preset(val key: String) {
        NATURAL("natural"),
        FLUID("fluid"),
        EXPRESSIVE("expressive");

        companion object {
            fun from(key: String?): Preset = entries.firstOrNull { it.key == key } ?: NATURAL
        }
    }

    enum class Category(val key: String) {
        NAVIGATION("anim_nav"),
        NPV("anim_npv"),
        SHEETS("anim_sheets"),
        DIALOGS("anim_dialogs"),
        WIDGETS("anim_widgets");

        companion object { val all = entries }
    }

    data class Spec(
        val durationMs: Long,
        val interpolator: TimeInterpolator,
    )

    // Cubic-bezier easings (stateless singletons)
    val EASE_OUT_CUBIC: TimeInterpolator = PathInterpolator(0.33f, 1f, 0.68f, 1f)
    val EASE_OUT_QUART: TimeInterpolator = PathInterpolator(0.25f, 1f, 0.5f, 1f)
    val EASE_OUT_EXPO: TimeInterpolator = PathInterpolator(0.16f, 1f, 0.3f, 1f)
    val EMPHASIZED_DECELERATE: TimeInterpolator = PathInterpolator(0.05f, 0.7f, 0.1f, 1f)
    val STANDARD: TimeInterpolator = PathInterpolator(0.2f, 0f, 0f, 1f)
    val STANDARD_DECELERATE: TimeInterpolator = PathInterpolator(0f, 0f, 0f, 1f)

    // Spring approximations as TimeInterpolator (damped harmonic oscillator mapped to 0..1).
    // Stateless; computes per-frame but no allocations.
    class DampedSpringInterpolator(
        private val stiffness: Float = 500f,
        private val dampingRatio: Float = 0.82f,
    ) : TimeInterpolator {
        private val omegaN = sqrt(stiffness.toDouble())
        private val dampedOmega = omegaN * sqrt(1.0 - dampingRatio * dampingRatio.toDouble())
        // Approximate settle duration for normalization
        private val settleMs: Double = (4.0 / (dampingRatio * omegaN)) * 1000.0

        override fun getInterpolation(input: Float): Float {
            if (input <= 0f) return 0f
            if (input >= 1f) return 1f
            val t = input * settleMs / 1000.0
            val decay = exp(-dampingRatio * omegaN * t)
            val value = 1.0 - decay * (cos(dampedOmega * t) + (dampingRatio * omegaN / dampedOmega) * sin(dampedOmega * t))
            return value.toFloat().coerceIn(0f, 1f)
        }
    }

    val SPRING_QUICK = DampedSpringInterpolator(stiffness = 700f, dampingRatio = 0.86f)
    val SPRING_SMOOTH = DampedSpringInterpolator(stiffness = 500f, dampingRatio = 0.84f)
    val SPRING_FLUID = DampedSpringInterpolator(stiffness = 420f, dampingRatio = 0.80f)
    val SPRING_EXPRESSIVE = DampedSpringInterpolator(stiffness = 340f, dampingRatio = 0.72f)

    fun specFor(category: Category, preset: Preset, intensity: Float, speed: Float): Spec {
        val speedFactor = speed.coerceIn(0.5f, 1.5f)
        val base = when (preset) {
            Preset.NATURAL -> when (category) {
                Category.NAVIGATION -> Spec(280, EASE_OUT_QUART)
                Category.NPV -> Spec(320, EMPHASIZED_DECELERATE)
                Category.SHEETS -> Spec(300, EASE_OUT_CUBIC)
                Category.DIALOGS -> Spec(220, EASE_OUT_CUBIC)
                Category.WIDGETS -> Spec(180, STANDARD_DECELERATE)
            }
            Preset.FLUID -> when (category) {
                Category.NAVIGATION -> Spec(260, SPRING_SMOOTH)
                Category.NPV -> Spec(300, SPRING_FLUID)
                Category.SHEETS -> Spec(280, SPRING_SMOOTH)
                Category.DIALOGS -> Spec(200, EASE_OUT_QUART)
                Category.WIDGETS -> Spec(160, SPRING_QUICK)
            }
            Preset.EXPRESSIVE -> when (category) {
                Category.NAVIGATION -> Spec(300, SPRING_FLUID)
                Category.NPV -> Spec(340, SPRING_EXPRESSIVE)
                Category.SHEETS -> Spec(320, SPRING_FLUID)
                Category.DIALOGS -> Spec(240, SPRING_SMOOTH)
                Category.WIDGETS -> Spec(180, SPRING_QUICK)
            }
        }
        val intensityFactor = intensity.coerceIn(0.5f, 1.5f)
        val dur = (base.durationMs * speedFactor * intensityFactor).toLong().coerceIn(120L, 500L)
        return Spec(dur, base.interpolator)
    }
}
