package com.example.usb

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.usb.UsbConstants
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbManager
import android.media.AudioManager
import android.media.ToneGenerator
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.os.storage.StorageManager
import android.provider.DocumentsContract
import android.speech.tts.TextToSpeech
import androidx.core.content.ContextCompat
import java.io.File
import java.util.Locale

class UsbMonitorController(
    private val context: Context,
    private val onUsbEvent: (attached: Boolean, deviceName: String) -> Unit,
    private val onTtsStatusChanged: (ready: Boolean, uzbekSupported: Boolean) -> Unit,
) {
    private val usbManager = context.getSystemService(Context.USB_SERVICE) as UsbManager
    private val storageManager = context.getSystemService(Context.STORAGE_SERVICE) as StorageManager

    private var textToSpeech: TextToSpeech? = null
    private var isTtsInitialized = false
    private var isReceiverRegistered = false

    private val usbReceiver = object : BroadcastReceiver() {
        override fun onReceive(ctx: Context?, intent: Intent?) {
            if (intent == null) return
            when (intent.action) {
                UsbManager.ACTION_USB_DEVICE_ATTACHED -> {
                    val device = getParcelableDevice(intent)
                    val label = resolveDeviceLabel(device)
                    onUsbEvent(true, label)
                }
                UsbManager.ACTION_USB_DEVICE_DETACHED -> {
                    val device = getParcelableDevice(intent)
                    val label = resolveDeviceLabel(device)
                    onUsbEvent(false, label)
                }
                Intent.ACTION_MEDIA_MOUNTED -> {
                    onUsbEvent(true, "USB Xotira")
                }
                Intent.ACTION_MEDIA_UNMOUNTED,
                Intent.ACTION_MEDIA_EJECT -> {
                    onUsbEvent(false, "USB Xotira")
                }
            }
        }
    }

    fun start() {
        initTts()
        if (!isReceiverRegistered) {
            val usbFilter = IntentFilter().apply {
                addAction(UsbManager.ACTION_USB_DEVICE_ATTACHED)
                addAction(UsbManager.ACTION_USB_DEVICE_DETACHED)
            }
            ContextCompat.registerReceiver(
                context,
                usbReceiver,
                usbFilter,
                ContextCompat.RECEIVER_EXPORTED,
            )

            val mediaFilter = IntentFilter().apply {
                addAction(Intent.ACTION_MEDIA_MOUNTED)
                addAction(Intent.ACTION_MEDIA_UNMOUNTED)
                addAction(Intent.ACTION_MEDIA_EJECT)
                addDataScheme("file")
            }
            ContextCompat.registerReceiver(
                context,
                usbReceiver,
                mediaFilter,
                ContextCompat.RECEIVER_EXPORTED,
            )
            isReceiverRegistered = true
        }
    }

    fun stop() {
        if (isReceiverRegistered) {
            runCatching { context.unregisterReceiver(usbReceiver) }
            isReceiverRegistered = false
        }
        textToSpeech?.stop()
        textToSpeech?.shutdown()
        textToSpeech = null
        isTtsInitialized = false
    }

    private fun initTts() {
        textToSpeech = TextToSpeech(context.applicationContext) { status ->
            if (status == TextToSpeech.SUCCESS) {
                isTtsInitialized = true
                val uzLocale = Locale("uz", "UZ")
                val availability = textToSpeech?.isLanguageAvailable(uzLocale) ?: TextToSpeech.LANG_NOT_SUPPORTED
                val uzbekSupported = availability >= TextToSpeech.LANG_AVAILABLE
                if (uzbekSupported) {
                    textToSpeech?.language = uzLocale
                }
                textToSpeech?.setSpeechRate(0.95f)
                onTtsStatusChanged(true, uzbekSupported)
            } else {
                isTtsInitialized = false
                onTtsStatusChanged(false, false)
            }
        }
    }

    fun playChimeAndSpeak(message: String, playChime: Boolean = true) {
        if (playChime) {
            runCatching {
                val toneGen = ToneGenerator(AudioManager.STREAM_NOTIFICATION, 85)
                toneGen.startTone(ToneGenerator.TONE_PROP_BEEP2, 180)
            }
        }
        if (isTtsInitialized) {
            textToSpeech?.speak(message, TextToSpeech.QUEUE_FLUSH, null, "usb_mgr_${System.currentTimeMillis()}")
        }
    }

    fun scanUsbDevices(): List<UsbDeviceRecord> {
        return usbManager.deviceList.values.map { device ->
            val model = resolveDeviceLabel(device)
            val manufacturer = runCatching { device.manufacturerName }.getOrNull()?.takeIf { it.isNotBlank() }
                ?: "Noma'lum ishlab chiqaruvchi"
            UsbDeviceRecord(
                id = "${device.vendorId}:${device.productId}:${device.deviceId}",
                modelName = model,
                manufacturer = manufacturer,
                vendorIdHex = String.format(Locale.US, "0x%04X", device.vendorId),
                productIdHex = String.format(Locale.US, "0x%04X", device.productId),
                deviceClassLabel = mapUsbClass(device.deviceClass),
                interfaceCount = device.interfaceCount,
                devicePath = device.deviceName,
            )
        }
    }

    fun scanStorageVolumes(): List<StorageVolumeInfo> {
        val externalAppDirs = context.getExternalFilesDirs(null).filterNotNull()
        return storageManager.storageVolumes.mapIndexed { index, volume ->
            val dir: File? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                volume.directory
            } else {
                if (volume.isPrimary) {
                    Environment.getExternalStorageDirectory()
                } else {
                    externalAppDirs.getOrNull(index)
                }
            }
            var totalBytes = 0L
            var freeBytes = 0L
            if (dir != null && dir.exists()) {
                runCatching {
                    val stat = StatFs(dir.absolutePath)
                    totalBytes = stat.totalBytes
                    freeBytes = stat.availableBytes
                }
            }
            val usedBytes = (totalBytes - freeBytes).coerceAtLeast(0L)
            StorageVolumeInfo(
                id = volume.uuid ?: "vol_$index",
                label = volume.getDescription(context) ?: if (volume.isRemovable) "USB Xotira" else "Ichki xotira",
                isRemovable = volume.isRemovable,
                isPrimary = volume.isPrimary,
                state = volume.state,
                path = dir?.absolutePath,
                totalBytes = totalBytes,
                usedBytes = usedBytes,
                freeBytes = freeBytes,
            )
        }
    }

    fun querySafDirectory(treeUri: Uri, documentId: String): List<SafFileItem> {
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, documentId)
        val projection = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE,
            DocumentsContract.Document.COLUMN_SIZE,
            DocumentsContract.Document.COLUMN_LAST_MODIFIED,
        )
        val items = mutableListOf<SafFileItem>()
        context.contentResolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
            val idIdx = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
            val nameIdx = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
            val mimeIdx = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_MIME_TYPE)
            val sizeIdx = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_SIZE)
            val modIdx = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_LAST_MODIFIED)

            while (cursor.moveToNext()) {
                val childDocId = cursor.getString(idIdx)
                val name = cursor.getString(nameIdx) ?: "Nomsiz"
                val mime = cursor.getString(mimeIdx) ?: "application/octet-stream"
                val size = if (cursor.isNull(sizeIdx)) 0L else cursor.getLong(sizeIdx)
                val mod = if (cursor.isNull(modIdx)) 0L else cursor.getLong(modIdx)
                val childUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, childDocId)
                items += SafFileItem(
                    documentId = childDocId,
                    uri = childUri,
                    name = name,
                    mimeType = mime,
                    sizeBytes = size,
                    lastModifiedMillis = mod,
                    isDirectory = mime == DocumentsContract.Document.MIME_TYPE_DIR,
                )
            }
        }
        return items.sortedWith(compareByDescending<SafFileItem> { it.isDirectory }.thenBy { it.name.lowercase(Locale.US) })
    }

    fun openSafDocument(item: SafFileItem): Boolean {
        return runCatching {
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(item.uri, item.mimeType)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            true
        }.getOrDefault(false)
    }

    private fun getParcelableDevice(intent: Intent): UsbDevice? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableExtra(UsbManager.EXTRA_DEVICE, UsbDevice::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent.getParcelableExtra(UsbManager.EXTRA_DEVICE)
        }
    }

    private fun resolveDeviceLabel(device: UsbDevice?): String {
        if (device == null) return "USB Qurilma"
        val product = runCatching { device.productName }.getOrNull()?.trim().orEmpty()
        val mfg = runCatching { device.manufacturerName }.getOrNull()?.trim().orEmpty()
        return when {
            product.isNotEmpty() && mfg.isNotEmpty() && !product.contains(mfg, ignoreCase = true) -> "$mfg $product"
            product.isNotEmpty() -> product
            mfg.isNotEmpty() -> "$mfg USB"
            else -> String.format(Locale.US, "USB %04X:%04X", device.vendorId, device.productId)
        }
    }

    private fun mapUsbClass(deviceClass: Int): String = when (deviceClass) {
        UsbConstants.USB_CLASS_MASS_STORAGE -> "Mass Storage (Fleshka)"
        UsbConstants.USB_CLASS_COMM -> "Aloqa / Modem"
        UsbConstants.USB_CLASS_HID -> "HID (Klaviatura/Sichqoncha)"
        UsbConstants.USB_CLASS_AUDIO -> "Audio qurilma"
        UsbConstants.USB_CLASS_VIDEO -> "Kamera / Video"
        UsbConstants.USB_CLASS_HUB -> "USB Hub"
        UsbConstants.USB_CLASS_PER_INTERFACE -> "MTP / Telefon / Ko'p interfeysli"
        else -> "USB Sinf ($deviceClass)"
    }
}
