package app.vent

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import app.vent.ui.theme.*
import app.vent.ui.theme.spacing

@Composable
internal fun EventDetailScreen(
    uiState: VentUiState,
    onAction: (VentAction) -> Unit,
    expanded: Boolean,
) {
    val space = MaterialTheme.spacing
    val colors = MaterialTheme.colorScheme
    val session = uiState.session
    val details = uiState.sessionDetails[session] ?: SessionDetails(session.title, session.time, session.room, session.speaker)
    val livePollQuest = uiState.questDefinitions.firstOrNull { it.kind == "Poll" && it.phase == QuestPhase.LIVE && (!uiState.liveEventData || it.sessionId == session.name) }
    var reminder by rememberSaveable(session) { mutableStateOf(false) }
    var rating by rememberSaveable(session) { mutableStateOf(false) }
    var selectedPollOption by rememberSaveable(session) { mutableStateOf<String?>(null) }
    var pollAnswerSubmitted by rememberSaveable(session) { mutableStateOf(false) }

    Column(
        modifier =
            Modifier
                .fillMaxSize()
                .background(colors.background)
                .safeDrawingPadding()
                .padding(
                    horizontal = if (expanded) space.giant else space.xxl,
                    vertical = space.xxxl,
                ).verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(space.gap),
    ) {
        // Back link: .back { padding: 12px 0; font-size: 14px }
        Text(
            text = "Back to schedule",
            style = MaterialTheme.typography.titleSmall,
            color = colors.primary,
            modifier =
                Modifier
                    .clickable { onAction(VentAction.Navigate(VentScreen.SCHEDULE)) }
                    .padding(vertical = space.md),
        )

        if (expanded) {
            // Desktop 2-Column Responsive Layout (.cols)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(space.gutter),
                verticalAlignment = Alignment.Top,
            ) {
                // Left Column (.col): Photo placeholder, H1 title, subtitle, speakers
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(space.gap),
                ) {
                    SessionLeftContent(details, onAction)
                }

                // Right Column (.col): Seat Card, State Cards (Before check-in, Live poll, Ended)
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(space.gap),
                ) {
                    SessionRightContent(
                        uiState = uiState,
                        details = details,
                        session = session,
                        pollQuest = livePollQuest,
                        selectedPollOption = selectedPollOption,
                        pollAnswerSubmitted = pollAnswerSubmitted,
                        onSelectPollOption = { selectedPollOption = it },
                        onSubmitPollAnswer = { answer ->
                            livePollQuest?.let { quest ->
                                pollAnswerSubmitted = false
                                onAction(VentAction.CompleteQuest(quest.title, answer))
                            }
                        },
                        onOpenPass = { onAction(VentAction.Navigate(VentScreen.PROFILE)) },
                        onGetDirections = { onAction(VentAction.Navigate(VentScreen.SEAT)) },
                        onSetReminder = { reminder = true },
                        onBookmark = { onAction(VentAction.Bookmark(details.title)) },
                        onRateSession = { rating = true },
                    )
                }
            }
        } else {
            // Mobile Single-Column Layout
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(space.gap),
            ) {
                SessionLeftContent(details, onAction)
                SessionRightContent(
                    uiState = uiState,
                    details = details,
                    session = session,
                    pollQuest = livePollQuest,
                    selectedPollOption = selectedPollOption,
                    pollAnswerSubmitted = pollAnswerSubmitted,
                    onSelectPollOption = { selectedPollOption = it },
                    onSubmitPollAnswer = { answer ->
                        livePollQuest?.let { quest ->
                            pollAnswerSubmitted = false
                            onAction(VentAction.CompleteQuest(quest.title, answer))
                        }
                    },
                    onOpenPass = { onAction(VentAction.Navigate(VentScreen.PROFILE)) },
                    onGetDirections = { onAction(VentAction.Navigate(VentScreen.SEAT)) },
                    onSetReminder = { reminder = true },
                    onBookmark = { onAction(VentAction.Bookmark(details.title)) },
                    onRateSession = { rating = true },
                )
            }
        }
    }

    if (reminder) {
        ReminderSheet(
            { reminder = false },
            canSave = uiState.reminders.size < 64 || session in uiState.reminders,
        ) {
            onAction(VentAction.SetReminder(session, it))
        }
    }

    if (rating) {
        AlertDialog(
            onDismissRequest = { rating = false },
            title = { Text("Rate this session", style = MaterialTheme.typography.titleLarge) },
            text = {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(space.xs),
                ) {
                    (1..5).forEach { value ->
                        Surface(
                            shape = VentSegButtonShape,
                            color = colors.surfaceVariant,
                            modifier =
                                Modifier
                                    .weight(1f)
                                    .height(space.actionHeight)
                                    .clickable {
                                        onAction(VentAction.RateSession(session, value))
                                        rating = false
                                    },
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text("$value", style = MaterialTheme.typography.labelMedium)
                            }
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { rating = false }) {
                    Text("Cancel", color = colors.primary)
                }
            },
        )
    }
}

