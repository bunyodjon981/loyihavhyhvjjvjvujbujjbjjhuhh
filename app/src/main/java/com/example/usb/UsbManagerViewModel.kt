package com.example.usb

import android.app.Application
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class UsbManagerViewModel(application: Application) : AndroidViewModel(application) {
    private val _uiState = MutableStateFlow(UsbUiState())
    val uiState: StateFlow<UsbUiState> = _uiState.asStateFlow()

    private var popupDismissJob: Job? = null
    private var eventCounter = 0L
    private var announcedOnLaunch = false

    private val controller = UsbMonitorController(
        context = application,
        onUsbEvent = { attached, deviceName ->
            handleHardwareEvent(attached, deviceName)
        },
        onTtsStatusChanged = { ready, uzbekSupported ->
            _uiState.update { it.copy(isTtsReady = ready, hasUzbekVoice = uzbekSupported) }
            if (ready && !announcedOnLaunch) {
                announcedOnLaunch = true
                announceInitialStateIfConnected()
            }
        },
    )

    init {
        controller.start()
        refreshDevices(announceIfFound = false)
    }

    override fun onCleared() {
        controller.stop()
        super.onCleared()
    }

    fun selectTab(tab: UsbTab) {
        _uiState.update { it.copy(selectedTab = tab) }
    }

    fun toggleTts(enabled: Boolean) {
        _uiState.update { it.copy(ttsEnabled = enabled) }
    }

    fun refreshDevices(announceIfFound: Boolean = true) {
        val devices = controller.scanUsbDevices()
        val volumes = controller.scanStorageVolumes()
        _uiState.update {
            it.copy(
                usbDevices = devices,
                storageVolumes = volumes,
            )
        }
        val primaryUsbLabel = devices.firstOrNull()?.modelName
            ?: volumes.firstOrNull { it.isRemovable }?.label
        if (announceIfFound) {
            if (primaryUsbLabel != null) {
                triggerUsbNotification(attached = true, modelName = primaryUsbLabel)
            } else {
                speakMessage("USB mavjud emas, USB ulang.", playChime = false)
            }
        }
    }

    fun testVoiceAnnouncement() {
        val state = _uiState.value
        val activeModel = state.usbDevices.firstOrNull()?.modelName
            ?: state.storageVolumes.firstOrNull { it.isRemovable }?.label
        if (activeModel != null) {
            triggerUsbNotification(attached = true, modelName = activeModel)
        } else {
            speakMessage("USB mavjud emas, USB ulang.", playChime = true)
        }
    }

    fun dismissPopup() {
        popupDismissJob?.cancel()
        _uiState.update { it.copy(popupToast = null) }
    }

    fun onTreeUriSelected(uri: Uri?) {
        if (uri == null) return
        val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        runCatching {
            getApplication<Application>().contentResolver.takePersistableUriPermission(uri, flags)
        }
        val rootDocId = DocumentsContract.getTreeDocumentId(uri)
        _uiState.update {
            it.copy(
                selectedTab = UsbTab.FILES,
                selectedTreeUri = uri,
                folderStack = listOf(rootDocId to "USB / Xotira"),
            )
        }
        loadDirectory(uri, rootDocId)
    }

    fun openFolder(item: SafFileItem) {
        val treeUri = _uiState.value.selectedTreeUri ?: return
        if (item.isDirectory) {
            _uiState.update {
                it.copy(folderStack = it.folderStack + (item.documentId to item.name))
            }
            loadDirectory(treeUri, item.documentId)
        } else {
            val opened = controller.openSafDocument(item)
            if (!opened) {
                _uiState.update {
                    it.copy(fileErrorMessage = "Bu faylni ochish uchun mos ilova topilmadi: ${item.name}")
                }
            }
        }
    }

    fun navigateUpFolder(): Boolean {
        val stack = _uiState.value.folderStack
        val treeUri = _uiState.value.selectedTreeUri ?: return false
        if (stack.size <= 1) return false
        val newStack = stack.dropLast(1)
        _uiState.update { it.copy(folderStack = newStack) }
        loadDirectory(treeUri, newStack.last().first)
        return true
    }

    fun clearFileError() {
        _uiState.update { it.copy(fileErrorMessage = null) }
    }

    private fun loadDirectory(treeUri: Uri, docId: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingFiles = true, fileErrorMessage = null) }
            val result = withContext(Dispatchers.IO) {
                runCatching { controller.querySafDirectory(treeUri, docId) }
            }
            result.onSuccess { files ->
                _uiState.update { it.copy(safFiles = files, isLoadingFiles = false) }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isLoadingFiles = false,
                        fileErrorMessage = err.localizedMessage ?: "Fayllarni o'qishda xatolik",
                    )
                }
            }
        }
    }

    private fun announceInitialStateIfConnected() {
        val state = _uiState.value
        val activeModel = state.usbDevices.firstOrNull()?.modelName
            ?: state.storageVolumes.firstOrNull { it.isRemovable }?.label
        if (activeModel != null) {
            triggerUsbNotification(attached = true, modelName = activeModel)
        }
    }

    private fun handleHardwareEvent(attached: Boolean, deviceName: String) {
        val devices = controller.scanUsbDevices()
        val volumes = controller.scanStorageVolumes()
        _uiState.update {
            it.copy(
                usbDevices = devices,
                storageVolumes = volumes,
            )
        }
        triggerUsbNotification(attached = attached, modelName = deviceName)
    }

    private fun triggerUsbNotification(attached: Boolean, modelName: String) {
        val message = if (attached) {
            "USB ulandi. Qurilma modeli: $modelName"
        } else {
            "USB uzildi. Qurilma: $modelName"
        }
        val timeText = SimpleDateFormat("HH:mm:ss", Locale.US).format(Date())
        val log = UsbEventLog(
            id = ++eventCounter,
            title = if (attached) "USB ulandi" else "USB uzildi",
            detail = modelName,
            isConnectedEvent = attached,
            timeText = timeText,
        )
        _uiState.update {
            it.copy(
                eventLogs = (listOf(log) + it.eventLogs).take(15),
                popupToast = UsbPopupToast(
                    title = if (attached) "USB ulandi" else "USB uzildi",
                    modelName = modelName,
                    isConnected = attached,
                    timestampMillis = System.currentTimeMillis(),
                ),
            )
        }
        speakMessage(message, playChime = true)

        popupDismissJob?.cancel()
        popupDismissJob = viewModelScope.launch {
            delay(3000L)
            _uiState.update { it.copy(popupToast = null) }
        }
    }

    private fun speakMessage(message: String, playChime: Boolean) {
        _uiState.update { it.copy(lastSpokenMessage = message) }
        if (_uiState.value.ttsEnabled) {
            controller.playChimeAndSpeak(message, playChime = playChime)
        }
    }
}
