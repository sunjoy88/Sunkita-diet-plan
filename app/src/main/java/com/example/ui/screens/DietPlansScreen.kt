package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.PersonOutline
import androidx.compose.material.icons.outlined.Print
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.SearchOff
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.ClinicalEngine
import com.example.data.MeasurementSystem
import com.example.data.model.DietPlanEntity
import com.example.data.model.LabParameterEntity
import com.example.data.model.MealItemEntity
import com.example.data.model.PlanStatus
import com.example.ui.components.FilterChipPill
import com.example.ui.components.MacroDonutRingChart
import com.example.ui.components.StatusPill
import com.example.ui.components.SunkitaCard
import com.example.ui.components.SunkitaTopHeader
import com.example.ui.theme.SunkitaColors
import kotlin.math.roundToInt

@Composable
fun DietPlansScreen(
    plans: List<DietPlanEntity>,
    isSyncing: Boolean,
    loadPlanDetails: suspend (Long) -> Pair<List<MealItemEntity>, List<LabParameterEntity>>,
    onLogoClick: () -> Unit,
    onSyncClick: () -> Unit,
    onNewPlan: () -> Unit,
    onOpenPlan: (Long) -> Unit,
    onPreviewPlanPdf: (Long) -> Unit,
    onSharePlanPdf: (Long) -> Unit = {},
    onDeletePlan: (Long) -> Unit,
    measurementSystem: MeasurementSystem = MeasurementSystem.METRIC,
) {
    var searchQuery by remember { mutableStateOf("") }
    var activeStatus by remember { mutableStateOf("All") }
    var selectedPlanId by remember { mutableStateOf<Long?>(null) }
    val statusFilters = listOf("All", PlanStatus.ACTIVE, PlanStatus.DRAFT, PlanStatus.SHARED)

    val filteredPlans = remember(plans, searchQuery, activeStatus) {
        val q = searchQuery.trim().lowercase()
        plans.filter { plan ->
            val statusOk = activeStatus == "All" || plan.status.equals(activeStatus, ignoreCase = true)
            val hay = "${plan.patientName} ${plan.opdId} ${plan.conditionsCsv} ${plan.targetKcal} ${plan.timestampLabel}".lowercase()
            statusOk && (q.isEmpty() || hay.contains(q))
        }
    }

    LaunchedEffect(filteredPlans) {
        if (filteredPlans.isNotEmpty() && filteredPlans.none { it.id == selectedPlanId }) {
            selectedPlanId = filteredPlans.first().id
        } else if (filteredPlans.isEmpty()) {
            selectedPlanId = null
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        SunkitaTopHeader(
            isSyncing = isSyncing,
            onLogoClick = onLogoClick,
            onSyncClick = onSyncClick,
        )

        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val isSplitLayout = maxWidth >= 600.dp

            if (isSplitLayout) {
                Row(modifier = Modifier.fillMaxSize()) {
                    // Left list pane
                    Box(
                        modifier = Modifier
                            .weight(0.44f)
                            .fillMaxHeight(),
                    ) {
                        DietPlanListColumn(
                            filteredPlans = filteredPlans,
                            totalPlanCount = plans.size,
                            searchQuery = searchQuery,
                            activeStatus = activeStatus,
                            statusFilters = statusFilters,
                            selectedPlanId = selectedPlanId,
                            onSearchChange = { searchQuery = it },
                            onStatusChange = { activeStatus = it },
                            onNewPlan = onNewPlan,
                            onCardClick = { selectedPlanId = it },
                            onSharePlanPdf = onSharePlanPdf,
                            onDeletePlan = { id ->
                                if (selectedPlanId == id) selectedPlanId = null
                                onDeletePlan(id)
                            },
                        )
                    }

                    VerticalDivider(thickness = 1.dp, color = SunkitaColors.semantic.border)

                    // Right detail pane
                    val selectedPlan = filteredPlans.firstOrNull { it.id == selectedPlanId }
                    Box(
                        modifier = Modifier
                            .weight(0.56f)
                            .fillMaxHeight()
                            .background(MaterialTheme.colorScheme.background),
                    ) {
                        if (selectedPlan == null) {
                            EmptyPlanDetailPane()
                        } else {
                            DietPlanDetailPane(
                                plan = selectedPlan,
                                measurementSystem = measurementSystem,
                                loadPlanDetails = loadPlanDetails,
                                onEditPlan = { onOpenPlan(selectedPlan.id) },
                                onPreviewPdf = { onPreviewPlanPdf(selectedPlan.id) },
                                onSharePdf = { onSharePlanPdf(selectedPlan.id) },
                                onDeletePlan = {
                                    selectedPlanId = null
                                    onDeletePlan(selectedPlan.id)
                                },
                            )
                        }
                    }
                }
            } else {
                // Phone-first single column
                DietPlanListColumn(
                    filteredPlans = filteredPlans,
                    totalPlanCount = plans.size,
                    searchQuery = searchQuery,
                    activeStatus = activeStatus,
                    statusFilters = statusFilters,
                    selectedPlanId = null,
                    onSearchChange = { searchQuery = it },
                    onStatusChange = { activeStatus = it },
                    onNewPlan = onNewPlan,
                    onCardClick = onOpenPlan,
                    onSharePlanPdf = onSharePlanPdf,
                    onDeletePlan = onDeletePlan,
                )
            }
        }
    }
}

