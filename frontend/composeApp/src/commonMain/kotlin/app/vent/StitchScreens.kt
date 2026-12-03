package app.vent

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Accessible
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.CloudUpload
import androidx.compose.material.icons.outlined.Email
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.FlashlightOn
import androidx.compose.material.icons.outlined.Group
import androidx.compose.material.icons.automirrored.outlined.HelpOutline
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.lifecycle.viewmodel.compose.viewModel
import app.vent.imports.AttendeeFilter
import app.vent.imports.AttendeeImportIntent
import app.vent.imports.AttendeeImportState
import app.vent.imports.AttendeeImportViewModel
import app.vent.scanner.ScannerEffect
import app.vent.scanner.ScannerIntent
import app.vent.scanner.ScannerViewModel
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
    val livePollQuest = uiState.questDefinitions.firstOrNull { it.kind == "Poll" && it.phase == QuestPhase.LIVE }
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
                                pollAnswerSubmitted = true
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
                            pollAnswerSubmitted = true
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
    val pollIsOpen = pollQuest != null && !uiState.pollPaused && !pollAnswerSubmitted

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
                    text = uiState.confirmedSeat.ifBlank { "C4" },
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
                                pollAnswerSubmitted -> "Answer sent! You earned ${pollQuest.points} points."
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
                        Text(if (pollAnswerSubmitted) "Submitted" else "Submit answer", style = MaterialTheme.typography.labelLarge)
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

@Composable
internal fun ScannerScreen(
    onBack: () -> Unit,
    onScanned: () -> Unit,
) {
    val viewModel = viewModel { ScannerViewModel() }
    val state by viewModel.uiState.collectAsState()
    LaunchedEffect(viewModel) {
        viewModel.effects.collect { effect -> if (effect == ScannerEffect.CheckInCompleted) onScanned() }
    }
    val space = MaterialTheme.spacing
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.inverseSurface) {
        Column(
            Modifier.fillMaxSize().safeDrawingPadding().padding(space.xl),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(space.xl),
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onBack) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Back", tint = MaterialTheme.colorScheme.inverseOnSurface) }
                Spacer(Modifier.weight(1f))
                AssistChip(onClick = {}, label = { Text("●  Vent Live Scanner") })
                Spacer(Modifier.weight(1f))
                IconButton({}) { Icon(Icons.AutoMirrored.Outlined.HelpOutline, "Help", tint = MaterialTheme.colorScheme.inverseOnSurface) }
            }
            Spacer(Modifier.weight(1f))
            Text(
                "Scan the code on the screen or poster",
                color = MaterialTheme.colorScheme.inverseOnSurface,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
            )
            Text("Align QR code within the frame to check in", color = MaterialTheme.colorScheme.outline)
            ScannerFrame(
                Modifier.fillMaxWidth().widthIn(max = space.compactBreakpoint).aspectRatio(1f).clickable {
                    viewModel.onIntent(ScannerIntent.CodeDetected)
                },
            )
            OutlinedButton(onClick = {
                viewModel.onIntent(ScannerIntent.ToggleTorch)
            }, modifier = Modifier.widthIn(min = space.heroIcon * 4).heightIn(min = space.action)) {
                Icon(Icons.Outlined.FlashlightOn, null)
                Spacer(Modifier.width(space.sm))
                Text(if (state.torchEnabled) "Torch on" else "Torch")
            }
            TextButton(onClick = { viewModel.onIntent(ScannerIntent.CodeDetected) }) { Text("Enter code manually") }
            Spacer(Modifier.weight(1f))
        }
    }
}

@Composable private fun ScannerFrame(modifier: Modifier) {
    val outline = MaterialTheme.colorScheme.inversePrimary
    Canvas(modifier.semantics { contentDescription = "QR scanner frame. Tap to simulate a successful scan." }) {
        val corner = size.minDimension / 10
        drawRoundRect(outline.copy(alpha = .35f), style = Stroke(width = corner / 12), cornerRadius = CornerRadius(corner / 2))
        listOf(Offset.Zero, Offset(size.width, 0f), Offset(0f, size.height), Offset(size.width, size.height)).forEach { point ->
            val sx = if (point.x == 0f) 1f else -1f
            val sy = if (point.y == 0f) 1f else -1f
            drawLine(outline, point, Offset(point.x + sx * corner, point.y), corner / 8, StrokeCap.Square)
            drawLine(outline, point, Offset(point.x, point.y + sy * corner), corner / 8, StrokeCap.Square)
        }
        drawLine(outline, Offset(corner / 2, size.height / 2), Offset(size.width - corner / 2, size.height / 2), corner / 16)
    }
}

