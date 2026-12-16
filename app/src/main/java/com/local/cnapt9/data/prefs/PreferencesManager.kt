package com.local.cnapt9.data.prefs

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class PreferencesManager(context: Context) {

    private val prefs = context.applicationContext.getSharedPreferences(
        "cnap_t9_prefs",
        Context.MODE_PRIVATE
    )

    private val _customCnapColumn = MutableStateFlow(prefs.getString(KEY_CUSTOM_CNAP_COLUMN, null))
    val customCnapColumn: StateFlow<String?> = _customCnapColumn.asStateFlow()

    private val _unmaskDiagnostics = MutableStateFlow(prefs.getBoolean(KEY_UNMASK_DIAGNOSTICS, false))
    val unmaskDiagnostics: StateFlow<Boolean> = _unmaskDiagnostics.asStateFlow()

    fun getCustomCnapColumn(): String? = _customCnapColumn.value

    fun setCustomCnapColumn(columnName: String?) {
        val cleaned = columnName?.trim()?.takeIf { it.isNotEmpty() }
        prefs.edit().putString(KEY_CUSTOM_CNAP_COLUMN, cleaned).apply()
        _customCnapColumn.value = cleaned
    }

    fun getUnmaskDiagnostics(): Boolean = _unmaskDiagnostics.value

    fun setUnmaskDiagnostics(unmask: Boolean) {
        prefs.edit().putBoolean(KEY_UNMASK_DIAGNOSTICS, unmask).apply()
        _unmaskDiagnostics.value = unmask
    }

    fun getLastSyncTimestamp(): Long = prefs.getLong(KEY_LAST_SYNC_TS, 0L)

    fun setLastSyncTimestamp(ts: Long) {
        prefs.edit().putLong(KEY_LAST_SYNC_TS, ts).apply()
    }

    companion object {
        private const val KEY_CUSTOM_CNAP_COLUMN = "custom_cnap_column"
        private const val KEY_UNMASK_DIAGNOSTICS = "unmask_diagnostics"
        private const val KEY_LAST_SYNC_TS = "last_sync_timestamp"
    }
}
