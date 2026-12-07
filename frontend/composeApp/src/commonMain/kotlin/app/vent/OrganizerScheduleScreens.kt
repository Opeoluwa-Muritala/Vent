package app.vent

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import app.vent.ui.theme.*

/**
 * 1:1 Pixel-Accurate Implementation of OrgSchedule.dc.html and NewSession.dc.html
 * Visual Specifications:
 * - Schedule View:
 *     - Row between: H1 "Sessions", Link "+ New session"
 *     - Search input "Search sessions"
 *     - Seg buttons: Day 1, Day 2
 *     - Items list: Overlapping avatars, title 15sp, subtitle (time, hall, upcoming), link "Manage" (to Live.dc.html)
 * - New Session View (.col.narrow on mobile, 2-column on desktop):
 *     - Back / Cancel link "Cancel"
 *     - H1 "New session"
 *     - Field "Title", Day seg, Starts/Ends time inputs, Check-in opens/closes inputs, Hall selector
 *     - Session image picker followed by grouped speaker cards with name, role, and photo
 *     - Button .btn "Create session", Sub "Add a title, times, hall and speaker to continue."
 */
@Composable
internal fun RedesignedOrgScheduleScreen(
    uiState: VentUiState,
    dispatch: (VentAction) -> Unit,
) {
    val spacing = MaterialTheme.spacing
    val colors = MaterialTheme.colorScheme

    var isCreatingSession by rememberSaveable { mutableStateOf(false) }
    var selectedDay by rememberSaveable { mutableStateOf(1) }
    var searchQuery by rememberSaveable { mutableStateOf("") }

    if (isCreatingSession) {
        RedesignedNewSessionScreen(
            uiState = uiState,
            initialDay = selectedDay,
            onCancel = { isCreatingSession = false },
            onCreate = { newSessionDetails ->
                dispatch(VentAction.CreateSession(newSessionDetails))
                isCreatingSession = false
            },
        )
        return
    }

    val allSessions = remember(uiState.sessionDetails, uiState.liveEventData) {
        (if (uiState.liveEventData) uiState.sessionDetails.keys.toList() else SummitSession.entries + uiState.sessionDetails.keys).distinct().map { session ->
            val details = uiState.sessionDetails[session] ?: SessionDetails(session.title, session.time, session.room, session.speaker)
            session to details
        }
    }

    val daySessions = remember(allSessions, selectedDay, searchQuery) {
        allSessions.filter { (_, details) ->
            details.day == selectedDay &&
                (searchQuery.isBlank() ||
                    listOf(details.title, details.speaker, details.room).any { it.contains(searchQuery, ignoreCase = true) })
        }
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            .safeDrawingPadding(),
    ) {
        val isExpanded = maxWidth >= spacing.expandedBreakpoint

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(
                    horizontal = if (isExpanded) spacing.giant else spacing.xxl,
                    vertical = spacing.xxxl,
                )
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(spacing.gap),
        ) {
            // Header Row: Sessions + New Session
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Sessions",
                    style = MaterialTheme.typography.headlineLarge,
                    color = colors.onBackground,
                )
                Text(
                    text = "+ New session",
                    style = MaterialTheme.typography.titleSmall,
                    color = colors.primary,
                    modifier = Modifier
                        .clickable { isCreatingSession = true }
                        .padding(vertical = spacing.md),
                )
            }

            // Search Bar
            BasicTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyLarge.copy(color = colors.onBackground),
                cursorBrush = SolidColor(colors.primary),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(spacing.touch)
                    .background(colors.surface, VentInputFieldShape)
                    .padding(horizontal = spacing.gap),
                decorationBox = { inner ->
                    Box(contentAlignment = Alignment.CenterStart) {
                        if (searchQuery.isEmpty()) {
                            Text(
                                text = "Search sessions",
                                style = MaterialTheme.typography.bodyLarge,
                                color = colors.onSurfaceVariant,
                            )
                        }
                        inner()
                    }
                },
            )

            // Day Selector Segment
            Surface(
                shape = VentSegContainerShape,
                color = colors.surfaceVariant,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(spacing.xs),
                    horizontalArrangement = Arrangement.spacedBy(spacing.xs),
                ) {
                    for (day in 1..uiState.eventDays.coerceAtLeast(1)) {
                        val isSelected = selectedDay == day
                        Surface(
                            shape = VentSegButtonShape,
                            color = if (isSelected) colors.surface else colors.surfaceVariant,
                            modifier = Modifier
                                .weight(1f)
                                .height(spacing.actionHeight)
                                .clickable { selectedDay = day },
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = "Day $day",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (isSelected) colors.onSurface else colors.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }

            // Sessions List
            if (daySessions.isEmpty()) {
                Surface(
                    shape = VentCardShape,
                    color = colors.surface,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(spacing.lg),
                        verticalArrangement = Arrangement.spacedBy(spacing.md),
                    ) {
                        Text("No Day $selectedDay sessions yet", style = MaterialTheme.typography.titleLarge)
                        Button(
                            onClick = { isCreatingSession = true },
                            modifier = Modifier.fillMaxWidth().heightIn(min = spacing.buttonMinHeight),
                            shape = VentButtonShape,
                        ) {
                            Text("Create a session", style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
            } else {
                Column(modifier = Modifier.fillMaxWidth()) {
                    daySessions.forEach { (session, details) ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = spacing.md),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(spacing.md),
                        ) {
                            OverlappingAvatars(details.speaker)
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(spacing.xxs),
                            ) {
                                Text(
                                    text = details.title,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = colors.onBackground,
                                )
                                Text(
                                    text = "${details.time} · ${details.room} · Upcoming",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = colors.onSurfaceVariant,
                                )
                            }
                            Text(
                                text = "Manage",
                                style = MaterialTheme.typography.titleSmall,
                                color = colors.primary,
                                modifier = Modifier
                                    .clickable {
                                        dispatch(VentAction.OpenSession(session))
                                        dispatch(VentAction.Navigate(VentScreen.CONTROLS))
                                    }
                                    .padding(spacing.sm),
                            )
                        }
                        HorizontalDivider(color = colors.outline, thickness = spacing.xs / 4)
                    }
                }
            }
        }
    }
}

