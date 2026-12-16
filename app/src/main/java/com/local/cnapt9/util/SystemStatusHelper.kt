package com.local.cnapt9.util

import android.Manifest
import android.app.role.RoleManager
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.ContactsContract
import android.provider.Settings
import androidx.core.content.ContextCompat
import com.local.cnapt9.service.CallNotificationCaptureService

data class PermissionAndServiceStatus(
    val hasReadCallLog: Boolean,
    val hasReadContacts: Boolean,
    val hasCallPhone: Boolean,
    val isCallScreeningRoleHeld: Boolean,
    val isCallScreeningRoleAvailable: Boolean,
    val isNotificationListenerEnabled: Boolean
)

object SystemStatusHelper {

    fun checkStatus(context: Context): PermissionAndServiceStatus {
        val hasReadCallLog = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_CALL_LOG
        ) == PackageManager.PERMISSION_GRANTED

        val hasReadContacts = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_CONTACTS
        ) == PackageManager.PERMISSION_GRANTED

        val hasCallPhone = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.CALL_PHONE
        ) == PackageManager.PERMISSION_GRANTED

        val roleManager = context.getSystemService(RoleManager::class.java)
        val roleAvailable = roleManager?.isRoleAvailable(RoleManager.ROLE_CALL_SCREENING) == true
        val roleHeld = if (roleAvailable) {
            try {
                roleManager?.isRoleHeld(RoleManager.ROLE_CALL_SCREENING) == true
            } catch (_: Throwable) {
                false
            }
        } else {
            false
        }

        return PermissionAndServiceStatus(
            hasReadCallLog = hasReadCallLog,
            hasReadContacts = hasReadContacts,
            hasCallPhone = hasCallPhone,
            isCallScreeningRoleHeld = roleHeld,
            isCallScreeningRoleAvailable = roleAvailable,
            isNotificationListenerEnabled = isNotificationListenerEnabled(context)
        )
    }

    fun isNotificationListenerEnabled(context: Context): Boolean {
        val flat = Settings.Secure.getString(
            context.contentResolver,
            "enabled_notification_listeners"
        ) ?: return false
        val target = ComponentName(context, CallNotificationCaptureService::class.java)
        return flat.split(':').any { item ->
            val parsed = ComponentName.unflattenFromString(item.trim())
            parsed != null && parsed.packageName == target.packageName &&
                parsed.className == target.className
        }
    }

    fun createCallScreeningRoleIntent(context: Context): Intent? {
        val roleManager = context.getSystemService(RoleManager::class.java) ?: return null
        return if (roleManager.isRoleAvailable(RoleManager.ROLE_CALL_SCREENING)) {
            roleManager.createRequestRoleIntent(RoleManager.ROLE_CALL_SCREENING)
        } else {
            null
        }
    }

    fun placeCall(context: Context, rawNumber: String): Boolean {
        val clean = rawNumber.trim()
        if (clean.isEmpty()) return false
        val uri = Uri.fromParts("tel", clean, null)

        val hasCallPhone = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.CALL_PHONE
        ) == PackageManager.PERMISSION_GRANTED

        if (hasCallPhone) {
            try {
                context.startActivity(Intent(Intent.ACTION_CALL, uri))
                return true
            } catch (_: SecurityException) {
                // Fall back to ACTION_DIAL below
            } catch (_: ActivityNotFoundException) {
                return false
            }
        }

        return try {
            context.startActivity(Intent(Intent.ACTION_DIAL, uri))
            true
        } catch (_: ActivityNotFoundException) {
            false
        }
    }

    fun openWhatsApp(context: Context, number: String): Boolean {
        val url = PhoneNormalizer.whatsAppUrl(number)
        return try {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
            true
        } catch (_: ActivityNotFoundException) {
            false
        }
    }

    fun openSaveToContacts(context: Context, number: String, suggestedName: String?): Boolean {
        val intent = Intent(ContactsContract.Intents.Insert.ACTION).apply {
            type = ContactsContract.RawContacts.CONTENT_TYPE
            putExtra(ContactsContract.Intents.Insert.PHONE, number)
            if (!suggestedName.isNullOrBlank()) {
                putExtra(ContactsContract.Intents.Insert.NAME, suggestedName)
            }
        }
        return try {
            context.startActivity(intent)
            true
        } catch (_: ActivityNotFoundException) {
            false
        }
    }
}
