package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.BugReport
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.Feedback
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.SystemUpdate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.R
import com.example.ui.components.StatusPill
import com.example.ui.components.SunkitaBrandLogo
import com.example.ui.components.SunkitaCard
import com.example.ui.theme.SunkitaColors
import com.example.util.AppUpdateChecker
import com.example.util.ReleaseUpdateInfo

@Composable
fun SettingsSupportSection(
    isCheckingUpdates: Boolean,
    availableUpdate: ReleaseUpdateInfo?,
    onCheckForUpdates: () -> Unit,
    onDismissUpdate: () -> Unit,
    onShowMessage: (String) -> Unit,
) {
    val context = LocalContext.current
    var showAboutApp by remember { mutableStateOf(false) }
    var showAboutDeveloper by remember { mutableStateOf(false) }

    val versionLabel = "v${BuildConfig.VERSION_NAME} (build ${BuildConfig.VERSION_CODE})"
    val devUrl = BuildConfig.DEVELOPER_GITHUB_URL
    val repoUrl = BuildConfig.REPO_URL

    SunkitaCard {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.about_support_section),
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                StatusPill(
                    text = "v${BuildConfig.VERSION_NAME}",
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                )
            }

            // Version Display Row
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = SunkitaColors.semantic.surfaceDim,
                border = BorderStroke(1.dp, SunkitaColors.semantic.border),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(R.string.label_app_version),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = versionLabel,
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
            }

            // Check for Updates
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = SunkitaColors.semantic.surfaceDim,
                border = BorderStroke(1.dp, SunkitaColors.semantic.border),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(enabled = !isCheckingUpdates, onClick = onCheckForUpdates)
                    .testTag("settings_check_updates"),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.SystemUpdate,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp),
                        )
                        Text(
                            text = if (isCheckingUpdates) {
                                stringResource(R.string.action_checking_updates)
                            } else {
                                stringResource(R.string.action_check_updates)
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                    if (isCheckingUpdates) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    } else {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            SupportActionRow(
                icon = Icons.Outlined.Info,
                label = stringResource(R.string.action_about_app),
                testTag = "settings_about_app",
                onClick = { showAboutApp = true },
            )

            SupportActionRow(
                icon = Icons.Outlined.BugReport,
                label = stringResource(R.string.action_report_bug),
                testTag = "settings_report_bug",
                onClick = {
                    val ok = AppUpdateChecker.launchSupportEmail(context, isBugReport = true)
                    if (!ok) {
                        onShowMessage("No email app found. Email ${BuildConfig.SUPPORT_EMAIL}")
                    }
                },
            )

            SupportActionRow(
                icon = Icons.Outlined.Feedback,
                label = stringResource(R.string.action_send_feedback),
                testTag = "settings_send_feedback",
                onClick = {
                    val ok = AppUpdateChecker.launchSupportEmail(context, isBugReport = false)
                    if (!ok) {
                        onShowMessage("No email app found. Email ${BuildConfig.SUPPORT_EMAIL}")
                    }
                },
            )

            SupportActionRow(
                icon = Icons.Outlined.Code,
                label = stringResource(R.string.action_about_developer),
                testTag = "settings_about_developer",
                onClick = { showAboutDeveloper = true },
            )
        }
    }

    // About App Dialog
    if (showAboutApp) {
        AlertDialog(
            onDismissRequest = { showAboutApp = false },
            containerColor = MaterialTheme.colorScheme.surface,
            title = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SunkitaBrandLogo(height = 30.dp)
                    Text(
                        text = stringResource(R.string.brand_tagline),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Version $versionLabel",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Text(
                        text = "Offline-first clinical nutrition workspace built for Indian dietitians. Combines IFCT 2017, Anuvaad INDB, USDA, and UK CoFID references with RAW vs. COOKED separation, Asian Indian BMI cutoffs, electrolyte guardrails, PDF preview/printing, and AES-256-GCM encrypted backups.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = "Patient data remains strictly local on your device.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = { showAboutApp = false },
                    shape = RoundedCornerShape(10.dp),
                ) {
                    Text(stringResource(R.string.action_close))
                }
            },
        )
    }

    // About Developer Dialog
    if (showAboutDeveloper) {
        AlertDialog(
            onDismissRequest = { showAboutDeveloper = false },
            containerColor = MaterialTheme.colorScheme.surface,
            title = {
                Text(stringResource(R.string.action_about_developer), style = MaterialTheme.typography.titleLarge)
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Sunkita is developed and maintained to give clinical nutritionists a fast, private, offline-first Android tool.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    if (devUrl.startsWith("https://")) {
                        Text(
                            text = devUrl,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    } else {
                        Text(
                            text = "GitHub profile link is injected automatically when built via GitHub Actions.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Text(
                        text = "Support: ${BuildConfig.SUPPORT_EMAIL}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            },
            dismissButton = {
                OutlinedButton(
                    onClick = { showAboutDeveloper = false },
                    shape = RoundedCornerShape(10.dp),
                ) {
                    Text(stringResource(R.string.action_close))
                }
            },
            confirmButton = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Button(
                        onClick = {
                            if (!AppUpdateChecker.openHttpsUrl(context, devUrl)) {
                                onShowMessage("GitHub profile link available in GitHub Actions builds.")
                            }
                        },
                        enabled = devUrl.startsWith("https://"),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.testTag("developer_open_github_button"),
                    ) {
                        Text(stringResource(R.string.action_open_github_profile))
                    }
                    if (repoUrl.startsWith("https://")) {
                        OutlinedButton(
                            onClick = { AppUpdateChecker.openHttpsUrl(context, repoUrl) },
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.testTag("developer_open_repo_button"),
                        ) {
                            Text(stringResource(R.string.action_view_repository))
                        }
                    }
                }
            },
        )
    }

    // Update Available Dialog
    if (availableUpdate != null) {
        AlertDialog(
            onDismissRequest = onDismissUpdate,
            containerColor = MaterialTheme.colorScheme.surface,
            title = {
                Text(
                    text = "Update Available · v${availableUpdate.versionName}",
                    style = MaterialTheme.typography.titleLarge,
                )
            },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (availableUpdate.builtAtUtc.isNotBlank() || availableUpdate.apkSizeLabel.isNotBlank()) {
                        Text(
                            text = listOf(availableUpdate.builtAtUtc, availableUpdate.apkSizeLabel)
                                .filter { it.isNotBlank() }
                                .joinToString(" · "),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                    if (availableUpdate.summary.isNotBlank()) {
                        Text(
                            text = availableUpdate.summary,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                    ReleaseNotesGroup("Features", availableUpdate.features)
                    ReleaseNotesGroup("Fixes", availableUpdate.fixes)
                    ReleaseNotesGroup("Improvements", availableUpdate.improvements)
                    if (availableUpdate.apkSha256.isNotBlank()) {
                        HorizontalDivider(color = SunkitaColors.semantic.borderSubtle)
                        Text(
                            text = "SHA-256: ${availableUpdate.apkSha256.take(20)}…",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            },
            dismissButton = {
                OutlinedButton(
                    onClick = onDismissUpdate,
                    shape = RoundedCornerShape(10.dp),
                ) {
                    Text(stringResource(R.string.action_close))
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val opened = AppUpdateChecker.openHttpsUrl(context, availableUpdate.apkDownloadUrl)
                        if (!opened) {
                            onShowMessage("Unable to open update download link.")
                        }
                        onDismissUpdate()
                    },
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                    modifier = Modifier.testTag("update_download_button"),
                ) {
                    Text(stringResource(R.string.action_download_update))
                }
            },
        )
    }
}

@Composable
private fun SupportActionRow(
    icon: ImageVector,
    label: String,
    testTag: String,
    onClick: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = SunkitaColors.semantic.surfaceDim,
        border = BorderStroke(1.dp, SunkitaColors.semantic.border),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag(testTag),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.weight(1f),
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp),
                )
                Text(
                    text = label,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
            Icon(
                imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun ReleaseNotesGroup(title: String, items: List<String>) {
    if (items.isEmpty()) return
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
            color = MaterialTheme.colorScheme.onSurface,
        )
        items.forEach { bullet ->
            Text(
                text = "• $bullet",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