private data class AttendeeRow(
    val initials: String,
    val department: String,
    val access: Boolean = false,
    val exit: Boolean = false,
)

@Composable
internal fun AttendeeImportScreen(
    emails: Set<String>,
    dispatch: (VentAction) -> Unit,
) {
    var entry by rememberSaveable { mutableStateOf(false) }
    var input by rememberSaveable { mutableStateOf("") }
    var error by rememberSaveable { mutableStateOf<String?>(null) }

    fun add(text: String?) {
        if (text == null || attendeeEmails(text).isEmpty()) {
            error = "No email addresses could be read."
        } else {
            dispatch(VentAction.AddAttendees(text))
            entry = false
            input = ""
            error = null
        }
    }
    val picker = rememberAttendeeFilePicker(::add)
    val viewModel = viewModel { AttendeeImportViewModel() }
    val state by viewModel.uiState.collectAsState()
    Column(Modifier.fillMaxSize().safeDrawingPadding().padding(MaterialTheme.spacing.lg)) {
        Text("Attendees (${emails.size})", style = MaterialTheme.typography.headlineSmall)
        Row(horizontalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.sm)) {
            Button({ if (picker != null) picker() else entry = true }) { Text("Upload CSV") }
            OutlinedButton({ entry = true }) { Text("Add attendees") }
        }
        error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        OutlinedTextField(
            state.query,
            { viewModel.onIntent(AttendeeImportIntent.Search(it)) },
            Modifier.fillMaxWidth(),
            label = { Text("Search email addresses") },
            singleLine = true,
        )
        LazyColumn {
            if (emails.isEmpty()) {
                item {
                    Column(
                        Modifier.fillMaxWidth().padding(MaterialTheme.spacing.xxl),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.md),
                    ) {
                        Icon(Icons.Outlined.Group, null, Modifier.size(MaterialTheme.spacing.heroIcon))
                        Text("No attendees yet", style = MaterialTheme.typography.headlineSmall)
                        Text("Add email addresses or upload a CSV to invite attendees.")
                        Button({ entry = true }) { Text("Add attendees") }
                    }
                }
            }
            items(emails.sorted().filter { it.contains(state.query, ignoreCase = true) }) { email ->
                Row(
                    Modifier.fillMaxWidth().heightIn(min = MaterialTheme.spacing.touch + MaterialTheme.spacing.lg),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(email, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                    AssistChip({}, { Text("Registered") }, leadingIcon = { Icon(Icons.Outlined.CheckCircle, null) })
                }
            }
        }
    }
    if (entry) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { entry = false },
            title = { Text("Add attendees") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.sm)) {
                    OutlinedTextField(
                        input,
                        { input = it.take(1_048_576) },
                        label = { Text("Email addresses") },
                        placeholder = { Text("name@example.com, one per line") },
                    )
                    Text("Or upload a CSV with an email column.", style = MaterialTheme.typography.labelLarge)
                    if (attendeeEmails(input).isEmpty()) Text("Add at least one email.", style = MaterialTheme.typography.labelLarge)
                }
            },
            confirmButton = { Button({ add(input) }, enabled = attendeeEmails(input).isNotEmpty()) { Text("Save attendees") } },
            dismissButton = { TextButton({ entry = false }) { Text("Cancel") } },
        )
    }
}

