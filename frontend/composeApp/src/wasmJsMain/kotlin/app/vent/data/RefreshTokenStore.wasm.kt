package app.vent.data

private object BrowserCookieRefreshTokenStore : RefreshTokenStore {
    override val cookieManaged = true

    override fun read(): String? = null

    override fun write(token: String) = Unit

    override fun clear() = Unit
}

actual fun createRefreshTokenStore(): RefreshTokenStore = BrowserCookieRefreshTokenStore
