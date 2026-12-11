package com.kanhaji.vaani.ui.messages

import com.kanhaji.vaani.model.DialerError
import com.kanhaji.vaani.model.DialerResult
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart

internal fun <T> Flow<List<T>>.trackMessageLoading(): Flow<DialerResult<List<T>>?> =
    map<List<T>, DialerResult<List<T>>?> { DialerResult.Success(it) }
        .onStart { emit(null) }
        .catch { emit(DialerResult.Failure(DialerError.PlatformFailure("Could not load messages"))) }
