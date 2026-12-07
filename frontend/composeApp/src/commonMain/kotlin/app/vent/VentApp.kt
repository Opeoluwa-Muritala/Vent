package app.vent

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.material3.adaptive.currentWindowAdaptiveInfoV2
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteScaffold
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteType
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.window.core.layout.WindowSizeClass
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.ui.NavDisplay
import androidx.savedstate.serialization.SavedStateConfiguration
import app.vent.data.SyncingVentLocalStore
import app.vent.data.VentApi
import app.vent.data.VentLocalStore
import app.vent.data.createVentApi
import app.vent.data.rememberVentLocalStore
import app.vent.ui.theme.VentButtonShape
import app.vent.ui.theme.VentInputFieldShape
import app.vent.ui.theme.VentTheme
import app.vent.ui.theme.spacing
import app.vent.ui.theme.success
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.serialization.Serializable
import kotlinx.serialization.modules.SerializersModule
import kotlinx.serialization.modules.polymorphic
import kotlinx.serialization.modules.subclass

@Serializable internal sealed interface VentRoute : NavKey

@Serializable internal data object EventRoute : VentRoute

@Serializable internal data object ScheduleRoute : VentRoute

@Serializable internal data object SeatRoute : VentRoute

@Serializable internal data object QuestsRoute : VentRoute

@Serializable internal data object ProfileRoute : VentRoute

@Serializable internal data object OrganizerRoute : VentRoute

@Serializable internal data object PeopleRoute : VentRoute

@Serializable internal data object ScannerRoute : VentRoute

@Serializable internal data object WrappedRoute : VentRoute

@Serializable internal data object DoorRoute : VentRoute

@Serializable internal data object OccupancyRoute : VentRoute

@Serializable internal data object ControlsRoute : VentRoute

@Serializable internal data object SetupRoute : VentRoute

@Serializable internal data object ProjectorRoute : VentRoute

@Serializable internal data object ConfirmedRoute : VentRoute

@Serializable internal data object DuplicateRoute : VentRoute

@Serializable internal data object WrongRoute : VentRoute

@Serializable internal data object ExpiredRoute : VentRoute

private val ventNavigationConfig =
    SavedStateConfiguration {
        serializersModule =
            SerializersModule {
                polymorphic(NavKey::class) {
                    subclass(EventRoute::class, EventRoute.serializer())
                    subclass(ScheduleRoute::class, ScheduleRoute.serializer())
                    subclass(SeatRoute::class, SeatRoute.serializer())
                    subclass(QuestsRoute::class, QuestsRoute.serializer())
                    subclass(ProfileRoute::class, ProfileRoute.serializer())
                    subclass(OrganizerRoute::class, OrganizerRoute.serializer())
                    subclass(PeopleRoute::class, PeopleRoute.serializer())
                    subclass(ScannerRoute::class, ScannerRoute.serializer())
                    subclass(WrappedRoute::class, WrappedRoute.serializer())
                    subclass(DoorRoute::class, DoorRoute.serializer())
                    subclass(OccupancyRoute::class, OccupancyRoute.serializer())
                    subclass(ControlsRoute::class, ControlsRoute.serializer())
                    subclass(SetupRoute::class, SetupRoute.serializer())
                    subclass(ProjectorRoute::class, ProjectorRoute.serializer())
                    subclass(ConfirmedRoute::class, ConfirmedRoute.serializer())
                    subclass(DuplicateRoute::class, DuplicateRoute.serializer())
                    subclass(WrongRoute::class, WrongRoute.serializer())
                    subclass(ExpiredRoute::class, ExpiredRoute.serializer())
                }
            }
    }

data class NavItem(
    val screen: VentScreen,
    val label: String,
    val icon: ImageVector,
    val selectedIcon: ImageVector,
)

