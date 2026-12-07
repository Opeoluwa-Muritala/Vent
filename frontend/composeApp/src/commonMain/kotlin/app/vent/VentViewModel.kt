package app.vent

import androidx.lifecycle.viewModelScope
import app.vent.architecture.MviViewModel
import app.vent.data.VentLocalState
import app.vent.data.VentLocalStore
import app.vent.data.VentApi
import app.vent.data.LocalAgendaDraft
import app.vent.data.LocalAgendaRow
import app.vent.api.EventAttendeeDto
import app.vent.api.QuestDto
import app.vent.api.CreateQuestRequest
import app.vent.api.UpdateEventRequest
import app.vent.api.CreateHallRequest
import app.vent.api.CreateSessionRequest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.time.Duration.Companion.days

enum class VentScreen {
    EVENT,
    SCHEDULE,
    SEAT,
    QUESTS,
    PROFILE,
    ORGANIZER,
    PEOPLE,
    SCANNER,
    WRAPPED,
    DOOR,
    OCCUPANCY,
    CONTROLS,
    SETUP,
    PROJECTOR,
    CONFIRMED,
    DUPLICATE,
    WRONG,
    EXPIRED,
}

private fun sessionTime(
    eventStartsAt: String,
    day: Int,
    time: String,
    offsetMinutes: Int = 0,
): String? = runCatching {
    val match = Regex("(\\d{1,2}):(\\d{2})\\s*(AM|PM)", RegexOption.IGNORE_CASE).matchEntire(time.trim())
        ?: error("Invalid time")
    val hour12 = match.groupValues[1].toInt().also { require(it in 1..12) }
    val minute = match.groupValues[2].toInt().also { require(it in 0..59) }
    val isPm = match.groupValues[3].equals("PM", ignoreCase = true)
    var total = (hour12 % 12 + if (isPm) 12 else 0) * 60 + minute + offsetMinutes
    var dayShift = day - 1
    while (total < 0) {
        total += 24 * 60
        dayShift -= 1
    }
    while (total >= 24 * 60) {
        total -= 24 * 60
        dayShift += 1
    }
    val date = (kotlin.time.Instant.parse(eventStartsAt) + dayShift.days).toString().substringBefore('T')
    val hour = total / 60
    val minuteOfDay = total % 60
    "${date}T${hour.toString().padStart(2, '0')}:${minuteOfDay.toString().padStart(2, '0')}:00Z"
}.getOrNull()

private fun Set<String>.toggled(item: String): Set<String> = if (item in this) this - item else this + item

data class VentUiState(
    val pollResults: Map<String, app.vent.api.PollResultsDto> = emptyMap(),
    val occupancy: List<app.vent.api.OccupancyDto> = emptyList(),
    val recap: app.vent.api.WrappedCardDto? = null,
    val operationBusy: Boolean = false,
    val operationError: String? = null,
    val staffInvitation: app.vent.api.StaffInvitationDto? = null,
    val scanResult: app.vent.api.CheckInResponse? = null,
    val attendeeRecords: List<EventAttendeeDto> = emptyList(),
    val halls: List<app.vent.api.HallDto> = emptyList(),
    val assignmentPreview: app.vent.api.AssignmentPreviewDto? = null,
    val sessionDetails: Map<SummitSession, SessionDetails> = emptyMap(),
    val sessionRatings: Map<SummitSession, Int> = emptyMap(),
    val reminders: Map<SummitSession, Long> = emptyMap(),
    val checkIns: Map<SummitSession, Set<String>> = emptyMap(),
    val questDefinitions: List<QuestDefinition> = emptyList(),
    val questResponses: Map<String, Map<String, String>> = emptyMap(),
    val seatAssignments: Map<SummitSession, Map<String, String>> = emptyMap(),
    val customQuests: List<String> = emptyList(),
    val attendees: Set<String> = emptySet(),
    val attendeeNames: Map<String, String> = emptyMap(),
    val session: SummitSession = SummitSession.KEYNOTE,
    val seating: Map<SummitSession, SessionSeating> = emptyMap(),
    val eventTitle: String = "Vent",
    val eventStartsAt: String = "",
    val eventEndsAt: String = "",
    val eventPublished: Boolean = true,
    val eventQuests: List<QuestDto> = emptyList(),
    val liveEventData: Boolean = false,
    val eventDays: Int = 2,
    val eventAccent: Int? = null,
    val previewAccent: Int? = null,
    val pollPaused: Boolean = false,
    val bookmarks: Set<String> = emptySet(),
    val preferences: Set<String> = emptySet(),
    val activeGate: String = "West Door 2",
    val screen: VentScreen = VentScreen.SCHEDULE,
    val role: Role = Role.ATTENDEE,
    val confirmedSeat: String = "B4",
    val selectedSeat: String = "B4",
    val isCheckedIn: Boolean = false,
    val message: String? = null,
    val isLoading: Boolean = true,
    val seatLayoutMode: SeatLayoutMode = SeatLayoutMode.FLAT,
    val venueRows: List<VenueRow> = initialVenueRows(),
    val editingRowLabel: String = "A",
    val seatEditMode: SeatEditMode = SeatEditMode.TYPE,
    val seatEditAvailability: SeatAvailability = SeatAvailability.AVAILABLE,
    val seatEditType: SeatType = SeatType.STANDARD,
    val seatSelectionOpen: Boolean = true,
    val layoutPublication: LayoutPublication = LayoutPublication.DRAFT,
    val agendaDraft: LocalAgendaDraft? = null,
)

sealed interface VentAction {
    data class SubmitCheckIn(val token: String) : VentAction
    data class StaffCheckIn(val token: String? = null, val attendeeId: String? = null) : VentAction
    data object ResetScan : VentAction
    data object PreviewAssignments : VentAction
    data object CommitAssignments : VentAction
    data object GenerateWrapped : VentAction
    data class ImportAttendees(val items: List<app.vent.api.ImportEventAttendee>) : VentAction
    data class InviteStaff(val email: String) : VentAction
    data class PreviewEventAccent(
        val argb: Int?,
    ) : VentAction

    data class SetQuestPhase(
        val title: String,
        val phase: QuestPhase,
    ) : VentAction

    data class SetSessionPhase(
        val session: SummitSession,
        val phase: SessionPhase,
    ) : VentAction

    data class RateSession(
        val session: SummitSession,
        val rating: Int,
    ) : VentAction

    data class SetReminder(
        val session: SummitSession,
        val timestamp: Long?,
    ) : VentAction

    data class SaveSessionDetails(
        val session: SummitSession,
        val details: SessionDetails,
    ) : VentAction

    data class CreateSession(
        val details: SessionDetails,
    ) : VentAction

    data class SaveAgendaDraft(val draft: LocalAgendaDraft) : VentAction
    data object SyncAgendaDraft : VentAction
    data object ClearAgendaDraft : VentAction

    data class PublishQuest(
        val quest: QuestDefinition,
    ) : VentAction

    data class CompleteQuest(
        val title: String,
        val answer: String,
    ) : VentAction

    data object AutoAssignSeats : VentAction

    data class CreateQuest(
        val title: String,
    ) : VentAction

    data class AddAttendees(
        val text: String,
    ) : VentAction

    data class OpenSession(
        val session: SummitSession,
    ) : VentAction

    data class RenameEvent(
        val title: String,
    ) : VentAction

    data object ToggleEventPublication : VentAction

    data class CreateEventQuest(val type: String, val target: Int, val points: Int) : VentAction

    data class UpdateEventQuest(val id: String, val type: String, val target: Int, val points: Int) : VentAction

    data class SetEventDays(
        val count: Int,
    ) : VentAction

    data class SetEventAccent(
        val argb: Int?,
    ) : VentAction

    data object TogglePoll : VentAction

    data class Bookmark(
        val title: String,
    ) : VentAction

    data class TogglePreference(
        val name: String,
    ) : VentAction

    data class SelectGate(
        val gate: String,
    ) : VentAction

    data class Navigate(
        val destination: VentScreen,
    ) : VentAction

    data class SwitchRole(
        val role: Role,
    ) : VentAction

    data class SelectSeat(
        val label: String,
    ) : VentAction

    data object LocateConfirmedSeat : VentAction

    data object ConfirmSeat : VentAction

    data object CheckIn : VentAction

    data object ClearMessage : VentAction

    data class SetSeatLayout(
        val mode: SeatLayoutMode,
    ) : VentAction

    data object AddSeatRow : VentAction

    data class SetSeatEditMode(
        val mode: SeatEditMode,
    ) : VentAction

    data class SetSeatEditAvailability(
        val availability: SeatAvailability,
    ) : VentAction

    data class SetSeatEditType(
        val type: SeatType,
    ) : VentAction

    data class ApplySeatEdit(
        val label: String,
    ) : VentAction

    data class SelectEditingRow(
        val label: String,
    ) : VentAction

    data object AddSeatToRow : VentAction

    data object RemoveSeatFromRow : VentAction

