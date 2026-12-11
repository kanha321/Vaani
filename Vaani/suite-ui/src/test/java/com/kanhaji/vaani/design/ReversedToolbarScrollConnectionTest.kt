package com.kanhaji.vaani.design

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.unit.Velocity
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test

class ReversedToolbarScrollConnectionTest {
    @Test
    fun onPreScroll_dragTowardOlderMessages_movesHeaderDuringDrag() {
        var offered = Offset.Zero
        val core = object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                offered = available
                return Offset(0f, available.y / 2)
            }
        }

        val used = ReversedToolbarScrollConnection(core)
            .onPreScroll(Offset(15f, 40f), NestedScrollSource.UserInput)

        assertEquals(0f, offered.x, 0f)
        assertEquals(-40f, offered.y, 0f)
        assertEquals(20f, used.y, 0f)
        assertEquals(0f, used.x, 0f)
    }

    @Test
    fun onPostScroll_pullPastNewestMessage_invertsAvailableDelta() {
        var offered = Offset.Zero
        val core = object : NestedScrollConnection {
            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                offered = available
                return available
            }
        }

        val used = ReversedToolbarScrollConnection(core)
            .onPostScroll(Offset.Zero, Offset(0f, -32f), NestedScrollSource.UserInput)

        assertEquals(32f, offered.y, 0f)
        assertEquals(-32f, used.y, 0f)
    }

    @Test
    fun onPreFling_diagonalFling_preservesHorizontalVelocity() = runBlocking {
        var offered = Velocity.Zero
        val core = object : NestedScrollConnection {
            override suspend fun onPreFling(available: Velocity): Velocity {
                offered = available
                return available
            }
        }

        val used = ReversedToolbarScrollConnection(core).onPreFling(Velocity(250f, 600f))

        assertEquals(0f, offered.x, 0f)
        assertEquals(-600f, offered.y, 0f)
        assertEquals(600f, used.y, 0f)
        assertEquals(0f, used.x, 0f)
    }
}
