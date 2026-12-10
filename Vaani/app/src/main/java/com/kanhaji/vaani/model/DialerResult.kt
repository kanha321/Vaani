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