@Composable
private fun SessionLeftContent(
    details: SessionDetails,
    onAction: (VentAction) -> Unit,
) {
    val space = MaterialTheme.spacing
    val colors = MaterialTheme.colorScheme

    // Header image placeholder (.photo { height: 150px })
    Surface(
        shape = VentShapes.large,
        color = colors.surfaceVariant,
        border = androidx.compose.foundation.BorderStroke(space.xs / 2, colors.outline),
        modifier =
            Modifier
                .fillMaxWidth()
                .height(space.sidebarWidth - space.heroIcon),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = "Session header image",
                style = MaterialTheme.typography.bodyMedium,
                color = colors.onSurfaceVariant,
            )
        }
    }

    // H1 Title (font-size: 24px)
    Text(
        text = details.title,
        style = MaterialTheme.typography.headlineMedium,
        color = colors.onBackground,
    )

    // Subtitle (time & room)
    Text(
        text = "${details.time} · ${details.room}",
        style = MaterialTheme.typography.bodyMedium,
        color = colors.onSurfaceVariant,
    )

    // Speakers list with .av.lg (64dp) and "View speaker" subtitle
    val speakers =
        remember(details.speaker) {
            details.speaker
                .split(",", "&", " and ")
                .map { it.trim() }
                .filter { it.isNotBlank() }
        }

    speakers.forEach { speaker ->
        val initials =
            speaker
                .split(" ")
                .filter { it.isNotBlank() }
                .take(2)
                .map { it.first().uppercase() }
                .joinToString("")
                .ifBlank { "S" }

        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .clickable { onAction(VentAction.Navigate(VentScreen.PROFILE)) }
                    .padding(vertical = space.xs),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(space.md),
        ) {
            Surface(
                modifier = Modifier.size(space.avatarLarge),
                shape = CircleShape,
                color = colors.primaryContainer,
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        text = initials,
                        style = MaterialTheme.typography.titleLarge,
                        color = colors.onPrimaryContainer,
                    )
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(space.xxs)) {
                Text(
                    text = speaker,
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.onBackground,
                )
                Text(
                    text = "View speaker",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.primary,
                )
            }
        }
    }
}

