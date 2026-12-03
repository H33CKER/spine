package com.spine.projectspine.core.utils

import com.spine.projectspine.BuildConfig
import de.robv.android.xposed.XposedBridge

/**
 * Logger that writes to LSPosed bridge and console.
 * Automatically tags all logs with the module name for easy filtering.
 */
object Logger {
    private const val TAG = "ProjectSpine"
    @Volatile var enabled: Boolean = runCatching {
        val cls = Class.forName("android.os.SystemProperties")
        val m = cls.getMethod("get", String::class.java, String::class.java)
        val v = (m.invoke(null, "debug.spine.diagnostics", "") as String).lowercase()
        v == "1" || v == "true" || v == "on"
    }.getOrDefault(false)

    fun debug(message: String) { if (enabled) log("D", message) }

    fun info(message: String) { if (enabled) log("I", message) }

    fun infoDebugOnly(message: String) {
        if (BuildConfig.DEBUG && enabled) info(message)
    }

    fun warn(message: String) { log("W", message) }

    fun error(message: String, throwable: Throwable? = null) {
        if (throwable != null) log("E", "$message\n${throwable.stackTraceToString()}")
        else log("E", message)
    }

    fun verbose(message: String) { if (enabled) log("V", message) }

    private fun log(level: String, message: String) {
        val logMessage = "[$TAG] $message"
        when (level) {
            "W" -> XposedBridge.log("WARNING: $logMessage")
            "E" -> XposedBridge.log("ERROR: $logMessage")
            else -> XposedBridge.log(logMessage)
        }
        try {
            android.util.Log.println(
                when (level) { "D" -> 3; "V" -> 2; "W" -> 5; "E" -> 6; else -> 4 },
                TAG, message
            )
        } catch (_: Exception) {
        }
    }
}
