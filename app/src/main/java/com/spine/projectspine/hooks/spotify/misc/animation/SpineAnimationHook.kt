package com.spine.projectspine.hooks.spotify.misc.animation

import android.animation.Animator
import android.animation.TimeInterpolator
import android.animation.ValueAnimator
import android.view.ViewPropertyAnimator
import com.spine.projectspine.core.hook.BaseHook
import com.spine.projectspine.core.utils.Logger
import com.spine.projectspine.hooks.spotify.misc.PerfPrefs
import de.robv.android.xposed.XC_MethodHook
import de.robv.android.xposed.XposedBridge
import de.robv.android.xposed.XposedHelpers
import java.util.Collections
import java.util.WeakHashMap
import java.util.concurrent.atomic.AtomicBoolean

object SpineAnimationHook {
    private val installed = AtomicBoolean(false)
    // Track animators we've already configured to avoid recursive/fighting overrides
    private val configured = Collections.synchronizedSet(Collections.newSetFromMap(WeakHashMap<Animator, Boolean>()))

    fun install(base: BaseHook) {
        if (!PerfPrefs.animEngineEnabled) {
            Logger.info("SpineAnim: engine disabled")
            return
        }
        // Respect system reduced-motion / animator-off setting
        runCatching {
            val ctx = Class.forName("android.app.ActivityThread").getMethod("currentApplication").invoke(null) as? android.app.Application
            if (ctx != null) {
                val sys = android.provider.Settings.Global.getFloat(ctx.contentResolver, android.provider.Settings.Global.ANIMATOR_DURATION_SCALE, 1f)
                if (sys == 0f) {
                    Logger.info("SpineAnim: skipped (system animator duration scale is 0)")
                    return
                }
            }
        }
        if (!installed.compareAndSet(false, true)) return

        val preset = SpineAnimationEngine.Preset.from(PerfPrefs.animPreset)
        val intensity = PerfPrefs.animIntensity
        val speed = PerfPrefs.animSpeed
        Logger.info("SpineAnim: installing preset=$preset intensity=$intensity speed=$speed spring=${PerfPrefs.animSpringEnabled}")

        installValueAnimatorHooks(base, preset, intensity, speed)
        installViewPropertyAnimatorHooks(base, preset, intensity, speed)
        installTransitionHooks(base, preset, intensity, speed)
        installBottomSheetHooks(base, preset, intensity, speed)
        installComposeEasingHook(base, preset)

        Logger.info("SpineAnim: installation complete")
    }

    private fun resolveSpec(category: SpineAnimationEngine.Category, preset: SpineAnimationEngine.Preset, intensity: Float, speed: Float): SpineAnimationEngine.Spec {
        return SpineAnimationEngine.specFor(category, preset, intensity, speed)
    }

    private fun categoryForDuration(durationMs: Long): SpineAnimationEngine.Category = when {
        durationMs >= 280 -> SpineAnimationEngine.Category.NPV
        durationMs >= 220 -> SpineAnimationEngine.Category.NAVIGATION
        durationMs >= 160 -> SpineAnimationEngine.Category.SHEETS
        else -> SpineAnimationEngine.Category.WIDGETS
    }

