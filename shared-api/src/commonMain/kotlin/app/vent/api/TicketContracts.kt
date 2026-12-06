package app.vent.api

import kotlinx.serialization.Serializable

@Serializable
data class EventTicketDto(
    val id: String,
    val eventId: String,
    val holderName: String,
    val holderEmail: String? = null,
    val userId: String? = null,
    val phone: String? = null,
    val ticketType: String = "General",
    val status: String = "ACTIVE",
    val inactiveReason: String? = null,
    val source: String = "MANUAL",
    val revision: Int = 1,
    val needsEmail: Boolean = false,
    val createdAt: String,
    val updatedAt: String,
)

@Serializable
data class CreateTicketRequest(
    val holderName: String,
    val holderEmail: String? = null,
    val phone: String? = null,
    val ticketType: String = "General",
)

@Serializable
data class AssignTicketHolderRequest(
    val holderName: String,
    val holderEmail: String?,
    val revision: Int,
)
