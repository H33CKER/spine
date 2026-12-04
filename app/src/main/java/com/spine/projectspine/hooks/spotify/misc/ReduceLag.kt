package com.spine.projectspine.hooks.spotify.misc

import android.animation.ValueAnimator
import android.graphics.BitmapFactory
import android.graphics.Rect
import android.os.SystemClock
import com.spine.projectspine.core.hook.BaseHook
import com.spine.projectspine.core.utils.Logger
import com.spine.projectspine.hooks.spotify.misc.animation.SpineAnimationHook
import de.robv.android.xposed.XC_MethodHook
import de.robv.android.xposed.XC_MethodReplacement
import de.robv.android.xposed.XposedBridge
import de.robv.android.xposed.XposedHelpers
import java.io.InputStream
import java.lang.reflect.Member

/**
 * Performance hooks for Spotify. Toggles read from module SharedPreferences (best-effort via XSharedPreferences).
 * Diagnostic logs are gated by diagnostics pref.
 */
private object PerfConfig {
    const val ANIMATION_DURATION_SCALE = 0.85f
}

private inline fun perfLog(msg: String) {
    if (PerfPrefs.diagnosticsEnabled) Logger.info("Perf: $msg")
}

private inline fun perfWarn(msg: String) {
    if (PerfPrefs.diagnosticsEnabled) Logger.warn("Perf: $msg")
}

fun BaseHook.reduceLag() {
    PerfPrefs.reload()
    Logger.enabled = PerfPrefs.diagnosticsEnabled
    if (PerfPrefs.suppressSpotifyLogs) suppressSpotifyLogs()
    if (PerfPrefs.replaceSpotifyUi) replaceSpotifyUiWithSpine()
    if (PerfPrefs.canvasProbe) disableCanvasRemoteConfig()
    if (PerfPrefs.animScaleEnabled) optimizeAnimations()
    SpineAnimationHook.install(this)
    if (PerfPrefs.rvItemAnimOff) optimizeScrolling()
    if (PerfPrefs.bitmapDownsample) reduceImageDecodeQuality()
    if (PerfPrefs.eventSenderNoop) reduceStartupOverhead()
    if (PerfPrefs.imageDedupeEnabled || PerfPrefs.diagnosticsEnabled) optimizeImagePipeline()
    if (PerfPrefs.diagnosticsEnabled) instrumentPlayback()
}

private fun BaseHook.disableCanvasRemoteConfig() {
    runCatching {
        val methods = ::canvasEnabledPropertyFingerprints.dexMethodList
        val hookedMembers = mutableSetOf<Member>()
        var hooked = 0

        fun hookBooleanMember(member: Member) {
            if (!hookedMembers.add(member)) return
            val returnType = (member as? java.lang.reflect.Method)?.returnType ?: return
            if (returnType != Boolean::class.javaPrimitiveType && returnType != Boolean::class.javaObjectType) return
            runCatching {
                XposedBridge.hookMethod(member, XC_MethodReplacement.returnConstant(false))
                hooked++
            }.onFailure { err -> perfWarn("canvas hook failed ${member.name}: ${err.message}") }
        }

        methods.forEach { dexMethod ->
            runCatching {
                val member = dexMethod.toMember()
                val returnType = (member as? java.lang.reflect.Method)?.returnType
                if (returnType == Boolean::class.javaPrimitiveType || returnType == Boolean::class.javaObjectType) {
                    hookBooleanMember(member)
                } else {
                    val declaring = member.declaringClass
                    declaring.declaredMethods.filter { it.parameterCount == 0 }.forEach { hookBooleanMember(it) }
                    val rt = (member as? java.lang.reflect.Method)?.returnType
                    if (rt != null && rt != Void.TYPE && rt != Boolean::class.javaPrimitiveType) {
                        runCatching {
                            rt.declaredMethods.filter { it.parameterCount == 0 }.forEach { hookBooleanMember(it) }
                        }
                    }
                }
            }.onFailure { err -> perfWarn("canvas fingerprint processing failed ${dexMethod.name}: ${err.message}") }
        }
        perfLog("canvas remote-config probe: hooked=$hooked matches=${methods.size}")
    }.onFailure { err -> perfWarn("canvas remote-config probe failed: ${err.message}") }
}

