package com.bydmax.carplay.mfi

import java.net.InetAddress
import java.net.URI

/** Supported runtime MFi authentication backends. */
enum class MfiBackend {
    /** User-selected DER PKCS#7 (`.p7b`) + unencrypted DER PKCS#8 (`.pk8`) via Android document picker. */
    LOCAL_DOCUMENT_FILES,

    /** USB-to-I2C CH341 adapter (`1a86:5512` by default) connected to an MFi coprocessor. */
    USB_CH341,

    /** Board-provided Linux `/dev/i2c-N` node connected to an MFi coprocessor. */
    LINUX_I2C,

    /** Remote HTTP/HTTPS MFi signing server (ported from `xcertplay 1.4.2` / `DiPlay 0.2.23`). */
    REMOTE_HTTP,
}

/** Validation outcome for [MfiConfig]. */
sealed class MfiValidationResult {
    data object Valid : MfiValidationResult()
    data class Invalid(val reason: String) : MfiValidationResult()

    val isValid: Boolean get() = this is Valid
}

/** Unified, secret-free configuration for runtime MFi authentication. */
sealed class MfiConfig {
    abstract val backend: MfiBackend

    abstract fun validate(): MfiValidationResult

    /**
     * Stores only document URI references (never raw `.p7b` / `.pk8` file bytes).
     * Requires persistable read permission granted by Android's document picker.
     */
    data class LocalDocumentFiles(
        val certificateUri: String,
        val privateKeyUri: String,
    ) : MfiConfig() {
        override val backend: MfiBackend = MfiBackend.LOCAL_DOCUMENT_FILES

        override fun validate(): MfiValidationResult {
            val cert = certificateUri.trim()
            val key = privateKeyUri.trim()
            if (cert.isEmpty()) {
                return MfiValidationResult.Invalid("Certificate (.p7b) URI must not be blank")
            }
            if (key.isEmpty()) {
                return MfiValidationResult.Invalid("Private key (.pk8) URI must not be blank")
            }
            if (!isAllowedDocumentUri(cert)) {
                return MfiValidationResult.Invalid(
                    "Certificate (.p7b) must be a content:// document URI",
                )
            }
            if (!isAllowedDocumentUri(key)) {
                return MfiValidationResult.Invalid(
                    "Private key (.pk8) must be a content:// document URI",
                )
            }
            if (cert == key) {
                return MfiValidationResult.Invalid(
                    "Certificate (.p7b) and private key (.pk8) URIs must be different documents",
                )
            }
            return MfiValidationResult.Valid
        }
    }

    /** USB CH341 adapter configuration. Defaults to the standard `1a86:5512` VID/PID. */
    data class UsbCh341(
        val vendorId: Int = DEFAULT_VENDOR_ID,
        val productId: Int = DEFAULT_PRODUCT_ID,
    ) : MfiConfig() {
        override val backend: MfiBackend = MfiBackend.USB_CH341

        override fun validate(): MfiValidationResult {
            if (vendorId !in 1..0xFFFF) {
                return MfiValidationResult.Invalid("CH341 vendorId must be in 0x0001..0xFFFF")
            }
            if (productId !in 1..0xFFFF) {
                return MfiValidationResult.Invalid("CH341 productId must be in 0x0001..0xFFFF")
            }
            return MfiValidationResult.Valid
        }

        val hexId: String
            get() = "%04x:%04x".format(vendorId and 0xFFFF, productId and 0xFFFF)

        companion object {
            const val DEFAULT_VENDOR_ID: Int = 0x1A86
            const val DEFAULT_PRODUCT_ID: Int = 0x5512
        }
    }

