package com.example.ui.screens

import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Backup
import androidx.compose.material.icons.outlined.Fingerprint
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Restore
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import android.net.Uri
import com.example.R
import com.example.data.ClinicalSettings
import com.example.data.MeasurementSystem
import com.example.data.ThemeMode
import com.example.data.model.FoodSourceEntity
import com.example.ui.components.FilterChipPill
import com.example.ui.components.StatusPill
import com.example.ui.components.SunkitaCard
import com.example.ui.components.SunkitaTopHeader
import com.example.ui.theme.SunkitaColors
import com.example.util.BackupSnapshot
import com.example.util.EncryptedBackupManager
import com.example.util.ReleaseUpdateInfo
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun SettingsScreen(
    settings: ClinicalSettings,
    foodSources: List<FoodSourceEntity>,
    totalFoodCount: Int,
    planCount: Int,
    isSyncing: Boolean,
    isBusyBackup: Boolean,
    onLogoClick: () -> Unit,
    onSyncNow: () -> Unit,
    onSyncSource: (String) -> Unit,
    onImportDataset: (sourceId: String, uri: Uri, fileName: String, replaceExisting: Boolean) -> Unit,
    onSaveUsdaApiKey: (String) -> Unit,
    onSaveCustomDatasetsUrl: (String) -> Unit,
    onToggleAutoSync: (Boolean) -> Unit,
    onToggleHideLabs: (Boolean) -> Unit,
    onToggleShowMacrosOnPdfDefault: (Boolean) -> Unit = {},
    onSaveDietitianProfile: (name: String, designation: String, phone: String, email: String) -> Unit = { _, _, _, _ -> },
    onEquationSelected: (String) -> Unit,
    onMeasurementSystemSelected: (MeasurementSystem) -> Unit = {},
    onThemeModeSelected: (ThemeMode) -> Unit,
    onToggleDynamicColor: (Boolean) -> Unit,
    onToggleBiometricLock: (Boolean) -> Unit,
    onRequestEnableLock: (onVerified: () -> Unit) -> Unit = { onVerified -> onVerified() },
    onExportBackup: (Uri, String) -> Unit,
    onDecryptBackup: (Uri, String, (Result<BackupSnapshot>) -> Unit) -> Unit,
    onConfirmRestore: (BackupSnapshot) -> Unit,
    isCheckingUpdates: Boolean,
    availableUpdate: ReleaseUpdateInfo?,
    onCheckForUpdates: () -> Unit,
    onDismissUpdate: () -> Unit,
    onShowMessage: (String) -> Unit,
) {
    val context = LocalContext.current
    val supportsDynamic = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    var showEnrollLockDialog by remember { mutableStateOf(false) }

    var showExportDialog by remember { mutableStateOf(false) }
    var exportPassphrase by remember { mutableStateOf("") }
    var exportConfirm by remember { mutableStateOf("") }
    var exportError by remember { mutableStateOf<String?>(null) }

    var pendingRestoreUri by remember { mutableStateOf<Uri?>(null) }
    var restorePassphrase by remember { mutableStateOf("") }
    var restoreError by remember { mutableStateOf<String?>(null) }
    var previewRestoreSnapshot by remember { mutableStateOf<BackupSnapshot?>(null) }

    val createBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json"),
    ) { uri ->
        if (uri != null && exportPassphrase.isNotEmpty()) {
            val pwd = exportPassphrase
            exportPassphrase = ""
            exportConfirm = ""
            exportError = null
            onExportBackup(uri, pwd)
        }
    }

    val openBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            pendingRestoreUri = uri
            restorePassphrase = ""
            restoreError = null
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        SunkitaTopHeader(
            isSyncing = isSyncing,
            onLogoClick = onLogoClick,
            onSyncClick = onSyncNow,
        )

        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 760.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = stringResource(R.string.nav_settings),
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )

                // Appearance Card (System Dark Mode + Material You)
                SunkitaCard {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Palette,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp),
                            )
                            Text(
                                text = stringResource(R.string.appearance_section),
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            ThemeMode.entries.forEach { mode ->
                                FilterChipPill(
                                    label = mode.label,
                                    selected = settings.themeMode == mode,
                                    onClick = { onThemeModeSelected(mode) },
                                    modifier = Modifier.testTag("theme_mode_${mode.name.lowercase()}"),
                                )
                            }
                        }

                        TogglePreferenceRow(
                            label = if (supportsDynamic) {
                                "Use Wallpaper Colors (Material You)"
                            } else {
                                "Material You (Requires Android 12+)"
                            },
                            checked = settings.useDynamicColor && supportsDynamic,
                            enabled = supportsDynamic,
                            onCheckedChange = onToggleDynamicColor,
                        )
                    }
                }

                // Privacy & Encrypted Backup Card
                SunkitaCard {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Fingerprint,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp),
                                )
                                Text(
                                    text = stringResource(R.string.privacy_backup_section),
                                    style = MaterialTheme.typography.titleLarge,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                            }
                            StatusPill(
                                text = if (settings.biometricLockEnabled) "Locked" else "Open",
                                containerColor = if (settings.biometricLockEnabled) {
                                    MaterialTheme.colorScheme.primaryContainer
                                } else {
                                    SunkitaColors.semantic.surfaceContainer
                                },
                                contentColor = if (settings.biometricLockEnabled) {
                                    MaterialTheme.colorScheme.onPrimaryContainer
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                            )
                        }

                        TogglePreferenceRow(
                            label = "Biometric / Screen Lock (re-lock every time)",
                            checked = settings.biometricLockEnabled,
                            enabled = true,
                            onCheckedChange = { enable ->
                                if (enable) {
                                    if (!BiometricAuthHelper.canAuthenticate(context)) {
                                        showEnrollLockDialog = true
                                    } else {
                                        onRequestEnableLock {
                                            onToggleBiometricLock(true)
                                        }
                                    }
                                } else {
                                    onToggleBiometricLock(false)
                                }
                            },
                        )

                        Text(
                            text = "Uses your Android fingerprint, face, or device PIN/pattern. Locks automatically every time you leave Sunkita and hides previews in recent apps.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )

                        Text(
                            text = "Automatic encrypted on-device persistence is always on (Android Keystore AES-256-GCM). All plans, labs, templates, recipes, and settings carry forward privately across app upgrades.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )

                        Text(
                            text = "Manual backup · Last export: ${settings.lastBackupLabel}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Button(
                                onClick = {
                                    exportPassphrase = ""
                                    exportConfirm = ""
                                    exportError = null
                                    showExportDialog = true
                                },
                                enabled = !isBusyBackup,
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("btn_export_backup"),
                            ) {
                                if (isBusyBackup) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(16.dp),
                                        strokeWidth = 2.dp,
                                        color = MaterialTheme.colorScheme.onPrimary,
                                    )
                                } else {
                                    Icon(Icons.Outlined.Backup, contentDescription = null, modifier = Modifier.size(18.dp))
                                }
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Export", style = MaterialTheme.typography.labelLarge)
                            }

                            OutlinedButton(
                                onClick = { openBackupLauncher.launch(arrayOf("application/json", "application/octet-stream", "*/*")) },
                                enabled = !isBusyBackup,
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, SunkitaColors.semantic.border),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("btn_restore_backup"),
                            ) {
                                Icon(
                                    Icons.Outlined.Restore,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Restore", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurface)
                            }
                        }
                    }
                }

                // Real Food Composition Sources Card
                SettingsFoodSourcesSection(
                    settings = settings,
                    foodSources = foodSources,
                    totalFoodCount = totalFoodCount,
                    planCount = planCount,
                    isSyncing = isSyncing,
                    onSyncAll = onSyncNow,
                    onSyncSource = onSyncSource,
                    onImportDataset = onImportDataset,
                    onSaveUsdaApiKey = onSaveUsdaApiKey,
                    onSaveCustomDatasetsUrl = onSaveCustomDatasetsUrl,
                )

                // PDF & Dietitian Profile Card
                var dtName by remember(settings.dietitianName) { mutableStateOf(settings.dietitianName) }
                var dtDesignation by remember(settings.dietitianDesignation) { mutableStateOf(settings.dietitianDesignation) }
                var dtPhone by remember(settings.dietitianPhone) { mutableStateOf(settings.dietitianPhone) }
                var dtEmail by remember(settings.dietitianEmail) { mutableStateOf(settings.dietitianEmail) }

                SunkitaCard {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = "PDF & Dietitian Profile",
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = "Printed in the footer of exported patient diet plans, recipes, and templates.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )

                        TogglePreferenceRow(
                            label = "Show Macros on Patient PDFs (default off)",
                            checked = settings.showMacrosOnPdfDefault,
                            enabled = true,
                            onCheckedChange = onToggleShowMacrosOnPdfDefault,
                        )

                        OutlinedTextField(
                            value = dtName,
                            onValueChange = { dtName = it },
                            label = { Text("Dietitian Name") },
                            placeholder = { Text("e.g., Dr. Ananya Rao") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("settings_dietitian_name"),
                        )
                        OutlinedTextField(
                            value = dtDesignation,
                            onValueChange = { dtDesignation = it },
                            label = { Text("Designation") },
                            placeholder = { Text("e.g., Clinical Dietitian, M.Sc. RD") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("settings_dietitian_designation"),
                        )
                        OutlinedTextField(
                            value = dtPhone,
                            onValueChange = { dtPhone = it },
                            label = { Text("Contact Number") },
                            placeholder = { Text("+91 ...") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                            modifier = Modifier.fillMaxWidth().testTag("settings_dietitian_phone"),
                        )
                        OutlinedTextField(
                            value = dtEmail,
                            onValueChange = { dtEmail = it },
                            label = { Text("Email") },
                            placeholder = { Text("dietitian@clinic.org") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                            modifier = Modifier.fillMaxWidth().testTag("settings_dietitian_email"),
                        )
                        Button(
                            onClick = { onSaveDietitianProfile(dtName, dtDesignation, dtPhone, dtEmail) },
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                            modifier = Modifier.fillMaxWidth().height(48.dp).testTag("settings_save_dietitian_profile"),
                        ) {
                            Text("Save Dietitian Profile", style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }

                // Clinical Defaults Card
                SunkitaCard {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Defaults", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface)

                        TogglePreferenceRow(
                            label = "Auto-sync on Wi-Fi (WorkManager)",
                            checked = settings.autoSyncOnWifi,
                            enabled = true,
                            onCheckedChange = onToggleAutoSync,
                        )

                        TogglePreferenceRow(
                            label = "Hide Labs on PDF",
                            checked = settings.hideLabsOnPdf,
                            enabled = true,
                            onCheckedChange = onToggleHideLabs,
                        )

                        ClinicalDropdownField(
                            label = "Energy Equation",
                            selected = settings.defaultEquation,
                            options = listOf("ICMR-NIN 2020", "Mifflin-St Jeor", "Adjusted BW"),
                            onSelected = onEquationSelected,
                        )

                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = stringResource(R.string.measurement_units_label),
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                MeasurementSystem.entries.forEach { sys ->
                                    FilterChipPill(
                                        label = sys.label,
                                        selected = settings.measurementSystem == sys,
                                        onClick = { onMeasurementSystemSelected(sys) },
                                        modifier = Modifier.testTag("unit_system_${sys.name.lowercase()}"),
                                    )
                                }
                            }
                        }
                    }
                }

                SettingsSupportSection(
                    isCheckingUpdates = isCheckingUpdates,
                    availableUpdate = availableUpdate,
                    onCheckForUpdates = onCheckForUpdates,
                    onDismissUpdate = onDismissUpdate,
                    onShowMessage = onShowMessage,
                )

                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }

    // Export Passphrase Dialog
    if (showExportDialog) {
        AlertDialog(
            onDismissRequest = {
                showExportDialog = false
                exportPassphrase = ""
                exportConfirm = ""
                exportError = null
            },
            containerColor = MaterialTheme.colorScheme.surface,
            title = {
                Text(stringResource(R.string.action_export_backup), style = MaterialTheme.typography.titleLarge)
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Choose a passphrase (at least ${EncryptedBackupManager.MIN_PASSPHRASE_LENGTH} characters). You will need it to restore this backup.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    OutlinedTextField(
                        value = exportPassphrase,
                        onValueChange = { exportPassphrase = it; exportError = null },
                        label = { Text("Passphrase") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        modifier = Modifier.fillMaxWidth().testTag("export_passphrase_input"),
                    )
                    OutlinedTextField(
                        value = exportConfirm,
                        onValueChange = { exportConfirm = it; exportError = null },
                        label = { Text("Confirm Passphrase") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        modifier = Modifier.fillMaxWidth().testTag("export_passphrase_confirm"),
                    )
                    if (!exportError.isNullOrBlank()) {
                        Text(
                            text = exportError.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            color = SunkitaColors.semantic.error,
                        )
                    }
                }
            },
            dismissButton = {
                OutlinedButton(
                    onClick = {
                        showExportDialog = false
                        exportPassphrase = ""
                        exportConfirm = ""
                    },
                    shape = RoundedCornerShape(10.dp),
                ) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        when {
                            exportPassphrase.length < EncryptedBackupManager.MIN_PASSPHRASE_LENGTH ->
                                exportError = "Passphrase must be at least ${EncryptedBackupManager.MIN_PASSPHRASE_LENGTH} characters."
                            exportPassphrase != exportConfirm ->
                                exportError = "Passphrases do not match."
                            else -> {
                                showExportDialog = false
                                val stamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())
                                createBackupLauncher.launch("Sunkita_Backup_$stamp.sunkita.json")
                            }
                        }
                    },
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.testTag("confirm_export_passphrase_button"),
                ) {
                    Text("Choose Location")
                }
            },
        )
    }

    // Restore Passphrase Dialog
    val activeRestoreUri = pendingRestoreUri
    if (activeRestoreUri != null) {
        AlertDialog(
            onDismissRequest = {
                pendingRestoreUri = null
                restorePassphrase = ""
                restoreError = null
            },
            containerColor = MaterialTheme.colorScheme.surface,
            title = {
                Text("Unlock Backup File", style = MaterialTheme.typography.titleLarge)
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Enter the passphrase used when this encrypted backup was created.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    OutlinedTextField(
                        value = restorePassphrase,
                        onValueChange = { restorePassphrase = it; restoreError = null },
                        label = { Text("Passphrase") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        modifier = Modifier.fillMaxWidth().testTag("restore_passphrase_input"),
                    )
                    if (!restoreError.isNullOrBlank()) {
                        Text(
                            text = restoreError.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            color = SunkitaColors.semantic.error,
                        )
                    }
                }
            },
            dismissButton = {
                OutlinedButton(
                    onClick = {
                        pendingRestoreUri = null
                        restorePassphrase = ""
                    },
                    shape = RoundedCornerShape(10.dp),
                ) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val pwd = restorePassphrase
                        onDecryptBackup(activeRestoreUri, pwd) { result ->
                            result.onSuccess { snapshot ->
                                pendingRestoreUri = null
                                restorePassphrase = ""
                                restoreError = null
                                previewRestoreSnapshot = snapshot
                            }.onFailure { err ->
                                restoreError = err.message ?: "Unable to decrypt backup."
                            }
                        }
                    },
                    shape = RoundedCornerShape(10.dp),
                    enabled = !isBusyBackup && restorePassphrase.isNotEmpty(),
                    modifier = Modifier.testTag("unlock_backup_button"),
                ) {
                    Text("Verify")
                }
            },
        )
    }

    // Confirm Restore Preview Dialog
    val snapshotToRestore = previewRestoreSnapshot
    if (snapshotToRestore != null) {
        AlertDialog(
            onDismissRequest = { previewRestoreSnapshot = null },
            containerColor = MaterialTheme.colorScheme.surface,
            title = {
                Text("Restore Backup?", style = MaterialTheme.typography.titleLarge)
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Backup verified successfully.",
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = SunkitaColors.semantic.success,
                    )
                    Text(
                        text = "Contains: ${snapshotToRestore.summaryLabel}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = "Exported: ${snapshotToRestore.exportedAt}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = "Restoring replaces current local plans, templates, and recipes atomically.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            },
            dismissButton = {
                OutlinedButton(
                    onClick = { previewRestoreSnapshot = null },
                    shape = RoundedCornerShape(10.dp),
                ) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val snap = snapshotToRestore
                        previewRestoreSnapshot = null
                        onConfirmRestore(snap)
                    },
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.testTag("confirm_restore_apply_button"),
                ) {
                    Text("Restore Now")
                }
            },
        )
    }

    if (showEnrollLockDialog) {
        AlertDialog(
            onDismissRequest = { showEnrollLockDialog = false },
            containerColor = MaterialTheme.colorScheme.surface,
            title = {
                Text("Set Up Device Screen Lock", style = MaterialTheme.typography.titleLarge)
            },
            text = {
                Text(
                    text = "Sunkita protects patient plans with your Android screen lock or biometrics (fingerprint, face, PIN, pattern, or password). Set one up in Android Security Settings, then return here to turn on App Lock.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            },
            dismissButton = {
                OutlinedButton(
                    onClick = { showEnrollLockDialog = false },
                    shape = RoundedCornerShape(10.dp),
                ) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showEnrollLockDialog = false
                        BiometricAuthHelper.openSecuritySettings(context)
                    },
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.testTag("btn_open_security_settings"),
                ) {
                    Text("Open Security Settings")
                }
            },
        )
    }
}

@Composable
private fun TogglePreferenceRow(
    label: String,
    checked: Boolean,
    enabled: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = SunkitaColors.semantic.surfaceDim,
        border = BorderStroke(1.dp, SunkitaColors.semantic.border),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = enabled) { onCheckedChange(!checked) },
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodySmall,
                color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f).padding(end = 8.dp),
            )
            Checkbox(
                checked = checked,
                enabled = enabled,
                onCheckedChange = onCheckedChange,
                colors = CheckboxDefaults.colors(checkedColor = MaterialTheme.colorScheme.primary),
            )
        }
    }
}
