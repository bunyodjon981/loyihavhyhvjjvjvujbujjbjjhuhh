package com.example.ui

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.InsertDriveFile
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Computer
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SdStorage
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.Usb
import androidx.compose.material.icons.filled.UsbOff
import androidx.compose.material.icons.filled.VideoFile
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material.icons.outlined.Computer
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Usb
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.AzureBlue
import com.example.ui.theme.CardBorderSlate
import com.example.ui.theme.CoralAlert
import com.example.ui.theme.DeepNavyBg
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.ElevatedSlate
import com.example.ui.theme.EmeraldAccent
import com.example.ui.theme.MidnightSurface
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.usb.SafFileItem
import com.example.usb.StorageVolumeInfo
import com.example.usb.UsbDeviceRecord
import com.example.usb.UsbEventLog
import com.example.usb.UsbPopupToast
import com.example.usb.UsbTab
import com.example.usb.UsbUiState
import com.example.usb.formatFileSizeShort
import com.example.usb.formatStorageGbMb

@Composable
fun UsbManagerApp(
    state: UsbUiState,
    onSelectTab: (UsbTab) -> Unit,
    onRefreshUsb: () -> Unit,
    onTestVoice: () -> Unit,
    onToggleTts: (Boolean) -> Unit,
    onDismissPopup: () -> Unit,
    onTreeSelected: (Uri?) -> Unit,
    onOpenItem: (SafFileItem) -> Unit,
    onNavigateUpFolder: () -> Boolean,
    onClearFileError: () -> Unit,
) {
    val treePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        onTreeSelected(uri)
    }

    BackHandler(enabled = state.selectedTab != UsbTab.DEVICES || state.folderStack.size > 1) {
        if (state.selectedTab == UsbTab.FILES && onNavigateUpFolder()) {
            return@BackHandler
        }
        onSelectTab(UsbTab.DEVICES)
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(DeepNavyBg, Color(0xFF09172E), DeepNavyBg)
                )
            )
    ) {
        val useRail = maxWidth >= 700.dp

        Scaffold(
            containerColor = Color.Transparent,
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            bottomBar = {
                if (!useRail) {
                    NavigationBar(
                        containerColor = MidnightSurface,
                        contentColor = TextPrimary,
                        modifier = Modifier.navigationBarsPadding(),
                    ) {
                        UsbTab.entries.forEach { tab ->
                            val selected = state.selectedTab == tab
                            NavigationBarItem(
                                selected = selected,
                                onClick = { onSelectTab(tab) },
                                icon = {
                                    Icon(
                                        imageVector = tabIcon(tab, selected),
                                        contentDescription = tabTitle(tab),
                                    )
                                },
                                label = {
                                    Text(
                                        text = tabTitle(tab),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = DeepNavyBg,
                                    selectedTextColor = ElectricCyan,
                                    indicatorColor = ElectricCyan,
                                    unselectedIconColor = TextSecondary,
                                    unselectedTextColor = TextSecondary,
                                ),
                                modifier = Modifier.testTag("nav_tab_${tab.name.lowercase()}"),
                            )
                        }
                    }
                }
            },
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .statusBarsPadding()
            ) {
                Row(modifier = Modifier.fillMaxSize()) {
                    if (useRail) {
                        NavigationRail(
                            containerColor = MidnightSurface,
                            contentColor = TextPrimary,
                            modifier = Modifier
                                .fillMaxHeight()
                                .navigationBarsPadding(),
                        ) {
                            Spacer(modifier = Modifier.height(16.dp))
                            UsbTab.entries.forEach { tab ->
                                val selected = state.selectedTab == tab
                                NavigationRailItem(
                                    selected = selected,
                                    onClick = { onSelectTab(tab) },
                                    icon = {
                                        Icon(
                                            imageVector = tabIcon(tab, selected),
                                            contentDescription = tabTitle(tab),
                                        )
                                    },
                                    label = { Text(tabTitle(tab)) },
                                    colors = NavigationRailItemDefaults.colors(
                                        selectedIconColor = DeepNavyBg,
                                        selectedTextColor = ElectricCyan,
                                        indicatorColor = ElectricCyan,
                                        unselectedIconColor = TextSecondary,
                                        unselectedTextColor = TextSecondary,
                                    ),
                                    modifier = Modifier.testTag("rail_tab_${tab.name.lowercase()}"),
                                )
                            }
                        }
                    }

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                        contentAlignment = Alignment.TopCenter,
                    ) {
                        Column(
                            modifier = Modifier
                                .widthIn(max = 880.dp)
                                .fillMaxSize()
                        ) {
                            TopHeaderBar(
                                state = state,
                                onRefreshUsb = onRefreshUsb,
                                onTestVoice = onTestVoice,
                            )

                            when (state.selectedTab) {
                                UsbTab.DEVICES -> UsbDevicesDashboard(
                                    state = state,
                                    onRefreshUsb = onRefreshUsb,
                                    onToggleTts = onToggleTts,
                                    onOpenFolderPicker = { treePickerLauncher.launch(null) },
                                )
                                UsbTab.FILES -> UsbFileExplorerScreen(
                                    state = state,
                                    onOpenFolderPicker = { treePickerLauncher.launch(null) },
                                    onOpenItem = onOpenItem,
                                    onNavigateUp = { onNavigateUpFolder() },
                                    onClearError = onClearFileError,
                                )
                                UsbTab.WINDOWS_EXE -> WindowsDesktopGuideScreen()
                            }
                        }
                    }
                }

                // 3-second bottom-right USB notification toast with USB icon
                AnimatedVisibility(
                    visible = state.popupToast != null,
                    enter = slideInHorizontally(initialOffsetX = { it }) + fadeIn(),
                    exit = slideOutHorizontally(targetOffsetX = { it }) + fadeOut(),
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(16.dp),
                ) {
                    state.popupToast?.let { toast ->
                        UsbBottomRightToast(
                            toast = toast,
                            onDismiss = onDismissPopup,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TopHeaderBar(
    state: UsbUiState,
    onRefreshUsb: () -> Unit,
    onTestVoice: () -> Unit,
) {
    Surface(
        color = MidnightSurface.copy(alpha = 0.9f),
        border = BorderStroke(1.dp, CardBorderSlate),
        shape = RoundedCornerShape(20.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f),
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(
                            Brush.linearGradient(listOf(ElectricCyan, AzureBlue))
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Filled.Usb,
                        contentDescription = stringResource(R.string.app_name),
                        tint = DeepNavyBg,
                        modifier = Modifier.size(26.dp),
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column {
                    Text(
                        text = stringResource(R.string.app_name),
                        style = MaterialTheme.typography.titleLarge,
                        color = TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(if (state.hasConnectedUsb) EmeraldAccent else AmberWarning)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (state.hasConnectedUsb) "USB faol" else "USB kutilmoqda",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (state.hasConnectedUsb) EmeraldAccent else AmberWarning,
                        )
                    }
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                IconButton(
                    onClick = onTestVoice,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("test_voice_button"),
                ) {
                    Icon(
                        imageVector = Icons.Filled.VolumeUp,
                        contentDescription = stringResource(R.string.action_test_voice),
                        tint = ElectricCyan,
                    )
                }
                IconButton(
                    onClick = onRefreshUsb,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("refresh_usb_button"),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Refresh,
                        contentDescription = stringResource(R.string.action_refresh_usb),
                        tint = TextPrimary,
                    )
                }
            }
        }
    }
}

@Composable
private fun UsbDevicesDashboard(
    state: UsbUiState,
    onRefreshUsb: () -> Unit,
    onToggleTts: (Boolean) -> Unit,
    onOpenFolderPicker: () -> Unit,
) {
    LazyColumn(
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        if (!state.hasConnectedUsb) {
            item {
                NoUsbEmptyBanner(
                    onRefreshUsb = onRefreshUsb,
                    onOpenFolderPicker = onOpenFolderPicker,
                )
            }
        }

        if (state.usbDevices.isNotEmpty()) {
            item {
                SectionLabel("Ulangan USB Qurilmalar (${state.usbDevices.size})")
            }
            items(state.usbDevices, key = { it.id }) { device ->
                UsbDeviceCard(device = device, onOpenFolderPicker = onOpenFolderPicker)
            }
        }

        val removableVolumes = state.storageVolumes.filter { it.isRemovable }
        val localVolumes = state.storageVolumes.filterNot { it.isRemovable }

        if (removableVolumes.isNotEmpty()) {
            item {
                SectionLabel("Tashqi USB Xotira (GB / MB)")
            }
            items(removableVolumes, key = { it.id }) { vol ->
                StorageVolumeCard(volume = vol, isUsb = true)
            }
        }

        item {
            TtsStatusCard(
                ttsEnabled = state.ttsEnabled,
                isTtsReady = state.isTtsReady,
                hasUzbekVoice = state.hasUzbekVoice,
                lastSpokenMessage = state.lastSpokenMessage,
                onToggleTts = onToggleTts,
            )
        }

        if (localVolumes.isNotEmpty()) {
            item {
                SectionLabel("Qurilma Xotirasi")
            }
            items(localVolumes, key = { it.id }) { vol ->
                StorageVolumeCard(volume = vol, isUsb = false)
            }
        }

        if (state.eventLogs.isNotEmpty()) {
            item {
                SectionLabel("Oxirgi USB Hodisalari")
            }
            items(state.eventLogs, key = { it.id }) { log ->
                EventLogRow(log = log)
            }
        }
    }
}

@Composable
private fun NoUsbEmptyBanner(
    onRefreshUsb: () -> Unit,
    onOpenFolderPicker: () -> Unit,
) {
    Card(
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MidnightSurface),
        border = BorderStroke(1.dp, CardBorderSlate),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("no_usb_banner"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(22.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                modifier = Modifier
                    .size(72.dp)
                    .clip(CircleShape)
                    .background(ElevatedSlate),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Filled.UsbOff,
                    contentDescription = stringResource(R.string.status_no_usb_title),
                    tint = AmberWarning,
                    modifier = Modifier.size(36.dp),
                )
            }
            Spacer(modifier = Modifier.height(14.dp))
            Text(
                text = "USB mavjud emas, USB ulang",
                style = MaterialTheme.typography.headlineMedium,
                color = TextPrimary,
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = stringResource(R.string.status_no_usb_subtitle),
                style = MaterialTheme.typography.bodyMedium,
                color = TextSecondary,
            )
            Spacer(modifier = Modifier.height(18.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Button(
                    onClick = onRefreshUsb,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ElectricCyan,
                        contentColor = DeepNavyBg,
                    ),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .testTag("empty_refresh_button"),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Refresh,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Tekshirish", fontWeight = FontWeight.SemiBold)
                }
                OutlinedButton(
                    onClick = onOpenFolderPicker,
                    border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.6f)),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .testTag("empty_open_storage_button"),
                ) {
                    Icon(
                        imageVector = Icons.Filled.FolderOpen,
                        contentDescription = null,
                        tint = ElectricCyan,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Fayllar", color = ElectricCyan)
                }
            }
        }
    }
}

