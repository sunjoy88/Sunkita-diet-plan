package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.outlined.CloudDownload
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.ClinicalValidator
import com.example.data.model.FoodItemEntity
import com.example.data.model.FoodState
import com.example.data.model.RecipeEntity
import com.example.data.model.RecipeIngredientEntity
import com.example.ui.SunkitaViewModel
import com.example.ui.components.FoodStateBadge
import com.example.ui.components.SunkitaCard
import com.example.ui.components.SunkitaTopHeader
import com.example.ui.theme.SunkitaColors
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

private data class RecipeIngredientDraft(
    val localId: Long,
    val name: String,
    val source: String,
    val externalId: String,
    val gramsStr: String,
    val kcalPer100g: Double,
    val carbsPer100g: Double,
    val proteinPer100g: Double,
    val fatPer100g: Double,
    val fibrePer100g: Double,
    val sodiumMgPer100g: Double,
    val potassiumMgPer100g: Double,
) {
    val grams: Double get() = gramsStr.toDoubleOrNull() ?: 0.0
    val factor: Double get() = grams.coerceAtLeast(0.0) / 100.0
    val kcal: Double get() = kcalPer100g * factor
    val carbsG: Double get() = carbsPer100g * factor
    val proteinG: Double get() = proteinPer100g * factor
    val fatG: Double get() = fatPer100g * factor
    val fibreG: Double get() = fibrePer100g * factor
    val sodiumMg: Double get() = sodiumMgPer100g * factor
    val potassiumMg: Double get() = potassiumMgPer100g * factor
}

