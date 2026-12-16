package com.local.cnapt9.data.db

import androidx.room.Entity
import androidx.room.PrimaryKey

object CallerSource {
    const val CALL_LOG_CNAP = "CALL_LOG_CNAP"
    const val CALL_LOG_CACHED = "CALL_LOG_CACHED"
    const val LOGS_PROVIDER = "LOGS_PROVIDER"
    const val TELECOM_CNAP = "TELECOM_CNAP"
    const val NOTIF_CAPTURE = "NOTIF_CAPTURE"
    const val USER_EDIT = "USER_EDIT"
    const val CONTACT = "CONTACT"
    const val UNKNOWN = "UNKNOWN"
}

enum class DisplayBadge(val label: String) {
    CNAP("CNAP"),
    CAPTURED("Captured"),
    CONTACT("Contact"),
    UNSAVED("Unsaved")
}

@Entity(tableName = "captured_callers")
data class CapturedCallerEntity(
    @PrimaryKey
    val normalizedNumber: String,
    val displayNumber: String,
    val cnapName: String? = null,
    val localOverrideName: String? = null,
    val contactName: String? = null,
    val isSavedContact: Boolean = false,
    val source: String = CallerSource.UNKNOWN,
    val sourceColumn: String? = null,
    val lastCallTimestamp: Long = 0L,
    val lastCallType: Int = 0,
    val callCount: Int = 1,
    val updatedAt: Long = System.currentTimeMillis()
) {
    val effectiveName: String?
        get() = localOverrideName?.takeIf { it.isNotBlank() }
            ?: contactName?.takeIf { isSavedContact && it.isNotBlank() }
            ?: cnapName?.takeIf { it.isNotBlank() }

    val displayBadge: DisplayBadge
        get() = when {
            isSavedContact -> DisplayBadge.CONTACT
            !localOverrideName.isNullOrBlank() -> DisplayBadge.CAPTURED
            source == CallerSource.TELECOM_CNAP ||
                source == CallerSource.NOTIF_CAPTURE ||
                source == CallerSource.USER_EDIT -> DisplayBadge.CAPTURED
            !cnapName.isNullOrBlank() -> DisplayBadge.CNAP
            else -> DisplayBadge.UNSAVED
        }
}
