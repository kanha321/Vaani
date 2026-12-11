package com.kanhaji.vaani.model

data class ContactPhone(
    val number: String,
    val label: String = "Mobile"
)

data class ContactLabeledValue(
    val value: String,
    val label: String
)

data class ContactExtraInfo(
    val emails: List<ContactLabeledValue> = emptyList(),
    val organization: String? = null,
    val note: String? = null
)

data class Contact(
    val id: String,
    val displayName: String,
    val phones: List<ContactPhone>,
    val photoUri: String? = null,
    val isStarred: Boolean = false
)