    data object ToggleEditingRowTier : VentAction

    data class MoveEditingRow(
        val offset: Int,
    ) : VentAction

    data object RemoveEditingRow : VentAction

    data class SetSeatSelectionOpen(
        val open: Boolean,
    ) : VentAction

    data object SaveLayoutDraft : VentAction

    data object PublishLayout : VentAction
}

sealed interface VentEffect

private fun VentUiState.sessionSeating() =
    SessionSeating(
        confirmedSeat,
        isCheckedIn,
        venueRows,
        seatLayoutMode,
        seatSelectionOpen,
        layoutPublication,
    )

class VentViewModel(
    private val localStore: VentLocalStore,
    private val attendeeOnly: Boolean = false,
    private val startAsOrganizer: Boolean = false,
    private val accountEmail: String = "",
    private val api: VentApi? = null,
    private val eventId: String = "",
    private val initialEvent: app.vent.api.EventDto? = null,
    private val startAsStaff: Boolean = false,
) : MviViewModel<VentUiState, VentAction, VentEffect>(
    VentUiState(
        role = if (startAsStaff) Role.STAFF else if (startAsOrganizer) Role.ORGANIZER else Role.ATTENDEE,
        screen = if (startAsStaff) VentScreen.DOOR else if (startAsOrganizer) VentScreen.ORGANIZER else VentScreen.SCHEDULE,
        eventTitle = initialEvent?.title ?: if (eventId.isBlank()) "Vent" else "",
        eventStartsAt = initialEvent?.startsAt.orEmpty(),
        eventEndsAt = initialEvent?.endsAt.orEmpty(),
        eventPublished = initialEvent?.published ?: true,
        eventAccent = initialEvent?.seedArgb?.toULongOrNull(16)?.toInt(),
        liveEventData = initialEvent != null || eventId.isNotBlank(),
        venueRows = if (initialEvent != null || eventId.isNotBlank()) emptyList() else initialVenueRows(),
        confirmedSeat = if (eventId.isBlank()) "B4" else "",
        selectedSeat = if (eventId.isBlank()) "B4" else "",
    ),
) {
    internal suspend fun syncPreferences() {
        (localStore as? app.vent.data.SyncingVentLocalStore)?.syncPreferences()
    }

    internal fun syncPendingAgenda() {
        if (mutableState.value.agendaDraft?.pendingSync == true && !mutableState.value.operationBusy) onAction(VentAction.SyncAgendaDraft)
    }

    internal suspend fun refreshLiveData() {
        val service = api ?: return
        if (eventId.isBlank() || mutableState.value.operationBusy) return
        val event = service.events().firstOrNull { it.id == eventId } ?: return
        mutableState.update { state -> state.copy(sessionDetails = state.sessionDetails.mapValues { (key, details) ->
            details.copy(phase = event.sessions.firstOrNull { it.id == key.name }?.phase?.let { runCatching { SessionPhase.valueOf(it) }.getOrNull() } ?: details.phase)
        }) }
        if (mutableState.value.role == Role.STAFF) return
        val polls = event.sessions.flatMap { service.sessionPolls(it.id) }
        val results = polls.associate { it.id to service.pollResults(it.id) }
        mutableState.update { state -> state.copy(
            questDefinitions = polls.map { QuestDefinition(it.question, "Poll", it.question, 0, it.options,
                phase = if (it.status == "CLOSED") QuestPhase.ENDED else QuestPhase.LIVE, id = it.id, sessionId = it.sessionId) },
            pollPaused = polls.any { it.sessionId == state.session.name && it.status == "PAUSED" }, pollResults = results) }
        if (mutableState.value.role == Role.ORGANIZER) {
            val occupancy = service.occupancy(eventId)
            mutableState.update { it.copy(occupancy = occupancy) }
        } else {
            val recap = service.wrapped(eventId)
            mutableState.update { it.copy(recap = recap) }
        }
    }

    internal suspend fun refreshVisiblePollResults() {
        val service = api ?: return
        val state = mutableState.value
        if (!state.liveEventData || state.operationBusy || state.role == Role.STAFF) return
        val visiblePolls = state.questDefinitions.filter {
            it.kind == "Poll" && it.id != null && it.phase != QuestPhase.ENDED && it.sessionId == state.session.name
        }
        val results = visiblePolls.associate { checkNotNull(it.id) to service.pollResults(checkNotNull(it.id)) }
        mutableState.update { it.copy(pollResults = it.pollResults + results) }
    }

    private fun saveEventSettings(next: VentUiState) {
        if (api == null || eventId.isBlank() || !beforeEventSettingsValid(next)) {
            mutableState.update { it.copy(message = "Event details are unavailable or invalid.") }
            return
        }
        mutableState.value = next.copy(operationBusy = true, message = "Saved locally. Syncing event settings…")
        persist()
        viewModelScope.launch {
            runCatching {
                api.updateEvent(
                    eventId,
                    UpdateEventRequest(
                        title = next.eventTitle.trim(),
                        startsAt = next.eventStartsAt,
                        endsAt = next.eventEndsAt,
                        seedArgb = (next.eventAccent ?: 0xFF6750A4.toInt()).toUInt().toString(16).uppercase().padStart(8, '0'),
                        published = next.eventPublished,
                    ),
                )
            }.onSuccess { updated ->
                mutableState.update {
                    it.copy(
                        operationBusy = false,
                        eventTitle = updated.title,
                        eventStartsAt = updated.startsAt,
                        eventEndsAt = updated.endsAt,
                        eventAccent = updated.seedArgb.toULongOrNull(16)?.toInt(),
                        eventPublished = updated.published,
                        previewAccent = null,
                        message = "Event settings saved.",
                    )
                }
                persist()
            }.onFailure { failure ->
                if (failure is kotlinx.coroutines.CancellationException) throw failure
                mutableState.update { it.copy(operationBusy = false, message = "Event settings are saved locally and will retry when you are online.") }
            }
        }
    }

    private fun saveQuest(type: String, target: Int, points: Int, questId: String?) {
        if (mutableState.value.role != Role.ORGANIZER || api == null || eventId.isBlank() ||
            type !in setOf("SESSIONS_CHECKED_IN", "POLLS_ANSWERED") || target !in 1..100 || points !in 0..1000
        ) {
            mutableState.update { it.copy(message = "Quest settings are invalid or unavailable.") }
            return
        }
        viewModelScope.launch {
            runCatching {
                val request = CreateQuestRequest(type, target, points, "$type-$target")
                if (questId == null) api.createEventQuest(eventId, request) else api.updateEventQuest(eventId, questId, request)
                api.quests(eventId)
            }.onSuccess { quests ->
                mutableState.update { it.copy(eventQuests = quests, message = "Quest saved to this event.") }
            }.onFailure { failure ->
                if (failure is kotlinx.coroutines.CancellationException) throw failure
                mutableState.update { it.copy(message = "Quest could not be saved. Check your connection and try again.") }
            }
        }
    }

    private fun createRemoteSession(details: SessionDetails) {
        val service = api ?: return
        val times = Regex("\\d{1,2}:\\d{2}\\s*(?:AM|PM)", RegexOption.IGNORE_CASE).findAll(details.time).map { it.value }.toList()
        val start = times.getOrNull(0)?.let { sessionTime(eventStartsAt = mutableState.value.eventStartsAt, day = details.day, time = it) }
        val end = times.getOrNull(1)?.let { sessionTime(eventStartsAt = mutableState.value.eventStartsAt, day = details.day, time = it) }
        val checkInOpen = sessionTime(mutableState.value.eventStartsAt, details.day, details.checkInOpen)
        val checkInClose = sessionTime(mutableState.value.eventStartsAt, details.day, details.checkInClose)
        val startAt = start
        val endAt = end
        val opensAt = checkInOpen
        val closesAt = checkInClose
        if (startAt == null || endAt == null || opensAt == null || closesAt == null || startAt >= endAt || opensAt >= closesAt) {
            mutableState.update { it.copy(message = "Enter valid session and check-in times.") }
            return
        }
        viewModelScope.launch {
            runCatching {
                val hall = details.hallId?.let { service.hall(it) }
                    ?: service.createHall(eventId, CreateHallRequest(
                        name = details.room.trim(),
                        width = 32.0,
                        height = 28.0,
                        seats = initialVenueRows().flatMapIndexed { rowIndex, venueRow ->
                            venueRow.seats.mapIndexed { seatIndex, seat ->
                                app.vent.api.SeatDto(seat.label, seat.label, seatIndex + 1.0, rowIndex + 1.0, 0.0, seat.type.name, "FREE")
                            }
                        },
                    ))
                val session = service.createSession(
                    CreateSessionRequest(
                        eventId = eventId,
                        hallId = hall.id,
                        title = details.title.trim(),
                        startsAt = startAt,
                        endsAt = endAt,
                        checkInOpensAt = opensAt,
                        checkInClosesAt = closesAt,
                        speaker = details.speaker.trim(),
                    ),
                )
                details.headerImage?.let { image ->
                    runCatching { service.uploadEventImage(eventId, session.id, image) }
                }
                session to hall
            }.onSuccess { (session, hall) ->
                val key = SummitSession(session.id)
                val sessionDetails = details.copy(
                    time = "${session.startsAt.substringAfter('T').take(5)} – ${session.endsAt.substringAfter('T').take(5)} UTC",
                    room = hall.name,
                    hallId = hall.id,
                    phase = SessionPhase.UPCOMING,
                )
                mutableState.update {
                    it.copy(
                        sessionDetails = it.sessionDetails + (key to sessionDetails),
                        screen = VentScreen.SCHEDULE,
                        message = "Session saved to ${it.eventTitle}.",
                        halls = (it.halls + hall).distinctBy { h -> h.id },
                    )
                }
                persist()
            }.onFailure { failure ->
                if (failure is kotlinx.coroutines.CancellationException) throw failure
                mutableState.update { it.copy(message = "Session could not be saved to this event. Check your connection and try again.") }
            }
        }
    }

    private fun syncAgendaDraft() {
        val service = api ?: return
        val draft = mutableState.value.agendaDraft ?: return
        if (draft.issues.isNotEmpty() || eventId.isBlank()) {
            mutableState.update { it.copy(message = "Resolve agenda issues before syncing.") }
            return
        }
        mutableState.update { it.copy(operationBusy = true, operationError = null) }
        viewModelScope.launch {
            runCatching {
                val hallsByName = service.eventHalls(eventId).associateBy { it.name.trim().lowercase() }.toMutableMap()
                val existingSessions = service.events().firstOrNull { it.id == eventId }?.sessions.orEmpty()
                val sessionEntries = mutableListOf<Pair<SummitSession, SessionDetails>>()
                for (row in draft.rows) {
                    val hall = hallsByName[row.hall.trim().lowercase()] ?: service.createHall(
                        eventId,
                        CreateHallRequest(
                            name = row.hall.trim(),
                            width = 32.0,
                            height = 28.0,
                            seats = initialVenueRows().flatMapIndexed { rowIndex, venueRow ->
                                venueRow.seats.mapIndexed { seatIndex, seat ->
                                    app.vent.api.SeatDto(seat.label, seat.label, seatIndex + 1.0, rowIndex + 1.0, 0.0, seat.type.name, if (seat.availability == SeatAvailability.BLOCKED) "BLOCKED" else "FREE")
                                }
                            },
                        ),
                    ).also { hallsByName[it.name.trim().lowercase()] = it }
                    val day = row.date.toIntOrNull()?.coerceIn(1, MAX_EVENT_DAYS) ?: runCatching {
                        (kotlin.time.Instant.parse("${row.date}T00:00:00Z") - kotlin.time.Instant.parse(mutableState.value.eventStartsAt.substringBefore('T') + "T00:00:00Z")).inWholeDays.toInt() + 1
                    }.getOrDefault(1).coerceIn(1, MAX_EVENT_DAYS)
                    val details = SessionDetails(row.title, "${row.start} – ${row.end}", hall.name, row.speakers.joinToString(" · ").ifBlank { "Speaker to be announced" }, day = day, hallId = hall.id, checkInOpen = row.checkInOpens, checkInClose = row.checkInCloses)
                    val existing = existingSessions.firstOrNull { it.title.equals(row.title.trim(), ignoreCase = true) && it.hallId == hall.id }
                    if (existing != null) {
                        sessionEntries += SummitSession(existing.id) to details.copy(hallId = hall.id)
                        continue
                    }
                    val times = Regex("\\d{1,2}:\\d{2}\\s*(?:AM|PM)", RegexOption.IGNORE_CASE).findAll(details.time).map { it.value }.toList()
                    val startAt = times.getOrNull(0)?.let { sessionTime(mutableState.value.eventStartsAt, day, it) } ?: error("Invalid start time for ${row.title}")
                    val endAt = times.getOrNull(1)?.let { sessionTime(mutableState.value.eventStartsAt, day, it) } ?: error("Invalid end time for ${row.title}")
                    val openAt = sessionTime(mutableState.value.eventStartsAt, day, row.checkInOpens) ?: error("Invalid check-in time for ${row.title}")
                    val closeAt = sessionTime(mutableState.value.eventStartsAt, day, row.checkInCloses) ?: error("Invalid check-in time for ${row.title}")
                    val session = service.createSession(CreateSessionRequest(eventId, hall.id, row.title.trim(), startAt, endAt, openAt, closeAt, details.speaker))
                    sessionEntries += SummitSession(session.id) to details.copy(hallId = hall.id)
                }
                hallsByName.values.toList() to sessionEntries
            }.onSuccess { (halls, sessions) ->
                mutableState.update { it.copy(operationBusy = false, halls = halls, sessionDetails = it.sessionDetails + sessions, agendaDraft = it.agendaDraft?.copy(pendingSync = false), message = "Agenda synced: ${sessions.size} sessions across ${halls.size} halls.") }
                persist()
            }.onFailure { failure ->
                if (failure is kotlinx.coroutines.CancellationException) throw failure
                mutableState.update { it.copy(operationBusy = false, message = "Agenda is saved locally and will retry when you are online.") }
            }
        }
    }

    private suspend fun refreshPolls(service: VentApi) {
        val state = mutableState.value
        val polls = state.sessionDetails.keys.flatMap { service.sessionPolls(it.name) }
        val results = polls.associate { it.id to service.pollResults(it.id) }
        mutableState.update { it.copy(questDefinitions = polls.map { poll ->
            QuestDefinition(poll.question, "Poll", poll.question, 0, poll.options,
                phase = if (poll.status == "CLOSED") QuestPhase.ENDED else QuestPhase.LIVE, id = poll.id, sessionId = poll.sessionId)
        }, pollResults = results, pollPaused = polls.any { poll -> poll.sessionId == it.session.name && poll.status == "PAUSED" }) }
    }

    private fun remoteOperation(block: suspend (VentApi) -> Unit) {
        if (mutableState.value.operationBusy) {
            mutableState.update { it.copy(message = "Wait for the current operation to finish.") }
            return
        }
        val service = api
        if (service == null || eventId.isBlank()) {
            mutableState.update { it.copy(operationError = "Select a connected event to perform this operation.") }
            return
        }
        mutableState.update { it.copy(operationBusy = true, operationError = null, message = null) }
        viewModelScope.launch {
            try {
                block(service)
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                mutableState.update {
                    it.copy(operationError = "Operation failed. Check your connection, event access and check-in times, then retry.")
                }
            } finally {
                mutableState.update { it.copy(operationBusy = false) }
            }
        }
    }

    private suspend fun loadSeating(service: VentApi, selected: SummitSession) {
        val details = mutableState.value.sessionDetails[selected] ?: return
        val hallId = details.hallId ?: return
        val hall = if (mutableState.value.role == Role.ORGANIZER) service.hallDraft(hallId) else service.hall(hallId)
        val snapshot = service.seats(selected.name)
        val live = snapshot.seats.associateBy { it.label }
        val rows = hall.seats.sortedBy { it.y }.groupBy { it.label.takeWhile(Char::isLetter) }.map { (label, seats) ->
            VenueRow(label, seats.sortedBy { it.x }.map { seat ->
                val current = live[seat.label]
                VenueSeat(seat.label, if (seat.type == "VIP") SeatTier.VIP else SeatTier.STANDARD,
                    when {
                        current?.state in setOf("ASSIGNED", "CHECKED_IN") -> SeatAvailability.BOOKED
                        seat.type == "BLOCKED" || seat.state == "BLOCKED" -> SeatAvailability.BLOCKED
                        else -> SeatAvailability.AVAILABLE
                    }, runCatching { SeatType.valueOf(seat.type) }.getOrDefault(SeatType.STANDARD))
            })
        }
        val bookings = if (mutableState.value.role == Role.ORGANIZER) service.sessionAttendees(selected.name) else emptyList()
        mutableState.update { state ->
            if (state.session != selected) return@update state
            val emails = state.attendeeRecords.associate { it.id to it.email }
            val mine = snapshot.seats.firstOrNull { it.isMine }
            state.copy(venueRows = rows, editingRowLabel = rows.firstOrNull()?.label.orEmpty(),
                layoutPublication = if (hall.layoutPublished) LayoutPublication.PUBLISHED else LayoutPublication.DRAFT,
                halls = (state.halls.filterNot { it.id == hall.id } + hall),
                seatLayoutMode = hall.elements.firstOrNull { it.kind == "LAYOUT" }?.label?.let {
                    runCatching { SeatLayoutMode.valueOf(it) }.getOrNull()
                } ?: SeatLayoutMode.FLAT,
                confirmedSeat = mine?.label.orEmpty(), selectedSeat = mine?.label.orEmpty(),
                isCheckedIn = mine?.state == "CHECKED_IN",
                seatAssignments = state.seatAssignments + (selected to bookings.associate { (emails[it.attendeeId] ?: it.attendeeId) to it.seatLabel }),
                checkIns = state.checkIns + (selected to bookings.filter { it.checkedIn }.mapTo(mutableSetOf()) { emails[it.attendeeId] ?: it.attendeeId }))
        }
    }

    private fun saveRemoteLayout(draft: Boolean) {
        val before = mutableState.value
        val hallId = before.sessionDetails[before.session]?.hallId
        if (hallId == null) {
            mutableState.update { it.copy(operationError = "Create or select a session before saving its seating layout.") }
            return
        }
        val hall = before.halls.firstOrNull { it.id == hallId }
        val seatIds = hall?.seats?.associate { it.label to it.id }.orEmpty()
        val elements = hall?.elements.orEmpty().filterNot { it.kind == "LAYOUT" } +
            app.vent.api.HallElementDto("LAYOUT", before.seatLayoutMode.name, 0.0, 0.0, 0.0, 0.0)
        val seats = before.venueRows.flatMapIndexed { rowIndex, row -> row.seats.mapIndexed { seatIndex, seat ->
            app.vent.api.SeatDto(seatIds[seat.label] ?: seat.label, seat.label, (seatIndex + 1).toDouble(), (rowIndex + 1).toDouble(), 0.0,
                if (seat.availability == SeatAvailability.BLOCKED) "BLOCKED" else seat.type.name,
                if (seat.availability == SeatAvailability.BLOCKED) "BLOCKED" else "FREE")
        } }
        mutableState.update { it.copy(layoutPublication = if (draft) LayoutPublication.DRAFT else LayoutPublication.PUBLISHED, message = "Layout saved locally. Syncing…") }
        persist()
        remoteOperation { service ->
            service.saveHallLayout(hallId, app.vent.api.SaveHallLayoutRequest(32.0, 28.0, seats, elements), draft)
            mutableState.update { it.copy(layoutPublication = if (draft) LayoutPublication.DRAFT else LayoutPublication.PUBLISHED,
                assignmentPreview = null, message = if (draft) "Draft saved to this event." else "Layout published to this event.") }
        }
    }

    private fun importAttendees(items: List<app.vent.api.ImportEventAttendee>) {
        if (mutableState.value.role != Role.ORGANIZER || items.isEmpty()) return
        mutableState.update { state ->
            state.copy(
                attendees = state.attendees + items.map { it.email.lowercase() },
                attendeeNames = state.attendeeNames + items.associate { it.email.lowercase() to it.name },
                message = "Attendees saved locally. Syncing…",
            )
        }
        persist()
        remoteOperation { service ->
            service.importEventAttendees(eventId, items)
            applyAttendeeSnapshot(service.eventAttendees(eventId))
            mutableState.update { it.copy(message = "${items.size} attendees imported.") }
        }
    }

    private fun beforeEventSettingsValid(state: VentUiState): Boolean =
        state.eventTitle.isNotBlank() && state.eventStartsAt.isNotBlank() && state.eventEndsAt.isNotBlank()

    private val writes = kotlinx.coroutines.channels.Channel<VentLocalState>(kotlinx.coroutines.channels.Channel.UNLIMITED)
    private var expectedWrite: VentLocalState? = null

    init {
        if (api != null && eventId.isNotBlank()) {
            viewModelScope.launch {
                runCatching {
                    val event = api.events().firstOrNull { it.id == eventId } ?: error("This event is no longer available.")
                    val quests = if (startAsStaff) emptyList() else api.quests(eventId)
                    event to quests
                }.onSuccess { (event, quests) ->
                    val halls = if (startAsStaff) emptyList() else api.eventHalls(eventId)
                    val eventDates = event.sessions.map { it.startsAt.substringBefore('T') }.distinct().sorted()
                    val eventDayCount = (
                        (kotlin.time.Instant.parse(event.endsAt) - kotlin.time.Instant.parse(event.startsAt)).inWholeDays + 1
                    ).toInt().coerceIn(1, MAX_EVENT_DAYS)
                    val sessions = event.sessions.associate { session ->
                        val day = (eventDates.indexOf(session.startsAt.substringBefore('T')) + 1).coerceAtLeast(1)
                        val venue = if (startAsStaff) "Check-in" else runCatching { api.hall(session.hallId).name }.getOrDefault("Venue unavailable")
                        SummitSession(session.id) to SessionDetails(
                            title = session.title,
                            time = "${session.startsAt.substringAfter('T').take(5)} – ${session.endsAt.substringAfter('T').take(5)} UTC",
                            room = venue,
                            speaker = session.speaker.ifBlank { "Speaker to be announced" },
                            day = day,
                            hallId = session.hallId,
                            phase = runCatching { SessionPhase.valueOf(session.phase) }.getOrDefault(SessionPhase.UPCOMING),
                        )
                    }
                    mutableState.update {
                        it.copy(
                            eventTitle = event.title,
                            eventStartsAt = event.startsAt,
                            eventEndsAt = event.endsAt,
                            eventPublished = event.published,
                            eventAccent = event.seedArgb.toULongOrNull(16)?.toInt(),
                            eventDays = eventDayCount,
                            eventQuests = quests,
                            sessionDetails = sessions,
                            halls = halls,
                            session = sessions.keys.firstOrNull() ?: SummitSession("NO_SESSION"),
                            liveEventData = true,
                            message = null,
                        )
                    }
                    if (!startAsStaff) sessions.keys.firstOrNull()?.let { selected ->
                        try { loadSeating(api, selected) } catch (cancelled: kotlinx.coroutines.CancellationException) { throw cancelled }
                        catch (_: Exception) { mutableState.update { it.copy(operationError = "Could not load seating. Open a session to retry.") } }
                    }
                }.onFailure { failure ->
                    if (failure is kotlinx.coroutines.CancellationException) throw failure
                        mutableState.update { it.copy(liveEventData = true, message = null) }
                }
            }
        }
        if ((startAsOrganizer || startAsStaff) && api != null && eventId.isNotBlank()) {
            viewModelScope.launch {
                runCatching { api.eventAttendees(eventId) }
                    .onSuccess(::applyAttendeeSnapshot)
                    .onFailure { failure ->
                        if (failure is kotlinx.coroutines.CancellationException) throw failure
                        mutableState.update { it.copy(message = "Attendees could not be loaded from the event.") }
                    }
            }
        }
        viewModelScope.launch {
            for (snapshot in writes) {
                runCatching { localStore.save(snapshot) }.onFailure {
                    if (expectedWrite == snapshot) expectedWrite = null
                    mutableState.update { state -> state.copy(message = "Changes could not be saved on this device.") }
                }
            }
        }
        viewModelScope.launch {
            runCatching { localStore.load() }
                .onSuccess { saved ->
                    val rows = saved.settings.rows
                    val seat =
                        if (eventId.isNotBlank()) {
                            ""
                        } else if (attendeeOnly) {
                            saved.settings.seatAssignments[saved.settings.session]?.get(accountEmail)
                                ?: saved.confirmedSeat
                        } else {
                            saved.confirmedSeat
                        }
                    val role = if (startAsStaff) Role.STAFF else if ((startAsOrganizer || saved.organizerMode) && !attendeeOnly) Role.ORGANIZER else Role.ATTENDEE
                    val remote = mutableState.value
                    mutableState.value =
                        VentUiState(
                            session = if (eventId.isBlank()) saved.settings.session else remote.sessionDetails.keys.firstOrNull() ?: SummitSession("NO_SESSION"),
                            seating = if (eventId.isBlank()) saved.settings.seating else emptyMap(),
                            screen = if (role == Role.STAFF) VentScreen.DOOR else if (role == Role.ORGANIZER) VentScreen.ORGANIZER else VentScreen.SCHEDULE,
                            role = role,
                            confirmedSeat = seat,
                            selectedSeat = seat,
                            isCheckedIn = if (eventId.isBlank()) saved.checkedIn else false,
                            isLoading = false,
                            venueRows = if (eventId.isBlank()) rows else emptyList(),
                            eventTitle = if (eventId.isBlank()) saved.settings.title else remote.eventTitle,
                            eventStartsAt = if (eventId.isBlank()) "" else remote.eventStartsAt,
                            eventEndsAt = if (eventId.isBlank()) "" else remote.eventEndsAt,
                            eventPublished = if (eventId.isBlank()) true else remote.eventPublished,
                            eventDays = if (eventId.isBlank()) saved.settings.eventDays else remote.eventDays,
                            eventAccent = if (eventId.isBlank()) saved.settings.eventAccent else remote.eventAccent,
                            eventQuests = if (eventId.isBlank()) emptyList() else remote.eventQuests,
                            liveEventData = eventId.isNotBlank(),
                            halls = remote.halls,
                            attendeeRecords = remote.attendeeRecords,
                            attendeeNames = remote.attendeeNames,
                            bookmarks = saved.settings.bookmarks,
                            preferences = saved.settings.preferences,
                            activeGate = saved.settings.gate,
                            customQuests = if (eventId.isBlank()) saved.settings.customQuests else emptyList(),
                            attendees = if (eventId.isBlank()) saved.settings.attendees else remote.attendees,
                            sessionDetails = if (eventId.isBlank()) saved.settings.sessionDetails else remote.sessionDetails,
                            sessionRatings = if (eventId.isBlank()) saved.settings.sessionRatings else emptyMap(),
                            reminders = if (eventId.isBlank()) saved.settings.reminders else emptyMap(),
                            checkIns = if (eventId.isBlank()) saved.settings.checkIns else emptyMap(),
                            questDefinitions = if (eventId.isBlank()) saved.settings.questDefinitions else emptyList(),
                            questResponses = if (eventId.isBlank()) saved.settings.questResponses else emptyMap(),
                            seatAssignments = if (eventId.isBlank()) saved.settings.seatAssignments else emptyMap(),
                            pollPaused = if (eventId.isBlank()) saved.settings.paused else false,
                            layoutPublication = saved.settings.publication,
                            seatLayoutMode = saved.settings.layout,
                            seatSelectionOpen = if (eventId.isBlank()) saved.settings.selectionOpen else false,
                            agendaDraft = saved.settings.agendaDraft,
                        )
                }.onFailure {
                    mutableState.update { state ->
                        state.copy(isLoading = false, message = "Event details could not be loaded from this device.")
                    }
                }
            localStore.changes().collect { saved ->
                if (expectedWrite != null && expectedWrite != saved) return@collect
                expectedWrite = null
                mutableState.update { current ->
                    val confirmed =
                        if (current.role == Role.ATTENDEE) {
                            saved.settings.seatAssignments[saved.settings.session]?.get(accountEmail) ?: saved.confirmedSeat
                        } else {
                            saved.confirmedSeat
                        }
                    current.copy(
                        session = if (eventId.isBlank()) saved.settings.session else current.session,
                        seating = if (eventId.isBlank()) saved.settings.seating else current.seating,
                        confirmedSeat = if (eventId.isBlank()) confirmed else current.confirmedSeat,
                        selectedSeat =
                            if (eventId.isBlank() && (current.session != saved.settings.session ||
                                current.selectedSeat == current.confirmedSeat
                            )) {
                                confirmed
                            } else {
                                current.selectedSeat
                            },
                        isCheckedIn = if (eventId.isBlank()) saved.checkedIn else current.isCheckedIn,
                        eventTitle = if (eventId.isBlank()) saved.settings.title else current.eventTitle,
                        eventDays = if (eventId.isBlank()) saved.settings.eventDays else current.eventDays,
                        eventAccent = if (eventId.isBlank()) saved.settings.eventAccent else current.eventAccent,
                        bookmarks = saved.settings.bookmarks,
                        preferences = saved.settings.preferences,
                        activeGate = saved.settings.gate,
                        customQuests = if (eventId.isBlank()) saved.settings.customQuests else emptyList(),
                        sessionDetails = if (eventId.isBlank()) saved.settings.sessionDetails else current.sessionDetails,
                        sessionRatings = if (eventId.isBlank()) saved.settings.sessionRatings else current.sessionRatings,
                        reminders = if (eventId.isBlank()) saved.settings.reminders else current.reminders,
                        checkIns = if (eventId.isBlank()) saved.settings.checkIns else current.checkIns,
                        questDefinitions = if (eventId.isBlank()) saved.settings.questDefinitions else current.questDefinitions,
                        questResponses = if (eventId.isBlank()) saved.settings.questResponses else current.questResponses,
                        seatAssignments = if (eventId.isBlank()) saved.settings.seatAssignments else current.seatAssignments,
                        pollPaused = if (eventId.isBlank()) saved.settings.paused else current.pollPaused,
                        venueRows = if (eventId.isBlank()) saved.settings.rows else current.venueRows,
                        seatLayoutMode = if (eventId.isBlank()) saved.settings.layout else current.seatLayoutMode,
                        layoutPublication = if (eventId.isBlank()) saved.settings.publication else current.layoutPublication,
                        seatSelectionOpen = if (eventId.isBlank()) saved.settings.selectionOpen else current.seatSelectionOpen,
                        agendaDraft = saved.settings.agendaDraft,
                    )
                }
            }
        }
    }

    override fun onIntent(intent: VentAction) {
        val before = mutableState.value
        if (before.role == Role.STAFF && intent !is VentAction.StaffCheckIn && intent !is VentAction.OpenSession &&
            intent !is VentAction.Navigate && intent != VentAction.ResetScan && intent != VentAction.ClearMessage) return
        when (intent) {
            is VentAction.SubmitCheckIn -> if (before.role == Role.ATTENDEE) remoteOperation { service ->
                val response = service.checkIn(before.session.name, app.vent.api.CheckInRequest(intent.token, "vent-client-checkin", kotlin.time.Clock.System.now().toString()))
                check(response.status == "checked_in")
                mutableState.update { it.copy(scanResult = response, isCheckedIn = true, confirmedSeat = response.seatLabel.orEmpty(),
                    screen = if (response.pointsAwarded == 0) VentScreen.DUPLICATE else VentScreen.CONFIRMED) }
            }
            is VentAction.ImportAttendees -> importAttendees(intent.items)
            is VentAction.InviteStaff -> if (before.role == Role.ORGANIZER && intent.email.contains("@")) {
                remoteOperation { service ->
                    val invitation = service.inviteStaff(eventId, intent.email.trim())
                    mutableState.update { it.copy(staffInvitation = invitation, message = "Staff invitation created. Copy the token before leaving this screen.") }
                }
            }
            VentAction.ResetScan -> mutableState.update { it.copy(scanResult = null, operationError = null) }
            is VentAction.StaffCheckIn -> if (before.role in setOf(Role.ORGANIZER, Role.STAFF)) remoteOperation { service ->
                mutableState.update { it.copy(scanResult = null) }
                val result = service.staffCheckIn(before.session.name, app.vent.api.StaffCheckInRequest(intent.token, intent.attendeeId))
                check(result.status == "checked_in")
                mutableState.update { it.copy(scanResult = result) }
            }
            VentAction.PreviewAssignments -> if (before.role == Role.ORGANIZER) remoteOperation { service ->
                val preview = service.previewAssignments(before.session.name, app.vent.api.AssignmentPreviewRequest(before.attendeeRecords.map { it.id }))
                mutableState.update { it.copy(assignmentPreview = preview) }
            }
            VentAction.CommitAssignments -> if (before.role == Role.ORGANIZER && before.assignmentPreview != null) remoteOperation { service ->
                service.commitAssignments(before.session.name, app.vent.api.AssignmentCommitRequest(before.assignmentPreview.previewId, before.assignmentPreview.baseVersion))
                mutableState.update { it.copy(assignmentPreview = null, message = "Seat assignments saved.") }
                loadSeating(service, before.session)
            }
            VentAction.GenerateWrapped -> if (before.role == Role.ORGANIZER) remoteOperation { service ->
                service.generateWrapped(eventId)
                mutableState.update { it.copy(message = "Event recaps generated.") }
            }
            is VentAction.PreviewEventAccent ->
                if (before.role == Role.ORGANIZER) {
                    mutableState.update { it.copy(previewAccent = intent.argb) }
                }
            is VentAction.SetQuestPhase ->
                if (before.role == Role.ORGANIZER && before.liveEventData) {
                    before.questDefinitions.firstOrNull { it.title == intent.title }?.id?.let { id ->
                        remoteOperation { service -> service.setPollStatus(id, if (intent.phase == QuestPhase.ENDED) "CLOSED" else "OPEN"); refreshPolls(service) }
                    }
                } else if (before.role == Role.ORGANIZER) {
                    mutableState.update {
                        it.copy(
                            questDefinitions =
                                it.questDefinitions.map { quest ->
                                    if (quest.title == intent.title) quest.copy(phase = intent.phase) else quest
                                },
                        )
                    }
                    persist()
                }
            is VentAction.SetSessionPhase ->
                if (before.role == Role.ORGANIZER && before.liveEventData) {
                    remoteOperation { service ->
                        service.setSessionPhase(intent.session.name, intent.phase.name)
                        mutableState.update { state ->
                            val sessions = if (intent.phase == SessionPhase.LIVE) state.sessionDetails.mapValues { (key, details) ->
                                if (key != intent.session && details.phase == SessionPhase.LIVE) details.copy(phase = SessionPhase.ENDED) else details
                            } else state.sessionDetails
                            state.copy(sessionDetails = sessions + (intent.session to checkNotNull(sessions[intent.session]).copy(phase = intent.phase)),
                            message = "Session ${intent.phase.name.lowercase()}.") }
                    }
                } else if (before.role == Role.ORGANIZER &&
                    intent.session in (SummitSession.entries + before.sessionDetails.keys)
                ) {
                    val details =
                        before.sessionDetails[intent.session] ?: SessionDetails(
                            intent.session.title,
                            intent.session.time,
                            intent.session.room,
                            intent.session.speaker,
                        )
                    val updated =
                        if (intent.phase == SessionPhase.LIVE) {
                            before.sessionDetails.mapValues { (_, entry) ->
                                if (entry.phase == SessionPhase.LIVE) entry.copy(phase = SessionPhase.ENDED) else entry
                            }
                        } else {
                            before.sessionDetails
                        }
                    mutableState.update { it.copy(sessionDetails = updated + (intent.session to details.copy(phase = intent.phase))) }
                    persist()
                }
            is VentAction.RateSession ->
                if (before.role == Role.ATTENDEE &&
                    intent.rating in 1..5 &&
                    before.sessionDetails[intent.session]?.phase == SessionPhase.ENDED
                ) {
                    mutableState.update {
                        it.copy(
                            sessionRatings = it.sessionRatings + (intent.session to intent.rating),
                            message = "Rating saved: ${intent.rating} of 5",
                        )
                    }
                    persist()
                }
            is VentAction.SetReminder ->
                if (before.role == Role.ATTENDEE &&
                    intent.session in (SummitSession.entries + before.sessionDetails.keys) &&
                    (
                        intent.timestamp == null ||
                            intent.timestamp >
                            kotlin.time.Clock.System
                                .now()
                                .toEpochMilliseconds()
                    )
                ) {
                    if (intent.timestamp != null && intent.session !in before.reminders && before.reminders.size >= 64) {
                        mutableState.update { it.copy(message = "Remove a reminder before adding another (64 maximum).") }
                    } else {
                        mutableState.update {
                            it.copy(
                                reminders =
                                    if (intent.timestamp == null) {
                                        it.reminders - intent.session
                                    } else {
                                        it.reminders + (intent.session to intent.timestamp)
                                    },
                                preferences = if (intent.timestamp == null) it.preferences else it.preferences + "Session reminders",
                                message = if (intent.timestamp == null) "Reminder removed" else "Reminder saved",
                            )
                        }
                        persist()
                    }
                }
            is VentAction.CreateSession ->
                if (before.role == Role.ORGANIZER && intent.details.isValid(before.eventDays)) {
                    if (api != null && eventId.isNotBlank() && before.liveEventData) {
                        createRemoteSession(intent.details)
                    } else {
                        val index =
                            before.sessionDetails.keys
                                .mapNotNull { it.name.removePrefix("LOCAL_").toIntOrNull() }
                                .maxOrNull() ?: 0
                        if (index < 1000) {
                            val session = SummitSession("LOCAL_${index + 1}")
                            mutableState.update {
                                it.copy(
                                    sessionDetails =
                                        it.sessionDetails + (session to intent.details.copy(phase = SessionPhase.UPCOMING)),
                                    screen = VentScreen.SCHEDULE,
                                )
                            }
                            persist()
                        }
                    }
                }
            is VentAction.SaveAgendaDraft -> {
                mutableState.update { it.copy(agendaDraft = intent.draft, message = "Agenda saved locally. Review it before syncing.") }
                persist()
            }
            VentAction.ClearAgendaDraft -> {
                mutableState.update { it.copy(agendaDraft = null, message = null) }
                persist()
            }
            VentAction.SyncAgendaDraft -> syncAgendaDraft()
            VentAction.AutoAssignSeats ->
                if (before.role == Role.ORGANIZER) {
                    val openSeats = before.venueRows.selectableSeatLabels()
                    val existing =
                        before.seatAssignments[before.session]
                            .orEmpty()
                            .filter { (email, seat) -> email in before.attendees && seat in openSeats }
                    val remaining = before.attendees.sorted().filterNot(existing::containsKey)
                    val available = openSeats.filter { it != before.confirmedSeat && it !in existing.values }
                    val added = remaining.zip(available).toMap()
                    mutableState.update {
                        it.copy(
                            seatAssignments = it.seatAssignments + (it.session to (existing + added)),
                            message = "${added.size} assigned · ${remaining.size - added.size} still need seats",
                        )
                    }
                    persist()
                }
            is VentAction.SaveSessionDetails ->
                if (before.role == Role.ORGANIZER) {
                    val details = intent.details
                    if (details.isValid(before.eventDays) &&
                        (intent.session in SummitSession.entries || intent.session in before.sessionDetails)
                    ) {
                        val phase = before.sessionDetails[intent.session]?.phase ?: SessionPhase.UPCOMING
                        mutableState.update {
                            it.copy(
                                sessionDetails = it.sessionDetails + (intent.session to details.copy(phase = phase)),
                            )
                        }
                        persist()
                    }
                }
            is VentAction.PublishQuest ->
                if (before.role == Role.ORGANIZER && before.liveEventData) {
                    if (intent.quest.kind == "Poll") remoteOperation { service ->
                        service.createPoll(before.session.name, app.vent.api.CreatePollRequest(intent.quest.prompt, intent.quest.options))
                        refreshPolls(service)
                    }
                } else if (before.role == Role.ORGANIZER) {
                    val quest = intent.quest
                    if (quest.title.isNotBlank() &&
                        quest.title.length <= 100 &&
                        quest.prompt.isNotBlank() &&
                        quest.prompt.length <= 300 &&
                        quest.points in 1..1000 &&
                        quest.kind in setOf("Action", "Poll", "Quiz") &&
                        (quest.kind == "Action" || quest.options.size in 2..8) &&
                        (quest.kind != "Quiz" || quest.correctAnswer?.let { it in quest.options } == true) &&
                        before.questDefinitions.none { it.title.equals(quest.title, true) }
                    ) {
                        mutableState.update { it.copy(questDefinitions = it.questDefinitions + quest) }
                        persist()
                    }
                }
            is VentAction.CompleteQuest ->
                if (before.role == Role.ATTENDEE && before.liveEventData) {
                    val quest = before.questDefinitions.firstOrNull { it.title == intent.title }
                    if (quest?.id != null) remoteOperation { service ->
                        service.answerPoll(quest.id, quest.options.indexOf(intent.answer))
                        mutableState.update { it.copy(questResponses = it.questResponses + (accountEmail to (it.questResponses[accountEmail].orEmpty() + (quest.title to intent.answer))), message = "Answer recorded.") }
                        refreshPolls(service)
                    }
                } else if (before.role == Role.ATTENDEE && accountEmail.isNotBlank()) {
                    val quest = before.questDefinitions.firstOrNull { it.title == intent.title }
                    val responses = before.questResponses[accountEmail].orEmpty()
                    if (quest != null &&
                        quest.phase == QuestPhase.LIVE &&
                        quest.title !in responses &&
                        (quest.kind != "Poll" || !before.pollPaused)
                    ) {
                        val accepted =
                            when (quest.kind) {
                                "Action" -> intent.answer == "Completed"
                                "Poll" -> intent.answer in quest.options
                                "Quiz" -> intent.answer == quest.correctAnswer
                                else -> false
                            }
                        if (accepted) {
                            mutableState.update {
                                it.copy(
                                    questResponses =
                                        it.questResponses + (accountEmail to (responses + (quest.title to intent.answer))),
                                    message = "Earned ${quest.points} points",
                                )
                            }
                            persist()
                        } else {
                            mutableState.update { it.copy(message = "Try another answer.") }
                        }
                    }
                }
            is VentAction.AddAttendees ->
                if (before.role == Role.ORGANIZER && api != null && eventId.isNotBlank()) {
                    val imported = attendeeImportItems(intent.text)
                    if (imported.isEmpty()) {
                        mutableState.update { it.copy(message = "Add at least one valid attendee email.") }
                    } else {
                        mutableState.update { it.copy(message = "Saving attendees to this event…") }
                        viewModelScope.launch {
                            runCatching {
                                imported.chunked(500).forEach { batch -> api.importEventAttendees(eventId, batch) }
                                api.eventAttendees(eventId)
                            }.onSuccess { attendees ->
                                applyAttendeeSnapshot(attendees)
                                mutableState.update { it.copy(message = "${imported.size} attendee${if (imported.size == 1) "" else "s"} saved to this event.") }
                            }.onFailure { failure ->
                                if (failure is kotlinx.coroutines.CancellationException) throw failure
                                mutableState.update { it.copy(message = "Attendees could not be saved. Check the connection and try again.") }
                            }
                        }
                    }
                }
            is VentAction.CreateQuest -> {
                val title = intent.title.trim().take(100)
                if (before.role == Role.ORGANIZER && title.isNotEmpty() && before.customQuests.none { it.equals(title, true) }) {
                    mutableState.update { it.copy(customQuests = it.customQuests + title) }
                    persist()
                }
            }
            is VentAction.OpenSession -> {
                if (before.role == Role.STAFF) {
                    if (intent.session in before.sessionDetails) mutableState.update { it.copy(session = intent.session, screen = VentScreen.DOOR, scanResult = null, operationError = null) }
                    return
                }
                val sessions = before.seating + (before.session to before.sessionSeating())
                val stored = sessions[intent.session] ?: SessionSeating(rows = if (eventId.isBlank()) initialVenueRows() else emptyList())
                val assignedSeat = if (before.role == Role.ATTENDEE) before.seatAssignments[intent.session]?.get(accountEmail) else null
                val selected = if (assignedSeat == null) stored else stored.copy(seat = assignedSeat)
                mutableState.update {
                    it.copy(
                        session = intent.session,
                        seating = sessions,
                        selectedSeat = selected.seat,
                        confirmedSeat = selected.seat,
                        isCheckedIn = selected.checkedIn,
                        venueRows = selected.rows,
                        seatLayoutMode = selected.layout,
                        seatSelectionOpen = selected.open,
                        layoutPublication = selected.publication,
                        editingRowLabel = selected.rows.firstOrNull()?.label.orEmpty(),
                        screen = VentScreen.EVENT,
                        message = null,
                    )
                }
                persist()
                if (before.liveEventData && api != null) viewModelScope.launch {
                    try { loadSeating(api, intent.session) } catch (cancelled: kotlinx.coroutines.CancellationException) { throw cancelled }
                    catch (_: Exception) { mutableState.update { it.copy(operationError = "Could not load seating. Reopen this session to retry.") } }
                }
            }
            is VentAction.Bookmark -> {
                mutableState.update { it.copy(bookmarks = it.bookmarks.toggled(intent.title)) }
                persist()
            }
            is VentAction.TogglePreference -> {
                mutableState.update { it.copy(preferences = it.preferences.toggled(intent.name)) }
                persist()
            }
            is VentAction.SelectGate ->
                if (before.role == Role.ORGANIZER) {
                    mutableState.update { it.copy(activeGate = intent.gate) }
                    persist()
                }
            is VentAction.RenameEvent ->
                if (mutableState.value.role == Role.ORGANIZER && intent.title.isNotBlank()) {
                    saveEventSettings(before.copy(eventTitle = intent.title.trim()))
                }
            is VentAction.SetEventDays ->
                if (before.role == Role.ORGANIZER && intent.count in 1..MAX_EVENT_DAYS) {
                    if (before.sessionDetails.values.any { it.day > intent.count }) {
                        mutableState.update { it.copy(message = "Move sessions from the removed days first.") }
                    } else {
                        mutableState.update { it.copy(eventDays = intent.count, message = null) }
                        persist()
                    }
                }
            is VentAction.SetEventAccent ->
                if (before.role == Role.ORGANIZER) {
                    saveEventSettings(before.copy(eventAccent = intent.argb, previewAccent = null))
                }
            VentAction.ToggleEventPublication ->
                if (before.role == Role.ORGANIZER) saveEventSettings(before.copy(eventPublished = !before.eventPublished))
            is VentAction.CreateEventQuest ->
                saveQuest(intent.type, intent.target, intent.points, null)
            is VentAction.UpdateEventQuest ->
                saveQuest(intent.type, intent.target, intent.points, intent.id)
            VentAction.TogglePoll ->
                if (before.role == Role.ORGANIZER && before.liveEventData) {
                    before.questDefinitions.lastOrNull { it.kind == "Poll" && it.phase == QuestPhase.LIVE && it.sessionId == before.session.name }?.id?.let { id ->
                        remoteOperation { service -> service.setPollStatus(id, if (before.pollPaused) "OPEN" else "PAUSED"); refreshPolls(service) }
                    }
                } else if (mutableState.value.role == Role.ORGANIZER) {
                    mutableState.update { it.copy(pollPaused = !it.pollPaused) }
                    persist()
                }
            is VentAction.Navigate -> navigate(intent.destination)
            is VentAction.SwitchRole -> switchRole(intent.role)
            is VentAction.SelectSeat -> selectSeat(intent.label)
            VentAction.LocateConfirmedSeat ->
                mutableState.update {
                    it.copy(selectedSeat = it.confirmedSeat, message = "Showing seat ${it.confirmedSeat}")
                }
            VentAction.ConfirmSeat -> confirmSeat()
            VentAction.CheckIn -> checkIn()
            VentAction.ClearMessage -> mutableState.update { it.copy(message = null) }
            is VentAction.SetSeatLayout -> setSeatLayout(intent.mode)
            VentAction.AddSeatRow -> addSeatRow()
            is VentAction.SetSeatEditMode -> setSeatEditMode(intent.mode)
            is VentAction.SetSeatEditAvailability -> setSeatEditAvailability(intent.availability)
            is VentAction.SetSeatEditType -> setSeatEditType(intent.type)
            is VentAction.ApplySeatEdit -> applySeatEdit(intent.label)
            is VentAction.SelectEditingRow -> selectEditingRow(intent.label)
            VentAction.AddSeatToRow -> resizeEditingRow(1)
            VentAction.RemoveSeatFromRow -> resizeEditingRow(-1)
            VentAction.ToggleEditingRowTier -> toggleEditingRowTier()
            is VentAction.MoveEditingRow -> moveEditingRow(intent.offset)
            VentAction.RemoveEditingRow -> removeEditingRow()
            is VentAction.SetSeatSelectionOpen -> setSeatSelectionOpen(intent.open)
            VentAction.SaveLayoutDraft -> if (before.liveEventData) saveRemoteLayout(true) else setLayoutPublication(LayoutPublication.DRAFT)
            VentAction.PublishLayout -> if (before.liveEventData) saveRemoteLayout(false) else setLayoutPublication(LayoutPublication.PUBLISHED)
        }
        val after = mutableState.value
        if (intent !is VentAction.OpenSession &&
            (
                before.venueRows != after.venueRows ||
                    before.seatLayoutMode != after.seatLayoutMode ||
                    before.layoutPublication != after.layoutPublication ||
                    before.seatSelectionOpen != after.seatSelectionOpen
            )
        ) {
            if (before.venueRows != after.venueRows || before.seatLayoutMode != after.seatLayoutMode) {
                mutableState.update { it.copy(assignmentPreview = null) }
            }
            persist()
        }
    }

    fun onAction(action: VentAction) = onIntent(action)

    private fun navigate(destination: VentScreen) {
        mutableState.update { state ->
            val allowed =
                when (state.role) {
                    Role.ATTENDEE ->
                        destination !in staffScreens &&
                            destination !in setOf(VentScreen.ORGANIZER, VentScreen.PEOPLE, VentScreen.PROJECTOR)
                    Role.ORGANIZER -> destination != VentScreen.SCANNER
                    Role.STAFF -> destination == VentScreen.DOOR
                }
            if (allowed) state.copy(screen = destination) else state
        }
        if (destination == VentScreen.SEAT && mutableState.value.role == Role.ORGANIZER && mutableState.value.liveEventData) {
            val selected = mutableState.value.session
            remoteOperation { loadSeating(it, selected) }
        }
    }

    private fun switchRole(role: Role) {
        if (startAsStaff) return
        if (attendeeOnly && role != Role.ATTENDEE) return
        mutableState.update {
            it.copy(
                role = role,
                screen = if (role == Role.ORGANIZER) VentScreen.ORGANIZER else VentScreen.SCHEDULE,
                message = if (role == Role.ORGANIZER) "Organizer workspace active" else "Attendee experience active",
            )
        }
        persist()
    }

    private fun selectSeat(label: String) {
        mutableState.update { state ->
            if (
                state.role == Role.ATTENDEE &&
                state.seatSelectionOpen &&
                state.seatAssignments[state.session].orEmpty().none { (email, seat) -> email != accountEmail && seat == label } &&
                label in state.venueRows.selectableSeatLabels()
            ) {
                state.copy(selectedSeat = label, message = null)
            } else {
                state
            }
        }
    }

    private fun confirmSeat() {
        val state = mutableState.value
        if (
            state.role != Role.ATTENDEE ||
            !state.seatSelectionOpen ||
            state.selectedSeat !in state.venueRows.selectableSeatLabels() ||
            state.seatAssignments[state.session].orEmpty().any { (email, seat) -> email != accountEmail && seat == state.selectedSeat } ||
            state.selectedSeat == state.confirmedSeat
        ) {
            return
        }
        mutableState.update {
            val assignments =
                if (accountEmail.isBlank()) {
                    it.seatAssignments
                } else {
                    it.seatAssignments +
                        (it.session to (it.seatAssignments[it.session].orEmpty() + (accountEmail to it.selectedSeat)))
                }
            it.copy(confirmedSeat = it.selectedSeat, seatAssignments = assignments, message = "Seat changed to ${it.selectedSeat}")
        }
        persist()
    }

    private fun checkIn() {
        val state = mutableState.value
        if (state.role != Role.ATTENDEE || state.isCheckedIn || state.liveEventData) return
        mutableState.update {
            it.copy(
                isCheckedIn = true,
                checkIns =
                    if (accountEmail.isBlank()) {
                        it.checkIns
                    } else {
                        it.checkIns +
                            (it.session to (it.checkIns[it.session].orEmpty() + accountEmail))
                    },
                message = "Checked in for ${it.session.title}",
            )
        }
        persist()
    }

    private fun persist() {
        val state = mutableState.value
        val localState =
            VentLocalState(
                state.confirmedSeat,
                state.isCheckedIn,
                state.role == Role.ORGANIZER,
                app.vent.data.SummitSettings(
                    state.eventTitle,
                    state.pollPaused,
                    state.venueRows,
                    state.seatLayoutMode,
                    state.layoutPublication,
                    state.seatSelectionOpen,
                    state.bookmarks,
                    state.preferences,
                    state.activeGate,
                    state.session,
                    state.seating + (state.session to state.sessionSeating()),
                    state.customQuests,
                    state.attendees,
                    state.sessionDetails,
                    state.questDefinitions,
                    state.questResponses,
                    state.seatAssignments,
                    eventDays = state.eventDays,
                    eventAccent = state.eventAccent,
                    sessionRatings = state.sessionRatings,
                    reminders = state.reminders,
                    checkIns = state.checkIns,
                    agendaDraft = state.agendaDraft,
                ),
            )
        expectedWrite = localState
        writes.trySend(localState)
    }

    private fun applyAttendeeSnapshot(attendees: List<EventAttendeeDto>) {
        mutableState.update {
            it.copy(
                attendees = attendees.mapTo(linkedSetOf()) { attendee -> attendee.email.lowercase() },
                attendeeNames = attendees.associate { attendee -> attendee.email.lowercase() to attendee.name },
                attendeeRecords = attendees,
                message = null,
            )
        }
    }

    private fun setSeatLayout(mode: SeatLayoutMode) {
        mutableState.update { state ->
            if (state.role == Role.ORGANIZER) {
                state.copy(
                    seatLayoutMode = mode,
                    layoutPublication = LayoutPublication.DRAFT,
                    message = "${mode.name.lowercase().replaceFirstChar { it.uppercase() }} layout active",
                )
            } else {
                state
            }
        }
    }

    private fun addSeatRow() {
        mutableState.update { state ->
            if (state.role != Role.ORGANIZER || state.venueRows.size >= MAX_VENUE_ROWS) return@update state
            val rowLabel =
                ('A'..'Z')
                    .firstOrNull { candidate -> state.venueRows.none { it.label == candidate.toString() } }
                    ?.toString()
                    ?: return@update state
            val seats =
                (1..10).map {
                    VenueSeat("$rowLabel$it", SeatTier.STANDARD, SeatAvailability.AVAILABLE, SeatType.STANDARD)
                }
            state.copy(
                venueRows = state.venueRows + VenueRow(rowLabel, seats),
                editingRowLabel = rowLabel,
                layoutPublication = LayoutPublication.DRAFT,
                message = "Row $rowLabel added",
            )
        }
    }

    private fun setSeatEditMode(mode: SeatEditMode) {
        mutableState.update { state ->
            if (state.role == Role.ORGANIZER) state.copy(seatEditMode = mode, message = null) else state
        }
    }

    private fun setSeatEditAvailability(availability: SeatAvailability) {
        mutableState.update { state ->
            if (state.role == Role.ORGANIZER) state.copy(seatEditAvailability = availability, message = null) else state
        }
    }

    private fun setSeatEditType(type: SeatType) {
        mutableState.update { state ->
            if (state.role == Role.ORGANIZER) state.copy(seatEditType = type, message = null) else state
        }
    }

    private fun applySeatEdit(label: String) {
        mutableState.update { state ->
            if (state.role != Role.ORGANIZER || state.venueRows.none { row -> row.seats.any { it.label == label } }) {
                return@update state
            }
            if (state.seatEditMode == SeatEditMode.AVAILABILITY &&
                state.seatEditAvailability != SeatAvailability.AVAILABLE &&
                label in state.seatAssignments[state.session].orEmpty().values
            ) {
                return@update state.copy(message = "This seat has an attendee assignment.")
            }
            val rows =
                state.venueRows.map { row ->
                    row.copy(
                        seats =
                            row.seats.map { seat ->
                                if (seat.label != label) {
                                    seat
                                } else {
                                    when (state.seatEditMode) {
                                        SeatEditMode.TYPE -> seat.copy(type = state.seatEditType)
                                        SeatEditMode.AVAILABILITY -> seat.copy(availability = state.seatEditAvailability)
                                    }
                                }
                            },
                    )
                }
            state.copy(venueRows = rows, layoutPublication = LayoutPublication.DRAFT, message = "Seat $label updated")
        }
    }

    private fun selectEditingRow(label: String) {
        mutableState.update { state ->
            if (state.role == Role.ORGANIZER && state.venueRows.any { it.label == label }) {
                state.copy(editingRowLabel = label, message = null)
            } else {
                state
            }
        }
    }

    private fun resizeEditingRow(delta: Int) {
        mutableState.update { state ->
            if (state.role != Role.ORGANIZER || delta !in setOf(-1, 1)) return@update state
            val target = state.venueRows.firstOrNull { it.label == state.editingRowLabel } ?: return@update state
            val newSize = target.seats.size + delta
            if (newSize !in MIN_SEATS_PER_ROW..MAX_SEATS_PER_ROW) return@update state
            if (delta < 0) {
                val label = target.seats.last().label
                if (label == state.confirmedSeat || label in state.seatAssignments[state.session].orEmpty().values) return@update state
            }
            val resized =
                if (delta > 0) {
                    target.seats +
                        VenueSeat(
                            label = "${target.label}$newSize",
                            tier = (target.seats.firstOrNull()?.tier ?: SeatTier.STANDARD),
                            availability = SeatAvailability.AVAILABLE,
                            type = target.seats.firstOrNull()?.type ?: SeatType.STANDARD,
                        )
                } else {
                    target.seats.dropLast(1)
                }
            state.copy(
                venueRows = state.venueRows.map { if (it.label == target.label) it.copy(seats = resized) else it },
                layoutPublication = LayoutPublication.DRAFT,
                message = "Row ${target.label} now has $newSize seats",
            )
        }
    }

    private fun toggleEditingRowTier() {
        mutableState.update { state ->
            if (state.role != Role.ORGANIZER) return@update state
            val target = state.venueRows.firstOrNull { it.label == state.editingRowLabel } ?: return@update state
            val tier = if ((target.seats.firstOrNull()?.tier ?: SeatTier.STANDARD) == SeatTier.VIP) SeatTier.STANDARD else SeatTier.VIP
            state.copy(
                venueRows =
                    state.venueRows.map { row ->
                        if (row.label == target.label) row.copy(seats = row.seats.map { it.copy(tier = tier) }) else row
                    },
                layoutPublication = LayoutPublication.DRAFT,
                message = "Row ${target.label} changed to ${tier.name.lowercase()}",
            )
        }
    }

    private fun moveEditingRow(offset: Int) {
        mutableState.update { state ->
            if (state.role != Role.ORGANIZER || offset !in setOf(-1, 1)) return@update state
            val from = state.venueRows.indexOfFirst { it.label == state.editingRowLabel }
            val to = from + offset
            if (from < 0 || to !in state.venueRows.indices) return@update state
            val reordered =
                state.venueRows.toMutableList().apply {
                    val row = removeAt(from)
                    add(to, row)
                }
            state.copy(venueRows = reordered, layoutPublication = LayoutPublication.DRAFT, message = "Row ${state.editingRowLabel} moved")
        }
    }

    private fun removeEditingRow() {
        mutableState.update { state ->
            if (state.role != Role.ORGANIZER || state.venueRows.size <= 1) return@update state
            val target = state.venueRows.firstOrNull { it.label == state.editingRowLabel } ?: return@update state
            val assigned = state.seatAssignments[state.session].orEmpty().values
            if (target.seats.any { it.label == state.confirmedSeat || it.label in assigned }) return@update state
            val rows = state.venueRows.filterNot { it.label == target.label }
            state.copy(
                venueRows = rows,
                editingRowLabel = rows.first().label,
                layoutPublication = LayoutPublication.DRAFT,
                message = "Row ${target.label} removed",
            )
        }
    }

    private fun setSeatSelectionOpen(open: Boolean) {
        mutableState.update { state ->
            if (state.role == Role.ORGANIZER) {
                state.copy(
                    seatSelectionOpen = open,
                    layoutPublication = LayoutPublication.DRAFT,
                    message = if (open) "Attendee seat selection opened" else "Attendee seat selection closed",
                )
            } else {
                state
            }
        }
    }

    private fun setLayoutPublication(publication: LayoutPublication) {
        mutableState.update { state ->
            if (state.role != Role.ORGANIZER) return@update state
            state.copy(
                layoutPublication = publication,
                message = if (publication == LayoutPublication.PUBLISHED) "Seat layout published" else "Seat layout saved as draft",
            )
        }
    }
}
