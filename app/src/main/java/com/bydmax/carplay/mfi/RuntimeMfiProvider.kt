package com.bydmax.carplay.mfi

import android.content.Context
import android.net.Uri
import com.shilapi.xcertplay.mfi.MfiInvalidDataException
import com.shilapi.xcertplay.mfi.RemoteMfiAuthenticationClient
import com.shilapi.xcertplay.orchestration.MfiRuntime
import com.shilapi.xcertplay.orchestration.MfiSession
import com.shilapi.xcertplay.transport.Ch341DeviceMatcher
import com.shilapi.xcertplay.transport.Ch341I2cTransport
import com.shilapi.xcertplay.transport.Ch341UsbSession
import com.shilapi.xcertplay.transport.LinuxI2cTransport
import com.shilapi.xcertplay.transport.UsbDeviceId

/**
 * Unified runtime MFi session factory covering all supported authentication backends:
 * 1. User-selected local `.p7b` + `.pk8` documents via Android `ContentResolver`
 * 2. USB CH341 I2C adapter (`1a86:5512` by default)
 * 3. Direct Linux `/dev/i2c-N` bus node
 * 4. Remote HTTP/HTTPS MFi signing server
 */
object RuntimeMfiProvider {
    /** Creates a [Ch341DeviceMatcher] scoped to the configured VID/PID (`1a86:5512` by default). */
    fun ch341Matcher(config: MfiConfig.UsbCh341 = MfiConfig.UsbCh341()): Ch341DeviceMatcher {
        requireValid(config)
        return Ch341DeviceMatcher(listOf(UsbDeviceId(config.vendorId, config.productId)))
    }

    /** Opens a validated `.p7b` + `.pk8` session directly from `ContentResolver` URIs. */
    fun openLocalDocuments(
        context: Context,
        config: MfiConfig.LocalDocumentFiles,
    ): MfiSession {
        requireValid(config)
        val certUri = Uri.parse(config.certificateUri.trim())
        val keyUri = Uri.parse(config.privateKeyUri.trim())
        val resolver = context.contentResolver
        val client = resolver.openInputStream(certUri)?.use { certStream ->
            resolver.openInputStream(keyUri)?.use { keyStream ->
                LocalDocumentMfiClient.load(certStream, keyStream)
            } ?: throw MfiInvalidDataException("Could not open private key (.pk8) URI")
        } ?: throw MfiInvalidDataException("Could not open certificate (.p7b) URI")
        return MfiSession(client = client, closeable = null)
    }

    /** Wraps an already-claimed [Ch341UsbSession] with `:shared`'s I2C transport and MFi scanner. */
    fun openUsbCh341(session: Ch341UsbSession): MfiSession {
        val transport = Ch341I2cTransport(session)
        return MfiSession(client = MfiRuntime.scan(transport), closeable = session)
    }

    /** Opens a board-provided `/dev/i2c-N` node and probes for an MFi coprocessor. */
    fun openLinuxI2c(config: MfiConfig.LinuxI2c): MfiSession {
        requireValid(config)
        val transport = LinuxI2cTransport.open(config.devicePath.trim())
        return try {
            MfiSession(client = MfiRuntime.scan(transport), closeable = transport)
        } catch (failure: Exception) {
            runCatching { transport.close() }
            throw failure
        }
    }

    /** Builds a remote HTTP/HTTPS MFi signing client reusing `:shared`'s security checks. */
    fun openRemote(config: MfiConfig.RemoteHttp): MfiSession {
        requireValid(config)
        val client = RemoteMfiAuthenticationClient(
            serverAddress = config.serverUrl.trim(),
            token = config.bearerToken?.takeIf { it.isNotEmpty() },
        )
        return MfiSession(client = client, closeable = null)
    }

    private fun requireValid(config: MfiConfig) {
        val result = config.validate()
        if (result is MfiValidationResult.Invalid) {
            throw IllegalArgumentException(result.reason)
        }
    }
}
