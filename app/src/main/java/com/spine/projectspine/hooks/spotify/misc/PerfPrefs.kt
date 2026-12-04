package com.spine.projectspine.hooks.spotify.misc

import com.spine.projectspine.BuildConfig
import de.robv.android.xposed.XSharedPreferences

object PerfPrefs {
    private val prefs: XSharedPreferences? by lazy {
        runCatching {
            XSharedPreferences(BuildConfig.APPLICATION_ID, "spine_perf").also { it.reload() }
        }.getOrNull()
    }

    private fun bool(key: String, default: Boolean): Boolean =
        runCatching { prefs?.getBoolean(key, default) ?: default }.getOrDefault(default)

    fun reload() { runCatching { prefs?.reload() } }

    private fun propBool(name: String): Boolean? = runCatching {
        val cls = Class.forName("android.os.SystemProperties")
        val m = cls.getMethod("get", String::class.java, String::class.java)
        val v = m.invoke(null, name, "") as String
        when (v.lowercase()) {
            "1", "true", "on" -> true
            "0", "false", "off" -> false
            else -> null
        }
    }.getOrNull()

    private fun propFloat(name: String): Float? = runCatching {
        val cls = Class.forName("android.os.SystemProperties")
        val m = cls.getMethod("get", String::class.java, String::class.java)
        val v = m.invoke(null, name, "") as String
        v.toFloatOrNull()
    }.getOrNull()

    val profile: String get() = runCatching {
        val cls = Class.forName("android.os.SystemProperties")
        val m = cls.getMethod("get", String::class.java, String::class.java)
        (m.invoke(null, "debug.spine.profile", "") as String).ifBlank { prefs?.getString("profile", "balanced") ?: "balanced" }
    }.getOrDefault(prefs?.getString("profile", "balanced") ?: "balanced")

    private fun defaultFor(key: String): Boolean = when (profile.lowercase()) {
        "performance" -> when (key) {
            "anim_scale_enabled", "rv_item_anim_off", "canvas_probe" -> true
            "diagnostics" -> false
            "image_dedupe" -> false
            "bitmap_downsample", "eventsender_noop" -> false // keep quality/reliability defaults
            else -> false
        }
        "battery", "battery_saver", "batterysaver" -> when (key) {
            "anim_scale_enabled", "rv_item_anim_off", "canvas_probe" -> true
            "image_dedupe" -> false
            "diagnostics" -> false
            "bitmap_downsample", "eventsender_noop" -> false
            else -> false
        }
        else -> when (key) { // balanced
            "anim_scale_enabled", "rv_item_anim_off", "canvas_probe" -> true
            "diagnostics" -> false
            "image_dedupe" -> false
            "bitmap_downsample", "eventsender_noop" -> false
            else -> false
        }
    }

    val diagnosticsEnabled: Boolean get() = propBool("debug.spine.diagnostics") ?: bool("diagnostics", defaultFor("diagnostics"))
    val animScaleEnabled: Boolean get() = propBool("debug.spine.anim_scale_enabled") ?: bool("anim_scale_enabled", defaultFor("anim_scale_enabled"))
    val animScale: Float get() = propFloat("debug.spine.anim_scale") ?: when (profile.lowercase()) {
        "performance" -> 0.80f
        "battery", "battery_saver", "batterysaver" -> 1.0f
        else -> 0.85f
    }
    val animMaxDurationMs: Long get() = propFloat("debug.spine.anim_max_ms")?.toLong() ?: when (profile.lowercase()) {
        "performance" -> 250L
        "battery", "battery_saver", "batterysaver" -> 400L
        else -> 300L
    }
    val rvItemAnimOff: Boolean get() = propBool("debug.spine.rv_item_anim_off") ?: bool("rv_item_anim_off", defaultFor("rv_item_anim_off"))
    val canvasProbe: Boolean get() = propBool("debug.spine.canvas_probe") ?: bool("canvas_probe", defaultFor("canvas_probe"))
    val bitmapDownsample: Boolean get() = propBool("debug.spine.bitmap_downsample") ?: bool("bitmap_downsample", defaultFor("bitmap_downsample"))
    val eventSenderNoop: Boolean get() = propBool("debug.spine.eventsender_noop") ?: bool("eventsender_noop", defaultFor("eventsender_noop"))
    val imageDedupeEnabled: Boolean get() = propBool("debug.spine.image_dedupe") ?: bool("image_dedupe", defaultFor("image_dedupe"))

    // Animation engine (v0.6.0)
    val animEngineEnabled: Boolean get() = propBool("debug.spine.anim_engine") ?: bool("anim_engine_enabled", true)
    val animPreset: String get() = runCatching {
        val cls = Class.forName("android.os.SystemProperties")
        val m = cls.getMethod("get", String::class.java, String::class.java)
        (m.invoke(null, "debug.spine.anim_preset", "") as String).ifBlank { prefs?.getString("anim_preset", "natural") ?: "natural" }
    }.getOrDefault(prefs?.getString("anim_preset", "natural") ?: "natural")
    val animIntensity: Float get() = propFloat("debug.spine.anim_intensity") ?: runCatching { prefs?.getFloat("anim_intensity", 1.0f) ?: 1.0f }.getOrDefault(1.0f)
    val animSpeed: Float get() = propFloat("debug.spine.anim_speed") ?: runCatching { prefs?.getFloat("anim_speed", 1.0f) ?: 1.0f }.getOrDefault(1.0f)
    val animSpringEnabled: Boolean get() = propBool("debug.spine.anim_spring") ?: bool("anim_spring", true)
    fun animCategoryEnabled(key: String): Boolean = propBool("debug.spine.$key") ?: bool(key, true)

    val suppressSpotifyLogs: Boolean get() = propBool("debug.spine.suppress_logs") ?: bool("suppress_spotify_logs", true)
    val replaceSpotifyUi: Boolean get() = propBool("debug.spine.replace_ui") ?: bool("replace_spotify_ui", true)
}
