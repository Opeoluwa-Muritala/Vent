package app.vent

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import app.vent.ui.theme.*

/**
 * 1:1 Pixel-Accurate Implementation of Live.dc.html and Occupancy.dc.html
 * Visual Specifications:
 * - Live.dc.html:
 *     - Back to today link
 *     - 2-Column Responsive Layout:
 *         - Left: Hero (tag "Live", H2, sub), Scan check-ins button, End session danger button
 *         - Right: Poll states (No live poll, Create poll, Live poll with vote progress bars, After event Wrapped button)
 * - Occupancy.dc.html:
 *     - Back to today link
 *     - H1 "Occupancy"
 *     - Hall segments (Main Auditorium A, Hall B)
 *     - 2-Column Responsive Layout:
 *         - Left: Hero (Checked in, 48sp bold 0 of 1), Stats (1 Assigned, 0 Free, 0 Blocked)
 *         - Right: Button .btn.alt "View seating", Card "Unusual check-ins" (Repeat check-ins from one device)
 */
@Composable
internal fun RedesignedLiveControlsScreen(
    uiState: VentUiState,
    dispatch: (VentAction) -> Unit,
) {
    val spacing = MaterialTheme.spacing
    val colors = MaterialTheme.colorScheme
    val keynote = uiState.sessionDetails[uiState.session] ?: if (uiState.liveEventData) {
        SessionDetails("No session selected", "", "", "")
    } else {
        SummitSession.KEYNOTE.let { SessionDetails(it.title, it.time, it.room, it.speaker) }
    }

    var isCreatingPoll by rememberSaveable { mutableStateOf(false) }
    var pollQuestion by remember { mutableStateOf("") }
    var option1 by remember { mutableStateOf("") }
    var option2 by remember { mutableStateOf("") }

    BoxWithConstraints(
        modifier =
            Modifier
                .fillMaxSize()
                .background(colors.background)
                .safeDrawingPadding(),
    ) {
        val isExpanded = maxWidth >= spacing.expandedBreakpoint

        Column(
            modifier =
                Modifier
                    .fillMaxSize()
                    .padding(
                        horizontal = if (isExpanded) spacing.giant else spacing.xxl,
                        vertical = spacing.xxxl,
                    ).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(spacing.gap),
        ) {
            Text(
                text = "Back to today",
                style = MaterialTheme.typography.titleSmall,
                color = colors.primary,
                modifier =
                    Modifier
                        .clickable { dispatch(VentAction.Navigate(VentScreen.ORGANIZER)) }
                        .padding(vertical = spacing.md),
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
                        LiveControlsLeftColumn(keynote = keynote, keynoteSession = uiState.session, dispatch = dispatch)
                    }

                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(spacing.gap),
                    ) {
                        LiveControlsRightColumn(
                            uiState = uiState,
                            isCreatingPoll = isCreatingPoll,
                            pollQuestion = pollQuestion,
                            onPollQuestionChange = { pollQuestion = it },
                            option1 = option1,
                            onOption1Change = { option1 = it },
                            option2 = option2,
                            onOption2Change = { option2 = it },
                            onStartCreatePoll = { isCreatingPoll = true },
                            onLaunchPoll = {
                                dispatch(
                                    VentAction.PublishQuest(
                                        QuestDefinition(
                                            title = pollQuestion.ifBlank { "Live poll" },
                                            kind = "Poll",
                                            prompt = pollQuestion,
                                            points = 5,
                                            options = listOf(option1.ifBlank { "Option 1" }, option2.ifBlank { "Option 2" }),
                                        ),
                                    ),
                                )
                                isCreatingPoll = false
                            },
                            dispatch = dispatch,
                        )
                    }
                }
            } else {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(spacing.gap),
                ) {
                    LiveControlsLeftColumn(keynote = keynote, keynoteSession = uiState.session, dispatch = dispatch)
                    LiveControlsRightColumn(
                        uiState = uiState,
                        isCreatingPoll = isCreatingPoll,
                        pollQuestion = pollQuestion,
                        onPollQuestionChange = { pollQuestion = it },
                        option1 = option1,
                        onOption1Change = { option1 = it },
                        option2 = option2,
                        onOption2Change = { option2 = it },
                        onStartCreatePoll = { isCreatingPoll = true },
                        onLaunchPoll = {
                            dispatch(
                                VentAction.PublishQuest(
                                    QuestDefinition(
                                        title = pollQuestion.ifBlank { "Live poll" },
                                        kind = "Poll",
                                        prompt = pollQuestion,
                                        points = 5,
                                        options = listOf(option1.ifBlank { "Option 1" }, option2.ifBlank { "Option 2" }),
                                    ),
                                ),
                            )
                            isCreatingPoll = false
                        },
                        dispatch = dispatch,
                    )
                }
            }
        }
    }
}

