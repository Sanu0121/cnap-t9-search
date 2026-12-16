package com.local.cnapt9.util

import android.os.Build
import com.local.cnapt9.data.CallLogRepository
import com.local.cnapt9.data.SchemaInspectorData
import com.local.cnapt9.data.UnsavedCallLogRow
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object DiagnosticsFormatter {

    private val PHONE_COLUMN_HINTS = setOf(
        "number",
        "formatted_number",
        "matched_number",
        "normalized_number",
        "via_number",
        "post_dial_digits",
        "last_modified"
    )

    private val SAFE_SYSTEM_COLUMNS = setOf(
        "_id",
        "date",
        "duration",
        "type",
        "new",
        "presentation",
        "features",
        "countryiso",
        "is_read",
        "block_reason",
        "call_screening_app_name",
        "call_screening_component_name",
        "subscription_component_name",
        "subscription_id",
        "sim_slot",
        "simid"
    )

    fun formatValueForDisplay(
        columnName: String,
        rawValue: String,
        customColumn: String?,
        unmask: Boolean
    ): String {
        if (unmask) return rawValue

        val lower = columnName.lowercase(Locale.ROOT)
        if (lower in PHONE_COLUMN_HINTS && lower != "last_modified") {
            return PhoneNormalizer.maskNumber(rawValue)
        }
        if (lower in SAFE_SYSTEM_COLUMNS) {
            return rawValue
        }
        // Mask name-like columns and any custom pinned column
        if (lower in CallLogRepository.RECOGNIZED_CNAP_COLUMNS ||
            (customColumn != null && lower == customColumn.lowercase(Locale.ROOT)) ||
            lower.contains("name") ||
            lower.contains("cnap")
        ) {
            return PhoneNormalizer.maskNameSummary(rawValue)
        }
        // Fallback: if value looks like a phone number (>=6 digits, no letters), mask digits;
        // if it has letters (e.g. location/URI/OEM string), mask with summary.
        val digitCount = rawValue.count { it in '0'..'9' }
        val hasLetters = rawValue.any { it.isLetter() }
        return when {
            !hasLetters && digitCount >= 6 -> PhoneNormalizer.maskNumber(rawValue)
            hasLetters -> PhoneNormalizer.maskNameSummary(rawValue)
            else -> rawValue
        }
    }

    fun buildDiagnosticsReport(
        status: PermissionAndServiceStatus,
        inspector: SchemaInspectorData,
        customColumn: String?,
        unmask: Boolean,
        indexedCount: Int,
        unsavedCnapCount: Int,
        capturedCount: Int
    ): String = buildString {
        val df = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US)
        appendLine("=== CNAP T9 Search Diagnostics ===")
        appendLine("Device: ${Build.MANUFACTURER} ${Build.MODEL} (Android ${Build.VERSION.RELEASE}, SDK ${Build.VERSION.SDK_INT})")
        appendLine("Report Mode: ${if (unmask) "UNMASKED (Test Mode)" else "Privacy-Masked"}")
        appendLine("Last Sync: ${if (inspector.lastSyncTimestamp > 0) df.format(Date(inspector.lastSyncTimestamp)) else "Never"}")
        appendLine("Counts: indexed=$indexedCount, unsavedCnap=$unsavedCnapCount, liveCaptured=$capturedCount, scannedRows=${inspector.scannedCallLogCount}")
        appendLine()
        appendLine("-- Permissions & Services --")
        appendLine("READ_CALL_LOG: ${status.hasReadCallLog}")
        appendLine("READ_CONTACTS: ${status.hasReadContacts}")
        appendLine("CALL_PHONE: ${status.hasCallPhone}")
        appendLine("ROLE_CALL_SCREENING: held=${status.isCallScreeningRoleHeld} (available=${status.isCallScreeningRoleAvailable})")
        appendLine("NotificationListener: ${status.isNotificationListenerEnabled}")
        appendLine("Custom CNAP Column: ${customColumn ?: "<Auto Priority>"}")
        appendLine("content://logs/call Probe: ${inspector.logsProviderStatus}")
        if (inspector.logsProviderColumns.isNotEmpty()) {
            appendLine("logs/call Columns (${inspector.logsProviderColumns.size}): ${inspector.logsProviderColumns.joinToString(", ")}")
        }
        if (!inspector.syncError.isNullOrBlank()) {
            appendLine("Sync Error: ${inspector.syncError}")
        }
        appendLine()
        appendLine("-- CallLog.Calls Columns (${inspector.detectedColumns.size}) --")
        appendLine(
            if (inspector.detectedColumns.isEmpty()) "(none / permission missing)"
            else inspector.detectedColumns.joinToString(", ")
        )
        appendLine()
        appendLine("-- Recent Unsaved Rows (${inspector.recentUnsavedRows.size}) --")
        if (inspector.recentUnsavedRows.isEmpty()) {
            appendLine("(no unsaved rows captured)")
        } else {
            inspector.recentUnsavedRows.forEachIndexed { idx, row ->
                appendRowSummary(idx + 1, row, customColumn, unmask, df)
            }
        }
    }

    private fun StringBuilder.appendRowSummary(
        index: Int,
        row: UnsavedCallLogRow,
        customColumn: String?,
        unmask: Boolean,
        df: SimpleDateFormat
    ) {
        val numberDisplay = if (unmask) row.rawNumber else PhoneNormalizer.maskNumber(row.rawNumber)
        val ts = if (row.timestamp > 0) df.format(Date(row.timestamp)) else "0"
        appendLine("Row #$index [$ts | type=${row.callType} | num=$numberDisplay]:")
        for ((col, valStr) in row.nonNullColumns) {
            val formatted = formatValueForDisplay(col, valStr, customColumn, unmask)
            appendLine("  $col = $formatted")
        }
    }
}
