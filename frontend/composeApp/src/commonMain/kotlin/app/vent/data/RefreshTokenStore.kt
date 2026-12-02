package app.vent.data

interface RefreshTokenStore {
    val cookieManaged: Boolean get() = false

    fun read(): String?

    fun write(token: String)

    fun clear()
}

expect fun createRefreshTokenStore(): RefreshTokenStore