@Composable
fun VentApp(
    apiOverride: VentApi? = null,
    localStoreOverride: VentLocalStore? = null,
) {
    VentTheme {
        val authViewModel = viewModel { AuthViewModel(apiOverride ?: createVentApi()) }
        val api = authViewModel.api
        val authState by authViewModel.state.collectAsState()
        if (authState.step != AuthStep.AUTHENTICATED) {
            AuthFlow(
                state = authState,
                actions =
                    AuthFlowActions(
                        email = EmailActions(authViewModel::updateEmail, authViewModel::setOrganizerIntent),
                        code =
                            CodeActions(
                                authViewModel::updateCode,
                                authViewModel::verify,
                                authViewModel::changeEmail,
                                authViewModel::requestCode,
                            ),
                        events =
                            EventActions(
                                authViewModel::chooseEvent,
                                authViewModel::createEvent,
                                authViewModel::showCreateEvent,
                                authViewModel::showEventPicker,
                                authViewModel::signOut,
                            ),
                    ),
            )
            return@VentTheme
        }
        val account = authState.email.trim().lowercase()
        val eventScope = authState.selectedEvent?.id.orEmpty()
        val accountStore = localStoreOverride ?: rememberVentLocalStore(if (account.isEmpty()) "" else "$account:$eventScope")
        val syncStore =
            remember(accountStore, api) {
                if (account.isEmpty()) null else SyncingVentLocalStore(accountStore, api)
            }
        val viewModelKey =
            "vent:${authState.signInGeneration}:${authState.selectedEvent?.id}:" +
                "${authState.organizer}:${authState.email}"
        val ventViewModel =
            viewModel(
                key = viewModelKey,
            ) {
                VentViewModel(
                    syncStore ?: accountStore,
                    attendeeOnly = !authState.organizer,
                    startAsOrganizer = authState.organizer,
                    accountEmail = authState.email,
                    api = api,
                    eventId = authState.selectedEvent?.id.orEmpty(),
                    initialEvent = authState.selectedEvent,
                    startAsStaff = authState.selectedEvent?.role == "STAFF",
                )
            }
        LaunchedEffect(ventViewModel) {
            if (account.isEmpty()) return@LaunchedEffect
            while (true) {
                try {
                    authViewModel.refreshSelectedMembership()
                    ventViewModel.syncPreferences()
                    ventViewModel.syncPendingAgenda()
                    ventViewModel.refreshLiveData()
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    // Keep local changes pending until the API is reachable.
                }
                delay(15_000)
            }
        }
        val uiState by ventViewModel.uiState.collectAsState()
        val snackbarHost = remember { SnackbarHostState() }
        LaunchedEffect(uiState.message, uiState.operationError) {
            (uiState.operationError ?: uiState.message)?.let { snackbarHost.showSnackbar(it) }
        }
        LaunchedEffect(ventViewModel, uiState.screen, uiState.session, uiState.role) {
            if (uiState.role == Role.STAFF || uiState.screen !in setOf(VentScreen.CONTROLS, VentScreen.EVENT, VentScreen.PROJECTOR, VentScreen.SETUP)) return@LaunchedEffect
            while (true) {
                try {
                    ventViewModel.refreshVisiblePollResults()
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    // Keep the last confirmed results and retry on the next tick.
                }
                delay(1_000)
            }
        }
        val onAction = ventViewModel::onAction
        val attendeeItems =
            listOf(
                NavItem(VentScreen.SCHEDULE, "Schedule", Icons.Outlined.CalendarMonth, Icons.Filled.CalendarMonth),
                NavItem(VentScreen.PROFILE, "Pass", Icons.Outlined.Badge, Icons.Filled.Badge),
                NavItem(VentScreen.QUESTS, "Quests", Icons.Outlined.EmojiEvents, Icons.Filled.EmojiEvents),
                NavItem(VentScreen.WRAPPED, "Profile", Icons.Outlined.Person, Icons.Filled.Person),
            )
        val organizerItems =
            listOf(
                NavItem(VentScreen.ORGANIZER, "Today", Icons.Outlined.Event, Icons.Filled.Event),
                NavItem(VentScreen.SCHEDULE, "Schedule", Icons.Outlined.ViewTimeline, Icons.Filled.ViewTimeline),
                NavItem(VentScreen.QUESTS, "Quests", Icons.Outlined.EmojiEvents, Icons.Filled.EmojiEvents),
                NavItem(VentScreen.SETUP, "Setup", Icons.Outlined.Settings, Icons.Filled.Settings),
            )
        val items = if (uiState.role == Role.ATTENDEE) attendeeItems else organizerItems
        val inOperations =
            uiState.role == Role.ORGANIZER &&
                uiState.screen in setOf(VentScreen.DOOR, VentScreen.OCCUPANCY, VentScreen.CONTROLS)
        VentTheme(
            accent =
                (uiState.previewAccent ?: uiState.eventAccent)?.let {
                    androidx.compose.ui.graphics
                        .Color(it)
                },
        ) {
            CompositionLocalProvider(LocalEventSwitcher provides authViewModel::showEventPicker) {
                ProvideAttendeePass(api, authState.selectedEvent) {
                    if (uiState.role == Role.STAFF) {
                        Column(Modifier.fillMaxSize().safeDrawingPadding()) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                                TextButton(authViewModel::showEventPicker) { Text("Switch event") }
                                TextButton(authViewModel::signOut) { Text("Sign out") }
                            }
                            RedesignedDoorCheckInScreen(uiState, onAction)
                        }
                        return@ProvideAttendeePass
                    }
                    val windowSizeClass = currentWindowAdaptiveInfoV2().windowSizeClass
                    val mediumWidth = windowSizeClass.isWidthAtLeastBreakpoint(WindowSizeClass.WIDTH_DP_MEDIUM_LOWER_BOUND)
                    val expandedWidth = windowSizeClass.isWidthAtLeastBreakpoint(WindowSizeClass.WIDTH_DP_EXPANDED_LOWER_BOUND)
                    val expanded = mediumWidth
                    val navigationType =
                        when {
                            inOperations || (uiState.screen == VentScreen.SCANNER && !expanded) -> NavigationSuiteType.None
                            !mediumWidth -> NavigationSuiteType.ShortNavigationBarCompact
                            !expandedWidth -> NavigationSuiteType.WideNavigationRailCollapsed
                            else -> NavigationSuiteType.WideNavigationRailExpanded
                        }
                    NavigationSuiteScaffold(
                        modifier = Modifier.fillMaxSize(),
                        layoutType = navigationType,
                        containerColor = MaterialTheme.colorScheme.background,
                        contentColor = MaterialTheme.colorScheme.onBackground,
                        navigationSuiteItems = {
                            items.forEach { item ->
                                val selected = uiState.screen == item.screen
                                item(
                                    selected = selected,
                                    onClick = { onAction(VentAction.Navigate(item.screen)) },
                                    icon = {
                                        Icon(
                                            if (selected) item.selectedIcon else item.icon,
                                            contentDescription = item.label,
                                        )
                                    },
                                    label = { Text(item.label) },
                                    alwaysShowLabel = true,
                                )
                            }
                        },
                    ) {
                        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                                Box(
                                    Modifier
                                        .fillMaxHeight()
                                        .fillMaxWidth()
                                        .widthIn(max = MaterialTheme.spacing.contentMax),
                                ) {
                                    Column(Modifier.fillMaxSize()) {
                                        if (uiState.operationBusy) LinearProgressIndicator(Modifier.fillMaxWidth())
                                        Box(Modifier.weight(1f)) { VentSurface(uiState, onAction, expanded, authState.email, authViewModel::showEventPicker, authViewModel::signOut) }
                                    }
                                }
                            }
                            SnackbarHost(snackbarHost, Modifier.fillMaxWidth().navigationBarsPadding())
                        }
                    }
                    SessionReminderHost(uiState, onAction)
                }
            }
        }
    }
}

