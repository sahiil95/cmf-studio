package com.sahiil95.cmfstudio

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * How CMF Studio connects to the watch over BLE:
 * - [DIRECT]: replaces Nothing X by holding the primary authenticated BLE session (health sync,
 *   settings, calls, notifications, workouts, watch faces) AND sharing the paired MAC with FMC.
 * - [SIDE_BY_SIDE]: pauses Direct BLE so Nothing X keeps the primary session, while FMC Companion
 *   connects over channel key K for App Loader, Watch Apps, and Miniapp RPC services.
 */
enum class ConnectionMode(
    val prefValue: String,
    val shortLabel: String,
    val title: String,
    val subtitle: String,
) {
    DIRECT(
        prefValue = "direct",
        shortLabel = "Direct",
        title = "Direct Mode (Replace Nothing X)",
        subtitle = "Full health sync, settings, notifications, calls, workouts, watch faces & FMC tools in one session. Keep Nothing X closed in this mode."
    ),
    SIDE_BY_SIDE(
        prefValue = "side_by_side",
        shortLabel = "X + FMC",
        title = "Side-by-Side (Keep Nothing X)",
        subtitle = "Nothing X keeps health, calls & notifications. CMF Studio connects over channel key K for FMC apps, RPC services & loader checks."
    );

    companion object {
        fun fromPref(raw: String?): ConnectionMode =
            entries.firstOrNull { it.prefValue == raw } ?: DIRECT
    }
}

/** Which unified realm is visible in the main workspace. */
enum class StudioRealm(val label: String) {
    WATCH("Watch"),
    FMC("FMC"),
}

/** Shared coordination state between the :watch BLE engine and the :fmc K-channel engine. */
object StudioConnectionHub {
    private const val PREFS_NAME = "cmf_studio_prefs"
    private const val KEY_MODE = "connection_mode"

    private val _mode = MutableStateFlow(ConnectionMode.DIRECT)
    val mode: StateFlow<ConnectionMode> = _mode.asStateFlow()

    private val _exclusiveTransferActive = MutableStateFlow(false)
    val exclusiveTransferActive: StateFlow<Boolean> = _exclusiveTransferActive.asStateFlow()

    @Volatile
    private var initialized = false

    fun init(context: Context) {
        if (initialized) return
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        _mode.value = ConnectionMode.fromPref(prefs.getString(KEY_MODE, null))
        initialized = true
    }

    fun setMode(context: Context, newMode: ConnectionMode) {
        val app = context.applicationContext
        app.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_MODE, newMode.prefValue)
            .apply()
        _mode.value = newMode
    }

    fun updateExclusiveTransfer(active: Boolean) {
        _exclusiveTransferActive.value = active
    }

    /** True when the :watch Direct engine should hold the primary BLE session. */
    fun shouldRunDirectBle(mode: ConnectionMode): Boolean = mode == ConnectionMode.DIRECT

    /** True when FMC K-channel calls should temporarily defer (watchface/firmware transfer running). */
    fun shouldDeferFmcChannel(transferActive: Boolean): Boolean = transferActive

    /** Compact label for a paired watch MAC without leaking the full address in UI badges. */
    fun maskMacSuffix(mac: String?): String? {
        if (mac.isNullOrBlank()) return null
        val cleaned = mac.trim().uppercase()
        return if (cleaned.length >= 5) "··:${cleaned.takeLast(5)}" else cleaned
    }
}