/**
 * 1:1 Pixel-Accurate Implementation of NewSession.dc.html
 */
@Composable
private fun RedesignedNewSessionScreen(
    uiState: VentUiState,
    initialDay: Int,
    onCancel: () -> Unit,
    onCreate: (SessionDetails) -> Unit,
) {
    val spacing = MaterialTheme.spacing
    val colors = MaterialTheme.colorScheme

    var title by remember { mutableStateOf("") }
    var selectedDay by remember { mutableStateOf(initialDay) }
    var startTime by remember { mutableStateOf("10:00 AM") }
    var endTime by remember { mutableStateOf("11:15 AM") }
    var checkInOpen by remember { mutableStateOf("09:45 AM") }
    var checkInClose by remember { mutableStateOf("10:15 AM") }
    var hall by remember { mutableStateOf("Main Auditorium A") }
    var speakers by remember { mutableStateOf(listOf(SpeakerDetails())) }
    var sessionImage by remember { mutableStateOf<String?>(null) }
    var photoTarget by remember { mutableStateOf(0) }
    val chooseSessionImage = rememberSessionImagePicker { if (it != null) sessionImage = it }
    val chooseSpeaker = rememberSessionImagePicker { image ->
        if (image != null) speakers = speakers.mapIndexed { index, speaker -> if (index == photoTarget) speaker.copy(image = image) else speaker }
    }
    val speakerSummary = speakers.map { listOf(it.name, it.role).filter(String::isNotBlank).joinToString(" · ") }.filter(String::isNotBlank).joinToString(", ")

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            .safeDrawingPadding(),
    ) {
        val isExpanded = maxWidth >= spacing.expandedBreakpoint

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(
                    horizontal = if (isExpanded) spacing.giant else spacing.xxl,
                    vertical = spacing.xxxl,
                )
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(spacing.gap),
        ) {
            Text(
                text = "Cancel",
                style = MaterialTheme.typography.titleSmall,
                color = colors.primary,
                modifier = Modifier
                    .clickable(onClick = onCancel)
                    .padding(vertical = spacing.md),
            )

            SessionHeaderImage(sessionImage, Modifier.fillMaxWidth().height(spacing.huge * 4))
            if (chooseSessionImage != null) OutlinedButton(chooseSessionImage, Modifier.fillMaxWidth()) { Text("Choose session image") }

            Text(
                text = "New session",
                style = MaterialTheme.typography.headlineLarge,
                color = colors.onBackground,
            )

            if (isExpanded) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(spacing.gutter),
                    verticalAlignment = Alignment.Top,
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(spacing.gap),
                    ) {
                        NewSessionFormFields(
                            title = title,
                            onTitleChange = { title = it },
                            selectedDay = selectedDay,
                            onSelectDay = { selectedDay = it },
                            startTime = startTime,
                            onStartTimeChange = { startTime = it },
                            endTime = endTime,
                            onEndTimeChange = { endTime = it },
                            checkInOpen = checkInOpen,
                            onCheckInOpenChange = { checkInOpen = it },
                            checkInClose = checkInClose,
                            onCheckInCloseChange = { checkInClose = it },
                            hall = hall,
                            onHallChange = { hall = it },
                            eventDays = uiState.eventDays,
                        )
                    }

                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(spacing.gap),
                    ) {
                        NewSessionSpeakerFields(
                            speakers = speakers,
                            onSpeakersChange = { speakers = it },
                            onChooseSpeaker = { photoTarget = it; chooseSpeaker?.invoke() },
                            isValid = title.isNotBlank() && speakers.any { it.name.isNotBlank() },
                            onCreate = {
                                onCreate(
                                    SessionDetails(
                                        title = title,
                                        time = "$startTime – $endTime",
                                        room = hall,
                                        speaker = speakerSummary,
                                        headerImage = sessionImage,
                                        speakers = speakers,
                                        day = selectedDay,
                                        hallId = uiState.halls.firstOrNull { it.name == hall }?.id,
                                        checkInOpen = checkInOpen,
                                        checkInClose = checkInClose,
                                    ),
                                )
                            },
                        )
                    }
                }
            } else {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(spacing.gap),
                ) {
                    NewSessionFormFields(
                        title = title,
                        onTitleChange = { title = it },
                        selectedDay = selectedDay,
                        onSelectDay = { selectedDay = it },
                        startTime = startTime,
                        onStartTimeChange = { startTime = it },
                        endTime = endTime,
                        onEndTimeChange = { endTime = it },
                        checkInOpen = checkInOpen,
                        onCheckInOpenChange = { checkInOpen = it },
                        checkInClose = checkInClose,
                        onCheckInCloseChange = { checkInClose = it },
                        hall = hall,
                        onHallChange = { hall = it },
                            eventDays = uiState.eventDays,
                    )
                    NewSessionSpeakerFields(
                        speakers = speakers,
                        onSpeakersChange = { speakers = it },
                        onChooseSpeaker = { photoTarget = it; chooseSpeaker?.invoke() },
                        isValid = title.isNotBlank() && speakers.any { it.name.isNotBlank() },
                        onCreate = {
                            onCreate(
                                SessionDetails(
                                    title = title,
                                    time = "$startTime – $endTime",
                                    room = hall,
                                    speaker = speakerSummary,
                                    headerImage = sessionImage,
                                    speakers = speakers,
                                    day = selectedDay,
                                    hallId = uiState.halls.firstOrNull { it.name == hall }?.id,
                                    checkInOpen = checkInOpen,
                                    checkInClose = checkInClose,
                                ),
                            )
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun NewSessionFormFields(
    title: String,
    onTitleChange: (String) -> Unit,
    selectedDay: Int,
    onSelectDay: (Int) -> Unit,
    startTime: String,
    onStartTimeChange: (String) -> Unit,
    endTime: String,
    onEndTimeChange: (String) -> Unit,
    checkInOpen: String,
    onCheckInOpenChange: (String) -> Unit,
    checkInClose: String,
    onCheckInCloseChange: (String) -> Unit,
    hall: String,
    onHallChange: (String) -> Unit,
    eventDays: Int = 2,
) {
    val spacing = MaterialTheme.spacing
    val colors = MaterialTheme.colorScheme

    // Title input
    Column(verticalArrangement = Arrangement.spacedBy(spacing.sm - spacing.xxs)) {
        Text("Title", style = MaterialTheme.typography.titleSmall)
        OutlinedTextField(title, onTitleChange, Modifier.fillMaxWidth(), label = { Text("Session title") }, singleLine = true)
    }

    // Day selector
    Surface(shape = VentSegContainerShape, color = colors.surfaceVariant, modifier = Modifier.fillMaxWidth()) {
        Row(modifier = Modifier.padding(spacing.xs), horizontalArrangement = Arrangement.spacedBy(spacing.xs)) {
            (1..eventDays).forEach { day ->
                val active = selectedDay == day
                Surface(
                    shape = VentSegButtonShape,
                    color = if (active) colors.surface else colors.surfaceVariant,
                    modifier = Modifier.weight(1f).height(spacing.actionHeight).clickable { onSelectDay(day) },
                ) {
                    Box(contentAlignment = Alignment.Center) { Text("Day $day", style = MaterialTheme.typography.labelMedium) }
                }
            }
        }
    }

    // Starts / Ends
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(spacing.md)) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(spacing.xxs)) {
            Text("Starts", style = MaterialTheme.typography.titleSmall)
            OutlinedTextField(startTime, onStartTimeChange, Modifier.fillMaxWidth(), label = { Text("Starts") }, singleLine = true)
        }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(spacing.xxs)) {
            Text("Ends", style = MaterialTheme.typography.titleSmall)
            OutlinedTextField(endTime, onEndTimeChange, Modifier.fillMaxWidth(), label = { Text("Ends") }, singleLine = true)
        }
    }

    // Check-in opens / closes
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(spacing.md)) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(spacing.xxs)) {
            Text("Check-in opens", style = MaterialTheme.typography.titleSmall)
            OutlinedTextField(checkInOpen, onCheckInOpenChange, Modifier.fillMaxWidth(), label = { Text("Check-in opens") }, singleLine = true)
        }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(spacing.xxs)) {
            Text("Check-in closes", style = MaterialTheme.typography.titleSmall)
            OutlinedTextField(checkInClose, onCheckInCloseChange, Modifier.fillMaxWidth(), label = { Text("Check-in closes") }, singleLine = true)
        }
    }

    // Hall Selector
    Column(verticalArrangement = Arrangement.spacedBy(spacing.xxs)) {
        Text("Hall", style = MaterialTheme.typography.titleSmall)
        OutlinedTextField(hall, onHallChange, Modifier.fillMaxWidth(), label = { Text("Hall name") },
            supportingText = { Text("Enter an existing hall name to reuse it, or a new name to create a hall.") })
    }
}

