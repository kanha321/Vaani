package com.kanhaji.vaani.data

import android.app.Activity
import android.app.PendingIntent
import android.content.ContentValues
import android.content.ContentUris
import com.google.android.mms.pdu_alt.SendReq
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Telephony.Mms
import android.telephony.SmsManager
import androidx.core.content.FileProvider
import com.google.android.mms.pdu_alt.NotificationInd
import com.google.android.mms.pdu_alt.PduComposer
import com.google.android.mms.pdu_alt.PduHeaders
import com.google.android.mms.pdu_alt.PduParser
import com.google.android.mms.pdu_alt.PduPersister
import com.google.android.mms.pdu_alt.RetrieveConf
import com.google.android.mms.pdu_alt.SendConf
import com.kanhaji.vaani.messages.MessagingRole
import com.kanhaji.vaani.messages.MmsResultReceiver
import com.kanhaji.vaani.messages.notifyMessage
import java.io.File

internal class MmsTransport(private val context: Context) {
    private val resolver = context.contentResolver
    private val persister get() = PduPersister.getPduPersister(context)
    private val incoming by lazy { IncomingMmsStore(context) }
    private val files get() = File(context.cacheDir, "mms").also(File::mkdirs)

    fun send(recipients: List<String>, text: String, attachment: Uri?, subId: Int?) {
        check(MessagingRole.canSend(context))
        val subscription = subId ?: SmsManager.getDefaultSmsSubscriptionId()
        val request = MmsRequest.build(resolver, recipients, text, attachment)
        val row = requireNotNull(persister.persist(request, Mms.Outbox.CONTENT_URI, true, true, null, subscription))
        dispatch(request, row, subscription)
    }

    fun retry(id: Long) {
        check(MessagingRole.canSend(context))
        val row = ContentUris.withAppendedId(Mms.CONTENT_URI, id)
        val message = persister.load(row) as? SendReq ?: error("Missing MMS")
        val subscription = resolver.query(row, arrayOf(Mms.SUBSCRIPTION_ID), null, null, null)?.use {
            if (it.moveToFirst()) it.getInt(0) else null
        } ?: SmsManager.getDefaultSmsSubscriptionId()
        val updated = resolver.update(row, ContentValues().apply { put(Mms.MESSAGE_BOX, Mms.MESSAGE_BOX_OUTBOX) },
            "${Mms.MESSAGE_BOX} = ?", arrayOf(Mms.MESSAGE_BOX_FAILED.toString()))
        check(updated == 1)
        dispatch(message, row, subscription)
    }

    private fun dispatch(request: SendReq, row: Uri, subscription: Int) {
        val file = File.createTempFile("send-", ".pdu", files)
        try {
            file.writeBytes(requireNotNull(PduComposer(context, request).make()))
            manager(subscription).sendMultimediaMessage(context, uri(file), null, null,
                callback(file, row, sending = true))
        } catch (error: Exception) {
            update(row, ContentValues().apply { put(Mms.MESSAGE_BOX, Mms.MESSAGE_BOX_FAILED) })
            file.delete()
            throw error
        }
    }

    fun receive(data: ByteArray, subId: Int) {
        val notification = PduParser(data, true).parse() as? NotificationInd ?: return
        incoming.record(notification, subId)?.let(::download)
    }

    fun retryDownload(id: Long) {
        check(MessagingRole.held(context))
        download(incoming.find(id))
    }

    private fun download(pending: PendingMms) {
        val id = "mms:${pending.row.lastPathSegment}"
        if (!MmsDownloads.start(id)) return
        var file: File? = null
        try {
            val downloadFile = File.createTempFile("receive-", ".pdu", files)
            file = downloadFile
            manager(pending.subId).downloadMultimediaMessage(context, pending.location, uri(downloadFile), null,
                callback(downloadFile, pending.row, sending = false, pending.subId))
        } catch (error: Exception) {
            file?.delete()
            MmsDownloads.finish(id)
            throw error
        }
    }

    fun finish(intent: Intent, result: Int) {
        val fileName = intent.data?.lastPathSegment ?: return
        if (!fileName.matches(Regex("(send|receive)-[A-Za-z0-9_-]+\\.pdu"))) return
        val rawRow = intent.getStringExtra("row") ?: return
        val row = Uri.parse(rawRow)
        val file = File(files, fileName)
        val sending = intent.getBooleanExtra("sending", false)
        try {
            if (!MessagingRole.held(context)) return
            if (sending) {
                val response = intent.getByteArrayExtra(SmsManager.EXTRA_MMS_DATA)
                val confirmation = response?.let { PduParser(it, true).parse() as? SendConf }
                val sent = result == Activity.RESULT_OK &&
                    (response == null || confirmation?.responseStatus == PduHeaders.RESPONSE_STATUS_OK)
                update(row, ContentValues().apply { put(Mms.MESSAGE_BOX, if (sent) Mms.MESSAGE_BOX_SENT else Mms.MESSAGE_BOX_FAILED) })
            } else if (result == Activity.RESULT_OK && file.length() in 1..MAX_DOWNLOAD_BYTES) {
                val message = PduParser(file.readBytes(), true).parse() as? RetrieveConf ?: return
                val subId = intent.getIntExtra("subscription", -1)
                incoming.save(row, message, subId)?.let { notifyMessage(context, it, "Multimedia message") }
            } else {
                incoming.sender(row)?.let { notifyMessage(context, it, "Multimedia message could not be downloaded") }
            }
        } finally {
            if (!sending) MmsDownloads.finish("mms:${row.lastPathSegment}")
            file.delete()
        }
    }

    private fun update(row: Uri, values: ContentValues) { resolver.update(row, values, null, null) }

    private fun manager(subId: Int): SmsManager {
        val manager = requireNotNull(context.getSystemService(SmsManager::class.java))
        return if (subId < 0) manager else manager.createForSubscriptionId(subId)
    }

    private fun uri(file: File) = FileProvider.getUriForFile(context, "${context.packageName}.mms.files", file)

    private fun callback(file: File, row: Uri, sending: Boolean, subId: Int = -1): PendingIntent {
        val result = Intent(context, MmsResultReceiver::class.java).apply {
            data = uri(file)
            putExtra("row", row.toString())
            putExtra("sending", sending)
            putExtra("subscription", subId)
        }
        return PendingIntent.getBroadcast(context, 0, result, PendingIntent.FLAG_MUTABLE or PendingIntent.FLAG_ONE_SHOT)
    }

    private companion object { const val MAX_DOWNLOAD_BYTES = 16L * 1024 * 1024 }
}
