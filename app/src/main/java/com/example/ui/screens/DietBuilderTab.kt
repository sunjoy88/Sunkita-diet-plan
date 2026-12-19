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
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.ClinicalEngine
import com.example.data.model.FoodItemEntity
import com.example.data.model.MealItemEntity
import com.example.data.model.RecipeEntity
import com.example.ui.DraftPlanState
import com.example.ui.SunkitaViewModel
import com.example.ui.components.FoodStateBadge
import com.example.ui.components.StatusPill
import com.example.ui.components.SunkitaCard
import com.example.ui.theme.SunkitaColors
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun DietBuilderTab(
    draft: DraftPlanState,
    foods: List<FoodItemEntity>,
    recipes: List<RecipeEntity>,
    viewModel: SunkitaViewModel,
) {
    var showAddFoodSheet by remember { mutableStateOf(false) }
    var showAddSlotDialog by remember { mutableStateOf(false) }
    var editingItem by remember { mutableStateOf<MealItemEntity?>(null) }

    val totals = remember(draft.meals) { ClinicalEngine.sumMeals(draft.meals) }
    val activeSlotMeals = remember(draft.meals, draft.activeSlot) {
        draft.meals.filter { it.slotName == draft.activeSlot }
    }
    val slotTotals = remember(activeSlotMeals) { ClinicalEngine.sumMeals(activeSlotMeals) }

    val kcalStatus = when {
        totals.kcal > draft.targetKcal * 1.1 -> "Over" to (SunkitaColors.semantic.errorContainer to SunkitaColors.semantic.error)
        else -> "On Track" to (SunkitaColors.semantic.successContainer to SunkitaColors.semantic.success)
    }
    val sodiumHigh = totals.sodiumMg > draft.sodiumLimitMg
    val potassiumHigh = totals.potassiumMg > draft.potassiumLimitMg

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // 24h Nutrient Progress Summary Card
        SunkitaCard {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = "%,d".format(totals.kcal.roundToInt()),
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = "/ %,d kcal".format(draft.targetKcal),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    StatusPill(
                        text = kcalStatus.first,
                        containerColor = kcalStatus.second.first,
                        contentColor = kcalStatus.second.second,
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    MacroMiniTile("Carbs", "${totals.carbsG.roundToInt()}/${draft.targetCarbsG}g", Modifier.weight(1f))
                    MacroMiniTile("Protein", "${totals.proteinG.roundToInt()}/${draft.targetProteinG}g", Modifier.weight(1f))
                    MacroMiniTile("Fat", "${totals.fatG.roundToInt()}/${draft.targetFatG}g", Modifier.weight(1f))
                    MacroMiniTile("Fibre", "${totals.fibreG.roundToInt()}/${draft.targetFibreG}g", Modifier.weight(1f))
                }

                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    ElectrolyteTile(
                        label = "Na",
                        value = "%,d / %,d mg".format(totals.sodiumMg.roundToInt(), draft.sodiumLimitMg),
                        isAlert = sodiumHigh,
                        modifier = Modifier.weight(1f),
                    )
                    ElectrolyteTile(
                        label = "K+",
                        value = "%,d / %,d mg".format(totals.potassiumMg.roundToInt(), draft.potassiumLimitMg),
                        isAlert = potassiumHigh,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }

        // Meal Slots Stepper Row
        LazyRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.Top,
        ) {
            itemsIndexed(draft.slots) { idx, slot ->
                val isSelected = slot == draft.activeSlot
                val slotKcal = draft.meals.filter { it.slotName == slot }.sumOf { it.kcal }.roundToInt()
                val shortLabel = when (slot) {
                    "Breakfast" -> "Break"
                    "Evening" -> "Snack"
                    else -> slot
                }
                val bg = when {
                    isSelected -> MaterialTheme.colorScheme.primary
                    slotKcal > 0 -> MaterialTheme.colorScheme.primaryContainer
                    else -> SunkitaColors.semantic.surfaceContainer
                }
                val border = if (!isSelected && slotKcal > 0) MaterialTheme.colorScheme.primary else Color.Transparent
                val fg = when {
                    isSelected -> Color.White
                    slotKcal > 0 -> MaterialTheme.colorScheme.primary
                    else -> MaterialTheme.colorScheme.onSurface
                }

                Column(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { viewModel.updateDraft { it.copy(activeSlot = slot) } }
                        .padding(horizontal = 6.dp, vertical = 4.dp)
                        .testTag("slot_tab_${slot.lowercase()}"),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(bg)
                            .border(if (!isSelected && slotKcal > 0) 1.dp else 0.dp, border, CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "${idx + 1}",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = fg,
                        )
                    }
                    Text(
                        text = shortLabel,
                        style = MaterialTheme.typography.labelMedium,
                        color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = if (isSelected) "$slotKcal kcal" else "$slotKcal",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isSelected) MaterialTheme.colorScheme.primary else SunkitaColors.semantic.textMuted,
                    )
                }
            }
            item {
                Column(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { showAddSlotDialog = true }
                        .padding(horizontal = 6.dp, vertical = 4.dp)
                        .testTag("btn_add_slot"),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.surface)
                            .border(1.dp, SunkitaColors.semantic.border, CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Add,
                            contentDescription = "Add slot",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    Text(
                        text = "Slot",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
        }

        // Meal Food Ledger Card
        SunkitaCard {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(draft.activeSlot, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface)
                        Text(
                            text = "${activeSlotMeals.size} ${if (activeSlotMeals.size == 1) "item" else "items"}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Surface(
                        onClick = { showAddFoodSheet = true },
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.primaryContainer,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                        modifier = Modifier.testTag("btn_open_add_food"),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Add,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.size(16.dp),
                            )
                            Text(
                                text = stringResource(R.string.action_add_food),
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                            )
                        }
                    }
                }

                if (activeSlotMeals.isEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = SunkitaColors.semantic.surfaceDim,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = "No foods logged in ${draft.activeSlot}. Tap + Add Food to pick from IFCT 2017 & INDB.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(14.dp),
                        )
                    }
                } else {
                    activeSlotMeals.forEach { item ->
                        MealLedgerItemRow(
                            item = item,
                            onEdit = { editingItem = item },
                            onDelete = { viewModel.deleteMealItem(item.id) },
                        )
                    }
                }

                // Meal Subtotal Bar
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = SunkitaColors.semantic.surfaceContainer,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "${draft.activeSlot} Subtotal",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = "${slotTotals.kcal.roundToInt()} kcal · C ${"%.1f".format(slotTotals.carbsG)} g · P ${"%.1f".format(slotTotals.proteinG)} g",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
            }
        }
    }

    // Add Food Modal Bottom Sheet
    if (showAddFoodSheet) {
        AddFoodBottomSheet(
            foods = foods,
            recipes = recipes,
            onDismiss = { showAddFoodSheet = false },
            onAddFood = { food, grams, label ->
                viewModel.addFoodToActiveSlot(food, grams, label)
                showAddFoodSheet = false
            },
            onAddRecipe = { recipe, grams ->
                viewModel.addRecipeToActiveSlot(recipe, grams)
                showAddFoodSheet = false
            },
        )
    }

    // Edit Meal Item Grams Dialog
    editingItem?.let { item ->
        var gramsStr by remember(item.id) { mutableStateOf(item.grams.roundToInt().toString()) }
        AlertDialog(
            onDismissRequest = { editingItem = null },
            containerColor = MaterialTheme.colorScheme.surface,
            title = { Text("Adjust Portion · ${item.foodName}", style = MaterialTheme.typography.titleLarge) },
            text = {
                ClinicalNumberField("Weight (g)", gramsStr, { gramsStr = it })
            },
            dismissButton = { OutlinedButton(onClick = { editingItem = null }) { Text("Cancel") } },
            confirmButton = {
                Button(onClick = {
                    val g = gramsStr.toDoubleOrNull() ?: item.grams
                    viewModel.updateMealItemGrams(item.id, g)
                    editingItem = null
                }) { Text("Update") }
            },
        )
    }

    // Add Custom Slot Dialog
    if (showAddSlotDialog) {
        var newSlot by remember { mutableStateOf("Bedtime") }
        AlertDialog(
            onDismissRequest = { showAddSlotDialog = false },
            containerColor = MaterialTheme.colorScheme.surface,
            title = { Text("Add Meal Slot", style = MaterialTheme.typography.titleLarge) },
            text = {
                ClinicalTextField("Slot Name", newSlot, "e.g., Mid-Morning, Bedtime", { newSlot = it })
            },
            dismissButton = { OutlinedButton(onClick = { showAddSlotDialog = false }) { Text("Cancel") } },
            confirmButton = {
                Button(onClick = {
                    viewModel.addMealSlot(newSlot)
                    showAddSlotDialog = false
                }) { Text("Add") }
            },
        )
    }
}

