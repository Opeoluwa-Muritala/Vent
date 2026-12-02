package app.vent

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.Image
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import app.vent.api.CreateEventRequest
import app.vent.ui.theme.*
import app.vent.composeapp.generated.resources.Res
import app.vent.composeapp.generated.resources.events_logo
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.ui.tooling.preview.Preview
import kotlin.time.Clock
import kotlin.time.Duration.Companion.days
import kotlin.time.Instant
import kotlin.uuid.Uuid

internal val LocalEventSwitcher = staticCompositionLocalOf<(() -> Unit)?> { null }

@Composable
internal fun OrganizerAuthPage(
    title: String,
    content: @Composable ColumnScope.() -> Unit,
) {
    val space = MaterialTheme.spacing
    Surface(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize().safeDrawingPadding().imePadding(), contentAlignment = Alignment.TopCenter) {
            Column(
                Modifier
                    .widthIn(max = space.narrowMaxWidth)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(space.xxl),
                verticalArrangement = Arrangement.spacedBy(space.xl),
            ) {
                Surface(shape = VentHeroShape, color = MaterialTheme.colorScheme.hero, modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(space.huge), verticalArrangement = Arrangement.spacedBy(space.md)) {
                        Image(painterResource(Res.drawable.events_logo), "Vent logo", Modifier.size(space.heroIcon))
                        Text(title, style = MaterialTheme.typography.displaySmall, color = MaterialTheme.colorScheme.onHero)
                        Text(
                            "Create and manage your event with the same secure email sign-in.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.heroMuted,
                        )
                    }
                }
                content()
            }
        }
    }
}

@OptIn(kotlin.uuid.ExperimentalUuidApi::class)
@Composable
internal fun OrganizerEventForm(
    state: AuthUiState,
    onCreate: (CreateEventRequest) -> Unit,
    onBack: () -> Unit,
) {
    var title by rememberSaveable { mutableStateOf("") }
    var startDate by rememberSaveable {
        mutableStateOf(
            Clock.System
                .now()
                .toString()
                .take(EVENT_DATE_LENGTH),
        )
    }
    var endDate by rememberSaveable { mutableStateOf((Clock.System.now() + 1.days).toString().take(EVENT_DATE_LENGTH)) }
    val requestId = rememberSaveable(title, startDate, endDate) { Uuid.random().toString() }
    val start = parseEventDate(startDate, "09:00:00")
    val end = parseEventDate(endDate, "17:00:00")
    val valid = title.isNotBlank() && title.length <= EVENT_TITLE_LIMIT && start != null && end != null && end > start
    val accent =
        MaterialTheme.colorScheme.primary
            .toArgb()
            .toUInt()
            .toString(HEX_RADIX)
            .uppercase()
            .padStart(ARGB_WIDTH, '0')
    OrganizerAuthPage("Create your event") {
        Text("Your email is verified. You will organize this event; attendees join after you add their email.")
        OutlinedTextField(
            title,
            { title = it.take(EVENT_TITLE_LIMIT) },
            Modifier.fillMaxWidth(),
            label = { Text("Event name") },
            singleLine = true,
            enabled = !state.loading,
        )
        OutlinedTextField(
            startDate,
            { startDate = it.take(EVENT_DATE_LENGTH) },
            Modifier.fillMaxWidth(),
            label = { Text("Start date (UTC)") },
            placeholder = { Text("YYYY-MM-DD") },
            singleLine = true,
            enabled = !state.loading,
        )
        OutlinedTextField(
            endDate,
            { endDate = it.take(EVENT_DATE_LENGTH) },
            Modifier.fillMaxWidth(),
            label = { Text("End date (UTC)") },
            placeholder = { Text("YYYY-MM-DD") },
            singleLine = true,
            enabled = !state.loading,
        )
        if (!valid) Text("Enter an event name and valid dates. The end must follow the start.")
        state.error?.let {
            Icon(Icons.Outlined.ErrorOutline, null, tint = MaterialTheme.colorScheme.error)
            Text(it, color = MaterialTheme.colorScheme.error)
        }
        if (state.loading) LinearProgressIndicator(Modifier.fillMaxWidth())
        Button({
            if (start != null && end != null) {
                onCreate(
                    CreateEventRequest(
                        title.trim(),
                        start.toString(),
                        end.toString(),
                        accent,
                        requestId = requestId,
                    ),
                )
            }
        }, Modifier.fillMaxWidth().height(MaterialTheme.spacing.action), enabled = valid && !state.loading) {
            Text(if (state.loading) "Creating event…" else "Create event")
        }
        TextButton(onBack, enabled = !state.loading) { Text("Back to my events") }
    }
}

@Composable
internal fun NoEventAccess(
    state: AuthUiState,
    onCreate: () -> Unit,
    onRefresh: () -> Unit,
    onSignOut: () -> Unit,
) {
    OrganizerAuthPage("No event invitation yet") {
        Text("Ask your organizer to add ${state.email} to their event, then refresh your invitations.")
        state.error?.let {
            Icon(Icons.Outlined.ErrorOutline, null, tint = MaterialTheme.colorScheme.error)
            Text(it, color = MaterialTheme.colorScheme.error)
        }
        if (state.loading) LinearProgressIndicator(Modifier.fillMaxWidth())
        Button(onRefresh, Modifier.fillMaxWidth().height(MaterialTheme.spacing.action), enabled = !state.loading) {
            Text("Refresh invitations")
        }
        if (state.organizerSignup) {
            TextButton(onCreate, enabled = !state.loading) { Text("Create my own event") }
        }
        TextButton(onSignOut, enabled = !state.loading) { Text("Use another email") }
    }
}

@Preview
@Composable
private fun OrganizerEventFormPreview() {
    app.vent.ui.theme.VentTheme(darkTheme = true) {
        OrganizerEventForm(AuthUiState(step = AuthStep.CREATE_EVENT), {}, {})
    }
}

@Preview
@Composable
private fun NoEventAccessPreview() {
    app.vent.ui.theme.VentTheme(darkTheme = false) {
        NoEventAccess(AuthUiState(step = AuthStep.NO_EVENTS, email = "attendee@example.com"), {}, {}, {})
    }
}

private const val EVENT_TITLE_LIMIT = 160
private const val EVENT_DATE_LENGTH = 10
private const val HEX_RADIX = 16
private const val ARGB_WIDTH = 8

private fun parseEventDate(
    date: String,
    time: String,
): Instant? = if (Regex("\\d{4}-\\d{2}-\\d{2}").matches(date)) runCatching { Instant.parse("${date}T${time}Z") }.getOrNull() else null