@Composable
private fun LiveControlsLeftColumn(
    keynote: SessionDetails,
    keynoteSession: SummitSession,
    dispatch: (VentAction) -> Unit,
) {
    val spacing = MaterialTheme.spacing
    val colors = MaterialTheme.colorScheme
    var confirmEnd by rememberSaveable { mutableStateOf(false) }

    Surface(shape = VentHeroShape, color = colors.hero, modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(spacing.xl), verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
            SessionStatus(keynote.phase)
            Text(keynote.title, style = MaterialTheme.typography.headlineSmall, color = colors.onHero)
            Text("${keynote.room} · ${keynote.time}", style = MaterialTheme.typography.bodyMedium, color = colors.heroMuted)
        }
    }

    OutlinedButton(
        onClick = { dispatch(VentAction.Navigate(VentScreen.DOOR)) },
        modifier = Modifier.fillMaxWidth().heightIn(min = spacing.buttonMinHeight),
        shape = VentButtonShape,
        border = androidx.compose.foundation.BorderStroke(spacing.xs / 2, colors.primary),
    ) {
        Text("Scan check-ins", color = colors.primary, style = MaterialTheme.typography.labelLarge)
    }

    OutlinedButton(
        onClick = { confirmEnd = true },
        modifier = Modifier.fillMaxWidth().heightIn(min = spacing.buttonMinHeight),
        shape = VentButtonShape,
        border = androidx.compose.foundation.BorderStroke(spacing.xs / 2, colors.error),
        enabled = keynote.phase != SessionPhase.ENDED,
    ) {
        Text("End session", color = colors.error, style = MaterialTheme.typography.labelLarge)
    }
    if (confirmEnd) AlertDialog(onDismissRequest = { confirmEnd = false }, title = { Text("End this session?") },
        text = { Text("Further check-ins will be closed. Attendance records will be kept.") },
        confirmButton = { Button({ confirmEnd = false; dispatch(VentAction.SetSessionPhase(keynoteSession, SessionPhase.ENDED)) }) { Text("End session") } },
        dismissButton = { TextButton({ confirmEnd = false }) { Text("Cancel") } })
}

