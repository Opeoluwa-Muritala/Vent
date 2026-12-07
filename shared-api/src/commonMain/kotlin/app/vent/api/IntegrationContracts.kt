package app.vent.api

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject

@Serializable data class ProviderFieldDto(val id: String, val type: String, val label: String, val required: Boolean)
@Serializable data class ProviderDefinitionDto(
    val id: String, val name: String, val connectable: Boolean, val reason: String,
    val fields: List<ProviderFieldDto> = emptyList(),
)
@Serializable data class ProviderConnectionDto(
    val id: String, val eventId: String, val provider: String, val state: String,
    val externalEventId: String, val origin: String,
    val lastSuccessAt: String? = null, val nextPollAt: String? = null,
)
@Serializable data class ImportIssueDto(val row: Int, val message: String, val blocking: Boolean = true)
@Serializable data class ImportResultDto(val added: Int, val updated: Int, val total: Int)
@Serializable data class ImportPreviewDto(
    val id: String, val kind: String, val revision: Int, val expiresAt: String,
    val total: Int, val additions: Int, val updates: Int,
    val sampleRows: List<JsonObject> = emptyList(), val issues: List<ImportIssueDto> = emptyList(),
    val confirmed: Boolean = false, val result: ImportResultDto? = null,
    val mapping: Map<String, String> = emptyMap(), val headers: List<String> = emptyList(),
)
@Serializable data class ConfirmImportRequest(val revision: Int)
@Serializable data class EventSetupDto(
    val ready: Boolean, val issues: List<String>, val published: Boolean,
    val timezone: String? = null, val venue: String? = null, val attendeeSource: String? = null,
)
@Serializable data class UpdateSetupRequest(val timezone: String, val venue: String, val attendeeSource: String? = null)
@Serializable data class TicketPassDto(
    val token: String, val expiresAt: String, val attendeeName: String, val ticketType: String,
    val eventTitle: String, val ticketId: String, val revision: Int,
)
@Serializable data class AdmissionOutcomeDto(
    val status: String, val message: String, val admittedAt: String? = null,
    val holderName: String? = null, val ticketType: String? = null,
)
@Serializable data class AdmissionSearchDto(
    val id: String, val holderName: String, val ticketType: String, val status: String, val admittedAt: String? = null,
)
@Serializable data class StaffInvitationDto(val id: String, val token: String = "", val email: String, val expiresAt: String)
@Serializable data class IntegrationJobDto(
    val id: String, val state: String, val progress: Int, val attempts: Int,
    val result: JsonObject? = null, val errorCode: String? = null,
)