@Composable
private fun DietPlanListColumn(
    filteredPlans: List<DietPlanEntity>,
    totalPlanCount: Int,
    searchQuery: String,
    activeStatus: String,
    statusFilters: List<String>,
    selectedPlanId: Long?,
    onSearchChange: (String) -> Unit,
    onStatusChange: (String) -> Unit,
    onNewPlan: () -> Unit,
    onCardClick: (Long) -> Unit,
    onSharePlanPdf: (Long) -> Unit,
    onDeletePlan: (Long) -> Unit,
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.nav_diet_plans),
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Button(
                    onClick = onNewPlan,
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("plans_new_button"),
                ) {
                    Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Text(text = "New", style = MaterialTheme.typography.labelLarge)
                }
            }
        }

        item {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = onSearchChange,
                placeholder = {
                    Text(
                        text = "Search patient, OPD ID, or condition",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Outlined.Search,
                        contentDescription = stringResource(R.string.cd_search),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                },
                singleLine = true,
                shape = RoundedCornerShape(10.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = MaterialTheme.colorScheme.surface,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                    focusedBorderColor = MaterialTheme.colorScheme.primary,
                    unfocusedBorderColor = SunkitaColors.semantic.border,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("plans_search_input"),
            )
        }

        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(statusFilters) { status ->
                    FilterChipPill(
                        label = status,
                        selected = activeStatus == status,
                        onClick = { onStatusChange(status) },
                        modifier = Modifier.testTag("status_filter_${status.lowercase()}"),
                    )
                }
            }
        }

        if (filteredPlans.isEmpty()) {
            item {
                SunkitaCard {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(
                            imageVector = if (totalPlanCount == 0) Icons.Outlined.PersonOutline else Icons.Outlined.SearchOff,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(30.dp),
                        )
                        Text(
                            text = if (totalPlanCount == 0) {
                                "No patient diet plans yet. Create your first plan to begin."
                            } else {
                                stringResource(R.string.empty_plans_message)
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                        )
                        if (totalPlanCount == 0) {
                            Button(
                                onClick = onNewPlan,
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.height(48.dp).testTag("plans_empty_new_button"),
                            ) {
                                Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Create Diet Plan", style = MaterialTheme.typography.labelLarge)
                            }
                        }
                    }
                }
            }
        } else {
            items(filteredPlans, key = { it.id }) { plan ->
                DietPlanRowCard(
                    plan = plan,
                    selected = plan.id == selectedPlanId,
                    onOpen = { onCardClick(plan.id) },
                    onSharePdf = { onSharePlanPdf(plan.id) },
                    onDelete = { onDeletePlan(plan.id) },
                )
            }
        }
    }
}