@Composable
private fun UsbDeviceCard(
    device: UsbDeviceRecord,
    onOpenFolderPicker: () -> Unit,
) {
    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MidnightSurface),
        border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.45f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("usb_device_card_${device.id}"),
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(ElectricCyan.copy(alpha = 0.15f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Filled.Usb,
                        contentDescription = device.modelName,
                        tint = ElectricCyan,
                        modifier = Modifier.size(28.dp),
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = device.modelName,
                        style = MaterialTheme.typography.titleLarge,
                        color = TextPrimary,
                    )
                    Text(
                        text = device.manufacturer,
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary,
                    )
                }
                Surface(
                    color = EmeraldAccent.copy(alpha = 0.16f),
                    shape = RoundedCornerShape(10.dp),
                ) {
                    Text(
                        text = "Ulangan",
                        style = MaterialTheme.typography.labelSmall,
                        color = EmeraldAccent,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))
            HorizontalDivider(color = CardBorderSlate)
            Spacer(modifier = Modifier.height(12.dp))

            MetadataRow("VID / PID", "${device.vendorIdHex} : ${device.productIdHex}")
            MetadataRow("Turi", device.deviceClassLabel)
            MetadataRow("Interfeyslar", "${device.interfaceCount} ta")
            MetadataRow("Qurilma yo'li", device.devicePath)

            Spacer(modifier = Modifier.height(12.dp))
            Button(
                onClick = onOpenFolderPicker,
                colors = ButtonDefaults.buttonColors(
                    containerColor = AzureBlue,
                    contentColor = TextPrimary,
                ),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .testTag("open_usb_files_btn"),
            ) {
                Icon(Icons.Filled.FolderOpen, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text("USB / Telefon ichidagi fayllarni ochish")
            }
        }
    }
}

