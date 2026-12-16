package com.local.cnapt9.service

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.local.cnapt9.CnapT9App
import com.local.cnapt9.data.db.CallerSource
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap

/**
 * Source C: Opt-in Call Notification Capture fallback.
 * Captures CNAP names from stock/OEM dialer & incall notifications when CallScreeningService
 * or CallLog strips callerDisplayName.
 */
class CallNotificationCaptureService : NotificationListenerService() {

    private data class PendingCapture(
        val callerName: String,
        val timestamp: Long,
        val correlationJob: Job? = null
    )

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val pendingByKey = ConcurrentHashMap<String, PendingCapture>()

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        if (sbn == null || !isWatchedCallNotification(sbn)) return

        val notification = sbn.notification ?: return
        if ((notification.flags and Notification.FLAG_GROUP_SUMMARY) != 0) return

        val extras = notification.extras ?: return
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()
        val text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()
        val subText = extras.getCharSequence(Notification.EXTRA_SUB_TEXT)?.toString()

        val parsed = NotificationParser.parse(title, text, subText) ?: return
        val app = application as? CnapT9App ?: return
        val repo = app.container.repository

        when (parsed) {
            is ParsedCallNotification.DirectMatch -> {
                pendingByKey.remove(sbn.key)?.correlationJob?.cancel()
                app.container.appScope.launch {
                    repo.recordLiveCapture(
                        rawNumber = parsed.rawNumber,
                        capturedName = parsed.callerName,
                        source = CallerSource.NOTIF_CAPTURE,
                        sourceColumn = "notification_direct",
                        timestamp = sbn.postTime
                    )
                }
            }
            is ParsedCallNotification.NameOnly -> {
                val existing = pendingByKey[sbn.key]
                if (existing != null && existing.callerName == parsed.callerName) {
                    return
                }
                existing?.correlationJob?.cancel()

                val capturedAt = sbn.postTime
                val sweepJob = serviceScope.launch {
                    // Periodic sweep within 60s window in case call ends without removal or lingers
                    for (waitMs in longArrayOf(12_000L, 18_000L, 25_000L)) {
                        delay(waitMs)
                        val matched = repo.correlatePendingNotification(parsed.callerName, capturedAt)
                        if (matched) {
                            pendingByKey.remove(sbn.key)
                            return@launch
                        }
                    }
                    pendingByKey.remove(sbn.key)
                }
                pendingByKey[sbn.key] = PendingCapture(
                    callerName = parsed.callerName,
                    timestamp = capturedAt,
                    correlationJob = sweepJob
                )
            }
        }
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        if (sbn == null) return
        val pending = pendingByKey.remove(sbn.key) ?: return
        pending.correlationJob?.cancel()

        val app = application as? CnapT9App ?: return
        val repo = app.container.repository

        // Wait briefly for Telecom to commit the finished call row into CallLog.Calls
        app.container.appScope.launch {
            delay(1_800L)
            if (repo.correlatePendingNotification(pending.callerName, pending.timestamp)) {
                return@launch
            }
            delay(4_000L)
            repo.correlatePendingNotification(pending.callerName, pending.timestamp)
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        pendingByKey.values.forEach { it.correlationJob?.cancel() }
        pendingByKey.clear()
        serviceScope.cancel()
    }

    private fun isWatchedCallNotification(sbn: StatusBarNotification): Boolean {
        if (sbn.packageName in WATCHED_PACKAGES) return true
        return sbn.notification?.category == Notification.CATEGORY_CALL
    }

    companion object {
        val WATCHED_PACKAGES = setOf(
            "com.samsung.android.incallui",
            "com.samsung.android.dialer",
            "com.google.android.dialer",
            "com.android.incallui",
            "com.android.dialer"
        )
    }
}
