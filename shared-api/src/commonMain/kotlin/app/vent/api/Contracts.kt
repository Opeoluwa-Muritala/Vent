package app.vent.api

import kotlinx.serialization.Serializable

@Serializable data class ApiError(
    val code: String,
    val message: String,
    val requestId: String? = null,
)

@Serializable data class HealthResponse(
    val status: String,
)

@Serializable data class AttendeePassDto(
    val token: String,
    val expiresAt: String,
    val attendeeName: String,
    val eventTitle: String,
)

@Serializable data class VerifyPassRequest(
    val token: String,
)

@Serializable data class VerifiedPassDto(
    val attendeeName: String,
    val eventTitle: String,
)

@Serializable data class OtpRequest(
    val email: String,
    val intent: String = "ATTENDEE",
)

@Serializable data class OtpVerifyRequest(
    val email: String,
    val code: String,
)

@Serializable data class OtpRequestResponse(
    val expiresInSeconds: Long = 600,
    val resendAfterSeconds: Long = 30,
)

@Serializable data class RefreshRequest(
    val refreshToken: String,
)

@Serializable data class AuthResponse(
    val accessToken: String,
    val refreshToken: String,
    val expiresInSeconds: Long,
)

@Serializable data class UserIdentityDto(
    val id: String,
    val email: String,
    val role: String,
    val canCreateEvent: Boolean = false,
)

@Serializable data class UserDto(
    val id: String,
    val name: String,
    val email: String,
    val roles: List<EventRoleDto>,
)

@Serializable data class EventRoleDto(
    val eventId: String,
    val role: String,
)

@Serializable data class EventDto(
    val id: String,
    val title: String,
    val startsAt: String,
    val endsAt: String,
    val seedArgb: String,
    val sessions: List<SessionDto> = emptyList(),
    val role: String? = null,
    val published: Boolean = true,
)

@Serializable data class UserPreferencesDto(
    val bookmarks: Set<String> = emptySet(),
    val preferences: Set<String> = emptySet(),
    val reminders: Map<String, Long> = emptyMap(),
    val ratings: Map<String, Int> = emptyMap(),
)

@Serializable data class CreateEventRequest(
    val title: String,
    val startsAt: String,
    val endsAt: String,
    val seedArgb: String,
    val coverImageUrl: String? = null,
    val requestId: String? = null,
)

@Serializable data class UpdateEventRequest(
    val title: String,
    val startsAt: String,
    val endsAt: String,
    val seedArgb: String,
    val published: Boolean,
)

@Serializable
data class EventMembershipDto(
    val eventId: String,
    val role: String,
)

@Serializable data class EventAttendeeDto(val id: String, val name: String, val email: String, val group: String = "", val needsAccessible: Boolean = false)

@Serializable data class ImportEventAttendeesRequest(val attendees: List<ImportEventAttendee>)

@Serializable data class ImportEventAttendee(val name: String, val email: String, val group: String = "", val needsAccessible: Boolean = false)

@Serializable data class UpdateSeedRequest(
    val seedArgb: String,
)

@Serializable data class HallDto(
    val id: String,
    val name: String,
    val width: Double,
    val height: Double,
    val seats: List<SeatDto>,
    val elements: List<HallElementDto>,
    val layoutPublished: Boolean = false,
)

@Serializable data class CreateHallRequest(
    val name: String,
    val width: Double = 10.0,
    val height: Double = 10.0,
    val seats: List<SeatDto> = emptyList(),
    val elements: List<HallElementDto> = emptyList(),
)

@Serializable data class SaveHallLayoutRequest(
    val width: Double,
    val height: Double,
    val seats: List<SeatDto>,
    val elements: List<HallElementDto>,
)

@Serializable data class SeatDto(
    val id: String,
    val label: String,
    val x: Double,
    val y: Double,
    val rotation: Double,
    val type: String,
    val state: String,
    val isMine: Boolean = false,
)

@Serializable data class HallElementDto(
    val kind: String,
    val label: String,
    val x: Double,
    val y: Double,
    val width: Double,
    val height: Double,
)

@Serializable data class SessionDto(
    val id: String,
    val eventId: String,
    val hallId: String,
    val title: String,
    val startsAt: String,
    val endsAt: String,
    val checkInOpensAt: String,
    val checkInClosesAt: String,
    val phase: String = "UPCOMING",
    val speaker: String = "",
)

@Serializable data class SessionPhaseRequest(val phase: String)
@Serializable data class StaffCheckInRequest(val token: String? = null, val attendeeId: String? = null)
@Serializable data class SessionAttendeeDto(val attendeeId: String, val seatLabel: String, val checkedIn: Boolean)

@Serializable data class CreateSessionRequest(
    val eventId: String,
    val hallId: String,
    val title: String,
    val startsAt: String,
    val endsAt: String,
    val checkInOpensAt: String,
    val checkInClosesAt: String,
    val speaker: String = "",
)

@Serializable data class SeatSnapshotDto(
    val version: Long,
    val full: Boolean,
    val seats: List<SeatDto>,
)

@Serializable data class AssignmentPreviewRequest(
    val attendeeIds: List<String>,
)

@Serializable data class AssignmentPreviewDto(
    val previewId: String,
    val baseVersion: Long,
    val assignments: Map<String, String>,
    val unseated: List<String>,
)

@Serializable data class AssignmentCommitRequest(
    val previewId: String,
    val baseVersion: Long,
)

@Serializable data class CheckInRequest(
    val token: String,
    val deviceId: String,
    val clientTimestamp: String,
)

@Serializable data class ManualCheckInRequest(
    val bookingCode: String,
)

@Serializable data class CheckInResponse(
    val status: String,
    val seatLabel: String?,
    val pointsAwarded: Int,
)

@Serializable data class CheckInCodeDto(
    val token: String,
    val type: String,
    val expiresAt: String?,
)

@Serializable data class CreatePollRequest(
    val question: String,
    val options: List<String>,
)

@Serializable data class PollDto(
    val id: String,
    val sessionId: String,
    val question: String,
    val options: List<String>,
    val status: String,
)

@Serializable data class PollAnswerRequest(
    val optionIndex: Int,
)

@Serializable data class PollResultsDto(
    val pollId: String,
    val counts: List<Int>,
    val total: Int,
)

@Serializable data class LeaderboardEntryDto(
    val rank: Int,
    val displayName: String,
    val points: Int,
    val isCurrentUser: Boolean,
)

@Serializable data class QuestDto(
    val id: String,
    val type: String,
    val target: Int,
    val current: Int,
    val points: Int,
    val badge: BadgeDto,
    val completed: Boolean,
)

@Serializable data class CreateQuestRequest(
    val type: String,
    val target: Int,
    val points: Int,
    val badgeId: String,
)

@Serializable data class BadgeDto(
    val id: String,
    val name: String,
    val description: String,
)

@Serializable data class WrappedCardDto(
    val sessionsAttended: Int,
    val pollsAnswered: Int,
    val points: Int,
    val badges: List<BadgeDto>,
    val rank: Int,
)

@Serializable data class OccupancyDto(
    val sessionId: String,
    val capacity: Int,
    val assigned: Int,
    val checkedIn: Int,
    val noShows: Int,
)
