package app.vent.data

import app.vent.api.*
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.request.bearerAuth
import io.ktor.client.request.get
import io.ktor.client.request.post
import io.ktor.client.request.put
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.Json

class SignInCodeRejected(
    val code: String,
) : RuntimeException()

interface VentApi {
    suspend fun providers(): List<ProviderDefinitionDto> = error("Provider registry is unavailable")
    suspend fun eventConnections(eventId: String): List<ProviderConnectionDto> = error("Connections are unavailable")
    suspend fun importPreview(eventId: String, kind: String, fileName: String, content: ByteArray): ImportPreviewDto = error("File import is unavailable")
    suspend fun confirmImport(eventId: String, previewId: String, revision: Int): ImportResultDto = error("File import is unavailable")
    suspend fun eventSetup(eventId: String): EventSetupDto = error("Event setup is unavailable")
    suspend fun inviteStaff(eventId: String, email: String): StaffInvitationDto = error("Staff invitations are unavailable")
    suspend fun acceptStaffInvitation(token: String): EventMembershipDto = error("Staff invitations are unavailable")
    suspend fun updateEventSetup(eventId: String, request: UpdateSetupRequest): EventSetupDto = error("Event setup is unavailable")
    suspend fun ticketPass(eventId: String, ticketId: String): TicketPassDto = error("Ticket pass is unavailable")
    suspend fun admission(eventId: String, token: String, admit: Boolean): AdmissionOutcomeDto = error("Admission is unavailable")
    suspend fun sessionPolls(sessionId: String): List<PollDto> = error("Polls are unavailable")
    suspend fun createPoll(sessionId: String, request: CreatePollRequest): PollDto = error("Poll creation is unavailable")
    suspend fun setPollStatus(pollId: String, status: String): Unit = error("Poll control is unavailable")
    suspend fun answerPoll(pollId: String, option: Int): Unit = error("Voting is unavailable")
    suspend fun pollResults(pollId: String): PollResultsDto = error("Poll results are unavailable")
    suspend fun occupancy(eventId: String): List<OccupancyDto> = error("Occupancy is unavailable")
    suspend fun eventHalls(eventId: String): List<HallDto> = error("Hall listing is unavailable")
    suspend fun hallDraft(hallId: String): HallDto = hall(hallId)
    suspend fun saveHallLayout(hallId: String, request: SaveHallLayoutRequest, draft: Boolean): Unit = error("Layout saving is unavailable")
    suspend fun previewAssignments(sessionId: String, request: AssignmentPreviewRequest): AssignmentPreviewDto = error("Assignment preview is unavailable")
    suspend fun commitAssignments(sessionId: String, request: AssignmentCommitRequest): Unit = error("Assignment saving is unavailable")
    suspend fun sessionAttendees(sessionId: String): List<SessionAttendeeDto> = error("Session attendees are unavailable")
    suspend fun staffCheckIn(sessionId: String, request: StaffCheckInRequest): CheckInResponse = error("Staff check-in is unavailable")
    suspend fun setSessionPhase(sessionId: String, phase: String): SessionDto = error("Session control is unavailable")
    suspend fun generateWrapped(eventId: String): Unit = error("Recap generation is unavailable")
    suspend fun requestOrganizerOtp(email: String): OtpRequestResponse = requestOtp(email)

    suspend fun createEvent(request: CreateEventRequest): EventDto = error("Event creation is unavailable")

    suspend fun updateEvent(eventId: String, request: UpdateEventRequest): EventDto = error("Event updates are unavailable")

    suspend fun createEventQuest(eventId: String, request: CreateQuestRequest): QuestDto = error("Quest creation is unavailable")

    suspend fun updateEventQuest(eventId: String, questId: String, request: CreateQuestRequest): QuestDto = error("Quest updates are unavailable")

    suspend fun eventMembership(eventId: String): EventMembershipDto? =
        events().firstOrNull { it.id == eventId }?.role?.let { EventMembershipDto(eventId, it) }

    suspend fun eventAttendees(eventId: String): List<EventAttendeeDto> = error("Attendee listing is unavailable")

    suspend fun createHall(eventId: String, request: CreateHallRequest): HallDto = error("Venue creation is unavailable")

    suspend fun createSession(request: CreateSessionRequest): SessionDto = error("Session creation is unavailable")

    suspend fun importEventAttendees(
        eventId: String,
        attendees: List<ImportEventAttendee>,
    ): List<EventAttendeeDto> = error("Attendee import is unavailable")

    suspend fun eventImages(eventId: String): EventImagesDto = EventImagesDto()