@Composable private fun VentSurface(
    uiState: VentUiState,
    onAction: (VentAction) -> Unit,
    expanded: Boolean,
    email: String,
    onSwitchEvent: () -> Unit,
    onSignOut: () -> Unit,
) {
    val target = uiState.screen.toRoute()
    val backStack = rememberNavBackStack(ventNavigationConfig, target)
    BindBrowserNavigation(backStack)
    LaunchedEffect(target) {
        if (backStack.lastOrNull() != target) backStack.add(target)
    }
    LaunchedEffect(uiState.role) {
        if (backStack.lastOrNull()?.toScreen()?.let { it != uiState.screen } == true) {
            backStack.clear()
            backStack.add(target)
        }
    }
    LaunchedEffect(backStack.lastOrNull()) {
        backStack.lastOrNull()?.toScreen()?.takeIf { it != uiState.screen }?.let {
            onAction(VentAction.Navigate(it))
        }
    }
    val motion = remember { SessionMotion() }
    CompositionLocalProvider(LocalSessionMotion provides motion) {
        NavDisplay(
            backStack = backStack,
            transitionSpec = {
                (
                    scaleIn(tween(250, easing = FastOutSlowInEasing), initialScale = .88f, transformOrigin = motion.origin) +
                        fadeIn(tween(250))
                ) togetherWith fadeOut(tween(200))
            },
            popTransitionSpec = {
                fadeIn(tween(250)) togetherWith (
                    scaleOut(
                        tween(250, easing = FastOutSlowInEasing),
                        targetScale = .88f,
                        transformOrigin = motion.origin,
                    ) + fadeOut(tween(200))
                )
            },
            predictivePopTransitionSpec = {
                slideInHorizontally(tween(250)) { -it / 4 } togetherWith slideOutHorizontally(tween(250)) { it }
            },
            onBack = {
                if (backStack.size > 1) backStack.removeAt(backStack.lastIndex)
            },
            entryProvider =
                entryProvider {
                    entry<EventRoute> { EventHome(uiState, onAction, expanded) }
                    entry<ScheduleRoute> {
                        if (uiState.role == Role.ORGANIZER) {
                            RedesignedOrgScheduleScreen(uiState, onAction)
                        } else {
                            SessionsHome(uiState, onAction)
                        }
                    }
                    entry<SeatRoute> {
                        if (uiState.role == Role.ORGANIZER) {
                            RedesignedOrganizerSeatingScreen(uiState, onAction)
                        } else {
                            RedesignedDirectionsScreen(uiState) { onAction(VentAction.Navigate(VentScreen.PROFILE)) }
                        }
                    }
                    entry<QuestsRoute> {
                        RedesignedQuestsScreen(uiState, email, onAction) {
                            onAction(VentAction.Navigate(VentScreen.WRAPPED))
                        }
                    }
                    entry<ProfileRoute> {
                        if (uiState.role == Role.ORGANIZER) {
                            OrganizerOperations(VentScreen.SETUP, uiState, onAction, onSignOut)
                        } else {
                            RedesignedPassScreen(
                                uiState = uiState,
                                attendeeName = email,
                                eventTitle = uiState.eventTitle,
                                onDirections = { onAction(VentAction.Navigate(VentScreen.SEAT)) },
                            )
                        }
                    }
                    entry<OrganizerRoute> { RedesignedOrganizerMainScreen(uiState, onAction) }
                    entry<PeopleRoute> { RedesignedAttendeesScreen(uiState, onAction) }
                    entry<ScannerRoute> { ScanEntry(uiState, onAction) }
                    entry<WrappedRoute> {
                        if (uiState.role == Role.ORGANIZER) {
                            RedesignedProfileScreen(uiState, email, onSignOut) { preferences ->
                                (uiState.preferences - preferences).forEach { onAction(VentAction.TogglePreference(it)) }
                                (preferences - uiState.preferences).forEach { onAction(VentAction.TogglePreference(it)) }
                            }
                        } else AttendeeProfileScreen(uiState, email, onSwitchEvent, onSignOut)
                    }
                    entry<DoorRoute> { RedesignedDoorCheckInScreen(uiState, onAction) }
                    entry<OccupancyRoute> { RedesignedOccupancyScreen(uiState, onAction) }
                    entry<ControlsRoute> { RedesignedLiveControlsScreen(uiState, onAction) }
                    entry<SetupRoute> { OrganizerOperations(VentScreen.SETUP, uiState, onAction, onSignOut) }
                    entry<ProjectorRoute> {
                        if (expanded) {
                            SummitScreen(VentScreen.PROJECTOR, uiState, onAction)
                        } else {
                            LaunchedEffect(Unit) { onAction(VentAction.Navigate(VentScreen.ORGANIZER)) }
                        }
                    }
                    entry<ConfirmedRoute> { SummitScreen(VentScreen.CONFIRMED, uiState, onAction) }
                    entry<DuplicateRoute> { SummitScreen(VentScreen.DUPLICATE, uiState, onAction) }
                    entry<WrongRoute> { SummitScreen(VentScreen.WRONG, uiState, onAction) }
                    entry<ExpiredRoute> { SummitScreen(VentScreen.EXPIRED, uiState, onAction) }
                },
        )
    }
}

