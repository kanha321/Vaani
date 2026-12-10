package com.kanhaji.vaani.model

data class ContactPhone(
    val number: String,
    val label: String = "Mobile"
)

data class Contact(
    val id: String,
    val displayName: String,
    val phones: List<ContactPhone>,
    val photoUri: String? = null,
    val isStarred: Boolean = false
)
