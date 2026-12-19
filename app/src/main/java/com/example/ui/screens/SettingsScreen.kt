package com.example.ui.screens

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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.ClinicalSettings
import com.example.ui.components.StatusPill
import com.example.ui.components.SunkitaCard
import com.example.ui.components.SunkitaTopHeader
import com.example.ui.theme.SunkitaColors

@Composable
fun SettingsScreen(
    settings: ClinicalSettings,
    planCount: Int,
    isSyncing: Boolean,
    onLogoClick: () -> Unit,
    onSyncNow: () -> Unit,
    onToggleAutoSync: (Boolean) -> Unit,
    onToggleHideLabs: (Boolean) -> Unit,
    onEquationSelected: (String) -> Unit,
) {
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

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = stringResource(R.string.nav_settings),
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )

            // Sync Status Card
            SunkitaCard {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("Sync", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface)
                        StatusPill(
                            text = if (isSyncing) stringResource(R.string.syncing_badge) else stringResource(R.string.synced_badge),
                            containerColor = if (isSyncing) SunkitaColors.semantic.warningContainer else SunkitaColors.semantic.successContainer,
                            contentColor = if (isSyncing) SunkitaColors.semantic.warning else SunkitaColors.semantic.success,
                        )
                    }

                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = SunkitaColors.semantic.successContainer,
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
                                    .background(SunkitaColors.semantic.success),
                            )
                            Column {
                                Text("Offline Ready", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurface)
                                Text(
                                    text = "14,820 foods · $planCount plans · Last sync ${settings.lastSyncLabel}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }

                    // Connected Food Databases
                    DatabaseSourceRow("ICMR-NIN IFCT 2017", "v2024.2 · 528 raw items")
                    DatabaseSourceRow("Anuvaad INDB", "v1.4 · 1,014 cooked dishes")
                    DatabaseSourceRow("USDA & UK CoFID", "13,278 global items")

                    Button(
                        onClick = onSyncNow,
                        enabled = !isSyncing,
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                        contentPadding = PaddingValues(vertical = 12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("btn_sync_now"),
                    ) {
                        Icon(Icons.Outlined.Sync, contentDescription = null, modifier = Modifier.size(20.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (isSyncing) stringResource(R.string.action_syncing) else stringResource(R.string.action_sync),
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }
                }
            }

            // Clinical Defaults Card
            SunkitaCard {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Defaults", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface)

                    TogglePreferenceRow(
                        label = "Auto-sync on Wi-Fi",
                        checked = settings.autoSyncOnWifi,
                        onCheckedChange = onToggleAutoSync,
                    )

                    TogglePreferenceRow(
                        label = "Hide Labs on PDF",
                        checked = settings.hideLabsOnPdf,
                        onCheckedChange = onToggleHideLabs,
                    )

                    ClinicalDropdownField(
                        label = "Energy Equation",
                        selected = settings.defaultEquation,
                        options = listOf("ICMR-NIN 2020", "Mifflin-St Jeor", "Adjusted BW"),
                        onSelected = onEquationSelected,
                    )
                }
            }
            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

@Composable
private fun DatabaseSourceRow(title: String, subtitle: String) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, SunkitaColors.semantic.border),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurface)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            StatusPill(
                text = "Synced",
                containerColor = SunkitaColors.semantic.successContainer,
                contentColor = SunkitaColors.semantic.success,
            )
        }
    }
}

@Composable
private fun TogglePreferenceRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = SunkitaColors.semantic.surfaceDim,
        border = BorderStroke(1.dp, SunkitaColors.semantic.border),
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) },
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface)
            Checkbox(
                checked = checked,
                onCheckedChange = onCheckedChange,
                colors = CheckboxDefaults.colors(checkedColor = MaterialTheme.colorScheme.primary),
            )
        }
    }
}