@Composable
private fun SessionRightContent(
    uiState: VentUiState,
    details: SessionDetails,
    session: SummitSession,
    pollQuest: QuestDefinition?,
    selectedPollOption: String?,
    pollAnswerSubmitted: Boolean,
    onSelectPollOption: (String) -> Unit,
    onSubmitPollAnswer: (String) -> Unit,
    onOpenPass: () -> Unit,
    onGetDirections: () -> Unit,
    onSetReminder: () -> Unit,
    onBookmark: () -> Unit,
    onRateSession: () -> Unit,
) {
    val space = MaterialTheme.spacing
    val colors = MaterialTheme.colorScheme
    val pollOptions = pollQuest?.options.orEmpty()
    val answered = pollAnswerSubmitted || (pollQuest != null && uiState.questResponses.values.any { pollQuest.title in it })
    val pollIsOpen = pollQuest != null && !uiState.pollPaused && !answered && !uiState.operationBusy

    // Seat Card: .card { .row.between: "Your seat", "C4", "Get directions" }
    Surface(
        shape = VentCardShape,
        color = colors.surface,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(space.lg),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(space.xxs)) {
                Text(
                    text = "Your seat",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.onSurfaceVariant,
                )
                Text(
                    text = uiState.confirmedSeat.ifBlank { "Not assigned" },
                    style = MaterialTheme.typography.seatDisplayNumber,
                    color = colors.onSurface,
                )
            }
            Text(
                text = "Get directions",
                style = MaterialTheme.typography.titleSmall,
                color = colors.primary,
                modifier =
                    Modifier
                        .clickable(onClick = onGetDirections)
                        .padding(vertical = space.md),
            )
        }
    }

    when (details.phase) {
        SessionPhase.UPCOMING -> {
            // State: Before check-in
            Surface(
                shape = VentCardShape,
                color = colors.surface,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(space.lg),
                    verticalArrangement = Arrangement.spacedBy(space.md),
                ) {
                    Text(
                        text = "Checking in",
                        style = MaterialTheme.typography.titleLarge,
                        color = colors.onSurface,
                    )
                    Text(
                        text = "Open your pass and let staff scan it at the door.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.onSurfaceVariant,
                    )
                    Button(
                        onClick = onOpenPass,
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .heightIn(min = space.buttonMinHeight),
                        shape = VentButtonShape,
                        colors =
                            ButtonDefaults.buttonColors(
                                containerColor = colors.primary,
                                contentColor = colors.onPrimary,
                            ),
                    ) {
                        Text("Open my pass", style = MaterialTheme.typography.labelLarge)
                    }
                }
            }

            // Two buttons: Set reminder, Bookmark (.two)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(space.sm + space.xxs),
            ) {
                OutlinedButton(
                    onClick = onSetReminder,
                    modifier =
                        Modifier
                            .weight(1f)
                            .heightIn(min = space.buttonMinHeight),
                    shape = VentButtonShape,
                    border = androidx.compose.foundation.BorderStroke(space.xs / 2, colors.primary),
                ) {
                    Text("Set reminder", color = colors.primary, style = MaterialTheme.typography.labelLarge)
                }
                OutlinedButton(
                    onClick = onBookmark,
                    modifier =
                        Modifier
                            .weight(1f)
                            .heightIn(min = space.buttonMinHeight),
                    shape = VentButtonShape,
                    border = androidx.compose.foundation.BorderStroke(space.xs / 2, colors.primary),
                ) {
                    Text("Bookmark", color = colors.primary, style = MaterialTheme.typography.labelLarge)
                }
            }
        }

        SessionPhase.LIVE -> {
            // State: Checked in, live poll
            Surface(shape = VentTagShape, color = colors.live) {
                Text(
                    text = "✓ Checked in",
                    color = colors.onLive,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(horizontal = space.sm + space.xs / 4, vertical = space.xs),
                )
            }

            Surface(
                shape = VentCardShape,
                color = colors.surface,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(space.lg),
                    verticalArrangement = Arrangement.spacedBy(space.md),
                ) {
                    Text(
                        text = "Live poll",
                        style = MaterialTheme.typography.titleLarge,
                        color = colors.onSurface,
                    )
                    Text(
                        text =
                            when {
                                pollQuest == null -> "The organizer hasn't published a live poll."
                                uiState.pollPaused -> "The organizer paused this poll."
                                answered -> "Answer recorded."
                                else -> "${pollQuest.prompt} Earn ${pollQuest.points} points."
                            },
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.onSurfaceVariant,
                    )

                    pollOptions.forEach { option ->
                        OutlinedButton(
                            onClick = { onSelectPollOption(option) },
                            modifier = Modifier.fillMaxWidth().heightIn(min = space.buttonMinHeight),
                            shape = VentButtonShape,
                            border =
                                androidx.compose.foundation.BorderStroke(
                                    space.xs / 2,
                                    if (selectedPollOption == option) colors.primary else colors.outline,
                                ),
                            colors =
                                ButtonDefaults.outlinedButtonColors(
                                    containerColor = if (selectedPollOption == option) colors.primaryContainer else colors.surface,
                                ),
                            enabled = pollIsOpen,
                        ) {
                            Text(option, color = colors.onSurface, style = MaterialTheme.typography.labelLarge)
                        }
                    }

                    Button(
                        onClick = { selectedPollOption?.let(onSubmitPollAnswer) },
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .heightIn(min = space.buttonMinHeight),
                        shape = VentButtonShape,
                        colors =
                            ButtonDefaults.buttonColors(
                                containerColor = colors.primary,
                                contentColor = colors.onPrimary,
                            ),
                        enabled = selectedPollOption != null && selectedPollOption in pollOptions && pollIsOpen,
                    ) {
                        Text(if (answered) "Submitted" else "Submit answer", style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }

        SessionPhase.ENDED -> {
            // State: Session ended rating card
            Surface(
                shape = VentCardShape,
                color = colors.surface,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(space.lg),
                    verticalArrangement = Arrangement.spacedBy(space.md),
                ) {
                    Text(
                        text = "Session ended",
                        style = MaterialTheme.typography.titleLarge,
                        color = colors.onSurface,
                    )
                    Text(
                        text = "How was it?",
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.onSurfaceVariant,
                    )

                    Surface(
                        shape = VentSegContainerShape,
                        color = colors.surfaceVariant,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(space.xs),
                            horizontalArrangement = Arrangement.spacedBy(space.xs),
                        ) {
                            (1..5).forEach { rate ->
                                val active = uiState.sessionRatings[session] == rate
                                Surface(
                                    shape = VentSegButtonShape,
                                    color = if (active) colors.surface else colors.surfaceVariant,
                                    modifier =
                                        Modifier
                                            .weight(1f)
                                            .height(space.actionHeight)
                                            .clickable { onRateSession() },
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Text("$rate", style = MaterialTheme.typography.labelMedium)
                                    }
                                }
                            }
                        }
                    }

                    Button(
                        onClick = onRateSession,
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .heightIn(min = space.buttonMinHeight),
                        shape = VentButtonShape,
                        colors =
                            ButtonDefaults.buttonColors(
                                containerColor = colors.primary,
                                contentColor = colors.onPrimary,
                            ),
                    ) {
                        Text(
                            text = uiState.sessionRatings[session]?.let { "Rating: $it/5 (Change)" } ?: "Send rating",
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }
                }
            }
        }
    }
}