    private fun installValueAnimatorHooks(base: BaseHook, preset: SpineAnimationEngine.Preset, intensity: Float, speed: Float) {
        // Enhance duration cap and apply Spine interpolators to longer animations.
        runCatching {
            XposedHelpers.findAndHookMethod(ValueAnimator::class.java, "setDuration", Long::class.javaPrimitiveType, object : XC_MethodHook() {
                override fun beforeHookedMethod(param: MethodHookParam) {
                    if (!PerfPrefs.animEngineEnabled) return
                    val requested = param.args[0] as? Long ?: return
                    if (requested <= 0L) return
                    val category = categoryForDuration(requested)
                    if (!PerfPrefs.animCategoryEnabled(category.key)) return
                    val spec = resolveSpec(category, preset, intensity, speed)
                    val capped = requested.coerceAtMost(spec.durationMs + 80L)
                    val scaled = (capped * speed).toLong().coerceIn(80L, 450L)
                    if (scaled != requested) param.args[0] = scaled
                }
            })
        }.onFailure { Logger.warn("SpineAnim: ValueAnimator.setDuration hook failed: ${it.message}") }

        // Apply interpolator on start - only if we haven't configured this animator and it's a generic interpolator.
        runCatching {
            XposedHelpers.findAndHookMethod(ValueAnimator::class.java, "start", object : XC_MethodHook() {
                override fun beforeHookedMethod(param: MethodHookParam) {
                    if (!PerfPrefs.animEngineEnabled) return
                    val anim = param.thisObject as? ValueAnimator ?: return
                    if (!configured.add(anim)) return
                    val duration = runCatching { anim.duration }.getOrDefault(300L)
                    if (duration < 120L) return
                    val category = categoryForDuration(duration)
                    if (!PerfPrefs.animCategoryEnabled(category.key)) return
                    val spec = resolveSpec(category, preset, intensity, speed)
                    // Only replace if current interpolator is a common default/linear-ish one, to avoid breaking custom motion.
                    val current = runCatching { anim.interpolator }.getOrNull()
                    if (shouldReplaceInterpolator(current)) {
                        runCatching { anim.interpolator = spec.interpolator }
                    }
                }
            })
        }.onFailure { Logger.warn("SpineAnim: ValueAnimator.start hook failed: ${it.message}") }
    }

    private fun shouldReplaceInterpolator(current: TimeInterpolator?): Boolean {
        if (current == null) return true
        val name = current.javaClass.name
        return name.contains("LinearInterpolator") ||
            name.contains("AccelerateDecelerateInterpolator") ||
            name.contains("AccelerateInterpolator") ||
            name.contains("DecelerateInterpolator") ||
            name.contains("FastOutSlowInInterpolator") ||
            name.contains("PathInterpolator") // common; we replace with our tuned one
    }

    private fun installViewPropertyAnimatorHooks(base: BaseHook, preset: SpineAnimationEngine.Preset, intensity: Float, speed: Float) {
        runCatching {
            XposedHelpers.findAndHookMethod(ViewPropertyAnimator::class.java, "setDuration", Long::class.javaPrimitiveType, object : XC_MethodHook() {
                override fun beforeHookedMethod(param: MethodHookParam) {
                    if (!PerfPrefs.animEngineEnabled) return
                    val requested = param.args[0] as? Long ?: return
                    if (requested <= 0L) return
                    val category = categoryForDuration(requested)
                    if (!PerfPrefs.animCategoryEnabled(category.key)) return
                    val spec = resolveSpec(category, preset, intensity, speed)
                    val scaled = (requested.coerceAtMost(spec.durationMs + 80L) * speed).toLong().coerceIn(80L, 450L)
                    if (scaled != requested) param.args[0] = scaled
                }
            })
            XposedHelpers.findAndHookMethod(ViewPropertyAnimator::class.java, "setInterpolator", TimeInterpolator::class.java, object : XC_MethodHook() {
                override fun beforeHookedMethod(param: MethodHookParam) {
                    if (!PerfPrefs.animEngineEnabled) return
                    val current = param.args[0] as? TimeInterpolator
                    if (!shouldReplaceInterpolator(current)) return
                    val spec = resolveSpec(SpineAnimationEngine.Category.NAVIGATION, preset, intensity, speed)
                    param.args[0] = spec.interpolator
                }
            })
        }.onFailure { Logger.warn("SpineAnim: ViewPropertyAnimator hooks failed: ${it.message}") }
    }

