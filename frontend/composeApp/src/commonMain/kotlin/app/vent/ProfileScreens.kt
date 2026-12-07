package app.vent

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Badge
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Event
import androidx.compose.material.icons.outlined.Logout
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import app.vent.ui.theme.*

@Composable
internal fun AttendeeProfileScreen(
    uiState: VentUiState,
    email: String,
    onSwitchEvent: () -> Unit,
    onSignOut: () -> Unit,
) {
    val space = MaterialTheme.spacing
    var showPass by rememberSaveable { mutableStateOf(false) }
    var showWrapped by rememberSaveable { mutableStateOf(false) }
    if (showWrapped) {
        RedesignedWrappedScreen(uiState) { showWrapped = false }
        return
    }
    Column(
        Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState()).padding(space.xxl),
        verticalArrangement = Arrangement.spacedBy(space.lg),
    ) {
        Text("Profile", style = MaterialTheme.typography.headlineLarge)
        Surface(shape = VentCardShape, color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(space.lg), verticalArrangement = Arrangement.spacedBy(space.md)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(space.md)) {
                    Surface(shape = CircleShape, color = MaterialTheme.colorScheme.primaryContainer, modifier = Modifier.size(space.avatarLarge)) {
                        Box(contentAlignment = Alignment.Center) { Text(email.take(2).uppercase().ifBlank { "A" }, style = MaterialTheme.typography.titleLarge) }
                    }
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(space.xxs)) {
                        Text(email.ifBlank { "Attendee" }, style = MaterialTheme.typography.titleLarge)
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(space.xs)) {
                            Icon(Icons.Outlined.CheckCircle, "Verified", tint = MaterialTheme.colorScheme.primary)
                            Text("Verified attendee", style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
                Text("Your event membership", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                ListItem(
                    leadingContent = { Icon(Icons.Outlined.Event, "Event") },
                    headlineContent = { Text(uiState.eventTitle) },
                    supportingContent = { Text("Attendee · Seat ${uiState.confirmedSeat.ifBlank { "Not assigned" }}") },
                    colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                )
            }
        }
        Text("Your event tools", style = MaterialTheme.typography.titleMedium)
        OutlinedCard(onClick = { showPass = true }, modifier = Modifier.fillMaxWidth()) {
            ListItem(leadingContent = { Icon(Icons.Outlined.Badge, "Pass") }, headlineContent = { Text("Attendee pass") }, supportingContent = { Text("Show your QR code at the door") })
        }
        OutlinedCard(onClick = { showWrapped = true }, modifier = Modifier.fillMaxWidth()) {
            ListItem(leadingContent = { Icon(Icons.Outlined.AutoAwesome, "Wrapped") }, headlineContent = { Text("Wrapped") }, supportingContent = { Text("Review your event highlights") })
        }
        Text("Preferences", style = MaterialTheme.typography.titleMedium)
        Surface(shape = VentCardShape, color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxWidth()) {
            Column {
                ListItem(leadingContent = { Icon(Icons.Outlined.CalendarMonth, "Reminders") }, headlineContent = { Text("Session reminders") }, supportingContent = { Text("${uiState.reminders.size} active") })
                ListItem(leadingContent = { Icon(Icons.Outlined.CheckCircle, "Activity") }, headlineContent = { Text("Session activity") }, supportingContent = { Text("${uiState.sessionRatings.size} ratings saved") })
            }
        }
        OutlinedButton(onSwitchEvent, Modifier.fillMaxWidth()) { Text("Switch event") }
        OutlinedButton(onSignOut, Modifier.fillMaxWidth()) {
            Icon(Icons.Outlined.Logout, "Sign out")
            Spacer(Modifier.width(space.sm))
            Text("Sign out")
        }
    }
    if (showPass) {
        val pass = LocalAttendeePass.current.pass
        AlertDialog(
            onDismissRequest = { showPass = false },
            title = { Text("Your attendee pass") },
            text = { SummitPassCard(uiState.eventTitle, email, Modifier.fillMaxWidth(), token = pass?.token) },
            confirmButton = { TextButton({ showPass = false }) { Text("Done") } },
        )
    }
}

/**
 * 1:1 Pixel-Accurate Implementation of Profile.dc.html
 * Visual Specifications:
 * - Top Row: Large avatar circle (.av.lg: 64dp, font-size 18px), H2 "[Attendee name]", Sub "TechCon Summit 2025"
 * - 2-Column Responsive Layout (.cols):
 *     - Left:
 *         - Preferences card (.card):
 *             - H2 "Preferences"
 *             - Label .row.between: "Share my badge details", checkbox (accent-color var(--pri))
 *             - Label .row.between: "Show me on the leaderboard", checkbox
 *             - Button .btn "Save preferences"
 *     - Right:
 *         - Item .item: "Notifications and reminders" (chevron or click to sub-view)
 *         - Item .item: "Activity log"
 *         - Button .btn.danger: "Sign out" (color var(--err), border 2px solid var(--err), background transparent)
 * - Sub-view: Notifications and reminders (.card.narrow)
 *     - H2 "Notifications and reminders"
 *     - "Session reminders" checkbox
 *     - Button .btn.alt "Allow device notifications"
 *     - Sub "No reminders yet. Add one from a session."
 *     - Button .btn "Done"
 */
