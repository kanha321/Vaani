package com.kanhaji.vaani.domain.library

internal data class ReferenceBookSelection<File>(val index: File?, val chapters: List<File>) {
    val error: String?
        get() = when {
            index == null -> "Select one index file."
            chapters.isEmpty() -> "Select at least one chapter file."
            index in chapters -> "Choose different files for the index and chapters."
            else -> null
        }
}
