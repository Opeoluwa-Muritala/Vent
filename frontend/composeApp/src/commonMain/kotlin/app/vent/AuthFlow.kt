package app.vent

import androidx.compose.foundation.background
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.vent.api.CreateEventRequest
import app.vent.api.EventDto
import app.vent.data.VentApi
import app.vent.composeapp.generated.resources.Res
import app.vent.composeapp.generated.resources.events_logo
import app.vent.ui.theme.*
import org.jetbrains.compose.resources.painterResource
import kotlinx.coroutines.delay
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout

enum class AuthStep { RESTORING, EMAIL, CODE, EVENT_PICKER, CREATE_EVENT, NO_EVENTS, AUTHENTICATED }

data class EmailActions(
    val update: (String) -> Unit,
    val setIntent: (Boolean) -> Unit,
)

data class CodeActions(
    val update: (String) -> Unit,
    val verify: () -> Unit,
    val back: () -> Unit,
    val request: () -> Unit,
)

data class EventActions(
    val select: (EventDto) -> Unit,
    val create: (CreateEventRequest) -> Unit,
    val showCreate: () -> Unit,
    val showEvents: () -> Unit,
    val signOut: () -> Unit,
)

data class AuthFlowActions(
    val email: EmailActions,
    val code: CodeActions,
    val events: EventActions,
)

data class AuthUiState(
    val step: AuthStep = AuthStep.RESTORING,
    val email: String = "",
    val code: String = "",
    val events: List<EventDto> = emptyList(),
    val selectedEvent: EventDto? = null,
    val organizer: Boolean = false,
    val organizerSignup: Boolean = false,
    val loading: Boolean = false,
    val error: String? = null,
    val resendSeconds: Int = 0,
    val signInGeneration: Int = 0,
)

