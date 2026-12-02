package app.vent

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodes
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.vent.api.*
import app.vent.data.VentApi
import app.vent.data.VentLocalState
import app.vent.data.VentLocalStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.Assert.assertEquals

@RunWith(AndroidJUnit4::class)
class VentUserJourneyTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun attendeeCanRequestCodeVerifyBrowseTabsAndScroll() {
        val api = JourneyApi()
        compose.setContent { VentApp(apiOverride = api, localStoreOverride = JourneyStore()) }

        compose.onNodeWithText("Your seat is waiting.").assertIsDisplayed()
        compose.onAllNodes(hasSetTextAction())[0].performTextInput("attendee@example.com")
        compose.onNodeWithText("Send code").performClick()
        compose.onNodeWithText("Check your email").assertIsDisplayed()
        compose.onAllNodes(hasSetTextAction())[0].performTextInput("123456")
        compose.onNodeWithText("Verify and continue").performClick()

        compose.onNodeWithContentDescription("Schedule").assertIsDisplayed()
        compose.onRoot().performTouchInput { swipeUp() }
        compose.onNodeWithContentDescription("Quests").performClick()
        compose.onNodeWithText("Your points").assertIsDisplayed()
        compose.onRoot().performTouchInput { swipeUp() }
        compose.onNodeWithText("Leaderboard").assertIsDisplayed()
        compose.onNodeWithContentDescription("Profile").performClick()
        compose.onNodeWithText("Your pass").assertIsDisplayed()
        compose.onNodeWithText("Directions to my seat").performClick()
        compose.onNodeWithText("Seat B4").assertIsDisplayed()
        compose.onNodeWithText("Back to pass").performClick()
        compose.onNodeWithText("Your pass").assertIsDisplayed()

        assertEquals("attendee@example.com", api.requestedEmail)
        assertEquals("123456", api.verifiedCode)
    }
}

private class JourneyApi : VentApi {
    private val event =
        EventDto(
            id = "ui-test-event",
            title = "UI Test Summit",
            startsAt = "2026-12-01T09:00:00Z",
            endsAt = "2026-12-01T17:00:00Z",
            seedArgb = "#FFBB86FC",
            role = "ATTENDEE",
        )
    var requestedEmail: String? = null
    var verifiedCode: String? = null

    override suspend fun requestOtp(email: String): OtpRequestResponse {
        requestedEmail = email
        return OtpRequestResponse()
    }

    override suspend fun verifyOtp(email: String, code: String): AuthResponse {
        verifiedCode = code
        return AuthResponse("fake-access", "fake-refresh", 3600)
    }

    override suspend fun currentUser() = UserIdentityDto("ui-test-user", "attendee@example.com", "ATTENDEE")

    override suspend fun events() = listOf(event)

    override suspend fun eventMembership(eventId: String) = EventMembershipDto(eventId, "ATTENDEE")

    override suspend fun hall(id: String): HallDto = error("Not part of the attendee login journey")

    override suspend fun seats(sessionId: String, since: Long?): SeatSnapshotDto = SeatSnapshotDto(0, true, emptyList())

    override suspend fun checkIn(sessionId: String, request: CheckInRequest) = CheckInResponse("OK", null, 0)

    override suspend fun quests(eventId: String): List<QuestDto> = emptyList()

    override suspend fun wrapped(eventId: String): WrappedCardDto = WrappedCardDto(0, 0, 0, emptyList(), 0)

    override fun clearSession() = Unit
}

private class JourneyStore : VentLocalStore {
    private val state = MutableStateFlow(VentLocalState())

    override fun changes(): Flow<VentLocalState> = state

    override suspend fun load(): VentLocalState = state.value

    override suspend fun save(state: VentLocalState) {
        this.state.value = state
    }
}
