package com.kanhaji.vaani.data.library

import androidx.room.*
import com.kanhaji.vaani.domain.library.ReferenceAccessException
import com.kanhaji.vaani.domain.library.ReferenceDocument
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "reference_documents")
internal data class ReferenceRow(
    @PrimaryKey val id: String,
    val title: String,
    val summary: String,
    val body: String,
    val importedAt: Long,
    val book: String? = null,
    @ColumnInfo(defaultValue = "0") val bookIndex: Boolean = false
) {
    fun toDocument() = ReferenceDocument(id, title, summary, body, importedAt, book, bookIndex)
}

internal data class ReferenceSummary(val id: String, val title: String, val summary: String, val book: String?, val bookIndex: Boolean)

@Dao
internal interface ReferenceLibraryDao {
    @Query("SELECT id, title, summary, book, bookIndex FROM reference_documents ORDER BY book COLLATE NOCASE, bookIndex DESC, title COLLATE NOCASE, id")
    fun observe(): Flow<List<ReferenceSummary>>

    @Query("SELECT * FROM reference_documents WHERE id = :id")
    suspend fun get(id: String): ReferenceRow?

    @Query("""
        SELECT entry.* FROM reference_documents AS entry
        WHERE entry.id IN (:ids) AND entry.book IS NOT NULL AND NOT EXISTS (
            SELECT 1 FROM reference_documents AS sibling
            WHERE sibling.book = entry.book AND sibling.id NOT IN (:ids)
        )
    """)
    suspend fun selected(ids: List<String>): List<ReferenceRow>

    @Query("SELECT EXISTS(SELECT 1 FROM reference_documents WHERE book = :book COLLATE NOCASE AND bookIndex = 1 AND id != :id)")
    suspend fun hasOtherIndex(book: String, id: String): Boolean

    @Query("SELECT EXISTS(SELECT 1 FROM reference_documents WHERE book = :book COLLATE NOCASE)")
    suspend fun hasBook(book: String): Boolean

    @Upsert suspend fun upsert(row: ReferenceRow)
    @Insert suspend fun insertAll(rows: List<ReferenceRow>)

    @Query("DELETE FROM reference_documents WHERE book = :book")
    suspend fun removeBook(book: String): Int

    @Transaction suspend fun replaceBook(book: String, rows: List<ReferenceRow>) {
        if (removeBook(book) == 0) throw ReferenceAccessException("This book is no longer in the library.")
        insertAll(rows)
    }

    @Transaction suspend fun addBook(book: String, rows: List<ReferenceRow>) {
        if (hasBook(book)) {
            throw ReferenceAccessException("A book with this name already exists. Enter a different book name.")
        }
        insertAll(rows)
    }

    @Transaction suspend fun save(row: ReferenceRow) {
        if (row.bookIndex) {
            val book = row.book ?: throw ReferenceAccessException("Enter a book name for this index.")
            if (hasOtherIndex(book, row.id)) {
                throw ReferenceAccessException("This book already has an index. Change or remove its current index first.")
            }
        }
        upsert(row)
    }
    @Query("DELETE FROM reference_documents WHERE id = :id")
    suspend fun remove(id: String)
}
