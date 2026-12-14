package com.kanhaji.vaani.data.scheduling

import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.platform.app.InstrumentationRegistry
import com.kanhaji.vaani.model.scheduling.ScheduleStatus
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class CallbackScheduleMigrationTest {
    @Test fun open_existingVersionSixSchedule_preservesItWithoutCreatingCallback() = runBlocking {
        verifySchedule(6)
    }

    @Test fun open_existingVersionSevenSchedule_keepsItScheduledAfterIntroducingImmediateTasks() = runBlocking {
        verifySchedule(7)
    }

    private suspend fun verifySchedule(version: Int) {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val name = "callback-migration-test-$version.db"
        val path = context.getDatabasePath(name)
        context.deleteDatabase(name)
        path.parentFile?.mkdirs()
        val schema = instrumentation.context.assets
            .open("com.kanhaji.vaani.data.scheduling.ScheduleDatabase/$version.json").bufferedReader()
            .use { JSONObject(it.readText()).getJSONObject("database") }
        try {
            SQLiteDatabase.openOrCreateDatabase(path, null).use { old ->
                val entities = schema.getJSONArray("entities")
                for (i in 0 until entities.length()) {
                    val entity = entities.getJSONObject(i)
                    val table = entity.getString("tableName")
                    old.execSQL(entity.getString("createSql").replace("\${TABLE_NAME}", table))
                    val indices = entity.optJSONArray("indices")
                    for (j in 0 until (indices?.length() ?: 0)) {
                        old.execSQL(checkNotNull(indices).getJSONObject(j).getString("createSql").replace("\${TABLE_NAME}", table))
                    }
                }
                val setup = schema.getJSONArray("setupQueries")
                for (i in 0 until setup.length()) old.execSQL(setup.getString(i))
                old.execSQL("""
                    INSERT INTO scheduled_calls (id, revision, status, draft_number, draft_subscriptionId, draft_startsAt,
                      draft_endsAt, draft_zoneId, draft_goal, draft_allowedInfo, draft_endCondition,
                      draft_voicemail, draft_maxAttempts, draft_overrideQuietHours) VALUES
                    (1, 1, 'TELECOM_VERIFIED', '+919876543210', 1, 1000, 2000, 'UTC',
                     'Prior goal', '', 'Finished when answered', '', 1, 0)
                """.trimIndent())
                old.version = version
            }

            val updated = Room.databaseBuilder(context, ScheduleDatabase::class.java, name).build()
            try {
                val row = checkNotNull(updated.schedules().get(1))
                assertEquals("Prior goal", row.draft.goal)
                assertEquals(ScheduleStatus.TELECOM_VERIFIED.name, row.status)
                assertEquals("SCHEDULED", row.origin)
                assertNull(row.liveCallId)
                assertNull(row.draft.taskStartAt)
                assertTrue(updated.schedules().callbackCandidates(row.draft.number).isEmpty())
            } finally {
                updated.close()
            }
        } finally {
            context.deleteDatabase(name)
        }
    }
}
