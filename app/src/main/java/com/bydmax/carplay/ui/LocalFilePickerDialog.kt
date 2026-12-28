package com.bydmax.carplay.ui

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Environment
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import java.io.File
import java.util.Locale

/** Pure helpers shared with unit tests. */
object FilePickerHelper {
    private val KNOWN_NON_DOCUMENT_PACKAGES = setOf(
        "com.byd.auto_photo",
        "com.byd.bluetoothcall",
    )

    /**
     * Returns false when an activity package is a known gallery/contacts handler that
     * hijacks `ACTION_OPEN_DOCUMENT` wildcard intents on head units without `DocumentsUI` (such as BYD DiLink 3.0).
     */
    fun isRealDocumentPickerPackage(packageName: String): Boolean {
        val pkg = packageName.trim().lowercase(Locale.ROOT)
        if (pkg.isEmpty() || pkg in KNOWN_NON_DOCUMENT_PACKAGES) return false
        if (pkg.contains("auto_photo") || pkg.contains("gallery") || pkg.contains("contacts")) {
            return false
        }
        return true
    }

    /** True only when the device has a genuine file/document picker for `ACTION_OPEN_DOCUMENT`. */
    fun hasRealDocumentPicker(context: Context): Boolean {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "*/*"
        }
        @Suppress("DEPRECATION")
        val handlers = runCatching {
            context.packageManager.queryIntentActivities(intent, PackageManager.MATCH_DEFAULT_ONLY)
        }.getOrDefault(emptyList())
        return handlers.any { info ->
            val pkg = info.activityInfo?.packageName ?: return@any false
            isRealDocumentPickerPackage(pkg)
        }
    }

    /** Filters out macOS metadata files (`._*`, `__MACOSX`) and keeps folders plus matching files. */
    fun isVisibleEntryName(name: String, isDirectory: Boolean, requiredExtension: String): Boolean {
        if (name.startsWith("._") || name == "__MACOSX" || name == ".DS_Store") return false
        if (isDirectory) return !name.startsWith(".")
        val ext = requiredExtension.trim().lowercase(Locale.ROOT)
        if (ext.isEmpty()) return true
        return name.lowercase(Locale.ROOT).endsWith(".$ext")
    }

    fun listEntries(dir: File, requiredExtension: String): List<File> {
        val raw = runCatching { dir.listFiles()?.toList().orEmpty() }.getOrDefault(emptyList())
        return raw
            .filter { isVisibleEntryName(it.name, it.isDirectory, requiredExtension) }
            .sortedWith(compareByDescending<File> { it.isDirectory }.thenBy { it.name.lowercase(Locale.ROOT) })
    }

    /** Converts a chosen [File] to a `content://` URI scoped to our non-exported FileProvider. */
    fun toContentUri(context: Context, file: File): Uri =
        FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)

    /** Extracts a friendly display filename from a `content://` URI string. */
    fun displayNameFromUri(uriString: String): String {
        val decoded = runCatching { Uri.decode(uriString) }.getOrDefault(uriString)
        return decoded.substringAfterLast('/').substringAfterLast(':').ifBlank { uriString }
    }
}

/**
 * Built-in Compose file browser fallback for head units (like BYD DiLink 3.0) where
 * stock `DocumentsUI` is missing and `ACTION_OPEN_DOCUMENT` opens the Photo gallery instead.
 */
@Composable
fun LocalFilePickerDialog(
    title: String,
    requiredExtension: String,
    permissionMissing: Boolean,
    onRequestPermission: () -> Unit,
    onFileSelected: (Uri) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val storageRoot = remember { Environment.getExternalStorageDirectory() }
    val downloadRoot = remember {
        @Suppress("DEPRECATION")
        Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
    }
    var currentDir by remember {
        mutableStateOf(if (downloadRoot.isDirectory) downloadRoot else storageRoot)
    }
    var showAllFiles by remember { mutableStateOf(false) }

    val entries = remember(currentDir, showAllFiles, requiredExtension, permissionMissing) {
        if (permissionMissing) emptyList()
        else FilePickerHelper.listEntries(currentDir, if (showAllFiles) "" else requiredExtension)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (permissionMissing) {
                    Text(
                        "Conceda permissão de leitura do armazenamento para navegar pelos arquivos .$requiredExtension.",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    OutlinedButton(
                        onClick = onRequestPermission,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                    ) {
                        Text("Permitir leitura de arquivos")
                    }
                } else {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = currentDir.absolutePath == downloadRoot.absolutePath,
                            onClick = { if (downloadRoot.isDirectory) currentDir = downloadRoot },
                            label = { Text("Download") },
                        )
                        FilterChip(
                            selected = currentDir.absolutePath == storageRoot.absolutePath,
                            onClick = { currentDir = storageRoot },
                            label = { Text("Armazenamento") },
                        )
                        FilterChip(
                            selected = showAllFiles,
                            onClick = { showAllFiles = !showAllFiles },
                            label = { Text(if (showAllFiles) "Todos" else ".$requiredExtension") },
                        )
                    }
                    Text(
                        text = currentDir.absolutePath,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    val parent = currentDir.parentFile
                    if (parent != null && currentDir.absolutePath != storageRoot.absolutePath &&
                        currentDir.absolutePath.startsWith(storageRoot.absolutePath)
                    ) {
                        OutlinedButton(
                            onClick = { currentDir = parent },
                            modifier = Modifier.fillMaxWidth().heightIn(min = 44.dp),
                        ) {
                            Text("↑ Voltar para ${parent.name.ifBlank { "/" }}")
                        }
                    }

                    if (entries.isEmpty()) {
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = if (showAllFiles) {
                                "Pasta vazia ou sem permissão de leitura."
                            } else {
                                "Nenhum arquivo .$requiredExtension nesta pasta. Toque em \"Todos\" ou navegue até a pasta correta."
                            },
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    } else {
                        LazyColumn(
                            modifier = Modifier.fillMaxWidth().heightIn(max = 260.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            items(entries, key = { it.absolutePath }) { entry ->
                                Card(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            if (entry.isDirectory) {
                                                currentDir = entry
                                            } else {
                                                runCatching { FilePickerHelper.toContentUri(context, entry) }
                                                    .onSuccess(onFileSelected)
                                            }
                                        },
                                    colors = CardDefaults.cardColors(containerColor = CarPlayColors.SurfaceElevated),
                                    border = BorderStroke(1.dp, CarPlayColors.Border),
                                    shape = RoundedCornerShape(8.dp),
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(
                                            text = if (entry.isDirectory) "📁 ${entry.name}" else "📄 ${entry.name}",
                                            style = MaterialTheme.typography.bodyLarge,
                                            fontWeight = if (entry.isDirectory) FontWeight.SemiBold else FontWeight.Normal,
                                            modifier = Modifier.weight(1f),
                                        )
                                        if (!entry.isDirectory) {
                                            Text(
                                                text = "${entry.length()} B",
                                                style = MaterialTheme.typography.bodyMedium,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Fechar") }
        },
    )
}
