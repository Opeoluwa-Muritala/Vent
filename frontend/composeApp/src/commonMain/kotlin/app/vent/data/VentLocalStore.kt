package app.vent.data

import androidx.compose.runtime.Composable
import app.vent.*
import kotlinx.serialization.Serializable

@Serializable
data class LocalAgendaRow(
    val title: String,
    val date: String,
    val start: String,
    val end: String,
    val checkInOpens: String,
    val checkInCloses: String,
    val hall: String,
    val speakers: List<String> = emptyList(),
)

@Serializable
data class LocalAgendaDraft(
    val fingerprint: String,
    val rows: List<LocalAgendaRow> = emptyList(),
    val issues: List<String> = emptyList(),
    val savedAtEpochMillis: Long = 0L,
    val pendingSync: Boolean = true,
)

@Serializable
data class SummitSettings(
    val title: String = "Vent",
    val paused: Boolean = false,
    val rows: List<VenueRow> = initialVenueRows(),
    val layout: SeatLayoutMode = SeatLayoutMode.FLAT,
    val publication: LayoutPublication = LayoutPublication.DRAFT,
    val selectionOpen: Boolean = true,
    val bookmarks: Set<String> = emptySet(),
    val preferences: Set<String> = emptySet(),
    val gate: String = "West Door 2",
    val session: SummitSession = SummitSession.KEYNOTE,
    val seating: Map<SummitSession, SessionSeating> = emptyMap(),
    val customQuests: List<String> = emptyList(),
    val attendees: Set<String> = emptySet(),
    val sessionDetails: Map<SummitSession, SessionDetails> = emptyMap(),
    val questDefinitions: List<QuestDefinition> = emptyList(),
    val questResponses: Map<String, Map<String, String>> = emptyMap(),
    val seatAssignments: Map<SummitSession, Map<String, String>> = emptyMap(),
    val preferencesPendingSync: Boolean = false,
    val eventDays: Int = 2,
    val eventAccent: Int? = null,
    val sessionRatings: Map<SummitSession, Int> = emptyMap(),
    val reminders: Map<SummitSession, Long> = emptyMap(),
    val checkIns: Map<SummitSession, Set<String>> = emptyMap(),
    val agendaDraft: LocalAgendaDraft? = null,
) {
}

@Serializable
data class VentLocalState(
    val confirmedSeat: String = "B4",
    val checkedIn: Boolean = false,
    val organizerMode: Boolean = false,
    val settings: SummitSettings = SummitSettings(),
)

interface VentLocalStore {
    fun changes(): kotlinx.coroutines.flow.Flow<VentLocalState> = kotlinx.coroutines.flow.emptyFlow()

    suspend fun load(): VentLocalState

    suspend fun save(state: VentLocalState)
}

@Composable
expect fun rememberVentLocalStore(account: String = ""): VentLocalStore
