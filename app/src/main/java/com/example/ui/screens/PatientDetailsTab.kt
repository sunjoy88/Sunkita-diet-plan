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
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.ClinicalEngine
import com.example.data.ClinicalValidator
import com.example.data.LabTestCatalog
import com.example.data.LabTestSpec
import com.example.data.MeasurementSystem
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.IconButton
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
    measurementSystem: MeasurementSystem = MeasurementSystem.METRIC,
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
            1 -> PatientAnthropometricsCard(draft, viewModel, measurementSystem)
            2 -> ConditionsGuardrailsCard(draft, viewModel, onOpenTemplates)
            3 -> TargetsEquationCard(draft, viewModel)
            else -> LabParametersCard(draft, viewModel)
        }
    }
}

@Composable
private fun PatientAnthropometricsCard(
    draft: DraftPlanState,
    viewModel: SunkitaViewModel,
    measurementSystem: MeasurementSystem,
) {
    val bmi = ClinicalEngine.computeAsianIndianBmi(draft.heightCm, draft.weightKg)
    val (bmiBg, bmiFg) = when {
        bmi.isAlert -> SunkitaColors.semantic.errorContainer to SunkitaColors.semantic.error
        bmi.isWarning -> SunkitaColors.semantic.warningContainer to SunkitaColors.semantic.warning
        else -> SunkitaColors.semantic.successContainer to SunkitaColors.semantic.success
    }
    val stepErrors = remember(
        draft.showValidationErrors, draft.patientName, draft.age,
        draft.heightCm, draft.weightKg, draft.waistCm, draft.bodyFatPct,
    ) {
        if (!draft.showValidationErrors) emptyMap()
        else ClinicalValidator.validatePatientStep1(
            draft.patientName, draft.age, draft.heightCm, draft.weightKg, draft.waistCm, draft.bodyFatPct,
        )
    }

    SunkitaCard {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Patient", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface)
                if (draft.opdId.isNotBlank()) {
                    Text(draft.opdId.trim(), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }

            ClinicalTextField(
                label = "Name / ID *",
                value = draft.patientName,
                placeholder = "Enter full name or patient ID",
                onValueChange = { name -> viewModel.updateDraft { it.copy(patientName = name) } },
                errorText = stepErrors["patientName"],
            )

            ClinicalTextField(
                label = "OPD Number (optional)",
                value = draft.opdId,
                placeholder = "Leave blank if not assigned",
                onValueChange = { opd -> viewModel.updateDraft { it.copy(opdId = opd) } },
            )

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ClinicalNumberField(
                    label = "Age (yr) *",
                    value = if (draft.age <= 0) "" else draft.age.toString(),
                    onValueChange = { s ->
                        viewModel.updateDraft { it.copy(age = s.toIntOrNull() ?: 0) }
                        viewModel.recalculateTargetsFromAnthropometrics()
                    },
                    allowDecimal = false,
                    errorText = stepErrors["age"],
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

            if (measurementSystem == MeasurementSystem.IMPERIAL) {
                val initialFtIn = remember(draft.id, measurementSystem) { ClinicalEngine.cmToFtIn(draft.heightCm) }
                var ftText by remember(draft.id, measurementSystem) {
                    mutableStateOf(if (draft.heightCm > 0.0) initialFtIn.first.toString() else "")
                }
                var inText by remember(draft.id, measurementSystem) {
                    mutableStateOf(
                        if (draft.heightCm > 0.0) ClinicalValidator.formatClinicalNumber(initialFtIn.second) else ""
                    )
                }
                var lbText by remember(draft.id, measurementSystem) {
                    mutableStateOf(
                        if (draft.weightKg > 0.0) {
                            ClinicalValidator.formatClinicalNumber(ClinicalEngine.kgToLb(draft.weightKg))
                        } else ""
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ClinicalNumberField(
                        label = "Height (ft) *",
                        value = ftText,
                        onValueChange = { s ->
                            ftText = s
                            val cm = ClinicalEngine.ftInToCm(s.toIntOrNull() ?: 0, inText.toDoubleOrNull() ?: 0.0)
                            viewModel.updateDraft { it.copy(heightCm = cm) }
                            viewModel.recalculateTargetsFromAnthropometrics()
                        },
                        allowDecimal = false,
                        errorText = stepErrors["heightCm"],
                        modifier = Modifier.weight(0.9f),
                    )
                    ClinicalNumberField(
                        label = "Height (in)",
                        value = inText,
                        onValueChange = { s ->
                            inText = s
                            val cm = ClinicalEngine.ftInToCm(ftText.toIntOrNull() ?: 0, s.toDoubleOrNull() ?: 0.0)
                            viewModel.updateDraft { it.copy(heightCm = cm) }
                            viewModel.recalculateTargetsFromAnthropometrics()
                        },
                        modifier = Modifier.weight(0.9f),
                    )
                    ClinicalNumberField(
                        label = "Weight (lb) *",
                        value = lbText,
                        onValueChange = { s ->
                            lbText = s
                            val kg = ClinicalEngine.lbToKg(s.toDoubleOrNull() ?: 0.0)
                            viewModel.updateDraft { it.copy(weightKg = kg) }
                            viewModel.recalculateTargetsFromAnthropometrics()
                        },
                        errorText = stepErrors["weightKg"],
                        modifier = Modifier.weight(1.2f),
                    )
                }
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ClinicalNumberField(
                        label = "Height (cm) *",
                        value = ClinicalValidator.formatClinicalNumber(draft.heightCm),
                        onValueChange = { s ->
                            viewModel.updateDraft { it.copy(heightCm = s.toDoubleOrNull() ?: 0.0) }
                            viewModel.recalculateTargetsFromAnthropometrics()
                        },
                        errorText = stepErrors["heightCm"],
                        modifier = Modifier.weight(1f),
                    )
                    ClinicalNumberField(
                        label = "Weight (kg) *",
                        value = ClinicalValidator.formatClinicalNumber(draft.weightKg),
                        onValueChange = { s ->
                            viewModel.updateDraft { it.copy(weightKg = s.toDoubleOrNull() ?: 0.0) }
                            viewModel.recalculateTargetsFromAnthropometrics()
                        },
                        errorText = stepErrors["weightKg"],
                        modifier = Modifier.weight(1f),
                    )
                }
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
                            text = if (bmi.value > 0.0) "${bmi.value} kg/m²" else "Enter height & weight",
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
                    value = ClinicalValidator.formatClinicalNumber(draft.waistCm),
                    onValueChange = { s -> viewModel.updateDraft { it.copy(waistCm = s.toDoubleOrNull() ?: 0.0) } },
                    errorText = stepErrors["waistCm"],
                    modifier = Modifier.weight(1f),
                )
                ClinicalNumberField(
                    label = "Body Fat (%)",
                    value = ClinicalValidator.formatClinicalNumber(draft.bodyFatPct),
                    onValueChange = { s -> viewModel.updateDraft { it.copy(bodyFatPct = s.toDoubleOrNull() ?: 0.0) } },
                    errorText = stepErrors["bodyFatPct"],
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
        var customError by remember { mutableStateOf<String?>(null) }
        AlertDialog(
            onDismissRequest = {
                showCustomDialog = false
                customError = null
            },
            containerColor = MaterialTheme.colorScheme.surface,
            title = { Text("Add Condition", style = MaterialTheme.typography.titleLarge) },
            text = {
                ClinicalTextField(
                    label = "Condition Name *",
                    value = customName,
                    placeholder = "e.g., PCOS, Dyslipidemia",
                    onValueChange = {
                        customName = it
                        customError = null
                    },
                    errorText = customError,
                )
            },
            dismissButton = {
                OutlinedButton(onClick = { showCustomDialog = false; customError = null }) { Text("Cancel") }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val err = viewModel.addCustomCondition(customName)
                        if (err != null) {
                            customError = err
                        } else {
                            customName = ""
                            customError = null
                            showCustomDialog = false
                        }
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
        var k by remember { mutableStateOf(if (draft.targetKcal > 0) draft.targetKcal.toString() else "") }
        var c by remember { mutableStateOf(if (draft.targetCarbsG > 0) draft.targetCarbsG.toString() else "") }
        var p by remember { mutableStateOf(if (draft.targetProteinG > 0) draft.targetProteinG.toString() else "") }
        var f by remember { mutableStateOf(if (draft.targetFatG > 0) draft.targetFatG.toString() else "") }
        var fib by remember { mutableStateOf(if (draft.targetFibreG > 0) draft.targetFibreG.toString() else "") }
        var editErrors by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
        AlertDialog(
            onDismissRequest = { showEditDialog = false },
            containerColor = MaterialTheme.colorScheme.surface,
            title = { Text("Edit Daily Targets", style = MaterialTheme.typography.titleLarge) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    ClinicalNumberField("Energy (kcal) *", k, { k = it }, allowDecimal = false, errorText = editErrors["targetKcal"])
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ClinicalNumberField("Carbs (g) *", c, { c = it }, allowDecimal = false, errorText = editErrors["targetCarbsG"], modifier = Modifier.weight(1f))
                        ClinicalNumberField("Protein (g) *", p, { p = it }, allowDecimal = false, errorText = editErrors["targetProteinG"], modifier = Modifier.weight(1f))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ClinicalNumberField("Fat (g) *", f, { f = it }, allowDecimal = false, errorText = editErrors["targetFatG"], modifier = Modifier.weight(1f))
                        ClinicalNumberField("Fibre (g) *", fib, { fib = it }, allowDecimal = false, errorText = editErrors["targetFibreG"], modifier = Modifier.weight(1f))
                    }
                }
            },
            dismissButton = { OutlinedButton(onClick = { showEditDialog = false }) { Text("Cancel") } },
            confirmButton = {
                Button(onClick = {
                    val errs = ClinicalValidator.validateTargetsText(k, c, p, f, fib)
                    if (errs.isNotEmpty()) {
                        editErrors = errs
                    } else {
                        viewModel.updateDraft {
                            it.copy(
                                targetKcal = k.toInt(),
                                targetCarbsG = c.toInt(),
                                targetProteinG = p.toInt(),
                                targetFatG = f.toInt(),
                                targetFibreG = fib.toInt(),
                            )
                        }
                        showEditDialog = false
                    }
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LabParametersCard(draft: DraftPlanState, viewModel: SunkitaViewModel) {
    var labQuery by remember { mutableStateOf("") }
    var showAddLabDialog by remember { mutableStateOf(false) }

    val filteredLabs = remember(draft.labs, labQuery) {
        val q = labQuery.trim().lowercase()
        if (q.isEmpty()) draft.labs
        else draft.labs.filter { it.name.lowercase().contains(q) || it.unit.lowercase().contains(q) }
    }

    val dynamicAlerts = remember(draft.labs, draft.conditions, draft.sodiumLimitMg, draft.potassiumLimitMg) {
        ClinicalValidator.computeLabAlerts(
            labs = draft.labs,
            conditions = draft.conditions,
            sodiumLimitMg = draft.sodiumLimitMg,
            potassiumLimitMg = draft.potassiumLimitMg,
        )
    }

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

            // Dynamic Clinical Cross-Check Alert Banner (strictly computed from logged labs & conditions)
            if (dynamicAlerts.isNotEmpty() && !draft.labAlertDismissed) {
                val topAlert = dynamicAlerts.first()
                val isErr = topAlert.severity == "ERROR"
                val alertBg = if (isErr) SunkitaColors.semantic.errorContainer else SunkitaColors.semantic.warningContainer
                val alertFg = if (isErr) SunkitaColors.semantic.error else SunkitaColors.semantic.warning
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = alertBg,
                    border = BorderStroke(1.dp, SunkitaColors.semantic.border),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        dynamicAlerts.forEach { alert ->
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Top) {
                                Icon(
                                    imageVector = Icons.Outlined.WarningAmber,
                                    contentDescription = "Clinical alert",
                                    tint = alertFg,
                                    modifier = Modifier.size(20.dp),
                                )
                                Text(
                                    text = alert.message,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                            }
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
                                color = alertFg,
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
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Text(
                                    text = ClinicalValidator.formatClinicalNumber(lab.value).ifEmpty { "0" },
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
                                IconButton(onClick = { viewModel.deleteLabParameter(lab.id) }) {
                                    Icon(
                                        imageVector = Icons.Outlined.Delete,
                                        contentDescription = "Delete lab",
                                        tint = SunkitaColors.semantic.error,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddLabDialog) {
        var dropdownExpanded by remember { mutableStateOf(false) }
        var isCustomMode by remember { mutableStateOf(false) }
        var selectedSpec by remember { mutableStateOf<LabTestSpec?>(null) }
        var name by remember { mutableStateOf("") }
        var valueStr by remember { mutableStateOf("") }
        var unit by remember { mutableStateOf("") }
        var altUnit by remember { mutableStateOf("") }
        var ref by remember { mutableStateOf("") }
        var labErrors by remember { mutableStateOf<Map<String, String>>(emptyMap()) }

        val matches = remember(name) { LabTestCatalog.search(name).take(10) }

        AlertDialog(
            onDismissRequest = { showAddLabDialog = false },
            containerColor = MaterialTheme.colorScheme.surface,
            title = { Text("Add Lab Parameter", style = MaterialTheme.typography.titleLarge) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (!isCustomMode) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = "Parameter *",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            ExposedDropdownMenuBox(
                                expanded = dropdownExpanded,
                                onExpandedChange = { dropdownExpanded = it },
                            ) {
                                OutlinedTextField(
                                    value = name,
                                    onValueChange = {
                                        name = it
                                        selectedSpec = null
                                        dropdownExpanded = true
                                        labErrors = labErrors - "name"
                                    },
                                    placeholder = {
                                        Text(
                                            text = "Search test (HbA1c, K+, Renal, Lipid...)",
                                            style = MaterialTheme.typography.bodySmall,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    },
                                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = dropdownExpanded) },
                                    singleLine = true,
                                    isError = !labErrors["name"].isNullOrBlank(),
                                    supportingText = if (!labErrors["name"].isNullOrBlank()) {
                                        { Text(labErrors["name"]!!, color = SunkitaColors.semantic.error, style = MaterialTheme.typography.labelSmall) }
                                    } else null,
                                    shape = RoundedCornerShape(10.dp),
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedContainerColor = MaterialTheme.colorScheme.surface,
                                        unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                                        focusedBorderColor = MaterialTheme.colorScheme.primary,
                                        unfocusedBorderColor = SunkitaColors.semantic.border,
                                    ),
                                    modifier = Modifier
                                        .menuAnchor(MenuAnchorType.PrimaryEditable)
                                        .fillMaxWidth()
                                        .testTag("lab_parameter_dropdown_input"),
                                )
                                ExposedDropdownMenu(
                                    expanded = dropdownExpanded,
                                    onDismissRequest = { dropdownExpanded = false },
                                    modifier = Modifier.heightIn(max = 260.dp),
                                ) {
                                    matches.forEach { spec ->
                                        DropdownMenuItem(
                                            text = {
                                                Column {
                                                    Text(
                                                        text = spec.name,
                                                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                                                        color = MaterialTheme.colorScheme.onSurface,
                                                    )
                                                    Text(
                                                        text = "${spec.panel} · ${spec.defaultRefRange} ${spec.primaryUnit}",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    )
                                                }
                                            },
                                            onClick = {
                                                selectedSpec = spec
                                                name = spec.name
                                                unit = spec.primaryUnit
                                                altUnit = spec.altUnit
                                                ref = spec.defaultRefRange
                                                labErrors = emptyMap()
                                                dropdownExpanded = false
                                            },
                                        )
                                    }
                                    HorizontalDivider(color = SunkitaColors.semantic.borderSubtle)
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                text = "+ Custom Test (not in list)",
                                                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                                                color = MaterialTheme.colorScheme.primary,
                                            )
                                        },
                                        onClick = {
                                            isCustomMode = true
                                            selectedSpec = null
                                            altUnit = ""
                                            dropdownExpanded = false
                                        },
                                    )
                                }
                            }
                        }
                        selectedSpec?.note?.takeIf { it.isNotBlank() }?.let { note ->
                            Text(
                                text = "Clinical note: $note",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                    } else {
                        ClinicalTextField(
                            label = "Custom Parameter *",
                            value = name,
                            placeholder = "Enter lab test name",
                            onValueChange = {
                                name = it
                                labErrors = labErrors - "name"
                            },
                            errorText = labErrors["name"],
                        )
                        Surface(
                            onClick = { isCustomMode = false },
                            shape = RoundedCornerShape(8.dp),
                            color = SunkitaColors.semantic.surfaceDim,
                        ) {
                            Text(
                                text = "← Pick from master catalog",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            )
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ClinicalNumberField("Value *", valueStr, {
                            valueStr = it
                            labErrors = labErrors - "value"
                        }, errorText = labErrors["value"], modifier = Modifier.weight(1f))
                        ClinicalTextField("Unit *", unit, "mmol/L", {
                            unit = it
                            labErrors = labErrors - "unit"
                        }, errorText = labErrors["unit"], modifier = Modifier.weight(1f))
                    }
                    ClinicalTextField(
                        label = "Reference Range",
                        value = ref,
                        placeholder = "e.g., 3.5–5.1 or <100",
                        onValueChange = {
                            ref = it
                            labErrors = labErrors - "refRange"
                        },
                        errorText = labErrors["refRange"],
                    )
                }
            },
            dismissButton = { OutlinedButton(onClick = { showAddLabDialog = false }) { Text("Cancel") } },
            confirmButton = {
                Button(
                    onClick = {
                        val errs = ClinicalValidator.validateLabEntry(name, valueStr, unit, ref)
                        if (errs.isNotEmpty()) {
                            labErrors = errs
                        } else {
                            val v = valueStr.toDouble()
                            val matchedAlt = altUnit.ifBlank {
                                LabTestCatalog.findByName(name)?.altUnit.orEmpty()
                            }.ifBlank {
                                when (unit.trim()) {
                                    "mg/dL" -> "mmol/L"
                                    "mmol/L" -> "mg/dL"
                                    "%" -> if (name.contains("HbA1c", true)) "mmol/mol" else ""
                                    "mmol/mol" -> if (name.contains("HbA1c", true)) "%" else ""
                                    else -> ""
                                }
                            }
                            viewModel.addLabParameter(name, ref, v, unit, matchedAlt)
                            showAddLabDialog = false
                        }
                    },
                    modifier = Modifier.testTag("btn_confirm_add_lab"),
                ) { Text("Add") }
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
    errorText: String? = null,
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
            isError = !errorText.isNullOrBlank(),
            supportingText = if (!errorText.isNullOrBlank()) {
                { Text(errorText, color = SunkitaColors.semantic.error, style = MaterialTheme.typography.labelSmall) }
            } else null,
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
    allowDecimal: Boolean = true,
    errorText: String? = null,
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        if (label.isNotEmpty()) {
            Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
        }
        OutlinedTextField(
            value = value,
            onValueChange = { s -> onValueChange(ClinicalValidator.sanitizeDecimalInput(s, allowDecimal)) },
            singleLine = true,
            isError = !errorText.isNullOrBlank(),
            supportingText = if (!errorText.isNullOrBlank()) {
                { Text(errorText, color = SunkitaColors.semantic.error, style = MaterialTheme.typography.labelSmall) }
            } else null,
            keyboardOptions = KeyboardOptions(
                keyboardType = if (allowDecimal) KeyboardType.Decimal else KeyboardType.Number,
            ),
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