    suspend fun uploadEventImage(
        eventId: String,
        subject: String,
        image: String,
    ): StoredImageDto = error("Image uploads are unavailable")

    suspend fun verifyEventPass(
        eventId: String,
        token: String,
    ): VerifiedPassDto = error("Pass verification is unavailable")

    suspend fun attendeePass(eventId: String): AttendeePassDto = error("Pass issuance is unavailable")

    suspend fun loadPreferences(): UserPreferencesDto = error("Preference sync is unavailable")

    suspend fun savePreferences(preferences: UserPreferencesDto): Unit = error("Preference sync is unavailable")

    suspend fun isOrganizer(): Boolean = false

    suspend fun requestOtp(email: String): OtpRequestResponse

    suspend fun verifyOtp(
        email: String,
        code: String,
    ): AuthResponse

    suspend fun restoreSession(): Boolean = false

    suspend fun currentUser(): UserIdentityDto = error("User identity is unavailable")

    suspend fun logout() = clearSession()

    suspend fun events(): List<EventDto>

    suspend fun hall(id: String): HallDto

    suspend fun seats(
        sessionId: String,
        since: Long? = null,
    ): SeatSnapshotDto

    suspend fun checkIn(
        sessionId: String,
        request: CheckInRequest,
    ): CheckInResponse

    suspend fun quests(eventId: String): List<QuestDto>

    suspend fun wrapped(eventId: String): WrappedCardDto

    fun clearSession()
}