@Composable
internal fun RedesignedProfileScreen(
    uiState: VentUiState,
    email: String,
    onSignOut: () -> Unit,
    onSavePreferences: (Set<String>) -> Unit,
) {
    val spacing = MaterialTheme.spacing
    val colors = MaterialTheme.colorScheme

    var showingNotifications by rememberSaveable { mutableStateOf(false) }
    var showingActivity by rememberSaveable { mutableStateOf(false) }
    val requestNotifications = rememberReminderPermissionRequest()
    var shareBadge by rememberSaveable { mutableStateOf("Peer exchange" in uiState.preferences) }
    var showLeaderboard by rememberSaveable { mutableStateOf("Leaderboard visibility" in uiState.preferences) }
    var sessionReminders by rememberSaveable { mutableStateOf("Session reminders" in uiState.preferences) }
    var savedFeedback by remember { mutableStateOf(false) }

    val attendeeInitials = email.take(2).uppercase().ifBlank { "A" }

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
            // Header Row: Avatar 64dp, Name, Summit Title
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(spacing.md),
            ) {
                Surface(
                    modifier = Modifier.size(spacing.avatarLarge),
                    shape = CircleShape,
                    color = colors.primaryContainer,
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = attendeeInitials,
                            style = MaterialTheme.typography.titleLarge,
                            color = colors.onPrimaryContainer,
                        )
                    }
                }
                Column(verticalArrangement = Arrangement.spacedBy(spacing.xxs)) {
                    Text(
                        text = email.ifBlank { "Attendee" },
                        style = MaterialTheme.typography.headlineSmall,
                        color = colors.onBackground,
                    )
                    Text(
                        text = uiState.eventTitle,
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.onSurfaceVariant,
                    )
                }
            }

            if (showingNotifications) {
                // Notifications and reminders Sub-view (.card.narrow)
                Surface(
                    shape = VentCardShape,
                    color = colors.surface,
                    modifier = Modifier.widthIn(max = spacing.narrowMaxWidth).fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(spacing.lg),
                        verticalArrangement = Arrangement.spacedBy(spacing.md),
                    ) {
                        Text("Notifications and reminders", style = MaterialTheme.typography.titleLarge)

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("Session reminders", style = MaterialTheme.typography.titleMedium)
                            Checkbox(
                                checked = sessionReminders,
                                onCheckedChange = { sessionReminders = it },
                                colors = CheckboxDefaults.colors(checkedColor = colors.primary),
                            )
                        }

                        OutlinedButton(
                            onClick = requestNotifications,
                            modifier = Modifier.fillMaxWidth().heightIn(min = spacing.buttonMinHeight),
                            shape = VentButtonShape,
                            border = androidx.compose.foundation.BorderStroke(spacing.xs / 2, colors.primary),
                        ) {
                            Text("Allow device notifications", color = colors.primary, style = MaterialTheme.typography.labelLarge)
                        }

                        Text(
                            text = if (uiState.reminders.isEmpty()) "No reminders yet. Add one from a session." else "${uiState.reminders.size} active session reminder(s).",
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.onSurfaceVariant,
                        )

                        Button(
                            onClick = {
                                val updated = uiState.preferences.toMutableSet()
                                if (sessionReminders) updated.add("Session reminders") else updated.remove("Session reminders")
                                onSavePreferences(updated)
                                showingNotifications = false
                            },
                            modifier = Modifier.fillMaxWidth().heightIn(min = spacing.buttonMinHeight),
                            shape = VentButtonShape,
                        ) {
                            Text("Done", style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
            } else if (isExpanded) {
                // Desktop 2-Column Responsive Layout
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(spacing.gutter),
                    verticalAlignment = Alignment.Top,
                ) {
                    // Left Column: Preferences
                    Column(modifier = Modifier.weight(1f)) {
                        ProfilePreferencesCard(
                            shareBadge = shareBadge,
                            onShareBadgeChange = { shareBadge = it },
                            showLeaderboard = showLeaderboard,
                            onShowLeaderboardChange = { showLeaderboard = it },
                            savedFeedback = savedFeedback,
                            onSave = {
                                val updated = uiState.preferences.toMutableSet()
                                if (shareBadge) updated.add("Peer exchange") else updated.remove("Peer exchange")
                                if (showLeaderboard) updated.add("Leaderboard visibility") else updated.remove("Leaderboard visibility")
                                onSavePreferences(updated)
                                savedFeedback = true
                            },
                        )
                    }

                    // Right Column: Navigation Items + Danger Sign Out
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(spacing.gap),
                    ) {
                        ProfileRightActions(
                            onOpenNotifications = { showingNotifications = true },
                            onOpenActivity = { showingActivity = true },
                            onSignOut = onSignOut,
                        )
                    }
                }
            } else {
                // Mobile Single-Column Layout
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(spacing.gap),
                ) {
                    ProfilePreferencesCard(
                        shareBadge = shareBadge,
                        onShareBadgeChange = { shareBadge = it },
                        showLeaderboard = showLeaderboard,
                        onShowLeaderboardChange = { showLeaderboard = it },
                        savedFeedback = savedFeedback,
                        onSave = {
                            val updated = uiState.preferences.toMutableSet()
                            if (shareBadge) updated.add("Peer exchange") else updated.remove("Peer exchange")
                            if (showLeaderboard) updated.add("Leaderboard visibility") else updated.remove("Leaderboard visibility")
                            onSavePreferences(updated)
                            savedFeedback = true
                        },
                    )

                    ProfileRightActions(
                        onOpenNotifications = { showingNotifications = true },
                        onOpenActivity = { showingActivity = true },
                        onSignOut = onSignOut,
                    )
                }
            }
        }
    }
    if (showingActivity) AlertDialog(onDismissRequest = { showingActivity = false }, title = { Text("Activity log") },
        text = { Column(verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
            val attended = uiState.checkIns.filterValues { email in it }.keys
            if (attended.isEmpty() && uiState.sessionRatings.isEmpty() && uiState.reminders.isEmpty()) Text("No activity recorded on this device.")
            attended.forEach { Text("Checked in: ${uiState.sessionDetails[it]?.title.orEmpty()}") }
            uiState.sessionRatings.forEach { (session, rating) -> Text("Rated ${uiState.sessionDetails[session]?.title.orEmpty()}: $rating/5") }
            uiState.reminders.forEach { (session, time) -> Text("Reminder: ${uiState.sessionDetails[session]?.title.orEmpty()} · ${reminderTimeLabel(time)}") }
        } }, confirmButton = { TextButton({ showingActivity = false }) { Text("Done") } })
}