@Composable
private fun StorageVolumeCard(
    volume: StorageVolumeInfo,
    isUsb: Boolean,
) {
    val animatedProgress by animateFloatAsState(
        targetValue = volume.usedPercent,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "storage_progress",
    )

    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MidnightSurface),
        border = BorderStroke(1.dp, if (isUsb) ElectricCyan.copy(alpha = 0.4f) else CardBorderSlate),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("storage_card_${volume.id}"),
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = if (isUsb) Icons.Filled.SdStorage else Icons.Filled.Storage,
                    contentDescription = volume.label,
                    tint = if (isUsb) ElectricCyan else AzureBlue,
                    modifier = Modifier.size(28.dp),
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = volume.label,
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary,
                    )
                    Text(
                        text = if (isUsb) "Tashqi USB xotira" else "Ichki xotira",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary,
                    )
                }
                Text(
                    text = "${(volume.usedPercent * 100).toInt()}%",
                    style = MaterialTheme.typography.labelMedium,
                    color = ElectricCyan,
                )
            }

            Spacer(modifier = Modifier.height(14.dp))
            LinearProgressIndicator(
                progress = { animatedProgress },
                color = if (volume.usedPercent > 0.85f) CoralAlert else ElectricCyan,
                trackColor = ElevatedSlate,
                strokeCap = StrokeCap.Round,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(10.dp),
            )
            Spacer(modifier = Modifier.height(14.dp))

            MetadataRow(stringResource(R.string.storage_total_label), formatStorageGbMb(volume.totalBytes))
            MetadataRow(stringResource(R.string.storage_used_label), formatStorageGbMb(volume.usedBytes))
            MetadataRow(stringResource(R.string.storage_free_label), formatStorageGbMb(volume.freeBytes))
        }
    }
}