private fun optimizeAnimations() {
    runCatching {
        val ctx = runCatching {
            Class.forName("android.app.ActivityThread").getMethod("currentApplication").invoke(null) as? android.app.Application
        }.getOrNull()
        val sysScale = if (ctx != null) {
            android.provider.Settings.Global.getFloat(ctx.contentResolver, android.provider.Settings.Global.ANIMATOR_DURATION_SCALE, 1f)
        } else 1f
        if (sysScale == 0f) {
            perfLog("animation scale skipped: system animator duration scale is 0 (reduced motion)")
            return
        }
        val method = ValueAnimator::class.java.getDeclaredMethod("setDurationScale", Float::class.javaPrimitiveType)
        method.isAccessible = true
        method.invoke(null, PerfPrefs.animScale)
        perfLog("animation duration scale=${PerfPrefs.animScale} (sys=$sysScale)")
    }.onFailure { err -> perfWarn("animation scale unavailable: ${err.message}") }
}

private fun BaseHook.optimizeScrolling() {
    runCatching {
        val recyclerViewClass = XposedHelpers.findClass("androidx.recyclerview.widget.RecyclerView", classLoader)
        XposedBridge.hookAllMethods(recyclerViewClass, "setItemAnimator", object : XC_MethodHook() {
            override fun beforeHookedMethod(param: MethodHookParam) { param.args[0] = null }
        })
        XposedHelpers.findAndHookMethod(recyclerViewClass, "onAttachedToWindow", object : XC_MethodHook() {
            override fun afterHookedMethod(param: MethodHookParam) {
                runCatching { XposedHelpers.callMethod(param.thisObject, "setItemAnimator", null) }
            }
        })
        perfLog("RecyclerView itemAnimator disabled (best-effort; Spotify is mostly Compose)")
    }.onFailure { err -> perfWarn("RecyclerView optimization unavailable: ${err.message}") }
}

private fun reduceImageDecodeQuality() {
    // Disabled by default: global BitmapFactory downsampling degrades quality.
    val sampleSize = 2
    val minBytesForDownsample = 24 * 1024
    fun downsample(opts: BitmapFactory.Options?) {
        if (opts == null || opts.inJustDecodeBounds) return
        if (opts.inSampleSize < sampleSize) opts.inSampleSize = sampleSize
    }
    runCatching {
        XposedHelpers.findAndHookMethod(
            BitmapFactory::class.java, "decodeByteArray",
            ByteArray::class.java, Int::class.javaPrimitiveType, Int::class.javaPrimitiveType, BitmapFactory.Options::class.java,
            object : XC_MethodHook() {
                override fun beforeHookedMethod(param: MethodHookParam) {
                    val length = param.args[2] as? Int ?: return
                    if (length < minBytesForDownsample) return
                    val opts = param.args[3] as? BitmapFactory.Options
                    if (opts == null) param.args[3] = BitmapFactory.Options().apply { inSampleSize = sampleSize }
                    else downsample(opts)
                }
            }
        )
        XposedHelpers.findAndHookMethod(
            BitmapFactory::class.java, "decodeStream",
            InputStream::class.java, Rect::class.java, BitmapFactory.Options::class.java,
            object : XC_MethodHook() {
                override fun beforeHookedMethod(param: MethodHookParam) {
                    val opts = param.args[2] as? BitmapFactory.Options
                    if (opts == null) param.args[2] = BitmapFactory.Options().apply { inSampleSize = sampleSize }
                    else downsample(opts)
                }
            }
        )
        perfLog("global BitmapFactory downsampling enabled (quality tradeoff)")
    }.onFailure { err -> perfWarn("BitmapFactory downsampling failed: ${err.message}") }
}

