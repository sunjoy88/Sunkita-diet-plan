package com.example.ui.screens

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
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.VerticalDivider
import com.example.data.ClinicalEngine
import com.example.ui.components.MacroDonutRingChart
import com.example.ui.components.SunkitaCard
import kotlin.math.roundToInt
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.ClinicalValidator
import com.example.data.MeasurementSystem
import com.example.data.model.FoodItemEntity
import com.example.data.model.PlanStatus
import com.example.data.model.RecipeEntity
import com.example.ui.BuilderTab
import com.example.ui.DraftPlanState
import com.example.ui.SunkitaViewModel
import com.example.ui.components.SunkitaTopHeader
import com.example.ui.theme.SunkitaColors

@Composable
fun NewDietPlanScreen(
    draft: DraftPlanState,
    foods: List<FoodItemEntity>,
    recipes: List<RecipeEntity>,
    isSyncing: Boolean,
    viewModel: SunkitaViewModel,
    onLogoClick: () -> Unit,
    onSyncClick: () -> Unit,
    onBackToPlans: () -> Unit,
    onOpenTemplates: () -> Unit,
    onSaveAsTemplate: () -> Unit,
    onPreviewPdf: () -> Unit = {},
    onOpenSyncSettings: () -> Unit = {},
    measurementSystem: MeasurementSystem = MeasurementSystem.METRIC,
) {
    val context = LocalContext.current
    var showDiscardDialog by remember { mutableStateOf(false) }
    val scrollState = rememberScrollState()

    // Auto-save whenever the user navigates away via system Back
    BackHandler {
        viewModel.autoSaveDraftIfActive(silent = false, closeSessionAfter = true)
        onBackToPlans()
    }

    // Ensure leaving the builder route for any reason persists the draft unless discarded
    DisposableEffect(Unit) {
        onDispose {
            viewModel.autoSaveDraftIfActive(silent = true)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        SunkitaTopHeader(
            isSyncing = isSyncing,
            onLogoClick = {
                viewModel.autoSaveDraftIfActive(silent = true, closeSessionAfter = true)
                onLogoClick()
            },
            onSyncClick = {
                viewModel.autoSaveDraftIfActive(silent = true, closeSessionAfter = true)
                onSyncClick()
            },
        )

        BoxWithConstraints(modifier = Modifier.weight(1f).fillMaxWidth()) {
            val isDualPane = maxWidth >= 840.dp

            if (isDualPane) {
                Row(modifier = Modifier.fillMaxSize()) {
                    // Left supporting pane: Patient summary + live nutrition snapshot
                    val totalDays = draft.totalDays.coerceIn(1, 7)
                    val totals = remember(draft.meals, totalDays) {
                        ClinicalEngine.averageDailyTotals(draft.meals, totalDays)
                    }
                    val bmi = remember(draft.heightCm, draft.weightKg) {
                        ClinicalEngine.computeAsianIndianBmi(draft.heightCm, draft.weightKg)
                    }
                    Column(
                        modifier = Modifier
                            .weight(0.34f)
                            .fillMaxHeight()
                            .verticalScroll(rememberScrollState())
                            .padding(start = 16.dp, end = 12.dp, top = 8.dp, bottom = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        SunkitaCard {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(
                                    text = draft.patientName.ifBlank { "Untitled Draft" },
                                    style = MaterialTheme.typography.titleLarge,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                val subtitleParts = buildList {
                                    if (draft.opdId.isNotBlank()) add(draft.opdId)
                                    add(if (draft.age > 0) "${draft.age} yr" else "Age pending")
                                    add(draft.sex)
                                }
                                Text(
                                    text = subtitleParts.joinToString(" · "),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Text(
                                    text = if (bmi.value > 0.0) {
                                        "BMI ${bmi.value} (${bmi.category}) · ${draft.activityLevel}"
                                    } else {
                                        "BMI pending · ${draft.activityLevel}"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                if (draft.conditions.isNotEmpty()) {
                                    Text(
                                        text = draft.conditions.joinToString(" · "),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.primary,
                                    )
                                }
                            }
                        }

                        SunkitaCard {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(
                                    text = if (totalDays > 1) "Daily Avg ($totalDays Days)" else "Live Nutrition Totals",
                                    style = MaterialTheme.typography.titleLarge,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                MacroDonutRingChart(
                                    totalKcal = totals.kcal.roundToInt(),
                                    carbsG = totals.carbsG,
                                    proteinG = totals.proteinG,
                                    fatG = totals.fatG,
                                    fibreG = totals.fibreG,
                                )
                                Text(
                                    text = if (draft.targetKcal > 0) {
                                        "Target: %,d kcal · %s".format(draft.targetKcal, draft.equation)
                                    } else {
                                        "Target pending · ${draft.equation}"
                                    },
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Text(
                                    text = "Na+ ${totals.sodiumMg.roundToInt()}/${draft.sodiumLimitMg} mg · K+ ${totals.potassiumMg.roundToInt()}/${draft.potassiumLimitMg} mg",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (totals.potassiumMg > draft.potassiumLimitMg || totals.sodiumMg > draft.sodiumLimitMg) {
                                        SunkitaColors.semantic.error
                                    } else {
                                        SunkitaColors.semantic.success
                                    },
                                )
                            }
                        }
                    }

                    VerticalDivider(thickness = 1.dp, color = SunkitaColors.semantic.border)

                    // Right active consultation pane
                    Column(
                        modifier = Modifier
                            .weight(0.66f)
                            .fillMaxHeight()
                            .verticalScroll(scrollState)
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        BuilderHeaderAndTabs(
                            draft = draft,
                            viewModel = viewModel,
                            onBackToPlans = {
                                viewModel.autoSaveDraftIfActive(silent = false, closeSessionAfter = true)
                                onBackToPlans()
                            },
                            onShowDiscard = { showDiscardDialog = true },
                        )
                        when (draft.activeTab) {
                            BuilderTab.DETAILS -> PatientDetailsTab(
                                draft = draft,
                                viewModel = viewModel,
                                onOpenTemplates = onOpenTemplates,
                                measurementSystem = measurementSystem,
                            )
                            BuilderTab.PLAN -> DietBuilderTab(
                                draft = draft,
                                foods = foods,
                                recipes = recipes,
                                viewModel = viewModel,
                                onOpenSyncSettings = onOpenSyncSettings,
                            )
                            BuilderTab.REVIEW -> ReviewExportTab(
                                draft = draft,
                                viewModel = viewModel,
                                onSavePlan = {
                                    viewModel.saveDraftPlan(PlanStatus.ACTIVE) { onBackToPlans() }
                                },
                                onSaveAsTemplate = onSaveAsTemplate,
                                onPreviewPdf = onPreviewPdf,
                                onSharePdf = { viewModel.exportCurrentPlanPdf(context) },
                            )
                        }
                        Spacer(modifier = Modifier.height(12.dp))
                    }
                }
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(scrollState)
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    BuilderHeaderAndTabs(
                        draft = draft,
                        viewModel = viewModel,
                        onBackToPlans = {
                            viewModel.autoSaveDraftIfActive(silent = false, closeSessionAfter = true)
                            onBackToPlans()
                        },
                        onShowDiscard = { showDiscardDialog = true },
                    )
                    when (draft.activeTab) {
                        BuilderTab.DETAILS -> PatientDetailsTab(
                            draft = draft,
                            viewModel = viewModel,
                            onOpenTemplates = onOpenTemplates,
                            measurementSystem = measurementSystem,
                        )
                        BuilderTab.PLAN -> DietBuilderTab(
                            draft = draft,
                            foods = foods,
                            recipes = recipes,
                            viewModel = viewModel,
                            onOpenSyncSettings = onOpenSyncSettings,
                        )
                        BuilderTab.REVIEW -> ReviewExportTab(
                            draft = draft,
                            viewModel = viewModel,
                            onSavePlan = {
                                viewModel.saveDraftPlan(PlanStatus.ACTIVE) { onBackToPlans() }
                            },
                            onSaveAsTemplate = onSaveAsTemplate,
                            onPreviewPdf = onPreviewPdf,
                            onSharePdf = { viewModel.exportCurrentPlanPdf(context) },
                        )
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                }
            }
        }

        // Sticky Bottom Action Bar
        Surface(
            color = MaterialTheme.colorScheme.surface,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(modifier = Modifier.windowInsetsPadding(WindowInsets.navigationBars)) {
                HorizontalDivider(color = SunkitaColors.semantic.border)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    val showBack = !(draft.activeTab == BuilderTab.DETAILS && draft.patientStep == 1)
                    if (showBack) {
                        OutlinedButton(
                            onClick = {
                                when (draft.activeTab) {
                                    BuilderTab.DETAILS -> viewModel.updateDraft { it.copy(patientStep = (it.patientStep - 1).coerceAtLeast(1)) }
                                    BuilderTab.PLAN -> viewModel.updateDraft { it.copy(activeTab = BuilderTab.DETAILS, patientStep = 4) }
                                    BuilderTab.REVIEW -> viewModel.updateDraft { it.copy(activeTab = BuilderTab.PLAN) }
                                }
                            },
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, SunkitaColors.semantic.border),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("sticky_back_button"),
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = stringResource(R.string.action_back),
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }

                    val primaryLabel = when (draft.activeTab) {
                        BuilderTab.DETAILS -> stringResource(R.string.action_next)
                        BuilderTab.PLAN -> stringResource(R.string.action_review_export)
                        BuilderTab.REVIEW -> stringResource(R.string.action_export)
                    }
                    val primaryIcon = if (draft.activeTab == BuilderTab.REVIEW) {
                        Icons.Outlined.Share
                    } else {
                        Icons.AutoMirrored.Filled.ArrowForward
                    }

                    Button(
                        onClick = {
                            when (draft.activeTab) {
                                BuilderTab.DETAILS -> {
                                    when (draft.patientStep) {
                                        1 -> {
                                            val errs = ClinicalValidator.validatePatientStep1(
                                                draft.patientName,
                                                draft.age,
                                                draft.heightCm,
                                                draft.weightKg,
                                                draft.waistCm,
                                                draft.bodyFatPct,
                                            )
                                            if (errs.isNotEmpty()) {
                                                viewModel.updateDraft { it.copy(showValidationErrors = true) }
                                                viewModel.showMessage(errs.values.first())
                                            } else {
                                                viewModel.updateDraft { it.copy(patientStep = 2, showValidationErrors = false) }
                                            }
                                        }
                                        3 -> {
                                            val errs = ClinicalValidator.validateTargets(
                                                draft.targetKcal,
                                                draft.targetCarbsG,
                                                draft.targetProteinG,
                                                draft.targetFatG,
                                                draft.targetFibreG,
                                                draft.sodiumLimitMg,
                                                draft.potassiumLimitMg,
                                            )
                                            if (errs.isNotEmpty()) {
                                                viewModel.updateDraft { it.copy(showValidationErrors = true) }
                                                viewModel.showMessage(errs.values.first())
                                            } else {
                                                viewModel.updateDraft { it.copy(patientStep = 4, showValidationErrors = false) }
                                            }
                                        }
                                        4 -> {
                                            val err = viewModel.validateForActiveOrExport(requireMeals = false)
                                            if (err != null) {
                                                viewModel.showMessage(err)
                                            } else {
                                                viewModel.updateDraft { it.copy(activeTab = BuilderTab.PLAN, showValidationErrors = false) }
                                            }
                                        }
                                        else -> {
                                            viewModel.updateDraft { it.copy(patientStep = it.patientStep + 1) }
                                        }
                                    }
                                }
                                BuilderTab.PLAN -> {
                                    val err = viewModel.validateForActiveOrExport(requireMeals = false)
                                    if (err != null) {
                                        viewModel.showMessage(err)
                                    } else {
                                        viewModel.updateDraft { it.copy(activeTab = BuilderTab.REVIEW) }
                                    }
                                }
                                BuilderTab.REVIEW -> viewModel.exportCurrentPlanPdf(context)
                            }
                        },
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("sticky_primary_button"),
                    ) {
                        Text(text = primaryLabel, style = MaterialTheme.typography.labelLarge)
                        Spacer(modifier = Modifier.width(8.dp))
                        Icon(primaryIcon, contentDescription = null, modifier = Modifier.size(18.dp))
                    }
                }
            }
        }
    }

    if (showDiscardDialog) {
        AlertDialog(
            onDismissRequest = { showDiscardDialog = false },
            containerColor = MaterialTheme.colorScheme.surface,
            title = {
                Text(
                    text = stringResource(R.string.discard_dialog_title),
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            },
            text = {
                Text(
                    text = stringResource(R.string.discard_dialog_message),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            },
            dismissButton = {
                OutlinedButton(
                    onClick = { showDiscardDialog = false },
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, SunkitaColors.semantic.border),
                ) {
                    Text(stringResource(R.string.action_cancel), color = MaterialTheme.colorScheme.onSurface)
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showDiscardDialog = false
                        viewModel.markDraftDiscarded()
                        onBackToPlans()
                    },
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = SunkitaColors.semantic.error),
                ) {
                    Text(stringResource(R.string.action_discard), color = Color.White)
                }
            },
        )
    }
}

@Composable
private fun BuilderHeaderAndTabs(
    draft: DraftPlanState,
    viewModel: SunkitaViewModel,
    onBackToPlans: () -> Unit,
    onShowDiscard: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.weight(1f),
        ) {
            Surface(
                onClick = onBackToPlans,
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, SunkitaColors.semantic.border),
            ) {
                Box(modifier = Modifier.padding(10.dp), contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = stringResource(R.string.cd_back),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
            Text(
                text = if (draft.id == 0L) "New Diet Plan" else "Diet Plan",
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Surface(
                onClick = { viewModel.saveDraftPlan(PlanStatus.DRAFT) },
                shape = RoundedCornerShape(8.dp),
                color = MaterialTheme.colorScheme.primaryContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                modifier = Modifier.testTag("btn_save_draft"),
            ) {
                Text(
                    text = "Save Draft",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
                    maxLines = 1,
                )
            }
            Surface(
                onClick = onShowDiscard,
                shape = RoundedCornerShape(8.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, SunkitaColors.semantic.border),
                modifier = Modifier.testTag("btn_discard"),
            ) {
                Text(
                    text = "Discard",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = SunkitaColors.semantic.error,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
                    maxLines = 1,
                )
            }
        }
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(SunkitaColors.semantic.surfaceContainer)
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        val tabs = listOf(
            BuilderTab.DETAILS to "Details",
            BuilderTab.PLAN to "Diet Plan",
            BuilderTab.REVIEW to "Review & Export",
        )
        tabs.forEach { (tab, label) ->
            val selected = draft.activeTab == tab
            Surface(
                onClick = {
                    if (tab == BuilderTab.REVIEW) {
                        val err = viewModel.validateForActiveOrExport(requireMeals = false)
                        if (err != null) {
                            viewModel.showMessage(err)
                        } else {
                            viewModel.updateDraft { it.copy(activeTab = tab) }
                        }
                    } else {
                        viewModel.updateDraft { it.copy(activeTab = tab) }
                    }
                },
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("builder_tab_${tab.name.lowercase()}"),
                shape = RoundedCornerShape(10.dp),
                color = if (selected) MaterialTheme.colorScheme.surface else Color.Transparent,
                border = if (selected) BorderStroke(1.dp, SunkitaColors.semantic.border) else null,
            ) {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 4.dp)) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                        ),
                        color = if (selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}
