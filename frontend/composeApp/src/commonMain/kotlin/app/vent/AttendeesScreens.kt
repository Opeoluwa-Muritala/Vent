package app.vent

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import app.vent.api.ImportEventAttendee
import app.vent.ui.theme.spacing

@Composable
internal fun RedesignedAttendeesScreen(uiState: VentUiState, dispatch: (VentAction) -> Unit) {
    val space = MaterialTheme.spacing
    var panel by rememberSaveable { mutableStateOf(0) }
    var search by rememberSaveable { mutableStateOf("") }
    var name by rememberSaveable { mutableStateOf("") }
    var email by rememberSaveable { mutableStateOf("") }
    var group by rememberSaveable { mutableStateOf("") }
    var accessible by rememberSaveable { mutableStateOf(false) }
    var csv by rememberSaveable { mutableStateOf("") }
    var nameColumn by rememberSaveable { mutableStateOf(0) }
    var emailColumn by rememberSaveable { mutableStateOf(1) }
    var groupColumn by rememberSaveable { mutableStateOf(-1) }
    var submitted by remember { mutableStateOf(false) }
    val picker = rememberAttendeeFilePicker { csv = it.orEmpty() }
    LaunchedEffect(uiState.operationBusy, uiState.operationError, uiState.message) {
        if (submitted && !uiState.operationBusy && uiState.operationError == null && uiState.message?.contains("imported") == true) {
            panel = 0
            submitted = false
            name = ""; email = ""; group = ""; accessible = false
        }
    }
    Column(Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState()).padding(space.lg),
        verticalArrangement = Arrangement.spacedBy(space.md)) {
        TextButton({ dispatch(VentAction.Navigate(VentScreen.ORGANIZER)) }) { Text("Back to today") }
        Text("Attendees", style = MaterialTheme.typography.headlineLarge)
        when (panel) {
            0 -> {
                OutlinedTextField(search, { search = it }, Modifier.fillMaxWidth(), label = { Text("Search attendees") })
                Row(horizontalArrangement = Arrangement.spacedBy(space.sm)) {
                    Button({ panel = 1 }) { Text("Add attendee") }
                    OutlinedButton({ panel = 2 }) { Text("Import CSV") }
                }
                val attendees = uiState.attendeeRecords.filter { it.name.contains(search, true) || it.email.contains(search, true) }
                if (attendees.isEmpty()) Text("No matching attendees.")
                attendees.forEach { ListItem(headlineContent = { Text(it.name) }, supportingContent = {
                    Text(listOf(it.email, it.group, if (it.needsAccessible) "Accessible seat requested" else "").filter(String::isNotBlank).joinToString(" · "))
                }) }
            }
            1 -> {
                OutlinedTextField(name, { name = it.take(120) }, Modifier.fillMaxWidth(), label = { Text("Name") })
                OutlinedTextField(email, { email = it.take(254) }, Modifier.fillMaxWidth(), label = { Text("Email") })
                OutlinedTextField(group, { group = it.take(120) }, Modifier.fillMaxWidth(), label = { Text("Group (optional)") })
                Row {
                    Checkbox(accessible, { accessible = it })
                    Text("Needs an accessible seat")
                }
                Button({
                    submitted = true
                    dispatch(VentAction.ImportAttendees(listOf(ImportEventAttendee(name.trim(), email.trim().lowercase(), group.trim(), accessible))))
                }, enabled = name.isNotBlank() && attendeeEmails(email.trim()) == setOf(email.trim().lowercase()) && !uiState.operationBusy) { Text("Add attendee") }
            }
            2, 3 -> {
                if (panel == 2) {
                    picker?.let { OutlinedButton(it) { Text("Choose CSV file") } }
                    OutlinedTextField(csv, { csv = it.take(1_048_576) }, Modifier.fillMaxWidth(), label = { Text("CSV with header row") }, minLines = 4)
                    val headers = runCatching { csvRows(csv).firstOrNull().orEmpty() }.getOrDefault(emptyList())
                    ColumnSelector("Name column", headers, nameColumn, false) { nameColumn = it }
                    ColumnSelector("Email column", headers, emailColumn, false) { emailColumn = it }
                    ColumnSelector("Group column", headers, groupColumn, true) { groupColumn = it }
                    Button({ panel = 3 }, enabled = headers.isNotEmpty() && nameColumn != emailColumn) { Text("Review import") }
                } else {
                    val review = reviewCsvAttendees(csv, nameColumn, emailColumn, groupColumn)
                    Text("${review.items.size} ready · ${review.errors.size} errors · ${review.duplicates} duplicates")
                    review.errors.take(20).forEach { Text(it, color = MaterialTheme.colorScheme.error) }
                    Button({
                        submitted = true
                        dispatch(VentAction.ImportAttendees(review.items))
                    }, enabled = review.items.isNotEmpty() && !uiState.operationBusy) { Text("Import ready rows") }
                    OutlinedButton({ panel = 2 }, enabled = !uiState.operationBusy) { Text("Back to columns") }
                }
            }
        }
        if (panel != 0) TextButton({ panel = 0; submitted = false }, enabled = !uiState.operationBusy) { Text("Cancel") }
    }
}

@Composable
private fun ColumnSelector(label: String, headers: List<String>, selected: Int, optional: Boolean, onSelect: (Int) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        OutlinedButton({ expanded = true }, enabled = headers.isNotEmpty()) { Text("$label: ${headers.getOrNull(selected) ?: "None"}") }
        DropdownMenu(expanded, { expanded = false }) {
            if (optional) DropdownMenuItem(text = { Text("None") }, onClick = { onSelect(-1); expanded = false })
            headers.forEachIndexed { index, header ->
                DropdownMenuItem(text = { Text(header) }, onClick = { onSelect(index); expanded = false })
            }
        }
    }
}
