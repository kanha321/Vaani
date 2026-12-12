package com.kanhaji.vaani.data

import android.Manifest
import android.content.ContentResolver
import android.content.Context
import android.content.pm.PackageManager
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.CallLog
import android.util.Log
import androidx.core.content.ContextCompat
import com.kanhaji.core.common.coroutines.AppDispatchers
import com.kanhaji.vaani.domain.CallLogFilter
import com.kanhaji.vaani.domain.CallLogRepository
import com.kanhaji.vaani.domain.ContactsRepository
import com.kanhaji.vaani.domain.DialerRoleChecker
import com.kanhaji.vaani.model.CallLogEntry
import com.kanhaji.vaani.model.DialerError
import com.kanhaji.vaani.model.DialerResult
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

internal class AndroidCallLogRepository(
    private val context: Context,
    private val contentResolver: ContentResolver,
    private val contactsRepository: ContactsRepository,
    private val simProvider: AndroidSimProvider,
    private val dispatchers: AppDispatchers,
    private val roleChecker: DialerRoleChecker, private val db: com.kanhaji.vaani.data.scheduling.ScheduleDatabase
) : CallLogRepository {

    private val scope = CoroutineScope(SupervisorJob() + dispatchers.io)
    private val _calls = MutableStateFlow<List<CallLogEntry>>(emptyList())
    override val calls: StateFlow<List<CallLogEntry>> = _calls.asStateFlow()
    @Volatile private var observerRegistered = false

    private val refreshLock = Mutex()
    private val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
        override fun onChange(selfChange: Boolean) {
            scope.launch { refresh() }
        }
    }

    override suspend fun refresh(): DialerResult<Unit> = withContext(dispatchers.io) {
        if (!hasReadPermission()) {
            _calls.value = emptyList()
            return@withContext DialerResult.Failure(DialerError.MissingPermission)
        }
        ensureObserver()
        runCatching {
            refreshLock.withLock {
            val country = context.getSystemService(android.telephony.TelephonyManager::class.java)?.networkCountryIso.orEmpty()
                .ifBlank { java.util.Locale.getDefault().country }.uppercase(java.util.Locale.ROOT)
            val raw = CallLogQueryHelper.queryCallLog(contentResolver, contactsRepository, simProvider, country)
            val calls = reconcileAttempts(raw, db.history(), country)
            db.callIndex().replace(calls.map(::HistoryEntry))
            _calls.value = calls
            }
        }.fold(
            onSuccess = { DialerResult.Success(Unit) },
            onFailure = { error ->
                Log.w(VaaniConstants.TAG_DATA, "Failed to query call log", error)
                DialerResult.Failure(DialerError.PlatformFailure(error.message ?: "Call log query failed"))
            }
        )
    }

    override suspend fun deleteEntries(rowIds: List<Long>): DialerResult<Unit> = withContext(dispatchers.io) {
        if (rowIds.isEmpty()) return@withContext DialerResult.Success(Unit)
        if (!hasWritePermission()) return@withContext DialerResult.Failure(DialerError.MissingPermission)
        runCatching {
            val placeholders = rowIds.joinToString(",") { "?" }
            contentResolver.delete(
                CallLog.Calls.CONTENT_URI,
                "${CallLog.Calls._ID} IN ($placeholders)",
                rowIds.map { it.toString() }.toTypedArray()
            )
        }.fold(
            onSuccess = { refresh() },
            onFailure = { error ->
                DialerResult.Failure(DialerError.PlatformFailure(error.message ?: "Delete call log failed"))
            }
        )
    }

    private fun ensureObserver() {
        if (!observerRegistered && hasReadPermission()) {
            runCatching {
                contentResolver.registerContentObserver(CallLog.Calls.CONTENT_URI, true, observer)
                observerRegistered = true
            }
        }
    }

    private fun hasReadPermission(): Boolean =
        roleChecker.isDefaultDialer() && ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CALL_LOG) ==
            PackageManager.PERMISSION_GRANTED

    private fun hasWritePermission(): Boolean =
        roleChecker.isDefaultDialer() && ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_CALL_LOG) ==
            PackageManager.PERMISSION_GRANTED
}