@Composable
fun NewRecipeScreen(
    recipeId: Long,
    foods: List<FoodItemEntity>,
    isSyncing: Boolean,
    viewModel: SunkitaViewModel,
    onLogoClick: () -> Unit,
    onSyncClick: () -> Unit,
    onDone: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val usdaResults by viewModel.usdaResults.collectAsStateWithLifecycle()
    val isSearchingUsda by viewModel.isSearchingUsda.collectAsStateWithLifecycle()
    val usdaError by viewModel.usdaError.collectAsStateWithLifecycle()

    var dishName by remember { mutableStateOf("") }
    var category by remember { mutableStateOf("Veg") }
    var portionStr by remember { mutableStateOf("") }
    var yieldStr by remember { mutableStateOf("") }
    var ingredientSearch by remember { mutableStateOf("") }
    var nextId by remember { mutableLongStateOf(1L) }
    var showErrors by remember { mutableStateOf(false) }

    val ingredients = remember { mutableStateListOf<RecipeIngredientDraft>() }

    LaunchedEffect(recipeId) {
        viewModel.clearUsdaSearchState()
        if (recipeId > 0L) {
            viewModel.getRecipeById(recipeId)?.let { rec ->
                dishName = rec.name
                category = rec.category
                portionStr = rec.portionGrams.toString()
                yieldStr = ClinicalValidator.formatClinicalNumber(rec.cookedYieldGrams)
            }
            val savedIngredients = viewModel.getIngredientsForRecipe(recipeId)
            ingredients.clear()
            savedIngredients.forEach { ing ->
                ingredients.add(
                    RecipeIngredientDraft(
                        localId = nextId++,
                        name = ing.foodName,
                        source = ing.source,
                        externalId = ing.externalId,
                        gramsStr = ClinicalValidator.formatClinicalNumber(ing.grams),
                        kcalPer100g = ing.kcalPer100g,
                        carbsPer100g = ing.carbsPer100g,
                        proteinPer100g = ing.proteinPer100g,
                        fatPer100g = ing.fatPer100g,
                        fibrePer100g = ing.fibrePer100g,
                        sodiumMgPer100g = ing.sodiumMgPer100g,
                        potassiumMgPer100g = ing.potassiumMgPer100g,
                    ),
                )
            }
        }
    }

    val rawWeight = ingredients.sumOf { it.grams }
    val rawKcal = ingredients.sumOf { it.kcal }
    val rawCarbs = ingredients.sumOf { it.carbsG }
    val rawProtein = ingredients.sumOf { it.proteinG }
    val rawFat = ingredients.sumOf { it.fatG }
    val rawFibre = ingredients.sumOf { it.fibreG }
    val rawSodium = ingredients.sumOf { it.sodiumMg }
    val rawPotassium = ingredients.sumOf { it.potassiumMg }

    val yieldG = yieldStr.toDoubleOrNull() ?: 0.0
    val factor100 = if (yieldG > 0.0) 100.0 / yieldG else 0.0

    val hasInvalidWeight = ingredients.any { it.grams <= 0.0 || !it.grams.isFinite() || it.grams > 20_000.0 }
    val errors = remember(dishName, portionStr, yieldStr, ingredients.size, hasInvalidWeight) {
        ClinicalValidator.validateRecipe(
            name = dishName,
            portionStr = portionStr,
            yieldStr = yieldStr,
            ingredientCount = ingredients.size,
            hasInvalidIngredientWeight = hasInvalidWeight,
        )
    }

    val matchingRawFoods = remember(foods, ingredientSearch) {
        val q = ingredientSearch.trim().lowercase()
        if (q.isEmpty()) emptyList()
        else foods.filter {
            it.state == FoodState.RAW && (it.name.lowercase().contains(q) || it.aliases.lowercase().contains(q))
        }.take(6)
    }

    val addFoodAsIngredient: (FoodItemEntity, Boolean) -> Unit = { food, fromUsda ->
        val defaultGrams = if (food.defaultMeasureGrams in 1.0..500.0) food.defaultMeasureGrams else 100.0
        if (fromUsda) {
            scope.launch {
                val cached = viewModel.cacheUsdaFood(food)
                ingredients.add(
                    RecipeIngredientDraft(
                        localId = nextId++,
                        name = cached.name,
                        source = cached.source,
                        externalId = cached.externalId,
                        gramsStr = ClinicalValidator.formatClinicalNumber(defaultGrams),
                        kcalPer100g = cached.kcalPer100g,
                        carbsPer100g = cached.carbsPer100g,
                        proteinPer100g = cached.proteinPer100g,
                        fatPer100g = cached.fatPer100g,
                        fibrePer100g = cached.fibrePer100g,
                        sodiumMgPer100g = cached.sodiumMgPer100g,
                        potassiumMgPer100g = cached.potassiumMgPer100g,
                    ),
                )
            }
        } else {
            ingredients.add(
                RecipeIngredientDraft(
                    localId = nextId++,
                    name = food.name,
                    source = food.source,
                    externalId = food.externalId,
                    gramsStr = ClinicalValidator.formatClinicalNumber(defaultGrams),
                    kcalPer100g = food.kcalPer100g,
                    carbsPer100g = food.carbsPer100g,
                    proteinPer100g = food.proteinPer100g,
                    fatPer100g = food.fatPer100g,
                    fibrePer100g = food.fibrePer100g,
                    sodiumMgPer100g = food.sodiumMgPer100g,
                    potassiumMgPer100g = food.potassiumMgPer100g,
                ),
            )
        }
        ingredientSearch = ""
        viewModel.clearUsdaSearchState()
    }

    val performSave = {
        showErrors = true
        if (errors.isNotEmpty()) {
            viewModel.showMessage(errors.values.first())
        } else {
            val safeYield = yieldG.coerceAtLeast(1.0)
            val per100 = 100.0 / safeYield
            val summary = "Raw: " + ingredients.joinToString(" + ") {
                "${it.name.substringBefore(" (")} ${ClinicalValidator.formatClinicalNumber(it.grams)} g"
            }
            val entity = RecipeEntity(
                id = if (recipeId > 0L) recipeId else 0L,
                name = dishName.trim(),
                category = category,
                portionGrams = portionStr.toInt(),
                rawIngredientsSummary = summary,
                cookedYieldGrams = safeYield,
                kcalPer100g = rawKcal * per100,
                carbsPer100g = rawCarbs * per100,
                proteinPer100g = rawProtein * per100,
                fatPer100g = rawFat * per100,
                fibrePer100g = rawFibre * per100,
                sodiumMgPer100g = rawSodium * per100,
                potassiumMgPer100g = rawPotassium * per100,
            )
            val ingredientEntities = ingredients.map { ing ->
                RecipeIngredientEntity(
                    recipeId = if (recipeId > 0L) recipeId else 0L,
                    foodName = ing.name,
                    source = ing.source,
                    externalId = ing.externalId,
                    grams = ing.grams,
                    kcalPer100g = ing.kcalPer100g,
                    carbsPer100g = ing.carbsPer100g,
                    proteinPer100g = ing.proteinPer100g,
                    fatPer100g = ing.fatPer100g,
                    fibrePer100g = ing.fibrePer100g,
                    sodiumMgPer100g = ing.sodiumMgPer100g,
                    potassiumMgPer100g = ing.potassiumMgPer100g,
                )
            }
            viewModel.saveRecipeWithIngredients(entity, ingredientEntities, onDone)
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
                        text = if (recipeId > 0L) "Edit Recipe" else "New Recipe",
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
                Button(
                    onClick = performSave,
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                    modifier = Modifier.height(48.dp).testTag("recipe_save_top_button"),
                ) { Text(stringResource(R.string.action_save)) }
            }

            // Dish Details Card
            SunkitaCard {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    ClinicalTextField(
                        label = "Dish Name",
                        value = dishName,
                        placeholder = "e.g., Palak Paneer (Home)",
                        onValueChange = { dishName = it },
                        errorText = if (showErrors) errors["name"] else null,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        ClinicalDropdownField("Category", category, listOf("Veg", "Non-Veg", "Vegan"), { category = it }, Modifier.weight(1f))
                        ClinicalNumberField(
                            label = "Portion (g)",
                            value = portionStr,
                            onValueChange = { portionStr = it },
                            allowDecimal = false,
                            errorText = if (showErrors) errors["portion"] else null,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }

            // Raw Ingredients Builder Card
            SunkitaCard {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("Ingredients", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface)
                        FoodStateBadge("RAW")
                    }

                    OutlinedTextField(
                        value = ingredientSearch,
                        onValueChange = { ingredientSearch = it },
                        placeholder = { Text("Search raw ingredient (spinach, paneer, oil...)", style = MaterialTheme.typography.bodySmall) },
                        leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = stringResource(R.string.cd_search)) },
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

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                    ) {
                        OutlinedButton(
                            onClick = { viewModel.searchUsdaLive(ingredientSearch) },
                            enabled = ingredientSearch.trim().length >= 2 && !isSearchingUsda,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.height(48.dp).testTag("recipe_search_usda_button"),
                        ) {
                            if (isSearchingUsda) {
                                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                Spacer(modifier = Modifier.width(6.dp))
                            } else {
                                Icon(Icons.Outlined.CloudDownload, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                            }
                            Text("Search USDA Live", style = MaterialTheme.typography.labelMedium)
                        }
                    }

                    if (!usdaError.isNullOrBlank()) {
                        Text(usdaError!!, style = MaterialTheme.typography.labelSmall, color = SunkitaColors.semantic.error)
                    }

                    matchingRawFoods.forEach { food ->
                        Surface(
                            onClick = { addFoodAsIngredient(food, false) },
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.primaryContainer,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text("+ ${food.name}", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onPrimaryContainer, modifier = Modifier.weight(1f))
                                Text(food.source, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onPrimaryContainer)
                            }
                        }
                    }

                    usdaResults.take(5).forEach { food ->
                        Surface(
                            onClick = { addFoodAsIngredient(food, true) },
                            shape = RoundedCornerShape(8.dp),
                            color = SunkitaColors.semantic.surfaceContainer,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text("+ ${food.name}", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
                                Text("USDA", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                            }
                        }
                    }

                    if (ingredients.isEmpty()) {
                        Text(
                            text = "No ingredients added yet. Search your synced datasets or USDA FoodData Central above.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }

                    if (showErrors && errors["ingredients"] != null) {
                        Text(
                            text = errors["ingredients"]!!,
                            style = MaterialTheme.typography.labelSmall,
                            color = SunkitaColors.semantic.error,
                        )
                    }

                    ingredients.forEachIndexed { idx, ing ->
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, SunkitaColors.semantic.border),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Text(ing.name, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurface)
                                        Surface(
                                            shape = RoundedCornerShape(4.dp),
                                            color = SunkitaColors.semantic.surfaceDim,
                                            border = BorderStroke(1.dp, SunkitaColors.semantic.border),
                                        ) {
                                            Text(
                                                text = ing.source,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp),
                                            )
                                        }
                                    }
                                    Text(
                                        text = "${ing.kcal.roundToInt()} kcal · C ${"%.1f".format(ing.carbsG)} · P ${"%.1f".format(ing.proteinG)} g",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Spacer(modifier = Modifier.width(6.dp))
                                ClinicalNumberField(
                                    label = "",
                                    value = ing.gramsStr,
                                    onValueChange = { updated ->
                                        ingredients[idx] = ing.copy(gramsStr = updated)
                                    },
                                    allowDecimal = true,
                                    errorText = if (showErrors && ing.grams <= 0.0) ">0 g" else null,
                                    modifier = Modifier.width(86.dp),
                                )
                                Text(
                                    text = "g",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(start = 4.dp),
                                )
                                IconButton(onClick = { ingredients.removeAt(idx) }) {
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

                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = SunkitaColors.semantic.surfaceContainer,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text("Raw Batch", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(
                                text = "${ClinicalValidator.formatClinicalNumber(rawWeight)} g · ${rawKcal.roundToInt()} kcal",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }
                }
            }

            // Cooked Yield & Per-100g Output Card
            SunkitaCard {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("Yield", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface)
                        FoodStateBadge("COOKED")
                    }

                    ClinicalNumberField(
                        label = "Final Cooked Weight (g)",
                        value = yieldStr,
                        onValueChange = { yieldStr = it },
                        allowDecimal = true,
                        errorText = if (showErrors) errors["yield"] else null,
                    )

                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.primaryContainer,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Text(
                                text = "Saved Profile (Per 100 g COOKED)",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                            )
                            Text(
                                text = if (yieldG > 0.0) {
                                    "${(rawKcal * factor100).roundToInt()} kcal · C ${"%.1f".format(rawCarbs * factor100)} g · P ${"%.1f".format(rawProtein * factor100)} g · F ${"%.1f".format(rawFat * factor100)} g"
                                } else {
                                    "Enter cooked yield weight to compute per-100 g values"
                                },
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                            )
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
                    .testTag("recipe_save_bottom_button"),
            ) {
                Text(stringResource(R.string.action_save), style = MaterialTheme.typography.labelLarge, color = Color.White)
            }
            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}