@Suppress("TooManyFunctions") // Each public function is one explicit authentication state transition.
class AuthViewModel(
    val api: VentApi,
) : ViewModel() {
    private val mutableState = MutableStateFlow(AuthUiState())
    val state: StateFlow<AuthUiState> = mutableState.asStateFlow()

    init {
        viewModelScope.launch {
            try {
                withTimeout(8_000) {
                    if (!api.restoreSession()) {
                        mutableState.value = AuthUiState(step = AuthStep.EMAIL)
                        return@withTimeout
                    }
                    val identity = api.currentUser()
                    val events = api.events()
                    mutableState.update {
                        it.copy(
                            step = if (events.isEmpty()) AuthStep.NO_EVENTS else AuthStep.EVENT_PICKER,
                            email = identity.email,
                            organizerSignup = identity.canCreateEvent,
                            events = events,
                            loading = false,
                            error = null,
                        )
                    }
                    if (events.size == 1) openEvent(events.single())
                }
            } catch (_: TimeoutCancellationException) {
                mutableState.value =
                    AuthUiState(
                        step = AuthStep.EMAIL,
                        loading = false,
                        error = "Checking your session took too long. Sign in again.",
                    )
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                mutableState.value =
                    AuthUiState(
                        step = AuthStep.EMAIL,
                        loading = false,
                        error = "Couldn't restore your session. Check your connection and sign in again.",
                    )
            }
        }
    }

    fun updateEmail(email: String) {
        mutableState.update { it.copy(email = email.trim(), error = null) }
    }

    fun setOrganizerIntent(organizer: Boolean) {
        mutableState.update { it.copy(organizerSignup = organizer, error = null) }
    }

    fun updateCode(code: String) {
        val sanitized = code.filter { it.isDigit() }.take(6)
        mutableState.update { it.copy(code = sanitized, error = null) }
    }

    fun requestCode() {
        val email = state.value.email
        if (!email.contains('@') || !email.contains('.')) {
            mutableState.update { it.copy(error = "Please enter a valid work email address.") }
            return
        }
        launchRequest {
            if (state.value.organizerSignup) api.requestOrganizerOtp(email) else api.requestOtp(email)
            mutableState.update {
                it.copy(
                    step = AuthStep.CODE,
                    code = "",
                    error = null,
                    loading = false,
                    resendSeconds = OTP_RESEND_DELAY_SECONDS,
                )
            }
            startResendCountdown()
        }
    }

    fun verifyCode() {
        val currentState = state.value
        val email = currentState.email
        val code = currentState.code
        if (code.length != 6) {
            mutableState.update { it.copy(error = "Enter the 6-digit code.") }
            return
        }
        launchRequest {
            api.verifyOtp(email, code)
            val events = api.events()
            if (events.isEmpty()) {
                mutableState.update {
                    it.copy(
                        step = if (currentState.organizerSignup) AuthStep.CREATE_EVENT else AuthStep.NO_EVENTS,
                        events = emptyList(),
                        organizer = currentState.organizerSignup,
                        loading = false,
                        error = null,
                    )
                }
            } else if (events.size == 1) {
                openEvent(events.single())
            } else {
                mutableState.update {
                    it.copy(
                        step = AuthStep.EVENT_PICKER,
                        events = events,
                        selectedEvent = null,
                        organizer = false,
                        loading = false,
                        error = null,
                    )
                }
            }
        }
    }

    fun verify() = verifyCode()

    fun changeEmail() {
        mutableState.update { it.copy(step = AuthStep.EMAIL, code = "", loading = false, error = null, resendSeconds = 0) }
    }

    fun chooseEvent(event: EventDto) {
        if (state.value.step == AuthStep.EVENT_PICKER && event in state.value.events) launchRequest { openEvent(event) }
    }

    private suspend fun openEvent(event: EventDto) {
        mutableState.update { it.copy(loading = true) }
        val membership = api.eventMembership(event.id)
        if (membership == null || membership.role !in setOf("ORGANIZER", "ATTENDEE", "STAFF")) {
            val remaining = api.events()
            mutableState.update {
                it.copy(
                    events = remaining,
                    selectedEvent = null,
                    organizer = false,
                    loading = false,
                    step = if (remaining.isEmpty()) AuthStep.NO_EVENTS else AuthStep.EVENT_PICKER,
                    error = "You no longer have access to that event. Ask its organizer for an invitation.",
                )
            }
            return
        }
        mutableState.update {
            it.copy(
                step = AuthStep.AUTHENTICATED,
                selectedEvent = event.copy(role = membership.role),
                organizer = membership.role == "ORGANIZER",
                loading = false,
                error = null,
                signInGeneration = it.signInGeneration + 1,
            )
        }
    }

    fun showCreateEvent() {
        if (state.value.step in setOf(AuthStep.EVENT_PICKER, AuthStep.NO_EVENTS) && !state.value.loading) {
            mutableState.update { it.copy(step = AuthStep.CREATE_EVENT, error = null) }
        }
    }

    fun createEvent(request: CreateEventRequest) {
        if (state.value.step != AuthStep.CREATE_EVENT) return
        launchRequest {
            val created = api.createEvent(request)
            val events = api.events()
            mutableState.update { it.copy(events = events) }
            openEvent(created)
        }
    }

    fun showEventPicker() {
        launchRequest {
            val events = api.events()
            mutableState.update {
                it.copy(
                    step = if (events.isEmpty()) AuthStep.NO_EVENTS else AuthStep.EVENT_PICKER,
                    events = events,
                    selectedEvent = null,
                    organizer = false,
                    loading = false,
                    error = null,
                )
            }
        }
    }


    suspend fun refreshSelectedMembership() {
        val selected = state.value.selectedEvent ?: return
        if (state.value.step != AuthStep.AUTHENTICATED) return
        val membership = api.eventMembership(selected.id)
        if (membership == null || membership.role != selected.role) openEvent(selected)
    }

    fun signOut() {
        viewModelScope.launch {
            runCatching { api.logout() }
            api.clearSession()
            mutableState.update { AuthUiState(step = AuthStep.EMAIL, signInGeneration = it.signInGeneration + 1) }
        }
    }

    private fun launchRequest(block: suspend () -> Unit) {
        if (state.value.loading) return
        mutableState.update { it.copy(loading = true, error = null) }
        viewModelScope.launch {
            runCatching { block() }.onFailure { failure ->
                if (failure is kotlinx.coroutines.CancellationException) throw failure
                val message =
                    if (failure is app.vent.data.SignInCodeRejected) {
                        when (failure.code) {
                            "expired_code" -> "That code expired. Request a new one."
                            "code_locked" -> "Too many attempts. Request a new code."
                            "membership_required" -> "This email is not invited to this summit."
                            "session_limit_reached" -> "This account already has two active sessions. Sign out on another device, then request a new code."
                            else -> "That code didn't match. Try again or request a new one."
                        }
                    } else {
                        // Never expose transport details, backend URLs, response bodies, or
                        // provider diagnostics to the client. Keep those in server logs only.
                        "Unable to complete request. Please try again."
                    }
                mutableState.update { it.copy(loading = false, error = message) }
            }
        }
    }

    private fun startResendCountdown() {
        viewModelScope.launch {
            while (state.value.resendSeconds > 0) {
                delay(RESEND_COUNTDOWN_TICK_MILLIS)
                mutableState.update { it.copy(resendSeconds = (it.resendSeconds - 1).coerceAtLeast(0)) }
            }
        }
    }
}