@Composable
private fun TtsStatusCard(
    ttsEnabled: Boolean,
    isTtsReady: Boolean,
    hasUzbekVoice: Boolean,
    lastSpokenMessage: String,
    onToggleTts: (Boolean) -> Unit,
) {
    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MidnightSurface),
        border = BorderStroke(1.dp, CardBorderSlate),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(
                        imageVector = Icons.Filled.GraphicEq,
                        contentDescription = null,
                        tint = ElectricCyan,
                        modifier = Modifier.size(26.dp),
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column {
                        Text(
                            text = stringResource(R.string.tts_toggle_label),
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary,
                        )
                        Text(
                            text = when {
                                !isTtsReady -> "Ovoz tizimi tayyorlanmoqda..."
                                hasUzbekVoice -> "O'zbek (uz-UZ) ovoz paketi tayyor"
                                else -> "Standart TTS faol (o'zbekcha matn o'qiladi)"
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextSecondary,
                        )
                    }
                }
                Switch(
                    checked = ttsEnabled,
                    onCheckedChange = onToggleTts,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = DeepNavyBg,
                        checkedTrackColor = ElectricCyan,
                    ),
                    modifier = Modifier.testTag("tts_switch"),
                )
            }
            if (lastSpokenMessage.isNotBlank()) {
                Spacer(modifier = Modifier.height(10.dp))
                Surface(
                    color = ElevatedSlate,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = "Oxirgi ovozli xabar: \"$lastSpokenMessage\"",
                        style = MaterialTheme.typography.labelMedium,
                        color = ElectricCyan,
                        modifier = Modifier.padding(12.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun EventLogRow(log: UsbEventLog) {
    Surface(
        color = MidnightSurface,
        border = BorderStroke(1.dp, CardBorderSlate),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = if (log.isConnectedEvent) Icons.Filled.CheckCircle else Icons.Filled.UsbOff,
                contentDescription = log.title,
                tint = if (log.isConnectedEvent) EmeraldAccent else CoralAlert,
                modifier = Modifier.size(22.dp),
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(text = log.title, style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                Text(text = log.detail, style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
            }
            Text(text = log.timeText, style = MaterialTheme.typography.labelSmall, color = TextMuted)
        }
    }
}

@Composable
private fun UsbFileExplorerScreen(
    state: UsbUiState,
    onOpenFolderPicker: () -> Unit,
    onOpenItem: (SafFileItem) -> Unit,
    onNavigateUp: () -> Unit,
    onClearError: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp)
    ) {
        Card(
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = MidnightSurface),
            border = BorderStroke(1.dp, CardBorderSlate),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f),
                ) {
                    if (state.folderStack.size > 1) {
                        IconButton(
                            onClick = onNavigateUp,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("file_back_button"),
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Orqaga",
                                tint = ElectricCyan,
                            )
                        }
                    } else {
                        Icon(
                            imageVector = Icons.Filled.FolderOpen,
                            contentDescription = null,
                            tint = ElectricCyan,
                            modifier = Modifier.padding(end = 10.dp),
                        )
                    }
                    Column {
                        Text(
                            text = state.folderStack.lastOrNull()?.second ?: "USB / Telefon fayllari",
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = if (state.selectedTreeUri == null) "Papkani tanlang" else "${state.safFiles.size} ta element",
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextSecondary,
                        )
                    }
                }
                Button(
                    onClick = onOpenFolderPicker,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ElectricCyan,
                        contentColor = DeepNavyBg,
                    ),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("pick_usb_tree_button"),
                ) {
                    Text("Tanlash", fontWeight = FontWeight.SemiBold)
                }
            }
        }

        state.fileErrorMessage?.let { error ->
            Spacer(modifier = Modifier.height(10.dp))
            Surface(
                color = CoralAlert.copy(alpha = 0.16f),
                border = BorderStroke(1.dp, CoralAlert),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onClearError() },
            ) {
                Text(
                    text = error,
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextPrimary,
                    modifier = Modifier.padding(14.dp),
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        when {
            state.isLoadingFiles -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = ElectricCyan)
                }
            }
            state.selectedTreeUri == null -> {
                Card(
                    shape = RoundedCornerShape(22.dp),
                    colors = CardDefaults.cardColors(containerColor = MidnightSurface),
                    border = BorderStroke(1.dp, CardBorderSlate),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Icon(
                            imageVector = Icons.Filled.FolderOpen,
                            contentDescription = null,
                            tint = ElectricCyan,
                            modifier = Modifier.size(52.dp),
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = "USB yoki xotira papkasini oching",
                            style = MaterialTheme.typography.titleLarge,
                            color = TextPrimary,
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "Yuqoridagi \"Tanlash\" tugmasini bosib ulangan USB fleshka yoki telefon xotirasini tanlang. Barcha rasm, video, hujjat va APK fayllarni ko'rishingiz mumkin.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextSecondary,
                        )
                    }
                }
            }
            state.safFiles.isEmpty() -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text("Bu papka bo'sh", style = MaterialTheme.typography.titleMedium, color = TextSecondary)
                }
            }
            else -> {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(bottom = 24.dp),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    items(state.safFiles, key = { it.documentId }) { item ->
                        SafFileRow(item = item, onClick = { onOpenItem(item) })
                    }
                }
            }
        }
    }
}

