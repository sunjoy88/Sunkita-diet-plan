package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.data.ClinicalEngine
import com.example.ui.BuilderTab
import com.example.ui.DraftPlanState
import com.example.ui.SunkitaViewModel
import com.example.ui.components.FilterChipPill
import com.example.ui.components.StatusPill
import com.example.ui.components.SunkitaCard
import com.example.ui.theme.SunkitaColors
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun PatientDetailsTab(
    draft: DraftPlanState,
    viewModel: SunkitaViewModel,
    onOpenTemplates: () -> Unit,
) {
    val stepTitles = listOf("Patient", "Conditions", "Targets", "Labs")

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // 4-Step Wizard Stepper
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp, vertical = 4.dp),
        ) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth(0.76f)
                    .padding(top = 16.dp)
                    .height(3.dp)
                    .background(SunkitaColors.semantic.border),
            )
            Row(modifier = Modifier.fillMaxWidth()) {
                stepTitles.forEachIndexed { idx, title ->
                    val stepNum = idx + 1
                    val isCurrent = draft.patientStep == stepNum
                    val isDone = stepNum < draft.patientStep
                    val circleBg = when {
                        isCurrent -> MaterialTheme.colorScheme.primary
                        isDone -> MaterialTheme.colorScheme.primaryContainer
                        else -> SunkitaColors.semantic.surfaceContainer
                    }
                    val circleBorder = if (isDone) MaterialTheme.colorScheme.primary else Color.Transparent
                    val numColor = when {
                        isCurrent -> Color.White
                        isDone -> MaterialTheme.colorScheme.primary
                        else -> MaterialTheme.colorScheme.onSurface
                    }
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { viewModel.updateDraft { it.copy(patientStep = stepNum) } }
                            .padding(vertical = 2.dp)
                            .testTag("pd_step_$stepNum"),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(32.dp)
                                .clip(CircleShape)
                                .background(circleBg)
                                .border(if (isDone) 1.dp else 0.dp, circleBorder, CircleShape),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = "$stepNum",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = numColor,
                            )
                        }
                        Text(
                            text = title,
                            style = MaterialTheme.typography.labelMedium,
                            color = if (isCurrent) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            }
        }

        when (draft.patientStep) {
            1 -> PatientAnthropometricsCard(draft, viewModel)
            2 -> ConditionsGuardrailsCard(draft, viewModel, onOpenTemplates)
            3 -> TargetsEquationCard(draft, viewModel)
            else -> LabParametersCard(draft, viewModel)
        }
    }
}

