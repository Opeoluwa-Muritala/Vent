package app.vent

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import app.vent.ui.theme.*

/**
 * 1:1 Pixel-Accurate Implementation of Main.dc.html (Organizer Home / Today)
 * Visual Specifications:
 * - Subtitle: "Organizer · TechCon Summit 2025 · Day 1"
 * - H1 "Today" (28sp bold)
 * - 2-Column Responsive Layout (.cols):
 *     - Left Column (.col):
 *         - Hero Section (.hero):
 *             - Tag: "Up next · 10:00 AM" (7dp radius)
 *             - H2 (22sp): "Keynote: The AI-Native Enterprise Architecture"
 *             - Row: Overlapping avatars (ER, MV) + Subtitle "Main Auditorium A"
 *             - Button .btn "Start session"
 *         - 3-Column Statistics Grid (.stats):
 *             - Card 1: <b>0/1</b> Checked in
 *             - Card 2: <b>1/1</b> Seated
 *             - Card 3: <b>4</b> Sessions
 *     - Right Column (.col):
 *         - Button .btn "Scan check-ins" (href Staff.dc.html)
 *         - 2x2 Button Grid (.two):
 *             - Button .btn.alt "Seating" (href Seat.dc.html)
 *             - Button .btn.alt "Attendees" (href Attendees.dc.html)
 *             - Button .btn.alt "Occupancy" (href Occupancy.dc.html)
 *             - Button .btn.alt "Live controls" (href Live.dc.html)
 *         - Card (.card):
 *             - H2 "Unusual check-ins"
 *             - Sub "None to show."
 */
@Composable
internal fun RedesignedOrganizerMainScreen(
    uiState: VentUiState,
    dispatch: (VentAction) -> Unit,
) {
    val spacing = MaterialTheme.spacing
    val colors = MaterialTheme.colorScheme

    val keynote =
        uiState.sessionDetails[SummitSession.KEYNOTE] ?: SummitSession.KEYNOTE.let {
            SessionDetails(it.title, it.time, it.room, it.speaker)
        }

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
            // Header: Subtitle + H1
            Column(verticalArrangement = Arrangement.spacedBy(spacing.xxs)) {
                Text(
                    text = "Organizer · TechCon Summit 2025 · Day 1",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.onSurfaceVariant,
                )
                Text(
                    text = "Today",
                    style = MaterialTheme.typography.headlineLarge,
                    color = colors.onBackground,
                )
            }

            if (isExpanded) {
                // Desktop 2-Column Responsive Layout (.cols)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(spacing.gutter),
                    verticalAlignment = Alignment.Top,
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(spacing.gap),
                    ) {
                        OrganizerMainLeftColumn(keynote = keynote, dispatch = dispatch)
                    }

                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(spacing.gap),
                    ) {
                        OrganizerMainRightColumn(dispatch = dispatch)
                    }
                }
            } else {
                // Mobile Single-Column Layout
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(spacing.gap),
                ) {
                    OrganizerMainLeftColumn(keynote = keynote, dispatch = dispatch)
                    OrganizerMainRightColumn(dispatch = dispatch)
                }
            }
        }
    }
}

@Composable
private fun OrganizerMainLeftColumn(
    keynote: SessionDetails,
    dispatch: (VentAction) -> Unit,
) {
    val spacing = MaterialTheme.spacing
    val colors = MaterialTheme.colorScheme

    // Hero Section
    Surface(
        shape = VentHeroShape,
        color = colors.hero,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(spacing.xl),
            verticalArrangement = Arrangement.spacedBy(spacing.md - spacing.xxs),
        ) {
            Surface(shape = VentTagShape, color = colors.live) {
                Text(
                    text = "Up next · 10:00 AM",
                    color = colors.onLive,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(horizontal = spacing.sm + spacing.xs / 4, vertical = spacing.xs),
                )
            }

            Text(
                text = keynote.title,
                style = MaterialTheme.typography.headlineSmall,
                color = colors.onHero,
            )

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(spacing.md),
            ) {
                OverlappingAvatars(keynote.speaker)
                Text(
                    text = keynote.room,
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.heroMuted,
                )
            }

            Button(
                onClick = { dispatch(VentAction.Navigate(VentScreen.CONTROLS)) },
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
                Text("Start session", style = MaterialTheme.typography.labelLarge)
            }
        }
    }

    // 3-Column Stats Grid (.stats)
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(spacing.sm),
    ) {
        OrgStatBox(number = "0/1", label = "Checked in", modifier = Modifier.weight(1f))
        OrgStatBox(number = "1/1", label = "Seated", modifier = Modifier.weight(1f))
        OrgStatBox(number = "4", label = "Sessions", modifier = Modifier.weight(1f))
    }
}

