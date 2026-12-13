package com.kanhaji.vaani.ai

import java.net.URLEncoder

internal fun liveSocketUrl(endpoint: String, apiKey: String): String {
    val separator = if ('?' in endpoint) '&' else '?'
    return "$endpoint${separator}key=${URLEncoder.encode(apiKey, "UTF-8")}"
}
