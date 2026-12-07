package app.vent

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalInspectionMode
import app.vent.ui.theme.VentTheme
import app.vent.ui.theme.spacing
import app.vent.ui.theme.success
import kotlinx.coroutines.launch
import androidx.compose.ui.tooling.preview.Preview

@Composable
internal fun OrganizerOperations(
    screen: VentScreen,
    ui: VentUiState,
    dispatch: (VentAction) -> Unit,
    onSignOut: (() -> Unit)? = null,
) {
    if (ui.role != Role.ORGANIZER) return
    Column(Modifier.fillMaxSize().safeDrawingPadding()) {
        if (screen == VentScreen.SETUP) {
            Text("Settings", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.padding(horizontal = MaterialTheme.spacing.lg, vertical = MaterialTheme.spacing.md))
            OperationsPage(Modifier.fillMaxSize().weight(1f)) {
                SetupOperations(ui, dispatch, onSignOut)
            }
        } else {
            OperationsPage(Modifier.fillMaxWidth().weight(1f)) {
                when (screen) {
                    VentScreen.DOOR -> DoorOperations(ui, dispatch)
                    VentScreen.OCCUPANCY -> OccupancyOperations(ui, dispatch)
                    else -> LiveOperations(ui, dispatch)
                }
            }
        }
    }
}

@Composable
private fun OperationsPage(
    modifier: Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    val space = MaterialTheme.spacing
    Box(modifier, contentAlignment = Alignment.TopCenter) {
        Column(
            Modifier
                .widthIn(max = space.detailBreakpoint)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(space.lg),
            verticalArrangement = Arrangement.spacedBy(space.lg),
            content = content,
        )
    }
}

@Composable
private fun OpsCard(content: @Composable ColumnScope.() -> Unit) {
    val space = MaterialTheme.spacing
    Card(
        Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
    ) {
        Column(Modifier.fillMaxWidth().padding(space.lg), verticalArrangement = Arrangement.spacedBy(space.md), content = content)
    }
}

@Composable
private fun OpsBadge(
    label: String,
    emphasized: Boolean = false,
) {
    val scheme = MaterialTheme.colorScheme
    val space = MaterialTheme.spacing
    Surface(
        shape = MaterialTheme.shapes.extraLarge,
        color = if (emphasized) scheme.primary else scheme.primaryContainer,
        contentColor = if (emphasized) scheme.onPrimary else scheme.onPrimaryContainer,
    ) {
        Text(label, Modifier.padding(horizontal = space.sm, vertical = space.xs), style = MaterialTheme.typography.labelSmall)
    }
}

@Composable
private fun OpsHeading(
    icon: ImageVector,
    title: String,
    detail: String? = null,
) {
    val space = MaterialTheme.spacing
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(space.sm)) {
        Icon(icon, null, tint = MaterialTheme.colorScheme.primary)
        Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
        detail?.let { Text(it, style = MaterialTheme.typography.labelSmall) }
    }
}

