package app.vent

import androidx.compose.runtime.Composable
import app.vent.api.ImportEventAttendee

@Composable
internal expect fun rememberAttendeeFilePicker(onRead: (String?) -> Unit): (() -> Unit)?

internal fun attendeeEmails(text: String): Set<String> =
    Regex("""[A-Za-z0-9.!#$%&'*+/=?^_`{|}~-]+@[A-Za-z0-9-]+(?:\.[A-Za-z0-9-]+)+""")
        .findAll(text.take(1_048_576))
        .map { it.value.lowercase() }
        .filter { it.length <= 254 }
        .take(5000)
        .toSet()

internal fun attendeeImportItems(text: String): List<ImportEventAttendee> {
    val bounded = text.take(1_048_576)
    return attendeeEmails(bounded).map { email ->
        val row = bounded.lineSequence().firstOrNull { email in it.lowercase() }.orEmpty()
        val emailStart = row.indexOf(email, ignoreCase = true)
        val suppliedName = if (emailStart >= 0) row.substring(0, emailStart).trim().trim(',', ';', '\t', '"', '\'') else ""
        val name = suppliedName.takeIf { it.isNotBlank() && it.length <= 120 } ?: email.substringBefore('@')
        ImportEventAttendee(name = name, email = email)
    }
}
