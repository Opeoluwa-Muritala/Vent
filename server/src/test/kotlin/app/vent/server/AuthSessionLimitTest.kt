package app.vent.server

import io.zonky.test.db.postgres.embedded.EmbeddedPostgres
import org.flywaydb.core.Flyway
import java.time.Instant
import java.util.UUID
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class AuthSessionLimitTest {
    @Test
    fun sessionLimitRefreshRevocationAndExpiryUseTheSharedRows() {
        EmbeddedPostgres.start().use { postgres ->
            val dataSource = postgres.postgresDatabase
            migrate(dataSource)
            val userId = createUser(dataSource)
            val repository = AuthRepository(dataSource)

            repository.storeRefreshToken(userId, "first-hash")
            repository.storeRefreshToken(userId, "second-hash")
            assertFailsWith<SessionLimitReached> { repository.storeRefreshToken(userId, "third-hash") }

            assertEquals(userId, repository.rotateRefreshToken("first-hash", "rotated-hash"))
            assertEquals(2, activeSessionCount(dataSource, userId))
            assertTrue(repository.revokeRefreshToken(userId, "second-hash"))
            repository.storeRefreshToken(userId, "third-hash")
            assertEquals(2, activeSessionCount(dataSource, userId))

            dataSource.connection.use { connection ->
                connection.prepareStatement(
                    "INSERT INTO refresh_tokens(id,user_id,token_hash,expires_at) VALUES (?::uuid,?::uuid,?,now()-interval '1 minute')",
                ).use {
                    it.setString(1, UUID.randomUUID().toString())
                    it.setString(2, userId)
                    it.setString(3, "expired-hash")
                    it.executeUpdate()
                }
            }
            repository.revokeRefreshToken(userId, "third-hash")
            repository.storeRefreshToken(userId, "fourth-hash")
            assertEquals(2, activeSessionCount(dataSource, userId))
        }
    }

    @Test
    fun concurrentLoginsCannotCreateAThirdActiveSession() {
        EmbeddedPostgres.start().use { postgres ->
            val dataSource = postgres.postgresDatabase
            migrate(dataSource)
            val userId = createUser(dataSource)
            val repository = AuthRepository(dataSource)
            repository.storeRefreshToken(userId, "existing-hash")
            val ready = CountDownLatch(2)
            val start = CountDownLatch(1)
            val workers = Executors.newFixedThreadPool(2)
            try {
                val results = (1..2).map { index ->
                    workers.submit<Boolean> {
                        ready.countDown()
                        start.await()
                        try {
                            repository.storeRefreshToken(userId, "parallel-hash-$index")
                            true
                        } catch (_: SessionLimitReached) {
                            false
                        }
                    }
                }
                ready.await()
                start.countDown()
                assertEquals(1, results.count { it.get() })
                assertEquals(2, activeSessionCount(dataSource, userId))
            } finally {
                workers.shutdownNow()
            }
        }
    }

    private fun migrate(dataSource: javax.sql.DataSource) {
        Flyway.configure().dataSource(dataSource).locations("classpath:db/migration").load().migrate()
    }

    private fun createUser(dataSource: javax.sql.DataSource): String {
        val id = UUID.randomUUID().toString()
        dataSource.connection.use { connection ->
            connection.prepareStatement("INSERT INTO users(id,name,email) VALUES (?::uuid,?,?)").use {
                it.setString(1, id)
                it.setString(2, "Session Test")
                it.setString(3, "$id@example.test")
                it.executeUpdate()
            }
        }
        return id
    }

    private fun activeSessionCount(dataSource: javax.sql.DataSource, userId: String): Int =
        dataSource.connection.use { connection ->
            connection.prepareStatement(
                "SELECT count(*) FROM refresh_tokens WHERE user_id=?::uuid AND revoked_at IS NULL AND expires_at>now()",
            ).use {
                it.setString(1, userId)
                it.executeQuery().use { rows -> rows.next(); rows.getInt(1) }
            }
        }
}
