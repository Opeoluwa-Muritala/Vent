package app.vent

import app.vent.api.*
import app.vent.data.VentApi
import app.vent.data.VentLocalState
import app.vent.data.VentLocalStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.*

@OptIn(ExperimentalCoroutinesApi::class)
class RoleAndPollRefreshTest {
    private val dispatcher = StandardTestDispatcher()

    @BeforeTest fun setUp() { Dispatchers.setMain(dispatcher) }
    @AfterTest fun tearDown() { Dispatchers.resetMain() }

    @Test fun staffCannotLeaveCheckInOrPerformOrganizerActions() = runTest {
        val model = VentViewModel(MemoryStore(), startAsStaff = true)
        dispatcher.scheduler.advanceUntilIdle()
        val original = model.uiState.value
        listOf(VentScreen.SETUP, VentScreen.SEAT, VentScreen.QUESTS, VentScreen.PROFILE, VentScreen.SCHEDULE).forEach {
            model.onAction(VentAction.Navigate(it))
        }
        model.onAction(VentAction.SwitchRole(Role.ORGANIZER))
        model.onAction(VentAction.AddSeatRow)
        model.onAction(VentAction.PublishLayout)
        model.onAction(VentAction.ToggleEventPublication)
        assertEquals(Role.STAFF, model.uiState.value.role)
        assertEquals(VentScreen.DOOR, model.uiState.value.screen)
        assertEquals(original.venueRows, model.uiState.value.venueRows)
        assertEquals(original.eventPublished, model.uiState.value.eventPublished)
    }

    @Test fun refreshingVisiblePollsFetchesNewServerCountsAndStaffDoesNotPoll() = runTest {
        val service = PollApi()
        val model = VentViewModel(MemoryStore(), api = service, eventId = "event", initialEvent = service.event)
        dispatcher.scheduler.advanceUntilIdle()
        model.refreshLiveData()
        val initial = service.resultRequests
        service.count = 3
        model.refreshVisiblePollResults()
        assertEquals(initial + 1, service.resultRequests)
        assertEquals(3, model.uiState.value.pollResults["poll"]?.total)
        service.count = 4
        model.refreshVisiblePollResults()
        assertEquals(initial + 2, service.resultRequests)
        assertEquals(4, model.uiState.value.pollResults["poll"]?.total)
        val staff = VentViewModel(MemoryStore(), api = service, eventId = "event", initialEvent = service.event, startAsStaff = true)
        dispatcher.scheduler.advanceUntilIdle()
        val before = service.resultRequests
        staff.refreshVisiblePollResults()
        assertEquals(before, service.resultRequests)
    }
}

private class MemoryStore : VentLocalStore {
    private var state = VentLocalState()
    override suspend fun load() = state
    override suspend fun save(state: VentLocalState) { this.state = state }
}

private class PollApi : VentApi {
    var count = 0
    var resultRequests = 0
    val event = EventDto("event", "Conference", "2026-12-06T09:00:00Z", "2026-12-06T17:00:00Z", "FF006B65", listOf(
        SessionDto("session", "event", "hall", "Talk", "2026-12-06T10:00:00Z", "2026-12-06T11:00:00Z", "2026-12-06T09:45:00Z", "2026-12-06T10:15:00Z")
    ))
    override suspend fun events() = listOf(event)
    override suspend fun eventHalls(eventId: String) = listOf(hall("hall"))
    override suspend fun hall(id: String) = HallDto(id, "Hall", 10.0, 10.0, emptyList(), emptyList())
    override suspend fun quests(eventId: String) = emptyList<QuestDto>()
    override suspend fun eventAttendees(eventId: String) = emptyList<EventAttendeeDto>()
    override suspend fun sessionPolls(sessionId: String) = listOf(PollDto("poll", sessionId, "Choose", listOf("A", "B"), "OPEN"))
    override suspend fun pollResults(pollId: String): PollResultsDto {
        resultRequests++
        return PollResultsDto(pollId, listOf(count, 0), count)
    }
    override suspend fun wrapped(eventId: String) = WrappedCardDto(0, 0, 0, emptyList(), 0)
    override suspend fun seats(sessionId: String, since: Long?) = SeatSnapshotDto(0, true, emptyList())
    override suspend fun checkIn(sessionId: String, request: CheckInRequest) = error("Unused")
    override suspend fun requestOtp(email: String) = error("Unused")
    override suspend fun verifyOtp(email: String, code: String) = error("Unused")
    override fun clearSession() = Unit
}
