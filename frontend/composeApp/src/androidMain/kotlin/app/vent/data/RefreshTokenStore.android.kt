package app.vent.data

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

private const val KEY_ALIAS = "vent.refresh-token.key"
private const val PREFS_NAME = "vent.auth.secure"
private const val TOKEN_KEY = "refresh_token"

private object AndroidSessionContext {
    var application: Context? = null
}

fun initializeVentSessionStorage(context: Context) {
    AndroidSessionContext.application = context.applicationContext
}

private class AndroidRefreshTokenStore(context: Context) : RefreshTokenStore {
    private val preferences = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    override fun read(): String? = runCatching {
        val encoded = preferences.getString(TOKEN_KEY, null) ?: return null
        val encrypted = Base64.decode(encoded, Base64.NO_WRAP)
        require(encrypted.size > IV_LENGTH)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(TAG_BITS, encrypted.copyOfRange(0, IV_LENGTH)))
        String(cipher.doFinal(encrypted.copyOfRange(IV_LENGTH, encrypted.size)), Charsets.UTF_8)
    }.getOrElse {
        preferences.edit().remove(TOKEN_KEY).apply()
        null
    }

    override fun write(token: String) {
        require(token.length in 43..128)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, key())
        val encrypted = cipher.iv + cipher.doFinal(token.toByteArray(Charsets.UTF_8))
        check(preferences.edit().putString(TOKEN_KEY, Base64.encodeToString(encrypted, Base64.NO_WRAP)).commit())
    }

    override fun clear() {
        preferences.edit().remove(TOKEN_KEY).apply()
    }

    private fun key(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        (keyStore.getKey(KEY_ALIAS, null) as? SecretKey)?.let { return it }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        generator.init(
            KeyGenParameterSpec.Builder(
                KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
            ).setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setRandomizedEncryptionRequired(true)
                .build(),
        )
        return generator.generateKey()
    }

    private companion object {
        const val ANDROID_KEYSTORE = "AndroidKeyStore"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val IV_LENGTH = 12
        const val TAG_BITS = 128
    }
}

actual fun createRefreshTokenStore(): RefreshTokenStore =
    AndroidRefreshTokenStore(checkNotNull(AndroidSessionContext.application) { "Initialize Vent session storage in MainActivity." })