@Composable private fun AttendeeList(
    state: AttendeeImportState,
    onIntent: (AttendeeImportIntent) -> Unit,
) {
    val space = MaterialTheme.spacing
    val attendees =
        listOf(
            AttendeeRow("AM", "Product"),
            AttendeeRow("BK", "Engineering", exit = true),
            AttendeeRow("CT", "Design", true, true),
            AttendeeRow("DR", "Marketing"),
            AttendeeRow("ES", "Data & Analytics", exit = true),
            AttendeeRow("FH", "Operations", true),
            AttendeeRow("GP", "Legal", exit = true),
        )
    Page("Attendees (68)", actions = {
        IconButton({ onIntent(AttendeeImportIntent.StartImport) }) { Icon(Icons.Outlined.UploadFile, "Import attendees") }
        IconButton({}) { Icon(Icons.AutoMirrored.Outlined.HelpOutline, "Help") }
    }) {
        LazyColumn(contentPadding = PaddingValues(space.xl), verticalArrangement = Arrangement.spacedBy(space.lg)) {
            item {
                OutlinedTextField(state.query, {
                    onIntent(AttendeeImportIntent.Search(it))
                }, Modifier.fillMaxWidth(), placeholder = {
                    Text("Search attendees")
                }, leadingIcon = {
                    Icon(Icons.Outlined.Search, null)
                }, trailingIcon = {
                    if (state.query.isNotEmpty()) {
                        IconButton({
                            onIntent(AttendeeImportIntent.Search(""))
                        }) { Icon(Icons.Outlined.Close, "Clear") }
                    }
                }, singleLine = true)
            }
            item {
                OutlinedCard {
                    Column(Modifier.fillMaxWidth().padding(space.lg), horizontalAlignment = Alignment.CenterHorizontally) {
                        Button({ onIntent(AttendeeImportIntent.StartImport) }, Modifier.fillMaxWidth()) {
                            Icon(Icons.Outlined.CloudUpload, null)
                            Spacer(Modifier.width(space.sm))
                            Text("Upload CSV")
                        }
                        Row(Modifier.padding(vertical = space.md), verticalAlignment = Alignment.CenterVertically) {
                            HorizontalDivider(Modifier.weight(1f))
                            Text("  OR  ")
                            HorizontalDivider(Modifier.weight(1f))
                        }
                        TextButton({ onIntent(AttendeeImportIntent.StartImport) }) {
                            Icon(Icons.Outlined.Email, null)
                            Spacer(Modifier.width(space.sm))
                            Text("Paste list of emails")
                        }
                    }
                }
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(space.sm)) {
                    FilterChip(state.selectedFilter == AttendeeFilter.ALL, {
                        onIntent(AttendeeImportIntent.SelectFilter(AttendeeFilter.ALL))
                    }, { Text("All (68)") }, leadingIcon = { Icon(Icons.Outlined.Check, null) })
                    FilterChip(
                        state.selectedFilter == AttendeeFilter.UNSEATED,
                        {
                            onIntent(AttendeeImportIntent.SelectFilter(AttendeeFilter.UNSEATED))
                        },
                        { Text("Unseated (14)") },
                    )
                    FilterChip(
                        state.selectedFilter == AttendeeFilter.ACCESS,
                        {
                            onIntent(AttendeeImportIntent.SelectFilter(AttendeeFilter.ACCESS))
                        },
                        { Text("Access") },
                        leadingIcon = { Icon(Icons.AutoMirrored.Outlined.Accessible, null) },
                    )
                }
            }
            items(
                attendees.filter {
                    state.query.isBlank() ||
                        it.department.contains(state.query, true) ||
                        it.initials.contains(state.query, true)
                },
            ) { person ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = space.heroIcon)
                        .clickable(onClick = {
                        })
                        .padding(space.md),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Surface(Modifier.size(space.giant), shape = CircleShape, color = MaterialTheme.colorScheme.primaryContainer) {
                        Box(contentAlignment = Alignment.Center) { Text(person.initials, color = MaterialTheme.colorScheme.primary) }
                    }
                    Column(Modifier.padding(horizontal = space.md).weight(1f)) {
                        Text("Attendee ${person.initials}", fontWeight = FontWeight.SemiBold)
                        Text(person.department, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    if (person.access) AssistChip({}, { Text("Access") }, leadingIcon = { Icon(Icons.AutoMirrored.Outlined.Accessible, null) })
                    if (person.exit) AssistChip({}, { Text("Exit row") })
                    Icon(Icons.Outlined.ChevronRight, "Open attendee")
                }
                HorizontalDivider()
            }
        }
    }
}

@Composable private fun ColumnMapping(
    onClose: () -> Unit,
    onReview: () -> Unit,
) {
    val space = MaterialTheme.spacing
    ImportScaffold("Step 2 of 3: Column Mapping", "66% Completed", onClose) {
        Text("✓ Upload    Mapping    Review & Import", style = MaterialTheme.typography.titleMedium)
        OutlinedCard {
            Row(Modifier.fillMaxWidth().padding(space.xl), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.UploadFile, null)
                Column(Modifier.padding(horizontal = space.lg).weight(1f)) {
                    Text("attendees_export.csv", fontWeight = FontWeight.Bold)
                    Text("184 KB · 142 rows found")
                }
                TextButton({}) { Text("Change") }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Field Association", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
            Icon(Icons.Outlined.AutoAwesome, null)
            Text(" 4 of 5 auto-matched")
        }
        Text("Confirm how CSV headers align with Vent database properties.")
        MappingCard("Full Name", "Full Name (Attendee)", "Alice Morgan    Bob K.")
        MappingCard("Work Email", "Work Email", "alice@company.com")
        MappingCard("Department", "Department", "Product    Engineering")
        Button(onReview, Modifier.fillMaxWidth()) { Text("Review & Import") }
    }
}

