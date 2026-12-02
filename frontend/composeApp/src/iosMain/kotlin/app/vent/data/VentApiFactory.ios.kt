package app.vent.data

actual fun createVentApi(): VentApi = VentApiClient("https://vent-zeta-dun.vercel.app", createRefreshTokenStore())
