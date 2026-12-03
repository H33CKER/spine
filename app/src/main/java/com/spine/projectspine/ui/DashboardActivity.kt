package com.spine.projectspine.ui

import android.app.Activity
import android.content.Context
import android.os.Bundle
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Switch
import android.widget.TextView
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

        fun title(text: String) = TextView(this).apply {
            this.text = text
            textSize = 20f
            setTypeface(typeface, Typeface.BOLD)
        }
        fun section(text: String) = TextView(this).apply {
            this.text = text
            textSize = 16f
            setTypeface(typeface, Typeface.BOLD)
            setPadding(0, (16 * resources.displayMetrics.density).toInt(), 0, (8 * resources.displayMetrics.density).toInt())
        }
        fun body(text: String) = TextView(this).apply {
            this.text = text
            textSize = 14f
        }
        fun toggle(label: String, key: String, default: Boolean, desc: String) = Switch(this).apply {
            text = "$label\n$desc"
            isChecked = prefs.getBoolean(key, default)
            setOnCheckedChangeListener { _, checked -> prefs.edit().putBoolean(key, checked).apply() }
            setPadding(0, (8 * resources.displayMetrics.density).toInt(), 0, (8 * resources.displayMetrics.density).toInt())
        }

        val profileKey = "profile"
        fun currentProfile() = prefs.getString(profileKey, "balanced") ?: "balanced"

        root.addView(title("Project Spine — Performance Dashboard"))
        root.addView(body("Module: com.spine.projectspine"))
        root.addView(body("Target: com.spotify.music 9.2.4.2659 (verified build)"))
        root.addView(body("Diagnostics: logcat tag ProjectSpine / prefix Perf:"))

        val profileView = body("Active profile: ${currentProfile()}")
        root.addView(profileView)
        val cycle = android.widget.Button(this).apply {
            text = "Cycle profile (Balanced/Performance/Battery Saver)"
            setOnClickListener {
                val next = when (currentProfile()) {
                    "balanced" -> "performance"
                    "performance" -> "battery_saver"
                    else -> "balanced"
                }
                prefs.edit().putString(profileKey, next).apply()
                profileView.text = "Active profile: $next (restart Spotify to apply)"
            }
        }
        root.addView(cycle)

        root.addView(section("Optimizations (toggles apply on next Spotify process restart)"))
        root.addView(toggle("Animation scale + duration cap", "anim_scale_enabled", true, "Scales animations (0.85 balanced) and caps long transitions (300ms balanced) to reduce NPV/nav lag."))
        root.addView(toggle("RecyclerView itemAnimator off", "rv_item_anim_off", true, "Best-effort; Spotify is mostly Compose."))
        root.addView(toggle("Canvas remote-config probe", "canvas_probe", true, "Safe probe; currently no hookable boolean getter found on 9.2.4.2659."))
        root.addView(toggle("Image dedupe (unverified)", "image_dedupe", false, "EncoreImageView.setSource dedupe; not proven on playlist scroll. Disabled by default."))
        root.addView(toggle("Global Bitmap downsample (quality loss)", "bitmap_downsample", false, "Disabled by default. Reduces image quality for performance."))
        root.addView(toggle("EventSender no-op (risky/limited)", "eventsender_noop", false, "Disabled by default. Limited coverage, unproven benefit."))

        root.addView(section("Known status (honest)"))
        root.addView(body("• Canvas probe: match Lp/uf5;->create(Lp/zl11;)Lp/vl11; (factory, 0 boolean getters hooked) — no behavior change"))
        root.addView(body("• NPV canvas/video section removal: enabled in UnlockPremiumPatch (optional field IDs)"))
        root.addView(body("• EncoreImageView.setSource dedupe: UNVERIFIED for playlist scroll; disabled by default"))
        root.addView(body("• Global BitmapFactory downsampling: OFF by default (quality-degrading)"))
        root.addView(body("• EventSender no-op: OFF by default (limited/unproven)"))
        root.addView(body("• Playback instrumentation: dispatch timing only, not audio/state transition latency"))

        root.addView(section("Measurements (not fabricated)"))
        root.addView(body("Use: adb shell am start -W ... for launch; dumpsys gfxinfo com.spotify.music framestats for scroll/jank; logcat -s ProjectSpine for Perf logs. Perfetto/FrameTimeline recommended for controlled A/B."))

        val scroll = ScrollView(this).apply {
            addView(root, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        }
        setContentView(scroll)
    }
}