private fun VentScreen.toRoute(): VentRoute =
    when (this) {
        VentScreen.EVENT -> EventRoute
        VentScreen.SCHEDULE -> ScheduleRoute
        VentScreen.SEAT -> SeatRoute
        VentScreen.QUESTS -> QuestsRoute
        VentScreen.PROFILE -> ProfileRoute
        VentScreen.ORGANIZER -> OrganizerRoute
        VentScreen.PEOPLE -> PeopleRoute
        VentScreen.SCANNER -> ScannerRoute
        VentScreen.WRAPPED -> WrappedRoute
        VentScreen.DOOR -> DoorRoute
        VentScreen.OCCUPANCY -> OccupancyRoute
        VentScreen.CONTROLS -> ControlsRoute
        VentScreen.SETUP -> SetupRoute
        VentScreen.PROJECTOR -> ProjectorRoute
        VentScreen.CONFIRMED -> ConfirmedRoute
        VentScreen.DUPLICATE -> DuplicateRoute
        VentScreen.WRONG -> WrongRoute
        VentScreen.EXPIRED -> ExpiredRoute
    }

internal fun NavKey.toScreen(): VentScreen =
    when (this) {
        EventRoute -> VentScreen.EVENT
        ScheduleRoute -> VentScreen.SCHEDULE
        SeatRoute -> VentScreen.SEAT
        QuestsRoute -> VentScreen.QUESTS
        ProfileRoute -> VentScreen.PROFILE
        OrganizerRoute -> VentScreen.ORGANIZER
        PeopleRoute -> VentScreen.PEOPLE
        ScannerRoute -> VentScreen.SCANNER
        WrappedRoute -> VentScreen.WRAPPED
        DoorRoute -> VentScreen.DOOR
        OccupancyRoute -> VentScreen.OCCUPANCY
        ControlsRoute -> VentScreen.CONTROLS
        SetupRoute -> VentScreen.SETUP
        ProjectorRoute -> VentScreen.PROJECTOR
        ConfirmedRoute -> VentScreen.CONFIRMED
        DuplicateRoute -> VentScreen.DUPLICATE
        WrongRoute -> VentScreen.WRONG
        ExpiredRoute -> VentScreen.EXPIRED
        else -> error("Unknown Vent navigation route: $this")
    }