@Composable private fun MappingCard(
    column: String,
    target: String,
    preview: String,
) {
    val space = MaterialTheme.spacing
    OutlinedCard {
        Column(Modifier.fillMaxWidth().padding(space.xl), verticalArrangement = Arrangement.spacedBy(space.md)) {
            Row {
                Text("CSV COLUMN", modifier = Modifier.weight(1f))
                Text(column, fontWeight = FontWeight.Bold)
                Icon(Icons.Outlined.CheckCircle, "Auto-matched")
            }
            Row {
                Text("Target Field", modifier = Modifier.weight(1f))
                Text("* Required")
            }
            OutlinedButton({}, Modifier.fillMaxWidth()) {
                Text(target, modifier = Modifier.weight(1f))
                Text("⌄")
            }
            Text("Previews:   $preview", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable private fun ImportReview(
    onBack: () -> Unit,
    onDone: () -> Unit,
) {
    val space = MaterialTheme.spacing
    ImportScaffold("Step 3 of 3: Review & Import", "Ready", onBack) {
        Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.errorContainer) {
            Row(Modifier.padding(space.lg)) {
                Icon(Icons.Outlined.ErrorOutline, "Issues", tint = MaterialTheme.colorScheme.error)
                Column(Modifier.padding(start = space.md)) {
                    Text("6 rows need attention", fontWeight = FontWeight.Bold)
                    Text("Fix or skip invalid entries before importing.")
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(space.sm)) {
            FilterChip(true, {}, { Text("All (142)") })
            FilterChip(false, {}, { Text("Issues (6)") })
            FilterChip(false, {}, { Text("Valid (136)") })
        }
        OutlinedCard {
            Column(Modifier.padding(space.lg), verticalArrangement = Arrangement.spacedBy(space.md)) {
                Text("Row 47 · Invalid work email", color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Bold)
                OutlinedTextField("danir.@company.com", {}, Modifier.fillMaxWidth(), label = { Text("Work Email") }, isError = true)
                Row {
                    OutlinedButton({}, Modifier.weight(1f)) { Text("Skip row") }
                    Spacer(Modifier.width(space.sm))
                    Button({}, Modifier.weight(1f)) { Text("Apply fix") }
                }
            }
        }
        OutlinedCard {
            Column(Modifier.padding(space.lg), verticalArrangement = Arrangement.spacedBy(space.md)) {
                Text("Row 92 · Missing department", color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Bold)
                OutlinedButton({}, Modifier.fillMaxWidth()) {
                    Text("Select department", Modifier.weight(1f))
                    Text("⌄")
                }
                OutlinedButton({}, Modifier.fillMaxWidth()) { Text("Skip row") }
            }
        }
        Button(onDone, Modifier.fillMaxWidth()) {
            Icon(Icons.Outlined.UploadFile, null)
            Spacer(Modifier.width(space.sm))
            Text("Import 136 Attendees")
        }
        Text("Skipping 6 problematic rows", Modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable private fun ImportScaffold(
    title: String,
    status: String,
    onClose: () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    val space = MaterialTheme.spacing
    Scaffold(topBar = {
        Row(Modifier.fillMaxWidth().safeDrawingPadding().padding(horizontal = space.xl), verticalAlignment = Alignment.CenterVertically) {
            Text("Import Attendees", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
            IconButton(onClose) { Icon(Icons.Outlined.Close, "Close") }
        }
    }) { padding ->
        LazyColumn(
            Modifier.fillMaxSize().padding(padding).imePadding(),
            contentPadding = PaddingValues(space.xl),
            verticalArrangement = Arrangement.spacedBy(space.lg),
        ) {
            item {
                Row {
                    Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                    Text(status, style = MaterialTheme.typography.titleMedium)
                }
            }
            item { Column(verticalArrangement = Arrangement.spacedBy(space.lg), content = content) }
        }
    }
}
