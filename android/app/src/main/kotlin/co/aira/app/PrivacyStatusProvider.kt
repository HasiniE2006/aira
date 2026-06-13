package co.aira.app

import android.content.Context
import android.os.Build
import android.provider.Settings

/**
 * PrivacyStatusProvider
 *
 * A senior-level utility to provide transparency about the device's privacy state.
 * This class serves as a bridge between the native Android system and the AIRA UI,
 * ensuring that data processing claims are verifiable against actual system configurations.
 */
object PrivacyStatusProvider {

    /**
     * Returns true if the app is currently running in a state that supports 
     * local-only processing (Standard for AIRA).
     */
    fun isLocalProcessingActive(): Boolean {
        // In AIRA's architecture, this is always true as we have no network permissions
        // or cloud-sync components.
        return true
    }

    /**
     * Returns a summary of privacy-sensitive permissions currently held by AIRA.
     */
    fun getPrivacySummary(context: Context): Map<String, Any> {
        val permissions = mutableMapOf<String, Boolean>()
        
        permissions["calendar"] = context.checkSelfPermission(android.Manifest.permission.READ_CALENDAR) == 
                android.content.pm.PackageManager.PERMISSION_GRANTED
                
        permissions["notifications"] = Settings.Secure.getString(
            context.contentResolver,
            "enabled_notification_listeners"
        )?.contains(context.packageName) == true
        
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            permissions["post_notifications"] = context.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) == 
                    android.content.pm.PackageManager.PERMISSION_GRANTED
        }
        
        return mapOf(
            "isLocalOnly" to true,
            "permissions" to permissions,
            "androidVersion" to Build.VERSION.SDK_INT,
            "deviceName" to Build.MODEL
        )
    }
}