private fun BaseHook.reduceStartupOverhead() {
    // Disabled by default: limited coverage and unproven benefit on this build.
    val targets = listOf(
        "com.spotify.eventsender.corebridge.EventSenderCoreBridgeImpl",
        "com.spotify.eventsender.eventsender.EventSenderDatabase_Impl",
    )
    targets.forEach { className ->
        runCatching {
            val clazz = XposedHelpers.findClass(className, classLoader)
            var hooked = 0
            clazz.declaredMethods.forEach { method ->
                val replacement: XC_MethodReplacement? = when (method.returnType) {
                    Void.TYPE -> XC_MethodReplacement.DO_NOTHING
                    Boolean::class.javaPrimitiveType, Boolean::class.javaObjectType -> XC_MethodReplacement.returnConstant(true)
                    Int::class.javaPrimitiveType -> XC_MethodReplacement.returnConstant(0)
                    Long::class.javaPrimitiveType -> XC_MethodReplacement.returnConstant(0L)
                    else -> null
                }
                if (replacement != null) {
                    runCatching { XposedBridge.hookMethod(method, replacement); hooked++ }
                }
            }
            perfLog("startup-overhead hook $className hooked=$hooked")
        }.onFailure { err -> perfWarn("startup-overhead unavailable $className: ${err.message}") }
    }
}


private fun BaseHook.replaceSpotifyUiWithSpine() {
    val candidates = listOf(
        "com.spotify.music.MainActivity",
        "com.spotify.music.SpotifyMainActivity",
        "com.spotify.startup.app.MainActivity"
    )
    var hooked = 0
    val redirect = object : XC_MethodHook() {
        override fun afterHookedMethod(param: MethodHookParam) {
            if (!PerfPrefs.replaceSpotifyUi) return
            val act = param.thisObject as? android.app.Activity ?: return
            if (act.intent?.getBooleanExtra("spine_replaced", false) == true) return
            runCatching {
                val i = android.content.Intent().setClassName("com.spine.projectspine", "com.spine.projectspine.ui.SpinePlayerActivity")
                i.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                i.putExtra("spine_replaced", true)
                act.startActivity(i)
                act.finish()
            }.onFailure { err -> Logger.warn("SpineUI: redirect failed: ${err.message}") }
        }
    }
    candidates.forEach { name ->
        runCatching {
            val cls = XposedHelpers.findClass(name, classLoader)
            XposedHelpers.findAndHookMethod(cls, "onCreate", android.os.Bundle::class.java, redirect)
            hooked++
        }
    }
    // Fallback: catch any Spotify UI activity and replace with Spine UI.
    runCatching {
        XposedHelpers.findAndHookMethod(android.app.Activity::class.java, "onCreate", android.os.Bundle::class.java, object : XC_MethodHook() {
            override fun afterHookedMethod(param: MethodHookParam) {
                if (!PerfPrefs.replaceSpotifyUi) return
                val act = param.thisObject as? android.app.Activity ?: return
                val pkg = act.packageName ?: return
                if (pkg != "com.spotify.music") return
                if (act.intent?.getBooleanExtra("spine_replaced", false) == true) return
                val name = act.javaClass.name
                // Don't redirect internal non-UI/service-related activities if any; keep it broad for UI.
                if (name.contains("Service") || name.contains("Receiver")) return
                runCatching {
                    val i = android.content.Intent().setClassName("com.spine.projectspine", "com.spine.projectspine.ui.SpinePlayerActivity")
                    i.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK or android.content.Intent.FLAG_ACTIVITY_CLEAR_TOP or android.content.Intent.FLAG_ACTIVITY_SINGLE_TOP)
                    i.putExtra("spine_replaced", true)
                    act.startActivity(i)
                    act.finish()
                }.onFailure { err -> Logger.warn("SpineUI: redirect failed: ${err.message}") }
            }
        })
        hooked++
    }
    if (hooked > 0) perfLog("SpineUI: redirect installed hooked=$hooked") else Logger.warn("SpineUI: no MainActivity class hooked")
}

