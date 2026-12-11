package com.kanhaji.vaani.model

enum class PhoneTypeOption(val label: String) {
    MOBILE("Mobile"),
    HOME("Home"),
    WORK("Work"),
    MAIN("Main"),
    OTHER("Other");

    fun next(): PhoneTypeOption = entries[(ordinal + 1) % entries.size]
}

enum class EmailTypeOption(val label: String) {
    HOME("Home"),
    WORK("Work"),
    OTHER("Other"),
    MOBILE("Mobile");

    fun next(): EmailTypeOption = entries[(ordinal + 1) % entries.size]
}

data class EditablePhoneField(
    val localId: String,
    val number: String = "",
    val type: PhoneTypeOption = PhoneTypeOption.MOBILE
)

data class EditableEmailField(
    val localId: String,
    val address: String = "",
    val type: EmailTypeOption = EmailTypeOption.HOME
)

data class ContactDraft(
    val contactId: String? = null,
    val writableRawContactId: Long? = null,
    val givenName: String = "",
    val familyName: String = "",
    val company: String = "",
    val jobTitle: String = "",
    val phones: List<EditablePhoneField> = listOf(EditablePhoneField("phone_0")),
    val emails: List<EditableEmailField> = emptyList(),
    val note: String = "",
    val isStarred: Boolean = false
)
