package com.example.usb

import android.net.Uri
import java.util.Locale

enum class UsbTab {
    DEVICES,
    FILES,
    WINDOWS_EXE,
}

data class UsbDeviceRecord(
    val id: String,
    val modelName: String,
    val manufacturer: String,
    val vendorIdHex: String,
    val productIdHex: String,
    val deviceClassLabel: String,
    val interfaceCount: Int,
    val devicePath: String,
)

data class StorageVolumeInfo(
    val id: String,
    val label: String,
    val isRemovable: Boolean,
    val isPrimary: Boolean,
    val state: String,
    val path: String?,
    val totalBytes: Long,
    val usedBytes: Long,
    val freeBytes: Long,
) {
    val usedPercent: Float
        get() = if (totalBytes > 0L) (usedBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f) else 0f
}

data class SafFileItem(
    val documentId: String,
    val uri: Uri,
    val name: String,
    val mimeType: String,
    val sizeBytes: Long,
    val lastModifiedMillis: Long,
    val isDirectory: Boolean,
)

data class UsbPopupToast(
    val title: String,
    val modelName: String,
    val isConnected: Boolean,
    val timestampMillis: Long,
)

data class UsbEventLog(
    val id: Long,
    val title: String,
    val detail: String,
    val isConnectedEvent: Boolean,
    val timeText: String,
)

data class UsbUiState(
    val selectedTab: UsbTab = UsbTab.DEVICES,
    val usbDevices: List<UsbDeviceRecord> = emptyList(),
    val storageVolumes: List<StorageVolumeInfo> = emptyList(),
    val ttsEnabled: Boolean = true,
    val isTtsReady: Boolean = false,
    val hasUzbekVoice: Boolean = false,
    val lastSpokenMessage: String = "",
    val popupToast: UsbPopupToast? = null,
    val eventLogs: List<UsbEventLog> = emptyList(),
    val selectedTreeUri: Uri? = null,
    val folderStack: List<Pair<String, String>> = emptyList(),
    val safFiles: List<SafFileItem> = emptyList(),
    val isLoadingFiles: Boolean = false,
    val fileErrorMessage: String? = null,
) {
    val hasConnectedUsb: Boolean
        get() = usbDevices.isNotEmpty() || storageVolumes.any { it.isRemovable }
}

fun formatStorageGbMb(bytes: Long): String {
    if (bytes <= 0L) return "0 MB"
    val mb = bytes / (1024.0 * 1024.0)
    val gb = bytes / (1024.0 * 1024.0 * 1024.0)
    return if (gb >= 1.0) {
        String.format(Locale.US, "%.2f GB (%.0f MB)", gb, mb)
    } else {
        String.format(Locale.US, "%.1f MB", mb)
    }
}

fun formatFileSizeShort(bytes: Long): String {
    if (bytes < 1024L) return "$bytes B"
    val kb = bytes / 1024.0
    if (kb < 1024.0) return String.format(Locale.US, "%.1f KB", kb)
    val mb = kb / 1024.0
    if (mb < 1024.0) return String.format(Locale.US, "%.1f MB", mb)
    val gb = mb / 1024.0
    return String.format(Locale.US, "%.2f GB", gb)
}