class VentApiClient(
    private val baseUrl: String,
    private val refreshTokenStore: RefreshTokenStore? = null,
    private val client: HttpClient =
        HttpClient {
            install(ContentNegotiation) {
                json(
                    Json {
                        ignoreUnknownKeys =
                            false
                        ; explicitNulls = false
                    },
                )
            }
        },
) : VentApi {
    override suspend fun providers(): List<ProviderDefinitionDto> = authorizedGet("/api/v1/providers")
    override suspend fun eventConnections(eventId: String): List<ProviderConnectionDto> = authorizedGet("/api/v1/events/$eventId/connections")
    override suspend fun eventSetup(eventId: String): EventSetupDto = authorizedGet("/api/v1/events/$eventId/setup")
    override suspend fun inviteStaff(eventId: String, email: String): StaffInvitationDto =
        authorizedPost("/api/v1/events/$eventId/staff-invitations", mapOf("email" to email)).body()
    override suspend fun acceptStaffInvitation(token: String): EventMembershipDto =
        authorizedPost("/api/v1/staff-invitations/accept", mapOf("token" to token)).body()
    override suspend fun updateEventSetup(eventId: String, request: UpdateSetupRequest): EventSetupDto =
        authorizedPut("/api/v1/events/$eventId/setup", request).body()
    override suspend fun ticketPass(eventId: String, ticketId: String): TicketPassDto =
        authorizedGet("/api/v1/events/$eventId/tickets/$ticketId/pass")
    override suspend fun admission(eventId: String, token: String, admit: Boolean): AdmissionOutcomeDto =
        authorizedPost("/api/v1/events/$eventId/admission/${if (admit) "admit" else "validate"}", mapOf("token" to token)).body()
    override suspend fun sessionPolls(sessionId: String): List<PollDto> = authorizedGet("/api/v1/sessions/$sessionId/polls")
    override suspend fun createPoll(sessionId: String, request: CreatePollRequest): PollDto = authorizedPost("/api/v1/sessions/$sessionId/polls", request).body()
    override suspend fun setPollStatus(pollId: String, status: String) { authorizedPost("/api/v1/polls/$pollId/status", mapOf("status" to status)) }
    override suspend fun answerPoll(pollId: String, option: Int) { authorizedPost("/api/v1/polls/$pollId/answer", PollAnswerRequest(option)) }
    override suspend fun pollResults(pollId: String): PollResultsDto = authorizedGet("/api/v1/polls/$pollId/results")
    override suspend fun occupancy(eventId: String): List<OccupancyDto> = authorizedGet("/api/v1/events/$eventId/occupancy")
    override suspend fun eventHalls(eventId: String): List<HallDto> = authorizedGet("/api/v1/events/$eventId/halls")
    override suspend fun hallDraft(hallId: String): HallDto = authorizedGet("/api/v1/halls/$hallId/draft")
    override suspend fun saveHallLayout(hallId: String, request: SaveHallLayoutRequest, draft: Boolean) {
        authorizedPost("/api/v1/halls/$hallId/${if (draft) "draft" else "layout"}", request)
    }
    override suspend fun previewAssignments(sessionId: String, request: AssignmentPreviewRequest): AssignmentPreviewDto =
        authorizedPost("/api/v1/sessions/$sessionId/assignments/preview", request).body()
    override suspend fun commitAssignments(sessionId: String, request: AssignmentCommitRequest) {
        authorizedPost("/api/v1/sessions/$sessionId/assignments/commit", request)
    }
    override suspend fun sessionAttendees(sessionId: String): List<SessionAttendeeDto> = authorizedGet("/api/v1/sessions/$sessionId/attendees")
    override suspend fun staffCheckIn(sessionId: String, request: StaffCheckInRequest): CheckInResponse =
        authorizedPost("/api/v1/sessions/$sessionId/checkin/staff", request).body()
    override suspend fun setSessionPhase(sessionId: String, phase: String): SessionDto =
        authorizedPost("/api/v1/sessions/$sessionId/phase", SessionPhaseRequest(phase)).body()
    override suspend fun generateWrapped(eventId: String) {
        authorizedPost("/api/v1/events/$eventId/wrapped/generate", emptyMap<String, String>())
    }

    private suspend inline fun <reified T> authorizedPost(path: String, payload: T): HttpResponse {
        val response = withSession { accessToken ->
            client.post("$baseUrl$path") {
                bearerAuth(accessToken)
                contentType(ContentType.Application.Json)
                setBody(payload)
            }
        }
        check(response.status.isSuccess()) { "Operation failed (${response.status.value}). Check access, session times and connection, then retry." }
        return response
    }
    override suspend fun requestOrganizerOtp(email: String): OtpRequestResponse =
        client
            .post("$baseUrl/api/v1/auth/otp/request") {
                contentType(ContentType.Application.Json)
                setBody(OtpRequest(email, "ORGANIZER"))
            }.also { check(it.status.isSuccess()) { "Sign-up code request failed" } }
            .body()

    override suspend fun eventMembership(eventId: String): EventMembershipDto? {
        require(eventId.matches(Regex("[0-9a-fA-F-]{36}")))
        val response =
            withSession { accessToken ->
                client.get("$baseUrl/api/v1/events/$eventId/membership") { bearerAuth(accessToken) }
            }
        if (response.status in setOf(HttpStatusCode.NotFound, HttpStatusCode.Forbidden)) return null
        check(response.status.isSuccess()) { "Could not verify event access" }
        return response.body()
    }

    override suspend fun eventAttendees(eventId: String): List<EventAttendeeDto> {
        require(eventId.matches(Regex("[0-9a-fA-F-]{36}")))
        return authorizedGet("/api/v1/events/$eventId/attendees")
    }

    override suspend fun importEventAttendees(
        eventId: String,
        attendees: List<ImportEventAttendee>,
    ): List<EventAttendeeDto> {
        require(eventId.matches(Regex("[0-9a-fA-F-]{36}")))
        require(attendees.size in 1..500)
        val response = withSession { accessToken ->
            client.post("$baseUrl/api/v1/events/$eventId/attendees/import") {
                bearerAuth(accessToken)
                contentType(ContentType.Application.Json)
                setBody(ImportEventAttendeesRequest(attendees))
            }
        }
        check(response.status.isSuccess()) { "Attendee import failed" }
        return response.body()
    }

    override suspend fun createEvent(request: CreateEventRequest): EventDto {
        val response =
            withSession { accessToken ->
                client.post("$baseUrl/api/v1/events") {
                    bearerAuth(accessToken)
                    contentType(ContentType.Application.Json)
                    setBody(request)
                }
            }
        check(response.status.isSuccess()) { "Event creation failed" }
        return response.body()
    }

    override suspend fun updateEvent(eventId: String, request: UpdateEventRequest): EventDto {
        require(eventId.matches(Regex("[0-9a-fA-F-]{36}")))
        val response = withSession { accessToken ->
            client.put("$baseUrl/api/v1/events/$eventId") {
                bearerAuth(accessToken)
                contentType(ContentType.Application.Json)
                setBody(request)
            }
        }
        check(response.status.isSuccess()) { "Event update failed" }
        return response.body()
    }

    override suspend fun createEventQuest(eventId: String, request: CreateQuestRequest): QuestDto {
        require(eventId.matches(Regex("[0-9a-fA-F-]{36}")))
        val response = withSession { accessToken ->
            client.post("$baseUrl/api/v1/events/$eventId/quests") {
                bearerAuth(accessToken)
                contentType(ContentType.Application.Json)
                setBody(request)
            }
        }
        check(response.status.isSuccess()) { "Quest creation failed" }
        return response.body()
    }

    override suspend fun updateEventQuest(eventId: String, questId: String, request: CreateQuestRequest): QuestDto {
        require(eventId.matches(Regex("[0-9a-fA-F-]{36}")) && questId.matches(Regex("[0-9a-fA-F-]{36}")))
        val response = withSession { accessToken ->
            client.put("$baseUrl/api/v1/events/$eventId/quests/$questId") {
                bearerAuth(accessToken)
                contentType(ContentType.Application.Json)
                setBody(request)
            }
        }
        check(response.status.isSuccess()) { "Quest update failed" }
        return response.body()
    }

    override suspend fun eventImages(eventId: String): EventImagesDto {
        require(eventId.matches(Regex("[0-9a-fA-F-]{36}")))
        return authorizedGet("/api/v1/events/$eventId/images")
    }

    override suspend fun createHall(eventId: String, request: CreateHallRequest): HallDto {
        require(eventId.matches(Regex("[0-9a-fA-F-]{36}")))
        val response = withSession { accessToken ->
            client.post("$baseUrl/api/v1/events/$eventId/halls") {
                bearerAuth(accessToken)
                contentType(ContentType.Application.Json)
                setBody(request)
            }
        }
        check(response.status.isSuccess()) { "Venue creation failed" }
        return response.body()
    }

    override suspend fun createSession(request: CreateSessionRequest): SessionDto {
        val response = withSession { accessToken ->
            client.post("$baseUrl/api/v1/sessions") {
                bearerAuth(accessToken)
                contentType(ContentType.Application.Json)
                setBody(request)
            }
        }
        check(response.status.isSuccess()) { "Session creation failed" }
        return response.body()
    }

    override suspend fun uploadEventImage(
        eventId: String,
        subject: String,
        image: String,
    ): StoredImageDto {
        require(eventId.matches(Regex("[0-9a-fA-F-]{36}")))
        require(subject == "cover" || subject.matches(Regex("[0-9a-fA-F-]{36}")))
        require(image.length in 1..MAX_IMAGE_BASE64_LENGTH)
        val path = if (subject == "cover") "cover" else "speakers/$subject"
        val response =
            withSession { accessToken ->
                client.post("$baseUrl/api/v1/events/$eventId/images/$path") {
                    bearerAuth(accessToken)
                    contentType(ContentType.Application.Json)
                    setBody(ImageUploadRequest(image))
                }
            }
        check(response.status.isSuccess()) { "Image upload failed" }
        return response.body()
    }

    override suspend fun verifyEventPass(
        eventId: String,
        token: String,
    ): VerifiedPassDto {
        require(eventId.matches(Regex("[0-9a-fA-F-]{36}")) && token.length in 1..4096)
        val response =
            withSession { accessToken ->
                client.post("$baseUrl/api/v1/events/$eventId/passes/verify") {
                    bearerAuth(accessToken)
                    contentType(ContentType.Application.Json)
                    setBody(VerifyPassRequest(token))
                }
            }
        check(response.status.isSuccess()) { "Pass verification failed" }
        return response.body()
    }

    override suspend fun attendeePass(eventId: String): AttendeePassDto =
        authorizedGet("/api/v1/events/${eventId.also { require(it.matches(Regex("[0-9a-fA-F-]{36}"))) }}/pass")

    override suspend fun loadPreferences(): UserPreferencesDto = authorizedGet("/api/v1/me/preferences")

    override suspend fun savePreferences(preferences: UserPreferencesDto) {
        val response =
            withSession { accessToken ->
                client.put("$baseUrl/api/v1/me/preferences") {
                    bearerAuth(accessToken)
                    contentType(ContentType.Application.Json)
                    setBody(preferences)
                }
            }
        check(response.status.isSuccess()) { "Preference upload failed" }
    }

    override suspend fun isOrganizer(): Boolean = currentUser().role == "ORGANIZER"

    private var session: AuthResponse? = null
    private var sessionGeneration = 0
    private val refreshLock = Mutex()

    override suspend fun requestOtp(email: String): OtpRequestResponse =
        client
            .post("$baseUrl/api/v1/auth/otp/request") {
                contentType(ContentType.Application.Json)
                setBody(OtpRequest(email))
            }.body()

    override suspend fun verifyOtp(
        email: String,
        code: String,
    ): AuthResponse {
        val response =
            client.post("$baseUrl/api/v1/auth/otp/verify") {
                contentType(ContentType.Application.Json)
                setBody(OtpVerifyRequest(email, code))
            }
        if (response.status == HttpStatusCode.Unauthorized ||
            response.status == HttpStatusCode.TooManyRequests ||
            response.status == HttpStatusCode.Conflict
        ) {
            val reason = runCatching { response.body<ApiError>().code }.getOrDefault("wrong_code")
            throw SignInCodeRejected(reason)
        }
        check(response.status.isSuccess()) { "Sign-in request failed" }
        return response.body<AuthResponse>().also {
            sessionGeneration++
            session = it
            if (it.refreshToken.isNotBlank()) refreshTokenStore?.write(it.refreshToken)
        }
    }

    override suspend fun restoreSession(): Boolean {
        if (session != null) return true
        val refreshToken = refreshTokenStore?.read()?.takeIf { it.length in 43..128 }
        if (refreshToken == null && refreshTokenStore?.cookieManaged != true) return false
        val response = client.post("$baseUrl/api/v1/auth/refresh") {
            contentType(ContentType.Application.Json)
            setBody(RefreshRequest(refreshToken.orEmpty()))
        }
        if (response.status == HttpStatusCode.Unauthorized || response.status == HttpStatusCode.Forbidden) {
            refreshTokenStore.clear()
            return false
        }
        check(response.status.isSuccess()) { "Session restoration failed" }
        session = response.body<AuthResponse>().also { if (it.refreshToken.isNotBlank()) refreshTokenStore.write(it.refreshToken) }
        sessionGeneration++
        return true
    }

    override suspend fun currentUser(): UserIdentityDto = authorizedGet("/api/v1/me")

    override suspend fun events(): List<EventDto> = authorizedGet("/api/v1/events")

    override suspend fun hall(id: String): HallDto = authorizedGet("/api/v1/halls/$id")

    override suspend fun seats(
        sessionId: String,
        since: Long?,
    ): SeatSnapshotDto =
        authorizedGet(
            "/api/v1/sessions/$sessionId/seats" + (since?.let { "?since=$it" } ?: ""),
        )

    override suspend fun checkIn(
        sessionId: String,
        request: CheckInRequest,
    ): CheckInResponse =
        authorizedPost("/api/v1/sessions/$sessionId/checkin", request).body()

    override suspend fun quests(eventId: String): List<QuestDto> = authorizedGet("/api/v1/events/$eventId/quests")

    override suspend fun wrapped(eventId: String): WrappedCardDto = authorizedGet("/api/v1/events/$eventId/wrapped/me")

    private suspend inline fun <reified T> authorizedGet(path: String): T {
        val response =
            withSession { accessToken ->
                client.get("$baseUrl$path") { bearerAuth(accessToken) }
            }
        check(response.status.isSuccess()) { "Request failed" }
        return response.body()
    }

    private suspend inline fun <reified T> authorizedPut(path: String, payload: T): HttpResponse {
        return withSession { accessToken ->
            client.put("$baseUrl$path") {
                bearerAuth(accessToken)
                contentType(ContentType.Application.Json)
                setBody(payload)
            }
        }
    }

    private suspend fun withSession(request: suspend (String) -> HttpResponse): HttpResponse {
        val previous = checkNotNull(session) { "Sign in first" }
        val generation = sessionGeneration
        val response = request(previous.accessToken)
        if (response.status != HttpStatusCode.Unauthorized) return response
        val renewed =
            refreshLock.withLock {
                if (sessionGeneration != generation) return@withLock null
                if (session !== previous) return@withLock session
                val refresh =
                    client.post("$baseUrl/api/v1/auth/refresh") {
                        contentType(ContentType.Application.Json)
                        setBody(RefreshRequest(previous.refreshToken))
                    }
                if (!refresh.status.isSuccess()) return@withLock null
                val replacement = refresh.body<AuthResponse>()
                if (session !== previous) return@withLock null
                session = replacement
                if (replacement.refreshToken.isNotBlank()) refreshTokenStore?.write(replacement.refreshToken)
                replacement
            }
        return if (renewed == null || sessionGeneration != generation) response else request(renewed.accessToken)
    }

    private fun token(): String? = session?.accessToken

    override fun clearSession() {
        sessionGeneration++
        session = null
        refreshTokenStore?.clear()
    }

    override suspend fun logout() {
        try {
            val currentSession = session
            if (currentSession != null) {
                withSession { accessToken ->
                    client.post("$baseUrl/api/v1/auth/logout") {
                        bearerAuth(accessToken)
                        contentType(ContentType.Application.Json)
                        setBody(RefreshRequest(session?.refreshToken ?: currentSession.refreshToken))
                    }
                }
            }
        } finally {
            clearSession()
        }
    }
}
