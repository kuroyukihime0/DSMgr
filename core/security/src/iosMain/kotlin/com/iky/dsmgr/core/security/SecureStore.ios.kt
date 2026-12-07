package com.iky.dsmgr.core.security

import kotlinx.cinterop.COpaquePointer
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.alloc
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.value
import platform.CoreFoundation.CFDictionaryCreateMutable
import platform.CoreFoundation.CFDictionarySetValue
import platform.CoreFoundation.CFMutableDictionaryRef
import platform.CoreFoundation.CFRelease
import platform.CoreFoundation.CFTypeRefVar
import platform.CoreFoundation.kCFBooleanTrue
import platform.CoreFoundation.kCFTypeDictionaryKeyCallBacks
import platform.CoreFoundation.kCFTypeDictionaryValueCallBacks
import platform.Foundation.CFBridgingRelease
import platform.Foundation.CFBridgingRetain
import platform.Foundation.NSData
import platform.Foundation.NSString
import platform.Foundation.NSUTF8StringEncoding
import platform.Foundation.create
import platform.Foundation.dataUsingEncoding
import platform.Security.SecItemAdd
import platform.Security.SecItemCopyMatching
import platform.Security.SecItemDelete
import platform.Security.SecItemUpdate
import platform.Security.errSecDuplicateItem
import platform.Security.errSecItemNotFound
import platform.Security.errSecSuccess
import platform.Security.kSecAttrAccessible
import platform.Security.kSecAttrAccessibleAfterFirstUnlockThisDeviceOnly
import platform.Security.kSecAttrAccount
import platform.Security.kSecAttrService
import platform.Security.kSecClass
import platform.Security.kSecClassGenericPassword
import platform.Security.kSecMatchLimit
import platform.Security.kSecMatchLimitOne
import platform.Security.kSecReturnData
import platform.Security.kSecValueData

@OptIn(ExperimentalForeignApi::class)
private class IosKeychainKeyValueStore : KeyValueStore {

    override fun getString(key: String): String? = memScoped {
        val serviceRef = CFBridgingRetain(SERVICE_NAME)
        val accountRef = CFBridgingRetain(key)
        val query = createBaseQuery(serviceRef, accountRef)
        CFDictionarySetValue(query, kSecReturnData, kCFBooleanTrue)
        CFDictionarySetValue(query, kSecMatchLimit, kSecMatchLimitOne)
        try {
            val resultRef = alloc<CFTypeRefVar>()
            val status = SecItemCopyMatching(query, resultRef.ptr)
            if (status != errSecSuccess) return@memScoped null
            val data = CFBridgingRelease(resultRef.value) as? NSData ?: return@memScoped null
            NSString.create(data = data, encoding = NSUTF8StringEncoding)?.toString()
        } finally {
            CFRelease(query)
            CFBridgingRelease(serviceRef)
            CFBridgingRelease(accountRef)
        }
    }

    override fun putString(key: String, value: String) {
        val nsString = NSString.create(string = value)
        val data = nsString.dataUsingEncoding(NSUTF8StringEncoding) ?: return
        val serviceRef = CFBridgingRetain(SERVICE_NAME)
        val accountRef = CFBridgingRetain(key)
        val dataRef = CFBridgingRetain(data)
        val query = createBaseQuery(serviceRef, accountRef)
        val updateAttrs = CFDictionaryCreateMutable(
            null,
            0,
            kCFTypeDictionaryKeyCallBacks.ptr,
            kCFTypeDictionaryValueCallBacks.ptr,
        )!!
        CFDictionarySetValue(updateAttrs, kSecValueData, dataRef)
        CFDictionarySetValue(updateAttrs, kSecAttrAccessible, kSecAttrAccessibleAfterFirstUnlockThisDeviceOnly)
        try {
            val updateStatus = SecItemUpdate(query, updateAttrs)
            if (updateStatus == errSecItemNotFound) {
                CFDictionarySetValue(query, kSecValueData, dataRef)
                CFDictionarySetValue(query, kSecAttrAccessible, kSecAttrAccessibleAfterFirstUnlockThisDeviceOnly)
                val addStatus = SecItemAdd(query, null)
                if (addStatus == errSecDuplicateItem) {
                    val deleteQuery = createBaseQuery(serviceRef, accountRef)
                    try {
                        SecItemDelete(deleteQuery)
                    } finally {
                        CFRelease(deleteQuery)
                    }
                    SecItemAdd(query, null)
                }
            }
        } finally {
            CFRelease(updateAttrs)
            CFRelease(query)
            CFBridgingRelease(serviceRef)
            CFBridgingRelease(accountRef)
            CFBridgingRelease(dataRef)
        }
    }

    override fun remove(key: String) {
        val serviceRef = CFBridgingRetain(SERVICE_NAME)
        val accountRef = CFBridgingRetain(key)
        val query = createBaseQuery(serviceRef, accountRef)
        try {
            SecItemDelete(query)
        } finally {
            CFRelease(query)
            CFBridgingRelease(serviceRef)
            CFBridgingRelease(accountRef)
        }
    }

    private fun createBaseQuery(
        serviceRef: COpaquePointer?,
        accountRef: COpaquePointer?,
    ): CFMutableDictionaryRef {
        val dict = CFDictionaryCreateMutable(
            null,
            0,
            kCFTypeDictionaryKeyCallBacks.ptr,
            kCFTypeDictionaryValueCallBacks.ptr,
        )!!
        CFDictionarySetValue(dict, kSecClass, kSecClassGenericPassword)
        CFDictionarySetValue(dict, kSecAttrService, serviceRef)
        CFDictionarySetValue(dict, kSecAttrAccount, accountRef)
        return dict
    }

    companion object {
        private const val SERVICE_NAME = "com.iky.dsmgr.vault"
    }
}

actual fun createSecureKeyValueStore(): KeyValueStore = IosKeychainKeyValueStore()
