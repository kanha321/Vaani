package com.kanhaji.vaani.ui.recents

import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import com.kanhaji.core.shell.controller.LocalShellController
import com.kanhaji.vaani.routes.ContactLookup
import com.kanhaji.vaani.routes.SuiteIntents
import com.kanhaji.vaani.routes.SuiteRoute
import com.kanhaji.vaani.routes.SuiteScreen
import com.kanhaji.vaani.ui.components.VaaniContactMenu
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
internal fun RecentNumberActions(number: String, expanded: Boolean, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val shell = LocalShellController.current
    val scope = rememberCoroutineScope()
    VaaniContactMenu(
        expanded = expanded,
        onDismiss = onDismiss,
        onMessage = {
            if (!SuiteIntents.open(context, SuiteRoute(SuiteScreen.THREAD, number))) shell.showSnackbar("No messaging app found")
        },
        onOpenContact = {
            scope.launch {
                val uri = withContext(Dispatchers.IO) { ContactLookup.byNumber(context.contentResolver, number) }
                val route = if (uri == null) SuiteRoute(SuiteScreen.CONTACT_NEW, number)
                    else SuiteRoute(SuiteScreen.CONTACT_VIEW, uri.toString())
                if (!SuiteIntents.open(context, route)) shell.showSnackbar("No contacts app found")
            }
        }
    )
}
