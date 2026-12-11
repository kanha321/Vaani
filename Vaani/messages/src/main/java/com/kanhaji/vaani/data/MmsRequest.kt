package com.kanhaji.vaani.data

import android.content.ContentResolver
import android.net.Uri
import com.google.android.mms.pdu_alt.CharacterSets
import com.google.android.mms.pdu_alt.EncodedStringValue
import com.google.android.mms.pdu_alt.PduBody
import com.google.android.mms.pdu_alt.PduHeaders
import com.google.android.mms.pdu_alt.PduPart
import com.google.android.mms.pdu_alt.SendReq

internal object MmsRequest {
    fun build(resolver: ContentResolver, recipients: List<String>, text: String, attachment: Uri?): SendReq {
        require(recipients.isNotEmpty())
        val body = PduBody()
        if (text.isNotBlank()) body.addPart(part("text/plain", "message.txt", text.toByteArray()).apply {
            charset = CharacterSets.UTF_8
        })
        if (attachment != null) {
            val type = requireNotNull(resolver.getType(attachment))
            require(type.startsWith("image/") || type.startsWith("video/") || type.startsWith("audio/"))
            val bytes = requireNotNull(resolver.openInputStream(attachment)).use { stream ->
                val output = java.io.ByteArrayOutputStream()
                val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                while (true) {
                    val count = stream.read(buffer)
                    if (count < 0) break
                    require(output.size() + count <= MAX_ATTACHMENT) { "Attachment exceeds the MMS size limit" }
                    output.write(buffer, 0, count)
                }
                output.toByteArray()
            }
            require(bytes.size in 1..MAX_ATTACHMENT) { "Attachment exceeds the MMS size limit" }
            body.addPart(part(type, "attachment", bytes))
        }
        require(body.partsNum > 0)
        return SendReq().apply {
            setTo(recipients.map(::EncodedStringValue).toTypedArray())
            from = EncodedStringValue(PduHeaders.FROM_INSERT_ADDRESS_TOKEN_STR)
            date = System.currentTimeMillis() / 1000
            contentType = "application/vnd.wap.multipart.mixed".toByteArray()
            setBody(body)
        }
    }

    private fun part(type: String, name: String, content: ByteArray) = PduPart().apply {
        contentType = type.toByteArray()
        contentLocation = name.toByteArray()
        filename = name.toByteArray()
        data = content
    }

    private const val MAX_ATTACHMENT = 3 * 1024 * 1024
}