private const val OTP_RESEND_DELAY_SECONDS = 60
private const val RESEND_COUNTDOWN_TICK_MILLIS = 1_000L

@Composable
fun AuthFlow(
    state: AuthUiState,
    actions: AuthFlowActions,
) {
    when (state.step) {
        AuthStep.RESTORING -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.md)) {
                CircularProgressIndicator()
                Text("Restoring your session…", style = MaterialTheme.typography.bodyMedium)
            }
        }
        AuthStep.EMAIL ->
            RedesignedEmailScreen(
                state,
                actions.email.update,
                actions.code.request,
                actions.email.setIntent,
            )
        AuthStep.CODE -> RedesignedCodeScreen(state, actions.code.update, actions.code.verify, actions.code.back, actions.code.request)
        AuthStep.EVENT_PICKER -> EventPicker(state, actions.events.select, actions.events.showCreate, actions.events.signOut)
        AuthStep.CREATE_EVENT -> OrganizerEventForm(state, actions.events.create, actions.events.showEvents)
        AuthStep.NO_EVENTS -> NoEventAccess(state, actions.events.showCreate, actions.events.showEvents, actions.events.signOut)
        AuthStep.AUTHENTICATED -> Unit
    }
}

/**
 * 1:1 Pixel-Accurate Implementation of Login.dc.html (Email State)
 * Features:
 * - Narrow column centered (max 640dp on desktop)
 * - Hero panel with 22dp radius, 32dp padding
 * - Vent brand mark in the hero panel
 * - H1 "Your seat is waiting." (38sp bold)
 * - Subtitle "Agenda, seat directions, polls and rewards."
 * - Field "Work email" with 48dp height input, placeholder "name@company.com"
 * - Primary button "Send code" (min-height 50dp, 14dp radius)
 * - Subtitle "We send a six-digit code. No password."
 */
@Composable
private fun RedesignedEmailScreen(
    state: AuthUiState,
    onEmail: (String) -> Unit,
    onSubmit: () -> Unit,
    onIntent: (Boolean) -> Unit,
) {
    val spacing = MaterialTheme.spacing
    val colors = MaterialTheme.colorScheme

    Box(
        modifier =
            Modifier
                .fillMaxSize()
                .background(colors.background)
                .safeDrawingPadding()
                .imePadding(),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier =
                Modifier
                    .widthIn(max = spacing.narrowMaxWidth)
                    .fillMaxWidth()
                    .padding(horizontal = spacing.xxl, vertical = spacing.xxxl)
                    .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(spacing.xl),
        ) {
            // Hero card matching Login.dc.html: .hero { padding: 32px }
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = VentHeroShape,
                color = colors.hero,
            ) {
                Column(
                    modifier = Modifier.padding(spacing.huge),
                    verticalArrangement = Arrangement.spacedBy(spacing.sm + spacing.xs),
                ) {
                    Image(
                        painter = painterResource(Res.drawable.events_logo),
                        contentDescription = "Vent logo",
                        modifier = Modifier.size(spacing.heroIcon),
                    )

                    // Hero H1 (font-size: 38px)
                    Text(
                        text = "Your seat is waiting.",
                        color = colors.onHero,
                        style = MaterialTheme.typography.displayLarge,
                    )

                    // Hero Sub
                    Text(
                        text = "Agenda, seat directions, polls and rewards.",
                        color = colors.heroMuted,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }

            // Field: Work email
            Column(verticalArrangement = Arrangement.spacedBy(spacing.sm - spacing.xxs)) {
                Text(
                    text = "Work email",
                    style = MaterialTheme.typography.titleSmall,
                    color = colors.onBackground,
                )
                BasicTextField(
                    value = state.email,
                    onValueChange = onEmail,
                    enabled = !state.loading,
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyLarge.copy(color = colors.onBackground),
                    cursorBrush = SolidColor(colors.primary),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email, imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { if (!state.loading) onSubmit() }),
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .height(spacing.touch)
                            .background(colors.surface, VentInputFieldShape)
                            .padding(horizontal = spacing.gap),
                    decorationBox = { innerTextField ->
                        Box(contentAlignment = Alignment.CenterStart) {
                            if (state.email.isEmpty()) {
                                Text(
                                    text = "name@company.com",
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = colors.onSurfaceVariant,
                                )
                            }
                            innerTextField()
                        }
                    },
                )
            }

            // Error display if any
            state.error?.let { ErrorText(it) }

            // Primary Button: Send code
            Button(
                onClick = onSubmit,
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
                enabled = !state.loading,
            ) {
                if (state.loading) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(spacing.xl),
                        color = colors.onPrimary,
                        strokeWidth = spacing.xs / 2,
                    )
                } else {
                    Text(
                        text = "Send code",
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
            }

            // Sub text: We send a six-digit code. No password.
            Text(
                text = "We send a six-digit code. No password.",
                style = MaterialTheme.typography.bodyMedium,
                color = colors.onSurfaceVariant,
            )
            TextButton(
                onClick = { onIntent(!state.organizerSignup) },
                enabled = !state.loading,
                modifier = Modifier.align(Alignment.CenterHorizontally),
            ) {
                Text(if (state.organizerSignup) "Attendee sign in" else "Organizer? Sign up")
            }
        }
    }
}

