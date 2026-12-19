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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import com.example.data.model.DietTemplateEntity
import com.example.ui.SunkitaViewModel
import com.example.ui.components.FilterChipPill
import com.example.ui.components.MacroSplitBar
import com.example.ui.components.SunkitaCard
import com.example.ui.components.SunkitaTopHeader
import com.example.ui.theme.SunkitaColors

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
    var name by remember { mutableStateOf("Renal Low-Potassium") }
    var selectedConditions by remember { mutableStateOf(setOf("CKD", "Hypertension")) }
    var pattern by remember { mutableStateOf("Veg") }
    var energyStr by remember { mutableStateOf("1600") }
    var carbsPctStr by remember { mutableStateOf("55") }
    var proteinPctStr by remember { mutableStateOf("15") }
    var fatPctStr by remember { mutableStateOf("30") }
    var sodiumStr by remember { mutableStateOf("1500") }
    var potassiumStr by remember { mutableStateOf("2000") }
    val slots = remember {
        mutableStateListOf(
            "Breakfast" to 350,
            "Lunch" to 550,
            "Evening" to 200,
            "Dinner" to 500,
        )
    }
    var extraIdx by remember { mutableIntStateOf(0) }
    val extraSlotNames = listOf("Bedtime", "Early Morning", "Mid-Morning")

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
                    if (seg.size == 2) seg[0] to (seg[1].toIntOrNull() ?: 200) else null
                }
                if (parsed.isNotEmpty()) {
                    slots.clear()
                    slots.addAll(parsed)
                }
            }
        }
    }

    val carbsPct = (carbsPctStr.toIntOrNull() ?: 0).coerceIn(0, 100)
    val proteinPct = (proteinPctStr.toIntOrNull() ?: 0).coerceIn(0, 100)
    val fatPct = (fatPctStr.toIntOrNull() ?: 0).coerceIn(0, 100)
    val totalPct = carbsPct + proteinPct + fatPct

    val performSave = {
        val na = sodiumStr.toIntOrNull() ?: 1500
        val k = potassiumStr.toIntOrNull() ?: 2000
        val entity = DietTemplateEntity(
            id = if (templateId > 0L) templateId else 0L,
            name = name.ifBlank { "Custom Template" },
            conditionTagsCsv = selectedConditions.joinToString(","),
            pattern = pattern,
            targetKcal = energyStr.toIntOrNull() ?: 1600,
            carbsPct = carbsPct,
            proteinPct = proteinPct,
            fatPct = fatPct,
            guardrailSummary = "Na < %,d mg · K+ < %,d mg".format(na, k),
            sodiumMaxMg = na,
            potassiumMaxMg = k,
            slotsJson = slots.joinToString("|") { "${it.first}:${it.second}" },
        )
        viewModel.saveTemplate(entity, onDone)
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
            // Header row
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
                    ClinicalTextField("Name", name, "Template name", { name = it })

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
                        ClinicalNumberField("Energy (kcal)", energyStr, { energyStr = it }, Modifier.weight(1f))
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
                            color = if (totalPct == 100) SunkitaColors.semantic.success else SunkitaColors.semantic.warning,
                        )
                    }
                    MacroSplitBar(carbsPct = carbsPct, proteinPct = proteinPct, fatPct = fatPct, height = 10.dp)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ClinicalNumberField("Carbs (%)", carbsPctStr, { carbsPctStr = it }, Modifier.weight(1f))
                        ClinicalNumberField("Protein (%)", proteinPctStr, { proteinPctStr = it }, Modifier.weight(1f))
                        ClinicalNumberField("Fat (%)", fatPctStr, { fatPctStr = it }, Modifier.weight(1f))
                    }
                }
            }

            // Guardrails Card
            SunkitaCard {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Guardrails", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface)
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        ClinicalNumberField("Sodium Max (mg)", sodiumStr, { sodiumStr = it }, Modifier.weight(1f))
                        ClinicalNumberField("Potassium Max (mg)", potassiumStr, { potassiumStr = it }, Modifier.weight(1f))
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
                        Text("Slots", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface)
                        Surface(
                            onClick = {
                                val nextName = extraSlotNames[extraIdx % extraSlotNames.size]
                                extraIdx += 1
                                slots.add(nextName to 150)
                            },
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
                    slots.forEachIndexed { idx, (slotName, kcal) ->
                        if (idx > 0) HorizontalDivider(color = SunkitaColors.semantic.borderSubtle)
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(slotName, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurface)
                            Text("$kcal kcal", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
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
}
