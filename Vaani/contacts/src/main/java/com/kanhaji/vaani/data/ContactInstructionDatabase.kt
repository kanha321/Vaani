package com.kanhaji.vaani.data

import android.content.Context
import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "contact_instructions")
internal data class ContactInstructionRow(@PrimaryKey val contactKey: String, val text: String)

@Dao
internal interface ContactInstructionDao {
    @Query("SELECT * FROM contact_instructions ORDER BY contactKey")
    fun observeAll(): Flow<List<ContactInstructionRow>>

    @Query("SELECT text FROM contact_instructions WHERE contactKey = :key")
    fun read(key: String): String?

    @Upsert
    suspend fun save(row: ContactInstructionRow)

    @Query("DELETE FROM contact_instructions WHERE contactKey = :key")
    suspend fun remove(key: String)

    @Query("UPDATE OR IGNORE contact_instructions SET contactKey = :replacement WHERE contactKey = :oldKey")
    suspend fun reassign(oldKey: String, replacement: String): Int
}

@Database(entities = [ContactInstructionRow::class], version = 1, exportSchema = true)
internal abstract class ContactInstructionDatabase : RoomDatabase() {
    abstract fun instructions(): ContactInstructionDao

    companion object {
        @Volatile private var instance: ContactInstructionDatabase? = null

        fun get(context: Context): ContactInstructionDatabase = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(
                context.applicationContext, ContactInstructionDatabase::class.java, "contact-instructions.db"
            ).build().also { instance = it }
        }
    }
}
