package com.kanhaji.vaani.design

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.unit.Velocity

/** The chat list starts at the newest message, so finger movement toward history is reversed. */
internal class ReversedToolbarScrollConnection(
    private val connection: NestedScrollConnection
) : NestedScrollConnection {
    override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset =
        Offset(0f, -connection.onPreScroll(available.reverseVertical(), source).y)

    override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset =
        Offset(0f, -connection.onPostScroll(consumed.reverseVertical(), available.reverseVertical(), source).y)

    override suspend fun onPreFling(available: Velocity): Velocity =
        Velocity(0f, -connection.onPreFling(available.reverseVertical()).y)

    override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity =
        Velocity(0f, -connection.onPostFling(consumed.reverseVertical(), available.reverseVertical()).y)

    private fun Offset.reverseVertical() = Offset(0f, -y)
    private fun Velocity.reverseVertical() = Velocity(0f, -y)
}