/**
 * 1:1 Pixel-Accurate Implementation of Login.dc.html (Code State)
 * Features:
 * - Back button / change email link
 * - H2 "Check your email" (17sp / 22sp bold)
 * - Field "Six-digit code" with 24sp, 12sp letter spacing, center alignment, 48dp height
 * - Primary button "Verify and continue" (50dp min-height, 14dp radius)
 * - Sub text "Code expires in 10 minutes. Wrong email? Change it."
 */
@Composable
private fun RedesignedCodeScreen(
    state: AuthUiState,
    onCode: (String) -> Unit,
    onVerify: () -> Unit,
    onBack: () -> Unit,
    onResend: () -> Unit,
) {
    val spacing = MaterialTheme.spacing
    val colors = MaterialTheme.colorScheme

    Box(
        modifier =
            Modifier
                .fillMaxSize()
                .background(colors.background)
                .safeDrawingPadding()
                .imePadding(),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier =
                Modifier
                    .widthIn(max = spacing.narrowMaxWidth)
                    .fillMaxWidth()
                    .padding(horizontal = spacing.xxl, vertical = spacing.xxxl)
                    .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(spacing.xl),
        ) {
            // Hero card matching Login.dc.html
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = VentHeroShape,
                color = colors.hero,
            ) {
                Column(
                    modifier = Modifier.padding(spacing.huge),
                    verticalArrangement = Arrangement.spacedBy(spacing.sm + spacing.xs),
                ) {
                    Image(
                        painter = painterResource(Res.drawable.events_logo),
                        contentDescription = "Vent logo",
                        modifier = Modifier.size(spacing.heroIcon),
                    )
                    Text(
                        text = "Your seat is waiting.",
                        color = colors.onHero,
                        style = MaterialTheme.typography.displayLarge,
                    )
                    Text(
                        text = "Agenda, seat directions, polls and rewards.",
                        color = colors.heroMuted,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }

            // H2: Check your email
            Text(
                text = "Check your email",
                style = MaterialTheme.typography.headlineSmall,
                color = colors.onBackground,
            )

            // Field: Six-digit code
            Column(verticalArrangement = Arrangement.spacedBy(spacing.sm - spacing.xxs)) {
                Text(
                    text = "Six-digit code",
                    style = MaterialTheme.typography.titleSmall,
                    color = colors.onBackground,
                )
                BasicTextField(
                    value = state.code,
                    onValueChange = onCode,
                    enabled = !state.loading,
                    singleLine = true,
                    textStyle = MaterialTheme.typography.codePin.copy(color = colors.onBackground),
                    cursorBrush = SolidColor(colors.primary),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword, imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { if (!state.loading && state.code.length == 6) onVerify() }),
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .height(spacing.touch)
                            .background(colors.surface, VentInputFieldShape)
                            .padding(horizontal = spacing.gap),
                    decorationBox = { innerTextField ->
                        Box(contentAlignment = Alignment.Center) {
                            if (state.code.isEmpty()) {
                                Text(
                                    text = "000000",
                                    style =
                                        MaterialTheme.typography.codePinPlaceholder.copy(
                                            color = colors.onSurfaceVariant.copy(alpha = 0.4f),
                                        ),
                                )
                            }
                            innerTextField()
                        }
                    },
                )
            }

            // Error text if code failed
            state.error?.let { ErrorText(it) }

            // Button: Verify and continue
            Button(
                onClick = onVerify,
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
                enabled = !state.loading && state.code.length == 6,
            ) {
                if (state.loading) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(spacing.xl),
                        color = colors.onPrimary,
                        strokeWidth = spacing.xs / 2,
                    )
                } else {
                    Text(
                        text = "Verify and continue",
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
            }

            // Sub text: Code expires in 10 minutes. Wrong email? Change it.
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(spacing.xs),
            ) {
                Text(
                    text = "Code expires in 10 minutes. Wrong email?",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.onSurfaceVariant,
                )
                Text(
                    text = "Change it.",
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = colors.primary,
                    modifier = Modifier.clickable(onClick = onBack),
                )
            }

            // Resend code option
            if (state.resendSeconds > 0) {
                Text(
                    text = "Resend code in 0:${state.resendSeconds.toString().padStart(2, '0')}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.onSurfaceVariant,
                )
            } else {
                Text(
                    text = "Send a new code",
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = colors.primary,
                    modifier = Modifier.clickable(onClick = onResend),
                )
            }
        }
    }
}

