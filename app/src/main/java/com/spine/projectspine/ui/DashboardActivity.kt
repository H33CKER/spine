package com.spine.projectspine.ui

import android.app.Activity
import android.content.Context
import android.os.Bundle
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Switch
import android.widget.TextView
import android.widget.Button
import android.view.ViewGroup
import android.graphics.Typeface

class DashboardActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val prefs = getSharedPreferences("spine_perf", Context.MODE_PRIVATE)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            val pad = (16 * resources.displayMetrics.density).toInt()
            setPadding(pad, pad, pad, pad)
        }

        fun title(t: String) = TextView(this).apply {
            text = t; textSize = 20f; setTypeface(typeface, Typeface.BOLD)
        }
        fun section(t: String) = TextView(this).apply {
            text = t; textSize = 16f; setTypeface(typeface, Typeface.BOLD)
            setPadding(0, (16 * resources.displayMetrics.density).toInt(), 0, (8 * resources.displayMetrics.density).toInt())
        }
        fun body(text: String) = TextView(this).apply { this.text = text; textSize = 14f }
        fun toggle(label: String, key: String, default: Boolean, desc: String) = Switch(this).apply {
            text = "$label\n$desc"
            isChecked = prefs.getBoolean(key, default)
            setOnCheckedChangeListener { _, checked -> prefs.edit().putBoolean(key, checked).apply() }
            setPadding(0, (8 * resources.displayMetrics.density).toInt(), 0, (8 * resources.displayMetrics.density).toInt())
        }

        fun currentProfile() = prefs.getString("profile", "balanced") ?: "balanced"

        root.addView(title("Project Spine — 0.6.0"))
        root.addView(body("Module: com.spine.projectspine"))
        root.addView(body("Target: com.spotify.music 9.2.4.2659 (verified build)"))
        root.addView(body("Diagnostics: logcat tag ProjectSpine / prefix Perf: / SpineAnim:"))

        val profileView = body("Active profile: ${currentProfile()}")
        root.addView(profileView)
        root.addView(Button(this).apply {
            text = "Cycle profile (Balanced/Performance/Battery Saver)"
            setOnClickListener {
                val next = when (currentProfile()) {
                    "balanced" -> "performance"
                    "performance" -> "battery_saver"
                    else -> "balanced"
                }
                prefs.edit().putString("profile", next).apply()
                profileView.text = "Active profile: $next (restart Spotify to apply)"
            }
        })
        root.addView(Button(this).apply {
            text = "Force stop Spotify"
            setOnClickListener {
                val ok = runCatching {
                    val p = Runtime.getRuntime().exec(arrayOf("su", "-c", "am force-stop com.spotify.music"))
                    p.waitFor() == 0
                }.getOrDefault(false)
                android.widget.Toast.makeText(this@DashboardActivity, if (ok) "Spotify force-stopped" else "Force stop failed (needs root/su)", android.widget.Toast.LENGTH_SHORT).show()
            }
        })
        root.addView(Button(this).apply {
            text = "Open Spine Player (Material 3 Compose UI)"
            setOnClickListener {
                runCatching {
                    startActivity(android.content.Intent(this@DashboardActivity, SpinePlayerActivity::class.java))
                }.onFailure {
                    android.widget.Toast.makeText(this@DashboardActivity, "Failed to open: ${it.message}", android.widget.Toast.LENGTH_SHORT).show()
                }
            }
        })
        root.addView(toggle("Replace Spotify UI with Spine Player", "replace_spotify_ui", true, "When Spotify opens, redirect MainActivity to Spine Player UI (fail-safe, toggleable)."))
        root.addView(Button(this).apply {
            text = "Grant notification access (for song/album metadata)"
            setOnClickListener {
                runCatching { startActivity(android.content.Intent("android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS")) }
            }
        })

        // Animation engine section
        root.addView(section("Animation Engine (Spine 0.6.0)"))
        root.addView(body("Custom animation specs replace/co-tune framework animations where safely hookable. Presets change actual specs, not just a global multiplier."))
        val presetView = body("Preset: ${prefs.getString("anim_preset", "natural")}")
        root.addView(presetView)
        root.addView(Button(this).apply {
            text = "Cycle preset (Natural / Fluid / Expressive)"
            setOnClickListener {
                val cur = prefs.getString("anim_preset", "natural") ?: "natural"
                val next = when (cur) { "natural" -> "fluid"; "fluid" -> "expressive"; else -> "natural" }
                prefs.edit().putString("anim_preset", next).apply()
                presetView.text = "Preset: $next (restart Spotify to apply)"
            }
        })
        val intensity = prefs.getFloat("anim_intensity", 1.0f)
        val speed = prefs.getFloat("anim_speed", 1.0f)
        val intensityView = body("Intensity: $intensity (0.5 subtle — 1.5 strong)")
        val speedView = body("Speed: $speed (0.5 slower — 1.5 faster)")
        root.addView(intensityView)
        root.addView(speedView)
        root.addView(Button(this).apply {
            text = "Cycle intensity (0.75 / 1.0 / 1.25)"
            setOnClickListener {
                val cur = prefs.getFloat("anim_intensity", 1.0f)
                val next = when { cur < 0.9f -> 1.0f; cur < 1.15f -> 1.25f; else -> 0.75f }
                prefs.edit().putFloat("anim_intensity", next).apply()
                intensityView.text = "Intensity: $next (restart Spotify to apply)"
            }
        })
        root.addView(Button(this).apply {
            text = "Cycle speed (0.85 / 1.0 / 1.15)"
            setOnClickListener {
                val cur = prefs.getFloat("anim_speed", 1.0f)
                val next = when { cur < 0.95f -> 1.0f; cur < 1.1f -> 1.15f; else -> 0.85f }
                prefs.edit().putFloat("anim_speed", next).apply()
                speedView.text = "Speed: $next (restart Spotify to apply)"
            }
        })
        root.addView(toggle("Enable custom animations", "anim_engine_enabled", true, "Master toggle for Spine animation engine. Off = Spotify defaults."))
        root.addView(toggle("Spring-based motion", "anim_spring", true, "Use damped spring interpolators in Fluid/Expressive where appropriate."))
        root.addView(toggle("Navigation transitions", "anim_nav", true, "Screen/transition duration+easing tuning."))
        root.addView(toggle("NPV/mini-player transitions", "anim_npv", true, "Now Playing expand/collapse and playback UI timing."))
        root.addView(toggle("Sheets/dialogs", "anim_sheets", true, "Bottom sheets/dialog transitions."))
        root.addView(toggle("Widget/micro-interactions", "anim_widgets", true, "Small UI animations and feedback."))
        root.addView(Button(this).apply {
            text = "Restore Spotify default animations"
            setOnClickListener {
                prefs.edit().putBoolean("anim_engine_enabled", false).putBoolean("anim_scale_enabled", false).apply()
                body("Defaults restored (restart Spotify).").also { root.addView(it) }
            }
        })

        root.addView(section("Performance optimizations"))
        root.addView(toggle("Diagnostics logs", "diagnostics", false, "Module Perf:/SpineAnim info logs. Off by default to reduce noise."))
        root.addView(toggle("Animation scale (ValueAnimator durationScale)", "anim_scale_enabled", true, "Global ValueAnimator scale by profile; complements engine."))
        root.addView(toggle("RecyclerView itemAnimator off", "rv_item_anim_off", true, "Best-effort; Spotify is mostly Compose."))
        root.addView(toggle("Canvas remote-config probe", "canvas_probe", true, "Safe probe; no hookable boolean getter found on 9.2.4.2659."))
        root.addView(toggle("Image dedupe (unverified)", "image_dedupe", false, "EncoreImageView.setSource dedupe; not proven on playlist scroll."))
        root.addView(toggle("Global Bitmap downsample (quality loss)", "bitmap_downsample", false, "Disabled by default."))
        root.addView(toggle("EventSender no-op (risky/limited)", "eventsender_noop", false, "Disabled by default."))
        root.addView(toggle("Suppress Spotify verbose/debug/info logs", "suppress_spotify_logs", true, "Reduces logcat noise from Spotify; keeps warnings/errors."))

        root.addView(section("Known status (honest)"))
        root.addView(body("• Compose animations: mostly obfuscated; engine hooks framework Animator/ViewPropertyAnimator/Transition APIs and observes Compose easing classes where visible. Not all Compose animations are replaced."))
        root.addView(body("• BottomSheetBehavior: detected; settle timing influenced indirectly via animator hooks (best-effort)."))
        root.addView(body("• EncoreImageView dedupe: UNVERIFIED for playlist scroll; disabled by default."))
        root.addView(body("• Canvas probe: no behavior change on 9.2.4.2659."))

        root.addView(section("Measurements"))
        root.addView(body("Use dumpsys gfxinfo framestats, Perfetto/FrameTimeline, and logcat -s ProjectSpine. Animation changes should be A/B tested with identical scroll/transition sequences."))

        val scroll = ScrollView(this).apply {
            addView(root, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        }
        setContentView(scroll)
    }
}
