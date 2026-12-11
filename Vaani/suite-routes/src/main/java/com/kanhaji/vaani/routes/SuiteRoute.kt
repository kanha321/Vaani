package com.kanhaji.vaani.routes

enum class SuiteApp(val packageName: String) {
    DIALER("com.kanhaji.vaani.dialer"),
    CONTACTS("com.kanhaji.vaani.contacts"),
    MESSAGES("com.kanhaji.vaani.messages");

    val routePermission get() = "$packageName.permission.OPEN_SCREEN"
}

enum class SuiteScreen(val owner: SuiteApp) {
    KEYPAD(SuiteApp.DIALER), RECENTS(SuiteApp.DIALER),
    RECORDINGS(SuiteApp.DIALER), TRANSCRIPTS(SuiteApp.DIALER), DIALER_SETTINGS(SuiteApp.DIALER), SCHEDULED_CALLS(SuiteApp.DIALER),
    CONTACTS(SuiteApp.CONTACTS), CONTACT_VIEW(SuiteApp.CONTACTS),
    CONTACT_EDIT(SuiteApp.CONTACTS), CONTACT_NEW(SuiteApp.CONTACTS), CONTACTS_SETTINGS(SuiteApp.CONTACTS),
    INBOX(SuiteApp.MESSAGES), THREAD(SuiteApp.MESSAGES), COMPOSE(SuiteApp.MESSAGES),
    MESSAGES_SETTINGS(SuiteApp.MESSAGES)
}

data class SuiteRoute(
    val screen: SuiteScreen,
    val value: String? = null,
    val numbers: List<String> = emptyList(),
    val draft: String? = null
) {
    fun isValid(): Boolean {
        if (value != null && (value.isBlank() || value.length > 2048 || value.any(Char::isISOControl))) return false
        if (numbers.size > 32 || numbers.any { it.length > 128 || it.isBlank() || it.any(Char::isISOControl) }) return false
        if ((draft?.length ?: 0) > 30_000) return false
        return when (screen) {
            SuiteScreen.CONTACT_VIEW, SuiteScreen.CONTACT_EDIT, SuiteScreen.THREAD -> value != null
            else -> true
        }
    }
}
