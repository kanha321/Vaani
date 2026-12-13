package com.kanhaji.vaani.domain.library

internal class ReferenceBookChoices(documents: List<Pair<String?, String>>) {
    private val idsByBook = documents.mapNotNull { (book, id) -> book?.let { it to id } }
        .groupBy({ it.first }, { it.second })

    val names: List<String> = idsByBook.keys.toList()

    fun selectedBooks(ids: Set<String>): List<String> =
        names.filter { ids.containsAll(idsByBook.getValue(it)) }

    fun documentIds(books: Collection<String>): Set<String> =
        books.flatMap { idsByBook[it].orEmpty() }.toSet()
}
