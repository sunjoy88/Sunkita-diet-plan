package com.example.ui.screens

import androidx.activity.compose.BackHandler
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
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.R
import com.example.data.ClinicalValidator
import com.example.data.model.DietTemplateEntity
import com.example.data.model.RecipeSources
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
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var currentTemplateId by remember { mutableLongStateOf(if (templateId > 0L) templateId else 0L) }
    var existingSource by remember { mutableStateOf(RecipeSources.CUSTOM) }
    var isDraftOrigin by remember { mutableStateOf(templateId <= 0L) }
    var isLoaded by remember { mutableStateOf(false) }
    var isDirty by remember { mutableStateOf(false) }
    var savedOrDiscarded by remember { mutableStateOf(false) }

    var name by remember { mutableStateOf("") }
    var selectedConditions by remember { mutableStateOf(emptySet<String>()) }
    var pattern by remember { mutableStateOf("Veg") }
    var energyStr by remember { mutableStateOf("") }
    var carbsPctStr by remember { mutableStateOf("") }
    var proteinPctStr by remember { mutableStateOf("") }
    var fatPctStr by remember { mutableStateOf("") }
    var sodiumStr by remember { mutableStateOf("") }
    var potassiumStr by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }
    var showErrors by remember { mutableStateOf(false) }
    var showAddSlotDialog by remember { mutableStateOf(false) }
    var showDiscardDialog by remember { mutableStateOf(false) }

    val slots = remember {
        mutableStateListOf(
            TemplateSlotDraft("Early", ""),
            TemplateSlotDraft("Breakfast", ""),
            TemplateSlotDraft("Lunch", ""),
            TemplateSlotDraft("Evening", ""),
            TemplateSlotDraft("Dinner", ""),
        )
    }

    LaunchedEffect(templateId) {
        if (templateId > 0L) {
            viewModel.getTemplateById(templateId)?.let { tpl ->
                currentTemplateId = tpl.id
                existingSource = tpl.source
                isDraftOrigin = tpl.isDraft
                name = tpl.name
                selectedConditions = tpl.conditionTagsCsv.split(",").map { it.trim() }.filter { it.isNotEmpty() }.toSet()
                pattern = tpl.pattern
                energyStr = if (tpl.targetKcal > 0) tpl.targetKcal.toString() else ""
                carbsPctStr = if (tpl.carbsPct > 0) tpl.carbsPct.toString() else ""
                proteinPctStr = if (tpl.proteinPct > 0) tpl.proteinPct.toString() else ""
                fatPctStr = if (tpl.fatPct > 0) tpl.fatPct.toString() else ""
                sodiumStr = if (tpl.sodiumMaxMg > 0) tpl.sodiumMaxMg.toString() else ""
                potassiumStr = if (tpl.potassiumMaxMg > 0) tpl.potassiumMaxMg.toString() else ""
                notes = tpl.notes
                val parsed = tpl.slotsJson.split("|").mapNotNull { part ->
                    val seg = part.split(":")
                    if (seg.size == 2 && seg[0].isNotBlank()) {
                        TemplateSlotDraft(seg[0], seg[1].toIntOrNull()?.takeIf { it > 0 }?.toString().orEmpty())
                    } else null
                }
                if (parsed.isNotEmpty()) {
                    slots.clear()
                    slots.addAll(parsed)
                }
            }
        }
        isLoaded = true
    }

    val carbsPct = (carbsPctStr.toIntOrNull() ?: 0).coerceIn(0, 100)
    val proteinPct = (proteinPctStr.toIntOrNull() ?: 0).coerceIn(0, 100)
    val fatPct = (fatPctStr.toIntOrNull() ?: 0).coerceIn(0, 100)
    val totalPct = carbsPct + proteinPct + fatPct

    fun buildTemplateEntity(isDraftFlag: Boolean): DietTemplateEntity {
        val kcal = energyStr.toIntOrNull() ?: 0
        val na = sodiumStr.toIntOrNull() ?: 0
        val k = potassiumStr.toIntOrNull() ?: 0
        val cleanedSlots = slots.mapNotNull { s ->
            val n = s.name.trim()
            if (n.isEmpty()) null else n to (s.kcalStr.toIntOrNull()?.coerceAtLeast(0) ?: 0)
        }
        return DietTemplateEntity(
            id = currentTemplateId,
            name = name.trim().ifBlank { if (isDraftFlag) "Untitled Template Draft" else "" },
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
            isDraft = isDraftFlag,
            notes = notes.trim(),
            source = existingSource,
            updatedAtMillis = System.currentTimeMillis(),
        )
    }

    fun hasMeaningfulContent(): Boolean =
        name.isNotBlank() ||
            selectedConditions.isNotEmpty() ||
            energyStr.isNotBlank() ||
            carbsPctStr.isNotBlank() ||
            proteinPctStr.isNotBlank() ||
            fatPctStr.isNotBlank() ||
            notes.isNotBlank()

    fun autoSaveDraftNow(silent: Boolean) {
        if (!isLoaded || savedOrDiscarded || !isDirty || !hasMeaningfulContent()) return
        val entity = buildTemplateEntity(isDraftFlag = true)
        viewModel.saveTemplateDraft(entity, silent = silent) { savedId ->
            currentTemplateId = savedId
            isDraftOrigin = true
        }
        isDirty = false
    }

    fun exitWithAutoSave(action: () -> Unit) {
        if (!savedOrDiscarded && isDirty && hasMeaningfulContent()) {
            val entity = buildTemplateEntity(isDraftFlag = true)
            savedOrDiscarded = true
            viewModel.saveTemplateDraft(entity, silent = false) { savedId ->
                currentTemplateId = savedId
            }
        }
        action()
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) {
                autoSaveDraftNow(silent = true)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    BackHandler { exitWithAutoSave(onDone) }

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

    val performSave = {
        showErrors = true
        if (errors.isNotEmpty()) {
            viewModel.showMessage(errors.values.first())
        } else {
            savedOrDiscarded = true
            isDirty = false
            viewModel.saveTemplate(buildTemplateEntity(isDraftFlag = false), onDone)
        }
    }

    val performShare = {
        viewModel.shareTemplatePdf(context, buildTemplateEntity(isDraftFlag = isDraftOrigin))
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .navigationBarsPadding(),
    ) {
        SunkitaTopHeader(
            isSyncing = isSyncing,
            onLogoClick = { exitWithAutoSave(onLogoClick) },
            onSyncClick = { exitWithAutoSave(onSyncClick) },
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
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Surface(
                        onClick = { exitWithAutoSave(onDone) },
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, SunkitaColors.semantic.border),
                        modifier = Modifier.size(48.dp).testTag("template_back_button"),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.cd_back), modifier = Modifier.size(20.dp))
                        }
                    }
                    Text(
                        text = when {
                            templateId > 0L && isDraftOrigin -> "Edit Draft"
                            templateId > 0L -> "Edit Template"
                            else -> "New Template"
                        },
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = performShare,
                        modifier = Modifier.testTag("template_share_top_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Share,
                            contentDescription = "Share template PDF",
                            tint = MaterialTheme.colorScheme.primary,
                        )
                    }
                    Button(
                        onClick = performSave,
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                        modifier = Modifier.height(48.dp).testTag("template_save_top_button"),
                    ) { Text(stringResource(R.string.action_save)) }
                }
            }

            // Identity Card
            SunkitaCard {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    ClinicalTextField(
                        label = "Name",
                        value = name,
                        placeholder = "e.g., Renal Low-Potassium",
                        onValueChange = { name = it; isDirty = true },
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
                                        isDirty = true
                                    },
                                )
                            }
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        ClinicalDropdownField("Pattern", pattern, listOf("Veg", "Non-Veg", "Vegan"), { pattern = it; isDirty = true }, Modifier.weight(1f))
                        ClinicalNumberField(
                            label = "Energy (kcal)",
                            value = energyStr,
                            onValueChange = { energyStr = it; isDirty = true },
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
                            onValueChange = { carbsPctStr = it; isDirty = true },
                            allowDecimal = false,
                            errorText = if (showErrors) errors["carbs"] else null,
                            modifier = Modifier.weight(1f),
                        )
                        ClinicalNumberField(
                            label = "Protein (%)",
                            value = proteinPctStr,
                            onValueChange = { proteinPctStr = it; isDirty = true },
                            allowDecimal = false,
                            errorText = if (showErrors) errors["protein"] else null,
                            modifier = Modifier.weight(1f),
                        )
                        ClinicalNumberField(
                            label = "Fat (%)",
                            value = fatPctStr,
                            onValueChange = { fatPctStr = it; isDirty = true },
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
                            onValueChange = { sodiumStr = it; isDirty = true },
                            allowDecimal = false,
                            errorText = if (showErrors) errors["sodium"] else null,
                            modifier = Modifier.weight(1f),
                        )
                        ClinicalNumberField(
                            label = "Potassium Max (mg)",
                            value = potassiumStr,
                            onValueChange = { potassiumStr = it; isDirty = true },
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
                                    isDirty = true
                                },
                                allowDecimal = false,
                                modifier = Modifier.width(108.dp),
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("kcal", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            IconButton(
                                onClick = {
                                    slots.removeAt(idx)
                                    isDirty = true
                                },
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

            // Clinical Notes Card
            SunkitaCard {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Template Notes", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface)
                    OutlinedTextField(
                        value = notes,
                        onValueChange = { notes = it; isDirty = true },
                        placeholder = { Text("Optional guidance, cooking oil limits, hydration, or contraindications...", style = MaterialTheme.typography.bodySmall) },
                        minLines = 3,
                        maxLines = 6,
                        shape = RoundedCornerShape(10.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = SunkitaColors.semantic.surfaceDim,
                            unfocusedContainerColor = SunkitaColors.semantic.surfaceDim,
                            focusedBorderColor = MaterialTheme.colorScheme.primary,
                            unfocusedBorderColor = SunkitaColors.semantic.border,
                        ),
                        modifier = Modifier.fillMaxWidth().testTag("template_notes_input"),
                    )
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(
                    onClick = { showDiscardDialog = true },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f).height(48.dp).testTag("template_discard_button"),
                ) {
                    Text("Discard", color = SunkitaColors.semantic.error)
                }
                Button(
                    onClick = performSave,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                    modifier = Modifier.weight(2f).height(48.dp).testTag("template_save_bottom_button"),
                ) {
                    Text(stringResource(R.string.action_save), style = MaterialTheme.typography.labelLarge, color = Color.White)
                }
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
                        isDirty = true
                        showAddSlotDialog = false
                    }
                }) { Text("Add") }
            },
        )
    }

    if (showDiscardDialog) {
        AlertDialog(
            onDismissRequest = { showDiscardDialog = false },
            containerColor = MaterialTheme.colorScheme.surface,
            title = { Text("Discard changes?", style = MaterialTheme.typography.titleLarge) },
            text = {
                Text(
                    text = if (currentTemplateId > 0L && isDraftOrigin) {
                        "This template draft will be permanently removed."
                    } else {
                        "Unsaved edits will be discarded."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            },
            dismissButton = { OutlinedButton(onClick = { showDiscardDialog = false }) { Text("Keep Editing") } },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = SunkitaColors.semantic.error),
                    onClick = {
                        showDiscardDialog = false
                        savedOrDiscarded = true
                        isDirty = false
                        if (currentTemplateId > 0L && isDraftOrigin) {
                            viewModel.deleteTemplate(currentTemplateId)
                        }
                        onDone()
                    },
                ) { Text("Discard", color = Color.White) }
            },
        )
    }
}
