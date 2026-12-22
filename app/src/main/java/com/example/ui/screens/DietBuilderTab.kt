package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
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
import androidx.compose.material.icons.outlined.CloudDownload
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.material3.minimumInteractiveComponentSize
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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.ClinicalEngine
import com.example.data.ClinicalValidator
import com.example.data.model.FoodItemEntity
import com.example.data.model.MealItemEntity
import com.example.data.model.RecipeEntity
import com.example.ui.DraftPlanState
import com.example.ui.SunkitaViewModel
import com.example.ui.components.FoodStateBadge
import com.example.ui.components.MacroDonutRingChart
import com.example.ui.components.MacroEnergySplitBar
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
    onOpenSyncSettings: () -> Unit = {},
) {
    var showAddFoodSheet by remember { mutableStateOf(false) }
    var showAddSlotDialog by remember { mutableStateOf(false) }
    var showAddDayDialog by remember { mutableStateOf(false) }
    var showRemoveDayConfirm by remember { mutableStateOf(false) }
    var editingItem by remember { mutableStateOf<MealItemEntity?>(null) }

    val usdaResults by viewModel.usdaResults.collectAsStateWithLifecycle()
    val isSearchingUsda by viewModel.isSearchingUsda.collectAsStateWithLifecycle()
    val usdaError by viewModel.usdaError.collectAsStateWithLifecycle()

    val dayMeals = remember(draft.meals, draft.activeDay) {
        ClinicalEngine.mealsForDay(draft.meals, draft.activeDay)
    }
    val totals = remember(dayMeals) { ClinicalEngine.sumMeals(dayMeals) }
    val activeSlotMeals = remember(dayMeals, draft.activeSlot) {
        dayMeals.filter { it.slotName == draft.activeSlot }
    }
    val slotTotals = remember(activeSlotMeals) { ClinicalEngine.sumMeals(activeSlotMeals) }

    val kcalStatus = when {
        draft.targetKcal <= 0 -> "Draft" to (SunkitaColors.semantic.surfaceContainer to MaterialTheme.colorScheme.onSurfaceVariant)
        totals.kcal > draft.targetKcal * 1.1 -> "Over" to (SunkitaColors.semantic.errorContainer to SunkitaColors.semantic.error)
        else -> "On Track" to (SunkitaColors.semantic.successContainer to SunkitaColors.semantic.success)
    }
    val sodiumHigh = draft.sodiumLimitMg > 0 && totals.sodiumMg > draft.sodiumLimitMg
    val potassiumHigh = draft.potassiumLimitMg > 0 && totals.potassiumMg > draft.potassiumLimitMg

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // Multi-Day Selector Bar (up to 7 days)
        LazyRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            items(draft.totalDays.coerceIn(1, 7)) { idx ->
                val dayNum = idx + 1
                val isSelected = dayNum == draft.activeDay
                val dayKcal = remember(draft.meals, dayNum) {
                    ClinicalEngine.sumMealsForDay(draft.meals, dayNum).kcal.roundToInt()
                }
                Surface(
                    onClick = { viewModel.selectDay(dayNum) },
                    shape = RoundedCornerShape(12.dp),
                    color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface,
                    border = BorderStroke(
                        1.dp,
                        if (isSelected) MaterialTheme.colorScheme.primary else SunkitaColors.semantic.border,
                    ),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("day_chip_$dayNum"),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = "Day $dayNum",
                            style = MaterialTheme.typography.labelLarge,
                            color = if (isSelected) Color.White else MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = if (dayKcal > 0) "$dayKcal" else "—",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (isSelected) Color.White.copy(alpha = 0.85f) else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            if (draft.totalDays < 7) {
                item(key = "add_day_btn") {
                    Surface(
                        onClick = { showAddDayDialog = true },
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.primaryContainer,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("btn_add_day"),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Add,
                                contentDescription = "Add day",
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.size(16.dp),
                            )
                            Text(
                                text = "Add Day",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                            )
                        }
                    }
                }
            }
            if (draft.totalDays > 1) {
                item(key = "remove_day_btn") {
                    IconButton(
                        onClick = { showRemoveDayConfirm = true },
                        modifier = Modifier.testTag("btn_remove_day"),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Delete,
                            contentDescription = "Remove Day ${draft.activeDay}",
                            tint = SunkitaColors.semantic.error,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
        }

        // Space-optimized 24h Nutrient Progress Card with reusable MacroDonutRingChart
        SunkitaCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    MacroDonutRingChart(
                        totalKcal = totals.kcal.roundToInt(),
                        carbsG = totals.carbsG,
                        proteinG = totals.proteinG,
                        fatG = totals.fatG,
                        fibreG = totals.fibreG,
                        size = 86.dp,
                        strokeWidth = 10.dp,
                        compact = true,
                        centerLabel = "kcal",
                    )
                    Text(
                        text = if (draft.targetKcal > 0) "/ %,d".format(draft.targetKcal) else "Target TBD",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                    )
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = if (draft.totalDays > 1) "Day ${draft.activeDay} Macros" else "24h Macros",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        StatusPill(
                            text = kcalStatus.first,
                            containerColor = kcalStatus.second.first,
                            contentColor = kcalStatus.second.second,
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        MacroMiniTile(
                            label = "Carbs",
                            value = if (draft.targetCarbsG > 0) "${totals.carbsG.roundToInt()}/${draft.targetCarbsG}g" else "${totals.carbsG.roundToInt()}g",
                            dotColor = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.weight(1f),
                        )
                        MacroMiniTile(
                            label = "Protein",
                            value = if (draft.targetProteinG > 0) "${totals.proteinG.roundToInt()}/${draft.targetProteinG}g" else "${totals.proteinG.roundToInt()}g",
                            dotColor = SunkitaColors.semantic.accent,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        MacroMiniTile(
                            label = "Fat",
                            value = if (draft.targetFatG > 0) "${totals.fatG.roundToInt()}/${draft.targetFatG}g" else "${totals.fatG.roundToInt()}g",
                            dotColor = SunkitaColors.semantic.warning,
                            modifier = Modifier.weight(1f),
                        )
                        MacroMiniTile(
                            label = "Fibre",
                            value = if (draft.targetFibreG > 0) "${totals.fibreG.roundToInt()}/${draft.targetFibreG}g" else "${totals.fibreG.roundToInt()}g",
                            dotColor = MaterialTheme.colorScheme.outline,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        ElectrolyteTile(
                            label = "Na",
                            value = "%,d/%,d".format(totals.sodiumMg.roundToInt(), draft.sodiumLimitMg),
                            isAlert = sodiumHigh,
                            modifier = Modifier.weight(1f),
                        )
                        ElectrolyteTile(
                            label = "K+",
                            value = "%,d/%,d".format(totals.potassiumMg.roundToInt(), draft.potassiumLimitMg),
                            isAlert = potassiumHigh,
                            modifier = Modifier.weight(1f),
                        )
                    }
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
                val slotKcal = dayMeals.filter { it.slotName == slot }.sumOf { it.kcal }.roundToInt()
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
                        .minimumInteractiveComponentSize()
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
                        .minimumInteractiveComponentSize()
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
                            text = "No foods logged in ${draft.activeSlot}. Tap + Add Food to search synced datasets or USDA FoodData Central live.",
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

        // Clinical Guidance Card (Recommended Oil, Water & Nutritionist Comments)
        SunkitaCard {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Clinical Guidance & Intake",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    ClinicalTextField(
                        label = "Recommended Oil",
                        value = draft.recommendedOil,
                        placeholder = "e.g., 3 tsp (15 ml)/day",
                        onValueChange = { v -> viewModel.updateDraft { it.copy(recommendedOil = v) } },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("input_recommended_oil"),
                    )
                    ClinicalTextField(
                        label = "Water Intake",
                        value = draft.recommendedWater,
                        placeholder = "e.g., 2.5–3 L/day",
                        onValueChange = { v -> viewModel.updateDraft { it.copy(recommendedWater = v) } },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("input_recommended_water"),
                    )
                }
                OutlinedTextField(
                    value = draft.nutritionistAdvice,
                    onValueChange = { v -> viewModel.updateDraft { it.copy(nutritionistAdvice = v) } },
                    label = { Text("Comments / General Advice", style = MaterialTheme.typography.bodySmall) },
                    placeholder = {
                        Text(
                            text = "Meal timing, salt limits, cooking method, physical activity, or follow-up instructions",
                            style = MaterialTheme.typography.bodySmall,
                        )
                    },
                    minLines = 2,
                    maxLines = 5,
                    shape = RoundedCornerShape(10.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = SunkitaColors.semantic.surfaceDim,
                        unfocusedContainerColor = SunkitaColors.semantic.surfaceDim,
                        focusedBorderColor = MaterialTheme.colorScheme.primary,
                        unfocusedBorderColor = SunkitaColors.semantic.border,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("input_nutritionist_advice"),
                )
            }
        }
    }

    // Add Day Choice Dialog (Copy Previous Day or Start Empty)
    if (showAddDayDialog) {
        val nextDay = draft.totalDays + 1
        AlertDialog(
            onDismissRequest = { showAddDayDialog = false },
            containerColor = MaterialTheme.colorScheme.surface,
            title = { Text("Add Day $nextDay", style = MaterialTheme.typography.titleLarge) },
            text = {
                Text(
                    text = "Start Day $nextDay by copying all meals from Day ${draft.totalDays}, or start with an empty schedule.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            },
            dismissButton = {
                OutlinedButton(
                    onClick = {
                        showAddDayDialog = false
                        viewModel.addDay(copyPrevious = false)
                    },
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.testTag("btn_add_day_empty"),
                ) {
                    Text("Start Empty")
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showAddDayDialog = false
                        viewModel.addDay(copyPrevious = true)
                    },
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.testTag("btn_add_day_copy"),
                ) {
                    Text("Copy Day ${draft.totalDays}")
                }
            },
        )
    }

    // Remove Active Day Confirmation Dialog
    if (showRemoveDayConfirm) {
        AlertDialog(
            onDismissRequest = { showRemoveDayConfirm = false },
            containerColor = MaterialTheme.colorScheme.surface,
            title = { Text("Remove Day ${draft.activeDay}?", style = MaterialTheme.typography.titleLarge) },
            text = {
                Text(
                    text = "All meals logged on Day ${draft.activeDay} will be removed and remaining days will renumber cleanly.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            },
            dismissButton = {
                OutlinedButton(onClick = { showRemoveDayConfirm = false }) { Text("Cancel") }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showRemoveDayConfirm = false
                        viewModel.removeDay(draft.activeDay)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = SunkitaColors.semantic.error),
                ) {
                    Text("Remove", color = Color.White)
                }
            },
        )
    }

    // Add Food Modal Bottom Sheet
    if (showAddFoodSheet) {
        AddFoodBottomSheet(
            foods = foods,
            recipes = recipes,
            usdaResults = usdaResults,
            isSearchingUsda = isSearchingUsda,
            usdaError = usdaError,
            onSearchUsda = { viewModel.searchUsdaLive(it) },
            onOpenSyncSettings = {
                viewModel.clearUsdaSearchState()
                showAddFoodSheet = false
                onOpenSyncSettings()
            },
            onDismiss = {
                viewModel.clearUsdaSearchState()
                showAddFoodSheet = false
            },
            onAddFood = { food, grams, label, isFromUsda ->
                if (isFromUsda) {
                    viewModel.addUsdaFoodToActiveSlot(food, grams, label)
                } else {
                    viewModel.addFoodToActiveSlot(food, grams, label)
                }
                viewModel.clearUsdaSearchState()
                showAddFoodSheet = false
            },
            onAddRecipe = { recipe, grams ->
                viewModel.addRecipeToActiveSlot(recipe, grams)
                viewModel.clearUsdaSearchState()
                showAddFoodSheet = false
            },
        )
    }

    // Edit Meal Item Grams Dialog
    editingItem?.let { item ->
        var gramsStr by remember(item.id) {
            mutableStateOf(ClinicalValidator.formatClinicalNumber(item.grams))
        }
        var gramsError by remember(item.id) { mutableStateOf<String?>(null) }
        AlertDialog(
            onDismissRequest = { editingItem = null },
            containerColor = MaterialTheme.colorScheme.surface,
            title = { Text("Adjust Portion · ${item.foodName}", style = MaterialTheme.typography.titleLarge) },
            text = {
                ClinicalNumberField(
                    label = "Weight (g)",
                    value = gramsStr,
                    onValueChange = {
                        gramsStr = it
                        gramsError = null
                    },
                    allowDecimal = true,
                    errorText = gramsError,
                )
            },
            dismissButton = { OutlinedButton(onClick = { editingItem = null }) { Text("Cancel") } },
            confirmButton = {
                Button(onClick = {
                    val err = ClinicalValidator.validatePortionGrams(gramsStr)
                    if (err != null) {
                        gramsError = err
                    } else {
                        viewModel.updateMealItemGrams(item.id, gramsStr.toDouble())
                        editingItem = null
                    }
                }) { Text("Update") }
            },
        )
    }

    // Add Custom Slot Dialog
    if (showAddSlotDialog) {
        var newSlot by remember { mutableStateOf("") }
        var slotError by remember { mutableStateOf<String?>(null) }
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
                        slotError = null
                    },
                    errorText = slotError,
                )
            },
            dismissButton = { OutlinedButton(onClick = { showAddSlotDialog = false }) { Text("Cancel") } },
            confirmButton = {
                Button(onClick = {
                    val err = viewModel.addMealSlot(newSlot)
                    if (err != null) {
                        slotError = err
                    } else {
                        showAddSlotDialog = false
                    }
                }) { Text("Add") }
            },
        )
    }
}

