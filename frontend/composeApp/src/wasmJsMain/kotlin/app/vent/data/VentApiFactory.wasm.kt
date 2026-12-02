package app.vent.data

import io.ktor.client.HttpClient
import io.ktor.client.engine.js.Js
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.serialization.kotlinx.json.json
import kotlinx.serialization.json.Json
import org.w3c.fetch.RequestCredentials

actual fun createVentApi(): VentApi =
    VentApiClient(
        CONFIGURED_BACKEND_URL.ifBlank { "https://vent-zeta-dun.vercel.app" },
        createRefreshTokenStore(),
        HttpClient(Js) {
            install(ContentNegotiation) {
                json(Json { ignoreUnknownKeys = false; explicitNulls = false })
            }
            engine { configureRequest { credentials = RequestCredentials.INCLUDE } }
        },
    )