@Composable
private fun ProfilePreferencesCard(
    shareBadge: Boolean,
    onShareBadgeChange: (Boolean) -> Unit,
    showLeaderboard: Boolean,
    onShowLeaderboardChange: (Boolean) -> Unit,
    savedFeedback: Boolean,
    onSave: () -> Unit,
) {
    val spacing = MaterialTheme.spacing
    val colors = MaterialTheme.colorScheme

    Surface(
        shape = VentCardShape,
        color = colors.surface,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(spacing.lg),
            verticalArrangement = Arrangement.spacedBy(spacing.md),
        ) {
            Text("Preferences", style = MaterialTheme.typography.titleLarge)

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Share my badge details", style = MaterialTheme.typography.titleMedium)
                Checkbox(
                    checked = shareBadge,
                    onCheckedChange = onShareBadgeChange,
                    colors = CheckboxDefaults.colors(checkedColor = colors.primary),
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Show me on the leaderboard", style = MaterialTheme.typography.titleMedium)
                Checkbox(
                    checked = showLeaderboard,
                    onCheckedChange = onShowLeaderboardChange,
                    colors = CheckboxDefaults.colors(checkedColor = colors.primary),
                )
            }

            Button(
                onClick = onSave,
                modifier = Modifier.fillMaxWidth().heightIn(min = spacing.buttonMinHeight),
                shape = VentButtonShape,
            ) {
                Text(if (savedFeedback) "Preferences saved" else "Save preferences", style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

@Composable
private fun ProfileRightActions(
    onOpenNotifications: () -> Unit,
    onOpenActivity: () -> Unit,
    onSignOut: () -> Unit,
) {
    val spacing = MaterialTheme.spacing
    val colors = MaterialTheme.colorScheme

    Column(verticalArrangement = Arrangement.spacedBy(spacing.gap)) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onOpenNotifications)
                    .padding(vertical = spacing.md),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Notifications and reminders",
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.onBackground,
                    modifier = Modifier.weight(1f),
                )
            }
            HorizontalDivider(color = colors.outline, thickness = spacing.xs / 4)

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize().clickable(onClick = onOpenActivity)
                    .padding(vertical = spacing.md),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Activity log",
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.onBackground,
                    modifier = Modifier.weight(1f),
                )
            }
            HorizontalDivider(color = colors.outline, thickness = spacing.xs / 4)
        }

        // Danger Button: Sign out (.btn.danger)
        OutlinedButton(
            onClick = onSignOut,
            modifier = Modifier.fillMaxWidth().heightIn(min = spacing.buttonMinHeight),
            shape = VentButtonShape,
            border = androidx.compose.foundation.BorderStroke(spacing.xs / 2, colors.error),
        ) {
            Text(
                text = "Sign out",
                color = colors.error,
                style = MaterialTheme.typography.labelLarge,
            )
        }
    }
}
