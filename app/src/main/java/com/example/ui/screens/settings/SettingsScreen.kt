package com.example.ui.screens.settings

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Password
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.PageTurnAnimation
import com.example.data.model.ReaderFontFamily
import com.example.data.model.ReaderThemes
import com.example.data.model.TapAction
import com.example.security.BiometricAvailability
import com.example.security.BiometricHelper
import com.example.security.PinSetupDialog
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel,
    modifier: Modifier = Modifier
) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val security by viewModel.securitySettings.collectAsStateWithLifecycle()
    val shelves by viewModel.shelves.collectAsStateWithLifecycle()
    val backupState by viewModel.backupState.collectAsStateWithLifecycle()

    val context = LocalContext.current
    val biometricAvailability = remember(context) { BiometricHelper.checkAvailability(context) }
    val snackbarHostState = remember { SnackbarHostState() }

    var showTapZoneDialog by remember { mutableStateOf(false) }
    var showPinSetupDialog by remember { mutableStateOf(false) }
    var pendingEnableAppLock by remember { mutableStateOf(false) }
    var pendingShelfToLock by remember { mutableStateOf<String?>(null) }

    val exportZipLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/zip")
    ) { uri ->
        if (uri != null) viewModel.exportBackup(uri)
    }

    val restoreZipLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) viewModel.restoreBackup(uri)
    }

    LaunchedEffect(backupState.statusMessage) {
        backupState.statusMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.clearStatusMessage()
        }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Preferences", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                        Text(
                            text = "100% Offline • Zero Telemetry",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background)
            )
        }
    ) { innerPadding ->
        LazyColumn(
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = innerPadding.calculateTopPadding() + 8.dp,
                bottom = innerPadding.calculateBottomPadding() + 28.dp
            ),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            // 1. Privacy & Biometric / PIN Lock
            item {
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Security, contentDescription = null, tint = MaterialTheme.colorScheme.secondary)
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Privacy & Vault Lock", style = MaterialTheme.typography.titleMedium)
                                Text(
                                    text = if (security.hasPin) "4-digit PIN active" else "Protect your library or private shelves",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                            OutlinedButton(
                                onClick = {
                                    pendingEnableAppLock = false
                                    pendingShelfToLock = null
                                    showPinSetupDialog = true
                                },
                                modifier = Modifier.weight(1f).testTag("configure_pin_button")
                            ) {
                                Icon(Icons.Default.Password, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(if (security.hasPin) "Change PIN" else "Set 4-Digit PIN")
                            }
                            if (security.hasPin) {
                                OutlinedButton(
                                    onClick = viewModel::removePinAndLocks,
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error)
                                ) {
                                    Text("Disable All")
                                }
                            }
                        }

                        SettingSwitchRow(
                            title = "Lock Entire App",
                            subtitle = "Require PIN or Fingerprint when opening NovaRead Pro",
                            checked = security.isAppLockEnabled,
                            onCheckedChange = { wantEnabled ->
                                if (wantEnabled && !security.hasPin) {
                                    pendingEnableAppLock = true
                                    pendingShelfToLock = null
                                    showPinSetupDialog = true
                                } else {
                                    viewModel.setAppLockEnabled(wantEnabled)
                                }
                            }
                        )

                        SettingSwitchRow(
                            title = "Fingerprint / Biometric Unlock",
                            subtitle = biometricAvailability.statusLabel,
                            checked = security.biometricEnabled,
                            onCheckedChange = { wantBio ->
                                if (wantBio && !security.hasPin) {
                                    pendingEnableAppLock = false
                                    pendingShelfToLock = null
                                    showPinSetupDialog = true
                                }
                                viewModel.setBiometricEnabled(wantBio)
                            },
                            enabled = biometricAvailability == BiometricAvailability.READY || security.biometricEnabled
                        )

                        HorizontalDivider()

                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("Private Locked Bookshelves", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                            Text(
                                text = "Tap a shelf below to hide and lock its books behind your PIN & Fingerprint:",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            val shelfNames = (shelves.map { it.name } + "General").distinct()
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(shelfNames) { shelfName ->
                                    val isLocked = shelfName in security.lockedShelves
                                    FilterChip(
                                        selected = isLocked,
                                        onClick = {
                                            if (!security.hasPin) {
                                                pendingEnableAppLock = false
                                                pendingShelfToLock = shelfName
                                                showPinSetupDialog = true
                                            } else {
                                                viewModel.togglePrivateShelfLock(shelfName)
                                            }
                                        },
                                        leadingIcon = {
                                            Icon(
                                                imageVector = if (isLocked) Icons.Default.Lock else Icons.Default.LockOpen,
                                                contentDescription = null,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        },
                                        label = { Text(shelfName) },
                                        modifier = Modifier.testTag("lock_shelf_chip_$shelfName")
                                    )
                                }
                            }
                        }

                        if (security.hasPin && (security.isAppLockEnabled || security.lockedShelves.isNotEmpty())) {
                            Button(
                                onClick = viewModel::lockVaultNow,
                                modifier = Modifier.fillMaxWidth().testTag("lock_vault_now_button")
                            ) {
                                Icon(Icons.Default.Fingerprint, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text("Lock Vault Now")
                            }
                        }
                    }
                }
            }

            // 2. One-Click Local ZIP Backup & Restore
            item {
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Archive, contentDescription = null, tint = MaterialTheme.colorScheme.secondary)
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Local ZIP Backup & Restore", style = MaterialTheme.typography.titleMedium)
                                Text(
                                    text = "Export all books, covers, progress, bookmarks, highlights, notes, PDF ink & flashcards into a single .zip file.",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (backupState.isBusy) {
                                CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.5.dp)
                            }
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                            Button(
                                onClick = {
                                    val stamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())
                                    exportZipLauncher.launch("NovaReadPro_Backup_$stamp.zip")
                                },
                                enabled = !backupState.isBusy,
                                modifier = Modifier.weight(1f).testTag("export_zip_backup_button")
                            ) {
                                Icon(Icons.Default.Archive, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Export ZIP")
                            }
                            OutlinedButton(
                                onClick = {
                                    restoreZipLauncher.launch(arrayOf("application/zip", "application/x-zip-compressed", "application/octet-stream", "*/*"))
                                },
                                enabled = !backupState.isBusy,
                                modifier = Modifier.weight(1f).testTag("restore_zip_backup_button")
                            ) {
                                Icon(Icons.Default.Restore, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Restore ZIP")
                            }
                        }
                    }
                }
            }

            // 3. Daily Reading Goal
            item {
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text("Daily Reading Goal", style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = "${settings.dailyGoalMinutes} minutes per day",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.secondary
                        )
                        Slider(
                            value = settings.dailyGoalMinutes.toFloat(),
                            onValueChange = { viewModel.setDailyGoal(it.roundToInt()) },
                            valueRange = 10f..120f,
                            steps = 10
                        )
                    }
                }
            }

            // 4. Default Appearance
            item {
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Default Paper Theme", style = MaterialTheme.typography.titleMedium)
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            items(ReaderThemes.presets) { preset ->
                                val selected = settings.themeId == preset.id
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    modifier = Modifier.clickable { viewModel.setTheme(preset.id) }
                                ) {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier
                                            .size(48.dp)
                                            .clip(CircleShape)
                                            .background(preset.backgroundColor)
                                            .border(
                                                width = if (selected) 3.dp else 1.dp,
                                                color = if (selected) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.outline,
                                                shape = CircleShape
                                            )
                                    ) {
                                        Text("Aa", color = preset.textColor, fontWeight = FontWeight.Bold)
                                    }
                                    Spacer(Modifier.height(4.dp))
                                    Text(preset.name, style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        }

                        Spacer(Modifier.height(4.dp))
                        Text("Default Typeface", style = MaterialTheme.typography.titleMedium)
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(ReaderFontFamily.entries) { font ->
                                FilterChip(
                                    selected = settings.fontFamily == font,
                                    onClick = { viewModel.setFont(font) },
                                    label = { Text(font.displayName) }
                                )
                            }
                        }

                        Text("Page Turn Animation", style = MaterialTheme.typography.titleMedium)
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(PageTurnAnimation.entries) { anim ->
                                FilterChip(
                                    selected = settings.pageTurnAnimation == anim,
                                    onClick = { viewModel.setPageAnim(anim) },
                                    label = { Text(anim.label) }
                                )
                            }
                        }
                    }
                }
            }

            // 5. Controls & Eye Care
            item {
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text("Controls & Eye Care", style = MaterialTheme.typography.titleMedium)
                        SettingSwitchRow(
                            title = "Keep Screen Awake",
                            subtitle = "Prevent display sleep while reading",
                            checked = settings.keepScreenOn,
                            onCheckedChange = viewModel::setKeepScreenOn
                        )
                        SettingSwitchRow(
                            title = "Volume Keys Turn Pages",
                            subtitle = "Use hardware volume up/down to flip pages",
                            checked = settings.volumeKeysTurnPages,
                            onCheckedChange = viewModel::setVolumeKeys
                        )
                        SettingSwitchRow(
                            title = "20-20-20 Eye Care Reminder",
                            subtitle = "Gentle break prompt every 20 minutes",
                            checked = settings.eyeCareReminderEnabled,
                            onCheckedChange = viewModel::setEyeCareReminder
                        )

                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { showTapZoneDialog = true }
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(14.dp)
                            ) {
                                Icon(Icons.Default.TouchApp, contentDescription = null, tint = MaterialTheme.colorScheme.secondary)
                                Spacer(Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Customize Tap Zones", style = MaterialTheme.typography.titleMedium)
                                    Text(
                                        text = "Left: ${settings.tapLeftAction.label} • Center: ${settings.tapCenterAction.label} • Right: ${settings.tapRightAction.label}",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }

            item {
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(16.dp)
                    ) {
                        Icon(Icons.Outlined.Info, contentDescription = null, tint = MaterialTheme.colorScheme.secondary)
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text("NovaRead Pro — Offline Edition", style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = "Supports EPUB, PDF, FB2, CBZ, Markdown, HTML & TXT locally with zero internet permissions or cloud dependencies.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }

    if (showTapZoneDialog) {
        TapZoneConfigDialog(
            left = settings.tapLeftAction,
            center = settings.tapCenterAction,
            right = settings.tapRightAction,
            onDismiss = { showTapZoneDialog = false },
            onSave = { l, c, r ->
                viewModel.setTapZones(l, c, r)
                showTapZoneDialog = false
            }
        )
    }

    if (showPinSetupDialog) {
        PinSetupDialog(
            isChangingExisting = security.hasPin,
            onDismiss = {
                showPinSetupDialog = false
                pendingEnableAppLock = false
                pendingShelfToLock = null
            },
            onPinConfirmed = { newPin ->
                viewModel.savePin(
                    pin = newPin,
                    enableAppLockAfter = pendingEnableAppLock,
                    shelfToLockAfter = pendingShelfToLock
                )
                showPinSetupDialog = false
                pendingEnableAppLock = false
                pendingShelfToLock = null
            }
        )
    }
}

@Composable
private fun SettingSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    enabled: Boolean = true
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
            Text(subtitle, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange, enabled = enabled)
    }
}

@Composable
fun TapZoneConfigDialog(
    left: TapAction,
    center: TapAction,
    right: TapAction,
    onDismiss: () -> Unit,
    onSave: (TapAction, TapAction, TapAction) -> Unit
) {
    var selLeft by remember { mutableStateOf(left) }
    var selCenter by remember { mutableStateOf(center) }
    var selRight by remember { mutableStateOf(right) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Reader Tap Zones") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    "Choose what happens when you tap the Left, Center, or Right third of the reading page:",
                    style = MaterialTheme.typography.bodyMedium
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.fillMaxWidth().height(120.dp)
                ) {
                    TapZoneSelectorBox("Left", selLeft, Modifier.weight(1f)) { selLeft = it }
                    TapZoneSelectorBox("Center", selCenter, Modifier.weight(1f)) { selCenter = it }
                    TapZoneSelectorBox("Right", selRight, Modifier.weight(1f)) { selRight = it }
                }
            }
        },
        confirmButton = {
            Button(onClick = { onSave(selLeft, selCenter, selRight) }) { Text("Apply") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
private fun TapZoneSelectorBox(
    zoneName: String,
    current: TapAction,
    modifier: Modifier = Modifier,
    onSelect: (TapAction) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .fillMaxSize()
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(12.dp))
            .clickable { expanded = true }
            .padding(6.dp)
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(zoneName, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.secondary)
            Spacer(Modifier.height(4.dp))
            Text(current.label, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            TapAction.entries.forEach { action ->
                DropdownMenuItem(
                    text = { Text(action.label) },
                    onClick = {
                        onSelect(action)
                        expanded = false
                    }
                )
            }
        }
    }
}
