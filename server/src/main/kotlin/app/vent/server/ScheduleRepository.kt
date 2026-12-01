package app.vent.server

import app.vent.api.CreateEventRequest
import app.vent.api.CreateSessionRequest
import app.vent.api.EventDto
import app.vent.api.SessionDto
import java.security.SecureRandom
import java.time.OffsetDateTime
import java.time.temporal.ChronoUnit
import java.util.UUID
import javax.sql.DataSource

internal class ScheduleRepository(
    private val dataSource: DataSource,
) {
    fun createEvent(
        userId: String,
        request: CreateEventRequest,
    ): EventDto {
        val title = request.title.trim()
        val start = parseTime(request.startsAt)
        val end = parseTime(request.endsAt)
        val seed = parseSeed(request.seedArgb)
        require(title.length in 1..160 && end.isAfter(start)) { "invalid_event" }
        val id =
            request.requestId?.let { value ->
                runCatching { UUID.fromString(value) }.getOrElse { throw IllegalArgumentException("invalid_request_id") }
            } ?: UUID.randomUUID()
        dataSource.connection.use { connection ->
            connection.autoCommit = false
            try {
                connection.prepareStatement("SELECT id FROM users WHERE id=?::uuid FOR UPDATE").use { statement ->
                    statement.setString(1, userId)
                    statement.executeQuery().use { if (!it.next()) throw Forbidden() }
                }
                val previous =
                    connection
                        .prepareStatement(
                            "SELECT title,starts_at,ends_at,seed_argb,cover_image_url FROM events WHERE id=?::uuid",
                        ).use { statement ->
                            statement.setObject(1, id)
                            statement.executeQuery().use { rows ->
                                if (!rows.next()) {
                                    null
                                } else {
                                    listOf(
                                        rows.getString(1),
                                        rows.getObject(2, OffsetDateTime::class.java).toInstant(),
                                        rows.getObject(3, OffsetDateTime::class.java).toInstant(),
                                        rows.getLong(4),
                                        rows.getString(5),
                                    )
                                }
                            }
                        }
                if (previous != null) {
                    val role =
                        connection.prepareStatement("SELECT role FROM user_roles WHERE user_id=?::uuid AND event_id=?::uuid").use {
                            it.setString(1, userId)
                            it.setObject(2, id)
                            it.executeQuery().use { rows -> if (rows.next()) rows.getString(1) else null }
                        }
                    if (role != "ORGANIZER" ||
                        previous[0] != title ||
                        previous[1] != start.toInstant() ||
                        previous[2] != end.toInstant() ||
                        previous[3] != seed ||
                        previous[4] != request.coverImageUrl
                    ) {
                        throw EventCreationConflict()
                    }
                    connection.commit()
                    return EventDto(
                        id.toString(),
                        title,
                        start.toInstant().toString(),
                        end.toInstant().toString(),
                        request.seedArgb.uppercase(),
                        role = role,
                    )
                }
                val since =
                    java.time.Instant
                        .now()
                        .minus(1, ChronoUnit.HOURS)
                val createdRecently =
                    connection
                        .prepareStatement(
                            "SELECT count(*) FROM audit_log WHERE actor_user_id=?::uuid AND action='EVENT_CREATED' AND created_at>=?",
                        ).use {
                            it.setString(1, userId)
                            it.setObject(2, since)
                            it.executeQuery().use { rows ->
                                rows.next()
                                rows.getInt(1)
                            }
                        }
                if (createdRecently >= 5) throw EventCreationRateLimited()
                connection
                    .prepareStatement(
                        "INSERT INTO events(id,title,starts_at,ends_at,seed_argb,cover_image_url) VALUES (?,?,?,?,?,?)",
                    ).use { statement ->
                        statement.setObject(1, id)
                        statement.setString(2, title)
                        statement.setObject(3, start)
                        statement.setObject(4, end)
                        statement.setLong(5, seed)
                        statement.setString(6, request.coverImageUrl?.takeIf { it.length <= 2048 && it.startsWith("https://") })
                        statement.executeUpdate()
                    }
                connection.prepareStatement("INSERT INTO user_roles(user_id,event_id,role) VALUES (?::uuid,?::uuid,'ORGANIZER')").use {
                    it.setString(1, userId)
                    it.setObject(2, id)
                    it.executeUpdate()
                }
                connection
                    .prepareStatement(
                        "INSERT INTO audit_log(id,actor_user_id,event_id,action,resource_type,resource_id,metadata_json) " +
                            "VALUES (?::uuid,?::uuid,?::uuid,'EVENT_CREATED','event',?::uuid,'{}'::jsonb)",
                    ).use {
                        it.setString(1, UUID.randomUUID().toString())
                        it.setString(2, userId)
                        it.setObject(3, id)
                        it.setObject(4, id)
                        it.executeUpdate()
                    }
                connection.commit()
            } catch (failure: Exception) {
                connection.rollback()
                throw failure
            } finally {
                connection.autoCommit = true
            }
        }
        return EventDto(
            id.toString(),
            title,
            start.toInstant().toString(),
            end.toInstant().toString(),
            request.seedArgb.uppercase(),
            role = "ORGANIZER",
        )
    }

    fun updateSeed(
        userId: String,
        eventId: String,
        value: String,
    ) {
        val seed = parseSeed(value)
        val event = parseId(eventId)
        dataSource.connection.use { connection ->
            connection
                .prepareStatement(
                    """UPDATE events SET seed_argb = ? WHERE id = ? AND EXISTS (
                    SELECT 1 FROM user_roles WHERE event_id = events.id AND user_id = ?::uuid AND role = 'ORGANIZER'
                )""",
                ).use { statement ->
                    statement.setLong(1, seed)
                    statement.setObject(2, event)
                    statement.setString(3, userId)
                    if (statement.executeUpdate() != 1) throw Forbidden()
                }
        }
    }

    fun events(userId: String): List<EventDto> =
        dataSource.connection.use { connection ->
            val events =
                connection
                    .prepareStatement(
                        """SELECT e.id, e.title, e.starts_at, e.ends_at, e.seed_argb, r.role
               FROM events e JOIN user_roles r ON r.event_id = e.id
               WHERE r.user_id = ?::uuid AND (e.published OR r.role = 'ORGANIZER')
               ORDER BY e.starts_at, e.id""",
                    ).use { statement ->
                        statement.setString(1, userId)
                        statement.executeQuery().use { rows ->
                            buildList {
                                while (rows.next()) {
                                    add(
                                        EventDto(
                                            rows.getString(1),
                                            rows.getString(2),
                                            rows.getObject(3, OffsetDateTime::class.java).toInstant().toString(),
                                            rows.getObject(4, OffsetDateTime::class.java).toInstant().toString(),
                                            rows
                                                .getLong(5)
                                                .toString(16)
                                                .uppercase()
                                                .padStart(8, '0'),
                                            role = rows.getString(6),
                                        ),
                                    )
                                }
                            }
                        }
                    }
            events.map { event ->
                val sessions =
                    connection
                        .prepareStatement(
                            """SELECT id, hall_id, title, starts_at, ends_at, checkin_opens_at, checkin_closes_at
                   FROM sessions WHERE event_id = ?::uuid ORDER BY starts_at, id""",
                        ).use { statement ->
                            statement.setString(1, event.id)
                            statement.executeQuery().use { rows ->
                                buildList {
                                    while (rows.next()) {
                                        fun time(column: Int) = rows.getObject(column, OffsetDateTime::class.java).toInstant().toString()
                                        add(
                                            SessionDto(
                                                rows.getString(1),
                                                event.id,
                                                rows.getString(2),
                                                rows.getString(3),
                                                time(4),
                                                time(5),
                                                time(6),
                                                time(7),
                                            ),
                                        )
                                    }
                                }
                            }
                        }
                event.copy(sessions = sessions)
            }
        }

    fun createSession(
        userId: String,
        request: CreateSessionRequest,
    ): SessionDto {
        val event = parseId(request.eventId)
        val hall = parseId(request.hallId)
        val title = request.title.trim()
        require(title.length in 1..160) { "invalid_title" }
        val start = parseTime(request.startsAt)
        val end = parseTime(request.endsAt)
        val opens = parseTime(request.checkInOpensAt)
        val closes = parseTime(request.checkInClosesAt)
        require(end.isAfter(start) && closes.isAfter(opens) && !opens.isAfter(end) && !closes.isAfter(end)) { "invalid_session_window" }
        val id = UUID.randomUUID()
        dataSource.connection.use { connection ->
            connection.autoCommit = false
            try {
                val created =
                    connection
                        .prepareStatement(
                            """INSERT INTO sessions(id, event_id, hall_id, title, starts_at, ends_at, checkin_opens_at, checkin_closes_at)
                       SELECT ?, h.event_id, h.id, ?, ?, ?, ?, ?
                       FROM halls h JOIN user_roles r ON r.event_id = h.event_id
                       WHERE h.id = ? AND h.event_id = ? AND r.user_id = ?::uuid AND r.role = 'ORGANIZER'""",
                        ).use { statement ->
                            statement.setObject(1, id)
                            statement.setString(2, title)
                            listOf(start, end, opens, closes).forEachIndexed { index, time -> statement.setObject(index + 3, time) }
                            statement.setObject(7, hall)
                            statement.setObject(8, event)
                            statement.setString(9, userId)
                            statement.executeUpdate()
                        }
                if (created != 1) throw Forbidden()
                connection.prepareStatement("INSERT INTO session_secrets(session_id, hmac_key) VALUES (?, ?)").use { statement ->
                    statement.setObject(1, id)
                    statement.setBytes(2, ByteArray(32).also(SecureRandom()::nextBytes))
                    statement.executeUpdate()
                }
                connection.commit()
            } catch (failure: Exception) {
                connection.rollback()
                throw failure
            }
        }
        return SessionDto(
            id.toString(),
            event.toString(),
            hall.toString(),
            title,
            start.toInstant().toString(),
            end.toInstant().toString(),
            opens.toInstant().toString(),
            closes.toInstant().toString(),
        )
    }

    private fun parseId(value: String): UUID =
        runCatching { UUID.fromString(value) }.getOrElse { throw IllegalArgumentException("invalid_resource_id") }

    private fun parseTime(value: String): OffsetDateTime =
        runCatching { OffsetDateTime.parse(value) }.getOrElse { throw IllegalArgumentException("invalid_timestamp") }

    private fun parseSeed(value: String): Long {
        require(value.matches(Regex("[0-9A-Fa-f]{8}"))) { "invalid_seed" }
        return value.toLong(16)
    }
}

class EventCreationConflict : RuntimeException()

class EventCreationRateLimited : RuntimeException()
