package com.kanhaji.vaani.telecom

import android.Manifest
import android.app.role.RoleManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.Settings
import android.telecom.TelecomManager
import androidx.core.content.ContextCompat
import com.kanhaji.vaani.domain.DialerRoleChecker

class AndroidDialerRoleChecker(private val context: Context) : DialerRoleChecker {

    override fun isDefaultDialer(): Boolean = runCatching {
        val roleManager = context.getSystemService(RoleManager::class.java)
        if (roleManager != null && roleManager.isRoleAvailable(RoleManager.ROLE_DIALER)) {
            roleManager.isRoleHeld(RoleManager.ROLE_DIALER)
        } else {
            val telecom = context.getSystemService(TelecomManager::class.java)
            telecom?.defaultDialerPackage == context.packageName
        }
    }.getOrDefault(false)

    override fun hasContactsPermission(): Boolean = isGranted(Manifest.permission.READ_CONTACTS)

    override fun hasWriteContactsPermission(): Boolean = isGranted(Manifest.permission.WRITE_CONTACTS)

    override fun hasCallLogPermission(): Boolean = isGranted(Manifest.permission.READ_CALL_LOG)

    override fun hasPhonePermissions(): Boolean =
        isGranted(Manifest.permission.CALL_PHONE) && isGranted(Manifest.permission.READ_PHONE_STATE)

    override fun hasSmsPermissions(): Boolean =
        isGranted(Manifest.permission.READ_SMS) && isGranted(Manifest.permission.SEND_SMS)

    private fun isGranted(permission: String): Boolean =
        ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED

    companion object {
        fun createRequestDefaultDialerIntent(context: Context): Intent? = runCatching {
            val roleManager = context.getSystemService(RoleManager::class.java)
            if (roleManager != null && roleManager.isRoleAvailable(RoleManager.ROLE_DIALER)) {
                roleManager.createRequestRoleIntent(RoleManager.ROLE_DIALER)
            } else {
                @Suppress("DEPRECATION")
                Intent(TelecomManager.ACTION_CHANGE_DEFAULT_DIALER).apply {
                    putExtra(TelecomManager.EXTRA_CHANGE_DEFAULT_DIALER_PACKAGE_NAME, context.packageName)
                }
            }
        }.getOrElse {
            runCatching { Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS) }.getOrNull()
        }
    }
}
