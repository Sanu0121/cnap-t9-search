package com.local.cnapt9.service

import android.provider.CallLog
import android.telecom.Call
import android.telecom.CallScreeningService
import com.local.cnapt9.CnapT9App
import com.local.cnapt9.data.db.CallerSource
import com.local.cnapt9.util.PhoneNormalizer
import kotlinx.coroutines.launch

/**
 * Source B: Live Telecom CNAP capture using CallScreeningService.
 * Always responds immediately to allow every call without blocking or silencing.
 */
class CnapScreeningService : CallScreeningService() {

    override fun onScreenCall(callDetails: Call.Details) {
        // Immediately allow every call — never block, reject, or silence
        respondToCall(callDetails, CallResponse.Builder().build())

        val rawNumber = callDetails.handle?.schemeSpecificPart ?: return
        val callerDisplayName = callDetails.callerDisplayName ?: return
        if (!PhoneNormalizer.isValidCallerName(callerDisplayName, rawNumber)) return

        val timestamp = callDetails.creationTimeMillis.takeIf { it > 0L }
            ?: System.currentTimeMillis()
        val callType = if (callDetails.callDirection == Call.Details.DIRECTION_OUTGOING) {
            CallLog.Calls.OUTGOING_TYPE
        } else {
            CallLog.Calls.INCOMING_TYPE
        }

        val app = application as? CnapT9App ?: return
        app.container.appScope.launch {
            app.container.repository.recordLiveCapture(
                rawNumber = rawNumber,
                capturedName = callerDisplayName.trim(),
                source = CallerSource.TELECOM_CNAP,
                sourceColumn = "callerDisplayName",
                timestamp = timestamp,
                callType = callType
            )
        }
    }
}