@Composable
private fun LiveControlsRightColumn(
    uiState: VentUiState,
    isCreatingPoll: Boolean,
    pollQuestion: String,
    onPollQuestionChange: (String) -> Unit,
    option1: String,
    onOption1Change: (String) -> Unit,
    option2: String,
    onOption2Change: (String) -> Unit,
    onStartCreatePoll: () -> Unit,
    onLaunchPoll: () -> Unit,
    dispatch: (VentAction) -> Unit,
) {
    val spacing = MaterialTheme.spacing
    val colors = MaterialTheme.colorScheme
    val poll = uiState.questDefinitions.lastOrNull { it.kind == "Poll" && it.phase == QuestPhase.LIVE && (!uiState.liveEventData || it.sessionId == uiState.session.name) }

    if (isCreatingPoll) {
        Surface(shape = VentCardShape, color = colors.surface, modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(spacing.lg), verticalArrangement = Arrangement.spacedBy(spacing.md)) {
                Text("New poll", style = MaterialTheme.typography.titleLarge)
                Column(verticalArrangement = Arrangement.spacedBy(spacing.xxs)) {
                    Text("Question", style = MaterialTheme.typography.titleSmall)
                    BasicTextField(
                        value = pollQuestion,
                        onValueChange = onPollQuestionChange,
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .height(
                                    spacing.touch,
                                ).background(colors.surfaceVariant, VentInputFieldShape)
                                .padding(horizontal = spacing.gap),
                        decorationBox = { inner ->
                            Box(contentAlignment = Alignment.CenterStart) {
                                if (pollQuestion.isEmpty()) Text("Ask the room", color = colors.onSurfaceVariant)
                                inner()
                            }
                        },
                    )
                }
                Column(verticalArrangement = Arrangement.spacedBy(spacing.xxs)) {
                    Text("Option 1", style = MaterialTheme.typography.titleSmall)
                    BasicTextField(
                        value = option1,
                        onValueChange = onOption1Change,
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .height(
                                    spacing.touch,
                                ).background(colors.surfaceVariant, VentInputFieldShape)
                                .padding(horizontal = spacing.gap),
                        decorationBox = { inner -> Box(contentAlignment = Alignment.CenterStart) { inner() } },
                    )
                }
                Column(verticalArrangement = Arrangement.spacedBy(spacing.xxs)) {
                    Text("Option 2", style = MaterialTheme.typography.titleSmall)
                    BasicTextField(
                        value = option2,
                        onValueChange = onOption2Change,
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .height(
                                    spacing.touch,
                                ).background(colors.surfaceVariant, VentInputFieldShape)
                                .padding(horizontal = spacing.gap),
                        decorationBox = { inner -> Box(contentAlignment = Alignment.CenterStart) { inner() } },
                    )
                }
                Button(
                    onClick = onLaunchPoll,
                    modifier = Modifier.fillMaxWidth().heightIn(min = spacing.buttonMinHeight),
                    shape = VentButtonShape,
                ) {
                    Text("Launch poll", style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    } else if (poll != null) {
        Surface(shape = VentCardShape, color = colors.surface, modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(spacing.lg), verticalArrangement = Arrangement.spacedBy(spacing.md)) {
                Text("Live poll", style = MaterialTheme.typography.titleLarge)
                Text(poll.prompt, style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)

                poll.options.forEachIndexed { index, opt ->
                    Text("$opt · ${poll.id?.let { uiState.pollResults[it] }?.counts?.getOrNull(index) ?: 0}", style = MaterialTheme.typography.bodyMedium)
                    Surface(
                        modifier = Modifier.fillMaxWidth().height(spacing.sm),
                        shape =
                            androidx.compose.foundation.shape
                                .RoundedCornerShape(spacing.xs),
                        color = colors.surfaceVariant,
                    ) {
                    }
                }


                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(spacing.sm)) {
                    OutlinedButton(onClick = {
                        dispatch(VentAction.TogglePoll)
                    }, modifier = Modifier.weight(1f).heightIn(min = spacing.buttonMinHeight), shape = VentButtonShape) {
                        Text(if (uiState.pollPaused) "Resume" else "Pause voting")
                    }
                    OutlinedButton(
                        onClick = { dispatch(VentAction.SetQuestPhase(poll.title, QuestPhase.ENDED)) },
                        modifier = Modifier.weight(1f).heightIn(min = spacing.buttonMinHeight),
                        shape = VentButtonShape,
                        border = androidx.compose.foundation.BorderStroke(spacing.xs / 2, colors.error),
                    ) {
                        Text("End poll", color = colors.error)
                    }
                }
            }
        }
    } else {
        Surface(shape = VentCardShape, color = colors.surface, modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(spacing.lg), verticalArrangement = Arrangement.spacedBy(spacing.md)) {
                Text("No live poll", style = MaterialTheme.typography.titleLarge)
                Button(
                    onClick = onStartCreatePoll,
                    modifier = Modifier.fillMaxWidth().heightIn(min = spacing.buttonMinHeight),
                    shape = VentButtonShape,
                ) {
                    Text("Create poll", style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }

    Surface(shape = VentCardShape, color = colors.surface, modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(spacing.lg), verticalArrangement = Arrangement.spacedBy(spacing.md)) {
            Text("Event finished", style = MaterialTheme.typography.titleLarge)
            Text(
                "Create each attendee's recap. Running it again replaces the earlier one.",
                style = MaterialTheme.typography.bodyMedium,
                color = colors.onSurfaceVariant,
            )
            Button(onClick = { dispatch(VentAction.GenerateWrapped) }, modifier = Modifier.fillMaxWidth().heightIn(min = spacing.buttonMinHeight), shape = VentButtonShape, enabled = !uiState.operationBusy) {
                Text("Generate Wrapped", style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

/**
 * 1:1 Pixel-Accurate Implementation of Occupancy.dc.html
 */
@Composable
internal fun RedesignedOccupancyScreen(
    uiState: VentUiState,
    dispatch: (VentAction) -> Unit,
) {
    val spacing = MaterialTheme.spacing
    val colors = MaterialTheme.colorScheme
    var activeHallTab by rememberSaveable { mutableStateOf("Main Auditorium A") }

    BoxWithConstraints(
        modifier =
            Modifier
                .fillMaxSize()
                .background(colors.background)
                .safeDrawingPadding(),
    ) {
        val isExpanded = maxWidth >= spacing.expandedBreakpoint

        Column(
            modifier =
                Modifier
                    .fillMaxSize()
                    .padding(
                        horizontal = if (isExpanded) spacing.giant else spacing.xxl,
                        vertical = spacing.xxxl,
                    ).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(spacing.gap),
        ) {
            Text(
                text = "Back to today",
                style = MaterialTheme.typography.titleSmall,
                color = colors.primary,
                modifier =
                    Modifier
                        .clickable { dispatch(VentAction.Navigate(VentScreen.ORGANIZER)) }
                        .padding(vertical = spacing.md),
            )

            Text("Occupancy", style = MaterialTheme.typography.headlineLarge)

            if (uiState.liveEventData) {
                val sessions = uiState.sessionDetails.keys.toList()
                if (sessions.isEmpty()) {
                    Surface(shape = VentCardShape, color = colors.surface, modifier = Modifier.fillMaxWidth()) {
                        Text("This event has no sessions yet.", Modifier.padding(spacing.lg), style = MaterialTheme.typography.bodyMedium)
                    }
                } else {
                    sessions.forEach { session ->
                        val details = uiState.sessionDetails.getValue(session)
                        Surface(shape = VentCardShape, color = colors.surface, modifier = Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(spacing.lg), verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
                                Text(details.title, style = MaterialTheme.typography.titleLarge)
                                Text("${details.room} · ${details.time}", style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
                                val occupancy = uiState.occupancy.firstOrNull { it.sessionId == session.name }
                                Text(occupancy?.let { "${it.checkedIn} checked in · ${it.assigned} assigned · ${it.capacity} seats" } ?: "Loading occupancy…", style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                                OutlinedButton(
                                    onClick = {
                                        dispatch(VentAction.OpenSession(session))
                                        dispatch(VentAction.Navigate(VentScreen.SEAT))
                                    },
                                    modifier = Modifier.fillMaxWidth().heightIn(min = spacing.buttonMinHeight),
                                    shape = VentButtonShape,
                                ) { Text("View seating", style = MaterialTheme.typography.labelLarge) }
                            }
                        }
                    }
                }
                return@Column
            }

            Surface(shape = VentSegContainerShape, color = colors.surfaceVariant, modifier = Modifier.fillMaxWidth()) {
                Row(modifier = Modifier.padding(spacing.xs), horizontalArrangement = Arrangement.spacedBy(spacing.xs)) {
                    listOf("Main Auditorium A", "Hall B").forEach { hall ->
                        val active = activeHallTab == hall
                        Surface(
                            shape = VentSegButtonShape,
                            color = if (active) colors.surface else colors.surfaceVariant,
                            modifier = Modifier.weight(1f).height(spacing.actionHeight).clickable { activeHallTab = hall },
                        ) {
                            Box(contentAlignment = Alignment.Center) { Text(hall, style = MaterialTheme.typography.labelMedium) }
                        }
                    }
                }
            }

            if (activeHallTab == "Main Auditorium A") {
                if (isExpanded) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(spacing.gutter)) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(spacing.gap)) {
                            OccupancyLeftContent()
                        }
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(spacing.gap)) {
                            OccupancyRightContent(dispatch = dispatch)
                        }
                    }
                } else {
                    Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(spacing.gap)) {
                        OccupancyLeftContent()
                        OccupancyRightContent(dispatch = dispatch)
                    }
                }
            } else {
                Surface(shape = VentCardShape, color = colors.surface, modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(spacing.lg), verticalArrangement = Arrangement.spacedBy(spacing.md)) {
                        Text("No seats assigned in Hall B", style = MaterialTheme.typography.titleLarge)
                        Button(onClick = {
                            dispatch(VentAction.Navigate(VentScreen.SEAT))
                        }, modifier = Modifier.fillMaxWidth().heightIn(min = spacing.buttonMinHeight), shape = VentButtonShape) {
                            Text("Assign seats", style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun OccupancyLeftContent() {
    val spacing = MaterialTheme.spacing
    val colors = MaterialTheme.colorScheme

    Surface(shape = VentHeroShape, color = colors.hero, modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(spacing.xl), verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
            Text("Checked in", style = MaterialTheme.typography.bodyMedium, color = colors.heroMuted)
            Text("0 of 1", style = MaterialTheme.typography.statBigNumber, color = colors.onHero)
        }
    }

    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(spacing.sm)) {
        OrgStatBox("1", "Assigned", Modifier.weight(1f))
        OrgStatBox("0", "Free", Modifier.weight(1f))
        OrgStatBox("0", "Blocked", Modifier.weight(1f))
    }
}

@Composable
private fun OccupancyRightContent(dispatch: (VentAction) -> Unit) {
    val spacing = MaterialTheme.spacing
    val colors = MaterialTheme.colorScheme

    OutlinedButton(
        onClick = { dispatch(VentAction.Navigate(VentScreen.SEAT)) },
        modifier = Modifier.fillMaxWidth().heightIn(min = spacing.buttonMinHeight),
        shape = VentButtonShape,
        border = androidx.compose.foundation.BorderStroke(spacing.xs / 2, colors.primary),
    ) {
        Text("View seating", color = colors.primary, style = MaterialTheme.typography.labelLarge)
    }

    Surface(shape = VentCardShape, color = colors.surface, modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(spacing.lg), verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
            Text("Unusual check-ins", style = MaterialTheme.typography.titleLarge)
            Text(
                "None to show. Repeat check-ins from one device are listed here.",
                style = MaterialTheme.typography.bodyMedium,
                color = colors.onSurfaceVariant,
            )
        }
    }
}