@Composable
private fun EmptyPlanDetailPane() {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(32.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(
                imageVector = Icons.Outlined.PersonOutline,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(40.dp),
            )
            Text(
                text = stringResource(R.string.detail_select_prompt),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
private fun DietPlanDetailPane(
    plan: DietPlanEntity,
    measurementSystem: MeasurementSystem,
    loadPlanDetails: suspend (Long) -> Pair<List<MealItemEntity>, List<LabParameterEntity>>,
    onEditPlan: () -> Unit,
    onPreviewPdf: () -> Unit,
    onSharePdf: () -> Unit,
    onDeletePlan: () -> Unit,
) {
    var meals by remember(plan.id) { mutableStateOf<List<MealItemEntity>>(emptyList()) }
    var labs by remember(plan.id) { mutableStateOf<List<LabParameterEntity>>(emptyList()) }

    LaunchedEffect(plan.id) {
        val (loadedMeals, loadedLabs) = loadPlanDetails(plan.id)
        meals = loadedMeals
        labs = loadedLabs
    }

    val totalDays = plan.totalDays.coerceIn(1, 7)
    val totals = remember(meals, totalDays) { ClinicalEngine.averageDailyTotals(meals, totalDays) }
    val bmi = remember(plan.heightCm, plan.weightKg) {
        ClinicalEngine.computeAsianIndianBmi(plan.heightCm, plan.weightKg)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top,
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = ClinicalEngine.formatPatientTitle(plan.patientName, plan.opdId),
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                val ageText = if (plan.age > 0) "${plan.age} yr" else "Age pending"
                val hwText = buildList {
                    if (plan.heightCm > 0.0) add(ClinicalEngine.formatHeight(plan.heightCm, measurementSystem))
                    if (plan.weightKg > 0.0) add(ClinicalEngine.formatWeight(plan.weightKg, measurementSystem))
                }.joinToString(" · ")
                val bmiText = if (bmi.value > 0.0) "BMI ${bmi.value} (${bmi.category})" else "BMI pending"
                Text(
                    text = listOfNotNull(
                        "$ageText · ${plan.sex} · ${plan.activityLevel}",
                        hwText.ifBlank { null },
                        bmiText,
                    ).joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = buildString {
                        append("Conditions: ${plan.conditionsCsv.ifBlank { "General" }.replace(",", ", ")}")
                        if (totalDays > 1) append(" · $totalDays-day plan")
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            StatusPill(
                text = plan.status,
                containerColor = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
            )
        }

        // Actions
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Button(
                onClick = onEditPlan,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("detail_edit_plan_button"),
            ) {
                Icon(Icons.Outlined.Edit, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Edit Plan", style = MaterialTheme.typography.labelLarge)
            }

            OutlinedButton(
                onClick = onPreviewPdf,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, SunkitaColors.semantic.border),
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("detail_preview_pdf_button"),
            ) {
                Icon(
                    Icons.Outlined.Print,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text("Preview / Print", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurface)
            }

            IconButton(
                onClick = onSharePdf,
                modifier = Modifier.testTag("detail_share_pdf_button"),
            ) {
                Icon(
                    Icons.Outlined.Share,
                    contentDescription = stringResource(R.string.action_share_pdf),
                    tint = MaterialTheme.colorScheme.primary,
                )
            }

            IconButton(
                onClick = onDeletePlan,
                modifier = Modifier.testTag("detail_delete_plan_button"),
            ) {
                Icon(
                    Icons.Outlined.Delete,
                    contentDescription = stringResource(R.string.cd_delete_item),
                    tint = SunkitaColors.semantic.error,
                )
            }
        }

        // Live Macro Ring Card
        SunkitaCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(20.dp),
            ) {
                MacroDonutRingChart(
                    totalKcal = totals.kcal.roundToInt(),
                    carbsG = totals.carbsG,
                    proteinG = totals.proteinG,
                    fatG = totals.fatG,
                    fibreG = totals.fibreG,
                )
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "Target: %,d kcal · %s".format(plan.targetKcal, plan.equation),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = "Carbs ${totals.carbsG.roundToInt()}/${plan.targetCarbsG} g · Protein ${totals.proteinG.roundToInt()}/${plan.targetProteinG} g",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = "Fat ${totals.fatG.roundToInt()}/${plan.targetFatG} g · Fibre ${totals.fibreG.roundToInt()}/${plan.targetFibreG} g",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = "Na+ ${totals.sodiumMg.roundToInt()}/${plan.sodiumLimitMg} mg · K+ ${totals.potassiumMg.roundToInt()}/${plan.potassiumLimitMg} mg",
                        style = MaterialTheme.typography.bodySmall,
                        color = if (totals.potassiumMg > plan.potassiumLimitMg || totals.sodiumMg > plan.sodiumLimitMg) {
                            SunkitaColors.semantic.error
                        } else {
                            SunkitaColors.semantic.success
                        },
                    )
                }
            }
        }

        // Labs Summary
        if (labs.isNotEmpty()) {
            SunkitaCard {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Lab Parameters", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface)
                    labs.forEachIndexed { idx, lab ->
                        if (idx > 0) HorizontalDivider(color = SunkitaColors.semantic.borderSubtle)
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text("${lab.name} (${lab.refRange})", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(
                                text = "${lab.value} ${lab.unit} · ${lab.flag}",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = if (lab.flag == "Normal") SunkitaColors.semantic.success else SunkitaColors.semantic.warning,
                            )
                        }
                    }
                }
            }
        }

        // Schedule Preview
        val slotOrder = listOf("Early", "Breakfast", "Mid-morning", "Lunch", "Evening", "Dinner", "Bedtime")
        val groupedByDay = remember(meals) {
            meals.groupBy { it.dayNumber.coerceIn(1, 7) }.toSortedMap()
        }
        SunkitaCard {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = if (totalDays > 1) "Meal Schedule ($totalDays days · ${meals.size} items)" else "Meal Schedule (${meals.size} items)",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                if (groupedByDay.isEmpty()) {
                    Text(
                        text = "No meals recorded yet. Tap Edit Plan to build the daily menu.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    groupedByDay.forEach { (dayNum, dayMeals) ->
                        if (totalDays > 1) {
                            val dayKcal = dayMeals.sumOf { it.kcal }.roundToInt()
                            Text(
                                text = "Day $dayNum · %,d kcal".format(dayKcal),
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                        val slotMap = dayMeals.groupBy { it.slotName }
                        val orderedSlots = slotOrder.filter { it in slotMap } + slotMap.keys.filter { it !in slotOrder }
                        orderedSlots.forEach { slot ->
                            val slotMeals = slotMap[slot].orEmpty()
                            val slotKcal = slotMeals.sumOf { it.kcal }.roundToInt()
                            Text(
                                text = "$slot · $slotKcal kcal",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary,
                            )
                            slotMeals.forEach { item ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text(item.foodName, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface)
                                    Text(item.measureLabel, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DietPlanRowCard(
    plan: DietPlanEntity,
    selected: Boolean,
    onOpen: () -> Unit,
    onSharePdf: () -> Unit,
    onDelete: () -> Unit,
) {
    var menuExpanded by remember { mutableStateOf(false) }
    val (badgeBg, badgeFg) = when (plan.status) {
        PlanStatus.SHARED -> SunkitaColors.semantic.successContainer to SunkitaColors.semantic.success
        PlanStatus.DRAFT -> SunkitaColors.semantic.warningContainer to SunkitaColors.semantic.warning
        else -> MaterialTheme.colorScheme.primaryContainer to MaterialTheme.colorScheme.onPrimaryContainer
    }
    val condLabel = plan.conditionsCsv
        .replace("Diabetes", "DM")
        .replace("Hypertension", "HTN")
        .split(",")
        .filter { it.isNotBlank() }
        .joinToString(" + ")

    val shape = RoundedCornerShape(16.dp)
    val borderColor = if (selected) MaterialTheme.colorScheme.primary else SunkitaColors.semantic.border
    val bgColor = if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f) else MaterialTheme.colorScheme.surface

    Surface(
        onClick = onOpen,
        shape = shape,
        color = bgColor,
        border = BorderStroke(if (selected) 1.5.dp else 1.dp, borderColor),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("plan_card_${plan.id}"),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = plan.timestampLabel,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    StatusPill(text = plan.status, containerColor = badgeBg, contentColor = badgeFg)
                    Box {
                        IconButton(
                            onClick = { menuExpanded = true },
                            modifier = Modifier.testTag("plan_menu_${plan.id}"),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.MoreVert,
                                contentDescription = stringResource(R.string.cd_more_actions),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                        DropdownMenu(
                            expanded = menuExpanded,
                            onDismissRequest = { menuExpanded = false },
                        ) {
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = stringResource(R.string.action_share_pdf),
                                        color = MaterialTheme.colorScheme.onSurface,
                                        style = MaterialTheme.typography.labelLarge,
                                    )
                                },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Outlined.Share,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                    )
                                },
                                onClick = {
                                    menuExpanded = false
                                    onSharePdf()
                                },
                            )
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = "Delete",
                                        color = SunkitaColors.semantic.error,
                                        style = MaterialTheme.typography.labelLarge,
                                    )
                                },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Outlined.Delete,
                                        contentDescription = null,
                                        tint = SunkitaColors.semantic.error,
                                    )
                                },
                                onClick = {
                                    menuExpanded = false
                                    onDelete()
                                },
                            )
                        }
                    }
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = ClinicalEngine.formatPatientTitle(plan.patientName, plan.opdId),
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                val kcalLabel = if (plan.targetKcal > 0) "%,d kcal".format(plan.targetKcal) else "Target pending"
                val dayTag = if (plan.totalDays > 1) " · ${plan.totalDays} days" else ""
                Text(
                    text = "$kcalLabel · ${condLabel.ifBlank { "General" }}$dayTag",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
