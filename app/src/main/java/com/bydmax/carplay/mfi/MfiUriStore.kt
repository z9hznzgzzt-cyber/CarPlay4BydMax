package com.bydmax.carplay.mfi

import android.content.Context
import android.content.Intent
import android.net.Uri

/**
 * Stores non-secret MFi runtime configuration references in private `SharedPreferences`.
 *
 * For [MfiBackend.LOCAL_DOCUMENT_FILES], ONLY the Android document picker `content://` URIs are
 * stored (alongside persistable read permissions). Raw `.p7b` or `.pk8` key bytes are **never**
 * copied into `SharedPreferences`.
 */
object MfiUriStore {
    private const val PREFS_NAME = "bydmax_mfi_config"
    private const val KEY_BACKEND = "backend"
    private const val KEY_CERT_URI = "local_cert_uri"
    private const val KEY_PRIVATE_KEY_URI = "local_private_key_uri"
    private const val KEY_CH341_VID = "ch341_vendor_id"
    private const val KEY_CH341_PID = "ch341_product_id"
    private const val KEY_I2C_PATH = "i2c_device_path"
    private const val KEY_REMOTE_URL = "remote_server_url"

    fun loadBackend(context: Context): MfiBackend {
        val raw = prefs(context).getString(KEY_BACKEND, null)
        return MfiBackend.entries.firstOrNull { it.name == raw } ?: MfiBackend.USB_CH341
    }

    fun saveBackend(context: Context, backend: MfiBackend) {
        prefs(context).edit().putString(KEY_BACKEND, backend.name).apply()
    }

    /**
     * Persists the selected `.p7b` / `.pk8` document URIs after attempting to take persistable
     * read permission on each URI. Never reads or stores document contents in SharedPreferences.
     */
    fun saveLocalDocuments(
        context: Context,
        certificateUri: Uri,
        privateKeyUri: Uri,
    ) {
        val candidate = MfiConfig.LocalDocumentFiles(
            certificateUri = certificateUri.toString(),
            privateKeyUri = privateKeyUri.toString(),
        )
        val validation = candidate.validate()
        require(validation is MfiValidationResult.Valid) {
            (validation as MfiValidationResult.Invalid).reason
        }
        takePersistableReadPermission(context, certificateUri)
        takePersistableReadPermission(context, privateKeyUri)
        prefs(context).edit()
            .putString(KEY_BACKEND, MfiBackend.LOCAL_DOCUMENT_FILES.name)
            .putString(KEY_CERT_URI, candidate.certificateUri)
            .putString(KEY_PRIVATE_KEY_URI, candidate.privateKeyUri)
            .apply()
    }

    fun clearLocalDocuments(context: Context) {
        prefs(context).edit()
            .remove(KEY_CERT_URI)
            .remove(KEY_PRIVATE_KEY_URI)
            .apply()
    }

    fun saveUsbCh341(
        context: Context,
        vendorId: Int = MfiConfig.UsbCh341.DEFAULT_VENDOR_ID,
        productId: Int = MfiConfig.UsbCh341.DEFAULT_PRODUCT_ID,
    ) {
        val candidate = MfiConfig.UsbCh341(vendorId, productId)
        val validation = candidate.validate()
        require(validation is MfiValidationResult.Valid) {
            (validation as MfiValidationResult.Invalid).reason
        }
        prefs(context).edit()
            .putString(KEY_BACKEND, MfiBackend.USB_CH341.name)
            .putInt(KEY_CH341_VID, vendorId)
            .putInt(KEY_CH341_PID, productId)
            .apply()
    }

    fun saveLinuxI2c(
        context: Context,
        devicePath: String = MfiConfig.LinuxI2c.DEFAULT_DEVICE_PATH,
    ) {
        val candidate = MfiConfig.LinuxI2c(devicePath.trim())
        val validation = candidate.validate()
        require(validation is MfiValidationResult.Valid) {
            (validation as MfiValidationResult.Invalid).reason
        }
        prefs(context).edit()
            .putString(KEY_BACKEND, MfiBackend.LINUX_I2C.name)
            .putString(KEY_I2C_PATH, candidate.devicePath)
            .apply()
    }

    fun saveRemoteServerUrl(context: Context, serverUrl: String) {
        val candidate = MfiConfig.RemoteHttp(serverUrl = serverUrl.trim())
        val validation = candidate.validate()
        require(validation is MfiValidationResult.Valid) {
            (validation as MfiValidationResult.Invalid).reason
        }
        prefs(context).edit()
            .putString(KEY_BACKEND, MfiBackend.REMOTE_HTTP.name)
            .putString(KEY_REMOTE_URL, candidate.serverUrl)
            .apply()
    }

    /** Reconstructs the active [MfiConfig] from persisted non-secret references. */
    fun loadConfig(context: Context, remoteBearerToken: String? = null): MfiConfig {
        val p = prefs(context)
        return when (loadBackend(context)) {
            MfiBackend.LOCAL_DOCUMENT_FILES -> MfiConfig.LocalDocumentFiles(
                certificateUri = p.getString(KEY_CERT_URI, "").orEmpty(),
                privateKeyUri = p.getString(KEY_PRIVATE_KEY_URI, "").orEmpty(),
            )
            MfiBackend.USB_CH341 -> MfiConfig.UsbCh341(
                vendorId = p.getInt(KEY_CH341_VID, MfiConfig.UsbCh341.DEFAULT_VENDOR_ID),
                productId = p.getInt(KEY_CH341_PID, MfiConfig.UsbCh341.DEFAULT_PRODUCT_ID),
            )
            MfiBackend.LINUX_I2C -> MfiConfig.LinuxI2c(
                devicePath = p.getString(KEY_I2C_PATH, MfiConfig.LinuxI2c.DEFAULT_DEVICE_PATH)
                    .orEmpty(),
            )
            MfiBackend.REMOTE_HTTP -> MfiConfig.RemoteHttp(
                serverUrl = p.getString(KEY_REMOTE_URL, "").orEmpty(),
                bearerToken = remoteBearerToken,
            )
        }
    }

    private fun takePersistableReadPermission(context: Context, uri: Uri) {
        runCatching {
            context.contentResolver.takePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION,
            )
        }
    }

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
}