@Composable
private fun NewSessionSpeakerFields(
    speakers: List<SpeakerDetails>,
    onSpeakersChange: (List<SpeakerDetails>) -> Unit,
    onChooseSpeaker: (Int) -> Unit,
    isValid: Boolean,
    onCreate: () -> Unit,
) {
    val spacing = MaterialTheme.spacing
    val colors = MaterialTheme.colorScheme

    Text("Speakers", style = MaterialTheme.typography.titleSmall)
    Text("Speaker details are grouped here and can become a dedicated speaker page later.", style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
    speakers.forEachIndexed { index, speaker ->
        key(index) {
            Card(colors = CardDefaults.cardColors(containerColor = colors.surfaceContainerLow), modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(spacing.md), verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
                    Text("Speaker ${index + 1}", style = MaterialTheme.typography.titleMedium)
                    OutlinedTextField(
                        value = speaker.name,
                        onValueChange = { value -> onSpeakersChange(speakers.mapIndexed { i, item -> if (i == index) item.copy(name = value) else item }) },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("Name") },
                        singleLine = true,
                    )
                    OutlinedTextField(
                        value = speaker.role,
                        onValueChange = { value -> onSpeakersChange(speakers.mapIndexed { i, item -> if (i == index) item.copy(role = value) else item }) },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("Role") },
                        singleLine = true,
                    )
                    OutlinedButton({ onChooseSpeaker(index) }, Modifier.fillMaxWidth()) {
                        Text(if (speaker.image == null) "Choose speaker image" else "Replace speaker image")
                    }
                    if (speakers.size > 1) TextButton({ onSpeakersChange(speakers.filterIndexed { i, _ -> i != index }) }) { Text("Remove speaker") }
                }
            }
        }
    }
    TextButton({ onSpeakersChange(speakers + SpeakerDetails()) }) { Text("Add more speakers") }

    // Create session button
    Button(
        onClick = onCreate,
        modifier = Modifier.fillMaxWidth().heightIn(min = spacing.buttonMinHeight),
        shape = VentButtonShape,
        enabled = isValid,
    ) {
        Text("Create session", style = MaterialTheme.typography.labelLarge)
    }

    Text(
        "Add a title, times, hall and speaker to continue.",
        style = MaterialTheme.typography.bodyMedium,
        color = colors.onSurfaceVariant,
    )
}