@Composable internal fun Page(
    title: String,
    modifier: Modifier = Modifier,
    actions: @Composable RowScope.() -> Unit = {
    },
    content: @Composable ColumnScope.() -> Unit,
) {
    Surface(modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
        Column(
            Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)),
        ) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End, content = actions)
            Column(Modifier.fillMaxSize(), content = content)
        }
    }
}

@Composable private fun EventHome(
    uiState: VentUiState,
    onAction: (VentAction) -> Unit,
    expanded: Boolean,
) {
    EventDetailScreen(uiState, onAction, expanded)
}

@Composable
private fun CheckInBottomBar(
    items: List<NavItem>,
    selected: VentScreen,
    navigate: (VentScreen) -> Unit,
) {
    val space = MaterialTheme.spacing
    val barColor = MaterialTheme.colorScheme.surfaceContainerHighest
    val cutoutColor = MaterialTheme.colorScheme.surface
    Box(Modifier.fillMaxWidth().navigationBarsPadding(), contentAlignment = Alignment.TopCenter) {
        Row(
            Modifier
                .padding(top = space.md)
                .fillMaxWidth()
                .height(space.heroIcon)
                .drawBehind {
                    drawRect(barColor)
                    drawCircle(
                        cutoutColor,
                        radius = (space.touch / 2 + space.xs).toPx(),
                        center = Offset(size.width / 2, (space.touch / 2 - space.md).toPx()),
                    )
                },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            items.forEachIndexed { index, item ->
                if (index == items.size / 2) Spacer(Modifier.width(space.action + space.sm))
                NavigationBarItem(
                    selected = selected == item.screen,
                    onClick = { navigate(item.screen) },
                    icon = { Icon(if (selected == item.screen) item.selectedIcon else item.icon, item.label) },
                    colors =
                        NavigationBarItemDefaults.colors(
                            indicatorColor = androidx.compose.ui.graphics.Color.Transparent,
                            selectedIconColor = MaterialTheme.colorScheme.primary,
                        ),
                )
            }
        }
        SmallFloatingActionButton(
            onClick = { navigate(VentScreen.SCANNER) },
            modifier = Modifier.size(space.touch),
            shape = androidx.compose.foundation.shape.CircleShape,
        ) {
            Icon(Icons.Outlined.QrCodeScanner, "Scan to check in")
        }
    }
}

