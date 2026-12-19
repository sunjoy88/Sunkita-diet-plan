package com.example.ui.screens

import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CloudDownload
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material.icons.outlined.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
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
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.ClinicalSettings
import com.example.data.model.FoodSourceEntity
import com.example.data.model.FoodSourceIds
import com.example.data.model.FoodSourceStatus
import com.example.ui.components.FilterChipPill
import com.example.ui.components.StatusPill
import com.example.ui.components.SunkitaCard
import com.example.ui.theme.SunkitaColors
import com.example.util.FoodDataSyncManager

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsFoodSourcesSection(
    settings: ClinicalSettings,
    foodSources: List<FoodSourceEntity>,
    totalFoodCount: Int,
    planCount: Int,
    isSyncing: Boolean,
    onSyncAll: () -> Unit,
    onSyncSource: (String) -> Unit,
    onImportDataset: (sourceId: String, uri: Uri, fileName: String, replaceExisting: Boolean) -> Unit,
    onSaveUsdaApiKey: (String) -> Unit,
    onSaveCustomDatasetsUrl: (String) -> Unit,
) {
    val context = LocalContext.current
    var showImportDialog by remember { mutableStateOf(false) }
    var importTargetSource by remember { mutableStateOf(FoodSourceIds.IFCT) }
    var importReplaceExisting by remember { mutableStateOf(false) }

    var showUsdaKeyDialog by remember { mutableStateOf(false) }
    var usdaKeyInput by remember(settings.usdaApiKey) { mutableStateOf(settings.usdaApiKey) }

    var showHostUrlDialog by remember { mutableStateOf(false) }
    var hostUrlInput by remember(settings.customDatasetsUrl) { mutableStateOf(settings.customDatasetsUrl) }
    var hostUrlError by remember { mutableStateOf<String?>(null) }

    val openDatasetLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            val fileName = resolveFileName(context, uri) ?: "dataset.csv"
            onImportDataset(importTargetSource, uri, fileName, importReplaceExisting)
        }
    }

    val resolvedHost = remember(settings.customDatasetsUrl) {
        FoodDataSyncManager.resolveDatasetsBaseUrl(settings.customDatasetsUrl)
    }
    val statusDotColor = when {
        isSyncing -> SunkitaColors.semantic.warning
        totalFoodCount > 0 -> SunkitaColors.semantic.success
        else -> SunkitaColors.semantic.warning
    }
    val headerBadge = when {
        isSyncing -> stringResource(R.string.syncing_badge) to (SunkitaColors.semantic.warningContainer to SunkitaColors.semantic.warning)
        totalFoodCount > 0 -> stringResource(R.string.synced_badge) to (SunkitaColors.semantic.successContainer to SunkitaColors.semantic.success)
        else -> "Not synced" to (SunkitaColors.semantic.warningContainer to SunkitaColors.semantic.warning)
    }

    SunkitaCard {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Food Sources",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                StatusPill(
                    text = headerBadge.first,
                    containerColor = headerBadge.second.first,
                    contentColor = headerBadge.second.second,
                )
            }

            // Real on-device summary banner
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = if (totalFoodCount > 0) SunkitaColors.semantic.successContainer else SunkitaColors.semantic.warningContainer,
                border = BorderStroke(1.dp, SunkitaColors.semantic.border),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(10.dp)
                            .clip(CircleShape)
                            .background(statusDotColor),
                    )
                    Column {
                        Text(
                            text = if (totalFoodCount > 0) "Offline Ready" else "Setup Required",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = "%,d foods · %d plans · Last sync: %s".format(
                                totalFoodCount,
                                planCount,
                                settings.lastSyncLabel,
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            // Live rows for all 4 authoritative sources
            val orderedSources = remember(foodSources) {
                val rank = listOf(FoodSourceIds.IFCT, FoodSourceIds.INDB, FoodSourceIds.USDA, FoodSourceIds.COFID)
                foodSources.sortedBy { rank.indexOf(it.sourceId).let { idx -> if (idx < 0) 99 else idx } }
            }
            orderedSources.forEach { src ->
                RealFoodSourceRow(
                    source = src,
                    hasPersonalUsdaKey = src.sourceId == FoodSourceIds.USDA && settings.usdaApiKey.isNotBlank(),
                    isSyncingGlobal = isSyncing,
                    onRetry = {
                        if (src.sourceId == FoodSourceIds.USDA) {
                            usdaKeyInput = settings.usdaApiKey
                            showUsdaKeyDialog = true
                        } else {
                            onSyncSource(src.sourceId)
                        }
                    },
                )
            }

            // Primary actions: Sync All & Offline Import
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Button(
                    onClick = onSyncAll,
                    enabled = !isSyncing,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                    contentPadding = PaddingValues(vertical = 12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("btn_sync_now"),
                ) {
                    Icon(Icons.Outlined.Sync, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (isSyncing) stringResource(R.string.action_syncing) else "Sync All",
                        style = MaterialTheme.typography.labelLarge,
                    )
                }

                OutlinedButton(
                    onClick = { showImportDialog = true },
                    enabled = !isSyncing,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, SunkitaColors.semantic.border),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("btn_import_dataset"),
                ) {
                    Icon(
                        Icons.Outlined.UploadFile,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Import CSV/JSON", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurface)
                }
            }

            // Secondary config row: USDA Key & Manifest Host
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedButton(
                    onClick = {
                        usdaKeyInput = settings.usdaApiKey
                        showUsdaKeyDialog = true
                    },
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, SunkitaColors.semantic.border),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("btn_usda_key"),
                ) {
                    Icon(Icons.Outlined.Key, contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (settings.usdaApiKey.isBlank()) "USDA Key" else "USDA Key ✓",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }

                OutlinedButton(
                    onClick = {
                        hostUrlInput = settings.customDatasetsUrl
                        hostUrlError = null
                        showHostUrlDialog = true
                    },
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, SunkitaColors.semantic.border),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("btn_dataset_host"),
                ) {
                    Icon(Icons.Outlined.CloudDownload, contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (resolvedHost.isEmpty()) "Set Host" else "Dataset Host",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
        }
    }

    if (showImportDialog) {
        AlertDialog(
            onDismissRequest = { showImportDialog = false },
            containerColor = MaterialTheme.colorScheme.surface,
            title = { Text("Import Food Dataset", style = MaterialTheme.typography.titleLarge) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Choose which database to load your CSV or JSON file into. Rows are validated before saving.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(FoodSourceIds.IFCT, FoodSourceIds.INDB, FoodSourceIds.USDA, FoodSourceIds.COFID).forEach { id ->
                            FilterChipPill(
                                label = id,
                                selected = importTargetSource == id,
                                onClick = { importTargetSource = id },
                            )
                        }
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Checkbox(
                            checked = importReplaceExisting,
                            onCheckedChange = { importReplaceExisting = it },
                            colors = CheckboxDefaults.colors(checkedColor = MaterialTheme.colorScheme.primary),
                        )
                        Text(
                            text = "Replace existing $importTargetSource rows",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
            },
            dismissButton = {
                OutlinedButton(onClick = { showImportDialog = false }) { Text("Cancel") }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showImportDialog = false
                        openDatasetLauncher.launch(arrayOf("application/json", "text/csv", "text/comma-separated-values", "text/plain", "*/*"))
                    },
                    modifier = Modifier.testTag("btn_confirm_import_source"),
                ) {
                    Text("Pick File")
                }
            },
        )
    }

    if (showUsdaKeyDialog) {
        AlertDialog(
            onDismissRequest = { showUsdaKeyDialog = false },
            containerColor = MaterialTheme.colorScheme.surface,
            title = { Text("USDA FoodData Central Key", style = MaterialTheme.typography.titleLarge) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Sunkita uses the rate-limited public DEMO_KEY by default. For heavier searches, paste your free personal key from fdc.nal.usda.gov. Stored locally only.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    OutlinedTextField(
                        value = usdaKeyInput,
                        onValueChange = { usdaKeyInput = it },
                        label = { Text("API Key (optional)") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier.fillMaxWidth().testTag("usda_api_key_input"),
                    )
                }
            },
            dismissButton = {
                OutlinedButton(onClick = { showUsdaKeyDialog = false }) { Text("Cancel") }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onSaveUsdaApiKey(usdaKeyInput)
                        showUsdaKeyDialog = false
                    },
                    modifier = Modifier.testTag("save_usda_key_button"),
                ) {
                    Text("Save")
                }
            },
        )
    }

    if (showHostUrlDialog) {
        AlertDialog(
            onDismissRequest = { showHostUrlDialog = false },
            containerColor = MaterialTheme.colorScheme.surface,
            title = { Text("Dataset Manifest Host", style = MaterialTheme.typography.titleLarge) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "HTTPS base folder containing datasets-manifest.json and checksummed IFCT/INDB/CoFID packs. Leave blank to use the build default.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    OutlinedTextField(
                        value = hostUrlInput,
                        onValueChange = {
                            hostUrlInput = it
                            hostUrlError = null
                        },
                        label = { Text("HTTPS Base URL") },
                        placeholder = { Text("https://example.github.io/sunkita/datasets") },
                        singleLine = true,
                        isError = hostUrlError != null,
                        supportingText = hostUrlError?.let { err -> { Text(err) } },
                        modifier = Modifier.fillMaxWidth().testTag("dataset_host_url_input"),
                    )
                }
            },
            dismissButton = {
                OutlinedButton(onClick = { showHostUrlDialog = false }) { Text("Cancel") }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val trimmed = hostUrlInput.trim()
                        if (trimmed.isNotEmpty() && !trimmed.startsWith("https://", ignoreCase = true)) {
                            hostUrlError = "URL must start with https://"
                        } else {
                            onSaveCustomDatasetsUrl(trimmed)
                            showHostUrlDialog = false
                        }
                    },
                    modifier = Modifier.testTag("save_dataset_host_button"),
                ) {
                    Text("Save")
                }
            },
        )
    }
}

