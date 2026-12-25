package com.bydmax.carplay.ipc

import android.content.Context
import android.content.pm.PackageManager
import android.content.pm.Signature
import android.os.Binder
import android.os.Build
import android.os.Process
import java.security.MessageDigest

/**
 * Defense-in-depth caller signature validator for `CarPlayBridgeService`.
 *
 * Verifies that `Binder.getCallingUid()` belongs to the same signing certificate SHA-256
 * as this app (`GET_SIGNING_CERTIFICATES` on API 28+, fallback `GET_SIGNATURES` on API 24–27).
 */
class CallerSignatureVerifier(
    private val context: Context,
) {
    private val ownDigests: Set<String> by lazy {
        signingSha256Digests(context.packageName)
    }

    /** Throws [SecurityException] when the active Binder caller does not share our signature. */
    fun enforceCallerAuthorized() {
        val callingUid = Binder.getCallingUid()
        if (!isUidAuthorized(callingUid)) {
            throw SecurityException("Caller UID $callingUid is not signed with the authorized BYD Max key")
        }
    }

    fun isUidAuthorized(callingUid: Int): Boolean {
        if (callingUid == Process.myUid()) return true
        if (ownDigests.isEmpty()) return false
        val packages = context.packageManager.getPackagesForUid(callingUid) ?: return false
        return packages.any { pkg ->
            val callerDigests = signingSha256Digests(pkg)
            hasMatchingDigest(ownDigests, callerDigests)
        }
    }

    @Suppress("DEPRECATION")
    private fun signingSha256Digests(packageName: String): Set<String> = runCatching {
        val pm = context.packageManager
        val signatures: Array<Signature> = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val info = pm.getPackageInfo(packageName, PackageManager.GET_SIGNING_CERTIFICATES)
            val signingInfo = info.signingInfo ?: return@runCatching emptySet()
            if (signingInfo.hasMultipleSigners()) {
                signingInfo.apkContentsSigners
            } else {
                signingInfo.signingCertificateHistory
            }
        } else {
            val info = pm.getPackageInfo(packageName, PackageManager.GET_SIGNATURES)
            info.signatures ?: emptyArray()
        }
        signatures.map { sha256Hex(it.toByteArray()) }.toSet()
    }.getOrDefault(emptySet())

    companion object {
        /** Pure helper returning true only when both sets are non-empty and share at least one SHA-256 digest. */
        fun hasMatchingDigest(expectedDigests: Set<String>, callerDigests: Set<String>): Boolean {
            if (expectedDigests.isEmpty() || callerDigests.isEmpty()) return false
            return expectedDigests.any { it in callerDigests }
        }

        /** Pure helper checking a single SHA-256 digest pair in constant-time style. */
        fun matchesDigest(expectedHex: String, actualHex: String): Boolean {
            val a = expectedHex.trim().lowercase()
            val b = actualHex.trim().lowercase()
            if (a.length != 64 || b.length != 64) return false
            return MessageDigest.isEqual(a.toByteArray(), b.toByteArray())
        }

        fun sha256Hex(bytes: ByteArray): String =
            MessageDigest.getInstance("SHA-256").digest(bytes)
                .joinToString("") { "%02x".format(it.toInt() and 0xFF) }
    }
}
