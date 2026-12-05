package app.vent

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ErrorOutline
import app.vent.ui.theme.spacing

@Composable
internal fun RedesignedDoorCheckInScreen(uiState: VentUiState, dispatch: (VentAction) -> Unit) {
    val space = MaterialTheme.spacing
    var find by rememberSaveable { mutableStateOf(false) }
    var search by rememberSaveable { mutableStateOf("") }
    var manual by rememberSaveable { mutableStateOf(false) }
    var code by remember { mutableStateOf("") }
    var scanAttempt by remember { mutableStateOf(0) }
    var received by remember(uiState.session, scanAttempt) { mutableStateOf(false) }
    val sessions = uiState.sessionDetails.keys
    Column(Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState()).padding(space.lg),
        verticalArrangement = Arrangement.spacedBy(space.md)) {
        Text("Door check-in", style = MaterialTheme.typography.headlineLarge)
        if (uiState.role == Role.ORGANIZER) TextButton({ dispatch(VentAction.Navigate(VentScreen.ORGANIZER)) }) { Text("Back to today") }
        if (uiState.isLoading) {
            CircularProgressIndicator()
            Text("Loading check-in sessions…")
        }
        if (sessions.isEmpty()) Text("No sessions available for check-in.")
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(space.sm)) {
            sessions.forEach { selected ->
                FilterChip(uiState.session == selected, {
                    received = false
                    dispatch(VentAction.OpenSession(selected))
                }, { Text(uiState.sessionDetails[selected]?.title.orEmpty()) }, enabled = !uiState.operationBusy)
            }
        }
        if (sessions.isNotEmpty()) {
            VentPillTabs(listOf("Scan pass", "Find by name"), if (find) 1 else 0) { find = it == 1 }
            if (find) {
                OutlinedTextField(search, { search = it.take(160) }, Modifier.fillMaxWidth(), label = { Text("Search by name or email") })
                val matches = uiState.attendeeRecords.filter { search.isNotBlank() && (it.name.contains(search.trim(), true) || it.email.contains(search.trim(), true)) }.take(20)
                if (search.isNotBlank() && matches.isEmpty()) Text("No matching attendees.")
                matches.forEach { attendee ->
                    ListItem(headlineContent = { Text(attendee.name) }, supportingContent = { Text(attendee.email) }, trailingContent = {
                        Button({ dispatch(VentAction.StaffCheckIn(attendeeId = attendee.id)) }, enabled = !uiState.operationBusy) { Text("Check in") }
                    })
                }
            } else if (!received && !manual && uiState.scanResult == null && uiState.operationError == null && !uiState.operationBusy) {
                key(uiState.session, scanAttempt) {
                    if (LocalInspectionMode.current) Text("Camera view") else CheckInCamera(Modifier.fillMaxWidth().height(space.touch * 7), onCode = {
                        received = true
                        dispatch(VentAction.StaffCheckIn(token = it))
                    }, onClose = {
                        if (uiState.role == Role.ORGANIZER) dispatch(VentAction.Navigate(VentScreen.ORGANIZER)) else find = true
                    }, onManual = { manual = true })
                }
                OutlinedButton({ manual = true }) { Text("Enter pass code") }
            }
        }
        if (uiState.operationBusy) {
            CircularProgressIndicator()
            Text("Checking attendance…")
        }
        uiState.scanResult?.let { result ->
            Icon(Icons.Outlined.CheckCircle, contentDescription = "Attendance confirmed")
            Text(if (result.pointsAwarded == 0) "Already checked in" else "Checked in", style = MaterialTheme.typography.titleLarge)
            result.seatLabel?.let { Text("Seat $it") }
        }
        uiState.operationError?.let {
            Icon(Icons.Outlined.ErrorOutline, contentDescription = "Check-in failed", tint = MaterialTheme.colorScheme.error)
            Text("Not checked in. $it", color = MaterialTheme.colorScheme.error)
        }
        if (received || uiState.scanResult != null || uiState.operationError != null) {
            Button({
                dispatch(VentAction.ResetScan)
                received = false
                scanAttempt++
            }, enabled = !uiState.operationBusy) { Text("Scan next") }
        }
    }
    if (manual) AlertDialog(onDismissRequest = { manual = false }, title = { Text("Enter signed pass code") },
        text = { OutlinedTextField(code, { code = it.take(4096) }, label = { Text("Pass code") }) },
        confirmButton = { Button({
            manual = false
            received = true
            dispatch(VentAction.StaffCheckIn(token = code.trim()))
            code = ""
        }, enabled = code.isNotBlank() && !uiState.operationBusy) { Text("Check in") } },
        dismissButton = { TextButton({ manual = false }) { Text("Cancel") } })
}