@Composable
internal fun Modifier.conferencePattern(): Modifier {
    val accent = MaterialTheme.colorScheme.primary.copy(alpha = 0.08f)
    val spacing = MaterialTheme.spacing.xxl
    return drawBehind {
        val interval = spacing.toPx()
        var x = interval
        while (x < size.width + size.height) {
            drawLine(accent, Offset(x, 0f), Offset(x - size.height, size.height))
            x += interval
        }
    }
}

@Composable
private fun OrganizerDashboard(
    ui: VentUiState,
    expanded: Boolean,
    dispatch: (VentAction) -> Unit,
) {
    val space = MaterialTheme.spacing

    fun open(screen: VentScreen) = dispatch(VentAction.Navigate(screen))
    Box(Modifier.fillMaxSize()) {
        Page(ui.eventTitle, actions = {
            TextButton({ open(VentScreen.SETUP) }) { Text("Set up") }
        }) {
            LazyColumn(contentPadding = PaddingValues(space.lg), verticalArrangement = Arrangement.spacedBy(space.md)) {
                item {
                    val sessions = (SummitSession.entries + ui.sessionDetails.keys).distinct()
                    val session =
                        sessions.firstOrNull { ui.sessionDetails[it]?.phase == SessionPhase.LIVE }
                            ?: sessions.firstOrNull { (ui.sessionDetails[it]?.phase ?: SessionPhase.UPCOMING) == SessionPhase.UPCOMING }
                            ?: ui.session
                    val details = ui.sessionDetails[session] ?: SessionDetails(session.title, session.time, session.room, session.speaker)
                    OutlinedCard(Modifier.fillMaxWidth().heightIn(min = space.huge * 4 + space.xl)) {
                        Column(Modifier.padding(space.md), verticalArrangement = Arrangement.spacedBy(space.sm)) {
                            SessionStatus(details.phase)
                            Text(details.title, style = MaterialTheme.typography.titleLarge)
                            Text(details.time + " · " + details.room, style = MaterialTheme.typography.labelLarge)
                            Button({
                                dispatch(VentAction.OpenSession(session))
                                if (details.phase == SessionPhase.UPCOMING) {
                                    dispatch(VentAction.SetSessionPhase(session, SessionPhase.LIVE))
                                } else {
                                    open(VentScreen.CONTROLS)
                                }
                            }, Modifier.fillMaxWidth().height(space.action)) {
                                Text(if (details.phase == SessionPhase.UPCOMING) "Start" else "Open live controls")
                            }
                        }
                    }
                }
                item {
                    Text("Today", style = MaterialTheme.typography.titleLarge)
                    Row(horizontalArrangement = Arrangement.spacedBy(space.md)) {
                        OrganizerStatusTile(
                            "Checked in",
                            ui.checkIns[ui.session].orEmpty().size,
                            Icons.Outlined.CheckCircle,
                            MaterialTheme.colorScheme.success,
                            Modifier.weight(1f),
                        )
                        OrganizerStatusTile(
                            "Assigned",
                            ui.seatAssignments[ui.session].orEmpty().size,
                            Icons.Outlined.Chair,
                            MaterialTheme.colorScheme.secondary,
                            Modifier.weight(1f),
                        )
                        val blocked = ui.venueRows.sumOf { row -> row.seats.count { it.availability == SeatAvailability.BLOCKED } }
                        OrganizerStatusTile(
                            "Blocked",
                            blocked,
                            Icons.Outlined.WarningAmber,
                            if (blocked >
                                0
                            ) {
                                MaterialTheme.colorScheme.error
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            Modifier.weight(1f),
                        )
                    }
                }
                item { Text("Live operations", style = MaterialTheme.typography.titleLarge) }
                val links =
                    listOf(
                        Triple(VentScreen.SCHEDULE, "Sessions and seating", "Review session details and manage seat layouts"),
                        Triple(VentScreen.PEOPLE, "Manage attendees", "Add attendees or upload a CSV"),
                        Triple(VentScreen.OCCUPANCY, "Occupancy", "Review room status"),
                        Triple(VentScreen.CONTROLS, "Live controls", "Manage session operations"),
                    ) + if (expanded) listOf(Triple(VentScreen.PROJECTOR, "Projector", "Open the stage display")) else emptyList()
                items(links, key = { it.first.name }) { (screen, title, detail) ->
                    Card(onClick = { open(screen) }, modifier = Modifier.fillMaxWidth()) {
                        ListItem(
                            headlineContent = { Text(title) },
                            supportingContent = { Text(detail) },
                            trailingContent = { Icon(Icons.Outlined.ChevronRight, null) },
                            colors = ListItemDefaults.colors(containerColor = androidx.compose.ui.graphics.Color.Transparent),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun OrganizerStatusTile(
    label: String,
    value: Int,
    icon: ImageVector,
    tint: Color,
    modifier: Modifier,
) {
    OutlinedCard(modifier.heightIn(min = MaterialTheme.spacing.touch * 2)) {
        Column(Modifier.padding(MaterialTheme.spacing.md), verticalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.xs)) {
            Icon(icon, null, tint = tint)
            Text(value.toString(), style = MaterialTheme.typography.displaySmall, color = tint)
            Text(label, style = MaterialTheme.typography.labelLarge)
        }
    }
}

@Composable private fun Metric(
    value: String,
    label: String,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier,
        shape = RoundedCornerShape(MaterialTheme.spacing.lg),
        color = MaterialTheme.colorScheme.secondaryContainer,
    ) {
        Column(Modifier.padding(MaterialTheme.spacing.xl)) {
            Text(
                value,
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
            )
            Text(label, color = MaterialTheme.colorScheme.onSecondaryContainer)
        }
    }
}

@Composable private fun SectionTitle(
    title: String,
    trailing: String,
) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
        Text(trailing, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
    }
}

/**
 * 1:1 Pixel-Accurate Implementation of .nav (Bottom Tabs)
 * Visual Specifications:
 * - display: grid, repeat(4, 1fr)
 * - padding: 8px 12px 16px
 * - background: var(--card)
 * - font-size: 12px
 * - a: padding 15px 0, border-radius 14px, color: var(--muted), font-weight: 500
 * - a[aria-current="page"]: background: var(--priBox), color: var(--onPriBox), font-weight: 700
 */
@Composable
private fun RedesignedBottomNavigation(
    items: List<NavItem>,
    selected: VentScreen,
    onSelect: (VentScreen) -> Unit,
) {
    val spacing = MaterialTheme.spacing
    val colors = MaterialTheme.colorScheme

    Surface(
        modifier =
            Modifier
                .fillMaxWidth()
                .navigationBarsPadding(),
        color = colors.surface,
    ) {
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = spacing.md, vertical = spacing.sm),
            horizontalArrangement = Arrangement.spacedBy(spacing.xs),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            items.forEach { item ->
                val isSelected = selected == item.screen
                Surface(
                    shape = VentButtonShape,
                    color = if (isSelected) colors.primaryContainer else colors.surface,
                    modifier =
                        Modifier
                            .weight(1f)
                            .clickable { onSelect(item.screen) },
                ) {
                    Box(
                        modifier = Modifier.padding(vertical = spacing.md + spacing.xxs),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = item.label,
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                            color = if (isSelected) colors.onPrimaryContainer else colors.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

/**
 * 1:1 Pixel-Accurate Implementation of .v.desk .side (Desktop Sidebar)
 * Visual Specifications:
 * - width: 220px
 * - padding: 28px 16px
 * - background: var(--card)
 * - gap: 6px
 * - b: font-size 22px, padding 0 12px 20px
 * - a: padding 14px 12px, border-radius 12px, color: var(--muted)
 * - a[aria-current="page"]: background: var(--priBox), color: var(--onPriBox), font-weight: 700
 */
@Composable
private fun RedesignedSideNavigation(
    items: List<NavItem>,
    selected: VentScreen,
    onSelect: (VentScreen) -> Unit,
    isOrganizer: Boolean,
) {
    val spacing = MaterialTheme.spacing
    val colors = MaterialTheme.colorScheme

    Surface(
        modifier =
            Modifier
                .width(spacing.sidebarWidth)
                .fillMaxHeight(),
        color = colors.surface,
    ) {
        Column(
            modifier =
                Modifier
                    .fillMaxSize()
                    .padding(horizontal = spacing.lg, vertical = spacing.gutter),
            verticalArrangement = Arrangement.spacedBy(spacing.sm - spacing.xxs),
        ) {
            Text(
                text = if (isOrganizer) "Vent Organizer" else "Vent",
                style = MaterialTheme.typography.headlineSmall,
                color = colors.onSurface,
                modifier = Modifier.padding(start = spacing.md, end = spacing.md, bottom = spacing.xxl),
            )

            items.forEach { item ->
                val isSelected = selected == item.screen
                Surface(
                    shape = VentInputFieldShape,
                    color = if (isSelected) colors.primaryContainer else colors.surface,
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .clickable { onSelect(item.screen) },
                ) {
                    Box(
                        modifier = Modifier.padding(horizontal = spacing.md, vertical = spacing.gap),
                        contentAlignment = Alignment.CenterStart,
                    ) {
                        Text(
                            text = item.label,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.SemiBold,
                            color = if (isSelected) colors.onPrimaryContainer else colors.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}
