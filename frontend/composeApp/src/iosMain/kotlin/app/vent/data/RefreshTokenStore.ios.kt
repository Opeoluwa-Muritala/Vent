package app.vent.data

import kotlinx.cinterop.CFTypeRefVar
import kotlinx.cinterop.alloc
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import platform.CoreFoundation.CFDictionaryRef
import platform.Foundation.NSData
import platform.Foundation.NSMutableDictionary
import platform.Foundation.NSString
import platform.Foundation.NSUTF8StringEncoding
import platform.Foundation.create
import platform.Security.SecItemAdd
import platform.Security.SecItemCopyMatching
import platform.Security.SecItemDelete
import platform.Security.errSecSuccess
import platform.Security.kSecAttrAccount
import platform.Security.kSecAttrAccessible
import platform.Security.kSecAttrAccessibleAfterFirstUnlockThisDeviceOnly
import platform.Security.kSecAttrService
import platform.Security.kSecClass
import platform.Security.kSecClassGenericPassword
import platform.Security.kSecMatchLimit
import platform.Security.kSecMatchLimitOne
import platform.Security.kSecReturnData
import platform.Security.kSecValueData

private const val SESSION_SERVICE = "app.vent.authentication"
private const val SESSION_ACCOUNT = "refresh-token"

private class IosRefreshTokenStore : RefreshTokenStore {
    override fun read(): String? = memScoped {
        val result = alloc<CFTypeRefVar>()
        if (SecItemCopyMatching(query(returnData = true) as CFDictionaryRef, result.ptr) != errSecSuccess) return null
        val data = result.value as? NSData ?: return null
        NSString.create(data = data, encoding = NSUTF8StringEncoding) as? String
    }

    override fun write(token: String) {
        require(token.length in 43..128)
        clear()
        val data = (token as NSString).dataUsingEncoding(NSUTF8StringEncoding) ?: error("Could not encode refresh token")
        val item = query().apply {
            setObject(data, forKey = kSecValueData)
            setObject(kSecAttrAccessibleAfterFirstUnlockThisDeviceOnly, forKey = kSecAttrAccessible)
        }
        check(SecItemAdd(item as CFDictionaryRef, null) == errSecSuccess) { "Could not persist refresh token in Keychain" }
    }

    override fun clear() {
        SecItemDelete(query() as CFDictionaryRef)
    }

    private fun query(returnData: Boolean = false) = NSMutableDictionary().apply {
        setObject(kSecClassGenericPassword, forKey = kSecClass)
        setObject(SESSION_SERVICE, forKey = kSecAttrService)
        setObject(SESSION_ACCOUNT, forKey = kSecAttrAccount)
        if (returnData) {
            setObject(true, forKey = kSecReturnData)
            setObject(kSecMatchLimitOne, forKey = kSecMatchLimit)
        }
    }
}

actual fun createRefreshTokenStore(): RefreshTokenStore = IosRefreshTokenStore()