@Composable
private fun MacroMiniTile(
    label: String,
    value: String,
    dotColor: Color,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(8.dp),
        color = SunkitaColors.semantic.surfaceDim,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(dotColor),
            )
            Column {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
                Text(
                    text = value,
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun ElectrolyteTile(label: String, value: String, isAlert: Boolean, modifier: Modifier = Modifier) {
    val bg = if (isAlert) SunkitaColors.semantic.errorContainer else SunkitaColors.semantic.successContainer
    val fg = if (isAlert) SunkitaColors.semantic.error else SunkitaColors.semantic.success
    Surface(modifier = modifier, shape = RoundedCornerShape(8.dp), color = bg) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = if (isAlert) fg else MaterialTheme.colorScheme.onSurfaceVariant)
            Text(value, style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold), color = fg, maxLines = 1)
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
                    text = "${ClinicalValidator.formatClinicalNumber(item.grams)} g (${item.measureLabel}) · ${item.kcal.roundToInt()} kcal",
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

@Composable
private fun MacroDetailStatChip(
    label: String,
    grams: Double,
    energyPct: Int,
    dotColor: Color,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, SunkitaColors.semantic.borderSubtle),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(dotColor),
            )
            Column {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
                Text(
                    text = "${"%.1f".format(grams)} g · $energyPct%",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun AddFoodBottomSheet(
    foods: List<FoodItemEntity>,
    recipes: List<RecipeEntity>,
    usdaResults: List<FoodItemEntity>,
    isSearchingUsda: Boolean,
    usdaError: String?,
    onSearchUsda: (String) -> Unit,
    onOpenSyncSettings: () -> Unit,
    onDismiss: () -> Unit,
    onAddFood: (FoodItemEntity, Double, String, Boolean) -> Unit,
    onAddRecipe: (RecipeEntity, Double) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var query by remember { mutableStateOf("") }
    // Detail card stays collapsed until the user explicitly taps a search result.
    var selectedFood by remember { mutableStateOf<FoodItemEntity?>(null) }
    var selectedFromUsda by remember { mutableStateOf(false) }

    val filteredFoods = remember(foods, query) {
        val q = query.trim().lowercase()
        if (q.isEmpty()) foods.take(20)
        else foods.filter {
            it.name.lowercase().contains(q) || it.aliases.lowercase().contains(q) || it.source.lowercase().contains(q)
        }.take(25)
    }

    var grams by remember(selectedFood?.externalId, selectedFood?.id) {
        mutableDoubleStateOf(selectedFood?.defaultMeasureGrams ?: 100.0)
    }
    var measureLabel by remember(selectedFood?.externalId, selectedFood?.id) {
        mutableStateOf(selectedFood?.defaultMeasureLabel ?: "100 g")
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .imePadding()
                .navigationBarsPadding(),
        ) {
            // Sheet Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Add Recipe / Food", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface)
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.cd_close_sheet))
                }
            }

            // Scrollable Results Area (above bottom search bar)
            if (foods.isEmpty() && usdaResults.isEmpty() && recipes.isEmpty() && query.isBlank()) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = SunkitaColors.semantic.surfaceDim,
                    border = BorderStroke(1.dp, SunkitaColors.semantic.border),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = "No food datasets loaded yet",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = "Sync IFCT 2017, Anuvaad INDB, or CoFID in Settings (or import CSV/JSON offline). You can also type a food below and tap USDA Live.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Button(
                            onClick = onOpenSyncSettings,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.height(48.dp).testTag("btn_sheet_open_sync"),
                        ) {
                            Text("Open Sync Settings", style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 120.dp, max = if (selectedFood != null) 180.dp else 360.dp)
                        .padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    contentPadding = PaddingValues(bottom = 8.dp),
                ) {
                    if (filteredFoods.isEmpty() && usdaResults.isEmpty() && query.isNotBlank()) {
                        item(key = "no_local_matches") {
                            Text(
                                text = "No local matches for \"$query\". Tap USDA Live below to search FoodData Central.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(vertical = 12.dp),
                            )
                        }
                    }
                    if (filteredFoods.isNotEmpty()) {
                        items(filteredFoods, key = { "food_${it.id}" }) { food ->
                            val isSel = !selectedFromUsda && selectedFood?.id == food.id
                            Surface(
                                onClick = {
                                    selectedFood = food
                                    selectedFromUsda = false
                                },
                                shape = RoundedCornerShape(10.dp),
                                color = if (isSel) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
                                border = BorderStroke(
                                    1.dp,
                                    if (isSel) MaterialTheme.colorScheme.primary else SunkitaColors.semantic.border,
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("food_result_${food.id}"),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                        Text(food.name, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(
                                            text = "${food.source} · ${food.kcalPer100g.roundToInt()} kcal/100g · C ${"%.0f".format(food.carbsPer100g)} · P ${"%.0f".format(food.proteinPer100g)} · F ${"%.0f".format(food.fatPer100g)}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                    FoodStateBadge(food.state)
                                }
                            }
                        }
                    }
                    if (usdaResults.isNotEmpty()) {
                        item(key = "usda_header") {
                            Text(
                                text = "USDA FoodData Central (live — tap to preview & cache)",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(top = 6.dp, bottom = 2.dp),
                            )
                        }
                        items(usdaResults, key = { "usda_${it.externalId}" }) { food ->
                            val isSel = selectedFromUsda && selectedFood?.externalId == food.externalId
                            Surface(
                                onClick = {
                                    selectedFood = food
                                    selectedFromUsda = true
                                },
                                shape = RoundedCornerShape(10.dp),
                                color = if (isSel) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
                                border = BorderStroke(
                                    1.dp,
                                    if (isSel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.primary.copy(alpha = 0.35f),
                                ),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                        Text(food.name, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(
                                            text = "USDA Live · ${food.kcalPer100g.roundToInt()} kcal/100g · Na ${food.sodiumMgPer100g.roundToInt()} · K ${food.potassiumMgPer100g.roundToInt()} mg",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                    FoodStateBadge(food.state)
                                }
                            }
                        }
                    }
                    if (recipes.isNotEmpty() && query.isBlank()) {
                        item(key = "recipes_header") {
                            Text(
                                text = "Saved Recipes",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(top = 6.dp, bottom = 2.dp),
                            )
                        }
                        items(recipes, key = { "rec_${it.id}" }) { recipe ->
                            Surface(
                                onClick = { onAddRecipe(recipe, recipe.portionGrams.toDouble()) },
                                shape = RoundedCornerShape(10.dp),
                                color = SunkitaColors.semantic.surfaceDim,
                                border = BorderStroke(1.dp, SunkitaColors.semantic.border),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(recipe.name, style = MaterialTheme.typography.labelLarge)
                                        Text("${recipe.portionGrams} g · ${recipe.kcalPer100g.roundToInt()} kcal/100g", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    FoodStateBadge("COOKED")
                                }
                            }
                        }
                    }
                }
            }

            // Expand-on-Select Visual Food Item Detail Card
            AnimatedVisibility(
                visible = selectedFood != null,
                enter = expandVertically(spring()) + fadeIn(),
                exit = shrinkVertically(spring()) + fadeOut(),
            ) {
                selectedFood?.let { food ->
                    val scaled = ClinicalEngine.scaleFood(food, grams)
                    val cKcal = scaled.carbsG * 4.0
                    val pKcal = scaled.proteinG * 4.0
                    val fKcal = scaled.fatG * 9.0
                    val fibKcal = scaled.fibreG * 2.0
                    val macroSum = (cKcal + pKcal + fKcal + fibKcal).coerceAtLeast(1.0)
                    val cPct = ((cKcal / macroSum) * 100.0).roundToInt()
                    val pPct = ((pKcal / macroSum) * 100.0).roundToInt()
                    val fPct = ((fKcal / macroSum) * 100.0).roundToInt()
                    val fibPct = ((fibKcal / macroSum) * 100.0).roundToInt()

                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.primaryContainer,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 6.dp)
                            .testTag("expanded_food_detail_card"),
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            // Top row: Name + Badges + Collapse button
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.Top,
                            ) {
                                Column(modifier = Modifier.weight(1f).padding(end = 6.dp)) {
                                    Text(
                                        text = food.name,
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Row(
                                        modifier = Modifier.padding(top = 4.dp),
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(4.dp))
                                                .background(MaterialTheme.colorScheme.surface)
                                                .border(1.dp, SunkitaColors.semantic.border, RoundedCornerShape(4.dp))
                                                .padding(horizontal = 6.dp, vertical = 2.dp),
                                        ) {
                                            Text(
                                                text = if (selectedFromUsda) "USDA Live" else food.source,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                        FoodStateBadge(food.state)
                                        Text(
                                            text = "Na ${scaled.sodiumMg.roundToInt()} · K ${scaled.potassiumMg.roundToInt()} mg",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        )
                                    }
                                }
                                IconButton(
                                    onClick = { selectedFood = null },
                                    modifier = Modifier.testTag("btn_collapse_food_detail"),
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.KeyboardArrowDown,
                                        contentDescription = "Collapse food details",
                                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                    )
                                }
                            }

                            // Visual Macro Breakdown: Mini Donut + Stacked Energy Bar + C/P/F/Fibre Chips
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                MacroDonutRingChart(
                                    totalKcal = scaled.kcal.roundToInt(),
                                    carbsG = scaled.carbsG,
                                    proteinG = scaled.proteinG,
                                    fatG = scaled.fatG,
                                    fibreG = scaled.fibreG,
                                    size = 74.dp,
                                    strokeWidth = 9.dp,
                                    compact = true,
                                    centerLabel = "kcal",
                                )
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    MacroEnergySplitBar(
                                        carbsG = scaled.carbsG,
                                        proteinG = scaled.proteinG,
                                        fatG = scaled.fatG,
                                        fibreG = scaled.fibreG,
                                        height = 7.dp,
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                        MacroDetailStatChip("Carbs", scaled.carbsG, cPct, MaterialTheme.colorScheme.primary, Modifier.weight(1f))
                                        MacroDetailStatChip("Protein", scaled.proteinG, pPct, SunkitaColors.semantic.accent, Modifier.weight(1f))
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                        MacroDetailStatChip("Fat", scaled.fatG, fPct, SunkitaColors.semantic.warning, Modifier.weight(1f))
                                        MacroDetailStatChip("Fibre", scaled.fibreG, fibPct, MaterialTheme.colorScheme.outline, Modifier.weight(1f))
                                    }
                                }
                            }

                            // Portion Stepper Controls
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                listOf(-10, -5).forEach { delta ->
                                    Surface(
                                        onClick = {
                                            grams = (grams + delta).coerceAtLeast(1.0)
                                            measureLabel = "${ClinicalValidator.formatClinicalNumber(grams)} g ${food.state.lowercase()}"
                                        },
                                        shape = RoundedCornerShape(8.dp),
                                        color = MaterialTheme.colorScheme.surface,
                                        border = BorderStroke(1.dp, SunkitaColors.semantic.border),
                                        modifier = Modifier.minimumInteractiveComponentSize(),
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
                                            text = "${ClinicalValidator.formatClinicalNumber(grams)} g",
                                            style = MaterialTheme.typography.labelLarge,
                                            color = MaterialTheme.colorScheme.onSurface,
                                        )
                                    }
                                }
                                listOf(5, 10).forEach { delta ->
                                    Surface(
                                        onClick = {
                                            grams = (grams + delta).coerceAtLeast(1.0)
                                            measureLabel = "${ClinicalValidator.formatClinicalNumber(grams)} g ${food.state.lowercase()}"
                                        },
                                        shape = RoundedCornerShape(8.dp),
                                        color = MaterialTheme.colorScheme.surface,
                                        border = BorderStroke(1.dp, SunkitaColors.semantic.border),
                                        modifier = Modifier.minimumInteractiveComponentSize(),
                                    ) {
                                        Text(
                                            text = "+${delta}g",
                                            style = MaterialTheme.typography.labelMedium,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp),
                                        )
                                    }
                                }
                            }

                            // Household Measure Chips + Confirm Add Button
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                val measures = listOf(
                                    "30 g raw" to 30.0,
                                    "1 katori" to 150.0,
                                    "1 phulka" to 30.0,
                                    "1 tsp" to 5.0,
                                )
                                FlowRow(
                                    modifier = Modifier.weight(1f),
                                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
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
                                            modifier = Modifier.minimumInteractiveComponentSize(),
                                        ) {
                                            Text(
                                                text = label,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                                            )
                                        }
                                    }
                                }
                                Button(
                                    onClick = { onAddFood(food, grams, measureLabel, selectedFromUsda) },
                                    shape = RoundedCornerShape(10.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                                    contentPadding = PaddingValues(horizontal = 18.dp, vertical = 10.dp),
                                    modifier = Modifier.height(48.dp).testTag("btn_confirm_add_food"),
                                ) {
                                    Text("Add", style = MaterialTheme.typography.labelLarge)
                                }
                            }
                        }
                    }
                }
            }

            // Bottom-Docked Search Bar (thumb-friendly, floats above keyboard & nav bar)
            Surface(
                color = MaterialTheme.colorScheme.surface,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    HorizontalDivider(color = SunkitaColors.semantic.border)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        if (!usdaError.isNullOrBlank()) {
                            Text(
                                text = usdaError,
                                style = MaterialTheme.typography.labelSmall,
                                color = SunkitaColors.semantic.error,
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            OutlinedTextField(
                                value = query,
                                onValueChange = {
                                    query = it
                                    if (it.isBlank()) {
                                        selectedFood = null
                                    }
                                },
                                placeholder = { Text("Search food (rice, dal, spinach...)", style = MaterialTheme.typography.bodySmall, maxLines = 1) },
                                leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = stringResource(R.string.cd_search)) },
                                trailingIcon = if (query.isNotEmpty()) {
                                    {
                                        IconButton(onClick = { query = "" }) {
                                            Icon(Icons.Filled.Close, contentDescription = "Clear search", modifier = Modifier.size(18.dp))
                                        }
                                    }
                                } else null,
                                singleLine = true,
                                shape = RoundedCornerShape(12.dp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedContainerColor = SunkitaColors.semantic.surfaceDim,
                                    unfocusedContainerColor = SunkitaColors.semantic.surfaceDim,
                                    focusedBorderColor = MaterialTheme.colorScheme.primary,
                                    unfocusedBorderColor = SunkitaColors.semantic.border,
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("add_food_search_input"),
                            )
                            OutlinedButton(
                                onClick = { onSearchUsda(query) },
                                enabled = query.trim().length >= 2 && !isSearchingUsda,
                                shape = RoundedCornerShape(12.dp),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                                modifier = Modifier.height(52.dp).testTag("btn_search_usda_live"),
                            ) {
                                if (isSearchingUsda) {
                                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                } else {
                                    Icon(Icons.Outlined.CloudDownload, contentDescription = "Search USDA Live", modifier = Modifier.size(18.dp))
                                }
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("USDA", style = MaterialTheme.typography.labelMedium)
                            }
                        }
                        Text(
                            text = "${foods.size} local foods indexed · tap any result to expand details",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}