@Composable
private fun RealFoodSourceRow(
    source: FoodSourceEntity,
    hasPersonalUsdaKey: Boolean,
    isSyncingGlobal: Boolean,
    onRetry: () -> Unit,
) {
    val (pillText, pillBg, pillFg) = when (source.status) {
        FoodSourceStatus.SYNCING -> Triple("Syncing", SunkitaColors.semantic.warningContainer, SunkitaColors.semantic.warning)
        FoodSourceStatus.SYNCED -> Triple("Synced", SunkitaColors.semantic.successContainer, SunkitaColors.semantic.success)
        FoodSourceStatus.ERROR -> Triple("Error", SunkitaColors.semantic.errorContainer, SunkitaColors.semantic.error)
        FoodSourceStatus.LIVE_API -> Triple("Live API", MaterialTheme.colorScheme.primaryContainer, MaterialTheme.colorScheme.onPrimaryContainer)
        else -> Triple("Not synced", SunkitaColors.semantic.surfaceContainer, MaterialTheme.colorScheme.onSurfaceVariant)
    }

    val subtitle = buildString {
        append(source.version)
        append(" · %,d items".format(source.itemCount))
        if (source.sourceId == FoodSourceIds.USDA) {
            append(if (hasPersonalUsdaKey) " · Personal key" else " · DEMO_KEY")
        } else if (source.lastSyncedAtMillis > 0L) {
            append(" · ${source.lastSyncedLabel}")
        }
    }

    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, SunkitaColors.semantic.border),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("food_source_${source.sourceId.lowercase()}"),
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                    Text(source.displayName, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurface)
                    Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                StatusPill(text = pillText, containerColor = pillBg, contentColor = pillFg)
            }
            if (source.errorMessage.isNotBlank()) {
                Text(
                    text = source.errorMessage,
                    style = MaterialTheme.typography.labelSmall,
                    color = SunkitaColors.semantic.error,
                )
                Surface(
                    onClick = onRetry,
                    enabled = !isSyncingGlobal,
                    shape = RoundedCornerShape(6.dp),
                    color = SunkitaColors.semantic.surfaceDim,
                    border = BorderStroke(1.dp, SunkitaColors.semantic.border),
                ) {
                    Text(
                        text = if (source.sourceId == FoodSourceIds.USDA) "Configure Key" else "Retry Sync",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    )
                }
            }
        }
    }
}

private fun resolveFileName(context: android.content.Context, uri: Uri): String? {
    return try {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0) else null
        }
    } catch (_: Exception) {
        null
    }
}