@Composable
private fun SafFileRow(
    item: SafFileItem,
    onClick: () -> Unit,
) {
    Surface(
        color = MidnightSurface,
        border = BorderStroke(1.dp, CardBorderSlate),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag("file_item_${item.documentId}"),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = resolveFileIcon(item),
                contentDescription = item.name,
                tint = if (item.isDirectory) AmberWarning else ElectricCyan,
                modifier = Modifier.size(28.dp),
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.name,
                    style = MaterialTheme.typography.titleMedium,
                    color = TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = if (item.isDirectory) "Papka" else formatFileSizeShort(item.sizeBytes),
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary,
                )
            }
        }
    }
}

@Composable
private fun WindowsDesktopGuideScreen() {
    LazyColumn(
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        item {
            Card(
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = MidnightSurface),
                border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.5f)),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(20.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Filled.Computer,
                            contentDescription = null,
                            tint = ElectricCyan,
                            modifier = Modifier.size(34.dp),
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text(
                                text = stringResource(R.string.windows_section_title),
                                style = MaterialTheme.typography.titleLarge,
                                color = TextPrimary,
                            )
                            Text(
                                text = "x86 (32-bit) Windows 7 / 8 / 10 / 11",
                                style = MaterialTheme.typography.labelMedium,
                                color = ElectricCyan,
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(14.dp))
                    Text(
                        text = stringResource(R.string.windows_section_subtitle),
                        style = MaterialTheme.typography.bodyLarge,
                        color = TextSecondary,
                    )
                }
            }
        }

        item {
            GuideFeatureCard(
                title = "1. Kompyuter uchun 32-bit ilova tuzilmasi",
                items = listOf(
                    "windows-usb-manager-pro/main.py — Asosiy 32-bit desktop ilova",
                    "windows-usb-manager-pro/usb_watcher.py — Haqiqiy WM_DEVICECHANGE + WMI USB va telefon (MTP) aniqlash",
                    "windows-usb-manager-pro/tts_uzbek.py — 'Dud' ovoz + o'zbek tilida (uz-UZ) TTS xabar va offline kesh",
                    "windows-usb-manager-pro/installer_x86.iss — Windows Ilovalar bo'limiga (Program Files) o'rnatuvchi 32-bit Setup",
                ),
            )
        }

        item {
            GuideFeatureCard(
                title = "2. GitHub orqali tayyor .exe olish (.yml)",
                items = listOf(
                    "Loyihani GitHub repository ga yuklang (Export -> Push to GitHub).",
                    ".github/workflows/build-windows-exe.yml avtomatik ishga tushadi.",
                    "GitHub -> Actions bo'limidan 'Build USB Manager Pro 32-bit EXE' workflow ni oching.",
                    "Artifacts bo'limidan tayyor USBManagerPro_x86_Portable.exe va USBManagerPro_Setup_x86.exe fayllarini yuklab oling.",
                ),
            )
        }

        item {
            GuideFeatureCard(
                title = "3. Kompyuterda avtomatik ishlash tartibi",
                items = listOf(
                    "Bir marta o'rnatilgach Windows yuklanganda o'zi avtomatik ishga tushadi (System Tray).",
                    "USB ulansa yoki uzilsa avtomatik 'dud' tovushi + o'zbek tilida model nomini aytadi.",
                    "Ekranning o'ng pastki burchagida 3 soniyali USB rasmli bildirishnoma chiqib yo'qoladi.",
                    "Fleshka va MTP telefon xotirasidagi barcha fayllarni ko'rish, ochish va nusxalash mumkin.",
                ),
            )
        }
    }
}

