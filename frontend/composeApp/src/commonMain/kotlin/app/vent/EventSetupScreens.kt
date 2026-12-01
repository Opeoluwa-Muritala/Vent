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
import androidx.compose.ui.text.font.FontWeight
import app.vent.ui.theme.*

/**
 * 1:1 Pixel-Accurate Implementation of Setup.dc.html, Speaker.dc.html, and SpeakerEdit.dc.html
 * Visual Specifications:
 * - Setup.dc.html:
 *     - H1 "Event setup"
 *     - 2-Column Responsive Layout:
 *         - Left: Photo cover (height 160px), Title input, Starts/Ends date inputs, Button "Venue: Main Auditorium A"
 *         - Right: H2 "Speakers", row of 3 large avatars (ER, MV, KP), Button "Manage speakers", Card "Event theme" with "Customise theme" button, Button "Publish event", Danger Button "Sign out"
 */
@Composable
internal fun RedesignedEventSetupScreen(
    uiState: VentUiState,
    dispatch: (VentAction) -> Unit,
    onSignOut: () -> Unit,
) {
    val spacing = MaterialTheme.spacing
    val colors = MaterialTheme.colorScheme

    var eventTitle by remember { mutableStateOf(uiState.eventTitle) }
    var startDate by remember { mutableStateOf("2026-12-01") }
    var endDate by remember { mutableStateOf("2026-12-02") }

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
            Text("Event setup", style = MaterialTheme.typography.headlineLarge)

            if (isExpanded) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(spacing.gutter)) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(spacing.gap)) {
                        SetupLeftColumn(
                            eventTitle = eventTitle,
                            onTitleChange = { eventTitle = it },
                            startDate = startDate,
                            onStartDateChange = { startDate = it },
                            endDate = endDate,
                            onEndDateChange = { endDate = it },
                            dispatch = dispatch,
                        )
                    }
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(spacing.gap)) {
                        SetupRightColumn(dispatch = dispatch, onSignOut = onSignOut)
                    }
                }
            } else {
                Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(spacing.gap)) {
                    SetupLeftColumn(
                        eventTitle = eventTitle,
                        onTitleChange = { eventTitle = it },
                        startDate = startDate,
                        onStartDateChange = { startDate = it },
                        endDate = endDate,
                        onEndDateChange = { endDate = it },
                        dispatch = dispatch,
                    )
                    SetupRightColumn(dispatch = dispatch, onSignOut = onSignOut)
                }
            }
        }
    }
}

@Composable
private fun SetupLeftColumn(
    eventTitle: String,
    onTitleChange: (String) -> Unit,
    startDate: String,
    onStartDateChange: (String) -> Unit,
    endDate: String,
    onEndDateChange: (String) -> Unit,
    dispatch: (VentAction) -> Unit,
) {
    val spacing = MaterialTheme.spacing
    val colors = MaterialTheme.colorScheme

    // Cover image placeholder (.photo { height: 160px })
    Surface(
        shape = VentShapes.large,
        color = colors.surfaceVariant,
        border = androidx.compose.foundation.BorderStroke(spacing.xs / 2, colors.outline),
        modifier = Modifier.fillMaxWidth().height(spacing.sidebarWidth - spacing.avatarLarge),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text("Cover image · Choose photo", style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(spacing.xxs)) {
        Text("Event title", style = MaterialTheme.typography.titleSmall)
        BasicTextField(
            value = eventTitle,
            onValueChange = onTitleChange,
            modifier = Modifier.fillMaxWidth().height(spacing.touch).background(colors.surface, VentInputFieldShape).padding(horizontal = spacing.gap),
            decorationBox = { it() },
        )
    }

    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(spacing.md)) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(spacing.xxs)) {
            Text("Starts", style = MaterialTheme.typography.titleSmall)
            BasicTextField(
                value = startDate,
                onValueChange = onStartDateChange,
                modifier = Modifier.fillMaxWidth().height(spacing.touch).background(colors.surface, VentInputFieldShape).padding(horizontal = spacing.gap),
                decorationBox = { it() },
            )
        }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(spacing.xxs)) {
            Text("Ends", style = MaterialTheme.typography.titleSmall)
            BasicTextField(
                value = endDate,
                onValueChange = onEndDateChange,
                modifier = Modifier.fillMaxWidth().height(spacing.touch).background(colors.surface, VentInputFieldShape).padding(horizontal = spacing.gap),
                decorationBox = { it() },
            )
        }
    }

    OutlinedButton(
        onClick = { dispatch(VentAction.Navigate(VentScreen.SEAT)) },
        modifier = Modifier.fillMaxWidth().heightIn(min = spacing.buttonMinHeight),
        shape = VentButtonShape,
        border = androidx.compose.foundation.BorderStroke(spacing.xs / 2, colors.primary),
    ) {
        Text("Venue: Main Auditorium A", color = colors.primary, style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
private fun SetupRightColumn(
    dispatch: (VentAction) -> Unit,
    onSignOut: () -> Unit,
) {
    val spacing = MaterialTheme.spacing
    val colors = MaterialTheme.colorScheme

    Text("Speakers", style = MaterialTheme.typography.titleLarge)
    Row(horizontalArrangement = Arrangement.spacedBy(spacing.md)) {
        listOf("ER", "MV", "KP").forEach { initials ->
            Surface(modifier = Modifier.size(spacing.avatarLarge), shape = CircleShape, color = colors.primaryContainer) {
                Box(contentAlignment = Alignment.Center) {
                    Text(initials, style = MaterialTheme.typography.titleLarge, color = colors.onPrimaryContainer)
                }
            }
        }
    }

    OutlinedButton(
        onClick = { /* Manage speakers */ },
        modifier = Modifier.fillMaxWidth().heightIn(min = spacing.buttonMinHeight),
        shape = VentButtonShape,
        border = androidx.compose.foundation.BorderStroke(spacing.xs / 2, colors.primary),
    ) {
        Text("Manage speakers", color = colors.primary, style = MaterialTheme.typography.labelLarge)
    }

    Surface(shape = VentCardShape, color = colors.surface, modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(spacing.lg), verticalArrangement = Arrangement.spacedBy(spacing.md)) {
            Text("Event theme", style = MaterialTheme.typography.titleLarge)
            Text("Choose a preset or build one from your event's colour.", style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
            OutlinedButton(
                onClick = { /* Customise theme */ },
                modifier = Modifier.fillMaxWidth().heightIn(min = spacing.buttonMinHeight),
                shape = VentButtonShape,
                border = androidx.compose.foundation.BorderStroke(spacing.xs / 2, colors.primary),
            ) {
                Text("Customise theme", color = colors.primary, style = MaterialTheme.typography.labelLarge)
            }
        }
    }

    Button(onClick = { /* Publish event */ }, modifier = Modifier.fillMaxWidth().heightIn(min = spacing.buttonMinHeight), shape = VentButtonShape) {
        Text("Publish event", style = MaterialTheme.typography.labelLarge)
    }

    OutlinedButton(
        onClick = onSignOut,
        modifier = Modifier.fillMaxWidth().heightIn(min = spacing.buttonMinHeight),
        shape = VentButtonShape,
        border = androidx.compose.foundation.BorderStroke(spacing.xs / 2, colors.error),
    ) {
        Text("Sign out", color = colors.error, style = MaterialTheme.typography.labelLarge)
    }
}