@Composable
private fun PatientAnthropometricsCard(draft: DraftPlanState, viewModel: SunkitaViewModel) {
    val bmi = ClinicalEngine.computeAsianIndianBmi(draft.heightCm, draft.weightKg)
    val (bmiBg, bmiFg) = when {
        bmi.isAlert -> SunkitaColors.semantic.errorContainer to SunkitaColors.semantic.error
        bmi.isWarning -> SunkitaColors.semantic.warningContainer to SunkitaColors.semantic.warning
        else -> SunkitaColors.semantic.successContainer to SunkitaColors.semantic.success
    }

    SunkitaCard {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Patient", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface)
                Text(draft.opdId, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }

            ClinicalTextField(
                label = "Name / ID",
                value = draft.patientName,
                placeholder = "Ramesh Kulkarni",
                onValueChange = { name -> viewModel.updateDraft { it.copy(patientName = name) } },
            )

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ClinicalNumberField(
                    label = "Age (yr)",
                    value = if (draft.age == 0) "" else draft.age.toString(),
                    onValueChange = { s ->
                        viewModel.updateDraft { it.copy(age = s.toIntOrNull() ?: 0) }
                        viewModel.recalculateTargetsFromAnthropometrics()
                    },
                    modifier = Modifier.weight(1f),
                )
                ClinicalDropdownField(
                    label = "Sex",
                    selected = draft.sex,
                    options = listOf("Male", "Female"),
                    onSelected = { sex ->
                        viewModel.updateDraft { it.copy(sex = sex) }
                        viewModel.recalculateTargetsFromAnthropometrics()
                    },
                    modifier = Modifier.weight(1f),
                )
                ClinicalDropdownField(
                    label = "Activity",
                    selected = draft.activityLevel,
                    options = listOf("Sedentary", "Moderate", "Heavy"),
                    onSelected = { act ->
                        viewModel.updateDraft { it.copy(activityLevel = act) }
                        viewModel.recalculateTargetsFromAnthropometrics()
                    },
                    modifier = Modifier.weight(1.2f),
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ClinicalNumberField(
                    label = "Height (cm)",
                    value = if (draft.heightCm <= 0) "" else draft.heightCm.roundToInt().toString(),
                    onValueChange = { s ->
                        viewModel.updateDraft { it.copy(heightCm = s.toDoubleOrNull() ?: 0.0) }
                        viewModel.recalculateTargetsFromAnthropometrics()
                    },
                    modifier = Modifier.weight(1f),
                )
                ClinicalNumberField(
                    label = "Weight (kg)",
                    value = if (draft.weightKg <= 0) "" else draft.weightKg.roundToInt().toString(),
                    onValueChange = { s ->
                        viewModel.updateDraft { it.copy(weightKg = s.toDoubleOrNull() ?: 0.0) }
                        viewModel.recalculateTargetsFromAnthropometrics()
                    },
                    modifier = Modifier.weight(1f),
                )
            }

            // Asian Indian BMI Card
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = SunkitaColors.semantic.surfaceDim,
                border = BorderStroke(1.dp, SunkitaColors.semantic.border),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column {
                        Text(
                            text = "BMI (Asian Indian Cutoff)",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = "${bmi.value} kg/m²",
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                    StatusPill(
                        text = bmi.category,
                        containerColor = bmiBg,
                        contentColor = bmiFg,
                        borderColor = SunkitaColors.semantic.border,
                    )
                }
            }

            HorizontalDivider(color = SunkitaColors.semantic.borderSubtle)

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ClinicalNumberField(
                    label = "Waist (cm)",
                    value = if (draft.waistCm <= 0) "" else draft.waistCm.roundToInt().toString(),
                    onValueChange = { s -> viewModel.updateDraft { it.copy(waistCm = s.toDoubleOrNull() ?: 0.0) } },
                    modifier = Modifier.weight(1f),
                )
                ClinicalNumberField(
                    label = "Body Fat (%)",
                    value = if (draft.bodyFatPct <= 0) "" else draft.bodyFatPct.roundToInt().toString(),
                    onValueChange = { s -> viewModel.updateDraft { it.copy(bodyFatPct = s.toDoubleOrNull() ?: 0.0) } },
                    modifier = Modifier.weight(1f),
                )
                ClinicalDropdownField(
                    label = "Status",
                    selected = draft.physioStatus,
                    options = listOf("None", "Pregnant", "Lactating"),
                    onSelected = { st ->
                        viewModel.updateDraft { it.copy(physioStatus = st) }
                        viewModel.recalculateTargetsFromAnthropometrics()
                    },
                    modifier = Modifier.weight(1.1f),
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ConditionsGuardrailsCard(
    draft: DraftPlanState,
    viewModel: SunkitaViewModel,
    onOpenTemplates: () -> Unit,
) {
    var showCustomDialog by remember { mutableStateOf(false) }
    var customName by remember { mutableStateOf("") }
    val presetConditions = listOf("Diabetes", "Hypertension", "Hyperthyroidism", "CKD")
    val allConditions = (presetConditions + draft.conditions).distinct()
    val guardrails = ClinicalEngine.resolveGuardrails(draft.conditions)

    SunkitaCard {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Conditions", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface)
                Text(
                    text = "Templates",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(onClick = onOpenTemplates)
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                )
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                allConditions.forEach { condition ->
                    FilterChipPill(
                        label = condition,
                        selected = condition in draft.conditions,
                        onClick = { viewModel.toggleCondition(condition) },
                    )
                }
                Surface(
                    onClick = { showCustomDialog = true },
                    shape = RoundedCornerShape(999.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, SunkitaColors.semantic.border),
                ) {
                    Text(
                        text = "+ Custom",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                    )
                }
            }

            Surface(
                shape = RoundedCornerShape(10.dp),
                color = SunkitaColors.semantic.surfaceContainer,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "Strictest Guardrails Active",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = guardrails.text,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }

    if (showCustomDialog) {
        AlertDialog(
            onDismissRequest = { showCustomDialog = false },
            containerColor = MaterialTheme.colorScheme.surface,
            title = { Text("Add Condition", style = MaterialTheme.typography.titleLarge) },
            text = {
                ClinicalTextField(
                    label = "Condition Name",
                    value = customName,
                    placeholder = "e.g., PCOS, Dyslipidemia",
                    onValueChange = { customName = it },
                )
            },
            dismissButton = {
                OutlinedButton(onClick = { showCustomDialog = false }) { Text("Cancel") }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.addCustomCondition(customName)
                        customName = ""
                        showCustomDialog = false
                    },
                ) { Text("Add") }
            },
        )
    }
}

@Composable
private fun TargetsEquationCard(draft: DraftPlanState, viewModel: SunkitaViewModel) {
    var showEditDialog by remember { mutableStateOf(false) }

    SunkitaCard {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Targets", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface)
                Box(modifier = Modifier.width(176.dp)) {
                    ClinicalDropdownField(
                        label = "",
                        selected = draft.equation,
                        options = listOf("ICMR-NIN 2020", "Mifflin-St Jeor", "Adjusted BW"),
                        onSelected = { eq ->
                            viewModel.updateDraft { it.copy(equation = eq) }
                            viewModel.recalculateTargetsFromAnthropometrics()
                        },
                    )
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MetricTile("Energy", "%,d kcal".format(draft.targetKcal), Modifier.weight(1f))
                MetricTile("Carbs", "${draft.targetCarbsG} g", Modifier.weight(1f))
                MetricTile("Protein", "${draft.targetProteinG} g", Modifier.weight(1f))
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MetricTile("Fat", "${draft.targetFatG} g", Modifier.weight(1f))
                MetricTile("Fibre", "${draft.targetFibreG} g", Modifier.weight(1f))
                Surface(
                    onClick = { showEditDialog = true },
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, SunkitaColors.semantic.border),
                    modifier = Modifier
                        .weight(1f)
                        .height(62.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = "Edit",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            }
        }
    }

    if (showEditDialog) {
        var k by remember { mutableStateOf(draft.targetKcal.toString()) }
        var c by remember { mutableStateOf(draft.targetCarbsG.toString()) }
        var p by remember { mutableStateOf(draft.targetProteinG.toString()) }
        var f by remember { mutableStateOf(draft.targetFatG.toString()) }
        var fib by remember { mutableStateOf(draft.targetFibreG.toString()) }
        AlertDialog(
            onDismissRequest = { showEditDialog = false },
            containerColor = MaterialTheme.colorScheme.surface,
            title = { Text("Edit Daily Targets", style = MaterialTheme.typography.titleLarge) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    ClinicalNumberField("Energy (kcal)", k, { k = it })
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ClinicalNumberField("Carbs (g)", c, { c = it }, Modifier.weight(1f))
                        ClinicalNumberField("Protein (g)", p, { p = it }, Modifier.weight(1f))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ClinicalNumberField("Fat (g)", f, { f = it }, Modifier.weight(1f))
                        ClinicalNumberField("Fibre (g)", fib, { fib = it }, Modifier.weight(1f))
                    }
                }
            },
            dismissButton = { OutlinedButton(onClick = { showEditDialog = false }) { Text("Cancel") } },
            confirmButton = {
                Button(onClick = {
                    viewModel.updateDraft {
                        it.copy(
                            targetKcal = k.toIntOrNull() ?: it.targetKcal,
                            targetCarbsG = c.toIntOrNull() ?: it.targetCarbsG,
                            targetProteinG = p.toIntOrNull() ?: it.targetProteinG,
                            targetFatG = f.toIntOrNull() ?: it.targetFatG,
                            targetFibreG = fib.toIntOrNull() ?: it.targetFibreG,
                        )
                    }
                    showEditDialog = false
                }) { Text("Save") }
            },
        )
    }
}