private fun BaseHook.suppressSpotifyLogs() {
    runCatching {
        val logCls = Class.forName("android.util.Log")
        val suppress = object : XC_MethodReplacement() {
            override fun replaceHookedMethod(param: MethodHookParam): Any? {
                val tag = param.args.getOrNull(0) as? String
                if (tag == "ProjectSpine") return XposedBridge.invokeOriginalMethod(param.method, param.thisObject, param.args)
                return 0
            }
        }
        listOf("v", "d", "i").forEach { name ->
            runCatching { XposedHelpers.findAndHookMethod(logCls, name, String::class.java, String::class.java, suppress) }
            runCatching { XposedHelpers.findAndHookMethod(logCls, name, String::class.java, String::class.java, Throwable::class.java, suppress) }
        }
        runCatching {
            XposedHelpers.findAndHookMethod(logCls, "println", Int::class.javaPrimitiveType, String::class.java, String::class.java, object : XC_MethodHook() {
                override fun beforeHookedMethod(param: MethodHookParam) {
                    val tag = param.args.getOrNull(1) as? String
                    if (tag == "ProjectSpine") return
                    val priority = param.args.getOrNull(0) as? Int ?: return
                    if (priority <= 4) param.result = 0 // VERBOSE/DEBUG/INFO
                }
            })
        }
        perfLog("Spotify verbose/debug/info log suppression installed")
    }.onFailure { err -> perfWarn("Spotify log suppression failed: ${err.message}") }
}

private fun instrumentPlayback() {
    runCatching {
        val tc = Class.forName("android.media.session.MediaController\$TransportControls")
        val methods = listOf("play", "pause", "skipToNext", "skipToPrevious", "seekTo", "stop")
        methods.forEach { name ->
            runCatching {
                XposedBridge.hookAllMethods(tc, name, object : XC_MethodHook() {
                    override fun beforeHookedMethod(param: MethodHookParam) {
                        param.setObjectExtra("spine_t0", SystemClock.elapsedRealtime())
                    }
                    override fun afterHookedMethod(param: MethodHookParam) {
                        val t0 = param.getObjectExtra("spine_t0") as? Long ?: return
                        perfLog("playback-cmd ${param.method.name} dispatch_ms=${SystemClock.elapsedRealtime() - t0}")
                    }
                })
            }
        }
        // Also observe playback state/metadata callbacks for command-to-state timing
        runCatching {
            val hookedCallbackClasses = java.util.Collections.synchronizedSet(mutableSetOf<Class<*>>())
            val mc = Class.forName("android.media.session.MediaController")
            XposedBridge.hookAllMethods(mc, "registerCallback", object : XC_MethodHook() {
                override fun beforeHookedMethod(param: MethodHookParam) {
                    val cb = param.args.getOrNull(0) ?: return
                    val cbCls = cb.javaClass
                    if (!hookedCallbackClasses.add(cbCls)) return
                    runCatching {
                        XposedHelpers.findAndHookMethod(cbCls, "onPlaybackStateChanged", android.media.session.PlaybackState::class.java, object : XC_MethodHook() {
                            override fun afterHookedMethod(p: MethodHookParam) {
                                val st = (p.args.getOrNull(0) as? android.media.session.PlaybackState)?.state
                                perfLog("playback-state state=$st t=${SystemClock.elapsedRealtime()}")
                            }
                        })
                    }
                    runCatching {
                        XposedHelpers.findAndHookMethod(cbCls, "onMetadataChanged", android.media.MediaMetadata::class.java, object : XC_MethodHook() {
                            override fun afterHookedMethod(p: MethodHookParam) {
                                val title = (p.args.getOrNull(0) as? android.media.MediaMetadata)?.getString(android.media.MediaMetadata.METADATA_KEY_TITLE)
                                perfLog("playback-metadata title=${title ?: "?"} t=${SystemClock.elapsedRealtime()}")
                            }
                        })
                    }
                }
            })
            perfLog("playback state/metadata callback instrumentation installed")
        }.onFailure { err -> perfWarn("playback callback instrumentation unavailable: ${err.message}") }

        perfLog("playback instrumentation installed (TransportControls)")
    }.onFailure { err -> perfWarn("playback instrumentation unavailable: ${err.message}") }
}