@Composable
private fun GuideFeatureCard(
    title: String,
    items: List<String>,
) {
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MidnightSurface),
        border = BorderStroke(1.dp, CardBorderSlate),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Filled.Memory,
                    contentDescription = null,
                    tint = AzureBlue,
                    modifier = Modifier.size(22.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(text = title, style = MaterialTheme.typography.titleMedium, color = TextPrimary)
            }
            Spacer(modifier = Modifier.height(10.dp))
            items.forEach { line ->
                Row(
                    modifier = Modifier.padding(vertical = 4.dp),
                    verticalAlignment = Alignment.Top,
                ) {
                    Text(text = "•", color = ElectricCyan, modifier = Modifier.padding(end = 8.dp))
                    Text(text = line, style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                }
            }
        }
    }
}

@Composable
private fun UsbBottomRightToast(
    toast: UsbPopupToast,
    onDismiss: () -> Unit,
) {
    Surface(
        color = MidnightSurface,
        border = BorderStroke(1.5.dp, if (toast.isConnected) ElectricCyan else CoralAlert),
        shape = RoundedCornerShape(18.dp),
        shadowElevation = 12.dp,
        modifier = Modifier
            .widthIn(min = 240.dp, max = 330.dp)
            .clickable { onDismiss() }
            .testTag("usb_bottom_right_popup"),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(
                        if (toast.isConnected) ElectricCyan.copy(alpha = 0.16f)
                        else CoralAlert.copy(alpha = 0.16f)
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = if (toast.isConnected) Icons.Filled.Usb else Icons.Filled.UsbOff,
                    contentDescription = toast.title,
                    tint = if (toast.isConnected) ElectricCyan else CoralAlert,
                    modifier = Modifier.size(26.dp),
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column {
                Text(
                    text = toast.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = if (toast.isConnected) ElectricCyan else CoralAlert,
                )
                Text(
                    text = toast.modelName,
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelMedium,
        color = ElectricCyan,
        modifier = Modifier.padding(top = 4.dp, bottom = 2.dp),
    )
}

@Composable
private fun MetadataRow(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(text = label, style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
        Spacer(modifier = Modifier.width(12.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.labelMedium,
            color = TextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

private fun resolveFileIcon(item: SafFileItem): ImageVector = when {
    item.isDirectory -> Icons.Filled.Folder
    item.mimeType.startsWith("image/") -> Icons.Filled.Image
    item.mimeType.startsWith("video/") -> Icons.Filled.VideoFile
    item.mimeType.startsWith("audio/") -> Icons.Filled.AudioFile
    else -> Icons.AutoMirrored.Filled.InsertDriveFile
}

@Composable
private fun tabTitle(tab: UsbTab): String = when (tab) {
    UsbTab.DEVICES -> stringResource(R.string.tab_usb_devices)
    UsbTab.FILES -> stringResource(R.string.tab_file_explorer)
    UsbTab.WINDOWS_EXE -> stringResource(R.string.tab_windows_exe)
}

private fun tabIcon(tab: UsbTab, selected: Boolean): ImageVector = when (tab) {
    UsbTab.DEVICES -> if (selected) Icons.Filled.Usb else Icons.Outlined.Usb
    UsbTab.FILES -> if (selected) Icons.Filled.Folder else Icons.Outlined.Folder
    UsbTab.WINDOWS_EXE -> if (selected) Icons.Filled.Computer else Icons.Outlined.Computer
}
