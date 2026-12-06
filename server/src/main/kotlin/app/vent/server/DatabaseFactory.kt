package app.vent.server

import com.zaxxer.hikari.HikariConfig
import com.zaxxer.hikari.HikariDataSource
import org.flywaydb.core.Flyway
import org.jetbrains.exposed.v1.jdbc.Database

object DatabaseFactory {
    fun connect(config: AppConfig): HikariDataSource {
        val hikari =
            HikariConfig().apply {
                jdbcUrl = config.databaseUrl
                username = config.databaseUser
                password = config.databasePassword
                driverClassName = "org.postgresql.Driver"
                maximumPoolSize = 10
                minimumIdle = 1
                isAutoCommit = false
                transactionIsolation = "TRANSACTION_READ_COMMITTED"
                validate()
            }
        return HikariDataSource(hikari).also { dataSource ->
            dataSource.connection.use { connection ->
                connection.prepareStatement("SELECT to_regclass('public.event_tickets')").use { statement ->
                    statement.executeQuery().use { result ->
                        result.next()
                        check(result.getString(1) == null) {
                            "Ticket schema detected. This legacy Ktor runtime must not write ticket bookings; run Flask."
                        }
                    }
                }
            }
            Flyway
                .configure()
                .dataSource(dataSource)
                .locations("classpath:db/migration")
                .target("5") // Legacy runtime must never apply the ticket booking switch.
                .load()
                .migrate()
            Database.connect(dataSource)
        }
    }
}