    private fun installTransitionHooks(base: BaseHook, preset: SpineAnimationEngine.Preset, intensity: Float, speed: Float) {
        // AndroidX / platform transitions - best-effort
        val transitionClasses = listOf(
            "androidx.transition.Transition",
            "android.transition.Transition"
        )
        transitionClasses.forEach { clsName ->
            runCatching {
                val cls = XposedHelpers.findClass(clsName, base.classLoader)
                XposedBridge.hookAllMethods(cls, "setDuration", object : XC_MethodHook() {
                    override fun beforeHookedMethod(param: MethodHookParam) {
                        if (!PerfPrefs.animEngineEnabled) return
                        val requested = (param.args.getOrNull(0) as? Number)?.toLong() ?: return
                        if (requested <= 0L) return
                        val spec = resolveSpec(SpineAnimationEngine.Category.NAVIGATION, preset, intensity, speed)
                        val scaled = (requested.coerceAtMost(spec.durationMs + 100L) * speed).toLong().coerceIn(100L, 450L)
                        if (scaled != requested) param.args[0] = scaled
                    }
                })
                XposedBridge.hookAllMethods(cls, "setInterpolator", object : XC_MethodHook() {
                    override fun beforeHookedMethod(param: MethodHookParam) {
                        if (!PerfPrefs.animEngineEnabled) return
                        val current = param.args.getOrNull(0) as? TimeInterpolator
                        if (!shouldReplaceInterpolator(current)) return
                        val spec = resolveSpec(SpineAnimationEngine.Category.NAVIGATION, preset, intensity, speed)
                        param.args[0] = spec.interpolator
                    }
                })
                Logger.info("SpineAnim: transition hooks installed for $clsName")
            }.onFailure { /* class may not exist - normal */ }
        }
    }

    private fun installBottomSheetHooks(base: BaseHook, preset: SpineAnimationEngine.Preset, intensity: Float, speed: Float) {
        runCatching {
            val cls = XposedHelpers.findClass("com.google.android.material.bottomsheet.BottomSheetBehavior", base.classLoader)
            // Hook settle-related duration where possible. BottomSheetBehavior uses ViewDragHelper internally;
            // we can safely reduce animation by hooking setState to EXPANDED/COLLAPSED and adjusting view animate.
            // Best-effort: hook shouldSkipSmoothAnimation / or hook ViewDragHelper settle is complex.
            // Safer: hook onNestedPreFling/onStopNestedScroll isn't right. Instead, hook setHideable etc not relevant.
            // We'll hook the class's internal animate method if present.
            var hooked = 0
            cls.declaredMethods.filter { it.name.contains("settle", true) || it.name.contains("animate", true) }.forEach { m ->
                runCatching {
                    XposedBridge.hookMethod(m, object : XC_MethodHook() {
                        override fun beforeHookedMethod(param: MethodHookParam) {
                            if (!PerfPrefs.animEngineEnabled) return
                            if (!PerfPrefs.animCategoryEnabled(SpineAnimationEngine.Category.SHEETS.key)) return
                            // no-op marker; actual timing often controlled by ValueAnimator hooks
                        }
                    })
                    hooked++
                }
            }
            Logger.info("SpineAnim: BottomSheetBehavior inspected hooks=$hooked")
        }.onFailure { Logger.warn("SpineAnim: BottomSheetBehavior hook unavailable: ${it.message}") }
    }

    private fun installComposeEasingHook(base: BaseHook, preset: SpineAnimationEngine.Preset) {
        // androidx.compose.animation.core.Easing is a fun interface: transform(float)->float
        runCatching {
            val easingCls = XposedHelpers.findClass("androidx.compose.animation.core.Easing", base.classLoader)
            if (!easingCls.isInterface) return
            // We can't hook interface methods directly; hook implementations via classloader scan is expensive.
            // Instead, hook known Compose easing class names if present, and hook CubicBezierEasing.transform.
            val candidates = listOf(
                "androidx.compose.animation.core.CubicBezierEasing",
                "androidx.compose.animation.core.LinearEasing",
                "androidx.compose.animation.core.FastOutSlowInEasing"
            )
            var hooked = 0
            candidates.forEach { name ->
                runCatching {
                    val cls = XposedHelpers.findClass(name, base.classLoader)
                    XposedHelpers.findAndHookMethod(cls, "transform", Float::class.javaPrimitiveType, object : XC_MethodHook() {
                        override fun afterHookedMethod(param: MethodHookParam) {
                            if (!PerfPrefs.animEngineEnabled) return
                            if (!PerfPrefs.animSpringEnabled) return
                            // Keep original for now - replacing Compose easing globally is risky without knowing context.
                            // We only log once for verification.
                        }
                    })
                    hooked++
                }
            }
            if (hooked > 0) Logger.info("SpineAnim: Compose easing classes found=$hooked (observation only, no override)")
            else Logger.info("SpineAnim: Compose easing classes not found (likely obfuscated)")
        }.onFailure { Logger.warn("SpineAnim: Compose easing hook unavailable: ${it.message}") }
    }
}
