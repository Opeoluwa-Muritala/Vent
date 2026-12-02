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
import androidx.compose.ui.text.style.TextOverflow
import app.vent.ui.theme.*

/**
 * 1:1 Pixel-Accurate Implementation of Schedule.dc.html
 * Visual Specifications:
 * - H1 "Schedule" (28sp bold)
 * - Search input: height 48dp, 12dp corner radius, placeholder "Search title, speaker or hall"
 * - Segmented tabs: Day 1, Day 2 (container 14dp radius, pill 11dp, 44dp height)
 * - 2-Column Responsive Layout (.cols):
 *     - Left: Hero card (22dp radius, 18dp padding) with "Up next · 10:00 – 11:15 AM" tag (7dp radius),
 *             H2 22sp bold, overlapping avatars, subtitle, "View session" button.
 *     - Right: Agenda list of .item (border bottom 1px line, avatars, title 15sp, sub 13sp).
 * - Empty state for Day 2: .card (18dp radius) with H2 "No Day 2 sessions yet" and sub text.
 */
@Composable
internal fun SessionsHome(
    ui: VentUiState,
    dispatch: (VentAction) -> Unit,
) {
    val spacing = MaterialTheme.spacing
    val colors = MaterialTheme.colorScheme
    var selectedDay by rememberSaveable { mutableStateOf(1) }
    var searchQuery by rememberSaveable { mutableStateOf("") }
    val organizer = ui.role == DemoRole.ORGANIZER

    val allSessions =
        remember(ui.sessionDetails, ui.liveEventData) {
            (if (ui.liveEventData) ui.sessionDetails.keys.toList() else SummitSession.entries + ui.sessionDetails.keys).distinct().map { session ->
                val details = ui.sessionDetails[session] ?: SessionDetails(session.title, session.time, session.room, session.speaker)
                session to details
            }
        }

    val daySessions =
        remember(allSessions, selectedDay, searchQuery) {
            allSessions.filter { (_, details) ->
                details.day == selectedDay &&
                    (
                        searchQuery.isBlank() ||
                            listOf(details.title, details.speaker, details.room).any { it.contains(searchQuery, ignoreCase = true) }
                    )
            }
        }

    val featuredSession = daySessions.firstOrNull { it.first == SummitSession.KEYNOTE } ?: daySessions.firstOrNull()
    val remainingSessions = if (featuredSession != null) daySessions.filter { it.first != featuredSession.first } else daySessions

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
            // Header Row: Schedule
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Schedule",
                    style = MaterialTheme.typography.headlineLarge,
                    color = colors.onBackground,
                )
                if (organizer) {
                    Text(
                        text = "+ New session",
                        style = MaterialTheme.typography.titleSmall,
                        color = colors.primary,
                        modifier =
                            Modifier
                                .clickable { dispatch(VentAction.Navigate(VentScreen.SETUP)) }
                                .padding(vertical = spacing.md),
                    )
                }
            }

            // Search Bar matching .v input[type=search]
            BasicTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyLarge.copy(color = colors.onBackground),
                cursorBrush = SolidColor(colors.primary),
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .height(spacing.touch)
                        .background(colors.surface, VentInputFieldShape)
                        .padding(horizontal = spacing.gap),
                decorationBox = { innerTextField ->
                    Box(contentAlignment = Alignment.CenterStart) {
                        if (searchQuery.isEmpty()) {
                            Text(
                                text = "Search title, speaker or hall",
                                style = MaterialTheme.typography.bodyLarge,
                                color = colors.onSurfaceVariant,
                            )
                        }
                        innerTextField()
                    }
                },
            )

            // Segmented Control: Day 1, Day 2
            Surface(
                shape = VentSegContainerShape,
                color = colors.surfaceVariant,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(spacing.xs),
                    horizontalArrangement = Arrangement.spacedBy(spacing.xs),
                ) {
                    for (day in 1..ui.eventDays.coerceAtLeast(1)) {
                        val isSelected = selectedDay == day
                        Surface(
                            shape = VentSegButtonShape,
                            color = if (isSelected) colors.surface else colors.surfaceVariant,
                            modifier =
                                Modifier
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

            // Day content
            if (daySessions.isEmpty()) {
                // Empty state card (.card)
                Surface(
                    shape = VentCardShape,
                    color = colors.surface,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(spacing.lg),
                        verticalArrangement = Arrangement.spacedBy(spacing.sm),
                    ) {
                        Text(
                            text = if (searchQuery.isNotBlank()) "No matching sessions" else "No Day $selectedDay sessions yet",
                            style = MaterialTheme.typography.titleLarge,
                            color = colors.onSurface,
                        )
                        Text(
                            text =
                                if (searchQuery.isNotBlank()) {
                                    "Try another title, speaker or hall."
                                } else {
                                    "They appear here once the organizer publishes them."
                                },
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.onSurfaceVariant,
                        )
                    }
                }
            } else if (isExpanded) {
                // 2-Column Responsive Layout (.v.desk .cols)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(spacing.gutter),
                    verticalAlignment = Alignment.Top,
                ) {
                    // Left Column: Hero Up next session
                    Box(modifier = Modifier.weight(1f)) {
                        featuredSession?.let { (session, details) ->
                            ScheduleHeroCard(
                                details = details,
                                onOpen = { dispatch(VentAction.OpenSession(session)) },
                            )
                        }
                    }

                    // Right Column: Agenda item rows
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(spacing.none),
                    ) {
                        remainingSessions.forEach { (session, details) ->
                            ScheduleItemRow(
                                details = details,
                                onClick = { dispatch(VentAction.OpenSession(session)) },
                            )
                        }
                    }
                }
            } else {
                // Mobile Single-Column Layout
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(spacing.gap),
                ) {
                    featuredSession?.let { (session, details) ->
                        ScheduleHeroCard(
                            details = details,
                            onOpen = { dispatch(VentAction.OpenSession(session)) },
                        )
                    }

                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(spacing.none),
                    ) {
                        remainingSessions.forEach { (session, details) ->
                            ScheduleItemRow(
                                details = details,
                                onClick = { dispatch(VentAction.OpenSession(session)) },
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * 1:1 Schedule Hero Card (.hero)
 */
@Composable
private fun ScheduleHeroCard(
    details: SessionDetails,
    onOpen: () -> Unit,
) {
    val spacing = MaterialTheme.spacing
    val colors = MaterialTheme.colorScheme

    Surface(
        shape = VentHeroShape,
        color = colors.hero,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(spacing.xl),
            verticalArrangement = Arrangement.spacedBy(spacing.md - spacing.xxs),
        ) {
            // Tag
            Surface(
                shape = VentTagShape,
                color = colors.live,
            ) {
                Text(
                    text = "Up next · ${details.time}",
                    color = colors.onLive,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(horizontal = spacing.sm + spacing.xs / 4, vertical = spacing.xs),
                )
            }

            // H2 Title
            Text(
                text = details.title,
                style = MaterialTheme.typography.headlineSmall,
                color = colors.onHero,
            )

            // Overlapping Avatars & Hall / Speakers
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(spacing.md),
            ) {
                OverlappingAvatars(details.speaker)
                Column {
                    Text(
                        text = details.speaker,
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.heroMuted,
                    )
                    Text(
                        text = details.room,
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.heroMuted,
                    )
                }
            }

            // Button: View session
            Button(
                onClick = onOpen,
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = spacing.buttonMinHeight),
                shape = VentButtonShape,
                colors =
                    ButtonDefaults.buttonColors(
                        containerColor = colors.primary,
                        contentColor = colors.onPrimary,
                    ),
            ) {
                Text(
                    text = "View session",
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        }
    }
}

/**
 * 1:1 Schedule Item Row (.item)
 */
@Composable
private fun ScheduleItemRow(
    details: SessionDetails,
    onClick: () -> Unit,
) {
    val spacing = MaterialTheme.spacing
    val colors = MaterialTheme.colorScheme

    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .clickable(onClick = onClick),
    ) {
        Row(
            modifier =
                Modifier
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
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "${details.time} · ${details.room} · ${details.speaker}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        // Border bottom 1px line
        HorizontalDivider(
            color = colors.outline,
            thickness = spacing.xs / 4,
        )
    }
}

/**
 * 1:1 Overlapping Avatars (.avs, .av)
 */
@Composable
internal fun OverlappingAvatars(
    speakerNames: String,
    modifier: Modifier = Modifier,
) {
    val spacing = MaterialTheme.spacing
    val colors = MaterialTheme.colorScheme

    val speakers =
        remember(speakerNames) {
            speakerNames
                .split(",", "&", " and ")
                .map { it.trim() }
                .filter { it.isNotBlank() }
                .take(2)
        }

    Row(modifier = modifier) {
        speakers.forEachIndexed { index, name ->
            val initials =
                name
                    .split(" ")
                    .filter { it.isNotBlank() }
                    .take(2)
                    .map { it.first().uppercase() }
                    .joinToString("")
                    .ifBlank { "S" }

            Surface(
                modifier =
                    Modifier
                        .size(spacing.avatarStandard)
                        .offset(x = if (index > 0) -(spacing.sm + spacing.xxs) else spacing.none),
                shape = CircleShape,
                color = colors.primaryContainer,
                border = androidx.compose.foundation.BorderStroke(spacing.xxs, colors.surface),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        text = initials,
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onPrimaryContainer,
                    )
                }
            }
        }
    }
}

@Composable
internal fun VentPillTabs(
    labels: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
) {
    val spacing = MaterialTheme.spacing
    val colors = MaterialTheme.colorScheme
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = spacing.lg, vertical = spacing.xs),
        horizontalArrangement = Arrangement.spacedBy(spacing.xs),
    ) {
        labels.forEachIndexed { index, label ->
            val selected = index == selectedIndex
            Surface(
                modifier = Modifier.heightIn(min = spacing.touch).clickable { onSelect(index) },
                shape = VentSegButtonShape,
                color = if (selected) colors.secondary else colors.surface,
                contentColor = if (selected) colors.onSecondary else colors.onSurfaceVariant,
            ) {
                Box(Modifier.padding(horizontal = spacing.md), contentAlignment = Alignment.Center) {
                    Text(label, style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
}
