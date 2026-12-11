package com.kanhaji.vaani.data

import android.Manifest

object VaaniConstants {
    const val TAG_TELECOM = "VaaniTelecom"
    const val TAG_DATA = "VaaniData"
    const val TAG_GEMINI = "VaaniGemini"

    const val CHANNEL_INCOMING_CALLS = "vaani_incoming_calls_v1"
    const val CHANNEL_ONGOING_CALLS = "vaani_ongoing_calls_v1"
    const val CALL_NOTIFICATION_ID = 1001

    const val CALL_LOG_QUERY_LIMIT = 300

    val RUNTIME_PERMISSIONS = listOf(
        Manifest.permission.READ_CONTACTS,
        Manifest.permission.WRITE_CONTACTS,
        Manifest.permission.READ_CALL_LOG,
        Manifest.permission.WRITE_CALL_LOG,
        Manifest.permission.CALL_PHONE,
        Manifest.permission.READ_PHONE_STATE,
        Manifest.permission.ANSWER_PHONE_CALLS,
        Manifest.permission.READ_SMS,
        Manifest.permission.SEND_SMS,
        Manifest.permission.POST_NOTIFICATIONS
    )
}
