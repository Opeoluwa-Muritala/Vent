package app.vent.api

import kotlinx.serialization.Serializable

const val MAX_IMAGE_BASE64_LENGTH = 180_000

@Serializable
data class ImageUploadRequest(
    val image: String,
)

@Serializable
data class StoredImageDto(
    val objectKey: String,
    val url: String,
    val expiresInSeconds: Long = 3600,
)

@Serializable
data class SpeakerImageDto(
    val sessionId: String,
    val title: String,
    val image: StoredImageDto,
)

@Serializable
data class EventImagesDto(
    val cover: StoredImageDto? = null,
    val speakers: List<SpeakerImageDto> = emptyList(),
)
