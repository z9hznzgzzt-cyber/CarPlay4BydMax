package com.bydmax.carplay.session

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.ContextCompat
import com.bydmax.carplay.byd.BydGenerationProfile
import com.bydmax.carplay.mfi.MfiUriStore
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Safe reader for Bluetooth devices paired with the car head unit (API 24–36). */
object PairedDeviceReader {
    data class ReadResult(
        val devices: List<PairedDevice>,
        val permissionMissing: Boolean = false,
        val bluetoothUnavailable: Boolean = false,
    )

    fun hasPermission(context: Context): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) ==
                PackageManager.PERMISSION_GRANTED
        } else {
            true
        }

    @SuppressLint("MissingPermission")
    fun readBonded(context: Context): ReadResult {
        if (!hasPermission(context)) {
            return ReadResult(devices = emptyList(), permissionMissing = true)
        }
        val adapter = runCatching {
            context.getSystemService(BluetoothManager::class.java)?.adapter
        }.getOrNull() ?: runCatching {
            @Suppress("DEPRECATION")
            BluetoothAdapter.getDefaultAdapter()
        }.getOrNull() ?: return ReadResult(devices = emptyList(), bluetoothUnavailable = true)

        return try {
            val bonded = adapter.bondedDevices.orEmpty()
                .mapNotNull { device ->
                    val mac = device.address?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                    val name = runCatching { device.name }.getOrNull().orEmpty().trim()
                    PairedDevice(name = name, mac = mac)
                }
                .sortedWith(compareBy({ it.displayLabel.lowercase(Locale.ROOT) }, { it.mac }))
            ReadResult(devices = bonded)
        } catch (_: SecurityException) {
            ReadResult(devices = emptyList(), permissionMissing = true)
        } catch (_: Exception) {
            ReadResult(devices = emptyList(), bluetoothUnavailable = true)
        }
    }
}

/**
 * Exports a concise, secret-free diagnostic `.txt` report to `Downloads/CarPlay4BydMax/`
 * with fallback to app-private storage. Never writes Wi-Fi passwords, Remote MFi tokens,
 * or `.p7b`/`.pk8` key contents.
 */
object DiagnosticReportExporter {
    fun buildReport(
        context: Context,
        profile: BydGenerationProfile,
        settings: CarPlaySettings,
        session: SessionSnapshot,
        warnings: List<HealthWarning>,
        pairedDevices: List<PairedDevice>,
    ): String = buildString {
        val mfi = MfiUriStore.loadConfig(context)
        val stamp = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())
        appendLine("CarPlay4BydMax Diagnostic Report")
        appendLine("timestamp=$stamp")
        appendLine("androidSdk=${Build.VERSION.SDK_INT} release=${Build.VERSION.RELEASE}")
        appendLine("model=${Build.MODEL} product=${Build.PRODUCT}")
        appendLine("bydGeneration=${profile.generation.name} source=${profile.source.name}")
        appendLine("allowedRoutes=${profile.allowedRoutes.joinToString(",")}")
        appendLine("autoContainerMinDelayMs=${profile.autoContainerMinStepDelayMs}")
        appendLine("sessionState=${session.state.name} detail=${session.statusDetail}")
        appendLine("transportMode=${settings.transportMode.name}")
        appendLine("initialSetupCompleted=${settings.initialSetupCompleted}")
        appendLine("themeMode=${settings.themeMode.name}")
        appendLine("askWhichDevice=${settings.askWhichDevice}")
        appendLine("selectedBtDevice=${settings.targetBtName.ifBlank { settings.targetBtMac }.ifBlank { "none" }}")
        appendLine("pairedDeviceCount=${pairedDevices.size}")
        appendLine("wifiSsidConfigured=${settings.hotspotSsid.isNotBlank()}")
        appendLine("sameLanHostConfigured=${settings.sameLanHost.isNotBlank()}")
        appendLine("mfiBackend=${mfi.backend.name} mfiValid=${mfi.validate().isValid}")
        appendLine("clusterRoute=${settings.selectedClusterRoute.name} shape=${settings.clusterProjectionShape.key}")
        appendLine("weakDeviceMode=${settings.weakDeviceMode} fps=${settings.displayFps} scale=${settings.displayScalePercent}")
        if (warnings.isNotEmpty()) {
            appendLine("warnings:")
            warnings.forEach { appendLine("  - ${it.code.name}: ${it.message}") }
        }
        appendLine("note=Wi-Fi passwords, Remote MFi tokens, and .p7b/.pk8 key bytes are intentionally omitted.")
    }

    /** Saves the report and returns a human-readable saved path. */
    fun save(context: Context, content: String): Result<String> = runCatching {
        val stamp = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date())
        val fileName = "carplay4bydmax-$stamp.txt"

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, fileName)
                put(MediaStore.Downloads.MIME_TYPE, "text/plain")
                put(MediaStore.Downloads.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/CarPlay4BydMax")
            }
            val resolver = context.contentResolver
            val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
            if (uri != null) {
                resolver.openOutputStream(uri)?.use { it.write(content.toByteArray(Charsets.UTF_8)) }
                return@runCatching "Downloads/CarPlay4BydMax/$fileName"
            }
        } else {
            runCatching {
                @Suppress("DEPRECATION")
                val downloads = File(
                    Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
                    "CarPlay4BydMax",
                )
                if (downloads.exists() || downloads.mkdirs()) {
                    val out = File(downloads, fileName)
                    out.writeText(content, Charsets.UTF_8)
                    return@runCatching out.absolutePath
                }
            }
        }

        val fallbackDir = context.getExternalFilesDir(Environment.DIRECTORY_DOCUMENTS) ?: context.filesDir
        val dir = File(fallbackDir, "diagnostics").apply { mkdirs() }
        val file = File(dir, fileName)
        file.writeText(content, Charsets.UTF_8)
        file.absolutePath
    }
}
