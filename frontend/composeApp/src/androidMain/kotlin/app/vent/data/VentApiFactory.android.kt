package app.vent.data

actual fun createVentApi(): VentApi =
    VentApiClient(
        CONFIGURED_MOBILE_BACKEND_URL.ifBlank { "https://vent-zeta-dun.vercel.app" },
        createRefreshTokenStore(),
    )