@Composable
private fun MetricTile(label: String, value: String, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier.height(62.dp),
        shape = RoundedCornerShape(10.dp),
        color = SunkitaColors.semantic.surfaceDim,
        border = BorderStroke(1.dp, SunkitaColors.semantic.border),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.Center,
        ) {
            Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
            Text(value, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface, maxLines = 1)
        }
    }
}

@Composable
private fun LabParametersCard(draft: DraftPlanState, viewModel: SunkitaViewModel) {
    var labQuery by remember { mutableStateOf("") }
    var showAddLabDialog by remember { mutableStateOf(false) }

    val filteredLabs = remember(draft.labs, labQuery) {
        val q = labQuery.trim().lowercase()
        if (q.isEmpty()) draft.labs
        else draft.labs.filter { it.name.lowercase().contains(q) || it.unit.lowercase().contains(q) }
    }

    val hasHighPotassium = draft.labs.any { (it.name.contains("K+", true) || it.name.contains("Potassium", true)) && it.flag == "High" }

    SunkitaCard {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Labs", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface)
                Surface(
                    onClick = { showAddLabDialog = true },
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                ) {
                    Text(
                        text = "+ Add",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    )
                }
            }

            OutlinedTextField(
                value = labQuery,
                onValueChange = { labQuery = it },
                placeholder = { Text("Search labs (SGPT, Sugar, K+, HbA1c)", style = MaterialTheme.typography.bodySmall) },
                leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = "Search labs") },
                singleLine = true,
                shape = RoundedCornerShape(10.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = SunkitaColors.semantic.surfaceDim,
                    unfocusedContainerColor = SunkitaColors.semantic.surfaceDim,
                    focusedBorderColor = MaterialTheme.colorScheme.primary,
                    unfocusedBorderColor = SunkitaColors.semantic.border,
                ),
                modifier = Modifier.fillMaxWidth(),
            )

            // Clinical Cross-Check Alert Banner
            if (hasHighPotassium && !draft.labAlertDismissed) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = SunkitaColors.semantic.errorContainer,
                    border = BorderStroke(1.dp, SunkitaColors.semantic.border),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Top) {
                            Icon(
                                imageVector = Icons.Outlined.WarningAmber,
                                contentDescription = "Clinical alert",
                                tint = SunkitaColors.semantic.error,
                                modifier = Modifier.size(20.dp),
                            )
                            Text(
                                text = "High K+ (5.4 mmol/L) and eGFR (58 mL/min) conflict with Hypertension high-potassium target.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                            Surface(
                                onClick = { viewModel.updateDraft { it.copy(labAlertDismissed = true) } },
                                shape = RoundedCornerShape(8.dp),
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(1.dp, SunkitaColors.semantic.border),
                            ) {
                                Text(
                                    text = "Dismiss",
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Surface(
                                onClick = { viewModel.updateDraft { it.copy(activeTab = BuilderTab.PLAN) } },
                                shape = RoundedCornerShape(8.dp),
                                color = SunkitaColors.semantic.error,
                            ) {
                                Text(
                                    text = "Adjust",
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = Color.White,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                )
                            }
                        }
                    }
                }
            }

            if (filteredLabs.isEmpty()) {
                Text(
                    text = "No lab parameters logged yet. Tap + Add to log HbA1c, K+, eGFR, or custom labs.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                filteredLabs.forEach { lab ->
                    val (flagBg, flagFg) = when (lab.flag) {
                        "High" -> SunkitaColors.semantic.errorContainer to SunkitaColors.semantic.error
                        "Low" -> SunkitaColors.semantic.warningContainer to SunkitaColors.semantic.warning
                        else -> SunkitaColors.semantic.successContainer to SunkitaColors.semantic.success
                    }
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
                                Text(lab.name, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurface)
                                Text("Ref: ${lab.refRange}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Text(
                                    text = if (lab.value % 1.0 == 0.0) lab.value.roundToInt().toString() else "%.1f".format(lab.value),
                                    style = MaterialTheme.typography.titleLarge,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                if (lab.altUnit.isNotBlank()) {
                                    Surface(
                                        onClick = { viewModel.toggleLabUnit(lab.id) },
                                        shape = RoundedCornerShape(6.dp),
                                        color = SunkitaColors.semantic.surfaceContainer,
                                    ) {
                                        Text(
                                            text = lab.unit,
                                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                            color = MaterialTheme.colorScheme.onSurface,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                                        )
                                    }
                                } else {
                                    Text(lab.unit, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                StatusPill(text = lab.flag, containerColor = flagBg, contentColor = flagFg)
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddLabDialog) {
        var name by remember { mutableStateOf("") }
        var valueStr by remember { mutableStateOf("") }
        var unit by remember { mutableStateOf("mg/dL") }
        var ref by remember { mutableStateOf("70–100 mg/dL") }
        AlertDialog(
            onDismissRequest = { showAddLabDialog = false },
            containerColor = MaterialTheme.colorScheme.surface,
            title = { Text("Add Lab Parameter", style = MaterialTheme.typography.titleLarge) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    ClinicalTextField("Parameter", name, "e.g., Fasting Sugar, SGPT", { name = it })
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ClinicalNumberField("Value", valueStr, { valueStr = it }, Modifier.weight(1f))
                        ClinicalTextField("Unit", unit, "mg/dL", { unit = it }, Modifier.weight(1f))
                    }
                    ClinicalTextField("Reference Range", ref, "70–100 mg/dL", { ref = it })
                }
            },
            dismissButton = { OutlinedButton(onClick = { showAddLabDialog = false }) { Text("Cancel") } },
            confirmButton = {
                Button(onClick = {
                    val v = valueStr.toDoubleOrNull() ?: 0.0
                    if (name.isNotBlank()) {
                        val alt = if (unit == "mg/dL") "mmol/L" else if (unit == "mmol/L") "mg/dL" else ""
                        viewModel.addLabParameter(name, ref, v, unit, alt)
                    }
                    showAddLabDialog = false
                }) { Text("Add") }
            },
        )
    }
}

@Composable
fun ClinicalTextField(
    label: String,
    value: String,
    placeholder: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        if (label.isNotEmpty()) {
            Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            placeholder = { Text(placeholder, style = MaterialTheme.typography.bodySmall) },
            singleLine = true,
            shape = RoundedCornerShape(10.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = MaterialTheme.colorScheme.surface,
                unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                focusedBorderColor = MaterialTheme.colorScheme.primary,
                unfocusedBorderColor = SunkitaColors.semantic.border,
            ),
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
fun ClinicalNumberField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        if (label.isNotEmpty()) {
            Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
        }
        OutlinedTextField(
            value = value,
            onValueChange = { s -> onValueChange(s.filter { it.isDigit() || it == '.' }) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            shape = RoundedCornerShape(10.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = MaterialTheme.colorScheme.surface,
                unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                focusedBorderColor = MaterialTheme.colorScheme.primary,
                unfocusedBorderColor = SunkitaColors.semantic.border,
            ),
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ClinicalDropdownField(
    label: String,
    selected: String,
    options: List<String>,
    onSelected: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var expanded by remember { mutableStateOf(false) }
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        if (label.isNotEmpty()) {
            Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
        }
        ExposedDropdownMenuBox(expanded = expanded, onExpandedChange = { expanded = !expanded }) {
            OutlinedTextField(
                value = selected,
                onValueChange = {},
                readOnly = true,
                singleLine = true,
                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
                textStyle = MaterialTheme.typography.bodySmall.copy(color = MaterialTheme.colorScheme.onSurface),
                shape = RoundedCornerShape(10.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = MaterialTheme.colorScheme.surface,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                    focusedBorderColor = MaterialTheme.colorScheme.primary,
                    unfocusedBorderColor = SunkitaColors.semantic.border,
                ),
                modifier = Modifier
                    .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                    .fillMaxWidth(),
            )
            ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                options.forEach { option ->
                    DropdownMenuItem(
                        text = { Text(option, style = MaterialTheme.typography.bodySmall) },
                        onClick = {
                            onSelected(option)
                            expanded = false
                        },
                    )
                }
            }
        }
    }
}
