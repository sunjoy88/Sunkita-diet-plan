package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Print
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.ClinicalEngine
import com.example.ui.BuilderTab
import com.example.ui.DraftPlanState
import com.example.ui.SunkitaViewModel
import com.example.ui.components.MacroDonutRingChart
import com.example.ui.components.SunkitaCard
import com.example.ui.theme.SunkitaColors
import kotlin.math.roundToInt

@Composable
fun ReviewExportTab(
    draft: DraftPlanState,
    viewModel: SunkitaViewModel,
    onSavePlan: () -> Unit,
    onSaveAsTemplate: () -> Unit,
    onPreviewPdf: () -> Unit = {},
    onSharePdf: () -> Unit = {},
) {
    val totalDays = draft.totalDays.coerceIn(1, 7)
    val totals = remember(draft.meals, totalDays) {
        ClinicalEngine.averageDailyTotals(draft.meals, totalDays)
    }
    val activeAlerts = remember(draft.labs, draft.conditions, draft.sodiumLimitMg, draft.potassiumLimitMg, totals) {
        com.example.data.ClinicalValidator.computeLabAlerts(
            labs = draft.labs,
            conditions = draft.conditions,
            sodiumLimitMg = draft.sodiumLimitMg,
            potassiumLimitMg = draft.potassiumLimitMg,
            plannedTotals = totals,
        )
    }
    val grouped = remember(draft.meals, draft.activeDay) {
        ClinicalEngine.mealsForDay(draft.meals, draft.activeDay).groupBy { it.slotName }
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // Macro Summary Card with Donut Ring Chart
        SunkitaCard {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = if (totalDays > 1) "Daily Avg ($totalDays-Day)" else "Macro Summary",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = if (draft.targetKcal > 0) {
                            "%,d / %,d kcal".format(totals.kcal.roundToInt(), draft.targetKcal)
                        } else {
                            "%,d kcal (target pending)".format(totals.kcal.roundToInt())
                        },
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = if (draft.targetKcal > 0) SunkitaColors.semantic.success else SunkitaColors.semantic.warning,
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    MacroDonutRingChart(
                        totalKcal = totals.kcal.roundToInt(),
                        carbsG = totals.carbsG,
                        proteinG = totals.proteinG,
                        fatG = totals.fatG,
                        fibreG = totals.fibreG,
                    )

                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        MacroLegendRow("Carbs", MaterialTheme.colorScheme.primary, "${totals.carbsG.roundToInt()} g (${totals.carbsPct}%)")
                        MacroLegendRow("Protein", SunkitaColors.semantic.accent, "${totals.proteinG.roundToInt()} g (${totals.proteinPct}%)")
                        MacroLegendRow("Fat", SunkitaColors.semantic.warning, "${totals.fatG.roundToInt()} g (${totals.fatPct}%)")
                        MacroLegendRow("Fibre", MaterialTheme.colorScheme.outline, "${totals.fibreG.roundToInt()} g")
                    }
                }

                if (activeAlerts.isNotEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = SunkitaColors.semantic.errorContainer,
                        border = BorderStroke(1.dp, SunkitaColors.semantic.border),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(
                                modifier = Modifier.weight(1f).padding(end = 8.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                activeAlerts.forEach { alert ->
                                    Text(
                                        text = alert.message,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = SunkitaColors.semantic.error,
                                    )
                                }
                            }
                            Surface(
                                onClick = { viewModel.updateDraft { it.copy(activeTab = BuilderTab.PLAN) } },
                                shape = RoundedCornerShape(8.dp),
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(1.dp, SunkitaColors.semantic.border),
                            ) {
                                Text(
                                    text = "Fix",
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                )
                            }
                        }
                    }
                }
            }
        }

        // Recommended Oil, Water & Advice Preview
        if (draft.recommendedOil.isNotBlank() || draft.recommendedWater.isNotBlank() || draft.nutritionistAdvice.isNotBlank()) {
            SunkitaCard {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Clinical Guidance",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    if (draft.recommendedOil.isNotBlank()) {
                        Text("Recommended Oil: ${draft.recommendedOil}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface)
                    }
                    if (draft.recommendedWater.isNotBlank()) {
                        Text("Water Intake: ${draft.recommendedWater}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface)
                    }
                    if (draft.nutritionistAdvice.isNotBlank()) {
                        Text(draft.nutritionistAdvice, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }

        // Full-Day Schedule Section Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = if (totalDays > 1) "Day ${draft.activeDay} Schedule ($totalDays Days Total)" else "Schedule",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = "Edit",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable { viewModel.updateDraft { it.copy(activeTab = BuilderTab.PLAN) } }
                    .padding(horizontal = 8.dp, vertical = 6.dp),
            )
        }

        if (grouped.isEmpty()) {
            SunkitaCard {
                Text(
                    text = "No meals added yet. Go to Diet Plan tab to build this schedule.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        } else {
            grouped.forEach { (slot, slotMeals) ->
                val slotKcal = slotMeals.sumOf { it.kcal }.roundToInt()
                SunkitaCard {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "$slot · $slotKcal kcal",
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = "${slotMeals.size} ${if (slotMeals.size == 1) "item" else "items"}",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        slotMeals.forEachIndexed { idx, meal ->
                            if (idx > 0) HorizontalDivider(color = SunkitaColors.semantic.borderSubtle)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 2.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(meal.foodName, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface)
                                Text(meal.measureLabel, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        }

        // Privacy Controls & Actions
        SunkitaCard {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { viewModel.updateDraft { it.copy(showMacrosOnPdf = !it.showMacrosOnPdf) } }
                        .padding(vertical = 4.dp)
                        .testTag("toggle_show_macros_pdf"),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                        Text(
                            text = "Show Macros on Patient PDF",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = "Off by default for cleaner patient handouts",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Checkbox(
                        checked = draft.showMacrosOnPdf,
                        onCheckedChange = { checked -> viewModel.updateDraft { it.copy(showMacrosOnPdf = checked) } },
                        colors = CheckboxDefaults.colors(checkedColor = MaterialTheme.colorScheme.primary),
                    )
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { viewModel.updateDraft { it.copy(hideLabsOnPdf = !it.hideLabsOnPdf) } }
                        .padding(vertical = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Hide Lab Values on Patient PDF",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Checkbox(
                        checked = draft.hideLabsOnPdf,
                        onCheckedChange = { checked -> viewModel.updateDraft { it.copy(hideLabsOnPdf = checked) } },
                        colors = CheckboxDefaults.colors(checkedColor = MaterialTheme.colorScheme.primary),
                    )
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { viewModel.updateDraft { it.copy(passwordProtectPdf = !it.passwordProtectPdf) } }
                        .padding(vertical = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Password Protect PDF",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Checkbox(
                        checked = draft.passwordProtectPdf,
                        onCheckedChange = { checked -> viewModel.updateDraft { it.copy(passwordProtectPdf = checked) } },
                        colors = CheckboxDefaults.colors(checkedColor = MaterialTheme.colorScheme.primary),
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Surface(
                        onClick = onSavePlan,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("review_save_button"),
                        shape = RoundedCornerShape(12.dp),
                        color = SunkitaColors.semantic.surfaceContainer,
                        border = BorderStroke(1.dp, SunkitaColors.semantic.border),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text("Save", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurface)
                        }
                    }
                    Surface(
                        onClick = onSaveAsTemplate,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("review_template_button"),
                        shape = RoundedCornerShape(12.dp),
                        color = SunkitaColors.semantic.surfaceContainer,
                        border = BorderStroke(1.dp, SunkitaColors.semantic.border),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text("Template", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurface)
                        }
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Surface(
                        onClick = onPreviewPdf,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("review_preview_print_button"),
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.primaryContainer,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Print,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Preview / Print",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                            )
                        }
                    }

                    Surface(
                        onClick = onSharePdf,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("review_share_pdf_button"),
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.primary,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Share,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Share PDF",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onPrimary,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MacroLegendRow(label: String, dotColor: Color, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Box(
                modifier = Modifier
                    .size(10.dp)
                    .clip(CircleShape)
                    .background(dotColor),
            )
            Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Text(value, style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold), color = MaterialTheme.colorScheme.onSurface)
    }
}