    /** Direct Linux I2C bus path (`/dev/i2c-N`). */
    data class LinuxI2c(
        val devicePath: String = DEFAULT_DEVICE_PATH,
    ) : MfiConfig() {
        override val backend: MfiBackend = MfiBackend.LINUX_I2C

        override fun validate(): MfiValidationResult {
            val path = devicePath.trim()
            if (!I2C_PATH_REGEX.matches(path)) {
                return MfiValidationResult.Invalid("I2C path must match /dev/i2c-N: $path")
            }
            return MfiValidationResult.Valid
        }

        companion object {
            const val DEFAULT_DEVICE_PATH: String = "/dev/i2c-1"
            private val I2C_PATH_REGEX = Regex("^/dev/i2c-[0-9]+$")
        }
    }

    /**
     * Remote HTTP/HTTPS MFi signing server configuration.
     * Requires `https://` for public hosts; allows `http://` only for private LAN / loopback hosts.
     */
    data class RemoteHttp(
        val serverUrl: String,
        val bearerToken: String? = null,
    ) : MfiConfig() {
        override val backend: MfiBackend = MfiBackend.REMOTE_HTTP

        override fun validate(): MfiValidationResult {
            val url = serverUrl.trim().trimEnd('/')
            if (url.isEmpty()) {
                return MfiValidationResult.Invalid("Remote MFi server URL must not be blank")
            }
            val parsed = try {
                URI(url)
            } catch (_: Exception) {
                return MfiValidationResult.Invalid("Remote MFi server URL is malformed")
            }
            val scheme = parsed.scheme?.lowercase()
            if (scheme != "http" && scheme != "https") {
                return MfiValidationResult.Invalid("Remote MFi server URL must use http:// or https://")
            }
            val host = parsed.host?.lowercase()?.takeIf { it.isNotEmpty() }
                ?: return MfiValidationResult.Invalid("Remote MFi server URL is missing a host")
            if (parsed.port != -1 && parsed.port !in 1..65535) {
                return MfiValidationResult.Invalid("Remote MFi server port is out of range")
            }
            if (scheme == "http" && !isPrivateNetworkHost(host)) {
                return MfiValidationResult.Invalid(
                    "Remote MFi server must use https:// unless the host is on a private network",
                )
            }
            if (bearerToken != null && bearerToken.any { it == '\r' || it == '\n' }) {
                return MfiValidationResult.Invalid("Remote MFi bearer token must not contain newlines")
            }
            return MfiValidationResult.Valid
        }
    }

    companion object {
        private val IPV4_LITERAL = Regex("""(0|[1-9]\d{0,2})(\.(0|[1-9]\d{0,2})){3}""")

        private fun isAllowedDocumentUri(value: String): Boolean {
            val parsed = try {
                URI(value)
            } catch (_: Exception) {
                return false
            }
            return parsed.scheme.equals("content", ignoreCase = true) && !parsed.rawSchemeSpecificPart.isNullOrBlank()
        }

        /**
         * Matches DiPlay's `RemoteMfiAuthenticationClient.isPrivateNetworkHost` rule using text
         * inspection only (never performs DNS resolution during validation).
         */
        internal fun isPrivateNetworkHost(host: String): Boolean {
            val normalized = host.lowercase()
            val literal = normalized.startsWith("[") || IPV4_LITERAL.matches(normalized)
            if (!literal) {
                val singleLabel = '.' !in normalized && normalized.any { it.isLetter() } && !normalized.startsWith("0x")
                return normalized == "localhost" || singleLabel || normalized.endsWith(".local")
            }
            val address = runCatching { InetAddress.getByName(normalized) }.getOrNull() ?: return false
            val bytes = address.address
            val carrierGradeNat = bytes.size == 4 &&
                (bytes[0].toInt() and 0xFF) == 100 && (bytes[1].toInt() and 0xC0) == 0x40
            val uniqueLocalV6 = bytes.size == 16 && (bytes[0].toInt() and 0xFE) == 0xFC
            return address.isLoopbackAddress || address.isSiteLocalAddress ||
                address.isLinkLocalAddress || carrierGradeNat || uniqueLocalV6
        }
    }
}