@Composable
private fun EventPicker(
    state: AuthUiState,
    onEvent: (EventDto) -> Unit,
    onCreate: () -> Unit,
    onSignOut: () -> Unit,
) {
    OrganizerAuthPage("Choose your event") {
        state.events.forEach { event ->
            OutlinedButton(
                onClick = { onEvent(event) },
                modifier = Modifier.fillMaxWidth().heightIn(min = MaterialTheme.spacing.buttonMinHeight),
                shape = VentButtonShape,
                enabled = !state.loading,
            ) {
                Column(modifier = Modifier.fillMaxWidth(), horizontalAlignment = Alignment.Start) {
                    Text("Join ${event.title}", style = MaterialTheme.typography.titleMedium)
                    Text(
                        event.role?.lowercase()?.replaceFirstChar(Char::uppercase) ?: "Event member",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        state.error?.let { ErrorText(it) }
        if (state.loading) LinearProgressIndicator(Modifier.fillMaxWidth())
        if (state.organizerSignup) OutlinedButton(
            onClick = onCreate,
            modifier = Modifier.fillMaxWidth().height(MaterialTheme.spacing.buttonMinHeight),
            shape = VentButtonShape,
            enabled = !state.loading,
        ) {
            Text("Create a new event", style = MaterialTheme.typography.labelLarge)
        }
        TextButton(onSignOut, enabled = !state.loading) {
            Text("Sign out", color = MaterialTheme.colorScheme.error)
        }
    }
}

@Composable
private fun ErrorText(message: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.sm),
    ) {
        Icon(Icons.Outlined.ErrorOutline, "Error", tint = MaterialTheme.colorScheme.error)
        Text(message, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
internal fun VentMark(
    ink: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier,
) {
    val live = MaterialTheme.colorScheme.tertiary
    androidx.compose.foundation.Canvas(modifier.semantics { contentDescription = "events" }) {
        val unit = size.minDimension / 96f
        drawArc(
            ink,
            45f,
            315f,
            false,
            Offset(26f * unit, 26f * unit),
            Size(44f * unit, 44f * unit),
            style = Stroke(9f * unit, cap = StrokeCap.Round),
        )
        drawLine(
            ink,
            Offset(30f * unit, 48f * unit),
            Offset(70f * unit, 48f * unit),
            9f * unit,
            StrokeCap.Round,
        )
        drawCircle(live, 6f * unit, Offset(78f * unit, 18f * unit))
    }
}
