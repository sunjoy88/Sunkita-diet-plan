package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.Delete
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.ClinicalValidator
import com.example.data.model.DietTemplateEntity
import com.example.ui.SunkitaViewModel
import com.example.ui.components.FilterChipPill
import com.example.ui.components.MacroSplitBar
import com.example.ui.components.SunkitaCard
import com.example.ui.components.SunkitaTopHeader
import com.example.ui.theme.SunkitaColors

private data class TemplateSlotDraft(
    val name: String,
    val kcalStr: String,
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun NewTemplateScreen(
    templateId: Long,
    isSyncing: Boolean,
    viewModel: SunkitaViewModel,
    onLogoClick: () -> Unit,
    onSyncClick: () -> Unit,
    onDone: () -> Unit,
) {
    var name by remember { mutableStateOf("") }
    var selectedConditions by remember { mutableStateOf(emptySet<String>()) }
    var pattern by remember { mutableStateOf("Veg") }
    var energyStr by remember { mutableStateOf("") }
    var carbsPctStr by remember { mutableStateOf("") }
    var proteinPctStr by remember { mutableStateOf("") }
    var fatPctStr by remember { mutableStateOf("") }
    var sodiumStr by remember { mutableStateOf("") }
    var potassiumStr by remember { mutableStateOf("") }
    var showErrors by remember { mutableStateOf(false) }
    var showAddSlotDialog by remember { mutableStateOf(false) }
    val slots = remember {
        mutableStateListOf(
            TemplateSlotDraft("Breakfast", ""),
            TemplateSlotDraft("Lunch", ""),
            TemplateSlotDraft("Dinner", ""),
        )
    }

    LaunchedEffect(templateId) {
        if (templateId > 0L) {
            viewModel.getTemplateById(templateId)?.let { tpl ->
                name = tpl.name
                selectedConditions = tpl.conditionTagsCsv.split(",").map { it.trim() }.filter { it.isNotEmpty() }.toSet()
                pattern = tpl.pattern
                energyStr = tpl.targetKcal.toString()
                carbsPctStr = tpl.carbsPct.toString()
                proteinPctStr = tpl.proteinPct.toString()
                fatPctStr = tpl.fatPct.toString()
                sodiumStr = tpl.sodiumMaxMg.toString()
                potassiumStr = tpl.potassiumMaxMg.toString()
                val parsed = tpl.slotsJson.split("|").mapNotNull { part ->
                    val seg = part.split(":")
                    if (seg.size == 2 && seg[0].isNotBlank()) {
                        TemplateSlotDraft(seg[0], seg[1].toIntOrNull()?.toString().orEmpty())
                    } else null
                }
                if (parsed.isNotEmpty()) {
                    slots.clear()
                    slots.addAll(parsed)
                }
            }
        }
    }

    val errors = remember(name, energyStr, carbsPctStr, proteinPctStr, fatPctStr, sodiumStr, potassiumStr) {
        ClinicalValidator.validateTemplate(
            name = name,
            energyStr = energyStr,
            carbsPctStr = carbsPctStr,
            proteinPctStr = proteinPctStr,
            fatPctStr = fatPctStr,
            sodiumStr = sodiumStr,
            potassiumStr = potassiumStr,
        )
    }

    val carbsPct = (carbsPctStr.toIntOrNull() ?: 0).coerceIn(0, 100)
    val proteinPct = (proteinPctStr.toIntOrNull() ?: 0).coerceIn(0, 100)
    val fatPct = (fatPctStr.toIntOrNull() ?: 0).coerceIn(0, 100)
    val totalPct = carbsPct + proteinPct + fatPct

    val performSave = {
        showErrors = true
        if (errors.isNotEmpty()) {
            viewModel.showMessage(errors.values.first())
        } else {
            val kcal = energyStr.toInt()
            val na = sodiumStr.toInt()
            val k = potassiumStr.toInt()
            val cleanedSlots = slots.mapNotNull { s ->
                val n = s.name.trim()
                if (n.isEmpty()) null else n to (s.kcalStr.toIntOrNull()?.coerceAtLeast(0) ?: 0)
            }
            val entity = DietTemplateEntity(
                id = if (templateId > 0L) templateId else 0L,
                name = name.trim(),
                conditionTagsCsv = selectedConditions.joinToString(","),
                pattern = pattern,
                targetKcal = kcal,
                carbsPct = carbsPct,
                proteinPct = proteinPct,
                fatPct = fatPct,
                guardrailSummary = "Na < %,d mg · K+ < %,d mg".format(na, k),
                sodiumMaxMg = na,
                potassiumMaxMg = k,
                slotsJson = cleanedSlots.joinToString("|") { "${it.first}:${it.second}" },
            )
            viewModel.saveTemplate(entity, onDone)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .navigationBarsPadding(),
    ) {
        SunkitaTopHeader(
            isSyncing = isSyncing,
            onLogoClick = onLogoClick,
            onSyncClick = onSyncClick,
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Surface(
                        onClick = onDone,
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, SunkitaColors.semantic.border),
                    ) {
                        Box(modifier = Modifier.padding(10.dp)) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.cd_back), modifier = Modifier.size(20.dp))
                        }
                    }
                    Text(
                        text = if (templateId > 0L) "Edit Template" else "New Template",
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
                Button(
                    onClick = performSave,
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                    modifier = Modifier.height(48.dp).testTag("template_save_top_button"),
                ) { Text(stringResource(R.string.action_save)) }
            }

            // Identity Card
            SunkitaCard {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    ClinicalTextField(
                        label = "Name",
                        value = name,
                        placeholder = "e.g., Renal Low-Potassium",
                        onValueChange = { name = it },
                        errorText = if (showErrors) errors["name"] else null,
                    )

                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Conditions", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf("CKD", "Hypertension", "Diabetes", "Thyroid").forEach { cond ->
                                FilterChipPill(
                                    label = cond,
                                    selected = cond in selectedConditions,
                                    onClick = {
                                        selectedConditions = if (cond in selectedConditions) selectedConditions - cond else selectedConditions + cond
                                    },
                                )
                            }
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        ClinicalDropdownField("Pattern", pattern, listOf("Veg", "Non-Veg", "Vegan"), { pattern = it }, Modifier.weight(1f))
                        ClinicalNumberField(
                            label = "Energy (kcal)",
                            value = energyStr,
                            onValueChange = { energyStr = it },
                            allowDecimal = false,
                            errorText = if (showErrors) errors["energy"] else null,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }

            // Macros Card
            SunkitaCard {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("Macros", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface)
                        Text(
                            text = "$totalPct%",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = if (totalPct == 100) SunkitaColors.semantic.success else SunkitaColors.semantic.error,
                        )
                    }
                    MacroSplitBar(carbsPct = carbsPct, proteinPct = proteinPct, fatPct = fatPct, height = 10.dp)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ClinicalNumberField(
                            label = "Carbs (%)",
                            value = carbsPctStr,
                            onValueChange = { carbsPctStr = it },
                            allowDecimal = false,
                            errorText = if (showErrors) errors["carbs"] else null,
                            modifier = Modifier.weight(1f),
                        )
                        ClinicalNumberField(
                            label = "Protein (%)",
                            value = proteinPctStr,
                            onValueChange = { proteinPctStr = it },
                            allowDecimal = false,
                            errorText = if (showErrors) errors["protein"] else null,
                            modifier = Modifier.weight(1f),
                        )
                        ClinicalNumberField(
                            label = "Fat (%)",
                            value = fatPctStr,
                            onValueChange = { fatPctStr = it },
                            allowDecimal = false,
                            errorText = if (showErrors) errors["fat"] else null,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    val sumError = errors["macrosSum"]
                    if (sumError != null && (showErrors || (carbsPctStr.isNotEmpty() && proteinPctStr.isNotEmpty() && fatPctStr.isNotEmpty()))) {
                        Text(
                            text = sumError,
                            style = MaterialTheme.typography.labelSmall,
                            color = SunkitaColors.semantic.error,
                        )
                    }
                }
            }

            // Guardrails Card
            SunkitaCard {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Guardrails", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface)
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        ClinicalNumberField(
                            label = "Sodium Max (mg)",
                            value = sodiumStr,
                            onValueChange = { sodiumStr = it },
                            allowDecimal = false,
                            errorText = if (showErrors) errors["sodium"] else null,
                            modifier = Modifier.weight(1f),
                        )
                        ClinicalNumberField(
                            label = "Potassium Max (mg)",
                            value = potassiumStr,
                            onValueChange = { potassiumStr = it },
                            allowDecimal = false,
                            errorText = if (showErrors) errors["potassium"] else null,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }

            // Slots Card
            SunkitaCard {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("Meal Slots", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface)
                        Surface(
                            onClick = { showAddSlotDialog = true },
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.primaryContainer,
                        ) {
                            Text(
                                text = "+ Add",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            )
                        }
                    }
                    if (slots.isEmpty()) {
                        Text(
                            text = "Optional: add meal slot energy splits.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    slots.forEachIndexed { idx, slot ->
                        if (idx > 0) HorizontalDivider(color = SunkitaColors.semantic.borderSubtle)
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = slot.name,
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f),
                            )
                            ClinicalNumberField(
                                label = "",
                                value = slot.kcalStr,
                                onValueChange = { next ->
                                    slots[idx] = slot.copy(kcalStr = next)
                                },
                                allowDecimal = false,
                                modifier = Modifier.width(108.dp),
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("kcal", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            IconButton(
                                onClick = { slots.removeAt(idx) },
                                modifier = Modifier.testTag("delete_tpl_slot_$idx"),
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Delete,
                                    contentDescription = "Remove ${slot.name}",
                                    tint = SunkitaColors.semantic.error,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                    }
                }
            }

            Button(
                onClick = performSave,
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("template_save_bottom_button"),
            ) {
                Text(stringResource(R.string.action_save), style = MaterialTheme.typography.labelLarge, color = Color.White)
            }
            Spacer(modifier = Modifier.height(16.dp))
        }
    }

    if (showAddSlotDialog) {
        var newSlot by remember { mutableStateOf("") }
        var slotErr by remember { mutableStateOf<String?>(null) }
        AlertDialog(
            onDismissRequest = { showAddSlotDialog = false },
            containerColor = MaterialTheme.colorScheme.surface,
            title = { Text("Add Meal Slot", style = MaterialTheme.typography.titleLarge) },
            text = {
                ClinicalTextField(
                    label = "Slot Name",
                    value = newSlot,
                    placeholder = "e.g., Mid-Morning, Bedtime",
                    onValueChange = {
                        newSlot = it
                        slotErr = null
                    },
                    errorText = slotErr,
                )
            },
            dismissButton = { OutlinedButton(onClick = { showAddSlotDialog = false }) { Text("Cancel") } },
            confirmButton = {
                Button(onClick = {
                    val err = ClinicalValidator.validateCustomSlot(newSlot, slots.map { it.name })
                    if (err != null) {
                        slotErr = err
                    } else {
                        slots.add(TemplateSlotDraft(newSlot.trim(), ""))
                        showAddSlotDialog = false
                    }
                }) { Text("Add") }
            },
        )
    }
}