@Composable
private fun MacroMiniTile(label: String, value: String, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(8.dp),
        color = SunkitaColors.semantic.surfaceDim,
    ) {
        Column(modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
            Text(value, style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold), color = MaterialTheme.colorScheme.onSurface, maxLines = 1)
        }
    }
}

@Composable
private fun ElectrolyteTile(label: String, value: String, isAlert: Boolean, modifier: Modifier = Modifier) {
    val bg = if (isAlert) SunkitaColors.semantic.errorContainer else SunkitaColors.semantic.successContainer
    val fg = if (isAlert) SunkitaColors.semantic.error else SunkitaColors.semantic.success
    Surface(modifier = modifier, shape = RoundedCornerShape(8.dp), color = bg) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(label, style = MaterialTheme.typography.labelMedium, color = if (isAlert) fg else MaterialTheme.colorScheme.onSurfaceVariant)
            Text(value, style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold), color = fg, maxLines = 1)
        }
    }
}

@Composable
private fun MealLedgerItemRow(
    item: MealItemEntity,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, SunkitaColors.semantic.border),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = item.foodName,
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    FoodStateBadge(item.state)
                }
                Text(
                    text = "${item.grams.roundToInt()} g (${item.measureLabel}) · ${item.kcal.roundToInt()} kcal",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = "C ${"%.1f".format(item.carbsG)} g · P ${"%.1f".format(item.proteinG)} g · F ${"%.1f".format(item.fatG)} g",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Row {
                IconButton(onClick = onEdit, modifier = Modifier.testTag("edit_meal_${item.id}")) {
                    Icon(
                        imageVector = Icons.Outlined.Edit,
                        contentDescription = stringResource(R.string.cd_edit_item),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp),
                    )
                }
                IconButton(onClick = onDelete, modifier = Modifier.testTag("delete_meal_${item.id}")) {
                    Icon(
                        imageVector = Icons.Outlined.Delete,
                        contentDescription = stringResource(R.string.cd_delete_item),
                        tint = SunkitaColors.semantic.error,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun AddFoodBottomSheet(
    foods: List<FoodItemEntity>,
    recipes: List<RecipeEntity>,
    onDismiss: () -> Unit,
    onAddFood: (FoodItemEntity, Double, String) -> Unit,
    onAddRecipe: (RecipeEntity, Double) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var query by remember { mutableStateOf("rice") }
    val filteredFoods = remember(foods, query) {
        val q = query.trim().lowercase()
        if (q.isEmpty()) foods.take(12)
        else foods.filter {
            it.name.lowercase().contains(q) || it.aliases.lowercase().contains(q) || it.source.lowercase().contains(q)
        }
    }
    var selectedFood by remember(filteredFoods) {
        mutableStateOf(filteredFoods.firstOrNull())
    }
    var grams by remember(selectedFood?.id) {
        mutableDoubleStateOf(selectedFood?.defaultMeasureGrams ?: 30.0)
    }
    var measureLabel by remember(selectedFood?.id) {
        mutableStateOf(selectedFood?.defaultMeasureLabel ?: "30 g raw")
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Add Recipe / Food", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface)
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.cd_close_sheet))
                }
            }

            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("Search food (rice, chawal, arisi, dal)", style = MaterialTheme.typography.bodySmall) },
                leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = stringResource(R.string.cd_search)) },
                singleLine = true,
                shape = RoundedCornerShape(10.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = SunkitaColors.semantic.surfaceDim,
                    unfocusedContainerColor = SunkitaColors.semantic.surfaceDim,
                    focusedBorderColor = MaterialTheme.colorScheme.primary,
                    unfocusedBorderColor = SunkitaColors.semantic.border,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("add_food_search_input"),
            )

            // Selected Food Live Portioning Card
            selectedFood?.let { food ->
                val scaled = ClinicalEngine.scaleFood(food, grams)
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.Top,
                        ) {
                            Column(modifier = Modifier.weight(1f).padding(end = 6.dp)) {
                                Text(food.name, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurface)
                                Text(
                                    text = "Per 100 g: ${food.kcalPer100g.roundToInt()} kcal · C ${"%.1f".format(food.carbsPer100g)} · P ${"%.1f".format(food.proteinPer100g)} · F ${"%.1f".format(food.fatPer100g)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(4.dp))
                                        .background(MaterialTheme.colorScheme.surface)
                                        .border(1.dp, SunkitaColors.semantic.border, RoundedCornerShape(4.dp))
                                        .padding(horizontal = 6.dp, vertical = 2.dp),
                                ) {
                                    Text(food.source, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                FoodStateBadge(food.state)
                            }
                        }

                        // Stepper Controls
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            listOf(-10, -5).forEach { delta ->
                                Surface(
                                    onClick = {
                                        grams = (grams + delta).coerceAtLeast(1.0)
                                        measureLabel = "${grams.roundToInt()} g ${food.state.lowercase()}"
                                    },
                                    shape = RoundedCornerShape(8.dp),
                                    color = MaterialTheme.colorScheme.surface,
                                    border = BorderStroke(1.dp, SunkitaColors.semantic.border),
                                ) {
                                    Text(
                                        text = "${delta}g",
                                        style = MaterialTheme.typography.labelMedium,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp),
                                    )
                                }
                            }
                            Surface(
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(8.dp),
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(1.dp, SunkitaColors.semantic.border),
                            ) {
                                Box(
                                    modifier = Modifier.padding(vertical = 10.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = "${grams.roundToInt()} g",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                }
                            }
                            listOf(5, 10).forEach { delta ->
                                Surface(
                                    onClick = {
                                        grams = (grams + delta).coerceAtLeast(1.0)
                                        measureLabel = "${grams.roundToInt()} g ${food.state.lowercase()}"
                                    },
                                    shape = RoundedCornerShape(8.dp),
                                    color = MaterialTheme.colorScheme.surface,
                                    border = BorderStroke(1.dp, SunkitaColors.semantic.border),
                                ) {
                                    Text(
                                        text = "+${delta}g",
                                        style = MaterialTheme.typography.labelMedium,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp),
                                    )
                                }
                            }
                        }

                        // Household Measure Chips
                        val measures = listOf(
                            "30 g raw" to 30.0,
                            "1 katori" to 150.0,
                            "1 phulka" to 30.0,
                            "1 tsp" to 5.0,
                        )
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            measures.forEach { (label, gVal) ->
                                val active = measureLabel == label
                                Surface(
                                    onClick = {
                                        grams = gVal
                                        measureLabel = label
                                    },
                                    shape = RoundedCornerShape(999.dp),
                                    color = MaterialTheme.colorScheme.surface,
                                    border = BorderStroke(1.dp, if (active) MaterialTheme.colorScheme.primary else SunkitaColors.semantic.border),
                                ) {
                                    Text(
                                        text = label,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    )
                                }
                            }
                        }

                        HorizontalDivider(color = SunkitaColors.semantic.border)

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "+ ${scaled.kcal.roundToInt()} kcal · C ${"%.1f".format(scaled.carbsG)} · P ${"%.1f".format(scaled.proteinG)} · F ${"%.1f".format(scaled.fatG)}",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.weight(1f).padding(end = 8.dp),
                            )
                            Button(
                                onClick = { onAddFood(food, grams, measureLabel) },
                                shape = RoundedCornerShape(10.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                                contentPadding = PaddingValues(horizontal = 18.dp, vertical = 10.dp),
                                modifier = Modifier.testTag("btn_confirm_add_food"),
                            ) {
                                Text("Add", style = MaterialTheme.typography.labelLarge)
                            }
                        }
                    }
                }
            }

            // Additional matching foods / recipes list
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 200.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                items(filteredFoods.take(10), key = { "food_${it.id}" }) { food ->
                    Surface(
                        onClick = { selectedFood = food },
                        shape = RoundedCornerShape(10.dp),
                        color = if (selectedFood?.id == food.id) SunkitaColors.semantic.surfaceContainer else MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, SunkitaColors.semantic.border),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(food.name, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text("${food.source} · ${food.kcalPer100g.roundToInt()} kcal/100g", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            FoodStateBadge(food.state)
                        }
                    }
                }
                if (recipes.isNotEmpty() && query.isBlank()) {
                    items(recipes, key = { "rec_${it.id}" }) { recipe ->
                        Surface(
                            onClick = { onAddRecipe(recipe, recipe.portionGrams.toDouble()) },
                            shape = RoundedCornerShape(10.dp),
                            color = SunkitaColors.semantic.surfaceDim,
                            border = BorderStroke(1.dp, SunkitaColors.semantic.border),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("${recipe.name} (Saved Recipe)", style = MaterialTheme.typography.labelLarge)
                                    Text("${recipe.portionGrams} g · ${recipe.kcalPer100g.roundToInt()} kcal/100g", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                FoodStateBadge("COOKED")
                            }
                        }
                    }
                }
            }
        }
    }
}
