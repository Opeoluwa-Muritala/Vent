package app.vent.server

import app.vent.api.ApiError
import app.vent.api.EventImagesDto
import app.vent.api.ImageUploadRequest
import app.vent.api.SpeakerImageDto
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.ApplicationStopped
import io.ktor.server.application.call
import io.ktor.server.auth.principal
import io.ktor.server.plugins.bodylimit.RequestBodyLimit
import io.ktor.server.request.receive
import io.ktor.server.response.respond
import io.ktor.server.routing.Route
import io.ktor.server.routing.application
import io.ktor.server.routing.get
import io.ktor.server.routing.post
import io.ktor.server.routing.route
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.UUID
import javax.sql.DataSource

private const val IMAGE_BODY_LIMIT = 200_000L
private const val OBJECT_KEY_PARAMETER = 3

internal fun Route.imageRoutes(dataSource: DataSource) {
    val storage = ImageStorage.fromEnvironment()
    application.monitor.subscribe(ApplicationStopped) { storage?.close() }
    val access = AccessControl(dataSource)
    route("/events/{id}/images") {
        install(RequestBodyLimit) { bodyLimit { IMAGE_BODY_LIMIT } }
        get {
            call.response.headers.append("Cache-Control", "no-store")
            val eventId = UUID.fromString(call.parameters["id"]).toString()
            val userId = requireNotNull(call.principal<UserPrincipal>()).userId
            val result =
                withContext(Dispatchers.IO) {
                    access.require(eventId, userId, "ORGANIZER", "STAFF", "ATTENDEE")
                    dataSource.connection.use { connection ->
                        connection
                            .prepareStatement(
                                "SELECT i.subject, i.object_key, s.title FROM event_images i " +
                                    "LEFT JOIN sessions s ON s.id::text=i.subject AND s.event_id=i.event_id WHERE i.event_id=?::uuid",
                            ).use { statement ->
                                statement.setString(1, eventId)
                                statement.executeQuery().use { rows ->
                                    var cover: app.vent.api.StoredImageDto? = null
                                    val speakers = mutableListOf<SpeakerImageDto>()
                                    while (rows.next()) {
                                        val image = storage?.describe(rows.getString("object_key")) ?: continue
                                        val subject = rows.getString("subject")
                                        if (subject == "cover") {
                                            cover = image
                                        } else {
                                            rows.getString("title")?.let { speakers += SpeakerImageDto(subject, it, image) }
                                        }
                                    }
                                    EventImagesDto(cover, speakers)
                                }
                            }
                    }
                }
            call.respond(result)
        }
        post("/{kind}/{subject?}") {
            call.response.headers.append("Cache-Control", "no-store")
            val eventId = UUID.fromString(call.parameters["id"]).toString()
            val kind = call.parameters["kind"]
            val subject =
                if (kind == "cover" && call.parameters["subject"] == null) {
                    "cover"
                } else {
                    require(kind == "speakers") { "invalid_image_target" }
                    UUID.fromString(call.parameters["subject"]).toString()
                }
            val userId = requireNotNull(call.principal<UserPrincipal>()).userId
            withContext(Dispatchers.IO) { access.require(eventId, userId, "ORGANIZER") }
            if (storage == null) {
                return@post call.respond(
                    HttpStatusCode.ServiceUnavailable,
                    ApiError("storage_unavailable", "Image storage is not configured"),
                )
            }
            val request = call.receive<ImageUploadRequest>()
            val result =
                withContext(Dispatchers.IO) {
                    dataSource.connection.use { connection ->
                        if (subject != "cover") {
                            connection.prepareStatement("SELECT 1 FROM sessions WHERE id=?::uuid AND event_id=?::uuid").use { statement ->
                                statement.setString(1, subject)
                                statement.setString(2, eventId)
                                statement.executeQuery().use { require(it.next()) { "invalid_image_session" } }
                            }
                        }
                        val photo = normalizePhoto(request.image)
                        val key = "events/$eventId/$subject/${UUID.randomUUID()}.jpg"
                        val image = storage.upload(key, photo)
                        connection
                            .prepareStatement(
                                "INSERT INTO event_images(event_id,subject,object_key) VALUES (?::uuid,?,?) " +
                                    "ON CONFLICT(event_id,subject) DO UPDATE SET object_key=EXCLUDED.object_key",
                            ).use { statement ->
                                statement.setString(1, eventId)
                                statement.setString(2, subject)
                                statement.setString(OBJECT_KEY_PARAMETER, key)
                                statement.executeUpdate()
                            }
                        image
                    }
                }
            call.respond(HttpStatusCode.Created, result)
        }
    }
}
