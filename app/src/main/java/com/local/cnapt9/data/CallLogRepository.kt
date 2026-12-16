package com.local.cnapt9.data

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.database.Cursor
import android.net.Uri
import android.provider.CallLog
import android.provider.ContactsContract
import androidx.core.content.ContextCompat
import com.local.cnapt9.data.db.CallerDao
import com.local.cnapt9.data.db.CallerSource
import com.local.cnapt9.data.db.CapturedCallerEntity
import com.local.cnapt9.data.prefs.PreferencesManager
import com.local.cnapt9.util.PhoneNormalizer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlin.math.abs

data class UnsavedCallLogRow(
    val normalizedNumber: String,
    val rawNumber: String,
    val timestamp: Long,
    val callType: Int,
    val nonNullColumns: LinkedHashMap<String, String>
)

data class SchemaInspectorData(
    val detectedColumns: List<String> = emptyList(),
    val recentUnsavedRows: List<UnsavedCallLogRow> = emptyList(),
    val logsProviderStatus: String = "Not probed yet",
    val logsProviderColumns: List<String> = emptyList(),
    val lastSyncTimestamp: Long = 0L,
    val scannedCallLogCount: Int = 0,
    val syncError: String? = null
)

class CallLogRepository(
    private val context: Context,
    private val dao: CallerDao,
    private val prefs: PreferencesManager
) {
    private val syncMutex = Mutex()

    val callers: Flow<List<CapturedCallerEntity>> = dao.observeAllCallers()

    private val _inspectorData = MutableStateFlow(
        SchemaInspectorData(lastSyncTimestamp = prefs.getLastSyncTimestamp())
    )
    val inspectorData: StateFlow<SchemaInspectorData> = _inspectorData.asStateFlow()

    private val _isSyncing = MutableStateFlow(false)
    val isSyncing: StateFlow<Boolean> = _isSyncing.asStateFlow()

    fun hasReadCallLogPermission(): Boolean =
        ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_CALL_LOG
        ) == PackageManager.PERMISSION_GRANTED

    fun hasReadContactsPermission(): Boolean =
        ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_CONTACTS
        ) == PackageManager.PERMISSION_GRANTED

    suspend fun syncFromCallLog() = withContext(Dispatchers.IO) {
        syncMutex.withLock {
            _isSyncing.value = true
            try {
                if (!hasReadCallLogPermission()) {
                    _inspectorData.value = _inspectorData.value.copy(
                        syncError = "READ_CALL_LOG permission not granted"
                    )
                    return@withLock
                }

                val customCol = prefs.getCustomCnapColumn()
                val priorityColumns = buildPriorityColumns(customCol)
                val contactCache = HashMap<String, ContactMatch>()

                // Step 1: Scan CallLog.Calls (projection = null, DATE DESC, limit 2,500 rows)
                val scanResult = scanSystemCallLog(priorityColumns, contactCache)

                // Step 2: Safe probe against content://logs/call
                val logsProbe = probeVendorLogsProvider(priorityColumns)

                // Step 3: Merge with existing Room entries without losing live captures or local edits
                val existingMap = dao.getAllCallers().associateBy { it.normalizedNumber }
                val mergedList = ArrayList<CapturedCallerEntity>(scanResult.aggregated.size)

                for ((norm, agg) in scanResult.aggregated) {
                    val existing = existingMap[norm]
                    val extraFromLogs = logsProbe.extraNames[norm]

                    val contactInfo = agg.contactMatch
                    val isSaved = contactInfo.isSaved
                    val contactName = contactInfo.displayName

                    // Determine best CNAP name from CallLog or content://logs/call
                    val scannedName = agg.bestCnapName ?: extraFromLogs?.name
                    val scannedSource = when {
                        agg.bestCnapName != null -> agg.bestSource ?: CallerSource.CALL_LOG_CNAP
                        extraFromLogs != null -> CallerSource.LOGS_PROVIDER
                        else -> null
                    }
                    val scannedCol = agg.bestSourceColumn ?: extraFromLogs?.column

                    // Preserve previously captured TELECOM_CNAP / NOTIF_CAPTURE if CallLog lacks CNAP
                    val existingLiveCaptured = existing != null &&
                        (existing.source == CallerSource.TELECOM_CNAP ||
                            existing.source == CallerSource.NOTIF_CAPTURE) &&
                        !existing.cnapName.isNullOrBlank()

                    val finalCnapName: String?
                    val finalSource: String
                    val finalSourceColumn: String?

                    when {
                        scannedName != null && (
                            !existingLiveCaptured ||
                                (customCol != null && scannedCol == customCol) ||
                                (scannedSource == CallerSource.CALL_LOG_CNAP &&
                                    scannedCol != CallLog.Calls.CACHED_NAME)
                            ) -> {
                            finalCnapName = scannedName
                            finalSource = if (isSaved) CallerSource.CONTACT else (scannedSource ?: CallerSource.CALL_LOG_CNAP)
                            finalSourceColumn = scannedCol
                        }
                        existing != null && !existing.cnapName.isNullOrBlank() -> {
                            finalCnapName = existing.cnapName
                            finalSource = if (isSaved) CallerSource.CONTACT else existing.source
                            finalSourceColumn = existing.sourceColumn
                        }
                        else -> {
                            finalCnapName = scannedName
                            finalSource = if (isSaved) CallerSource.CONTACT else (scannedSource ?: CallerSource.UNKNOWN)
                            finalSourceColumn = scannedCol
                        }
                    }

                    val finalTimestamp = maxOf(agg.latestTimestamp, existing?.lastCallTimestamp ?: 0L)
                    val finalCallType = if (agg.latestTimestamp >= (existing?.lastCallTimestamp ?: 0L)) {
                        agg.latestCallType
                    } else {
                        existing?.lastCallType ?: agg.latestCallType
                    }
                    val finalCount = maxOf(agg.callCount, existing?.callCount ?: 0)

                    mergedList.add(
                        CapturedCallerEntity(
                            normalizedNumber = norm,
                            displayNumber = agg.displayNumber.ifBlank { existing?.displayNumber ?: norm },
                            cnapName = finalCnapName,
                            localOverrideName = existing?.localOverrideName,
                            contactName = contactName ?: existing?.contactName?.takeIf { isSaved },
                            isSavedContact = isSaved,
                            source = if (!existing?.localOverrideName.isNullOrBlank() && finalCnapName.isNullOrBlank()) {
                                CallerSource.USER_EDIT
                            } else {
                                finalSource
                            },
                            sourceColumn = finalSourceColumn,
                            lastCallTimestamp = finalTimestamp,
                            lastCallType = finalCallType,
                            callCount = finalCount,
                            updatedAt = System.currentTimeMillis()
                        )
                    )
                }

                if (mergedList.isNotEmpty()) {
                    dao.upsertAll(mergedList)
                }

                val syncNow = System.currentTimeMillis()
                prefs.setLastSyncTimestamp(syncNow)

                _inspectorData.value = SchemaInspectorData(
                    detectedColumns = scanResult.columns,
                    recentUnsavedRows = scanResult.recentUnsavedRows,
                    logsProviderStatus = logsProbe.status,
                    logsProviderColumns = logsProbe.columns,
                    lastSyncTimestamp = syncNow,
                    scannedCallLogCount = scanResult.scannedRows,
                    syncError = scanResult.error
                )
            } catch (t: Throwable) {
                _inspectorData.value = _inspectorData.value.copy(
                    syncError = t.message ?: t.javaClass.simpleName
                )
            } finally {
                _isSyncing.value = false
            }
        }
    }

    suspend fun recordLiveCapture(
        rawNumber: String,
        capturedName: String,
        source: String,
        sourceColumn: String,
        timestamp: Long = System.currentTimeMillis(),
        callType: Int = CallLog.Calls.INCOMING_TYPE
    ) = withContext(Dispatchers.IO) {
        val norm = PhoneNormalizer.normalize(rawNumber)
        if (!isDialableNumber(rawNumber, norm)) return@withContext
        if (!PhoneNormalizer.isValidCallerName(capturedName, rawNumber)) return@withContext

        val cleanedName = capturedName.trim()
        syncMutex.withLock {
            val existing = dao.getByNormalizedNumber(norm)
            val contactMatch = lookupContact(rawNumber)
            val isNewCallEvent = existing == null || abs(timestamp - existing.lastCallTimestamp) > 10_000L
            val nextCount = when {
                existing == null -> 1
                isNewCallEvent -> existing.callCount + 1
                else -> existing.callCount
            }

            val updated = CapturedCallerEntity(
                normalizedNumber = norm,
                displayNumber = rawNumber.trim().ifBlank { existing?.displayNumber ?: norm },
                cnapName = cleanedName,
                localOverrideName = existing?.localOverrideName,
                contactName = contactMatch.displayName ?: existing?.contactName,
                isSavedContact = contactMatch.isSaved || (existing?.isSavedContact == true),
                source = if (contactMatch.isSaved) CallerSource.CONTACT else source,
                sourceColumn = sourceColumn,
                lastCallTimestamp = maxOf(timestamp, existing?.lastCallTimestamp ?: 0L),
                lastCallType = if (timestamp >= (existing?.lastCallTimestamp ?: 0L)) callType else (existing?.lastCallType ?: callType),
                callCount = nextCount,
                updatedAt = System.currentTimeMillis()
            )
            dao.upsert(updated)
        }
    }

    /**
     * Used by Source C (NotificationListenerService) when a notification contains only
     * a caller display name without a phone number. Matches against the newest unsaved
     * incoming/missed/rejected entry in CallLog.Calls within +-60 seconds.
     */
    suspend fun correlatePendingNotification(
        capturedName: String,
        capturedTimestamp: Long
    ): Boolean = withContext(Dispatchers.IO) {
        if (!hasReadCallLogPermission()) return@withContext false
        if (!PhoneNormalizer.isValidCallerName(capturedName, null)) return@withContext false

        var bestNumber: String? = null
        var bestTimestamp = 0L
        var bestType = CallLog.Calls.INCOMING_TYPE
        var smallestDelta = Long.MAX_VALUE

        try {
            context.contentResolver.query(
                CallLog.Calls.CONTENT_URI,
                null,
                null,
                null,
                "${CallLog.Calls.DATE} DESC"
            )?.use { cursor ->
                val numIdx = cursor.getColumnIndex(CallLog.Calls.NUMBER)
                val dateIdx = cursor.getColumnIndex(CallLog.Calls.DATE)
                val typeIdx = cursor.getColumnIndex(CallLog.Calls.TYPE)
                val cachedNameIdx = cursor.getColumnIndex(CallLog.Calls.CACHED_NAME)

                var checked = 0
                while (cursor.moveToNext() && checked < 25) {
                    checked++
                    val rawNumber = cursor.getSafeString(numIdx) ?: continue
                    val norm = PhoneNormalizer.normalize(rawNumber)
                    if (!isDialableNumber(rawNumber, norm)) continue

                    val rowDate = cursor.getSafeLong(dateIdx) ?: continue
                    val delta = abs(rowDate - capturedTimestamp)
                    if (delta > CORRELATION_WINDOW_MS) {
                        // Since sorted by DATE DESC, once rowDate is older than capturedTimestamp - 60s we can stop
                        if (rowDate < capturedTimestamp - CORRELATION_WINDOW_MS) break
                        continue
                    }

                    val rowType = cursor.getSafeInt(typeIdx) ?: CallLog.Calls.INCOMING_TYPE
                    if (rowType != CallLog.Calls.INCOMING_TYPE &&
                        rowType != CallLog.Calls.MISSED_TYPE &&
                        rowType != CallLog.Calls.REJECTED_TYPE
                    ) {
                        continue
                    }

                    val contact = lookupContact(rawNumber)
                    if (contact.isSaved) continue

                    // If Contacts permission isn't granted, check if CACHED_NAME was already a saved contact
                    val cachedName = cursor.getSafeString(cachedNameIdx)
                    val lookupUriIdx = cursor.getColumnIndex(CallLog.Calls.CACHED_LOOKUP_URI)
                    val hasContactUri = !cursor.getSafeString(lookupUriIdx).isNullOrBlank()
                    if (hasContactUri && !cachedName.isNullOrBlank()) continue

                    if (delta < smallestDelta || (delta == smallestDelta && rowDate > bestTimestamp)) {
                        smallestDelta = delta
                        bestNumber = rawNumber
                        bestTimestamp = rowDate
                        bestType = rowType
                    }
                }
            }
        } catch (_: Throwable) {
            return@withContext false
        }

        val matchedNumber = bestNumber ?: return@withContext false
        recordLiveCapture(
            rawNumber = matchedNumber,
            capturedName = capturedName,
            source = CallerSource.NOTIF_CAPTURE,
            sourceColumn = "notification_correlated",
            timestamp = bestTimestamp,
            callType = bestType
        )
        return@withContext true
    }

    suspend fun setLocalOverrideName(normalizedNumber: String, newName: String?) =
        withContext(Dispatchers.IO) {
            syncMutex.withLock {
                val existing = dao.getByNormalizedNumber(normalizedNumber) ?: return@withLock
                val cleaned = newName?.trim()?.takeIf { it.isNotEmpty() }
                val updatedSource = when {
                    cleaned != null && existing.cnapName.isNullOrBlank() && !existing.isSavedContact ->
                        CallerSource.USER_EDIT
                    cleaned == null && existing.source == CallerSource.USER_EDIT ->
                        CallerSource.UNKNOWN
                    else -> existing.source
                }
                dao.upsert(
                    existing.copy(
                        localOverrideName = cleaned,
                        source = updatedSource,
                        updatedAt = System.currentTimeMillis()
                    )
                )
            }
        }

    private fun scanSystemCallLog(
        priorityColumns: List<String>,
        contactCache: HashMap<String, ContactMatch>
    ): CallLogScanResult {
        val aggregated = LinkedHashMap<String, CallLogAggregate>()
        val recentUnsaved = ArrayList<UnsavedCallLogRow>(5)
        var detectedColumns: List<String> = emptyList()
        var scannedRows = 0

        try {
            context.contentResolver.query(
                CallLog.Calls.CONTENT_URI,
                null,
                null,
                null,
                "${CallLog.Calls.DATE} DESC"
            )?.use { cursor ->
                val columnNames = cursor.columnNames?.toList().orEmpty()
                detectedColumns = columnNames
                val colIndexMap = HashMap<String, Int>(columnNames.size)
                columnNames.forEachIndexed { idx, col -> colIndexMap[col] = idx }

                val numIdx = colIndexMap[CallLog.Calls.NUMBER] ?: -1
                val formattedNumIdx = colIndexMap[CallLog.Calls.CACHED_FORMATTED_NUMBER] ?: -1
                val dateIdx = colIndexMap[CallLog.Calls.DATE] ?: -1
                val typeIdx = colIndexMap[CallLog.Calls.TYPE] ?: -1
                val lookupUriIdx = colIndexMap[CallLog.Calls.CACHED_LOOKUP_URI] ?: -1

                // Resolve indices of priority columns present in this OEM's CallLog cursor
                val resolvedPriorityCols = priorityColumns.mapNotNull { colName ->
                    val exactIdx = colIndexMap[colName]
                    val idx = exactIdx ?: columnNames.indexOfFirst { it.equals(colName, ignoreCase = true) }
                    if (idx >= 0) columnNames[idx] to idx else null
                }

                while (cursor.moveToNext() && scannedRows < MAX_CALL_LOG_SCAN_ROWS) {
                    scannedRows++
                    val rawNumber = cursor.getSafeString(numIdx)?.trim().orEmpty()
                    val norm = PhoneNormalizer.normalize(rawNumber)
                    if (!isDialableNumber(rawNumber, norm)) continue

                    val formattedNumber = cursor.getSafeString(formattedNumIdx)?.trim()
                        ?.takeIf { it.isNotEmpty() } ?: rawNumber
                    val timestamp = cursor.getSafeLong(dateIdx) ?: 0L
                    val callType = cursor.getSafeInt(typeIdx) ?: CallLog.Calls.INCOMING_TYPE

                    val contactMatch = contactCache.getOrPut(norm) {
                        val lookup = lookupContact(rawNumber)
                        if (!lookup.isSaved && !hasReadContactsPermission()) {
                            // Best-effort hint only when READ_CONTACTS is missing
                            val hasUri = !cursor.getSafeString(lookupUriIdx).isNullOrBlank()
                            if (hasUri) ContactMatch(isSaved = false, displayName = null) else lookup
                        } else {
                            lookup
                        }
                    }

                    // Resolve caller name by column priority
                    var chosenName: String? = null
                    var chosenCol: String? = null
                    var chosenPriority = Int.MAX_VALUE

                    for ((priorityIdx, pair) in resolvedPriorityCols.withIndex()) {
                        val (colName, colIdx) = pair
                        val candidate = cursor.getSafeString(colIdx)
                        if (PhoneNormalizer.isValidCallerName(candidate, rawNumber)) {
                            chosenName = candidate!!.trim()
                            chosenCol = colName
                            chosenPriority = priorityIdx
                            break
                        }
                    }

                    val existing = aggregated[norm]
                    if (existing == null) {
                        val source = when {
                            chosenName == null -> null
                            chosenCol == CallLog.Calls.CACHED_NAME -> CallerSource.CALL_LOG_CACHED
                            else -> CallerSource.CALL_LOG_CNAP
                        }
                        aggregated[norm] = CallLogAggregate(
                            displayNumber = formattedNumber,
                            latestTimestamp = timestamp,
                            latestCallType = callType,
                            callCount = 1,
                            bestCnapName = chosenName,
                            bestSource = source,
                            bestSourceColumn = chosenCol,
                            bestPriority = chosenPriority,
                            contactMatch = contactMatch
                        )
                    } else {
                        existing.callCount += 1
                        if (timestamp > existing.latestTimestamp) {
                            existing.latestTimestamp = timestamp
                            existing.latestCallType = callType
                            if (formattedNumber.isNotBlank()) existing.displayNumber = formattedNumber
                        }
                        // Prefer higher-priority column even if found in a slightly older call row
                        if (chosenName != null && chosenPriority < existing.bestPriority) {
                            existing.bestCnapName = chosenName
                            existing.bestSource = if (chosenCol == CallLog.Calls.CACHED_NAME) {
                                CallerSource.CALL_LOG_CACHED
                            } else {
                                CallerSource.CALL_LOG_CNAP
                            }
                            existing.bestSourceColumn = chosenCol
                            existing.bestPriority = chosenPriority
                        }
                    }

                    // Collect 5 most recent unsaved rows with ALL non-null columns for Schema Inspector
                    if (!contactMatch.isSaved && recentUnsaved.size < 5) {
                        val nonNull = LinkedHashMap<String, String>()
                        for (i in columnNames.indices) {
                            val v = cursor.getSafeString(i)
                            if (!v.isNullOrBlank()) {
                                nonNull[columnNames[i]] = v
                            }
                        }
                        recentUnsaved.add(
                            UnsavedCallLogRow(
                                normalizedNumber = norm,
                                rawNumber = rawNumber,
                                timestamp = timestamp,
                                callType = callType,
                                nonNullColumns = nonNull
                            )
                        )
                    }
                }
            }
            return CallLogScanResult(
                columns = detectedColumns,
                aggregated = aggregated,
                recentUnsavedRows = recentUnsaved,
                scannedRows = scannedRows,
                error = null
            )
        } catch (se: SecurityException) {
            return CallLogScanResult(error = "SecurityException: ${se.message}")
        } catch (t: Throwable) {
            return CallLogScanResult(error = "${t.javaClass.simpleName}: ${t.message}")
        }
    }

    private fun probeVendorLogsProvider(priorityColumns: List<String>): LogsProbeResult {
        val extraNames = HashMap<String, ExtraLogsName>()
        val probeCols = (priorityColumns + listOf("cnap_name", "bname", "name", "sec_cnap_name"))
            .distinct()

        return try {
            val uri = Uri.parse("content://logs/call")
            var cursor: Cursor? = null
            try {
                cursor = context.contentResolver.query(uri, null, null, null, "date DESC")
            } catch (_: IllegalArgumentException) {
                cursor = context.contentResolver.query(uri, null, null, null, null)
            }

            if (cursor == null) {
                LogsProbeResult(status = "Unavailable (null cursor)")
            } else {
                cursor.use { c ->
                    val cols = c.columnNames?.toList().orEmpty()
                    val numIdx = cols.indexOfFirst {
                        it.equals("number", true) || it.equals("matched_number", true)
                    }
                    val resolvedCols = probeCols.mapNotNull { target ->
                        val idx = cols.indexOfFirst { it.equals(target, true) }
                        if (idx >= 0) cols[idx] to idx else null
                    }
                    var rowCount = 0
                    if (numIdx >= 0 && resolvedCols.isNotEmpty()) {
                        while (c.moveToNext() && rowCount < MAX_CALL_LOG_SCAN_ROWS) {
                            rowCount++
                            val rawNum = c.getSafeString(numIdx) ?: continue
                            val norm = PhoneNormalizer.normalize(rawNum)
                            if (!isDialableNumber(rawNum, norm) || extraNames.containsKey(norm)) continue

                            for ((colName, colIdx) in resolvedCols) {
                                val candidate = c.getSafeString(colIdx)
                                if (PhoneNormalizer.isValidCallerName(candidate, rawNum)) {
                                    extraNames[norm] = ExtraLogsName(candidate!!.trim(), colName)
                                    break
                                }
                            }
                        }
                    } else {
                        rowCount = c.count
                    }
                    LogsProbeResult(
                        status = "Accessible ($rowCount rows scanned, ${extraNames.size} named)",
                        columns = cols,
                        extraNames = extraNames
                    )
                }
            }
        } catch (se: SecurityException) {
            LogsProbeResult(status = "Blocked (SecurityException)")
        } catch (iae: IllegalArgumentException) {
            LogsProbeResult(status = "Unavailable (IllegalArgumentException)")
        } catch (t: Throwable) {
            LogsProbeResult(status = "Unavailable (${t.javaClass.simpleName})")
        }
    }

    private fun lookupContact(rawNumber: String): ContactMatch {
        if (!hasReadContactsPermission() || rawNumber.isBlank()) {
            return ContactMatch(isSaved = false, displayName = null)
        }
        return try {
            val uri = Uri.withAppendedPath(
                ContactsContract.PhoneLookup.CONTENT_FILTER_URI,
                Uri.encode(rawNumber)
            )
            context.contentResolver.query(
                uri,
                arrayOf(ContactsContract.PhoneLookup.DISPLAY_NAME),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameIdx = cursor.getColumnIndex(ContactsContract.PhoneLookup.DISPLAY_NAME)
                    val displayName = cursor.getSafeString(nameIdx)?.trim()
                    ContactMatch(
                        isSaved = true,
                        displayName = displayName?.takeIf { it.isNotEmpty() }
                    )
                } else {
                    ContactMatch(isSaved = false, displayName = null)
                }
            } ?: ContactMatch(isSaved = false, displayName = null)
        } catch (_: Throwable) {
            ContactMatch(isSaved = false, displayName = null)
        }
    }

    private fun buildPriorityColumns(customColumn: String?): List<String> {
        val defaults = listOf(
            "cnap_name",
            "asserted_display_name",
            CallLog.Calls.CACHED_NAME, // "name"
            "bname",
            "caller_name",
            "display_name",
            "sec_cnap_name"
        )
        return if (!customColumn.isNullOrBlank()) {
            (listOf(customColumn) + defaults).distinct()
        } else {
            defaults
        }
    }

    private fun isDialableNumber(rawNumber: String, normalized: String): Boolean {
        val trimmed = rawNumber.trim()
        if (trimmed.isEmpty() || normalized.isEmpty()) return false
        // Android CallLog stores -1 / -2 / -3 for private/unknown/payphone presentations
        if (trimmed.startsWith("-") && normalized.length <= 2) return false
        return normalized.length >= 3
    }

    private data class ContactMatch(
        val isSaved: Boolean,
        val displayName: String?
    )

    private data class CallLogAggregate(
        var displayNumber: String,
        var latestTimestamp: Long,
        var latestCallType: Int,
        var callCount: Int,
        var bestCnapName: String?,
        var bestSource: String?,
        var bestSourceColumn: String?,
        var bestPriority: Int,
        val contactMatch: ContactMatch
    )

    private data class CallLogScanResult(
        val columns: List<String> = emptyList(),
        val aggregated: Map<String, CallLogAggregate> = emptyMap(),
        val recentUnsavedRows: List<UnsavedCallLogRow> = emptyList(),
        val scannedRows: Int = 0,
        val error: String? = null
    )

    private data class ExtraLogsName(
        val name: String,
        val column: String
    )

    private data class LogsProbeResult(
        val status: String,
        val columns: List<String> = emptyList(),
        val extraNames: Map<String, ExtraLogsName> = emptyMap()
    )

    companion object {
        private const val MAX_CALL_LOG_SCAN_ROWS = 2500
        private const val CORRELATION_WINDOW_MS = 60_000L
        val RECOGNIZED_CNAP_COLUMNS = setOf(
            "cnap_name",
            "asserted_display_name",
            "name",
            "bname",
            "caller_name",
            "display_name",
            "sec_cnap_name"
        )
    }
}

private fun Cursor.getSafeString(index: Int): String? {
    if (index < 0) return null
    return try {
        when (getType(index)) {
            Cursor.FIELD_TYPE_NULL -> null
            Cursor.FIELD_TYPE_BLOB -> "<blob ${getBlob(index)?.size ?: 0}B>"
            Cursor.FIELD_TYPE_INTEGER -> getLong(index).toString()
            Cursor.FIELD_TYPE_FLOAT -> getDouble(index).toString()
            else -> getString(index)
        }
    } catch (_: Throwable) {
        null
    }
}

private fun Cursor.getSafeLong(index: Int): Long? {
    if (index < 0) return null
    return try {
        if (isNull(index)) null else getLong(index)
    } catch (_: Throwable) {
        null
    }
}

private fun Cursor.getSafeInt(index: Int): Int? {
    if (index < 0) return null
    return try {
        if (isNull(index)) null else getInt(index)
    } catch (_: Throwable) {
        null
    }
}