@Composable
private fun OrganizerMainRightColumn(dispatch: (VentAction) -> Unit) {
    val spacing = MaterialTheme.spacing
    val colors = MaterialTheme.colorScheme

    // Primary Button: Scan check-ins
    Button(
        onClick = { dispatch(VentAction.Navigate(VentScreen.DOOR)) },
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
        Text("Scan check-ins", style = MaterialTheme.typography.labelLarge)
    }

    // 2x2 Grid of Alternative Buttons (.two)
    Column(verticalArrangement = Arrangement.spacedBy(spacing.md - spacing.xxs)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(spacing.md - spacing.xxs),
        ) {
            OutlinedButton(
                onClick = { dispatch(VentAction.Navigate(VentScreen.SEAT)) },
                modifier =
                    Modifier
                        .weight(1f)
                        .heightIn(min = spacing.buttonMinHeight),
                shape = VentButtonShape,
                border = androidx.compose.foundation.BorderStroke(spacing.xs / 2, colors.primary),
            ) {
                Text("Seating", color = colors.primary, style = MaterialTheme.typography.labelLarge)
            }
            OutlinedButton(
                onClick = { dispatch(VentAction.Navigate(VentScreen.PEOPLE)) },
                modifier =
                    Modifier
                        .weight(1f)
                        .heightIn(min = spacing.buttonMinHeight),
                shape = VentButtonShape,
                border = androidx.compose.foundation.BorderStroke(spacing.xs / 2, colors.primary),
            ) {
                Text("Attendees", color = colors.primary, style = MaterialTheme.typography.labelLarge)
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(spacing.md - spacing.xxs),
        ) {
            OutlinedButton(
                onClick = { dispatch(VentAction.Navigate(VentScreen.OCCUPANCY)) },
                modifier =
                    Modifier
                        .weight(1f)
                        .heightIn(min = spacing.buttonMinHeight),
                shape = VentButtonShape,
                border = androidx.compose.foundation.BorderStroke(spacing.xs / 2, colors.primary),
            ) {
                Text("Occupancy", color = colors.primary, style = MaterialTheme.typography.labelLarge)
            }
            OutlinedButton(
                onClick = { dispatch(VentAction.Navigate(VentScreen.CONTROLS)) },
                modifier =
                    Modifier
                        .weight(1f)
                        .heightIn(min = spacing.buttonMinHeight),
                shape = VentButtonShape,
                border = androidx.compose.foundation.BorderStroke(spacing.xs / 2, colors.primary),
            ) {
                Text("Live controls", color = colors.primary, style = MaterialTheme.typography.labelLarge)
            }
        }
    }

    // Unusual check-ins Card (.card)
    Surface(
        shape = VentCardShape,
        color = colors.surface,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(spacing.lg),
            verticalArrangement = Arrangement.spacedBy(spacing.sm),
        ) {
            Text("Unusual check-ins", style = MaterialTheme.typography.titleLarge)
            Text(
                "None to show.",
                style = MaterialTheme.typography.bodyMedium,
                color = colors.onSurfaceVariant,
            )
        }
    }
}

@Composable
internal fun OrgStatBox(
    number: String,
    label: String,
    modifier: Modifier = Modifier,
) {
    val spacing = MaterialTheme.spacing
    val colors = MaterialTheme.colorScheme

    Surface(
        modifier = modifier,
        shape = VentButtonShape,
        color = colors.surface,
    ) {
        Column(
            modifier = Modifier.padding(spacing.md),
            verticalArrangement = Arrangement.spacedBy(spacing.xxs),
        ) {
            Text(
                text = number,
                style = MaterialTheme.typography.headlineMedium,
                color = colors.onBackground,
            )
            Text(
                text = label,
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant,
            )
        }
    }
}