@Composable private fun EventHero(
    session: SummitSession,
    details: SessionDetails,
    onBack: () -> Unit,
) {
    val space = MaterialTheme.spacing
    val ink = app.vent.ui.theme.SessionHeaderForeground
    Box(Modifier.fillMaxWidth().height(space.action * 4 - space.xs)) {
        val eventCover =
            LocalEventImages.current.images.cover
                ?.url
        if (details.headerImage == null && eventCover != null) {
            RemoteEventImage(eventCover, "Event cover", Modifier.matchParentSize())
        } else if (details.headerImage == null) {
            VenuePhoto(Modifier.matchParentSize())
        } else {
            SessionHeaderImage(details.headerImage, Modifier.matchParentSize())
        }
        if (details.headerImage != null || eventCover != null) {
            Box(Modifier.matchParentSize().background(MaterialTheme.colorScheme.scrim.copy(alpha = .82f)))
        }
        Column(Modifier.fillMaxWidth().safeDrawingPadding().padding(space.lg), verticalArrangement = Arrangement.spacedBy(space.sm)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onBack) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Back to Sessions", tint = ink) }
            }
            Surface(shape = CircleShape, color = MaterialTheme.colorScheme.scrim.copy(alpha = .42f)) {
                Text(
                    session.track,
                    Modifier.padding(horizontal = space.md, vertical = space.xs),
                    color = ink,
                    style = MaterialTheme.typography.labelLarge,
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(space.sm)) {
                Icon(Icons.Outlined.CalendarMonth, null, tint = ink)
                Text("Day ${details.day}", color = ink)
            }
        }
    }
}

@Composable private fun DetailLine(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    value: String,
) {
    Row(horizontalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.md), verticalAlignment = Alignment.CenterVertically) {
        Surface(Modifier.size(MaterialTheme.spacing.giant), shape = CircleShape, color = MaterialTheme.colorScheme.primaryContainer) {
            Box(contentAlignment = Alignment.Center) { Icon(icon, null) }
        }
        Column {
            Text(label, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
            Text(value, style = MaterialTheme.typography.bodyLarge)
        }
    }
}

@Composable private fun SessionDetailRow(
    title: String,
    detail: String,
    status: String,
    onClick: () -> Unit,
) {
    val space = MaterialTheme.spacing
    OutlinedCard(Modifier.padding(horizontal = space.xl).fillMaxWidth().clickable(onClick = onClick)) {
        Row(Modifier.padding(space.lg), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.SemiBold)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(space.xs)) {
                    Icon(Icons.Outlined.Schedule, null, Modifier.size(space.lg))
                    Text(detail, style = MaterialTheme.typography.bodySmall)
                }
            }
            AssistChip(onClick = onClick, label = { Text(status) })
        }
    }
}