private object ImageDedupeStats {
    @Volatile var totalCalls = 0
    @Volatile var nullSourceCalls = 0
    @Volatile var changedCalls = 0
    @Volatile var duplicateCandidates = 0
    @Volatile var skippedCalls = 0
    @Volatile var proceededCalls = 0
    val bySignature = java.util.concurrent.ConcurrentHashMap<String, Int>()
    fun snapshot(): String =
        "total=$totalCalls null=$nullSourceCalls changed=$changedCalls dupCandidates=$duplicateCandidates skipped=$skippedCalls proceeded=$proceededCalls sigs=$bySignature"
    fun reset() { totalCalls=0; nullSourceCalls=0; changedCalls=0; duplicateCandidates=0; skippedCalls=0; proceededCalls=0; bySignature.clear() }
}

private fun BaseHook.optimizeImagePipeline() {
    runCatching {
        val clazz = XposedHelpers.findClass("com.spotify.encore.image.EncoreImageView", classLoader)
        val lastSource = java.util.Collections.synchronizedMap(java.util.WeakHashMap<Any, Any?>())
        ImageDedupeStats.reset()

        XposedBridge.hookAllMethods(clazz, "setSource", object : XC_MethodHook() {
            override fun beforeHookedMethod(param: MethodHookParam) {
                val view = param.thisObject ?: return
                val newSource = param.args.getOrNull(0)
                val sig = when (val m = param.method) {
                    is java.lang.reflect.Method -> m.parameterTypes.joinToString(",") { it.simpleName }
                    is java.lang.reflect.Constructor<*> -> m.parameterTypes.joinToString(",") { it.simpleName }
                    else -> "unknown"
                }
                ImageDedupeStats.bySignature.compute(sig) { _, v -> (v ?: 0) + 1 }
                ImageDedupeStats.totalCalls++

                if (newSource == null) {
                    ImageDedupeStats.nullSourceCalls++
                    return
                }

                val prev = lastSource[view]
                if (prev != null && newSource == prev) {
                    ImageDedupeStats.duplicateCandidates++
                    // Only skip if dedupe is enabled; diagnostics can still count candidates.
                    if (PerfPrefs.imageDedupeEnabled) {
                        param.setObjectExtra("spine_dedupe_skip", true)
                        param.result = null
                        ImageDedupeStats.skippedCalls++
                    }
                }

                if (ImageDedupeStats.totalCalls % 10 == 0 && PerfPrefs.diagnosticsEnabled) {
                    perfLog("image-dedupe-stats ${ImageDedupeStats.snapshot()}")
                }
            }

            override fun afterHookedMethod(param: MethodHookParam) {
                if (param.getObjectExtra("spine_dedupe_skip") == true) return
                val view = param.thisObject ?: return
                val newSource = param.args.getOrNull(0)
                val prev = lastSource[view]
                if (newSource != prev) ImageDedupeStats.changedCalls++ else if (newSource != null) ImageDedupeStats.changedCalls++ // same non-null went through (dedupe off)
                lastSource[view] = newSource
                ImageDedupeStats.proceededCalls++
            }
        })
        perfLog("image pipeline: EncoreImageView.setSource instrumented+dedupe installed")
    }.onFailure { err -> Logger.warn("Perf: image pipeline dedupe unavailable: ${err.message}") }
}



