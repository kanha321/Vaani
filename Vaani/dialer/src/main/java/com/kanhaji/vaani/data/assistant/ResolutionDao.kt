package com.kanhaji.vaani.data.assistant

import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "contact_alias")
internal data class ContactAlias(@PrimaryKey val key: String, val contactKey: String, val manual: Boolean, val createdAt: Long)

@Entity(tableName = "contact_resolution", indices = [Index("at")])
internal data class ResolutionRecord(@PrimaryKey(autoGenerate = true) val id: Long = 0, val at: Long,
    val heard: String, val normalized: String, val ranked: String, val decision: String, val selected: String?)

@Dao
internal abstract class ResolutionDao {
    @Query("SELECT * FROM contact_alias ORDER BY key")
    abstract fun aliases(): Flow<List<ContactAlias>>

    @Query("SELECT * FROM contact_alias WHERE `key`=:key")
    abstract suspend fun get(key: String): ContactAlias?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract suspend fun put(alias: ContactAlias)

    @Query("DELETE FROM contact_alias WHERE `key`=:key")
    abstract suspend fun remove(key: String)

    @Transaction
    open suspend fun learn(key: String, contact: String, now: Long) {
        val old = get(key)
        when {
            old == null -> put(ContactAlias(key, contact, false, now))
            !old.manual && old.contactKey != contact -> remove(key)
        }
    }

    @Insert
    abstract suspend fun log(record: ResolutionRecord)

    @Query("DELETE FROM contact_resolution WHERE at < :before")
    abstract suspend fun expire(before: Long)
}
