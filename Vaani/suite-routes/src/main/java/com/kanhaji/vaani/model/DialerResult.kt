package com.kanhaji.vaani.model

sealed interface DialerError {
    data object MissingPermission : DialerError
    data object EmptyNumber : DialerError
    data object NotDefaultDialer : DialerError
    data class PlatformFailure(val reason: String) : DialerError
}

sealed interface DialerResult<out T> {
    data class Success<T>(val value: T) : DialerResult<T>
    data class Failure(val error: DialerError) : DialerResult<Nothing>
}

fun DialerError.toUserMessage(): String = when (this) {
    is DialerError.PlatformFailure -> reason
    DialerError.MissingPermission -> "Missing required permission"
    DialerError.EmptyNumber -> "Phone number is empty"
    DialerError.NotDefaultDialer -> "Set Vaani as default phone app"
}
