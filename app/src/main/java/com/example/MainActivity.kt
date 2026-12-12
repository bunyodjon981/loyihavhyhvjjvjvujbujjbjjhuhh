package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ui.UsbManagerApp
import com.example.ui.theme.UsbManagerProTheme
import com.example.usb.UsbManagerViewModel

class MainActivity : ComponentActivity() {
    private val viewModel: UsbManagerViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            UsbManagerProTheme {
                val state by viewModel.uiState.collectAsStateWithLifecycle()
                UsbManagerApp(
                    state = state,
                    onSelectTab = viewModel::selectTab,
                    onRefreshUsb = { viewModel.refreshDevices(announceIfFound = true) },
                    onTestVoice = viewModel::testVoiceAnnouncement,
                    onToggleTts = viewModel::toggleTts,
                    onDismissPopup = viewModel::dismissPopup,
                    onTreeSelected = viewModel::onTreeUriSelected,
                    onOpenItem = viewModel::openFolder,
                    onNavigateUpFolder = viewModel::navigateUpFolder,
                    onClearFileError = viewModel::clearFileError,
                )
            }
        }
    }
}