@Composable
private fun DoorOperations(
    ui: VentUiState,
    dispatch: (VentAction) -> Unit,
) {
    val space = MaterialTheme.spacing
    var showGates by rememberSaveable { mutableStateOf(false) }
    var search by rememberSaveable { mutableStateOf("") }
    var scanReceived by rememberSaveable { mutableStateOf(false) }
    var manualPass by rememberSaveable { mutableStateOf(false) }
    var token by remember { mutableStateOf("") }
    var verifying by remember { mutableStateOf(false) }
    var verified by remember { mutableStateOf<Boolean?>(null) }
    val verifier = LocalPassVerifier.current
    val scope = rememberCoroutineScope()

    fun verifyPass(code: String) {
        if (verifying) return
        scanReceived = true
        verifying = true
        verified = null
        scope.launch {
            try {
                checkNotNull(verifier).verify(code)
                verified = true
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                verified = false
            } finally {
                verifying = false
            }
        }
    }
    OpsCard {
        OpsHeading(Icons.Outlined.MeetingRoom, "Current gate")
        Text("${ui.session.room} · ${ui.activeGate}", style = MaterialTheme.typography.titleLarge)
    }
    Surface(
        Modifier.fillMaxWidth().aspectRatio(1.4f),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.inverseSurface,
        contentColor = MaterialTheme.colorScheme.inverseOnSurface,
    ) {
        if (scanReceived) {
            Column(
                Modifier.padding(space.lg),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                if (verifying) {
                    CircularProgressIndicator()
                    Text("Verifying pass…")
                } else {
                    Icon(
                        if (verified == true) Icons.Outlined.CheckCircle else Icons.Outlined.ErrorOutline,
                        null,
                        tint = if (verified == true) MaterialTheme.colorScheme.success else MaterialTheme.colorScheme.error,
                    )
                    Text(
                        if (verified == true) {
                            "Pass verified for this event"
                        } else {
                            "Pass not verified. It may be invalid, expired, or unavailable offline."
                        },
                    )
                }
                TextButton({ scanReceived = false }) { Text("Scan another code") }
            }
        } else if (LocalInspectionMode.current) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text("Align QR code") }
        } else {
            CheckInCamera(
                Modifier.fillMaxSize(),
                onCode = ::verifyPass,
                onClose = { dispatch(VentAction.Navigate(VentScreen.ORGANIZER)) },
                onManual = {
                    scanReceived = true
                    verified = null
                    manualPass = true
                },
            )
        }
    }
    OutlinedTextField(
        search,
        { search = it },
        Modifier.fillMaxWidth(),
        singleLine = true,
        label = { Text("Search registered attendees") },
        leadingIcon = { Icon(Icons.Outlined.Search, null) },
    )
    if (search.isNotBlank()) {
        val matches =
            ui.attendees
                .filter { it.contains(search.trim(), ignoreCase = true) }
                .sorted()
                .take(10)
        OpsCard {
            if (matches.isEmpty()) Text("No matching attendees")
            matches.forEach { Text(it) }
        }
    }
    OpsHeading(Icons.Outlined.History, "Recent Door Scans")
    OpsCard { Text("No staff scan history is available.") }
    OutlinedButton({ showGates = true }, Modifier.fillMaxWidth()) { Text("Switch gate") }
    OutlinedButton({
        scanReceived = true
        verified = null
        manualPass = true
    }, Modifier.fillMaxWidth()) { Text("Enter pass code") }
    if (manualPass) {
        AlertDialog(
            onDismissRequest = { manualPass = false },
            title = { Text("Verify event pass") },
            text = { OutlinedTextField(token, { token = it.take(4096) }, label = { Text("Signed pass code") }) },
            confirmButton = {
                Button(
                    {
                        manualPass = false
                        verifyPass(token)
                        token = ""
                    },
                    enabled = token.isNotBlank() && !verifying,
                ) { Text("Verify pass") }
            },
            dismissButton = { TextButton({ manualPass = false }) { Text("Cancel") } },
        )
    }
    if (showGates) {
        AlertDialog(
            onDismissRequest = { showGates = false },
            title = { Text("Select gate") },
            text = {
                Column {
                    listOf("West Door 2", "East Door 1").forEach { gate ->
                        TextButton({
                            dispatch(VentAction.SelectGate(gate))
                            showGates = false
                        }) { Text(gate) }
                    }
                }
            },
            confirmButton = { TextButton({ showGates = false }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun OccupancyOperations(
    ui: VentUiState,
    dispatch: (VentAction) -> Unit,
) {
    val space = MaterialTheme.spacing
    val sessions = (if (ui.liveEventData) ui.sessionDetails.keys else SummitSession.entries + ui.sessionDetails.keys).distinct()

    fun hall(session: SummitSession): String = ui.sessionDetails[session]?.room ?: session.room
    val halls = sessions.groupBy(::hall)
    var activeHall by rememberSaveable { mutableStateOf(hall(ui.session)) }
    val hallSessions = halls[activeHall] ?: listOf(ui.session)
    var selectedName by rememberSaveable { mutableStateOf(ui.session.name) }
    val selected = hallSessions.firstOrNull { it.name == selectedName } ?: hallSessions.first()
    val rows = if (selected == ui.session) ui.venueRows else ui.seating[selected]?.rows ?: if (ui.liveEventData) emptyList() else initialVenueRows()
    val assignedLabels =
        ui.seatAssignments[selected]
            .orEmpty()
            .values
            .toSet()
    val layoutSeats = rows.flatMap { it.seats }
    val capacity = layoutSeats.count { it.availability != SeatAvailability.BLOCKED }
    val assigned = layoutSeats.count { it.label in assignedLabels && it.availability != SeatAvailability.BLOCKED }
    val ratio = if (capacity == 0) 0f else (assigned.toFloat() / capacity).coerceIn(0f, 1f)
    OpsCard {
        OpsHeading(Icons.Outlined.EventSeat, ui.sessionDetails[selected]?.title ?: selected.title, hall(selected))
        Text("Room assignments", style = MaterialTheme.typography.titleSmall)
        LinearProgressIndicator({ ratio }, Modifier.fillMaxWidth())
        Text("$assigned of $capacity assigned", style = MaterialTheme.typography.labelLarge)
        Row(horizontalArrangement = Arrangement.spacedBy(space.sm)) {
            OccupancyMetric("Usable seats", capacity, Modifier.weight(1f))
            OccupancyMetric("Assigned seats", assigned, Modifier.weight(1f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(space.sm)) {
            OccupancyMetric("Unassigned seats", capacity - assigned, Modifier.weight(1f))
            OccupancyMetric("Blocked seats", layoutSeats.size - capacity, Modifier.weight(1f))
        }
    }
    OpsHeading(Icons.Outlined.BarChart, "Hall Overview")
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(space.sm)) {
        halls.keys.forEach { room ->
            FilterChip(room == hall(selected), { activeHall = room }, { Text(room) })
        }
    }
    if (hallSessions.size > 1) {
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(space.sm)) {
            hallSessions.forEach { session ->
                FilterChip(session == selected, { selectedName = session.name }, {
                    Text(ui.sessionDetails[session]?.title ?: session.title, maxLines = 1)
                })
            }
        }
    }
    OpsCard {
        OpsHeading(Icons.Outlined.Chair, "Spatial Distribution")
        val seatColor = MaterialTheme.colorScheme.primary
        val availableColor = MaterialTheme.colorScheme.secondaryContainer
        val blockedColor = MaterialTheme.colorScheme.outlineVariant
        Canvas(Modifier.fillMaxWidth().height(space.heroIcon * 2).alpha(.6f)) {
            rows.forEachIndexed { row, seats ->
                seats.seats.forEachIndexed { index, seat ->
                    val x = size.width * (index + 1) / (seats.seats.size + 1)
                    val y = size.height * (row + 1) / (rows.size + 1)
                    drawCircle(
                        when {
                            seat.availability == SeatAvailability.BLOCKED -> blockedColor
                            seat.label in assignedLabels -> seatColor
                            else -> availableColor
                        },
                        radius = size.minDimension / 55f,
                        center = Offset(x, y),
                    )
                }
            }
        }
        OutlinedButton({
            dispatch(VentAction.OpenSession(selected))
            dispatch(VentAction.Navigate(VentScreen.SEAT))
        }, Modifier.fillMaxWidth()) { Text("View event map") }
    }
    OpsCard {
        OpsHeading(Icons.Outlined.AssignmentTurnedIn, "End of Session Actions")
        Button({ dispatch(VentAction.Navigate(VentScreen.WRAPPED)) }, Modifier.fillMaxWidth()) { Text("View event recap") }
    }
}

@Composable
private fun OccupancyMetric(
    label: String,
    count: Int,
    modifier: Modifier,
) {
    Surface(modifier, shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surfaceContainerLow) {
        Column(Modifier.padding(MaterialTheme.spacing.md)) {
            if (label == "Blocked seats" && count > 0) {
                Icon(
                    Icons.Outlined.WarningAmber,
                    "Blocked seats",
                    tint = MaterialTheme.colorScheme.error,
                )
            }
            Text(label, style = MaterialTheme.typography.labelMedium)
            Text(
                count.toString(),
                style = MaterialTheme.typography.headlineSmall,
                color = if (label == "Blocked seats" && count > 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}

@Composable
private fun LiveOperations(
    ui: VentUiState,
    dispatch: (VentAction) -> Unit,
) {
    val space = MaterialTheme.spacing
    var create by rememberSaveable { mutableStateOf(false) }
    var ending by rememberSaveable { mutableStateOf<String?>(null) }
    val poll = ui.questDefinitions.lastOrNull { it.kind == "Poll" && it.phase == QuestPhase.LIVE && (!ui.liveEventData || it.sessionId == ui.session.name) }
    OpsCard {
        OpsHeading(Icons.Outlined.Tune, ui.sessionDetails[ui.session]?.title ?: ui.session.title)
        Text("${ui.session.room} · ${ui.session.time}", style = MaterialTheme.typography.labelLarge)
    }
    if (poll == null) {
        OpsCard {
            Icon(Icons.Outlined.HowToVote, null, Modifier.size(space.heroIcon))
            Text("No live poll", style = MaterialTheme.typography.headlineSmall)
            Text("Publish a poll quest to collect attendee votes.")
            Button({ create = true }, Modifier.fillMaxWidth().height(space.action)) { Text("Create poll") }
        }
    } else {
        OpsCard {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(space.sm)) {
                val statusColor = if (ui.pollPaused) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.success
                Icon(if (ui.pollPaused) Icons.Outlined.Pause else Icons.Outlined.Circle, null, tint = statusColor)
                Text(if (ui.pollPaused) "Paused" else "Live", color = statusColor)
            }
            Text(poll.prompt, style = MaterialTheme.typography.titleLarge)
            val answers = ui.questResponses.values.mapNotNull { it[poll.title] }
            poll.options.forEach { option ->
                val count = answers.count { it == option }
                val share = if (answers.isEmpty()) 0f else count.toFloat() / answers.size
                Row {
                    Text(option, Modifier.weight(1f))
                    Text("${(share * 100).toInt()}%", style = MaterialTheme.typography.labelLarge)
                }
                LinearProgressIndicator({ share }, Modifier.fillMaxWidth().height(space.xxxl))
            }
            Text("${answers.size} votes", style = MaterialTheme.typography.labelLarge)
            if (ui.pollPaused) {
                Button({ dispatch(VentAction.TogglePoll) }, Modifier.fillMaxWidth().height(space.action)) {
                    Text("Resume voting")
                }
            } else {
                OutlinedButton(
                    { dispatch(VentAction.TogglePoll) },
                    Modifier.fillMaxWidth().height(space.action),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.tertiary),
                ) {
                    Icon(Icons.Outlined.Pause, null)
                    Text("Pause voting")
                }
            }
            TextButton({ ending = poll.title }) { Text("End poll", color = MaterialTheme.colorScheme.error) }
        }
    }
    if (create) {
        CreateQuestDialog({ create = false }, initialKind = "Poll") {
            dispatch(VentAction.PublishQuest(it))
            create = false
        }
    }
    ending?.let { title ->
        AlertDialog(
            onDismissRequest = { ending = null },
            title = { Text("End poll?") },
            text = { Text("Voting closes for all attendees. Existing results are kept.") },
            confirmButton = {
                TextButton({
                    dispatch(VentAction.SetQuestPhase(title, QuestPhase.ENDED))
                    ending = null
                }) { Text("End poll", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton({ ending = null }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun SetupOperations(
    ui: VentUiState,
    dispatch: (VentAction) -> Unit,
    onSignOut: (() -> Unit)?,
) {
    val space = MaterialTheme.spacing
    var title by rememberSaveable(ui.eventTitle) { mutableStateOf(ui.eventTitle) }
    var previewSeed by rememberSaveable(ui.eventAccent) { mutableStateOf(ui.eventAccent) }
    var previewReady by rememberSaveable { mutableStateOf(false) }
    var staffEmail by rememberSaveable { mutableStateOf("") }
    val agendaPicker = rememberAttendeeFilePicker { content ->
        if (content != null) dispatch(VentAction.SaveAgendaDraft(parseLocalAgenda(content)))
    }
    LaunchedEffect(previewSeed) {
        previewReady = false
        kotlinx.coroutines.delay(2_000)
        previewReady = true
        dispatch(VentAction.PreviewEventAccent(null))
    }
    DisposableEffect(Unit) { onDispose { dispatch(VentAction.PreviewEventAccent(null)) } }
    VentTheme(accent = previewSeed?.let { Color(it) }) {
        Column(verticalArrangement = Arrangement.spacedBy(space.md)) {
            OpsCard {
                OpsHeading(Icons.Outlined.Palette, "Event setup")
                Text("Set the event title and preview the event palette.", style = MaterialTheme.typography.bodyMedium)
            }
            OpsCard { EventImageSettings() }
            OpsCard {
                OpsHeading(Icons.Outlined.CalendarMonth, "Event details")
                OutlinedTextField(title, { title = it }, Modifier.fillMaxWidth(), label = { Text("Event title") }, singleLine = true)
                Text("${ui.eventStartsAt.substringBefore('T')} – ${ui.eventEndsAt.substringBefore('T')}", style = MaterialTheme.typography.bodyMedium)
                ui.message?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
                OutlinedButton(
                    { dispatch(VentAction.Navigate(VentScreen.SEAT)) },
                    Modifier.fillMaxWidth().heightIn(min = space.buttonMinHeight),
                ) { Text("Manage venue and seating") }
            }
            OpsCard {
                OpsHeading(Icons.Outlined.CalendarMonth, "Event days")
                val calculatedDays = runCatching {
                    (kotlin.time.Instant.parse(ui.eventEndsAt) - kotlin.time.Instant.parse(ui.eventStartsAt)).inWholeDays.toInt() + 1
                }.getOrDefault(ui.eventDays).coerceIn(1, MAX_EVENT_DAYS)
                Text("${calculatedDays} local day${if (calculatedDays == 1) "" else "s"} based on the event date range.", style = MaterialTheme.typography.bodyMedium)
                Text("Update the event start or end date above to change the schedule days.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            OpsCard {
                OpsHeading(Icons.Outlined.UploadFile, "Import agenda")
                Text("Choose a CSV agenda. It is parsed and saved on this device first, so you can review it offline before syncing.", style = MaterialTheme.typography.bodyMedium)
                if (agendaPicker != null) OutlinedButton(agendaPicker, Modifier.fillMaxWidth().heightIn(min = space.buttonMinHeight)) { Text("Choose agenda file") }
                ui.agendaDraft?.let { draft ->
                    Text("${draft.rows.size} sessions · ${draft.rows.map { it.hall }.distinct().size} halls", style = MaterialTheme.typography.titleMedium)
                    if (draft.issues.isNotEmpty()) {
                        draft.issues.take(4).forEach { issue -> Text(issue, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
                    } else {
                        Text(if (draft.pendingSync) "Saved locally · ready to sync" else "Synced to this event", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Button({ dispatch(VentAction.SyncAgendaDraft) }, Modifier.fillMaxWidth(), enabled = draft.pendingSync && !ui.operationBusy) { Text("Review and sync agenda") }
                    }
                    TextButton({ dispatch(VentAction.ClearAgendaDraft) }, enabled = !ui.operationBusy) { Text("Discard local agenda") }
                }
            }
            OpsCard {
                OpsHeading(Icons.Outlined.Badge, "Staff access")
                Text("Invite trusted staff to verify passes and manage entrance check-in. They are activated automatically after verifying this email with OTP.", style = MaterialTheme.typography.bodyMedium)
                OutlinedTextField(
                    value = staffEmail,
                    onValueChange = { staffEmail = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Staff email") },
                    singleLine = true,
                )
                Button(
                    onClick = { dispatch(VentAction.InviteStaff(staffEmail)) },
                    modifier = Modifier.fillMaxWidth().height(space.action),
                    enabled = staffEmail.contains("@") && !ui.operationBusy,
                ) { Text("Invite staff") }
                ui.staffInvitation?.let { invitation ->
                    Text("Staff access invited for ${invitation.email}.", style = MaterialTheme.typography.labelLarge)
                    Text("They should sign in with this exact email. The invitation expires ${invitation.expiresAt}.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            OpsCard {
                OpsHeading(Icons.Outlined.Badge, "Pass preview")
                SummitPassCard(title.ifBlank { ui.eventTitle }, "Attendee name", Modifier.fillMaxWidth(), compact = true)
                Text("This is what attendees see.", style = MaterialTheme.typography.labelLarge)
            }
            if (title.trim() == ui.eventTitle) Text("No changes to save.", style = MaterialTheme.typography.labelLarge)
            Button(
                { dispatch(VentAction.RenameEvent(title)) },
                Modifier.fillMaxWidth().height(space.action),
                enabled =
                    title.isNotBlank() && title.trim() != ui.eventTitle,
            ) {
                Text("Save")
            }
            OutlinedButton(
                { dispatch(VentAction.ToggleEventPublication) },
                Modifier.fillMaxWidth().height(space.action),
                enabled = ui.liveEventData,
            ) {
                Text(if (ui.eventPublished) "Unpublish event" else "Publish event")
            }
            OutlinedButton({ dispatch(VentAction.Navigate(VentScreen.SCHEDULE)) }, Modifier.fillMaxWidth()) {
                Text("Open schedule")
            }
            if (onSignOut != null) TextButton(onSignOut, Modifier.fillMaxWidth()) { Text("Sign out") }
        }
    }
}

@Composable
private fun PalettePreview(scheme: ColorScheme) {
    val space = MaterialTheme.spacing
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(space.lg)) {
        PaletteSwatch("Primary", scheme.primary)
        PaletteSwatch("Secondary", scheme.secondary)
        PaletteSwatch("Tertiary", scheme.tertiary)
        PaletteSwatch("Surface", scheme.surface)
    }
    Spacer(Modifier.height(space.xs))
}

@Composable
private fun PaletteSwatch(
    label: String,
    color: Color,
) {
    val space = MaterialTheme.spacing
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(space.xs)) {
        Surface(Modifier.size(space.huge), shape = MaterialTheme.shapes.extraLarge, color = color) {}
        Text(label, style = MaterialTheme.typography.labelSmall)
    }
}

@Preview @Composable
private fun DoorOperationsPreview() = OperationsPreview(VentScreen.DOOR)

@Preview @Composable
private fun OccupancyOperationsPreview() = OperationsPreview(VentScreen.OCCUPANCY)

@Preview @Composable
private fun LiveOperationsPreview() = OperationsPreview(VentScreen.CONTROLS)

@Preview @Composable
private fun SetupOperationsPreview() = OperationsPreview(VentScreen.SETUP)

@Preview @Composable
private fun DoorOperationsDarkPreview() = OperationsPreview(VentScreen.DOOR, true)

@Preview @Composable
private fun OccupancyOperationsDarkPreview() = OperationsPreview(VentScreen.OCCUPANCY, true)

@Preview @Composable
private fun LiveOperationsDarkPreview() = OperationsPreview(VentScreen.CONTROLS, true)

@Preview @Composable
private fun SetupOperationsDarkPreview() = OperationsPreview(VentScreen.SETUP, true)

@Composable
private fun OperationsPreview(
    screen: VentScreen,
    dark: Boolean = false,
) {
    VentTheme(darkTheme = dark) {
        Surface { OrganizerOperations(screen, VentUiState(role = Role.ORGANIZER), dispatch = {}) }
    }
}
